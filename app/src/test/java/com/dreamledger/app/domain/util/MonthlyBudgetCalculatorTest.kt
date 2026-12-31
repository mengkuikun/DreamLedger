package com.dreamledger.app.domain.util

import com.dreamledger.app.domain.model.BudgetAlertLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class MonthlyBudgetCalculatorTest {

    @Test
    fun disabledWhenBudgetZeroOrNegative() {
        assertNull(MonthlyBudgetCalculator.calculate(0L, 50_00L, YearMonth.of(2026, 12)))
        assertNull(MonthlyBudgetCalculator.calculate(-100L, 50_00L, YearMonth.of(2026, 12)))
    }

    @Test
    fun healthyBudgetComputesExactIntegerCentDailyAllowance() {
        // Dec 2026 has 31 days; on Dec 25 there are 7 days left (25..31 inclusive)
        val result = MonthlyBudgetCalculator.calculate(
            budgetCents = 3000_00L,
            spentCents = 1600_00L,
            selectedMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 25)
        )
        assertNotNull(result)
        assertEquals(1400_00L, result!!.remainingCents)
        assertEquals(200_00L, result.dailyAllowanceCents) // 1400 / 7 = 200.00 exactly
        assertEquals(53, result.percentageInt)
        assertEquals(BudgetAlertLevel.HEALTHY, result.alertLevel)
    }

    @Test
    fun warningAndExceededAlertLevelsWorkAccurately() {
        val warn = MonthlyBudgetCalculator.calculate(
            budgetCents = 2000_00L,
            spentCents = 1700_00L,
            selectedMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 25)
        )!!
        assertEquals(85, warn.percentageInt)
        assertEquals(BudgetAlertLevel.WARNING, warn.alertLevel)

        val exceeded = MonthlyBudgetCalculator.calculate(
            budgetCents = 2000_00L,
            spentCents = 2500_00L,
            selectedMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 25)
        )!!
        assertEquals(-500_00L, exceeded.remainingCents)
        assertEquals(0L, exceeded.dailyAllowanceCents)
        assertEquals(125, exceeded.percentageInt)
        assertEquals(1f, exceeded.progressRatio, 0.0001f)
        assertEquals(BudgetAlertLevel.EXCEEDED, exceeded.alertLevel)
    }

    @Test
    fun marksPastMonthFlagAccurately() {
        val today = LocalDate.of(2026, 12, 25)
        val past = MonthlyBudgetCalculator.calculate(3000_00L, 2400_00L, YearMonth.of(2026, 11), today)!!
        val current = MonthlyBudgetCalculator.calculate(3000_00L, 2400_00L, YearMonth.of(2026, 12), today)!!
        val future = MonthlyBudgetCalculator.calculate(3000_00L, 0L, YearMonth.of(2027, 1), today)!!

        assertEquals(true, past.isPastMonth)
        assertEquals(false, current.isPastMonth)
        assertEquals(false, future.isPastMonth)
    }
}
