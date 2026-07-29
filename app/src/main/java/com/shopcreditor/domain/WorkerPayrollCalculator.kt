package com.shopcreditor.domain

import com.shopcreditor.data.local.WorkerAttendanceEntity
import com.shopcreditor.data.local.WorkerCreditEntity
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class WorkerPayrollSummary(val calendarDays:Int,val presentDays:BigDecimal,val absentDays:BigDecimal,val earnedSalaryPaise:Long,val deductionsPaise:Long,val netPayablePaise:Long)

object WorkerPayrollCalculator {
    fun calculate(month:YearMonth,monthlySalaryPaise:Long,attendance:List<WorkerAttendanceEntity>,credits:List<WorkerCreditEntity>,zone:ZoneId=ZoneId.systemDefault()):WorkerPayrollSummary {
        val start=month.atDay(1).toEpochDay();val end=month.atEndOfMonth().toEpochDay()
        val approved=attendance.filter{it.approved&&it.archivedAt==null&&it.attendanceDate in start..end}
        val units=approved.sumOf{when(it.status){"PRESENT","PAID_LEAVE"->2;"HALF_DAY"->1;else->0}}
        val present=BigDecimal(units).divide(BigDecimal(2));val days=month.lengthOfMonth()
        val earned=BigDecimal.valueOf(monthlySalaryPaise).multiply(BigDecimal(units)).divide(BigDecimal(days*2L),0,RoundingMode.HALF_UP).longValueExact()
        val deductions=credits.filter{it.approved&&it.archivedAt==null&&YearMonth.from(Instant.ofEpochMilli(it.takenAt).atZone(zone))==month}.sumOf{it.amountPaise}
        return WorkerPayrollSummary(days,present,BigDecimal(days).subtract(present),earned,deductions,(earned-deductions).coerceAtLeast(0))
    }
}
