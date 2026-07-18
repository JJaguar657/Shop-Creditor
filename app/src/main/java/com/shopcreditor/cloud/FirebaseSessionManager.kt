package com.shopcreditor.cloud

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.launch
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

data class ShopSession(val shopId:String,val shopName:String,val role:String,val inviteCode:String)
@Singleton class FirebaseSessionManager @Inject constructor(private val auth:FirebaseAuth,private val firestore:FirebaseFirestore){
    val user: StateFlow<FirebaseUser?> = callbackFlow<FirebaseUser?> {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.stateIn(
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO),
        SharingStarted.Eagerly,
        auth.currentUser,
    )
    private val _shop=MutableStateFlow<ShopSession?>(null);val shop=_shop.asStateFlow();private val _loading=MutableStateFlow(false);val loading=_loading.asStateFlow();private val _error=MutableSharedFlow<String>();val errors=_error.asSharedFlow()
    init{kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+kotlinx.coroutines.Dispatchers.IO).launch{user.collect{if(it==null)_shop.value=null else loadShop(it.uid)}}}
    suspend fun register(email:String,password:String){require(password.length>=8){"Password must have at least 8 characters"};_loading.value=true;try{auth.createUserWithEmailAndPassword(email.trim(),password).await();auth.currentUser?.sendEmailVerification()?.await();auth.signOut()}finally{_loading.value=false}}
    suspend fun login(email:String,password:String){_loading.value=true;try{val result=auth.signInWithEmailAndPassword(email.trim(),password).await();if(result.user?.isEmailVerified!=true){auth.signOut();error("Verify your email before signing in")}}finally{_loading.value=false}}
    suspend fun loginWithGoogle(idToken:String){_loading.value=true;try{auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken,null)).await()}finally{_loading.value=false}}
    suspend fun resetPassword(email:String){auth.sendPasswordResetEmail(email.trim()).await()}
    fun logout(){auth.signOut();_shop.value=null}
    suspend fun createShop(name:String):ShopSession{val uid=requireNotNull(auth.currentUser?.uid);require(name.isNotBlank());val shop=firestore.collection("shops").document();val code=inviteCode();val batch=firestore.batch();batch.set(shop,mapOf("name" to name.trim(),"ownerUid" to uid,"inviteCode" to code,"createdAt" to System.currentTimeMillis()));batch.set(shop.collection("members").document(uid),mapOf("role" to "OWNER","joinedAt" to System.currentTimeMillis(),"email" to auth.currentUser?.email));batch.set(firestore.collection("users").document(uid),mapOf("activeShopId" to shop.id,"role" to "OWNER"));batch.set(firestore.collection("invites").document(code),mapOf("shopId" to shop.id,"shopName" to name.trim(),"active" to true));batch.commit().await();return ShopSession(shop.id,name.trim(),"OWNER",code).also{_shop.value=it}}
    suspend fun joinShop(code:String):ShopSession{val normalized=code.trim().uppercase();val uid=requireNotNull(auth.currentUser?.uid);val invite=firestore.collection("invites").document(normalized).get().await();require(invite.exists()&&invite.getBoolean("active")==true){"Invalid or inactive shop code"};val shopId=requireNotNull(invite.getString("shopId"));val batch=firestore.batch();batch.set(firestore.collection("shops").document(shopId).collection("members").document(uid),mapOf("role" to "STAFF","joinedAt" to System.currentTimeMillis(),"email" to auth.currentUser?.email,"inviteCode" to normalized));batch.set(firestore.collection("users").document(uid),mapOf("activeShopId" to shopId,"role" to "STAFF"));batch.commit().await();return ShopSession(shopId,invite.getString("shopName").orEmpty(),"STAFF",normalized).also{_shop.value=it}}
    private suspend fun loadShop(uid:String){runCatching{val userDoc=firestore.collection("users").document(uid).get().await();val shopId=userDoc.getString("activeShopId")?:return;val shop=firestore.collection("shops").document(shopId).get().await();_shop.value=ShopSession(shopId,shop.getString("name").orEmpty(),userDoc.getString("role")?:"STAFF",shop.getString("inviteCode").orEmpty())}.onFailure{_error.emit(it.message?:"Could not load shop")}}
    private fun inviteCode():String{val alphabet="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";val random=SecureRandom();return buildString{repeat(8){append(alphabet[random.nextInt(alphabet.length)])}}}
}
