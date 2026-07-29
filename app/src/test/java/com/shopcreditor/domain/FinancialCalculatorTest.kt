package com.shopcreditor.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class FinancialCalculatorTest {
    private fun ms(y:Int,m:Int,d:Int)=LocalDate.of(y,m,d).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    @Test fun yearlySimpleInterestHandlesLeapYear(){assertEquals(10_021L,FinancialCalculator.simpleInterestPaise(100_000,1_000,"YEAR",ms(2024,1,1),ms(2025,1,1)))}
    @Test fun interestFirstAllocation(){assertEquals(8_000L to 2_000L,FinancialCalculator.allocatePayment(10_000,50_000,2_000,true))}
    @Test fun fourThousandPaymentSettlesInterestThenReducesPrincipal(){val payment=400_000L;val accruedInterest=20_000L;assertEquals(380_000L to accruedInterest,FinancialCalculator.allocatePayment(payment,1_000_000L,accruedInterest,true))}
    @Test(expected=IllegalArgumentException::class) fun rejectsOverpayment(){FinancialCalculator.allocatePayment(60_000,50_000,2_000)}
    @Test fun partialPrincipalPaymentReducesOnlyFutureInterest(){val start=ms(2025,1,1);val half=ms(2025,7,2);val end=ms(2026,1,1);val result=FinancialCalculator.reducingBalanceInterestPaise(100_000,1_000,"YEAR",start,end,listOf(FinancialCalculator.PrincipalChange(half,50_000)));val first=FinancialCalculator.simpleInterestPaise(100_000,1_000,"YEAR",start,half);val second=FinancialCalculator.simpleInterestPaise(50_000,1_000,"YEAR",half,end);assertEquals(first+second,result)}
    @Test fun monthlyInterestUsesMonthlyRate(){assertEquals(2_037L,FinancialCalculator.simpleInterestPaise(100_000,200,"MONTH",ms(2026,1,1),ms(2026,2,1)))}
}
