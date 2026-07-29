package com.shopcreditor.domain

import com.shopcreditor.data.local.WorkerAttendanceEntity
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class WorkerPayrollCalculatorTest {
    @Test fun threeAbsencesInThirtyDayMonthPaysTwentySevenThirtieths(){val month=YearMonth.of(2026,4);val rows=(1..30).map{day->WorkerAttendanceEntity("w-$day","w",LocalDate.of(2026,4,day).toEpochDay(),if(day<=3)"ABSENT" else "PRESENT",submittedByUid="owner",approved=true,createdAt=1,updatedAt=1)};val result=WorkerPayrollCalculator.calculate(month,1_000_000,rows,emptyList());assertEquals(900_000,result.earnedSalaryPaise)}
}
