package com.shopcreditor.security

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

private val Context.securityStore by preferencesDataStore("security")
@Singleton class AppLockManager @Inject constructor(@ApplicationContext private val context:Context){
    private val pinHash=stringPreferencesKey("pin_hash");private val pinSalt=stringPreferencesKey("pin_salt");private val _locked=MutableStateFlow(false);val locked=_locked.asStateFlow();val enabled=context.securityStore.data.map{it[pinHash]!=null}.stateIn(kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+kotlinx.coroutines.Dispatchers.IO),SharingStarted.Eagerly,false)
    suspend fun setPin(pin:String){require(pin.length in 4..8&&pin.all(Char::isDigit)){"PIN must contain 4 to 8 digits"};val salt=ByteArray(16).also{SecureRandom().nextBytes(it)};context.securityStore.edit{it[pinSalt]=Base64.getEncoder().encodeToString(salt);it[pinHash]=hash(pin,salt)};_locked.value=false}
    suspend fun clearPin(pin:String){require(unlock(pin)){"Incorrect PIN"};context.securityStore.edit{it.remove(pinSalt);it.remove(pinHash)};_locked.value=false}
    suspend fun unlock(pin:String):Boolean{val prefs=context.securityStore.data.first();val salt=prefs[pinSalt]?.let{Base64.getDecoder().decode(it)}?:return true;val ok=hash(pin,salt)==prefs[pinHash];if(ok)_locked.value=false;return ok}
    fun lock(){if(enabled.value)_locked.value=true}
    private fun hash(pin:String,salt:ByteArray)=Base64.getEncoder().encodeToString(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(),salt,120_000,256)).encoded)
}
