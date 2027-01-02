package com.dreamledger.app.domain.util

import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.CategoryStat
import com.dreamledger.app.domain.model.DailyTransactionGroup
import com.dreamledger.app.domain.model.MonthlySummary
import com.dreamledger.app.domain.model.StatsPeriod
import com.dreamledger.app.domain.model.StatsSnapshot
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.TrendPoint
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object LedgerStatsCalculator {

    const val UNCATEGORIZED_CATEGORY_ID: Long = -1L

    private val dayKeyFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
    private val displayDateFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
    private val displayYearDateFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)

    private val chineseWeekDays = mapOf(
        1 to "周一",
        2 to "周二",
        3 to "周三",
        4 to "周四",
        5 to "周五",
        6 to "周六",
        7 to "周日"
    )

    fun monthRangeMillis(
        year: Int,
        month: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val ym = YearMonth.of(year, month)
        val start = ym.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = ym.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return start to end
    }

    fun lastMonthsRangeMillis(
        monthCount: Int,
        anchorMonth: YearMonth = YearMonth.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val safeCount = monthCount.coerceAtLeast(1)
        val startYm = anchorMonth.minusMonths((safeCount - 1).toLong())
        val start = startYm.atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = anchorMonth.plusMonths(1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return start to end
    }

    fun yearRangeMillis(
        year: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, Long> {
        val start = YearMonth.of(year, 1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val end = YearMonth.of(year + 1, 1).atDay(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        return start to end
    }

    fun buildMonthlySummary(
        year: Int,
        month: Int,
        records: List<TransactionRecord>
    ): MonthlySummary {
        var expense = 0L
        var income = 0L
        for (record in records) {
            when (record.type) {
                TransactionType.EXPENSE -> expense += record.amountCents
                TransactionType.INCOME -> income += record.amountCents
                TransactionType.TRANSFER -> Unit
            }
        }
        return MonthlySummary(
            year = year,
            month = month,
            expenseCents = expense,
            incomeCents = income,
            netCents = income - expense,
            transactionCount = records.size
        )
    }

    fun groupByDay(
        records: List<TransactionRecord>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        referenceYear: Int = LocalDate.now(zoneId).year
    ): List<DailyTransactionGroup> {
        if (records.isEmpty()) return emptyList()

        val sorted = records.sortedWith(
            compareByDescending<TransactionRecord> { it.occurredAt }
                .thenByDescending { it.id }
        )

        val buckets = LinkedHashMap<String, MutableList<TransactionRecord>>()
        val datesByKey = HashMap<String, LocalDate>()

        for (record in sorted) {
            val date = Instant.ofEpochMilli(record.occurredAt).atZone(zoneId).toLocalDate()
            val key = date.format(dayKeyFormatter)
            datesByKey.putIfAbsent(key, date)
            buckets.getOrPut(key) { ArrayList() }.add(record)
        }

        return buckets.entries.map { (key, dayRecords) ->
            val date = datesByKey.getValue(key)
            var expense = 0L
            var income = 0L
            for (item in dayRecords) {
                when (item.type) {
                    TransactionType.EXPENSE -> expense += item.amountCents
                    TransactionType.INCOME -> income += item.amountCents
                    TransactionType.TRANSFER -> Unit
                }
            }
            val displayDate = if (date.year != referenceYear) {
                date.format(displayYearDateFormatter)
            } else {
                date.format(displayDateFormatter)
            }
            DailyTransactionGroup(
                dayKey = key,
                displayDate = displayDate,
                dayOfWeek = chineseWeekDays[date.dayOfWeek.value].orEmpty(),
                expenseCents = expense,
                incomeCents = income,
                records = dayRecords
            )
        }
    }

    fun buildStatsSnapshot(
        period: StatsPeriod,
        year: Int,
        month: Int,
        type: TransactionType,
        records: List<TransactionRecord>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId)
    ): StatsSnapshot {
        val filtered = records.filter { it.type == type }
        val totalCents = filtered.sumOf { it.amountCents }

        val trendPoints = when (period) {
            StatsPeriod.MONTH -> {
                val daysInMonth = YearMonth.of(year, month).lengthOfMonth()
                val dailySums = LongArray(daysInMonth)
                for (record in filtered) {
                    val day = Instant.ofEpochMilli(record.occurredAt).atZone(zoneId).dayOfMonth
                    if (day in 1..daysInMonth) {
                        dailySums[day - 1] += record.amountCents
                    }
                }
                (1..daysInMonth).map { day ->
                    TrendPoint(index = day, label = "${day}日", amountCents = dailySums[day - 1])
                }
            }
            StatsPeriod.YEAR -> {
                val monthlySums = LongArray(12)
                for (record in filtered) {
                    val m = Instant.ofEpochMilli(record.occurredAt).atZone(zoneId).monthValue
                    if (m in 1..12) {
                        monthlySums[m - 1] += record.amountCents
                    }
                }
                (1..12).map { m ->
                    TrendPoint(index = m, label = "${m}月", amountCents = monthlySums[m - 1])
                }
            }
        }

        val averageDivisor = when (period) {
            StatsPeriod.MONTH -> {
                val selectedYm = YearMonth.of(year, month)
                val currentYm = YearMonth.from(today)
                if (selectedYm == currentYm) {
                    today.dayOfMonth.coerceAtLeast(1)
                } else {
                    selectedYm.lengthOfMonth().coerceAtLeast(1)
                }
            }
            StatsPeriod.YEAR -> {
                if (year == today.year) {
                    today.monthValue.coerceAtLeast(1)
                } else {
                    12
                }
            }
        }
        val averageCents = if (totalCents > 0L) totalCents / averageDivisor else 0L

        val uncategorizedFallback = CategoryModel(
            id = UNCATEGORIZED_CATEGORY_ID,
            name = "未分类",
            type = type,
            iconKey = "ellipsis",
            colorArgb = 0xFF94A3B8L,
            sortOrder = Int.MAX_VALUE,
            isSystem = true
        )

        val byCategory = filtered
            .groupBy { it.category?.id ?: UNCATEGORIZED_CATEGORY_ID }
            .values
            .map { list ->
                val cat = list.first().category ?: uncategorizedFallback
                val sum = list.sumOf { it.amountCents }
                val pct = if (totalCents > 0L) sum.toFloat() / totalCents.toFloat() else 0f
                CategoryStat(
                    category = cat,
                    totalCents = sum,
                    percentage = pct,
                    count = list.size
                )
            }
            .sortedByDescending { it.totalCents }

        return StatsSnapshot(
            period = period,
            year = year,
            month = month,
            type = type,
            totalCents = totalCents,
            averageCents = averageCents,
            transactionCount = filtered.size,
            trendPoints = trendPoints,
            categoryStats = byCategory
        )
    }
}

/**
 * Pure math helper for optional logarithmic trend-chart scaling when a single large spike
 * (e.g., rent/electronics purchase) crushes everyday spending curves flat against the x-axis.
 * Uses `ln(1 + yuan / 10)` so small daily spending (¥10–¥200) expands smoothly while the
 * peak remains highest and every axis tick maps accurately back to real currency amounts.
 */
object TrendChartScaleHelper {

    private const val LOG_ANCHOR_YUAN = 10.0

    fun hasExtremeOutlier(points: List<TrendPoint>): Boolean {
        val nonZero = points.map { it.amountCents }.filter { it > 0L }.sorted()
        if (nonZero.size < 3) return false
        val maxCents = nonZero.last()
        val medianCents = nonZero[(nonZero.size - 1) / 2]
        return medianCents > 0L && maxCents >= 10_000L && maxCents >= medianCents * 4L
    }

    fun toChartValue(amountCents: Long, compressed: Boolean): Double {
        val yuan = amountCents.coerceAtLeast(0L) / 100.0
        if (!compressed) return yuan
        return kotlin.math.ln(1.0 + yuan / LOG_ANCHOR_YUAN)
    }

    fun fromChartValueToCents(chartY: Double, compressed: Boolean): Long {
        if (chartY <= 0.0) return 0L
        if (!compressed) return kotlin.math.round(chartY * 100.0).toLong()
        val realYuan = LOG_ANCHOR_YUAN * (kotlin.math.exp(chartY) - 1.0)
        return when {
            realYuan >= 10.0 -> kotlin.math.round(realYuan).toLong() * 100L
            else -> kotlin.math.round(realYuan * 100.0).toLong()
        }
    }
}

