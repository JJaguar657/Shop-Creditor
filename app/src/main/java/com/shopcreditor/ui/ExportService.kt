package com.shopcreditor.ui

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.shopcreditor.data.local.*
import java.io.OutputStreamWriter
import javax.inject.Inject
import dagger.hilt.android.qualifiers.ApplicationContext

class ExportService @Inject constructor(@ApplicationContext private val context:Context){
    fun csv(uri:Uri,firms:List<FirmEntity>,bills:List<SupplierBillEntity>,loans:List<PledgedLoanEntity>,credits:List<CustomerCreditEntity>){context.contentResolver.openOutputStream(uri,"w")!!.use{stream->OutputStreamWriter(stream).use{w->w.appendLine("category,party_or_reference,description,original_paise,paid_paise,status,due_timestamp");bills.forEach{b->w.row("Supplier bill",firms.firstOrNull{it.id==b.firmId}?.name.orEmpty(),b.billNumber,b.amountPaise,b.paidPaise,b.status,b.dueAt)};loans.forEach{w.row("Pledged loan",it.referenceNumber,it.assetName,it.principalPaise,it.principalPaidPaise+it.interestPaidPaise,it.status,it.expectedRepaymentAt)};credits.forEach{w.row("Customer credit",it.referenceNumber.orEmpty(),it.description,it.originalAmountPaise,it.principalPaidPaise+it.interestPaidPaise,it.status,it.dueAt)}}}}
    fun pdf(uri:Uri,lines:List<String>){val doc=PdfDocument();var pageNumber=1;var page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,pageNumber).create());val paint=Paint().apply{textSize=12f};var y=50f;page.canvas.drawText("Shop Creditor Statement",40f,y,Paint(paint).apply{textSize=20f;isFakeBoldText=true});for(line in lines){y+=24;if(y>800){doc.finishPage(page);pageNumber++;page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,pageNumber).create());y=50f};page.canvas.drawText(line.take(85),40f,y,paint)};doc.finishPage(page);context.contentResolver.openOutputStream(uri,"w")!!.use{doc.writeTo(it)};doc.close()}
    private fun OutputStreamWriter.row(vararg values:Any?){appendLine(values.joinToString(","){"\"${it?.toString()?.replace("\"","\"\"").orEmpty()}\""})}
}
