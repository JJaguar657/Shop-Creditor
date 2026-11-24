package com.shopcreditor.cloud

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import com.shopcreditor.data.local.WorkerProfileEntity
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.launch
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

data class ShopSession(val shopId:String,val shopName:String,val role:String,val inviteCode:String)
data class ShopMember(val uid:String,val email:String,val role:String)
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
    private val _shop=MutableStateFlow<ShopSession?>(null);val shop=_shop.asStateFlow();private val _members=MutableStateFlow<List<ShopMember>>(emptyList());val members=_members.asStateFlow();private val _loading=MutableStateFlow(false);val loading=_loading.asStateFlow();private val _error=MutableSharedFlow<String>();val errors=_error.asSharedFlow();val currentUid:String? get()=auth.currentUser?.uid
    init{kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob()+kotlinx.coroutines.Dispatchers.IO).launch{user.collect{if(it==null)_shop.value=null else loadShop(it.uid)}}}
    suspend fun register(email:String,password:String){require(password.length>=8){"Password must have at least 8 characters"};_loading.value=true;try{auth.createUserWithEmailAndPassword(email.trim(),password).await();auth.currentUser?.sendEmailVerification()?.await();auth.signOut()}finally{_loading.value=false}}
    suspend fun login(email:String,password:String){_loading.value=true;try{val result=auth.signInWithEmailAndPassword(email.trim(),password).await();if(result.user?.isEmailVerified!=true){auth.signOut();error("Verify your email before signing in")}}finally{_loading.value=false}}
    suspend fun loginWithGoogle(idToken:String){_loading.value=true;try{auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken,null)).await()}finally{_loading.value=false}}
    suspend fun resetPassword(email:String){auth.sendPasswordResetEmail(email.trim()).await()}
    fun logout(){auth.signOut();_shop.value=null;_members.value=emptyList()}
    suspend fun createShop(name:String):ShopSession{val uid=requireNotNull(auth.currentUser?.uid);require(name.isNotBlank());val shop=firestore.collection("shops").document();val code=inviteCode();val batch=firestore.batch();batch.set(shop,mapOf("name" to name.trim(),"ownerUid" to uid,"inviteCode" to code,"createdAt" to System.currentTimeMillis()));batch.set(shop.collection("members").document(uid),mapOf("role" to "OWNER","joinedAt" to System.currentTimeMillis(),"email" to auth.currentUser?.email));batch.set(firestore.collection("users").document(uid),mapOf("activeShopId" to shop.id,"role" to "OWNER"));batch.set(firestore.collection("invites").document(code),mapOf("shopId" to shop.id,"shopName" to name.trim(),"active" to true));batch.commit().await();return ShopSession(shop.id,name.trim(),"OWNER",code).also{_shop.value=it}}
    suspend fun joinShop(code:String):ShopSession{val normalized=code.trim().uppercase();val uid=requireNotNull(auth.currentUser?.uid);val invite=firestore.collection("invites").document(normalized).get().await();require(invite.exists()&&invite.getBoolean("active")==true){"Invalid or inactive shop code"};val shopId=requireNotNull(invite.getString("shopId"));val batch=firestore.batch();batch.set(firestore.collection("shops").document(shopId).collection("members").document(uid),mapOf("role" to "STAFF","joinedAt" to System.currentTimeMillis(),"email" to auth.currentUser?.email,"inviteCode" to normalized));batch.set(firestore.collection("users").document(uid),mapOf("activeShopId" to shopId,"role" to "STAFF"));batch.commit().await();return ShopSession(shopId,invite.getString("shopName").orEmpty(),"STAFF",normalized).also{_shop.value=it}}
    suspend fun createWorkerInvite(name:String,monthlySalaryPaise:Long):String{val current=requireNotNull(_shop.value);require(current.role=="OWNER"&&name.isNotBlank()&&monthlySalaryPaise>=0);val code=inviteCode();val now=System.currentTimeMillis();firestore.collection("workerInvites").document(code).set(mapOf("shopId" to current.shopId,"shopName" to current.shopName,"workerName" to name.trim(),"monthlySalaryPaise" to monthlySalaryPaise,"active" to true,"createdByUid" to requireNotNull(auth.currentUser?.uid),"createdAt" to now,"expiresAt" to now+7*86_400_000L)).await();return code}
    suspend fun joinAsWorker(code:String):ShopSession{val normalized=code.trim().uppercase();val uid=requireNotNull(auth.currentUser?.uid);val ref=firestore.collection("workerInvites").document(normalized);val invite=ref.get().await();val now=System.currentTimeMillis();require(invite.exists()&&invite.getBoolean("active")==true&&(invite.getLong("expiresAt")?:0)>now){"Invalid, used or expired worker code"};val shopId=requireNotNull(invite.getString("shopId"));val name=requireNotNull(invite.getString("workerName"));val salary=requireNotNull(invite.getLong("monthlySalaryPaise"));val profile=WorkerProfileEntity(uid,name,auth.currentUser?.email,salary,true,now,now);val batch=firestore.batch();batch.set(firestore.collection("shops").document(shopId).collection("members").document(uid),mapOf("role" to "WORKER","joinedAt" to now,"email" to auth.currentUser?.email,"workerInviteCode" to normalized));batch.set(firestore.collection("users").document(uid),mapOf("activeShopId" to shopId,"role" to "WORKER"));batch.set(firestore.collection("shops").document(shopId).collection("workerProfiles").document(uid),mapOf("payload" to Gson().toJson(profile),"updatedAt" to now,"schemaVersion" to 1,"workerUid" to uid,"workerInviteCode" to normalized));batch.update(ref,mapOf("active" to false,"claimedByUid" to uid,"claimedAt" to now));batch.commit().await();return ShopSession(shopId,invite.getString("shopName").orEmpty(),"WORKER",normalized).also{_shop.value=it}}
    suspend fun refreshMembers(){val current=_shop.value?:return;if(current.role!="OWNER"){_members.value=emptyList();return};_members.value=firestore.collection("shops").document(current.shopId).collection("members").get().await().documents.map{ShopMember(it.id,it.getString("email").orEmpty(),it.getString("role")?:"STAFF")}}
    suspend fun refreshShop(){auth.currentUser?.uid?.let{loadShop(it)}}
    suspend fun setMemberRole(uid:String,role:String){val current=requireNotNull(_shop.value);require(current.role=="OWNER");firestore.collection("shops").document(current.shopId).collection("members").document(uid).update("role",role).await();refreshMembers()}
    private suspend fun loadShop(uid:String){runCatching{val userDoc=firestore.collection("users").document(uid).get().await();val shopId=userDoc.getString("activeShopId")?:return;val shop=firestore.collection("shops").document(shopId).get().await();val member=firestore.collection("shops").document(shopId).collection("members").document(uid).get().await();val loaded=ShopSession(shopId,shop.getString("name").orEmpty(),member.getString("role")?:"STAFF",shop.getString("inviteCode").orEmpty());_shop.value=loaded;if(loaded.role=="OWNER")refreshMembers() else _members.value=emptyList()}.onFailure{_error.emit(it.message?:"Could not load shop")}}
    private fun inviteCode():String{val alphabet="ABCDEFGHJKLMNPQRSTUVWXYZ23456789";val random=SecureRandom();return buildString{repeat(8){append(alphabet[random.nextInt(alphabet.length)])}}}
}
