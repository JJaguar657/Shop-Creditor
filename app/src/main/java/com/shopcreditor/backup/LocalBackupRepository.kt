package com.shopcreditor.backup

import android.content.Context
import android.net.Uri
import androidx.room.RoomDatabase
import com.shopcreditor.data.local.*
import com.shopcreditor.domain.BackupRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import javax.inject.Inject
import com.shopcreditor.security.DatabaseKeyManager
import com.shopcreditor.security.EncryptedDatabaseMigrator

class LocalBackupRepository @Inject constructor(@ApplicationContext private val context:Context,private val db:AppDatabase):BackupRepository {
    private val dao=db.dao(); override fun lastBackup():Flow<BackupMetadataEntity?> = dao.observeLastBackup()
    override suspend fun exportTo(uri:Uri,passphrase:CharArray)=withContext(Dispatchers.IO){
        try {
            checkpoint()
            val source=context.getDatabasePath(AppDatabase.NAME)
            val snapshot=File(context.cacheDir,"backup-${UUID.randomUUID()}.db")
            val key=DatabaseKeyManager(context).getOrCreate()
            try {
                EncryptedDatabaseMigrator.exportPlaintext(source,snapshot,key)
                val encrypted=BackupCrypto.encrypt(snapshot.readBytes(),passphrase,AppDatabase.VERSION)
                context.contentResolver.openOutputStream(uri,"w")!!.use{it.write(encrypted)}
                metadata("LOCAL",encrypted,null).also{dao.insertBackupMetadata(it)}
            } finally { key.fill(0);snapshot.delete() }
        } finally { passphrase.fill('\u0000') }
    }
    override suspend fun restoreFrom(uri:Uri,passphrase:CharArray)=withContext(Dispatchers.IO){
        try {
            val encrypted=context.contentResolver.openInputStream(uri)!!.use{it.readBytes()}
            val plain=BackupCrypto.decrypt(encrypted,passphrase,AppDatabase.VERSION)
            require(plain.size>=16&&plain.copyOfRange(0,16).decodeToString().startsWith("SQLite format 3")){"Invalid SQLite payload"}
            val plaintext=File(context.cacheDir,"restore-${UUID.randomUUID()}.db").apply{writeBytes(plain)}
            val key=DatabaseKeyManager(context).getOrCreate()
            try {
                db.close()
                EncryptedDatabaseMigrator.importPlaintext(plaintext,context.getDatabasePath(AppDatabase.NAME),key)
                metadata("RESTORE",encrypted,null)
            } finally { key.fill(0);plaintext.delete() }
        } finally { passphrase.fill('\u0000') }
    }
    private fun checkpoint(){db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").close()}
    private fun metadata(destination:String,bytes:ByteArray,remoteId:String?)=BackupMetadataEntity(UUID.randomUUID().toString(),System.currentTimeMillis(),destination,BackupCrypto.FORMAT_VERSION,AppDatabase.VERSION,bytes.size.toLong(),MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(""){"%02x".format(it)},true,remoteId)
}
