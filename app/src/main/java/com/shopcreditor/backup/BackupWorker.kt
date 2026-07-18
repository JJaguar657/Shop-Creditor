package com.shopcreditor.backup

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.shopcreditor.domain.*
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltWorker class BackupWorker @AssistedInject constructor(@Assisted context:Context,@Assisted params:WorkerParameters):CoroutineWorker(context,params){ override suspend fun doWork():Result = Result.failure(workDataOf("reason" to "Cloud provider/account must be configured explicitly")) }
class WorkManagerBackupScheduler @Inject constructor(private val workManager:WorkManager):BackupScheduler {
    override fun schedule(frequency:BackupFrequency){val days=if(frequency==BackupFrequency.DAILY)1L else 7L;val request=PeriodicWorkRequestBuilder<BackupWorker>(days,TimeUnit.DAYS).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build()).build();workManager.enqueueUniquePeriodicWork(NAME,ExistingPeriodicWorkPolicy.UPDATE,request)}
    override fun cancel(){workManager.cancelUniqueWork(NAME)};private companion object{const val NAME="encrypted-cloud-backup"}
}
