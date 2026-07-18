package com.shopcreditor.domain

import android.net.Uri
import com.shopcreditor.data.local.*
import kotlinx.coroutines.flow.Flow

interface RecordsRepository { fun firms():Flow<List<FirmEntity>>; fun bills(firmId:String):Flow<List<SupplierBillEntity>>; suspend fun recordBillPayment(payment:PaymentEntity) }
enum class BackupFrequency { DAILY,WEEKLY }
data class CloudBackup(val id:String,val name:String,val createdAt:Long,val sizeBytes:Long)
interface BackupRepository { fun lastBackup():Flow<BackupMetadataEntity?>; suspend fun exportTo(uri:Uri,passphrase:CharArray):BackupMetadataEntity; suspend fun restoreFrom(uri:Uri,passphrase:CharArray):BackupMetadataEntity }
interface CloudBackupProvider { suspend fun connect(); suspend fun upload(encryptedBackup:ByteArray,name:String):CloudBackup; suspend fun list():List<CloudBackup>; suspend fun download(id:String):ByteArray }
interface BackupScheduler { fun schedule(frequency:BackupFrequency); fun cancel() }
