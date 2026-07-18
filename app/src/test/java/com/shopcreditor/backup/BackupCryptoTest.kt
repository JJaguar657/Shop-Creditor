package com.shopcreditor.backup

import org.junit.Assert.*
import org.junit.Test

class BackupCryptoTest {
    @Test fun roundTripAndNoPlaintextLeak(){val plain="SQLite format 3 sensitive financial data".toByteArray();val encrypted=BackupCrypto.encrypt(plain,"correct horse".toCharArray(),2);assertFalse(encrypted.toString(Charsets.UTF_8).contains("financial"));assertArrayEquals(plain,BackupCrypto.decrypt(encrypted,"correct horse".toCharArray(),2))}
    @Test(expected=Exception::class) fun wrongPasswordFailsAuthentication(){val encrypted=BackupCrypto.encrypt("data".toByteArray(),"correct horse".toCharArray(),2);BackupCrypto.decrypt(encrypted,"wrong password".toCharArray(),2)}
}
