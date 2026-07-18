package com.shopcreditor.cloud

import android.content.Context
import androidx.room.withTransaction
import com.google.firebase.firestore.FirebaseFirestore
import com.google.gson.Gson
import com.shopcreditor.data.local.*
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

data class SyncResult(val downloaded:Int,val uploaded:Int,val completedAt:Long)

@Singleton
class CloudSyncManager @Inject constructor(
    @ApplicationContext context:Context,
    private val db:AppDatabase,
    private val firestore:FirebaseFirestore,
) {
    private val dao=db.dao()
    private val gson=Gson()
    private val mutex=Mutex()
    private val preferences=context.getSharedPreferences("cloud_shop_binding",Context.MODE_PRIVATE)

    suspend fun sync(shopId:String):SyncResult=mutex.withLock {
        bindToShop(shopId)
        var downloaded=0
        var uploaded=0
        suspend fun <T:Any> reconcile(
            collection:String,
            type:Class<T>,
            local:suspend()->List<T>,
            id:(T)->String,
            updatedAt:(T)->Long,
            upsert:suspend(List<T>)->Unit,
        ) {
            val reference=firestore.collection("shops").document(shopId).collection(collection)
            val remoteSnapshot=reference.get().await()
            val remote=remoteSnapshot.documents.mapNotNull { document ->
                runCatching { gson.fromJson(document.getString("payload"),type) }.getOrNull()
            }.associateBy(id)
            val localValues=local()
            val localById=localValues.associateBy(id)
            val incoming=remote.values.filter { value ->
                val current=localById[id(value)]
                current==null || updatedAt(value)>updatedAt(current)
            }
            if(incoming.isNotEmpty()){upsert(incoming);downloaded+=incoming.size}
            val batch=firestore.batch()
            var batchWrites=0
            localValues.forEach { value ->
                val cloudValue=remote[id(value)]
                if(cloudValue==null || updatedAt(value)>updatedAt(cloudValue)){
                    batch.set(reference.document(id(value)),mapOf(
                        "payload" to gson.toJson(value),
                        "updatedAt" to updatedAt(value),
                        "schemaVersion" to 1,
                    ))
                    batchWrites++
                }
            }
            if(batchWrites>0){batch.commit().await();uploaded+=batchWrites}
        }

        // Parents are imported before children so Room foreign keys remain valid.
        reconcile("firms",FirmEntity::class.java,{dao.allFirmsForSync()},{it.id},{it.updatedAt}){dao.syncFirms(it)}
        reconcile("borrowers",BorrowerEntity::class.java,{dao.allBorrowersForSync()},{it.id},{it.updatedAt}){dao.syncBorrowers(it)}
        reconcile("customers",CustomerEntity::class.java,{dao.allCustomersForSync()},{it.id},{it.updatedAt}){dao.syncCustomers(it)}
        reconcile("supplierBills",SupplierBillEntity::class.java,{dao.allBillsForSync()},{it.id},{it.updatedAt}){dao.syncBills(it)}
        reconcile("pledgedLoans",PledgedLoanEntity::class.java,{dao.allLoansForSync()},{it.id},{it.updatedAt}){dao.syncLoans(it)}
        reconcile("customerCredits",CustomerCreditEntity::class.java,{dao.allCreditsForSync()},{it.id},{it.updatedAt}){dao.syncCredits(it)}
        reconcile("payments",PaymentEntity::class.java,{dao.allPaymentsForSync()},{it.id},{it.updatedAt}){dao.syncPayments(it)}
        reconcile("reminders",ReminderEntity::class.java,{dao.allRemindersForSync()},{it.id},{it.updatedAt}){dao.syncReminders(it)}
        reconcile("settings",ShopSettingsEntity::class.java,{dao.allSettingsForSync()},{it.singletonId.toString()},{it.updatedAt}){dao.syncSettings(it)}
        SyncResult(downloaded,uploaded,System.currentTimeMillis())
    }

    private suspend fun bindToShop(shopId:String){
        val bound=preferences.getString("shop_id",null)
        if(bound==shopId)return
        check(bound==null){"This installation is already linked to a different shop. Restore or clear its local data before switching shops."}
        preferences.edit().putString("shop_id",shopId).commit()
    }
}
