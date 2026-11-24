package com.shopcreditor.data.local

import androidx.room.*

interface Timestamped { val createdAt: Long; val updatedAt: Long }

@Entity(tableName="firms", indices=[Index(value=["name"]), Index(value=["mobile"])])
data class FirmEntity(@PrimaryKey val id:String, val name:String, val contactPerson:String?=null, val mobile:String?=null, val address:String?=null, val gstNumber:String?=null, val notes:String?=null, override val createdAt:Long, override val updatedAt:Long, val archivedAt:Long?=null,val mobile2:String?=null,val mobile3:String?=null):Timestamped

@Entity(tableName="supplier_bills", foreignKeys=[ForeignKey(entity=FirmEntity::class,parentColumns=["id"],childColumns=["firmId"],onDelete=ForeignKey.RESTRICT)], indices=[Index("firmId"),Index(value=["billNumber"]),Index("dueAt"),Index("status")])
data class SupplierBillEntity(@PrimaryKey val id:String,val firmId:String,val billNumber:String,val billDate:Long,val amountPaise:Long,val paidPaise:Long=0,val dueAt:Long?,val status:String,val notes:String?=null,override val createdAt:Long,override val updatedAt:Long,val archivedAt:Long?=null):Timestamped

@Entity(tableName="borrowers",indices=[Index("name"),Index("mobile")])
data class BorrowerEntity(@PrimaryKey val id:String,val name:String,val mobile:String?=null,val address:String?=null,val identityType:String?=null,val identityNumber:String?=null,val notes:String?=null,override val createdAt:Long,override val updatedAt:Long,val archivedAt:Long?=null,val mobile2:String?=null,val mobile3:String?=null):Timestamped

@Entity(tableName="pledged_loans",foreignKeys=[ForeignKey(entity=BorrowerEntity::class,parentColumns=["id"],childColumns=["borrowerId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("borrowerId"),Index(value=["referenceNumber"],unique=true),Index("expectedRepaymentAt"),Index("status")])
data class PledgedLoanEntity(@PrimaryKey val id:String,val borrowerId:String,val referenceNumber:String,val assetName:String,val assetDescription:String?=null,val principalPaise:Long,val principalPaidPaise:Long=0,val interestPaidPaise:Long=0,val rateBasisPoints:Long=0,val interestType:String,val ratePeriod:String,val startedAt:Long,val expectedRepaymentAt:Long?,val status:String,val notes:String?=null,override val createdAt:Long,override val updatedAt:Long,val archivedAt:Long?=null):Timestamped

@Entity(tableName="customers",indices=[Index("name"),Index("mobile"),Index(value=["ledgerNumber"],unique=true),Index("village")])
data class CustomerEntity(@PrimaryKey val id:String,val name:String,val mobile:String?=null,val address:String?=null,val creditLimitPaise:Long?=null,val openingBalancePaise:Long=0,val notes:String?=null,override val createdAt:Long,override val updatedAt:Long,val archivedAt:Long?=null,val mobile2:String?=null,val mobile3:String?=null,val ledgerNumber:String?=null,val village:String?=null):Timestamped

@Entity(tableName="customer_credits",foreignKeys=[ForeignKey(entity=CustomerEntity::class,parentColumns=["id"],childColumns=["customerId"],onDelete=ForeignKey.RESTRICT)],indices=[Index("customerId"),Index("referenceNumber"),Index("dueAt"),Index("status")])
data class CustomerCreditEntity(@PrimaryKey val id:String,val customerId:String,val referenceNumber:String?,val description:String,val originalAmountPaise:Long,val principalPaidPaise:Long=0,val interestPaidPaise:Long=0,val rateBasisPoints:Long=0,val interestType:String="NONE",val creditDate:Long,val interestStartedAt:Long?,val dueAt:Long?,val status:String,val notes:String?=null,override val createdAt:Long,override val updatedAt:Long,val archivedAt:Long?=null):Timestamped

@Entity(tableName="payments",indices=[Index(value=["parentType","parentId"]),Index("paidAt"),Index("referenceNumber")])
data class PaymentEntity(@PrimaryKey val id:String,val parentType:String,val parentId:String,val paidAt:Long,val amountPaise:Long,val principalPaise:Long,val interestPaise:Long,val method:String,val referenceNumber:String?=null,val notes:String?=null,override val createdAt:Long,override val updatedAt:Long=createdAt,val archivedAt:Long?=null):Timestamped

@Entity(tableName="interest_records",indices=[Index(value=["parentType","parentId"]),Index("calculatedThrough")])
data class InterestRecordEntity(@PrimaryKey val id:String,val parentType:String,val parentId:String,val fromAt:Long,val calculatedThrough:Long,val principalPaise:Long,val rateBasisPoints:Long,val ratePeriod:String,val accruedPaise:Long,val roundingMode:String,val createdAt:Long)

@Entity(tableName="reminders",indices=[Index(value=["parentType","parentId"]),Index("scheduledAt"),Index("enabled")])
data class ReminderEntity(@PrimaryKey val id:String,val parentType:String,val parentId:String,val scheduledAt:Long,val repeatType:String,val advanceMinutes:Long=0,val message:String?=null,val enabled:Boolean=true,val completedAt:Long?=null,val createdAt:Long,val updatedAt:Long)

@Entity(tableName="attachments",indices=[Index(value=["parentType","parentId"])])
data class AttachmentEntity(@PrimaryKey val id:String,val parentType:String,val parentId:String,val displayName:String,val mimeType:String,val privatePath:String,val sizeBytes:Long,val sha256:String,val createdAt:Long)

@Entity(tableName="shop_settings") data class ShopSettingsEntity(@PrimaryKey val singletonId:Int=1,val shopName:String="",val ownerName:String="",val currencyCode:String="INR",val dateFormat:String="dd/MM/yyyy",val updatedAt:Long)
@Entity(tableName="backup_metadata",indices=[Index("createdAt")]) data class BackupMetadataEntity(@PrimaryKey val id:String,val createdAt:Long,val destination:String,val formatVersion:Int,val databaseVersion:Int,val sizeBytes:Long,val sha256:String,val successful:Boolean,val remoteId:String?=null)

@Entity(tableName="worker_profiles",indices=[Index("displayName"),Index("active")])
data class WorkerProfileEntity(@PrimaryKey val workerUid:String,val displayName:String,val email:String?=null,val monthlySalaryPaise:Long,val active:Boolean=true,override val createdAt:Long,override val updatedAt:Long):Timestamped

@Entity(tableName="worker_attendance",indices=[Index(value=["workerUid","attendanceDate"],unique=true),Index("attendanceDate"),Index("approved")])
data class WorkerAttendanceEntity(@PrimaryKey val id:String,val workerUid:String,val attendanceDate:Long,val status:String,val note:String?=null,val submittedByUid:String,val approved:Boolean=false,override val createdAt:Long,override val updatedAt:Long,val archivedAt:Long?=null):Timestamped

@Entity(tableName="worker_credits",indices=[Index("workerUid"),Index("takenAt"),Index("approved")])
data class WorkerCreditEntity(@PrimaryKey val id:String,val workerUid:String,val type:String,val description:String,val amountPaise:Long,val takenAt:Long,val submittedByUid:String,val approved:Boolean=false,override val createdAt:Long,override val updatedAt:Long,val archivedAt:Long?=null):Timestamped
