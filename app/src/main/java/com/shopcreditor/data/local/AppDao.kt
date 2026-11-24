package com.shopcreditor.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao interface AppDao {
    @Query("SELECT * FROM firms WHERE archivedAt IS NULL ORDER BY name") fun observeFirms():Flow<List<FirmEntity>>
    @Query("SELECT * FROM supplier_bills WHERE archivedAt IS NULL ORDER BY dueAt") fun observeAllBills():Flow<List<SupplierBillEntity>>
    @Query("SELECT * FROM supplier_bills WHERE firmId=:firmId AND archivedAt IS NULL ORDER BY dueAt") fun observeBills(firmId:String):Flow<List<SupplierBillEntity>>
    @Query("SELECT * FROM borrowers WHERE archivedAt IS NULL ORDER BY name") fun observeBorrowers():Flow<List<BorrowerEntity>>
    @Query("SELECT * FROM pledged_loans WHERE archivedAt IS NULL ORDER BY expectedRepaymentAt") fun observeLoans():Flow<List<PledgedLoanEntity>>
    @Query("SELECT * FROM customers WHERE archivedAt IS NULL ORDER BY name") fun observeCustomers():Flow<List<CustomerEntity>>
    @Query("SELECT * FROM customer_credits WHERE archivedAt IS NULL ORDER BY dueAt") fun observeAllCredits():Flow<List<CustomerCreditEntity>>
    @Query("SELECT * FROM customer_credits WHERE customerId=:customerId AND archivedAt IS NULL ORDER BY createdAt") fun observeCredits(customerId:String):Flow<List<CustomerCreditEntity>>
    @Query("SELECT * FROM payments WHERE parentType=:type AND parentId=:id AND archivedAt IS NULL ORDER BY paidAt DESC") fun observePayments(type:String,id:String):Flow<List<PaymentEntity>>
    @Query("SELECT * FROM payments WHERE archivedAt IS NULL ORDER BY paidAt") fun observeAllPayments():Flow<List<PaymentEntity>>
    @Query("SELECT * FROM reminders WHERE enabled=1 AND completedAt IS NULL ORDER BY scheduledAt") fun observeUpcomingReminders():Flow<List<ReminderEntity>>
    @Query("SELECT * FROM reminders WHERE parentType='CUSTOMER_CREDIT' AND repeatType='EVERY_30_DAYS' AND enabled=1 AND completedAt IS NULL") suspend fun activeRecurringCreditReminders():List<ReminderEntity>
    @Query("SELECT * FROM backup_metadata ORDER BY createdAt DESC LIMIT 1") fun observeLastBackup():Flow<BackupMetadataEntity?>
    @Query("SELECT * FROM worker_profiles WHERE active=1 ORDER BY displayName") fun observeWorkers():Flow<List<WorkerProfileEntity>>
    @Query("SELECT * FROM worker_attendance WHERE archivedAt IS NULL ORDER BY attendanceDate DESC") fun observeWorkerAttendance():Flow<List<WorkerAttendanceEntity>>
    @Query("SELECT * FROM worker_credits WHERE archivedAt IS NULL ORDER BY takenAt DESC") fun observeWorkerCredits():Flow<List<WorkerCreditEntity>>
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertFirm(value:FirmEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertBill(value:SupplierBillEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertBorrower(value:BorrowerEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertLoan(value:PledgedLoanEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertCustomer(value:CustomerEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertCredit(value:CustomerCreditEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertPayment(value:PaymentEntity)
    @Update suspend fun updatePayment(value:PaymentEntity)
    @Update suspend fun updateFirm(value:FirmEntity)
    @Update suspend fun updateBill(value:SupplierBillEntity)
    @Update suspend fun updateBorrower(value:BorrowerEntity)
    @Update suspend fun updateLoan(value:PledgedLoanEntity)
    @Update suspend fun updateCustomer(value:CustomerEntity)
    @Query("UPDATE customers SET ledgerNumber='CUST-' || upper(substr(replace(id,'-',''),1,8)),updatedAt=:now WHERE ledgerNumber IS NULL OR trim(ledgerNumber)='' ") suspend fun assignMissingCustomerLedgerNumbers(now:Long)
    @Update suspend fun updateCredit(value:CustomerCreditEntity)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveReminder(value:ReminderEntity)
    @Query("UPDATE reminders SET enabled=0,completedAt=:now,updatedAt=:now WHERE id=:id") suspend fun disableReminder(id:String,now:Long)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun saveSettings(value:ShopSettingsEntity)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun insertBackupMetadata(value:BackupMetadataEntity)
    @Upsert suspend fun saveWorker(value:WorkerProfileEntity)
    @Upsert suspend fun saveAttendance(value:WorkerAttendanceEntity)
    @Upsert suspend fun saveWorkerCredit(value:WorkerCreditEntity)
    @Query("UPDATE worker_attendance SET approved=1,updatedAt=:now WHERE id=:id") suspend fun approveAttendance(id:String,now:Long)
    @Query("UPDATE worker_credits SET approved=1,updatedAt=:now WHERE id=:id") suspend fun approveWorkerCredit(id:String,now:Long)
    @Query("SELECT * FROM supplier_bills WHERE id=:id") suspend fun bill(id:String):SupplierBillEntity?
    @Query("UPDATE supplier_bills SET paidPaise=:paid,status=:status,updatedAt=:now WHERE id=:id") suspend fun updateBillPayment(id:String,paid:Long,status:String,now:Long)
    @Query("SELECT * FROM customer_credits WHERE id=:id") suspend fun credit(id:String):CustomerCreditEntity?
    @Query("UPDATE customer_credits SET principalPaidPaise=:principal,interestPaidPaise=:interest,status=:status,updatedAt=:now WHERE id=:id") suspend fun updateCreditPayment(id:String,principal:Long,interest:Long,status:String,now:Long)
    @Query("SELECT * FROM pledged_loans WHERE id=:id") suspend fun loan(id:String):PledgedLoanEntity?
    @Query("UPDATE pledged_loans SET principalPaidPaise=:principal,interestPaidPaise=:interest,status=:status,updatedAt=:now WHERE id=:id") suspend fun updateLoanPayment(id:String,principal:Long,interest:Long,status:String,now:Long)
    @Query("SELECT * FROM shop_settings WHERE singletonId=1") fun observeSettings():Flow<ShopSettingsEntity?>
    @Query("UPDATE firms SET archivedAt=:now,updatedAt=:now WHERE id=:id") suspend fun archiveFirm(id:String,now:Long)
    @Query("UPDATE supplier_bills SET archivedAt=:now,updatedAt=:now WHERE id=:id") suspend fun archiveBill(id:String,now:Long)
    @Query("UPDATE borrowers SET archivedAt=:now,updatedAt=:now WHERE id=:id") suspend fun archiveBorrower(id:String,now:Long)
    @Query("UPDATE pledged_loans SET archivedAt=:now,updatedAt=:now WHERE id=:id") suspend fun archiveLoan(id:String,now:Long)
    @Query("UPDATE customers SET archivedAt=:now,updatedAt=:now WHERE id=:id") suspend fun archiveCustomer(id:String,now:Long)
    @Query("UPDATE customer_credits SET archivedAt=:now,updatedAt=:now WHERE id=:id") suspend fun archiveCredit(id:String,now:Long)
    @Query("UPDATE payments SET archivedAt=:now,updatedAt=:now WHERE id=:id") suspend fun archivePayment(id:String,now:Long)
    @Query("UPDATE payments SET archivedAt=:now,updatedAt=:now WHERE parentType=:type AND parentId=:parentId AND archivedAt IS NULL") suspend fun archivePaymentsForParent(type:String,parentId:String,now:Long)
    @Query("UPDATE reminders SET enabled=0,completedAt=:now,updatedAt=:now WHERE parentType=:type AND parentId=:parentId AND completedAt IS NULL") suspend fun archiveRemindersForParent(type:String,parentId:String,now:Long)
    @Query("SELECT * FROM payments WHERE parentType=:type AND parentId=:parentId AND archivedAt IS NULL") suspend fun activePayments(type:String,parentId:String):List<PaymentEntity>
    @Query("SELECT * FROM firms") suspend fun allFirmsForSync():List<FirmEntity>
    @Query("SELECT * FROM supplier_bills") suspend fun allBillsForSync():List<SupplierBillEntity>
    @Query("SELECT * FROM borrowers") suspend fun allBorrowersForSync():List<BorrowerEntity>
    @Query("SELECT * FROM pledged_loans") suspend fun allLoansForSync():List<PledgedLoanEntity>
    @Query("SELECT * FROM customers") suspend fun allCustomersForSync():List<CustomerEntity>
    @Query("SELECT * FROM customer_credits") suspend fun allCreditsForSync():List<CustomerCreditEntity>
    @Query("SELECT * FROM payments") suspend fun allPaymentsForSync():List<PaymentEntity>
    @Query("SELECT * FROM reminders") suspend fun allRemindersForSync():List<ReminderEntity>
    @Query("SELECT * FROM shop_settings") suspend fun allSettingsForSync():List<ShopSettingsEntity>
    @Query("SELECT * FROM interest_records") suspend fun allInterestRecordsForSync():List<InterestRecordEntity>
    @Query("SELECT * FROM attachments") suspend fun allAttachmentsForSync():List<AttachmentEntity>
    @Query("SELECT * FROM backup_metadata") suspend fun allBackupMetadataForSync():List<BackupMetadataEntity>
    @Query("SELECT * FROM worker_profiles") suspend fun allWorkersForSync():List<WorkerProfileEntity>
    @Query("SELECT * FROM worker_attendance") suspend fun allWorkerAttendanceForSync():List<WorkerAttendanceEntity>
    @Query("SELECT * FROM worker_credits") suspend fun allWorkerCreditsForSync():List<WorkerCreditEntity>
    @Query("SELECT (SELECT COUNT(*) FROM firms)+(SELECT COUNT(*) FROM borrowers)+(SELECT COUNT(*) FROM customers)") suspend fun accountCount():Int
    @Upsert suspend fun syncFirms(values:List<FirmEntity>)
    @Upsert suspend fun syncBills(values:List<SupplierBillEntity>)
    @Upsert suspend fun syncBorrowers(values:List<BorrowerEntity>)
    @Upsert suspend fun syncLoans(values:List<PledgedLoanEntity>)
    @Upsert suspend fun syncCustomers(values:List<CustomerEntity>)
    @Upsert suspend fun syncCredits(values:List<CustomerCreditEntity>)
    @Upsert suspend fun syncPayments(values:List<PaymentEntity>)
    @Upsert suspend fun syncReminders(values:List<ReminderEntity>)
    @Upsert suspend fun syncSettings(values:List<ShopSettingsEntity>)
    @Upsert suspend fun syncInterestRecords(values:List<InterestRecordEntity>)
    @Upsert suspend fun syncAttachments(values:List<AttachmentEntity>)
    @Upsert suspend fun syncBackupMetadata(values:List<BackupMetadataEntity>)
    @Upsert suspend fun syncWorkers(values:List<WorkerProfileEntity>)
    @Upsert suspend fun syncWorkerAttendance(values:List<WorkerAttendanceEntity>)
    @Upsert suspend fun syncWorkerCredits(values:List<WorkerCreditEntity>)
}
