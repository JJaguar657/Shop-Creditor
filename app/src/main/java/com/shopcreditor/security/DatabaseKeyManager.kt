package com.shopcreditor.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Keeps the random SQLCipher key wrapped by a non-exportable Android Keystore key. */
class DatabaseKeyManager(private val context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    @Synchronized fun getOrCreate(): ByteArray {
        val wrapped = preferences.getString(WRAPPED, null)
        val iv = preferences.getString(IV, null)
        if (wrapped != null && iv != null) return decrypt(decode(wrapped), decode(iv))
        val databaseKey = ByteArray(32).also(SecureRandom()::nextBytes)
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, wrappingKey()) }
        val encrypted = cipher.doFinal(databaseKey)
        check(preferences.edit().putString(WRAPPED, encode(encrypted)).putString(IV, encode(cipher.iv)).commit()) {
            "Unable to securely store the database key"
        }
        return databaseKey
    }

    private fun decrypt(value: ByteArray, iv: ByteArray): ByteArray =
        Cipher.getInstance(TRANSFORMATION).run {
            init(Cipher.DECRYPT_MODE, wrappingKey(), GCMParameterSpec(128, iv)); doFinal(value)
        }

    private fun wrappingKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            generateKey()
        }
    }

    private fun encode(value: ByteArray) = Base64.encodeToString(value, Base64.NO_WRAP)
    private fun decode(value: String) = Base64.decode(value, Base64.NO_WRAP)

    companion object {
        private const val PREFERENCES = "database_key_v1"
        private const val WRAPPED = "wrapped"
        private const val IV = "iv"
        private const val ALIAS = "shop_creditor_database_wrap_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
