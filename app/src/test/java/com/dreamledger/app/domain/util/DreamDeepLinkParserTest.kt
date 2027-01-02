package com.dreamledger.app.domain.util

import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DreamDeepLinkParserTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = LocalDateTime.of(2026, 12, 24, 10, 0)

    private val accounts = listOf(
        AccountModel(1L, "微信钱包", AccountType.EWALLET, 10000L, 0L, "wallet", 0xFF18A058L),
        AccountModel(2L, "支付宝", AccountType.EWALLET, 20000L, 0L, "smartphone", 0xFF0D84FFL),
        AccountModel(3L, "招商储蓄卡", AccountType.BANK, 500000L, 0L, "landmark", 0xFF5B6CF9L)
    )

    private val categories = listOf(
        CategoryModel(1L, "餐饮", TransactionType.EXPENSE, "utensils", 0xFFFF6B4AL),
        CategoryModel(2L, "饮品", TransactionType.EXPENSE, "coffee", 0xFFB45309L),
        CategoryModel(10L, "工资", TransactionType.INCOME, "briefcase", 0xFF18A058L)
    )

    @Test
    fun parsesStructuredExpenseAndTransferDeepLinks() {
        val expense = DreamDeepLinkParser.parseUriString(
            rawUri = "dreamledger://add?type=expense&amount=28.5&account=%E5%BE%AE%E4%BF%A1&category=%E9%A4%90%E9%A5%AE&note=%E7%89%9B%E8%82%89%E9%9D%A2",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertNotNull(expense)
        assertEquals(TransactionType.EXPENSE, expense!!.type)
        assertEquals(2850L, expense.amountCents)
        assertEquals("微信钱包", expense.accountName)
        assertEquals("餐饮", expense.categoryName)
        assertEquals("牛肉面", expense.note)

        val transfer = DreamDeepLinkParser.parseUriString(
            rawUri = "dreamledger://add?type=transfer&amount=500&account=%E6%8B%9B%E8%A1%8C&toAccount=%E6%94%AF%E4%BB%98%E5%AE%9D",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertNotNull(transfer)
        assertEquals(TransactionType.TRANSFER, transfer!!.type)
        assertEquals(50000L, transfer.amountCents)
        assertEquals("招商储蓄卡", transfer.accountName)
        assertEquals("支付宝", transfer.targetAccountName)
    }

    @Test
    fun parsesSpokenTextDeepLinkAndRejectsUnknownSchemes() {
        val spoken = DreamDeepLinkParser.parseUriString(
            rawUri = "dreamledger://add?text=%E5%BE%AE%E4%BF%A1%E4%B9%B0%E6%8B%BF%E9%93%8124.5",
            accounts = accounts,
            categories = categories,
            now = now,
            zoneId = zone
        )
        assertNotNull(spoken)
        assertEquals(2450L, spoken!!.amountCents)
        assertEquals("饮品", spoken.categoryName)
        assertEquals("微信钱包", spoken.accountName)

        assertNull(
            DreamDeepLinkParser.parseUriString(
                rawUri = "https://example.com/add?amount=10",
                accounts = accounts,
                categories = categories
            )
        )
    }

    @Test
    fun parsesLauncherShortcutActions() {
        assertEquals(
            DreamShortcutAction.EXPENSE,
            DreamDeepLinkParser.parseShortcutAction("dreamledger://shortcut?action=expense")
        )
        assertEquals(
            DreamShortcutAction.SPOKEN,
            DreamDeepLinkParser.parseShortcutAction("dreamledger://shortcut?action=spoken")
        )
        assertEquals(
            DreamShortcutAction.TRANSFER,
            DreamDeepLinkParser.parseShortcutAction("dreamledger://shortcut?action=transfer")
        )
        assertNull(DreamDeepLinkParser.parseShortcutAction("dreamledger://add?amount=12"))
        assertNull(DreamDeepLinkParser.parseShortcutAction("dreamledger://shortcut?action=unknown"))
    }
}

