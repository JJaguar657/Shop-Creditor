package com.shopcreditor.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities=[FirmEntity::class,SupplierBillEntity::class,BorrowerEntity::class,PledgedLoanEntity::class,CustomerEntity::class,CustomerCreditEntity::class,PaymentEntity::class,InterestRecordEntity::class,ReminderEntity::class,AttachmentEntity::class,ShopSettingsEntity::class,BackupMetadataEntity::class],version=3,exportSchema=true)
abstract class AppDatabase:RoomDatabase(){ abstract fun dao():AppDao
    companion object {
        const val NAME="shop_creditor.db"
        val MIGRATION_1_2=object:Migration(1,2){ override fun migrate(db:SupportSQLiteDatabase){
            db.execSQL("CREATE TABLE IF NOT EXISTS `backup_metadata` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `destination` TEXT NOT NULL, `formatVersion` INTEGER NOT NULL, `databaseVersion` INTEGER NOT NULL, `sizeBytes` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `successful` INTEGER NOT NULL, `remoteId` TEXT, PRIMARY KEY(`id`))")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_metadata_createdAt` ON `backup_metadata` (`createdAt`)")
        }}
        val MIGRATION_2_3=object:Migration(2,3){override fun migrate(db:SupportSQLiteDatabase){db.execSQL("ALTER TABLE `customer_credits` ADD COLUMN `creditDate` INTEGER NOT NULL DEFAULT 0");db.execSQL("UPDATE `customer_credits` SET `creditDate`=`createdAt` WHERE `creditDate`=0")}}
    }
}
