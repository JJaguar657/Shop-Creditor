package com.shopcreditor.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.shopcreditor.data.local.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import com.shopcreditor.security.DatabaseKeyManager
import com.shopcreditor.security.EncryptedDatabaseMigrator

@Module @InstallIn(SingletonComponent::class) object StorageModule {
    @Provides @Singleton fun database(@ApplicationContext context:Context):AppDatabase {
        val key=DatabaseKeyManager(context).getOrCreate()
        EncryptedDatabaseMigrator.recoverEncryptedToRoomPlaintext(context,key)
        key.fill(0)
        return Room.databaseBuilder(context,AppDatabase::class.java,AppDatabase.NAME)
            .addMigrations(AppDatabase.MIGRATION_1_2,AppDatabase.MIGRATION_2_3,AppDatabase.MIGRATION_3_4,AppDatabase.MIGRATION_4_5,AppDatabase.MIGRATION_5_6,AppDatabase.MIGRATION_6_7).build()
    }
    @Provides fun dao(db:AppDatabase):AppDao=db.dao()
    @Provides @Singleton fun workManager(@ApplicationContext context:Context):WorkManager=WorkManager.getInstance(context)
}
