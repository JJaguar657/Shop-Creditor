package com.shopcreditor.data.repository

import androidx.room.withTransaction
import com.shopcreditor.data.local.*
import com.shopcreditor.domain.RecordsRepository
import javax.inject.Inject

class RoomRecordsRepository @Inject constructor(private val db:AppDatabase):RecordsRepository {
    private val dao=db.dao()
    override fun firms()=dao.observeFirms(); override fun bills(firmId:String)=dao.observeBills(firmId)
    override suspend fun recordBillPayment(payment:PaymentEntity)=db.withTransaction {
        require(payment.parentType=="SUPPLIER_BILL" && payment.amountPaise>0 && payment.amountPaise==payment.principalPaise+payment.interestPaise)
        val bill=requireNotNull(dao.bill(payment.parentId)); val total=Math.addExact(bill.paidPaise,payment.principalPaise)
        require(total<=bill.amountPaise) { "Payment exceeds outstanding amount" }
        dao.insertPayment(payment); dao.updateBillPayment(bill.id,total,if(total==bill.amountPaise)"PAID" else "PARTIALLY_PAID",payment.createdAt)
    }
}
