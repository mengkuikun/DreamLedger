package com.dreamledger.app.data.importer

import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ExternalBillImporterTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private val accounts = listOf(
        AccountModel(1L, "微信钱包", AccountType.EWALLET, 10000L, 0L, "wallet", 0xFF18A058L),
        AccountModel(2L, "支付宝", AccountType.EWALLET, 20000L, 0L, "smartphone", 0xFF0D84FFL),
        AccountModel(3L, "招商储蓄卡", AccountType.BANK, 500000L, 0L, "landmark", 0xFF5B6CF9L),
        AccountModel(5L, "现金", AccountType.CASH, 86000L, 0L, "banknote", 0xFFF59E0BL),
        AccountModel(4L, "信用账户", AccountType.CREDIT, -10000L, 2000000L, "credit_card", 0xFFE5484DL)
    )

    private val categories = listOf(
        CategoryModel(1L, "餐饮", TransactionType.EXPENSE, "utensils", 0xFFFF6B4AL),
        CategoryModel(2L, "饮品", TransactionType.EXPENSE, "coffee", 0xFFB45309L),
        CategoryModel(3L, "交通", TransactionType.EXPENSE, "car", 0xFF3482FFL),
        CategoryModel(4L, "购物", TransactionType.EXPENSE, "shopping_bag", 0xFFEC4899L),
        CategoryModel(5L, "娱乐", TransactionType.EXPENSE, "gamepad_2", 0xFF8B5CF6L),
        CategoryModel(6L, "医疗", TransactionType.EXPENSE, "heart_pulse", 0xFFEF4444L),
        CategoryModel(7L, "其他", TransactionType.EXPENSE, "ellipsis", 0xFF64748BL),
        CategoryModel(10L, "红包", TransactionType.INCOME, "gift", 0xFFE5484DL),
        CategoryModel(11L, "理财", TransactionType.INCOME, "trending_up", 0xFF18A058L),
        CategoryModel(12L, "其他", TransactionType.INCOME, "coins", 0xFF64748BL)
    )

    @Test
    fun parsesWeChatXlsxWithPartialRefundOrderIdDedupAndNeutralFilter() {
        val xlsxBytes = buildMinimalXlsx(
            rows = listOf(
                listOf("微信支付账单明细"),
                listOf("起始时间：[2026-12-01 00:00:00] 终止时间：[2026-12-24 23:59:59]"),
                listOf("交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)", "支付方式", "当前状态", "交易单号", "商户单号", "备注"),
                // Inline partial refund: ¥18.50 - ¥5.50 = ¥13.00 net expense
                listOf("2026-12-20 12:30:05", "商户消费", "瑞幸咖啡", "生椰拿铁", "支出", "¥18.50", "零钱", "已退款(￥5.50)", "4200002100001", "m1", "/"),
                listOf("2026-12-20 18:15:00", "微信红包", "好友小明", "红包", "收入", "¥200.00", "/", "已存入零钱", "4200002100002", "m2", "/"),
                // Exact order ID duplicate against existing DB
                listOf("2026-12-21 09:00:10", "商户消费", "滴滴出行", "快车", "支出", "¥25.00", "招商银行储蓄卡", "支付成功", "4200002100003", "m3", "/"),
                // Neutral transfer row ("/") -> skipped
                listOf("2026-12-21 10:00:00", "零钱通转入", "零钱通", "转入", "/", "¥500.00", "零钱", "支付成功", "4200002100004", "m4", "/"),
                // Full refund -> skipped
                listOf("2026-12-22 11:00:00", "商户消费", "某餐厅", "外卖", "支出", "¥40.00", "零钱", "已全额退款", "4200002100005", "m5", "/")
            )
        )

        val preview = ExternalBillImporter.parseBytes(
            bytes = xlsxBytes,
            fileName = "微信支付账单(20261201-20261224).xlsx",
            accounts = accounts,
            categories = categories,
            existingSignatures = listOf(
                ExistingBillSignature(
                    type = TransactionType.EXPENSE,
                    amountCents = 2500L,
                    occurredAt = 0L,
                    externalTxKey = "WECHAT:4200002100003"
                )
            ),
            zoneId = zone
        )

        assertEquals(ExternalBillPlatform.WECHAT, preview.platform)
        assertNotNull(preview.dateRangeStartMillis)
        assertNotNull(preview.dateRangeEndMillis)
        assertEquals(5, preview.totalDataRows)
        assertEquals(2, preview.importableItems.size)
        assertEquals(1, preview.duplicateCount)
        assertEquals(1, preview.neutralSkippedCount)
        assertEquals(1, preview.closedOrFullRefundCount)
        assertEquals(1, preview.refundAdjustedCount)
        assertEquals(1300L, preview.totalExpenseCents)
        assertEquals(20000L, preview.totalIncomeCents)

        val coffee = preview.importableItems[0]
        assertEquals(1300L, coffee.amountCents)
        assertEquals(550L, coffee.refundedCents)
        assertEquals("WECHAT:4200002100001", coffee.externalTxKey)
        assertEquals("饮品", coffee.categoryName)
        assertFalse(coffee.needsCategoryReview)
    }

    @Test
    fun parsesWeChatLegacyCsvWithQuotedCommasAndZeroNewOnReimport() {
        val bomCsv = "\uFEFF" + """
            微信支付账单明细
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-18 08:30:00,商户消费,"盒马鲜生,朝阳店","牛奶,吐司",支出,"¥1,028.50",零钱,支付成功,	420000999001	,m901,/
            2026-12-18 08:30:20,商户消费,"盒马鲜生,朝阳店","纸巾",支出,¥1028.50,零钱,支付成功,	420000999002	,m902,/
        """.trimIndent()

        // First import: two same-minute, same-amount purchases with DISTINCT order IDs MUST BOTH import!
        val first = ExternalBillImporter.parseBytes(
            bytes = bomCsv.toByteArray(Charsets.UTF_8),
            fileName = "wechat_legacy.csv",
            accounts = accounts,
            categories = categories,
            zoneId = zone
        )
        assertEquals(2, first.importableItems.size)
        assertEquals(102850L, first.importableItems[0].amountCents)
        assertEquals("WECHAT:420000999001", first.importableItems[0].externalTxKey)
        assertEquals("WECHAT:420000999002", first.importableItems[1].externalTxKey)

        // Second import of the exact same file: 0 new rows, 2 exact duplicates!
        val existingAfterFirst = first.importableItems.map {
            ExistingBillSignature(it.type, it.amountCents, it.occurredAt, it.externalTxKey)
        }
        val second = ExternalBillImporter.parseBytes(
            bytes = bomCsv.toByteArray(Charsets.UTF_8),
            fileName = "wechat_legacy.csv",
            accounts = accounts,
            categories = categories,
            existingSignatures = existingAfterFirst,
            zoneId = zone
        )
        assertEquals(0, second.importableItems.size)
        assertEquals(2, second.duplicateCount)
    }

    @Test
    fun parsesAlipayNewCsvWithOfficialCategoryMapPartialRefundNettingAndReviewFlag() {
        val csvContent = """
            支付宝交易记录明细查询
            ---------------------------------
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-12-22 10:00:00,服饰装扮,优衣库官方旗舰店,u@ali,冬季羽绒服,支出,399.00,花呗,交易成功,202612220001,M_UNIQLO_1,
            2026-12-22 16:00:00,退款,优衣库官方旗舰店,u@ali,退款-冬季羽绒服差价,收入,100.00,花呗,退款成功,202612220001_REF,M_UNIQLO_1,
            2026-12-22 12:00:00,文化休闲,万达影城,w@ali,IMAX电影票,支出,68.00,支付宝,交易成功,202612220002,M_WANDA_2,
            2026-12-22 14:00:00,信用借还,花呗,hb,花呗还款,不计收支,500.00,招商银行,交易成功,202612220003,M_HB_3,
            2026-12-22 15:00:00,其他,神秘小店XYZ,x@ali,杂项服务,支出,19.90,支付宝,交易成功,202612220004,M_XYZ_4,
        """.trimIndent()

        val preview = ExternalBillImporter.parseBytes(
            bytes = csvContent.toByteArray(Charsets.UTF_8),
            fileName = "alipay_new.csv",
            accounts = accounts,
            categories = categories,
            zoneId = zone
        )

        assertEquals(ExternalBillPlatform.ALIPAY, preview.platform)
        assertEquals(3, preview.importableItems.size)
        assertEquals(1, preview.neutralSkippedCount)
        assertEquals(1, preview.closedOrFullRefundCount)
        assertEquals(1, preview.refundAdjustedCount)
        // Net expense = (399 - 100) + 68 + 19.90 = 386.90
        assertEquals(38690L, preview.totalExpenseCents)
        assertEquals(0L, preview.totalIncomeCents)

        val uniqlo = preview.importableItems[0]
        assertEquals(29900L, uniqlo.amountCents)
        assertEquals(10000L, uniqlo.refundedCents)
        assertEquals("购物", uniqlo.categoryName)
        assertEquals("信用账户", uniqlo.accountName)

        val cinema = preview.importableItems[1]
        assertEquals("娱乐", cinema.categoryName)

        val mystery = preview.importableItems[2]
        assertEquals("其他", mystery.categoryName)
    }

    @Test
    fun parsesAlipayLegacyGbkCsvAndFlagsSuspectedDuplicateWhenNoOrderId() {
        val legacyCsv = """
            支付宝交易记录明细查询
            交易创建时间,付款时间,交易对方,商品名称,金额（元）,收/支,交易状态,备注
            2026-12-22 12:10:00,2026-12-22 12:10:05,兰州拉面,牛肉面大碗,28.50,支出,交易成功,
            2026-12-22 13:00:00,2026-12-22 13:00:01,神秘商户ABC,未知商品,15.00,支出,交易成功,
        """.trimIndent()

        val existingNoodleTime = LocalDateTime.of(2026, 12, 22, 12, 10, 0).atZone(zone).toInstant().toEpochMilli()
        val gbkBytes = legacyCsv.toByteArray(Charset.forName("GB18030"))
        val preview = ExternalBillImporter.parseBytes(
            bytes = gbkBytes,
            fileName = "alipay_legacy_gbk.csv",
            accounts = accounts,
            categories = categories,
            existingSignatures = listOf(
                ExistingBillSignature(TransactionType.EXPENSE, 2850L, existingNoodleTime, externalTxKey = null)
            ),
            zoneId = zone
        )

        assertEquals(ExternalBillPlatform.ALIPAY, preview.platform)
        assertEquals(1, preview.suspectedDuplicateCount)
        assertEquals(1, preview.importableItems.size)
        // Unmatched merchant falls back to 其他 with needsCategoryReview = true
        val unknown = preview.importableItems[0]
        assertEquals("其他", unknown.categoryName)
        assertTrue(unknown.needsCategoryReview)
    }

    @Test
    fun learnedMerchantRuleOverridesCategoryWhileRespectingExplicitPayMethod() {
        val csv = """
            微信支付账单明细
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-23 09:00:00,商户消费,公司楼下神秘便利店,早餐,支出,¥12.00,招商银行储蓄卡(8888),支付成功,42000088801,m88,
            2026-12-23 10:00:00,商户消费,公司楼下神秘便利店,午餐,支出,¥18.00,/,支付成功,42000088802,m89,
        """.trimIndent()

        val merchantKey = ExternalBillImporter.buildMerchantKey("公司楼下神秘便利店", "早餐", TransactionType.EXPENSE)
        // Simulate legacy rule that still carries an old accountId (微信钱包 = 1L)
        val legacyRule = MerchantCategoryRule(
            merchantKey = merchantKey,
            type = TransactionType.EXPENSE,
            categoryId = 6L, // User explicitly remapped this merchant to "医疗"
            accountId = 1L
        )

        val preview = ExternalBillImporter.parseBytes(
            bytes = csv.toByteArray(Charsets.UTF_8),
            fileName = "wechat_rule_test.csv",
            accounts = accounts,
            categories = categories,
            merchantRules = listOf(legacyRule),
            zoneId = zone
        )

        assertEquals(2, preview.importableItems.size)
        // Row 1 has explicit bank card -> category uses learned rule, account MUST respect explicit 招商储蓄卡
        val explicitPayItem = preview.importableItems[0]
        assertEquals("医疗", explicitPayItem.categoryName)
        assertEquals("招商储蓄卡", explicitPayItem.accountName)
        assertFalse(explicitPayItem.needsCategoryReview)

        // Row 2 has missing payMethod ("/") -> category uses learned rule, falls back to legacy rule account
        val missingPayItem = preview.importableItems[1]
        assertEquals("医疗", missingPayItem.categoryName)
        assertEquals("微信钱包", missingPayItem.accountName)
    }

    @Test
    fun normalizesScientificNotationOrderIdsSafely() {
        assertEquals("42000012345600000000", ExternalBillImporter.normalizeOrderId("4.20000123456E+19"))
        assertEquals("202612240001", ExternalBillImporter.normalizeOrderId("\t'202612240001 "))
    }

    @Test
    fun weChatLingQianMapsToWeChatWalletInsteadOfCashAndMatchesBankBrandPrecisely() {
        val wechatWallet = accounts.first { it.name == "微信钱包" }
        val alipay = accounts.first { it.name == "支付宝" }

        assertEquals(
            "微信钱包",
            ExternalBillImporter.resolvePaymentAccount("零钱", ExternalBillPlatform.WECHAT, accounts, wechatWallet).name
        )
        assertEquals(
            "微信钱包",
            ExternalBillImporter.resolvePaymentAccount("零钱通", ExternalBillPlatform.WECHAT, accounts, wechatWallet).name
        )
        assertEquals(
            "招商储蓄卡",
            ExternalBillImporter.resolvePaymentAccount("招商银行储蓄卡(8888)", ExternalBillPlatform.WECHAT, accounts, wechatWallet).name
        )
        // Unrelated bank card must fall back to platform wallet instead of wrongly deducting 招商储蓄卡
        assertEquals(
            "微信钱包",
            ExternalBillImporter.resolvePaymentAccount("中国银行储蓄卡(1234)", ExternalBillPlatform.WECHAT, accounts, wechatWallet).name
        )
        assertEquals(
            "支付宝",
            ExternalBillImporter.resolvePaymentAccount("账户余额", ExternalBillPlatform.ALIPAY, accounts, alipay).name
        )
        assertEquals(
            "信用账户",
            ExternalBillImporter.resolvePaymentAccount("花呗", ExternalBillPlatform.ALIPAY, accounts, alipay).name
        )
    }

    @Test
    fun weakRefundMatchingEnforces30DayWindowAndIsOrderIndependentOnAmbiguousCandidates() {
        // F4: Weak match 31 days prior -> must NOT auto-deduct, refund stays skipped (never leaked as income)
        val over30DaysCsv = """
            支付宝交易记录明细查询
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-11-01 10:00:00,服饰装扮,优衣库官方旗舰店,u@ali,冬季羽绒服,支出,399.00,支付宝,交易成功,ORD_OLD_01,M_OLD,
            2026-12-02 10:00:00,退款,优衣库官方旗舰店,u@ali,退款-冬季羽绒服,收入,100.00,支付宝,交易成功,ORD_REF_01,M_REF,
        """.trimIndent()
        val over30Preview = ExternalBillImporter.parseBytes(
            bytes = over30DaysCsv.toByteArray(Charsets.UTF_8),
            fileName = "f4.csv",
            accounts = accounts,
            categories = categories,
            zoneId = zone
        )
        assertEquals(1, over30Preview.importableItems.size)
        assertEquals(39900L, over30Preview.importableItems.single().amountCents)
        assertEquals(0L, over30Preview.totalIncomeCents)
        assertEquals(1, over30Preview.closedOrFullRefundCount)

        // F5 & F6: Two ambiguous same-merchant expenses (300 & 310), weak refund 100 -> neither auto-deducted regardless of row order
        val csvOrderAB = """
            支付宝交易记录明细查询
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-12-01 10:00:00,服饰装扮,优衣库官方旗舰店,u@ali,冬季外套,支出,300.00,支付宝,交易成功,ORD_A_001,MA,
            2026-12-02 10:00:00,服饰装扮,优衣库官方旗舰店,u@ali,冬季外套,支出,310.00,支付宝,交易成功,ORD_B_002,MB,
            2026-12-05 10:00:00,退款,优衣库官方旗舰店,u@ali,退款-冬季外套,收入,100.00,支付宝,退款成功,ORD_R_003,MR,
        """.trimIndent()
        val csvOrderBA = """
            支付宝交易记录明细查询
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-12-02 10:00:00,服饰装扮,优衣库官方旗舰店,u@ali,冬季外套,支出,310.00,支付宝,交易成功,ORD_B_002,MB,
            2026-12-01 10:00:00,服饰装扮,优衣库官方旗舰店,u@ali,冬季外套,支出,300.00,支付宝,交易成功,ORD_A_001,MA,
            2026-12-05 10:00:00,退款,优衣库官方旗舰店,u@ali,退款-冬季外套,收入,100.00,支付宝,退款成功,ORD_R_003,MR,
        """.trimIndent()

        val previewAB = ExternalBillImporter.parseBytes(
            bytes = csvOrderAB.toByteArray(Charsets.UTF_8),
            fileName = "f5.csv",
            accounts = accounts,
            categories = categories,
            zoneId = zone
        )
        val previewBA = ExternalBillImporter.parseBytes(
            bytes = csvOrderBA.toByteArray(Charsets.UTF_8),
            fileName = "f6.csv",
            accounts = accounts,
            categories = categories,
            zoneId = zone
        )
        assertEquals(2, previewAB.importableItems.size)
        assertEquals(2, previewBA.importableItems.size)
        assertEquals(61000L, previewAB.totalExpenseCents)
        assertEquals(61000L, previewBA.totalExpenseCents)
        assertEquals(0L, previewAB.totalIncomeCents)
        assertEquals(0L, previewBA.totalIncomeCents)
        assertEquals(0, previewAB.refundAdjustedCount)
        assertEquals(0, previewBA.refundAdjustedCount)

        // Inline partial refund + separate refund row for the same order must NOT double-deduct
        val inlinePlusSeparateCsv = """
            微信支付账单明细
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-20 12:30:05,商户消费,瑞幸咖啡,生椰拿铁,支出,¥18.50,零钱,已退款(￥5.50),4200002100001,M_COFFEE_1,/
            2026-12-20 13:00:00,商户消费退款,瑞幸咖啡,退款-生椰拿铁,收入,¥5.50,零钱,退款成功,4200002100001_REF,M_COFFEE_1,/
        """.trimIndent()
        val inlinePreview = ExternalBillImporter.parseBytes(
            bytes = inlinePlusSeparateCsv.toByteArray(Charsets.UTF_8),
            fileName = "wechat_inline_dup.csv",
            accounts = accounts,
            categories = categories,
            zoneId = zone
        )
        assertEquals(1, inlinePreview.importableItems.size)
        assertEquals(1300L, inlinePreview.importableItems.single().amountCents)
        assertEquals(550L, inlinePreview.importableItems.single().refundedCents)
        assertEquals(0L, inlinePreview.totalIncomeCents)
    }

    @Test
    fun flagsKeyedImportMatchingManualBillAsSuspectedDuplicateWhileKeepingDistinctKeyedImports() {
        val manualTime = LocalDateTime.of(2026, 12, 20, 12, 0, 0).atZone(zone).toInstant().toEpochMilli()
        val wechatCsv = """
            微信支付账单明细
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-20 12:01:00,商户消费,瑞幸咖啡,拿铁,支出,¥28.00,零钱,支付成功,420000777001,m701,/
            2026-12-20 14:00:00,商户消费,便利蜂,矿泉水,支出,¥5.00,零钱,支付成功,420000777002,m702,/
            2026-12-20 14:00:25,商户消费,便利蜂,矿泉水,支出,¥5.00,零钱,支付成功,420000777003,m703,/
        """.trimIndent()

        // Existing manual bill (externalTxKey = null) at 12:00 for ¥28.00
        val preview = ExternalBillImporter.parseBytes(
            bytes = wechatCsv.toByteArray(Charsets.UTF_8),
            fileName = "manual_conflict.csv",
            accounts = accounts,
            categories = categories,
            existingSignatures = listOf(
                ExistingBillSignature(
                    type = TransactionType.EXPENSE,
                    amountCents = 2800L,
                    occurredAt = manualTime,
                    externalTxKey = null
                )
            ),
            zoneId = zone
        )

        // ¥28.00 at 12:01 is flagged SUSPECTED_DUPLICATE (not auto-imported); both ¥5.00 keyed bills at 14:00 import cleanly
        assertEquals(1, preview.suspectedDuplicateCount)
        assertEquals(2, preview.importableItems.size)
        assertEquals(1000L, preview.totalExpenseCents)
        val suspected = preview.items.first { it.status == ExternalBillRowStatus.SUSPECTED_DUPLICATE }
        assertEquals("WECHAT:420000777001", suspected.externalTxKey)
    }

    private fun buildMinimalXlsx(rows: List<List<String>>): ByteArray {
        val shared = LinkedHashMap<String, Int>()
        fun intern(s: String): Int = shared.getOrPut(s) { shared.size }

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { rIdx, cols ->
                val rowNum = rIdx + 1
                append("""<row r="$rowNum">""")
                cols.forEachIndexed { cIdx, value ->
                    val colLetter = ('A'.code + cIdx).toChar()
                    val sIdx = intern(value)
                    append("""<c r="$colLetter$rowNum" t="s"><v>$sIdx</v></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val sharedStringsXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?>""")
            append("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${shared.size}" uniqueCount="${shared.size}">""")
            shared.keys.forEach { text ->
                val escaped = text
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                append("<si><t>$escaped</t></si>")
            }
            append("</sst>")
        }

        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zos.write(sharedStringsXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(sheetXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return bos.toByteArray()
    }
}
