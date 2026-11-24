package com.shopcreditor.cloud

import android.content.Context
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.gson.Gson
import com.shopcreditor.data.local.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class SyncResult(val downloaded:Int,val uploaded:Int,val completedAt:Long,val uploadedByCollection:Map<String,Int>)

@Singleton
class CloudSyncManager @Inject constructor(
    @ApplicationContext context:Context,
    private val db:AppDatabase,
    private val firestore:FirebaseFirestore,
) {
    private val dao=db.dao()
    private val gson=Gson()
    private val mutex=Mutex()
    private val preferences=context.getSharedPreferences("cloud_shop_binding",Context.MODE_PRIVATE)

    /** Rebinds only cloud ownership metadata. The Room database and all local rows are untouched. */
    fun relinkToShop(shopId:String){
        require(shopId.isNotBlank())
        check(preferences.edit().putString("shop_id",shopId).commit()){ "Could not save the new shop connection" }
    }

    suspend fun sync(shopId:String,requireServer:Boolean=false,role:String="OWNER",currentUid:String?=null):SyncResult=mutex.withLock {
        bindToShop(shopId)
        var downloaded=0
        var uploaded=0
        val uploadedByCollection=linkedMapOf<String,Int>()
        suspend fun <T:Any> reconcile(
            collection:String,
            type:Class<T>,
            local:suspend()->List<T>,
            id:(T)->String,
            updatedAt:(T)->Long,
            workerUid:((T)->String)?=null,
            approved:((T)->Boolean)?=null,
            upsert:suspend(List<T>)->Unit,
        ) {
            try {
            val reference=firestore.collection("shops").document(shopId).collection(collection)
            val source=if(requireServer)Source.SERVER else Source.DEFAULT
            val remoteSnapshot=if(role=="OWNER"||workerUid==null)reference.get(source).await() else reference.whereEqualTo("workerUid",requireNotNull(currentUid)).get(source).await()
            val remote=remoteSnapshot.documents.mapNotNull { document ->
                runCatching { gson.fromJson(document.getString("payload"),type) }.getOrNull()
            }.associateBy(id)
            val localValues=local().let{values->if(role=="OWNER"||workerUid==null)values else values.filter{workerUid(it)==currentUid}}
            val localById=localValues.associateBy(id)
            val incoming=remote.values.filter { value ->
                val current=localById[id(value)]
                current==null || updatedAt(value)>updatedAt(current)
            }
            if(incoming.isNotEmpty()){upsert(incoming);downloaded+=incoming.size}
            val outgoing=localValues.filter { value ->
                val cloudValue=remote[id(value)]
                cloudValue==null || updatedAt(value)>updatedAt(cloudValue)
            }
            outgoing.chunked(450).forEach { chunk ->
                val batch=firestore.batch()
                chunk.forEach { value ->
                    val fields=mutableMapOf<String,Any>(
                        "payload" to gson.toJson(value),
                        "updatedAt" to updatedAt(value),
                        "schemaVersion" to 1,
                    );workerUid?.let{fields["workerUid"]=it(value)};approved?.let{fields["approved"]=it(value)};batch.set(reference.document(id(value)),fields)
                }
                batch.commit().await()
            }
            uploaded+=outgoing.size
            uploadedByCollection[collection]=outgoing.size
            } catch(error:Exception) {
                throw IllegalStateException("$collection sync failed: ${error.message?:error.javaClass.simpleName}",error)
            }
        }

        // Owners and staff share operational ledgers. Workers never download them to Room.
        if(role!="WORKER"){
        reconcile("firms",FirmEntity::class.java,{dao.allFirmsForSync()},{it.id},{it.updatedAt}){dao.syncFirms(it)}
        reconcile("borrowers",BorrowerEntity::class.java,{dao.allBorrowersForSync()},{it.id},{it.updatedAt}){dao.syncBorrowers(it)}
        reconcile("customers",CustomerEntity::class.java,{dao.allCustomersForSync()},{it.id},{it.updatedAt}){dao.syncCustomers(it)}
        dao.assignMissingCustomerLedgerNumbers(System.currentTimeMillis())
        reconcile("supplierBills",SupplierBillEntity::class.java,{dao.allBillsForSync()},{it.id},{it.updatedAt}){dao.syncBills(it)}
        reconcile("pledgedLoans",PledgedLoanEntity::class.java,{dao.allLoansForSync()},{it.id},{it.updatedAt}){dao.syncLoans(it)}
        reconcile("customerCredits",CustomerCreditEntity::class.java,{dao.allCreditsForSync()},{it.id},{it.updatedAt}){dao.syncCredits(it)}
        reconcile("payments",PaymentEntity::class.java,{dao.allPaymentsForSync()},{it.id},{it.updatedAt}){dao.syncPayments(it)}
        recalculateBalances()
        reconcile("reminders",ReminderEntity::class.java,{dao.allRemindersForSync()},{it.id},{it.updatedAt}){dao.syncReminders(it)}
        reconcile("settings",ShopSettingsEntity::class.java,{dao.allSettingsForSync()},{it.singletonId.toString()},{it.updatedAt}){dao.syncSettings(it)}
        reconcile("interestRecords",InterestRecordEntity::class.java,{dao.allInterestRecordsForSync()},{it.id},{it.createdAt}){dao.syncInterestRecords(it)}
        reconcile("attachments",AttachmentEntity::class.java,{dao.allAttachmentsForSync()},{it.id},{it.createdAt}){dao.syncAttachments(it)}
        reconcile("backupMetadata",BackupMetadataEntity::class.java,{dao.allBackupMetadataForSync()},{it.id},{it.createdAt}){dao.syncBackupMetadata(it)}
        }
        if(role=="OWNER"||role=="WORKER"){
            reconcile("workerProfiles",WorkerProfileEntity::class.java,{dao.allWorkersForSync()},{it.workerUid},{it.updatedAt},workerUid={it.workerUid}){dao.syncWorkers(it)}
            reconcile("workerAttendance",WorkerAttendanceEntity::class.java,{dao.allWorkerAttendanceForSync()},{it.id},{it.updatedAt},workerUid={it.workerUid},approved={it.approved}){dao.syncWorkerAttendance(it)}
            reconcile("workerCredits",WorkerCreditEntity::class.java,{dao.allWorkerCreditsForSync()},{it.id},{it.updatedAt},workerUid={it.workerUid},approved={it.approved}){dao.syncWorkerCredits(it)}
        }
        if(requireServer)firestore.waitForPendingWrites().await()
        SyncResult(downloaded,uploaded,System.currentTimeMillis(),uploadedByCollection)
    }

    private suspend fun recalculateBalances(){
        val now=System.currentTimeMillis()
        dao.allBillsForSync().filter{it.archivedAt==null}.forEach { item ->
            val principal=dao.activePayments("SUPPLIER_BILL",item.id).sumOf{it.principalPaise}
            val status=if(principal==item.amountPaise)"PAID" else if(principal>0)"PARTIALLY_PAID" else "UNPAID"
            if(item.paidPaise!=principal||item.status!=status)dao.updateBillPayment(item.id,principal,status,now)
        }
        dao.allLoansForSync().filter{it.archivedAt==null}.forEach { item ->
            val payments=dao.activePayments("PLEDGED_LOAN",item.id);val principal=payments.sumOf{it.principalPaise};val interest=payments.sumOf{it.interestPaise}
            val status=if(principal==item.principalPaise)"CLOSED" else if(principal>0||interest>0)"PARTIALLY_REPAID" else "ACTIVE"
            if(item.principalPaidPaise!=principal||item.interestPaidPaise!=interest||item.status!=status)dao.updateLoanPayment(item.id,principal,interest,status,now)
        }
        dao.allCreditsForSync().filter{it.archivedAt==null}.forEach { item ->
            val payments=dao.activePayments("CUSTOMER_CREDIT",item.id);val principal=payments.sumOf{it.principalPaise};val interest=payments.sumOf{it.interestPaise}
            val status=if(principal==item.originalAmountPaise)"PAID" else if(principal>0||interest>0)"PARTIALLY_PAID" else "OPEN"
            if(item.principalPaidPaise!=principal||item.interestPaidPaise!=interest||item.status!=status)dao.updateCreditPayment(item.id,principal,interest,status,now)
        }
    }

    private suspend fun bindToShop(shopId:String){
        val bound=preferences.getString("shop_id",null)
        if(bound==shopId)return
        check(bound==null){"This installation is already linked to a different shop. Restore or clear its local data before switching shops."}
        preferences.edit().putString("shop_id",shopId).commit()
    }
}
