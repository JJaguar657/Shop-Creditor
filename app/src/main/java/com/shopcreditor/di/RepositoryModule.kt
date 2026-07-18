package com.shopcreditor.di

import com.shopcreditor.backup.LocalBackupRepository
import com.shopcreditor.backup.WorkManagerBackupScheduler
import com.shopcreditor.data.repository.RoomRecordsRepository
import com.shopcreditor.domain.BackupRepository
import com.shopcreditor.domain.BackupScheduler
import com.shopcreditor.domain.RecordsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module @InstallIn(SingletonComponent::class) abstract class RepositoryModule {
    @Binds @Singleton abstract fun records(value:RoomRecordsRepository):RecordsRepository
    @Binds @Singleton abstract fun backups(value:LocalBackupRepository):BackupRepository
    @Binds @Singleton abstract fun backupScheduler(value:WorkManagerBackupScheduler):BackupScheduler
}
