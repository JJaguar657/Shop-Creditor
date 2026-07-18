# Room, Hilt, WorkManager and Compose publish their required consumer rules.
# Preserve database entity field names used by exported schemas and migration diagnostics.
-keepclassmembers class com.shopcreditor.data.local.** {
    <fields>;
}

# Keep workers instantiated through the Hilt WorkerFactory.
-keep class com.shopcreditor.backup.BackupWorker { *; }
-keep class com.shopcreditor.ui.ReminderWorker { *; }
-keep class com.shopcreditor.ui.WeeklyReportWorker { *; }
