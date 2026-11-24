package com.shopcreditor.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities=[FirmEntity::class,SupplierBillEntity::class,BorrowerEntity::class,PledgedLoanEntity::class,CustomerEntity::class,CustomerCreditEntity::class,PaymentEntity::class,InterestRecordEntity::class,ReminderEntity::class,AttachmentEntity::class,ShopSettingsEntity::class,BackupMetadataEntity::class,WorkerProfileEntity::class,WorkerAttendanceEntity::class,WorkerCreditEntity::class],version=7,exportSchema=true)
abstract class AppDatabase:RoomDatabase(){ abstract fun dao():AppDao
    companion object {
        const val NAME="shop_creditor.db"
        const val VERSION=7
        val MIGRATION_1_2=object:Migration(1,2){ override fun migrate(db:SupportSQLiteDatabase){
            db.execSQL("CREATE TABLE IF NOT EXISTS `backup_metadata` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `destination` TEXT NOT NULL, `formatVersion` INTEGER NOT NULL, `databaseVersion` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `successful` INTEGER NOT NULL, `remoteId` TEXT, PRIMARY KEY(`id`))")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_metadata_createdAt` ON `backup_metadata` (`createdAt`)")
        }}
        val MIGRATION_2_3=object:Migration(2,3){override fun migrate(db:SupportSQLiteDatabase){db.execSQL("ALTER TABLE `customer_credits` ADD COLUMN `creditDate` INTEGER NOT NULL DEFAULT 0");db.execSQL("UPDATE `customer_credits` SET `creditDate`=`createdAt` WHERE `creditDate`=0")}}
        val MIGRATION_3_4=object:Migration(3,4){override fun migrate(db:SupportSQLiteDatabase){
            db.execSQL("ALTER TABLE `firms` ADD COLUMN `mobile2` TEXT")
            db.execSQL("ALTER TABLE `firms` ADD COLUMN `mobile3` TEXT")
            db.execSQL("ALTER TABLE `borrowers` ADD COLUMN `mobile2` TEXT")
            db.execSQL("ALTER TABLE `borrowers` ADD COLUMN `mobile3` TEXT")
            db.execSQL("ALTER TABLE `customers` ADD COLUMN `mobile2` TEXT")
            db.execSQL("ALTER TABLE `customers` ADD COLUMN `mobile3` TEXT")
        }}
        val MIGRATION_4_5=object:Migration(4,5){override fun migrate(db:SupportSQLiteDatabase){
            db.execSQL("CREATE TABLE IF NOT EXISTS `worker_profiles` (`workerUid` TEXT NOT NULL, `displayName` TEXT NOT NULL, `email` TEXT, `monthlySalaryPaise` INTEGER NOT NULL, `active` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`workerUid`))")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_worker_profiles_displayName` ON `worker_profiles` (`displayName`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_worker_profiles_active` ON `worker_profiles` (`active`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `worker_attendance` (`id` TEXT NOT NULL, `workerUid` TEXT NOT NULL, `attendanceDate` INTEGER NOT NULL, `status` TEXT NOT NULL, `note` TEXT, `submittedByUid` TEXT NOT NULL, `approved` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `archivedAt` INTEGER, PRIMARY KEY(`id`))")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_worker_attendance_workerUid_attendanceDate` ON `worker_attendance` (`workerUid`,`attendanceDate`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_worker_attendance_attendanceDate` ON `worker_attendance` (`attendanceDate`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_worker_attendance_approved` ON `worker_attendance` (`approved`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `worker_credits` (`id` TEXT NOT NULL, `workerUid` TEXT NOT NULL, `type` TEXT NOT NULL, `description` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `takenAt` INTEGER NOT NULL, `submittedByUid` TEXT NOT NULL, `approved` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `archivedAt` INTEGER, PRIMARY KEY(`id`))")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_worker_credits_workerUid` ON `worker_credits` (`workerUid`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_worker_credits_takenAt` ON `worker_credits` (`takenAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_worker_credits_approved` ON `worker_credits` (`approved`)")
        }}
        val MIGRATION_5_6=object:Migration(5,6){override fun migrate(db:SupportSQLiteDatabase){
            db.execSQL("ALTER TABLE `customers` ADD COLUMN `ledgerNumber` TEXT")
            db.execSQL("UPDATE `customers` SET `ledgerNumber`='CUST-' || upper(substr(replace(`id`,'-',''),1,8)) WHERE `ledgerNumber` IS NULL OR trim(`ledgerNumber`)=''")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_customers_ledgerNumber` ON `customers` (`ledgerNumber`)")
        }}
        val MIGRATION_6_7=object:Migration(6,7){override fun migrate(db:SupportSQLiteDatabase){
            db.execSQL("ALTER TABLE `customers` ADD COLUMN `village` TEXT")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_customers_village` ON `customers` (`village`)")
        }}
    }
}
