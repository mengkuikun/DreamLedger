package com.dreamledger.app.domain.util

import com.dreamledger.app.domain.model.BudgetAlertLevel
import com.dreamledger.app.domain.model.MonthlyBudgetProgress
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

/**
 * Pure integer-cent monthly budget calculator.
 * Never uses floating-point arithmetic for monetary remainders or daily allowance.
 */
object MonthlyBudgetCalculator {

    fun calculate(
        budgetCents: Long,
        spentCents: Long,
        selectedMonth: YearMonth,
        today: LocalDate = LocalDate.now()
    ): MonthlyBudgetProgress? {
        if (budgetCents <= 0L) return null
        val safeSpent = spentCents.coerceAtLeast(0L)
        val remaining = budgetCents - safeSpent

        val todayMonth = YearMonth.from(today)
        val remainingDays = when {
            selectedMonth.isBefore(todayMonth) -> 1
            selectedMonth.isAfter(todayMonth) -> selectedMonth.lengthOfMonth()
            else -> (selectedMonth.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
        }

        val dailyAllowance = if (remaining > 0L) remaining / remainingDays else 0L
        val rawRatio = safeSpent.toDouble() / budgetCents.toDouble()
        val percentage = (rawRatio * 100.0).roundToInt()
        val level = when {
            safeSpent > budgetCents -> BudgetAlertLevel.EXCEEDED
            rawRatio >= 0.80 -> BudgetAlertLevel.WARNING
            else -> BudgetAlertLevel.HEALTHY
        }

        return MonthlyBudgetProgress(
            budgetCents = budgetCents,
            spentCents = safeSpent,
            remainingCents = remaining,
            dailyAllowanceCents = dailyAllowance,
            progressRatio = rawRatio.toFloat().coerceIn(0f, 1f),
            percentageInt = percentage,
            alertLevel = level,
            isPastMonth = selectedMonth.isBefore(todayMonth)
        )
    }
}
