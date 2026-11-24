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

    suspend fun recordLoanPayment(payment:PaymentEntity)=db.withTransaction {
        require(payment.parentType=="PLEDGED_LOAN" && payment.amountPaise>0 && payment.amountPaise==payment.principalPaise+payment.interestPaise)
        val loan=requireNotNull(dao.loan(payment.parentId));val principal=Math.addExact(loan.principalPaidPaise,payment.principalPaise);val interest=Math.addExact(loan.interestPaidPaise,payment.interestPaise)
        require(principal<=loan.principalPaise){"Principal payment exceeds outstanding principal"};dao.insertPayment(payment);dao.updateLoanPayment(loan.id,principal,interest,if(principal==loan.principalPaise)"CLOSED" else "PARTIALLY_REPAID",payment.createdAt)
    }

    suspend fun recordCreditPayment(payment:PaymentEntity)=db.withTransaction {
        require(payment.parentType=="CUSTOMER_CREDIT" && payment.amountPaise>0 && payment.amountPaise==payment.principalPaise+payment.interestPaise)
        val credit=requireNotNull(dao.credit(payment.parentId));val principal=Math.addExact(credit.principalPaidPaise,payment.principalPaise);val interest=Math.addExact(credit.interestPaidPaise,payment.interestPaise)
        require(principal<=credit.originalAmountPaise){"Principal payment exceeds outstanding credit"};dao.insertPayment(payment);dao.updateCreditPayment(credit.id,principal,interest,if(principal==credit.originalAmountPaise)"PAID" else "PARTIALLY_PAID",payment.createdAt)
    }

    suspend fun editPayment(payment:PaymentEntity)=db.withTransaction{
        require(payment.amountPaise>0&&payment.amountPaise==payment.principalPaise+payment.interestPaise)
        val otherPrincipal=dao.activePayments(payment.parentType,payment.parentId).filter{it.id!=payment.id}.sumOf{it.principalPaise}
        val principalLimit=when(payment.parentType){
            "SUPPLIER_BILL"->requireNotNull(dao.bill(payment.parentId)).amountPaise
            "PLEDGED_LOAN"->requireNotNull(dao.loan(payment.parentId)).principalPaise
            else->requireNotNull(dao.credit(payment.parentId)).originalAmountPaise
        }
        require(otherPrincipal+payment.principalPaise<=principalLimit){"Edited principal exceeds the remaining balance"}
        dao.updatePayment(payment);recalculate(payment.parentType,payment.parentId,payment.updatedAt)
    }
    suspend fun deletePayment(payment:PaymentEntity)=db.withTransaction{dao.archivePayment(payment.id,System.currentTimeMillis());recalculate(payment.parentType,payment.parentId,System.currentTimeMillis())}
    suspend fun archiveFinancialRecord(type:String,id:String)=db.withTransaction{val now=System.currentTimeMillis();dao.archivePaymentsForParent(type,id,now);dao.archiveRemindersForParent(type,id,now);when(type){"SUPPLIER_BILL"->dao.archiveBill(id,now);"PLEDGED_LOAN"->dao.archiveLoan(id,now);else->dao.archiveCredit(id,now)}}
    suspend fun archiveParty(type:String,id:String,childIds:List<String>)=db.withTransaction{val now=System.currentTimeMillis();val childType=when(type){"FIRM"->"SUPPLIER_BILL";"BORROWER"->"PLEDGED_LOAN";else->"CUSTOMER_CREDIT"};childIds.forEach{childId->dao.archivePaymentsForParent(childType,childId,now);dao.archiveRemindersForParent(childType,childId,now);when(childType){"SUPPLIER_BILL"->dao.archiveBill(childId,now);"PLEDGED_LOAN"->dao.archiveLoan(childId,now);else->dao.archiveCredit(childId,now)}};when(type){"FIRM"->dao.archiveFirm(id,now);"BORROWER"->dao.archiveBorrower(id,now);else->dao.archiveCustomer(id,now)}}
    suspend fun editBill(value:SupplierBillEntity)=db.withTransaction{require(value.amountPaise>0&&value.amountPaise>=dao.activePayments("SUPPLIER_BILL",value.id).sumOf{it.principalPaise});dao.updateBill(value);recalculate("SUPPLIER_BILL",value.id,value.updatedAt)}
    suspend fun editLoan(value:PledgedLoanEntity)=db.withTransaction{require(value.principalPaise>0&&value.principalPaise>=dao.activePayments("PLEDGED_LOAN",value.id).sumOf{it.principalPaise});dao.updateLoan(value);recalculate("PLEDGED_LOAN",value.id,value.updatedAt)}
    suspend fun editCredit(value:CustomerCreditEntity)=db.withTransaction{require(value.originalAmountPaise>0&&value.originalAmountPaise>=dao.activePayments("CUSTOMER_CREDIT",value.id).sumOf{it.principalPaise});dao.updateCredit(value);recalculate("CUSTOMER_CREDIT",value.id,value.updatedAt)}
    private suspend fun recalculate(type:String,parentId:String,now:Long){val active=dao.activePayments(type,parentId);val principal=active.sumOf{it.principalPaise};val interest=active.sumOf{it.interestPaise};when(type){"SUPPLIER_BILL"->{val bill=requireNotNull(dao.bill(parentId));dao.updateBillPayment(parentId,principal,if(principal==bill.amountPaise)"PAID" else if(principal>0)"PARTIALLY_PAID" else "UNPAID",now)};"PLEDGED_LOAN"->{val loan=requireNotNull(dao.loan(parentId));dao.updateLoanPayment(parentId,principal,interest,if(principal==loan.principalPaise)"CLOSED" else if(principal>0||interest>0)"PARTIALLY_REPAID" else "ACTIVE",now)};else->{val credit=requireNotNull(dao.credit(parentId));dao.updateCreditPayment(parentId,principal,interest,if(principal==credit.originalAmountPaise)"PAID" else if(principal>0||interest>0)"PARTIALLY_PAID" else "OPEN",now)}}}
}
