package com.shopcreditor

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.shopcreditor.backup.BackupCrypto
import com.shopcreditor.data.local.AppDatabase
import com.shopcreditor.security.AppLockManager
import com.shopcreditor.ui.ShopCreditorApp
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import javax.inject.Inject

@AndroidEntryPoint class MainActivity:ComponentActivity(){
    @Inject lateinit var appLock:AppLockManager
    private val recoveryPreferences by lazy{getSharedPreferences("startup_recovery",MODE_PRIVATE)}
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);enableEdgeToEdge();val databaseExists=getDatabasePath(AppDatabase.NAME).exists();if(databaseExists&&!recoveryPreferences.getBoolean("completed_v1",false))setContent{StartupRecoveryScreen(::finishRecovery)}else setContent{ShopCreditorApp()}}
    private fun finishRecovery(){recoveryPreferences.edit().putBoolean("completed_v1",true).commit();recreate()}
    override fun onStop(){super.onStop();appLock.lock()}

    @Composable private fun StartupRecoveryScreen(onComplete:()->Unit){var uri by remember{mutableStateOf<Uri?>(null)};var passphrase by remember{mutableStateOf("")};var status by remember{mutableStateOf<String?>(null)};var busy by remember{mutableStateOf(false)};val scope=rememberCoroutineScope();val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri=it;status=null};MaterialTheme{Surface(Modifier.fillMaxSize()){Column(Modifier.fillMaxSize().padding(24.dp),verticalArrangement=Arrangement.Center){Text("Recover existing Shop Creditor data",style=MaterialTheme.typography.headlineMedium);Spacer(Modifier.height(8.dp));Text("Restore your encrypted .scbk backup before Room starts. The current database is retained as a rollback copy.");Spacer(Modifier.height(16.dp));OutlinedButton({picker.launch(arrayOf("application/octet-stream","*/*"))},Modifier.fillMaxWidth(),enabled=!busy){Text(uri?.lastPathSegment?:"Select .scbk backup")};Spacer(Modifier.height(8.dp));OutlinedTextField(passphrase,{passphrase=it},label={Text("Backup encryption key")},visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),singleLine=true,modifier=Modifier.fillMaxWidth(),enabled=!busy);status?.let{Spacer(Modifier.height(8.dp));Text(it,color=if(it.startsWith("Recovery complete"))MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)};Spacer(Modifier.height(12.dp));Button({scope.launch{busy=true;status=runCatching{restoreBackup(requireNotNull(uri),passphrase.toCharArray());"Recovery complete. Opening app…"}.getOrElse{"Recovery failed: ${it.message?:it.javaClass.simpleName}"};busy=false;if(status?.startsWith("Recovery complete")==true)onComplete()}},Modifier.fillMaxWidth(),enabled=!busy&&uri!=null&&passphrase.length>=8){Text(if(busy)"Validating and restoring…" else "Restore and open app")};TextButton(onComplete,Modifier.fillMaxWidth(),enabled=!busy){Text("Try existing database instead")}}}}}

    private suspend fun restoreBackup(uri:Uri,passphrase:CharArray)=withContext(Dispatchers.IO){try{val encrypted=contentResolver.openInputStream(uri)?.use{it.readBytes()}?:error("Could not read backup");val plain=BackupCrypto.decrypt(encrypted,passphrase,AppDatabase.VERSION);require(plain.size>=16&&plain.copyOfRange(0,16).decodeToString().startsWith("SQLite format 3")){"Backup does not contain a valid SQLite database"};val target=getDatabasePath(AppDatabase.NAME);target.parentFile?.mkdirs();val candidate=File(target.parentFile,"${target.name}.restore-candidate").apply{writeBytes(plain)};val rollback=File(target.parentFile,"${target.name}.before-backup-restore");if(target.exists())Files.move(target.toPath(),rollback.toPath(),StandardCopyOption.REPLACE_EXISTING);try{Files.move(candidate.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);File("${target.path}-wal").delete();File("${target.path}-shm").delete()}catch(error:Throwable){target.delete();if(rollback.exists())Files.move(rollback.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);throw error}}finally{passphrase.fill('\u0000')}}
}
