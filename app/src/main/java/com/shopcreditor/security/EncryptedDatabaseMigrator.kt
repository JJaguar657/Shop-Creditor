package com.shopcreditor.security

import android.content.Context
import android.database.sqlite.SQLiteDatabase as PlatformDatabase
import com.shopcreditor.data.local.AppDatabase
import net.zetetic.database.sqlcipher.SQLiteDatabase
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Converts the legacy plaintext Room file without ever modifying it in place. */
object EncryptedDatabaseMigrator {
    /**
     * Emergency compatibility path for databases encrypted by v1.12-v1.14.
     * The encrypted source is retained as a rollback copy until the recovered file is validated.
     */
    fun recoverEncryptedToRoomPlaintext(context:Context,key:ByteArray){
        System.loadLibrary("sqlcipher")
        val target=context.getDatabasePath(AppDatabase.NAME)
        if(!target.exists()||isPlaintext(target))return
        repairIncorrectLegacyVersion(target,key)
        val recovered=File(target.parentFile,"${target.name}.recovered-plain")
        val rollback=File(target.parentFile,"${target.name}.encrypted-recovery")
        recovered.delete()
        export(target,recovered,key,null)
        require(isPlaintext(recovered)){"Recovered database is not a valid SQLite file"}
        PlatformDatabase.openDatabase(recovered.absolutePath,null,PlatformDatabase.OPEN_READWRITE).use{database->
            database.rawQuery("PRAGMA integrity_check",null).use{cursor->
                check(cursor.moveToFirst()&&cursor.getString(0)=="ok"){"Recovered database integrity check failed"}
            }
        }
        Files.move(target.toPath(),rollback.toPath(),StandardCopyOption.REPLACE_EXISTING)
        try{
            Files.move(recovered.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING)
            sidecars(target).forEach(File::delete)
        }catch(error:Throwable){
            target.delete()
            Files.move(rollback.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING)
            throw IllegalStateException("Database recovery failed; encrypted source was restored",error)
        }finally{recovered.delete()}
    }

    fun prepare(context: Context, key: ByteArray) {
        System.loadLibrary("sqlcipher")
        val target = context.getDatabasePath(AppDatabase.NAME)
        if (!target.exists()) return
        if (!isPlaintext(target)) {
            repairIncorrectLegacyVersion(target, key)
            return
        }
        checkpoint(target)
        // FULL checkpoint makes these disposable; removing them prevents a plaintext WAL
        // from being interpreted beside the newly encrypted main database.
        sidecars(target).forEach(File::delete)
        val encrypted = File(target.parentFile, "${target.name}.encrypted-new")
        val rollback = File(target.parentFile, "${target.name}.plaintext-rollback")
        encrypted.delete()
        export(target, encrypted, null, key)
        validate(encrypted, key)
        Files.move(target.toPath(), rollback.toPath(), StandardCopyOption.REPLACE_EXISTING)
        try {
            Files.move(encrypted.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            validate(target, key)
            rollback.delete()
            sidecars(target).forEach(File::delete)
        } catch (error: Throwable) {
            target.delete()
            Files.move(rollback.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            throw IllegalStateException("Database encryption upgrade failed; original data was restored", error)
        } finally { encrypted.delete() }
    }

    fun exportPlaintext(encryptedSource: File, plaintextTarget: File, key: ByteArray) {
        plaintextTarget.delete()
        if(isPlaintext(encryptedSource)){
            encryptedSource.inputStream().use{input->plaintextTarget.outputStream().use(input::copyTo)}
            return
        }
        export(encryptedSource, plaintextTarget, key, null)
        require(isPlaintext(plaintextTarget)) { "Portable backup snapshot was not created" }
    }

    fun importPlaintext(plaintextSource: File, encryptedTarget: File, key: ByteArray) {
        val candidate = File(encryptedTarget.parentFile, "${encryptedTarget.name}.restore-encrypted")
        candidate.delete()
        export(plaintextSource, candidate, null, key)
        validate(candidate, key)
        Files.move(candidate.toPath(), encryptedTarget.toPath(), StandardCopyOption.REPLACE_EXISTING)
        sidecars(encryptedTarget).forEach(File::delete)
    }

    private fun export(source: File, destination: File, sourceKey: ByteArray?, destinationKey: ByteArray?) {
        val database = SQLiteDatabase.openDatabase(source.absolutePath, sourceKey, null,
            SQLiteDatabase.OPEN_READWRITE, null)
        try {
            val sourceVersion=database.rawQuery("PRAGMA user_version", emptyArray()).use { cursor ->
                check(cursor.moveToFirst()){ "Could not read source database version" };cursor.getInt(0)
            }
            database.execSQL("ATTACH DATABASE ? AS exported KEY ?", arrayOf(destination.absolutePath, destinationKey ?: ""))
            database.rawQuery("SELECT sqlcipher_export('exported')", emptyArray()).use { it.moveToFirst() }
            // Preserve the real schema version. Room must run every required migration after export.
            database.execSQL("PRAGMA exported.user_version=$sourceVersion")
            database.execSQL("DETACH DATABASE exported")
        } finally { database.close() }
    }

    /** Repairs v1.12/v1.13 encrypted files whose copied legacy schema was incorrectly labelled v7. */
    private fun repairIncorrectLegacyVersion(file:File,key:ByteArray){
        val database=SQLiteDatabase.openDatabase(file.absolutePath,key,null,SQLiteDatabase.OPEN_READWRITE,null)
        try{
            val declared=database.rawQuery("PRAGMA user_version",emptyArray()).use{it.moveToFirst();it.getInt(0)}
            val actual=when{
                hasColumn(database,"customers","village")->7
                hasColumn(database,"customers","ledgerNumber")->6
                hasTable(database,"worker_profiles")->5
                hasColumn(database,"firms","mobile2")->4
                hasColumn(database,"customer_credits","creditDate")->3
                hasTable(database,"backup_metadata")->2
                else->1
            }
            if(declared>actual)database.execSQL("PRAGMA user_version=$actual")
        }finally{database.close()}
    }

    private fun hasTable(database:SQLiteDatabase,name:String):Boolean=
        database.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=? LIMIT 1",arrayOf(name)).use{it.moveToFirst()}

    private fun hasColumn(database:SQLiteDatabase,table:String,column:String):Boolean=
        database.rawQuery("PRAGMA table_info(`$table`)",emptyArray()).use{cursor->
            val nameIndex=cursor.getColumnIndex("name");var found=false
            while(cursor.moveToNext())if(cursor.getString(nameIndex)==column){found=true;break}
            found
        }

    private fun validate(file: File, key: ByteArray) {
        val database = SQLiteDatabase.openDatabase(file.absolutePath, key, null, SQLiteDatabase.OPEN_READWRITE, null)
        try {
            database.rawQuery("PRAGMA integrity_check", emptyArray()).use { cursor ->
                check(cursor.moveToFirst() && cursor.getString(0) == "ok") { "Encrypted database integrity check failed" }
            }
            database.rawQuery("PRAGMA user_version", emptyArray()).use { cursor ->
                check(cursor.moveToFirst() && cursor.getInt(0) in 1..AppDatabase.VERSION) { "Invalid database version" }
            }
        } finally { database.close() }
    }

    private fun checkpoint(file: File) {
        PlatformDatabase.openDatabase(file.absolutePath, null, PlatformDatabase.OPEN_READWRITE).use {
            it.rawQuery("PRAGMA wal_checkpoint(FULL)", null).close()
        }
    }

    private fun isPlaintext(file: File): Boolean = file.inputStream().use {
        val header = ByteArray(16); it.read(header) == 16 && header.decodeToString().startsWith("SQLite format 3")
    }
    private fun sidecars(file: File) = listOf(File("${file.path}-wal"), File("${file.path}-shm"))
}
