package com.shopcreditor.backup

import java.io.*
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCrypto {
    private val magic="SCBK".toByteArray(); const val FORMAT_VERSION=1; private const val ITERATIONS=210_000
    fun encrypt(plain:ByteArray,passphrase:CharArray,databaseVersion:Int):ByteArray { require(passphrase.size>=8); val salt=ByteArray(16);val iv=ByteArray(12);SecureRandom().nextBytes(salt);SecureRandom().nextBytes(iv);val key=derive(passphrase,salt);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key,GCMParameterSpec(128,iv));val header=ByteBuffer.allocate(4+4+4+16+12).put(magic).putInt(FORMAT_VERSION).putInt(databaseVersion).put(salt).put(iv).array();c.updateAAD(header);return header+c.doFinal(plain) }
    fun decrypt(data:ByteArray,passphrase:CharArray,expectedDatabaseVersion:Int):ByteArray { require(data.size>40);val b=ByteBuffer.wrap(data);val m=ByteArray(4);b.get(m);require(m.contentEquals(magic)){"Not a Shop Creditor backup"};require(b.int==FORMAT_VERSION){"Unsupported backup version"};val dbVersion=b.int;require(dbVersion<=expectedDatabaseVersion){"Backup database is newer than this app"};val salt=ByteArray(16);val iv=ByteArray(12);b.get(salt);b.get(iv);val header=data.copyOfRange(0,b.position());val encrypted=data.copyOfRange(b.position(),data.size);val c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,derive(passphrase,salt),GCMParameterSpec(128,iv));c.updateAAD(header);return c.doFinal(encrypted) }
    private fun derive(passphrase:CharArray,salt:ByteArray)=SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(passphrase,salt,ITERATIONS,256)).encoded,"AES")
}
