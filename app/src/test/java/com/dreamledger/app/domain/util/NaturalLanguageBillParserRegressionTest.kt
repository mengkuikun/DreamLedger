package com.dreamledger.app.domain.util

import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class NaturalLanguageBillParserRegressionTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val fixedNow = LocalDateTime.of(2026, 12, 27, 15, 0)

    private val accounts = listOf(
        AccountModel(1L, "微信钱包", AccountType.EWALLET, 0L, 0L, "wallet", 0xFF10B981L, 0, true),
        AccountModel(2L, "支付宝", AccountType.EWALLET, 0L, 0L, "wallet", 0xFF0D84FFL, 1, true),
        AccountModel(3L, "招商储蓄卡", AccountType.BANK, 0L, 0L, "landmark", 0xFFDC2626L, 2, true)
    )

    private val categories = listOf(
        CategoryModel(1L, "餐饮", TransactionType.EXPENSE, "utensils", 0xFFFF6B6BL, 0, true),
        CategoryModel(2L, "饮品", TransactionType.EXPENSE, "coffee", 0xFFF59E0BL, 1, true),
        CategoryModel(3L, "交通", TransactionType.EXPENSE, "car", 0xFF3B82F6L, 2, true),
        CategoryModel(4L, "购物", TransactionType.EXPENSE, "shopping_bag", 0xFFEC4899L, 3, true),
        CategoryModel(5L, "其他", TransactionType.EXPENSE, "ellipsis", 0xFF64748BL, 4, true),
        CategoryModel(6L, "工资", TransactionType.INCOME, "briefcase", 0xFF10B981L, 0, true),
        CategoryModel(7L, "其他", TransactionType.INCOME, "ellipsis", 0xFF64748BL, 1, true)
    )

    private fun billDate(occurredAt: Long): LocalDate =
        Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalDate()

    @Test
    fun filtersSummaryTotalClauseAndChecksSumMismatch() {
        val exact = NaturalLanguageBillParser.parseBatch(
            input = "午餐20，晚餐30，共50",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertNull(exact.errorMessage)
        assertNull(exact.warningMessage)
        assertEquals(2, exact.bills.size)
        assertEquals(listOf(2_000L, 3_000L), exact.bills.map { it.amountCents })
        assertEquals(5_000L, exact.bills.sumOf { it.amountCents })

        // Mismatched summary total should still not double-count, and should emit a review warning
        val mismatch = NaturalLanguageBillParser.parseBatch(
            input = "午餐20，晚餐30，合计60元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(2, mismatch.bills.size)
        assertEquals(5_000L, mismatch.bills.sumOf { it.amountCents })
        assertNotNull(mismatch.warningMessage)
    }

    @Test
    fun mergesDiscountAndActualPaidClausesIntoSingleNetTransaction() {
        val withActualPay = NaturalLanguageBillParser.parseBatch(
            input = "打车25元，优惠5元，实付20元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertNull(withActualPay.errorMessage)
        assertNull(withActualPay.warningMessage)
        assertEquals(1, withActualPay.bills.size)
        assertEquals(2_000L, withActualPay.bills[0].amountCents)
        assertEquals("交通", withActualPay.bills[0].categoryName)

        // General discount-only phrase without explicit actual-pay also deducts net amount
        val discountOnly = NaturalLanguageBillParser.parseBatch(
            input = "外卖35元，满减8元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(1, discountOnly.bills.size)
        assertEquals(2_700L, discountOnly.bills[0].amountCents)
    }

    @Test
    fun ignoresQuantityMeasureUnitsWhenExtractingAmounts() {
        val result = NaturalLanguageBillParser.parseBatch(
            input = "12月25日买了2件衣服花了199元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertNull(result.errorMessage)
        assertEquals(1, result.bills.size)
        assertEquals(19_900L, result.bills[0].amountCents)
        assertEquals("购物", result.bills[0].categoryName)
        assertEquals(LocalDate.of(2026, 12, 25), billDate(result.bills[0].occurredAt))
        assertTrue(result.bills[0].note.contains("2件衣服"))

        // Additional general quantity phrases
        val multiUnits = NaturalLanguageBillParser.parseBatch(
            input = "买了3盒牛奶花了36元，十二双袜子24元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(2, multiUnits.bills.size)
        assertEquals(listOf(3_600L, 2_400L), multiUnits.bills.map { it.amountCents })
    }

    @Test
    fun resolvesCrossDayExplicitTodayWithoutOverridingFromYesterday() {
        val crossDay = NaturalLanguageBillParser.parseBatch(
            input = "昨天吃饭一百二，今天早餐八块五",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertNull(crossDay.errorMessage)
        assertEquals(2, crossDay.bills.size)
        assertEquals(12_000L, crossDay.bills[0].amountCents)
        assertEquals(LocalDate.of(2026, 12, 26), billDate(crossDay.bills[0].occurredAt))
        assertEquals(850L, crossDay.bills[1].amountCents)
        assertEquals(LocalDate.of(2026, 12, 27), billDate(crossDay.bills[1].occurredAt))

        // Omitted dates still inherit the most recent explicit date
        val inherited = NaturalLanguageBillParser.parseBatch(
            input = "昨天 午餐32，拿铁18，打车15",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(3, inherited.bills.size)
        assertTrue(inherited.bills.all { billDate(it.occurredAt) == LocalDate.of(2026, 12, 26) })
    }

    @Test
    fun preservesSalaryIncomeAndTransferParsing() {
        val salary = NaturalLanguageBillParser.parseBatch(
            input = "发了1.2万工资到招行",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(1, salary.bills.size)
        assertEquals(TransactionType.INCOME, salary.bills[0].type)
        assertEquals(1_200_000L, salary.bills[0].amountCents)
        assertEquals("招商储蓄卡", salary.bills[0].accountName)

        val transfer = NaturalLanguageBillParser.parseBatch(
            input = "微信转到支付宝200元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(1, transfer.bills.size)
        assertEquals(TransactionType.TRANSFER, transfer.bills[0].type)
        assertEquals(20_000L, transfer.bills[0].amountCents)
        assertEquals("微信钱包", transfer.bills[0].accountName)
        assertEquals("支付宝", transfer.bills[0].targetAccountName)
    }

    @Test
    fun wholeOrderSummaryWithActualPayAllocatesProportionallyAndPreservesExactTotal() {
        val discounted = NaturalLanguageBillParser.parseBatch(
            input = "咖啡15元，蛋糕20元，合计35元，微信实付30元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertNull(discounted.errorMessage)
        assertEquals(2, discounted.bills.size)
        assertEquals(3_000L, discounted.bills.sumOf { it.amountCents })
        assertTrue(discounted.bills.all { it.accountName == "微信钱包" })
        assertNotNull(discounted.warningMessage)

        val exactPay = NaturalLanguageBillParser.parseBatch(
            input = "咖啡15元，蛋糕20元，合计35元，微信实付35元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertNull(exactPay.errorMessage)
        assertEquals(2, exactPay.bills.size)
        assertEquals(listOf(1_500L, 2_000L), exactPay.bills.map { it.amountCents })
        assertTrue(exactPay.bills.all { it.accountName == "微信钱包" })
        assertNull(exactPay.warningMessage)

        val summaryDiscountAndPay = NaturalLanguageBillParser.parseBatch(
            input = "咖啡15元，蛋糕20元，合计35元，优惠5元，微信实付30元",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertEquals(2, summaryDiscountAndPay.bills.size)
        assertEquals(3_000L, summaryDiscountAndPay.bills.sumOf { it.amountCents })
        assertTrue(summaryDiscountAndPay.bills.all { it.accountName == "微信钱包" })
    }

    @Test
    fun inheritsPreviousMonthWhenSubsequentSegmentOmitsMonth() {
        val riResult = NaturalLanguageBillParser.parseBatch(
            input = "12月25日午餐20，26日晚餐30",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertNull(riResult.errorMessage)
        assertEquals(2, riResult.bills.size)
        assertEquals(listOf(2_000L, 3_000L), riResult.bills.map { it.amountCents })
        assertEquals(LocalDate.of(2026, 12, 25), billDate(riResult.bills[0].occurredAt))
        assertEquals(LocalDate.of(2026, 12, 26), billDate(riResult.bills[1].occurredAt))
        assertTrue(!riResult.bills[1].note.contains("26日"))

        val haoResult = NaturalLanguageBillParser.parseBatch(
            input = "12月25日午餐20，26号晚餐30",
            accounts = accounts,
            categories = categories,
            now = fixedNow,
            zoneId = zone
        )
        assertNull(haoResult.errorMessage)
        assertEquals(2, haoResult.bills.size)
        assertEquals(listOf(2_000L, 3_000L), haoResult.bills.map { it.amountCents })
        assertEquals(LocalDate.of(2026, 12, 25), billDate(haoResult.bills[0].occurredAt))
        assertEquals(LocalDate.of(2026, 12, 26), billDate(haoResult.bills[1].occurredAt))
    }
}
