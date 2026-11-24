package com.shopcreditor.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.net.Uri
import com.shopcreditor.data.local.*
import com.shopcreditor.data.repository.RoomRecordsRepository
import com.shopcreditor.domain.FinancialCalculator
import com.shopcreditor.domain.BackupRepository
import com.shopcreditor.security.AppLockManager
import com.shopcreditor.cloud.FirebaseSessionManager
import com.shopcreditor.cloud.CloudSyncManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel class AppViewModel @Inject constructor(private val dao:AppDao,private val records:RoomRecordsRepository,private val backups:BackupRepository,private val reminderScheduler:ReminderScheduler,private val weeklyScheduler:WeeklyReportScheduler,private val exporter:ExportService,private val appLock:AppLockManager,private val session:FirebaseSessionManager,private val cloudSync:CloudSyncManager):ViewModel(){
    private fun <T> Flow<T>.state(initial:T)=stateIn(viewModelScope,SharingStarted.WhileSubscribed(5_000),initial)
    val firms=dao.observeFirms().state(emptyList());val bills=dao.observeAllBills().state(emptyList());val borrowers=dao.observeBorrowers().state(emptyList());val loans=dao.observeLoans().state(emptyList());val customers=dao.observeCustomers().state(emptyList());val credits=dao.observeAllCredits().state(emptyList());val payments=dao.observeAllPayments().state(emptyList());val reminders=dao.observeUpcomingReminders().state(emptyList());val settings=dao.observeSettings().state(null);val workers=dao.observeWorkers().state(emptyList());val workerAttendance=dao.observeWorkerAttendance().state(emptyList());val workerCredits=dao.observeWorkerCredits().state(emptyList())
    private val _messages=MutableSharedFlow<String>();val messages=_messages.asSharedFlow()
    private val _busy=MutableStateFlow(false);val busy=_busy.asStateFlow()
    val locked=appLock.locked;val lockEnabled=appLock.enabled
    val cloudUser=session.user;val cloudShop=session.shop;val cloudLoading=session.loading;val shopMembers=session.members
    private val _syncing=MutableStateFlow(false);val syncing=_syncing.asStateFlow()
    private val _lastSync=MutableStateFlow<Long?>(null);val lastSync=_lastSync.asStateFlow()
    private val _shopRelinkRequired=MutableStateFlow(false);val shopRelinkRequired=_shopRelinkRequired.asStateFlow()
    private val _workerInviteCode=MutableStateFlow<String?>(null);val workerInviteCode=_workerInviteCode.asStateFlow()
    private fun launch(action:suspend()->Unit)=viewModelScope.launch{runCatching{action()}.onFailure{_messages.emit(it.message?:"Operation failed")}}
    private fun id()=UUID.randomUUID().toString();private fun now()=System.currentTimeMillis()

    init {
        viewModelScope.launch { session.shop.filterNotNull().map { it.shopId }.distinctUntilChanged().collectLatest { performSync(it,false) } }
        viewModelScope.launch {
            merge(
                firms.drop(1).map { Unit }, bills.drop(1).map { Unit }, borrowers.drop(1).map { Unit },
                loans.drop(1).map { Unit }, customers.drop(1).map { Unit }, credits.drop(1).map { Unit },
                payments.drop(1).map { Unit }, reminders.drop(1).map { Unit }, settings.drop(1).map { Unit },workers.drop(1).map{Unit},workerAttendance.drop(1).map{Unit},workerCredits.drop(1).map{Unit},
            ).debounce(1_500).collect { session.shop.value?.shopId?.let { performSync(it,false) } }
        }
        viewModelScope.launch { dao.observeAllCredits().collectLatest { reconcileCreditReminders(it) } }
    }

    private suspend fun performSync(shopId:String,report:Boolean){
        if(_syncing.value)return
        val current=session.shop.value?:return
        _syncing.value=true
        runCatching{cloudSync.sync(shopId,requireServer=report,role=current.role,currentUid=session.currentUid)}.onSuccess{
            _lastSync.value=it.completedAt
            if(report){val detail=it.uploadedByCollection.filterValues{count->count>0}.entries.joinToString{entry->"${entry.key}: ${entry.value}"};_messages.emit(if(detail.isBlank())"Firestore is up to date; server confirmed" else "Saved to Firestore — $detail")}
        }.onFailure{error->if(generateSequence(error){it.cause}.any{it.message?.contains("already linked to a different shop",true)==true})_shopRelinkRequired.value=true;if(report)_messages.emit(syncFailureMessage(error))}
        _syncing.value=false
    }
    fun syncNow()=viewModelScope.launch{val shopId=session.shop.value?.shopId?:return@launch;performSync(shopId,true)}
    fun reconnectLocalDataToCurrentShop()=viewModelScope.launch{val current=session.shop.value?:return@launch;cloudSync.relinkToShop(current.shopId);_shopRelinkRequired.value=false;_messages.emit("Local ledger connected to ${current.shopName}. Starting safe merge sync…");performSync(current.shopId,true)}

    fun addFirm(name:String,mobile:String,mobile2:String,mobile3:String,notes:String)=launch{require(name.isNotBlank()){ "Firm name is required"};validatePhones(mobile,mobile2,mobile3);val t=now();dao.insertFirm(FirmEntity(id(),name.trim(),mobile=mobile.trim(),notes=notes.ifBlank{null},createdAt=t,updatedAt=t,mobile2=mobile2.ifBlank{null},mobile3=mobile3.ifBlank{null}));_messages.emit("Firm saved")}
    fun addBill(firmId:String,number:String,billDate:Long,amountPaise:Long,remindAt:Long?)=launch{require(number.isNotBlank());require(amountPaise>0);val t=now();val recordId=id();dao.insertBill(SupplierBillEntity(recordId,firmId,number.trim(),billDate,amountPaise,dueAt=remindAt,status="UNPAID",createdAt=t,updatedAt=t));remindAt?.let{saveReminder("SUPPLIER_BILL",recordId,it,"Supplier bill $number reminder")};_messages.emit("Bill and reminder saved")}
    fun addBorrower(name:String,mobile:String,mobile2:String,mobile3:String)=launch{require(name.isNotBlank()){"Pledger name is required"};validatePhones(mobile,mobile2,mobile3);val t=now();dao.insertBorrower(BorrowerEntity(id(),name.trim(),mobile.trim(),createdAt=t,updatedAt=t,mobile2=mobile2.ifBlank{null},mobile3=mobile3.ifBlank{null}));_messages.emit("Pledger saved")}
    fun addLoan(borrowerId:String,reference:String,asset:String,loanDate:Long,principal:Long,rateBps:Long,remindAt:Long?)=launch{require(reference.isNotBlank()&&asset.isNotBlank());require(principal>0&&rateBps>=0);val t=now();val recordId=id();dao.insertLoan(PledgedLoanEntity(recordId,borrowerId,reference.trim(),asset.trim(),principalPaise=principal,rateBasisPoints=rateBps,interestType=if(rateBps==0L)"NONE" else "SIMPLE",ratePeriod="MONTH",startedAt=loanDate,expectedRepaymentAt=remindAt,status="ACTIVE",createdAt=t,updatedAt=t));remindAt?.let{saveReminder("PLEDGED_LOAN",recordId,it,"Pledged loan $reference reminder")};_messages.emit("Pledged loan and reminder saved")}
fun addCustomer(name:String,ledgerNumber:String,village:String,mobile:String,mobile2:String,mobile3:String,limit:Long?)=launch{require(name.isNotBlank()){"Customer name is required"};val ledger=normalizeLedgerNumber(ledgerNumber);require(customers.value.none{it.ledgerNumber.equals(ledger,true)}){"Ledger number already belongs to another customer"};require(findDuplicateCustomer(name,village)==null){"A customer with the same name and village already exists. Open the existing customer instead."};validatePhones(mobile,mobile2,mobile3);val t=now();dao.insertCustomer(CustomerEntity(id(),name.trim(),mobile.trim(),creditLimitPaise=limit,createdAt=t,updatedAt=t,mobile2=mobile2.ifBlank{null},mobile3=mobile3.ifBlank{null},ledgerNumber=ledger,village=village.trim().ifBlank{null}));_messages.emit("Customer $ledger saved")}
    fun addCredit(customerId:String,reference:String,description:String,creditDate:Long,amount:Long,rateBps:Long,remindAt:Long?)=launch{require(description.isNotBlank());require(amount>0&&rateBps>=0);val customer=customers.value.first{it.id==customerId};val current=credits.value.filter{it.customerId==customerId}.sumOf{it.originalAmountPaise-it.principalPaidPaise};if(customer.creditLimitPaise!=null)require(current+amount<=customer.creditLimitPaise){"Customer credit limit would be exceeded"};val t=now();val recordId=id();dao.insertCredit(CustomerCreditEntity(recordId,customerId,reference.ifBlank{null},description.trim(),amount,rateBasisPoints=rateBps,interestType=if(rateBps==0L)"NONE" else "SIMPLE",creditDate=creditDate,interestStartedAt=creditDate,dueAt=nextCreditReminderAt(creditDate,t),status="OPEN",createdAt=t,updatedAt=t));_messages.emit("Credit saved with a reminder every 30 days while money remains")}
    fun pay(type:String,parentId:String,amount:Long,paidAt:Long,interestFirst:Boolean=true,method:String="CASH")=launch{require(amount>0);val prior=payments.value.filter{it.parentType==type&&it.parentId==parentId&&it.paidAt<=paidAt};val (principal,interest)=when(type){"SUPPLIER_BILL"->amount to 0L;"PLEDGED_LOAN"->{val item=loans.value.first{it.id==parentId};FinancialCalculator.allocatePayment(amount,item.principalPaise-prior.sumOf{it.principalPaise},maxOf(0,interest(item,paidAt)-prior.sumOf{it.interestPaise}),interestFirst)};else->{val item=credits.value.first{it.id==parentId};FinancialCalculator.allocatePayment(amount,item.originalAmountPaise-prior.sumOf{it.principalPaise},maxOf(0,interest(item,paidAt)-prior.sumOf{it.interestPaise}),interestFirst)}};val t=now();val p=PaymentEntity(id(),type,parentId,paidAt,amount,principal,interest,method,createdAt=t);when(type){"SUPPLIER_BILL"->records.recordBillPayment(p);"PLEDGED_LOAN"->records.recordLoanPayment(p);else->records.recordCreditPayment(p)};_messages.emit("Payment recorded: ${principal} paise principal and ${interest} paise interest")}
    fun editPayment(value:PaymentEntity,paidAt:Long,principal:Long,interest:Long,method:String)=launch{require(principal>=0&&interest>=0&&principal+interest>0);records.editPayment(value.copy(paidAt=paidAt,amountPaise=principal+interest,principalPaise=principal,interestPaise=interest,method=method,updatedAt=now()));_messages.emit("Payment updated and balances recalculated")}
    fun deletePayment(value:PaymentEntity)=launch{records.deletePayment(value);_messages.emit("Payment removed and balances recalculated")}
    fun editBill(value:SupplierBillEntity,number:String,entryDate:Long,amount:Long,reminderAt:Long?)=launch{records.editBill(value.copy(billNumber=number.trim(),billDate=entryDate,amountPaise=amount,dueAt=reminderAt,updatedAt=now()));_messages.emit("Bill updated")}
    fun editLoan(value:PledgedLoanEntity,reference:String,asset:String,entryDate:Long,principal:Long,rateBps:Long,reminderAt:Long?)=launch{records.editLoan(value.copy(referenceNumber=reference.trim(),assetName=asset.trim(),startedAt=entryDate,principalPaise=principal,rateBasisPoints=rateBps,expectedRepaymentAt=reminderAt,updatedAt=now()));_messages.emit("Loan updated")}
    fun editCredit(value:CustomerCreditEntity,reference:String,description:String,entryDate:Long,amount:Long,rateBps:Long,reminderAt:Long?)=launch{val t=now();records.editCredit(value.copy(referenceNumber=reference.ifBlank{null},description=description.trim(),creditDate=entryDate,interestStartedAt=entryDate,originalAmountPaise=amount,rateBasisPoints=rateBps,dueAt=nextCreditReminderAt(entryDate,t),updatedAt=t));_messages.emit("Credit entry and 30-day reminder updated")}
    fun addReminder(type:String,parentId:String,scheduledAt:Long,message:String)=launch{val t=now();val value=ReminderEntity(id(),type,parentId,scheduledAt,"ONE_TIME",message=message.ifBlank{null},createdAt=t,updatedAt=t);dao.saveReminder(value);reminderScheduler.schedule(value);_messages.emit("Reminder scheduled")}
    fun exportBackup(uri:Uri,passphrase:String)=launch{_busy.value=true;try{backups.exportTo(uri,passphrase.toCharArray());_messages.emit("Encrypted backup created") }finally{_busy.value=false}}
    fun restoreBackup(uri:Uri,passphrase:String)=launch{_busy.value=true;try{backups.restoreFrom(uri,passphrase.toCharArray());_messages.emit("Restore complete. Restart the app.") }finally{_busy.value=false}}
    fun exportCsv(uri:Uri)=launch{exporter.csv(uri,firms.value,bills.value,loans.value,credits.value);_messages.emit("CSV exported")}
    fun exportPdf(uri:Uri)=launch{val lines=buildList{add("Supplier bills");bills.value.forEach{add("${it.billNumber}: ${it.amountPaise-it.paidPaise} paise outstanding (${it.status})")};add("Pledged loans");loans.value.forEach{add("${it.referenceNumber}: ${it.principalPaise-it.principalPaidPaise} paise principal (${it.status})")};add("Customer credit");credits.value.forEach{add("${it.description}: ${it.originalAmountPaise-it.principalPaidPaise} paise principal (${it.status})")}};exporter.pdf(uri,lines);_messages.emit("PDF exported")}
    fun enableWeeklyReport()=launch{weeklyScheduler.enable();_messages.emit("Weekly report notification enabled")}
    fun setPin(pin:String)=launch{appLock.setPin(pin);_messages.emit("App PIN enabled")}
    fun unlock(pin:String)=launch{if(!appLock.unlock(pin))_messages.emit("Incorrect PIN")}
    fun clearPin(pin:String)=launch{appLock.clearPin(pin);_messages.emit("App PIN disabled")}
    fun register(email:String,password:String)=launch{session.register(email,password);_messages.emit("Account created. Verification email sent.")}
    fun login(email:String,password:String)=launch{session.login(email,password)}
    fun loginWithGoogle(idToken:String)=launch{session.loginWithGoogle(idToken)}
    fun showError(error:Throwable)=viewModelScope.launch{_messages.emit(error.message?:"Google Sign-In failed")}
    fun resetPassword(email:String)=launch{session.resetPassword(email);_messages.emit("Password reset email sent")}
    fun logout()=session.logout()
    fun createCloudShop(name:String)=launch{session.createShop(name);_messages.emit("Shared shop created")}
    fun joinCloudShop(code:String)=launch{session.joinShop(code);_messages.emit("Joined shared shop")}
    fun joinWithWorkerCode(code:String)=launch{session.joinAsWorker(code);_messages.emit("Worker account connected")}
    fun saveSettings(shop:String,owner:String)=launch{dao.saveSettings(ShopSettingsEntity(shopName=shop.trim(),ownerName=owner.trim(),updatedAt=now()));_messages.emit("Settings saved")}
    fun refreshMembers()=launch{session.refreshMembers()}
    fun refreshWorkerRole()=launch{session.refreshShop();session.shop.value?.shopId?.let{performSync(it,true)}}
    fun assignWorker(uid:String,name:String,email:String,salaryPaise:Long)=launch{require(name.isNotBlank()&&salaryPaise>=0);session.setMemberRole(uid,"WORKER");val t=now();dao.saveWorker(WorkerProfileEntity(uid,name.trim(),email.ifBlank{null},salaryPaise,true,t,t));_messages.emit("Worker role and salary saved")}
    fun createWorkerInvite(name:String,salaryPaise:Long)=launch{_workerInviteCode.value=session.createWorkerInvite(name,salaryPaise);_messages.emit("One-time worker code created")}
    fun clearWorkerInviteCode(){_workerInviteCode.value=null}
    fun saveWorkerAttendance(workerUid:String,date:Long,status:String,note:String="")=launch{require(status in setOf("PRESENT","HALF_DAY","PAID_LEAVE","ABSENT","UNPAID_LEAVE"));val actor=requireNotNull(session.currentUid);val owner=session.shop.value?.role=="OWNER";val day=java.time.Instant.ofEpochMilli(date).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay();val t=now();dao.saveAttendance(WorkerAttendanceEntity("$workerUid-$day",workerUid,day,status,note.ifBlank{null},actor,owner,t,t));_messages.emit(if(owner)"Attendance saved" else "Attendance submitted for owner approval")}
    fun addWorkerCredit(workerUid:String,type:String,description:String,amountPaise:Long,takenAt:Long)=launch{require(type in setOf("CASH","GOODS")&&description.isNotBlank()&&amountPaise>0);val actor=requireNotNull(session.currentUid);val owner=session.shop.value?.role=="OWNER";val t=now();dao.saveWorkerCredit(WorkerCreditEntity(id(),workerUid,type,description.trim(),amountPaise,takenAt,actor,owner,t,t));_messages.emit(if(owner)"Worker deduction saved" else "Entry submitted for owner approval")}
    fun approveAttendance(id:String)=launch{dao.approveAttendance(id,now());_messages.emit("Attendance approved")}
    fun approveWorkerCredit(id:String)=launch{dao.approveWorkerCredit(id,now());_messages.emit("Credit approved")}
    fun editFirm(value:FirmEntity,name:String,mobile:String,mobile2:String,mobile3:String,notes:String)=launch{require(name.isNotBlank());validatePhones(mobile,mobile2,mobile3);dao.updateFirm(value.copy(name=name.trim(),mobile=mobile.trim(),mobile2=mobile2.trim().ifBlank{null},mobile3=mobile3.trim().ifBlank{null},notes=notes.ifBlank{null},updatedAt=now()));_messages.emit("Firm updated")}
    fun editBorrower(value:BorrowerEntity,name:String,mobile:String,mobile2:String,mobile3:String)=launch{require(name.isNotBlank());validatePhones(mobile,mobile2,mobile3);dao.updateBorrower(value.copy(name=name.trim(),mobile=mobile.trim(),mobile2=mobile2.trim().ifBlank{null},mobile3=mobile3.trim().ifBlank{null},updatedAt=now()));_messages.emit("Pledger updated")}
    fun editCustomer(value:CustomerEntity,name:String,ledgerNumber:String,village:String,mobile:String,mobile2:String,mobile3:String,limit:Long?)=launch{require(name.isNotBlank());val ledger=normalizeLedgerNumber(ledgerNumber);require(customers.value.none{it.id!=value.id&&it.ledgerNumber.equals(ledger,true)}){"Ledger number already belongs to another customer"};require(findDuplicateCustomer(name,village,value.id)==null){"Another customer with the same name and village already exists."};validatePhones(mobile,mobile2,mobile3);dao.updateCustomer(value.copy(name=name.trim(),ledgerNumber=ledger,village=village.trim().ifBlank{null},mobile=mobile.trim(),mobile2=mobile2.trim().ifBlank{null},mobile3=mobile3.trim().ifBlank{null},creditLimitPaise=limit,updatedAt=now()));_messages.emit("Customer $ledger updated")}
    fun archive(type:String,id:String)=launch{when(type){"FIRM"->records.archiveParty(type,id,bills.value.filter{it.firmId==id}.map{it.id});"BORROWER"->records.archiveParty(type,id,loans.value.filter{it.borrowerId==id}.map{it.id});"CUSTOMER"->records.archiveParty(type,id,credits.value.filter{it.customerId==id}.map{it.id});"BILL"->records.archiveFinancialRecord("SUPPLIER_BILL",id);"LOAN"->records.archiveFinancialRecord("PLEDGED_LOAN",id);else->records.archiveFinancialRecord("CUSTOMER_CREDIT",id)};_messages.emit("Record deleted and totals recalculated")}
    fun interest(item:PledgedLoanEntity,at:Long=now())=FinancialCalculator.reducingBalanceInterestPaise(item.principalPaise,item.rateBasisPoints,item.ratePeriod,item.startedAt,at,payments.value.filter{it.parentType=="PLEDGED_LOAN"&&it.parentId==item.id}.map{FinancialCalculator.PrincipalChange(it.paidAt,it.principalPaise)})
    fun interest(item:CustomerCreditEntity,at:Long=now())=if(item.interestStartedAt==null)0 else FinancialCalculator.reducingBalanceInterestPaise(item.originalAmountPaise,item.rateBasisPoints,"MONTH",item.interestStartedAt,at,payments.value.filter{it.parentType=="CUSTOMER_CREDIT"&&it.parentId==item.id}.map{FinancialCalculator.PrincipalChange(it.paidAt,it.principalPaise)})
    private suspend fun saveReminder(type:String,parentId:String,at:Long,message:String){val t=now();val value=ReminderEntity(id(),type,parentId,at,"ONE_TIME",message=message,createdAt=t,updatedAt=t);dao.saveReminder(value);reminderScheduler.schedule(value)}
    private suspend fun reconcileCreditReminders(values:List<CustomerCreditEntity>){
        val t=now();val eligible=values.filter{it.archivedAt==null&&it.originalAmountPaise-it.principalPaidPaise>0&&it.status!="PAID"};val eligibleIds=eligible.map{it.id}.toSet();val existing=dao.activeRecurringCreditReminders().associateBy{it.parentId}
        existing.values.filter{it.parentId !in eligibleIds}.forEach{dao.disableReminder(it.id,t);reminderScheduler.cancel(it.id)}
        eligible.forEach{credit->val reminderId="credit-30d-${credit.id}";val scheduledAt=nextCreditReminderAt(credit.creditDate,t);val current=existing[credit.id];if(current==null||current.id!=reminderId||current.scheduledAt!=scheduledAt){val created=current?.createdAt?:t;val value=ReminderEntity(reminderId,"CUSTOMER_CREDIT",credit.id,scheduledAt,"EVERY_30_DAYS",message="Customer credit payment reminder",createdAt=created,updatedAt=t);dao.saveReminder(value);reminderScheduler.schedule(value)}}
    }
    private fun nextCreditReminderAt(creditDate:Long,at:Long):Long{val interval=30L*24*60*60*1000;val first=creditDate+interval;if(first>at)return first;return first+(((at-first)/interval)+1)*interval}
    private fun normalizeLedgerNumber(value:String):String{val ledger=value.trim().uppercase();require(Regex("^[A-Z0-9][A-Z0-9/-]{0,31}$").matches(ledger)){"Ledger number must be 1–32 letters, numbers, / or -"};return ledger}
    private fun findDuplicateCustomer(name:String,village:String,excludeId:String?=null):CustomerEntity?{val normalizedName=name.trim().replace(Regex("\\s+")," ").lowercase();val normalizedVillage=village.trim().replace(Regex("\\s+")," ").lowercase();if(normalizedName.isBlank()||normalizedVillage.isBlank())return null;return customers.value.firstOrNull{it.id!=excludeId&&it.archivedAt==null&&it.name.trim().replace(Regex("\\s+")," ").lowercase()==normalizedName&&it.village.orEmpty().trim().replace(Regex("\\s+")," ").lowercase()==normalizedVillage}}
    private fun syncFailureMessage(error:Throwable):String{val chain=generateSequence(error){it.cause}.toList();val firebase=chain.filterIsInstance<com.google.firebase.firestore.FirebaseFirestoreException>().firstOrNull();val detail=error.message?:firebase?.message?:"Unknown error";if(chain.any{it.message?.contains("already linked to a different shop",true)==true})return "This older installation is linked to the original cloud shop. Open More and use ‘Connect local ledger’ to preserve and merge its data.";return when(firebase?.code){com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED->"Firestore permission denied. Publish the latest firestore.rules, then sign out and sign in again. Details: $detail";com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE->"Firestore is unavailable. Check internet access and try Sync now again. Details: $detail";com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAUTHENTICATED->"Firebase sign-in expired. Sign out, sign in again, then retry. Details: $detail";else->"Firestore sync failed: $detail"}}
    private fun validatePhones(primary:String,secondary:String,tertiary:String){val values=listOf(primary,secondary,tertiary).filter{it.isNotBlank()};require(primary.isNotBlank()&&values.all(::validPhone)){"Enter a valid primary number and valid optional numbers"};require(values.distinct().size==values.size){"Mobile numbers must be different"}}
    companion object{fun validPhone(value:String)=Regex("^\\+[1-9]\\d{7,14}$").matches(value.trim())}
}
