package com.dreamledger.app.domain.util

import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.StatsPeriod
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class LedgerStatsCalculatorTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val account = AccountModel(
        id = 1L,
        name = "微信钱包",
        type = AccountType.EWALLET,
        balanceCents = 100000L,
        iconKey = "wallet",
        accentColorArgb = 0xFF18A058L
    )
    private val food = CategoryModel(1L, "餐饮", TransactionType.EXPENSE, "utensils", 0xFFFF6B4AL)
    private val transit = CategoryModel(2L, "交通", TransactionType.EXPENSE, "car", 0xFF3482FFL)
    private val salary = CategoryModel(3L, "工资", TransactionType.INCOME, "briefcase", 0xFF18A058L)

    private fun epoch(day: Int, hour: Int): Long =
        LocalDate.of(2026, 12, day).atTime(LocalTime.of(hour, 0)).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun buildsMonthlySummaryIgnoringTransfers() {
        val records = listOf(
            TransactionRecord(1L, TransactionType.EXPENSE, 5000L, food, account, null, "午餐", epoch(5, 12), 0L),
            TransactionRecord(2L, TransactionType.INCOME, 200000L, salary, account, null, "工资", epoch(5, 10), 0L),
            TransactionRecord(3L, TransactionType.TRANSFER, 30000L, null, account, account, "转账", epoch(6, 9), 0L)
        )
        val summary = LedgerStatsCalculator.buildMonthlySummary(2026, 12, records)
        assertEquals(5000L, summary.expenseCents)
        assertEquals(200000L, summary.incomeCents)
        assertEquals(195000L, summary.netCents)
        assertEquals(3, summary.transactionCount)
    }

    @Test
    fun groupsByDayDescendingAndComputesStatsSnapshot() {
        val records = listOf(
            TransactionRecord(1L, TransactionType.EXPENSE, 6000L, food, account, null, "晚餐", epoch(10, 19), 0L),
            TransactionRecord(2L, TransactionType.EXPENSE, 2000L, transit, account, null, "地铁", epoch(10, 8), 0L),
            TransactionRecord(3L, TransactionType.EXPENSE, 2000L, food, account, null, "早餐", epoch(12, 9), 0L)
        )

        val groups = LedgerStatsCalculator.groupByDay(records, zone)
        assertEquals(2, groups.size)
        assertEquals("2026-12-12", groups[0].dayKey)
        assertEquals(2000L, groups[0].expenseCents)
        assertEquals("2026-12-10", groups[1].dayKey)
        assertEquals(8000L, groups[1].expenseCents)

        val stats = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.MONTH,
            year = 2026,
            month = 12,
            type = TransactionType.EXPENSE,
            records = records,
            zoneId = zone
        )
        assertEquals(10000L, stats.totalCents)
        assertEquals(31, stats.trendPoints.size)
        assertEquals(8000L, stats.trendPoints[9].amountCents) // day 10
        assertEquals(2000L, stats.trendPoints[11].amountCents) // day 12
        assertEquals(2, stats.categoryStats.size)
        assertEquals("餐饮", stats.categoryStats[0].category.name)
        assertEquals(0.8f, stats.categoryStats[0].percentage, 0.001f)
    }

    @Test
    fun buildsYearlyStatsSnapshotAcrossTwelveMonths() {
        val jan = LocalDate.of(2026, 1, 15).atTime(LocalTime.of(12, 0)).atZone(zone).toInstant().toEpochMilli()
        val dec = epoch(12, 18)
        val records = listOf(
            TransactionRecord(1L, TransactionType.EXPENSE, 12000L, food, account, null, "1月聚餐", jan, 0L),
            TransactionRecord(2L, TransactionType.EXPENSE, 24000L, transit, account, null, "12月高铁", dec, 0L)
        )
        val yearly = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.YEAR,
            year = 2026,
            month = 12,
            type = TransactionType.EXPENSE,
            records = records,
            zoneId = zone
        )
        assertEquals(36000L, yearly.totalCents)
        assertEquals(3000L, yearly.averageCents)
        assertEquals(12, yearly.trendPoints.size)
        assertEquals(12000L, yearly.trendPoints[0].amountCents)
        assertEquals(0L, yearly.trendPoints[5].amountCents)
        assertEquals(24000L, yearly.trendPoints[11].amountCents)
    }
}
