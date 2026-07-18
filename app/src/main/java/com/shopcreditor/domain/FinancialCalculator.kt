package com.shopcreditor.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object FinancialCalculator {
    data class PrincipalChange(val paidAt:Long,val principalPaise:Long)
    fun simpleInterestPaise(principalPaise:Long,rateBasisPoints:Long,period:String,fromMillis:Long,toMillis:Long):Long {
        require(principalPaise>=0 && rateBasisPoints>=0 && toMillis>=fromMillis)
        if(principalPaise==0L||rateBasisPoints==0L)return 0
        val from=date(fromMillis);val to=date(toMillis);val days=ChronoUnit.DAYS.between(from,to)
        val periods=when(period){"DAY"->BigDecimal.valueOf(days);"MONTH"->BigDecimal.valueOf(days).divide(BigDecimal("30.4375"),12,RoundingMode.HALF_UP);else->BigDecimal.valueOf(days).divide(BigDecimal("365.25"),12,RoundingMode.HALF_UP)}
        return BigDecimal.valueOf(principalPaise).multiply(BigDecimal.valueOf(rateBasisPoints)).multiply(periods).divide(BigDecimal("10000"),0,RoundingMode.HALF_UP).longValueExact()
    }
    fun allocatePayment(amountPaise:Long,outstandingPrincipal:Long,outstandingInterest:Long,interestFirst:Boolean=true):Pair<Long,Long>{require(amountPaise>0);require(amountPaise<=outstandingPrincipal+outstandingInterest);return if(interestFirst){val i=minOf(amountPaise,outstandingInterest);(amountPaise-i) to i}else{val p=minOf(amountPaise,outstandingPrincipal);p to (amountPaise-p)}}
    fun reducingBalanceInterestPaise(principalPaise:Long,rateBasisPoints:Long,period:String,fromMillis:Long,toMillis:Long,changes:List<PrincipalChange>):Long{require(toMillis>=fromMillis);var balance=principalPaise;var cursor=fromMillis;var total=0L;changes.filter{it.principalPaise>0&&it.paidAt in fromMillis..toMillis}.sortedBy{it.paidAt}.forEach{change->if(change.paidAt>cursor)total=Math.addExact(total,simpleInterestPaise(balance,rateBasisPoints,period,cursor,change.paidAt));balance=(balance-change.principalPaise).coerceAtLeast(0);cursor=maxOf(cursor,change.paidAt)};if(toMillis>cursor&&balance>0)total=Math.addExact(total,simpleInterestPaise(balance,rateBasisPoints,period,cursor,toMillis));return total}
    private fun date(value:Long)=Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault()).toLocalDate()
}
