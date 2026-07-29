package com.shopcreditor.ui

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.shopcreditor.data.local.ReminderEntity
import com.shopcreditor.data.local.AppDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import java.math.BigDecimal
import javax.inject.Inject
import kotlinx.coroutines.flow.first

class ReminderScheduler @Inject constructor(@ApplicationContext private val context:Context){
    fun schedule(value:ReminderEntity){
        val delay=(value.scheduledAt-System.currentTimeMillis()).coerceAtLeast(0)
        val data=workDataOf("id" to value.id,"parentType" to value.parentType,"parentId" to value.parentId,"title" to value.parentType.replace('_',' '),"message" to (value.message?:"A payment is due"))
        val workName="reminder-${value.id}"
        if(value.repeatType=="EVERY_30_DAYS"){
            val request=PeriodicWorkRequestBuilder<ReminderWorker>(30,TimeUnit.DAYS).setInitialDelay(delay,TimeUnit.MILLISECONDS).setInputData(data).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(workName,ExistingPeriodicWorkPolicy.UPDATE,request)
        }else{
            val request=OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delay,TimeUnit.MILLISECONDS).setInputData(data).build()
            WorkManager.getInstance(context).enqueueUniqueWork(workName,ExistingWorkPolicy.REPLACE,request)
        }
    }
    fun cancel(id:String)=WorkManager.getInstance(context).cancelUniqueWork("reminder-$id")
}
@HiltWorker class ReminderWorker @AssistedInject constructor(@Assisted private val context:Context,@Assisted params:WorkerParameters,private val dao:AppDao):CoroutineWorker(context,params){
    override suspend fun doWork():Result{
        var message=inputData.getString("message")?:"Payment reminder"
        if(inputData.getString("parentType")=="CUSTOMER_CREDIT"){
            val credit=dao.credit(inputData.getString("parentId")?:return Result.success())?:return Result.success()
            val remaining=(credit.originalAmountPaise-credit.principalPaidPaise).coerceAtLeast(0)
            if(credit.archivedAt!=null||remaining==0L||credit.status=="PAID")return Result.success()
            message="Customer credit due: ₹${BigDecimal.valueOf(remaining,2).toPlainString()} remaining"
        }
        val manager=context.getSystemService(NotificationManager::class.java);manager.createNotificationChannel(NotificationChannel(CHANNEL,"Payment reminders",NotificationManager.IMPORTANCE_HIGH));if(ActivityCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return Result.success();val notification=NotificationCompat.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(inputData.getString("title")?:"Shop Creditor").setContentText(message).setAutoCancel(true).build();manager.notify(inputData.getString("id").hashCode(),notification);return Result.success()
    }
    private companion object{const val CHANNEL="payment_reminders"}
}

class WeeklyReportScheduler @Inject constructor(@ApplicationContext private val context:Context){fun enable(){val request=PeriodicWorkRequestBuilder<WeeklyReportWorker>(7,TimeUnit.DAYS).setInitialDelay(1,TimeUnit.DAYS).build();WorkManager.getInstance(context).enqueueUniquePeriodicWork("weekly-report",ExistingPeriodicWorkPolicy.UPDATE,request)};fun disable(){WorkManager.getInstance(context).cancelUniqueWork("weekly-report")}}
@HiltWorker class WeeklyReportWorker @AssistedInject constructor(@Assisted private val context:Context,@Assisted params:WorkerParameters,private val dao:AppDao):CoroutineWorker(context,params){override suspend fun doWork():Result{val bills=dao.observeAllBills().first();val loans=dao.observeLoans().first();val credits=dao.observeAllCredits().first();val overdue=bills.count{it.dueAt!=null&&it.dueAt<System.currentTimeMillis()&&it.status!="PAID"}+loans.count{it.expectedRepaymentAt!=null&&it.expectedRepaymentAt<System.currentTimeMillis()&&it.status!="CLOSED"}+credits.count{it.dueAt!=null&&it.dueAt<System.currentTimeMillis()&&it.status!="PAID"};val outstanding=bills.sumOf{it.amountPaise-it.paidPaise}+loans.sumOf{it.principalPaise-it.principalPaidPaise}+credits.sumOf{it.originalAmountPaise-it.principalPaidPaise};val manager=context.getSystemService(NotificationManager::class.java);manager.createNotificationChannel(NotificationChannel("weekly_reports","Weekly reports",NotificationManager.IMPORTANCE_DEFAULT));if(ActivityCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)manager.notify(7,NotificationCompat.Builder(context,"weekly_reports").setSmallIcon(android.R.drawable.ic_menu_week).setContentTitle("Weekly Shop Creditor summary").setContentText("Outstanding ₹${BigDecimal.valueOf(outstanding,2).toPlainString()} • $overdue overdue").setAutoCancel(true).build());return Result.success()}}
