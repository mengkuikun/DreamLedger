package com.dreamledger.app.domain.util

import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun parsesTwoDigitAndCrossYearDatesOnNewYearsDayWithMultiClauseBatch() {
        val newYearsDay2027 = LocalDateTime.of(2027, 1, 1, 3, 56)
        val extendedAccounts = accounts + AccountModel(
            6L, "农业银行", AccountType.BANK, 100000L, 0L, "landmark", 0xFF10B981L
        )
        val extendedCategories = categories + CategoryModel(
            6L, "娱乐", TransactionType.EXPENSE, "gamepad", 0xFF8B5CF6L
        )

        val res = NaturalLanguageBillParser.parseBatch(
            input = "26年12月31日，早餐买了一个肉包微信花了2元，买动车票微信花了9元，候补动车票取消了手续费收了2元，打车到车站微信花了5.15元，打车到科技园农行卡花了4.53元，但是优惠了1.88，朋友生日微信给他发了52买肯德基，网吧下午六小时券招商卡花了39.9，晚餐吃火锅微信花了66，买了两瓶饮料微信花了8.5，网吧通宵券微信花了39.9",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = newYearsDay2027,
            zoneId = zone
        )
        assertNull(res.errorMessage)
        assertEquals(10, res.bills.size)

        // Every single bill must land on 2026-12-31, NOT 2027-12-31, and none should falsely trigger voucher hoarding
        res.bills.forEach { bill ->
            val date = Instant.ofEpochMilli(bill.occurredAt).atZone(zone).toLocalDate()
            assertEquals("Expected 2026-12-31 for ${bill.rawSegment}", LocalDate.of(2026, 12, 31), date)
            assertEquals("Expected EXPENSE for ${bill.rawSegment}", TransactionType.EXPENSE, bill.type)
            org.junit.Assert.assertFalse("On-the-spot voucher spend must stay normal expense: ${bill.rawSegment}", bill.saveAsVoucher)
        }

        // Discounted taxi ride: 4.53 - 1.88 = 2.65 (265 cents) on 农业银行
        val discountedTaxi = res.bills[4]
        assertEquals(265L, discountedTaxi.amountCents)
        assertEquals("交通", discountedTaxi.categoryName)
        assertEquals("农业银行", discountedTaxi.accountName)

        // Outgoing gift ("给他发了52买肯德基") must be EXPENSE, not INCOME
        val gift = res.bills[5]
        assertEquals(TransactionType.EXPENSE, gift.type)
        assertEquals(5200L, gift.amountCents)
        assertEquals("餐饮", gift.categoryName)

        // Net-cafe vouchers classify cleanly into 娱乐
        assertEquals("娱乐", res.bills[6].categoryName)
        assertEquals("招商储蓄卡", res.bills[6].accountName)
        assertEquals(3990L, res.bills[6].amountCents)
        assertEquals("娱乐", res.bills[9].categoryName)
        assertEquals(3990L, res.bills[9].amountCents)

        // Year-less "12月31日" entered on 2027-01-01 must also roll back to 2026-12-31
        val bareMonthDay = NaturalLanguageBillParser.parseBatch(
            input = "12月31日 午饭20",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = newYearsDay2027,
            zoneId = zone
        )
        assertEquals(1, bareMonthDay.bills.size)
        assertEquals(
            LocalDate.of(2026, 12, 31),
            Instant.ofEpochMilli(bareMonthDay.bills[0].occurredAt).atZone(zone).toLocalDate()
        )
    }

    @Test
    fun parsesDiscountChannelsIntoStructuredNotesAndPreservesNetAmounts() {
        val extendedAccounts = accounts + AccountModel(
            6L, "农业银行", AccountType.BANK, 100000L, 0L, "landmark", 0xFF10B981L
        )
        val extendedCategories = categories + CategoryModel(
            7L, "购物", TransactionType.EXPENSE, "shopping_bag", 0xFFEC4899L
        )

        // 1. Bank instant-rebate voucher (农行卡立减金)
        val abc = NaturalLanguageBillParser.parseBatch(
            input = "打车到动车站农行卡花了4.53元，农行卡立减金减了1.88",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, abc.bills.size)
        assertEquals(265L, abc.bills[0].amountCents)
        assertEquals("农业银行", abc.bills[0].accountName)
        assertTrue("Expected 农行立减金 tag in note: ${abc.bills[0].note}", abc.bills[0].note.contains("农行立减金 -¥1.88"))

        // 2. Inline Alipay Tap discount without comma (支付宝碰一下立减)
        val alipayTap = NaturalLanguageBillParser.parseBatch(
            input = "买饮料8.5元支付宝碰一下立减1.5元",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, alipayTap.bills.size)
        assertEquals(700L, alipayTap.bills[0].amountCents)
        assertEquals("支付宝", alipayTap.bills[0].accountName)
        assertTrue("Expected 支付宝碰一下立减 tag in note: ${alipayTap.bills[0].note}", alipayTap.bills[0].note.contains("支付宝碰一下立减 -¥1.50"))

        // 3. Stacked discounts (满减 + 国补)
        val stacked = NaturalLanguageBillParser.parseBatch(
            input = "淘宝买外套299元，满减30，再用国补优惠40",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, stacked.bills.size)
        assertEquals(22900L, stacked.bills[0].amountCents)
        assertTrue(stacked.bills[0].note.contains("满减 -¥30"))
        assertTrue(stacked.bills[0].note.contains("国补 -¥40"))

        // 4. WeChat voucher & UnionPay instant rebate
        val wxAndUnion = NaturalLanguageBillParser.parseBatch(
            input = "买咖啡25元，微信立减金抵扣5元，便利店买零食20元，云闪付立减3元",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(2, wxAndUnion.bills.size)
        assertEquals(2000L, wxAndUnion.bills[0].amountCents)
        assertTrue(wxAndUnion.bills[0].note.contains("微信立减金 -¥5"))
        assertEquals(1700L, wxAndUnion.bills[1].amountCents)
        assertTrue(wxAndUnion.bills[1].note.contains("云闪付立减 -¥3"))

        // 5. Standalone post-purchase cashback stays INCOME
        val cashback = NaturalLanguageBillParser.parseBatch(
            input = "农行卡刷卡返现10元",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, cashback.bills.size)
        assertEquals(TransactionType.INCOME, cashback.bills[0].type)
        assertEquals(1000L, cashback.bills[0].amountCents)
        assertEquals("农业银行", cashback.bills[0].accountName)
    }

    @Test
    fun parsesExplicitVoucherHoardingAndMixedBatchesWithoutFalsePositives() {
        val extendedAccounts = accounts + listOf(
            AccountModel(6L, "农业银行", AccountType.BANK, 100000L, 0L, "landmark", 0xFF10B981L),
            AccountModel(7L, "团购卡券", AccountType.PREPAID, 0L, 0L, "ticket", 0xFFF59E0BL)
        )
        val extendedCategories = categories + CategoryModel(
            6L, "娱乐", TransactionType.EXPENSE, "gamepad", 0xFF8B5CF6L
        )

        // 1. Single voucher hoarding ("囤了张")
        val single = NaturalLanguageBillParser.parseBatch(
            input = "微信囤了张电影通宵券39.9",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertNull(single.errorMessage)
        assertEquals(1, single.bills.size)
        assertTrue(single.bills[0].saveAsVoucher)
        assertEquals(1, single.bills[0].voucherCount)
        assertEquals(3990L, single.bills[0].amountCents)
        assertEquals("微信钱包", single.bills[0].accountName)
        assertEquals("娱乐", single.bills[0].categoryName)
        assertEquals("电影通宵券", single.bills[0].note)

        // 2. Arabic multi-use punch card ("3次卡")
        val punchCard = NaturalLanguageBillParser.parseBatch(
            input = "农行囤咖啡3次卡99元",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, punchCard.bills.size)
        assertTrue(punchCard.bills[0].saveAsVoucher)
        assertEquals(3, punchCard.bills[0].voucherCount)
        assertEquals(9900L, punchCard.bills[0].amountCents)
        assertEquals("农业银行", punchCard.bills[0].accountName)
        assertEquals("饮品", punchCard.bills[0].categoryName)
        assertEquals("咖啡3次卡", punchCard.bills[0].note)

        // 3. Explicit "放团购卡券" must NOT shadow the real payment account ("支付宝")
        val explicitTarget = NaturalLanguageBillParser.parseBatch(
            input = "支付宝买火锅团购券88放团购卡券",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, explicitTarget.bills.size)
        assertTrue(explicitTarget.bills[0].saveAsVoucher)
        assertEquals(1, explicitTarget.bills[0].voucherCount)
        assertEquals(8800L, explicitTarget.bills[0].amountCents)
        assertEquals("支付宝", explicitTarget.bills[0].accountName)
        assertEquals("火锅团购券", explicitTarget.bills[0].note)

        // 4. Comma-separated trailing hoarding tag ("，放卡券")
        val trailingTag = NaturalLanguageBillParser.parseBatch(
            input = "支付宝买火锅团购券88，放卡券",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, trailingTag.bills.size)
        assertTrue(trailingTag.bills[0].saveAsVoucher)
        assertEquals(8800L, trailingTag.bills[0].amountCents)
        assertEquals("支付宝", trailingTag.bills[0].accountName)

        // 5. Chinese numeral punch card ("十次卡")
        val chinesePunchCard = NaturalLanguageBillParser.parseBatch(
            input = "微信买咖啡十次卡180",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(1, chinesePunchCard.bills.size)
        assertTrue(chinesePunchCard.bills[0].saveAsVoucher)
        assertEquals(10, chinesePunchCard.bills[0].voucherCount)
        assertEquals(18000L, chinesePunchCard.bills[0].amountCents)

        // 6. Mixed batch: normal expense + hoarded 代金券 (must NOT be misclassified as a discount!) + normal expense
        val mixed = NaturalLanguageBillParser.parseBatch(
            input = "午饭微信25，农行囤两张火锅代金券176，打车12",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(3, mixed.bills.size)
        assertFalse(mixed.bills[0].saveAsVoucher)
        assertEquals(2500L, mixed.bills[0].amountCents)
        assertTrue(mixed.bills[1].saveAsVoucher)
        assertEquals(2, mixed.bills[1].voucherCount)
        assertEquals(17600L, mixed.bills[1].amountCents)
        assertEquals("农业银行", mixed.bills[1].accountName)
        assertFalse(mixed.bills[2].saveAsVoucher)
        assertEquals(1200L, mixed.bills[2].amountCents)

        // 7. Non-hoarding voucher purchase stays normal expense by default (user can 1-tap toggle in UI)
        val onSpot = NaturalLanguageBillParser.parseBatch(
            input = "美团买火锅团购券88，网吧通宵券微信花了39.9",
            accounts = extendedAccounts,
            categories = extendedCategories,
            now = now,
            zoneId = zone
        )
        assertEquals(2, onSpot.bills.size)
        assertFalse(onSpot.bills[0].saveAsVoucher)
        assertFalse(onSpot.bills[1].saveAsVoucher)
    }
}


