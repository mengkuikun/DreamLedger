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
            zoneId = zone,
            today = LocalDate.of(2027, 1, 5) // Completed historical year -> divides by 12
        )
        assertEquals(36000L, yearly.totalCents)
        assertEquals(3000L, yearly.averageCents)
        assertEquals(12, yearly.trendPoints.size)
        assertEquals(12000L, yearly.trendPoints[0].amountCents)
        assertEquals(0L, yearly.trendPoints[5].amountCents)
        assertEquals(24000L, yearly.trendPoints[11].amountCents)
    }

    @Test
    fun includesUncategorizedTransactionsDistinctFromOtherAndKeepsTotalsBalanced() {
        val other = CategoryModel(99L, "其他", TransactionType.EXPENSE, "ellipsis", 0xFF64748BL)
        // T3: 餐饮 80元 + 未分类 20元 -> 80% / 20%, sum == totalCents
        val mixed = listOf(
            TransactionRecord(1L, TransactionType.EXPENSE, 8000L, food, account, null, "聚餐", epoch(5, 12), 0L),
            TransactionRecord(2L, TransactionType.EXPENSE, 2000L, null, account, null, "已删分类", epoch(6, 12), 0L),
            TransactionRecord(3L, TransactionType.TRANSFER, 5000L, null, account, account, "转账不入统计", epoch(6, 13), 0L)
        )
        val mixedStats = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.MONTH,
            year = 2026,
            month = 12,
            type = TransactionType.EXPENSE,
            records = mixed,
            zoneId = zone,
            today = LocalDate.of(2027, 1, 1)
        )
        assertEquals(10000L, mixedStats.totalCents)
        assertEquals(2, mixedStats.transactionCount)
        assertEquals(2, mixedStats.categoryStats.size)
        assertEquals(10000L, mixedStats.categoryStats.sumOf { it.totalCents })
        assertEquals(2, mixedStats.categoryStats.sumOf { it.count })
        assertEquals("餐饮", mixedStats.categoryStats[0].category.name)
        assertEquals(0.8f, mixedStats.categoryStats[0].percentage, 0.001f)
        assertEquals("未分类", mixedStats.categoryStats[1].category.name)
        assertEquals(LedgerStatsCalculator.UNCATEGORIZED_CATEGORY_ID, mixedStats.categoryStats[1].category.id)
        assertEquals(0.2f, mixedStats.categoryStats[1].percentage, 0.001f)

        // T4: Only uncategorized transaction -> 100% 未分类 (not empty state), and distinct from real '其他'
        val onlyUncat = listOf(
            TransactionRecord(10L, TransactionType.EXPENSE, 2000L, null, account, null, "孤立流水", epoch(7, 10), 0L)
        )
        val uncatStats = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.MONTH,
            year = 2026,
            month = 12,
            type = TransactionType.EXPENSE,
            records = onlyUncat,
            zoneId = zone,
            today = LocalDate.of(2027, 1, 1)
        )
        assertEquals(1, uncatStats.categoryStats.size)
        assertEquals("未分类", uncatStats.categoryStats.single().category.name)
        assertEquals(1.0f, uncatStats.categoryStats.single().percentage, 0.001f)

        // Coexistence of '其他' and '未分类'
        val both = listOf(
            TransactionRecord(11L, TransactionType.EXPENSE, 3000L, other, account, null, "其他支出", epoch(8, 10), 0L),
            TransactionRecord(12L, TransactionType.EXPENSE, 2000L, null, account, null, "无分类支出", epoch(8, 11), 0L)
        )
        val bothStats = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.MONTH,
            year = 2026,
            month = 12,
            type = TransactionType.EXPENSE,
            records = both,
            zoneId = zone,
            today = LocalDate.of(2027, 1, 1)
        )
        assertEquals(2, bothStats.categoryStats.size)
        assertEquals(setOf("其他", "未分类"), bothStats.categoryStats.map { it.category.name }.toSet())
    }

    @Test
    fun usesElapsedDaysAndMonthsForOngoingPeriodsAndFullLengthForCompletedPeriods() {
        val jan10 = LocalDate.of(2026, 1, 10)
        val janSpend = LocalDate.of(2026, 1, 5).atTime(LocalTime.of(12, 0)).atZone(zone).toInstant().toEpochMilli()
        val t1Records = listOf(
            TransactionRecord(1L, TransactionType.EXPENSE, 100_000L, food, account, null, "开销", janSpend, 0L)
        )

        // T1 ongoing month (Jan 10): 1,000 yuan / 10 days = 100 yuan/day
        val ongoingMonth = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.MONTH,
            year = 2026,
            month = 1,
            type = TransactionType.EXPENSE,
            records = t1Records,
            zoneId = zone,
            today = jan10
        )
        assertEquals(10_000L, ongoingMonth.averageCents)

        // Completed month (looking back at Jan from Feb 1): 1,000 yuan / 31 days = 32.25 yuan/day
        val completedMonth = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.MONTH,
            year = 2026,
            month = 1,
            type = TransactionType.EXPENSE,
            records = t1Records,
            zoneId = zone,
            today = LocalDate.of(2026, 2, 1)
        )
        assertEquals(3_225L, completedMonth.averageCents)

        // T2 ongoing year (Mar 31): 360 yuan / 3 months = 120 yuan/month
        val t2Records = listOf(
            TransactionRecord(2L, TransactionType.EXPENSE, 36_000L, food, account, null, "季度支出", janSpend, 0L)
        )
        val ongoingYear = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.YEAR,
            year = 2026,
            month = 3,
            type = TransactionType.EXPENSE,
            records = t2Records,
            zoneId = zone,
            today = LocalDate.of(2026, 3, 31)
        )
        assertEquals(12_000L, ongoingYear.averageCents)

        // Completed leap-year Feb 2024: 290 yuan / 29 days = 10 yuan/day
        val febLeapSpend = LocalDate.of(2024, 2, 14).atTime(LocalTime.of(12, 0)).atZone(zone).toInstant().toEpochMilli()
        val leapFeb = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.MONTH,
            year = 2024,
            month = 2,
            type = TransactionType.EXPENSE,
            records = listOf(TransactionRecord(3L, TransactionType.EXPENSE, 29_000L, food, account, null, "闰月", febLeapSpend, 0L)),
            zoneId = zone,
            today = LocalDate.of(2026, 3, 31)
        )
        assertEquals(1_000L, leapFeb.averageCents)
    }

    @Test
    fun computesLastMonthsRangeAcrossYearBoundaryAndFormatsCrossYearDays() {
        val (start, end) = LedgerStatsCalculator.lastMonthsRangeMillis(
            monthCount = 3,
            anchorMonth = java.time.YearMonth.of(2026, 1),
            zoneId = zone
        )
        val expectedStart = LocalDate.of(2025, 11, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val expectedEnd = LocalDate.of(2026, 2, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertEquals(expectedStart, start)
        assertEquals(expectedEnd, end)

        val prevYearTs = LocalDate.of(2025, 12, 20).atTime(LocalTime.of(12, 0)).atZone(zone).toInstant().toEpochMilli()
        val currYearTs = LocalDate.of(2026, 1, 5).atTime(LocalTime.of(12, 0)).atZone(zone).toInstant().toEpochMilli()
        val groups = LedgerStatsCalculator.groupByDay(
            records = listOf(
                TransactionRecord(1L, TransactionType.EXPENSE, 1500L, food, account, null, "今年午餐", currYearTs, 0L),
                TransactionRecord(2L, TransactionType.EXPENSE, 2500L, food, account, null, "去年聚餐", prevYearTs, 0L)
            ),
            zoneId = zone,
            referenceYear = 2026
        )
        assertEquals(2, groups.size)
        assertEquals("1月5日", groups[0].displayDate)
        assertEquals("2025年12月20日", groups[1].displayDate)
    }

    @Test
    fun detectsExtremeOutliersAndRoundTripsCompressedTrendScale() {
        val spikeyPoints = listOf(
            com.dreamledger.app.domain.model.TrendPoint(1, "1日", 2_000L),
            com.dreamledger.app.domain.model.TrendPoint(2, "2日", 3_197L),
            com.dreamledger.app.domain.model.TrendPoint(3, "3日", 5_000L),
            com.dreamledger.app.domain.model.TrendPoint(4, "4日", 510_000L)
        )
        org.junit.Assert.assertTrue(TrendChartScaleHelper.hasExtremeOutlier(spikeyPoints))

        val smoothPoints = listOf(
            com.dreamledger.app.domain.model.TrendPoint(1, "1日", 3_000L),
            com.dreamledger.app.domain.model.TrendPoint(2, "2日", 4_500L),
            com.dreamledger.app.domain.model.TrendPoint(3, "3日", 6_000L)
        )
        org.junit.Assert.assertFalse(TrendChartScaleHelper.hasExtremeOutlier(smoothPoints))

        // Log compression lifts ¥32 from 0.6% height up to >20% of ¥5,100 peak height while staying strictly invertible
        val lowY = TrendChartScaleHelper.toChartValue(3_200L, compressed = true)
        val highY = TrendChartScaleHelper.toChartValue(510_000L, compressed = true)
        org.junit.Assert.assertTrue("Expected compressed ¥32 ratio > 0.20, got ${lowY / highY}", lowY / highY > 0.20)
        assertEquals(0L, TrendChartScaleHelper.fromChartValueToCents(0.0, compressed = true))
        assertEquals(3_200L, TrendChartScaleHelper.fromChartValueToCents(lowY, compressed = true))
        assertEquals(510_000L, TrendChartScaleHelper.fromChartValueToCents(highY, compressed = true))
    }
}


