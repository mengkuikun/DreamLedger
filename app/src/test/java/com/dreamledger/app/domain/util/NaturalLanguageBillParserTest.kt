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

class NaturalLanguageBillParserTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = LocalDateTime.of(2026, 12, 23, 14, 0)

    private val accounts = listOf(
        AccountModel(1L, "微信钱包", AccountType.EWALLET, 10000L, 0L, "wallet", 0xFF18A058L),
        AccountModel(2L, "支付宝", AccountType.EWALLET, 20000L, 0L, "smartphone", 0xFF0D84FFL),
        AccountModel(3L, "招商储蓄卡", AccountType.BANK, 500000L, 0L, "landmark", 0xFF5B6CF9L),
        AccountModel(4L, "现金", AccountType.CASH, 5000L, 0L, "banknote", 0xFFF59E0BL),
        AccountModel(5L, "信用账户", AccountType.CREDIT, -10000L, 2000000L, "credit_card", 0xFFE5484DL)
    )

    private val categories = listOf(
        CategoryModel(1L, "餐饮", TransactionType.EXPENSE, "utensils", 0xFFFF6B4AL),
        CategoryModel(2L, "交通", TransactionType.EXPENSE, "car", 0xFF3482FFL),
        CategoryModel(3L, "饮品", TransactionType.EXPENSE, "coffee", 0xFFB45309L),
        CategoryModel(4L, "宠物", TransactionType.EXPENSE, "sparkles", 0xFF0D84FFL, isSystem = false),
        CategoryModel(5L, "其他", TransactionType.EXPENSE, "ellipsis", 0xFF64748BL),
        CategoryModel(10L, "工资", TransactionType.INCOME, "briefcase", 0xFF18A058L),
        CategoryModel(11L, "其他", TransactionType.INCOME, "coins", 0xFF64748BL)
    )

    @Test
    fun parsesSingleSpokenExpenseWithDateTimeAccountAndCategory() {
        val result = NaturalLanguageBillParser.parseBatch(
            input = "昨天下午3点半用微信买拿铁24.5元",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertNull(result.errorMessage)
        assertEquals(1, result.bills.size)
        val bill = result.bills[0]
        assertEquals(TransactionType.EXPENSE, bill.type)
        assertEquals(2450L, bill.amountCents)
        assertEquals("饮品", bill.categoryName)
        assertEquals("微信钱包", bill.accountName)
        val dt = Instant.ofEpochMilli(bill.occurredAt).atZone(zone).toLocalDateTime()
        assertEquals(LocalDate.of(2026, 12, 22), dt.toLocalDate())
        assertEquals(15, dt.hour)
        assertEquals(30, dt.minute)
    }

    @Test
    fun parsesBatchBillsInheritingSharedDate() {
        val result = NaturalLanguageBillParser.parseBatch(
            input = "昨天 午餐牛肉面32，瑞幸咖啡18.5，打车15",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertNull(result.errorMessage)
        assertEquals(3, result.bills.size)
        assertEquals(3200L, result.bills[0].amountCents)
        assertEquals("餐饮", result.bills[0].categoryName)
        assertEquals(1850L, result.bills[1].amountCents)
        assertEquals("饮品", result.bills[1].categoryName)
        assertEquals(1500L, result.bills[2].amountCents)
        assertEquals("交通", result.bills[2].categoryName)
        result.bills.forEach { b ->
            val d = Instant.ofEpochMilli(b.occurredAt).atZone(zone).toLocalDate()
            assertEquals(LocalDate.of(2026, 12, 22), d)
        }
    }

    @Test
    fun parsesInlineNoCommaBatchAndAvoidsDateNumbersAsAmount() {
        val result = NaturalLanguageBillParser.parseBatch(
            input = "2026-12-20 午餐30晚餐45",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertNull(result.errorMessage)
        assertEquals(2, result.bills.size)
        assertEquals(3000L, result.bills[0].amountCents)
        assertEquals(4500L, result.bills[1].amountCents)
        val d = Instant.ofEpochMilli(result.bills[0].occurredAt).atZone(zone).toLocalDate()
        assertEquals(LocalDate.of(2026, 12, 20), d)
    }

    @Test
    fun parsesIncomeAndTransferCorrectly() {
        val incomeRes = NaturalLanguageBillParser.parseBatch(
            input = "发工资12800到招行",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, incomeRes.bills.size)
        assertEquals(TransactionType.INCOME, incomeRes.bills[0].type)
        assertEquals(1280000L, incomeRes.bills[0].amountCents)
        assertEquals("工资", incomeRes.bills[0].categoryName)
        assertEquals("招商储蓄卡", incomeRes.bills[0].accountName)

        val transferRes = NaturalLanguageBillParser.parseBatch(
            input = "招行转微信500",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, transferRes.bills.size)
        val tx = transferRes.bills[0]
        assertEquals(TransactionType.TRANSFER, tx.type)
        assertEquals(50000L, tx.amountCents)
        assertEquals("招商储蓄卡", tx.accountName)
        assertEquals("微信钱包", tx.targetAccountName)
    }

    @Test
    fun matchesCustomCategoryAndRejectsNoAmountInput() {
        val customRes = NaturalLanguageBillParser.parseBatch(
            input = "支付宝 宠物猫粮88",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, customRes.bills.size)
        assertEquals("宠物", customRes.bills[0].categoryName)
        assertEquals("支付宝", customRes.bills[0].accountName)

        val emptyAmt = NaturalLanguageBillParser.parseBatch(
            input = "今天心情不错",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertTrue(emptyAmt.bills.isEmpty())
        assertNotNull(emptyAmt.errorMessage)
    }

    @Test
    fun parsesScreenshotSpokenSalaryWithCleanNoteAndMissingBankWarning() {
        val res = NaturalLanguageBillParser.parseBatch(
            input = "发了12000的工资到农行",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertNull(res.errorMessage)
        assertEquals(1, res.bills.size)
        val bill = res.bills[0]
        assertEquals(TransactionType.INCOME, bill.type)
        assertEquals(1200000L, bill.amountCents)
        assertEquals("工资", bill.categoryName)
        assertEquals("", bill.note)
        assertEquals("招商储蓄卡", bill.accountName)
        assertNotNull(bill.accountWarning)
        assertTrue(bill.accountWarning!!.contains("农行"))
    }

    @Test
    fun parsesChineseNumeralsScaledUnitsAndSkipsMonthNumberAsAmount() {
        val wanRes = NaturalLanguageBillParser.parseBatch(
            input = "发了1.2万工资到招行",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, wanRes.bills.size)
        assertEquals(1200000L, wanRes.bills[0].amountCents)
        assertEquals("招商储蓄卡", wanRes.bills[0].accountName)
        assertNull(wanRes.bills[0].accountWarning)
        assertEquals("", wanRes.bills[0].note)

        val cnRes = NaturalLanguageBillParser.parseBatch(
            input = "发了一万二工资到招行，昨天打车花了三十五块五",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertEquals(2, cnRes.bills.size)
        assertEquals(1200000L, cnRes.bills[0].amountCents)
        assertEquals(TransactionType.INCOME, cnRes.bills[0].type)
        assertEquals(3550L, cnRes.bills[1].amountCents)
        assertEquals("交通", cnRes.bills[1].categoryName)
        assertEquals("打车", cnRes.bills[1].note)

        val monthNoteRes = NaturalLanguageBillParser.parseBatch(
            input = "发了12月工资12000到招行",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, monthNoteRes.bills.size)
        assertEquals(1200000L, monthNoteRes.bills[0].amountCents)
        assertEquals("12月工资", monthNoteRes.bills[0].note)
    }
}
