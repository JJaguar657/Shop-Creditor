package com.shopcreditor.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao interface AppDao {
    @Query("SELECT * FROM firms WHERE archivedAt IS NULL ORDER BY name") fun observeFirms():Flow<List<FirmEntity>>
    @Query("SELECT * FROM supplier_bills WHERE firmId=:firmId AND archivedAt IS NULL ORDER BY dueAt") fun observeBills(firmId:String):Flow<List<SupplierBillEntity>>
    @Query("SELECT * FROM pledged_loans WHERE archivedAt IS NULL ORDER BY expectedRepaymentAt") fun observeLoans():Flow<List<PledgedLoanEntity>>
    @Query("SELECT * FROM customer_credits WHERE customerId=:customerId AND archivedAt IS NULL ORDER BY createdAt") fun observeCredits(customerId:String):Flow<List<CustomerCreditEntity>>
    @Query("SELECT * FROM payments WHERE parentType=:type AND parentId=:id AND archivedAt IS NULL ORDER BY paidAt DESC") fun observePayments(type:String,id:String):Flow<List<PaymentEntity>>
    @Query("SELECT * FROM reminders WHERE enabled=1 AND completedAt IS NULL ORDER BY scheduledAt") fun observeUpcomingReminders():Flow<List<ReminderEntity>>
    @Query("SELECT * FROM backup_metadata ORDER BY createdAt DESC LIMIT 1") fun observeLastBackup():Flow<BackupMetadataEntity?>
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertFirm(value:FirmEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertBill(value:SupplierBillEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertBorrower(value:BorrowerEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertLoan(value:PledgedLoanEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertCustomer(value:CustomerEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertCredit(value:CustomerCreditEntity)
    @Insert(onConflict=OnConflictStrategy.ABORT) suspend fun insertPayment(value:PaymentEntity)
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun insertBackupMetadata(value:BackupMetadataEntity)
    @Query("SELECT * FROM supplier_bills WHERE id=:id") suspend fun bill(id:String):SupplierBillEntity?
    @Query("UPDATE supplier_bills SET paidPaise=:paid,status=:status,updatedAt=:now WHERE id=:id") suspend fun updateBillPayment(id:String,paid:Long,status:String,now:Long)
    @Query("SELECT * FROM customer_credits WHERE id=:id") suspend fun credit(id:String):CustomerCreditEntity?
    @Query("UPDATE customer_credits SET principalPaidPaise=:principal,interestPaidPaise=:interest,status=:status,updatedAt=:now WHERE id=:id") suspend fun updateCreditPayment(id:String,principal:Long,interest:Long,status:String,now:Long)
}
