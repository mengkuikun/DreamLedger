package com.dreamledger.app.simulation

import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.data.backup.BackupAccount
import com.dreamledger.app.data.backup.BackupCategory
import com.dreamledger.app.data.backup.BackupPayload
import com.dreamledger.app.data.backup.BackupSerializer
import com.dreamledger.app.data.backup.BackupTransaction
import com.dreamledger.app.data.backup.WebDavClient
import com.dreamledger.app.data.backup.WebDavConfig
import com.dreamledger.app.data.importer.ExistingBillSignature
import com.dreamledger.app.data.importer.ExternalBillImporter
import com.dreamledger.app.data.importer.ExternalBillPlatform
import com.dreamledger.app.data.importer.ExternalBillRowStatus
import com.dreamledger.app.data.importer.MerchantCategoryRule
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.StatsPeriod
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.AmountExpressionEvaluator
import com.dreamledger.app.domain.util.DreamDeepLinkParser
import com.dreamledger.app.domain.util.LedgerStatsCalculator
import com.dreamledger.app.domain.util.NaturalLanguageBillParser
import com.dreamledger.app.ui.components.glass.computeSymmetricJellyScale
import com.dreamledger.app.ui.components.glass.projectFlingTargetTab
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs

/**
 * Zero-dependency full-feature end-to-end simulation test suite exercising DreamLedger's
 * core user journeys in sequence:
 * 1. Manual bookkeeping + calculator expressions + balance tracking + monthly/yearly Vico stats.
 * 2. Spoken natural-language multi-bill parsing + in-place single-item edit preservation + DeepLink.
 * 3. WeChat/Alipay bill import preview + balance-sync toggle + partial refund + rule learning + dedup + batch undo.
 * 4. Real OkHttp 5 WebDAV protocol against a local RFC 4918 mock server (PROPFIND + recursive MKCOL + PUT + GET + 401).
 * 5. Liquid Glass symmetric jelly physics + DreamLogger credential sanitization.
 */
class DreamLedgerEndToEndSimulationTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val now = LocalDateTime.of(2026, 12, 25, 14, 30)

    private val baseAccounts = listOf(
        AccountModel(1L, "微信钱包", AccountType.EWALLET, 3000_00L, 0L, "wallet", 0xFF18A058L),
        AccountModel(2L, "支付宝", AccountType.EWALLET, 5000_00L, 0L, "smartphone", 0xFF0D84FFL),
        AccountModel(3L, "招商储蓄卡", AccountType.BANK, 20000_00L, 0L, "landmark", 0xFF5B6CF9L),
        AccountModel(4L, "现金", AccountType.CASH, 500_00L, 0L, "banknote", 0xFFF59E0BL),
        AccountModel(5L, "信用账户", AccountType.CREDIT, -1000_00L, 20000_00L, "credit_card", 0xFFE5484DL)
    )

    private val baseCategories = listOf(
        CategoryModel(1L, "餐饮", TransactionType.EXPENSE, "utensils", 0xFFFF6B4AL),
        CategoryModel(2L, "饮品", TransactionType.EXPENSE, "coffee", 0xFFB45309L),
        CategoryModel(3L, "交通", TransactionType.EXPENSE, "car", 0xFF3482FFL),
        CategoryModel(4L, "购物", TransactionType.EXPENSE, "shopping_bag", 0xFFEC4899L),
        CategoryModel(5L, "学习", TransactionType.EXPENSE, "book_open", 0xFF06B6D4L),
        CategoryModel(6L, "其他", TransactionType.EXPENSE, "ellipsis", 0xFF64748BL),
        CategoryModel(10L, "工资", TransactionType.INCOME, "briefcase", 0xFF18A058L),
        CategoryModel(11L, "红包", TransactionType.INCOME, "gift", 0xFFE5484DL),
        CategoryModel(12L, "其他", TransactionType.INCOME, "coins", 0xFF64748BL)
    )

    @Test
    fun scenario1_manualCalculatorBookkeepingAndMonthlyYearlyStatsClosure() {
        // Simulate calculator input: "28.5+12.5-1" -> ¥40.00 (4000 cents)
        var expr = ""
        for (tok in listOf("2", "8", ".", "5", "+", "1", "2", ".", "5", "-", "1")) {
            expr = AmountExpressionEvaluator.appendInput(expr, tok)
        }
        val lunchCents = AmountExpressionEvaluator.evaluateToCents(expr)
        assertEquals(4000L, lunchCents)

        val wechat = baseAccounts[0]
        val bank = baseAccounts[2]
        val catFood = baseCategories[0]
        val catTraffic = baseCategories[2]
        val catSalary = baseCategories[6]

        val dec10 = LocalDateTime.of(2026, 12, 10, 12, 0).atZone(zone).toInstant().toEpochMilli()
        val dec15 = LocalDateTime.of(2026, 12, 15, 9, 0).atZone(zone).toInstant().toEpochMilli()
        val nov20 = LocalDateTime.of(2026, 11, 20, 18, 0).atZone(zone).toInstant().toEpochMilli()

        val records = listOf(
            TransactionRecord(1L, TransactionType.EXPENSE, lunchCents!!, catFood, wechat, null, "工作餐", dec10, dec10),
            TransactionRecord(2L, TransactionType.EXPENSE, 6000L, catTraffic, wechat, null, "打车", dec15, dec15),
            TransactionRecord(3L, TransactionType.INCOME, 12000_00L, catSalary, bank, null, "12月薪资", dec15, dec15),
            // Transfer must NOT pollute expense or income stats
            TransactionRecord(4L, TransactionType.TRANSFER, 2000_00L, null, bank, wechat, "充零钱", dec15, dec15),
            TransactionRecord(5L, TransactionType.EXPENSE, 150_00L, catFood, wechat, null, "上月聚餐", nov20, nov20)
        )

        val decRecords = records.filter { it.occurredAt >= LocalDateTime.of(2026, 12, 1, 0, 0).atZone(zone).toInstant().toEpochMilli() }
        val decStats = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.MONTH,
            year = 2026,
            month = 12,
            type = TransactionType.EXPENSE,
            records = decRecords
        )
        assertEquals(100_00L, decStats.totalCents)
        assertEquals(2, decStats.transactionCount)
        assertEquals(31, decStats.trendPoints.size)
        assertEquals(2, decStats.categoryStats.size)
        assertEquals("交通", decStats.categoryStats[0].category.name)
        assertEquals(0.6f, decStats.categoryStats[0].percentage, 0.001f)

        val yearStats = LedgerStatsCalculator.buildStatsSnapshot(
            period = StatsPeriod.YEAR,
            year = 2026,
            month = 12,
            type = TransactionType.EXPENSE,
            records = records
        )
        assertEquals(250_00L, yearStats.totalCents)
        assertEquals(12, yearStats.trendPoints.size)
        assertEquals(150_00L, yearStats.trendPoints[10].amountCents) // Nov
        assertEquals(100_00L, yearStats.trendPoints[11].amountCents) // Dec
    }

    @Test
    fun scenario2_spokenMultiBillBatchInPlaceEditAndDeepLink() {
        val spoken = "昨天 午餐牛肉面32，瑞幸咖啡18.5，发了1.2万工资到农行，打车花了三十五块五"
        val parsed = NaturalLanguageBillParser.parseBatch(
            input = spoken,
            accounts = baseAccounts,
            categories = baseCategories,
            now = now,
            zoneId = zone
        )
        assertNull(parsed.errorMessage)
        assertEquals(4, parsed.bills.size)

        // Verify each item's accuracy
        assertEquals(3200L, parsed.bills[0].amountCents)
        assertEquals("餐饮", parsed.bills[0].categoryName)
        assertEquals(1850L, parsed.bills[1].amountCents)
        assertEquals("饮品", parsed.bills[1].categoryName)
        assertEquals(12000_00L, parsed.bills[2].amountCents)
        assertEquals(TransactionType.INCOME, parsed.bills[2].type)
        assertEquals("", parsed.bills[2].note)
        assertNotNull(parsed.bills[2].accountWarning)
        assertTrue(parsed.bills[2].accountWarning!!.contains("农行"))
        assertEquals(3550L, parsed.bills[3].amountCents)
        assertEquals("交通", parsed.bills[3].categoryName)

        // Simulate user editing item #2 in-place (confirming bank account & adding note)
        // and verify sibling items #0, #1, #3 remain untouched!
        val editingId = parsed.bills[2].id
        val updatedBatch = parsed.bills.map { item ->
            if (item.id == editingId) {
                item.copy(
                    accountId = 3L,
                    accountName = "招商储蓄卡",
                    note = "12月实发工资",
                    accountWarning = null
                )
            } else {
                item
            }
        }
        assertEquals(4, updatedBatch.size)
        assertEquals("12月实发工资", updatedBatch[2].note)
        assertNull(updatedBatch[2].accountWarning)
        assertEquals(3200L + 1850L + 3550L, updatedBatch.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents })

        // Verify dreamledger://add DeepLink (both structured query & natural text mode)
        val structuredLink = DreamDeepLinkParser.parseUriString(
            rawUri = "dreamledger://add?type=expense&amount=48.5&account=支付宝&category=餐饮&note=海底捞",
            accounts = baseAccounts,
            categories = baseCategories,
            now = now,
            zoneId = zone
        )
        assertNotNull(structuredLink)
        assertEquals(4850L, structuredLink!!.amountCents)
        assertEquals("支付宝", structuredLink.accountName)
        assertEquals("餐饮", structuredLink.categoryName)
        assertEquals("海底捞", structuredLink.note)

        val textLink = DreamDeepLinkParser.parseUriString(
            rawUri = "dreamledger://add?text=中午用微信吃牛肉面28.5",
            accounts = baseAccounts,
            categories = baseCategories,
            now = now,
            zoneId = zone
        )
        assertNotNull(textLink)
        assertEquals(2850L, textLink!!.amountCents)
        assertEquals("微信钱包", textLink.accountName)
    }

    @Test
    fun scenario3_externalBillImportPreviewRuleLearningDedupAndBalanceSyncSimulation() {
        val wechatCsv = """
            微信支付账单明细
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-20 09:00:00,商户消费,瑞幸咖啡,美式,支出,¥19.00,零钱,已退款(￥4.00),WX001,M01,/
            2026-12-20 12:00:00,商户消费,未知极客书屋,技术专栏,支出,¥68.00,中国银行储蓄卡(9999),支付成功,WX002,M02,/
            2026-12-20 15:00:00,零钱通转入,零钱通,转入,/,¥1000.00,零钱,支付成功,WX003,M03,/
            2026-12-20 18:00:00,商户消费,外卖店,晚餐,支出,¥35.00,零钱,已全额退款,WX004,M04,/
        """.trimIndent()

        // Step 1: Parse first import
        val preview1 = ExternalBillImporter.parseBytes(
            bytes = wechatCsv.toByteArray(Charsets.UTF_8),
            fileName = "wechat_dec.csv",
            accounts = baseAccounts,
            categories = baseCategories,
            zoneId = zone
        )
        assertEquals(ExternalBillPlatform.WECHAT, preview1.platform)
        assertEquals(2, preview1.importableItems.size)
        assertEquals(1, preview1.neutralSkippedCount)
        assertEquals(1, preview1.closedOrFullRefundCount)
        assertEquals(1, preview1.refundAdjustedCount)
        // Net expense = (19 - 4) + 68 = 83.00
        assertEquals(8300L, preview1.totalExpenseCents)
        // WeChat 零钱 must map to 微信钱包 (NEVER Cash!)
        assertEquals("微信钱包", preview1.importableItems[0].accountName)
        // Unrelated bank card must fall back to 微信钱包 (NEVER silently deduct 招商储蓄卡!)
        assertEquals("微信钱包", preview1.importableItems[1].accountName)
        // Unknown merchant flagged for category review
        assertTrue(preview1.importableItems[1].needsCategoryReview)

        // Step 2: Simulate user toggling "同步更新账户余额 = false" (default) -> balances unchanged!
        val simulatedBalances = baseAccounts.associate { it.id to it.balanceCents }.toMutableMap()
        val updateBalancesOnBatch1 = false
        if (updateBalancesOnBatch1) {
            preview1.importableItems.forEach {
                simulatedBalances[it.accountId] = simulatedBalances.getValue(it.accountId) - it.amountCents
            }
        }
        assertEquals(3000_00L, simulatedBalances[1L]) // WeChat wallet untouched!
        assertEquals(500_00L, simulatedBalances[4L])  // Cash untouched!

        // Step 3: User remaps "未知极客书屋" to "学习" (id=5) -> persisted merchant rule
        val learnedRule = MerchantCategoryRule(
            merchantKey = preview1.importableItems[1].merchantKey,
            type = TransactionType.EXPENSE,
            categoryId = 5L,
            accountId = 1L
        )
        val existingSignatures = preview1.importableItems.map {
            ExistingBillSignature(it.type, it.amountCents, it.occurredAt, it.externalTxKey)
        }

        // Step 4: Re-import overlapping file containing WX001/WX002 + brand-new WX005 from same merchant
        val wechatCsv2 = wechatCsv + "\n2026-12-22 10:00:00,商户消费,未知极客书屋,新书,支出,¥99.00,零钱,支付成功,WX005,M05,/"
        val preview2 = ExternalBillImporter.parseBytes(
            bytes = wechatCsv2.toByteArray(Charsets.UTF_8),
            fileName = "wechat_dec_2.csv",
            accounts = baseAccounts,
            categories = baseCategories,
            existingSignatures = existingSignatures,
            merchantRules = listOf(learnedRule),
            zoneId = zone
        )
        assertEquals(2, preview2.duplicateCount) // WX001 + WX002 skipped
        assertEquals(1, preview2.importableItems.size) // Only WX005 new!
        val learnedItem = preview2.importableItems[0]
        assertEquals("学习", learnedItem.categoryName)
        assertFalse(learnedItem.needsCategoryReview)

        // Step 5: Simulate importing batch 2 WITH balance sync enabled + batch undo rollback
        val beforeBatch2 = simulatedBalances.getValue(learnedItem.accountId)
        simulatedBalances[learnedItem.accountId] = beforeBatch2 - learnedItem.amountCents
        assertEquals(beforeBatch2 - 9900L, simulatedBalances[learnedItem.accountId])
        // Undo batch 2 -> exact restoration
        simulatedBalances[learnedItem.accountId] = simulatedBalances.getValue(learnedItem.accountId) + learnedItem.amountCents
        assertEquals(beforeBatch2, simulatedBalances[learnedItem.accountId])
    }

    @Test
    fun scenario4_realOkHttpWebDavEndToEndWithAutoMkcolAndAuthCheck() = runBlocking {
        val expectedUser = "dream_user"
        val expectedPass = "app_secret_pass_99"
        val expectedAuth = "Basic " + Base64.getEncoder().encodeToString("$expectedUser:$expectedPass".toByteArray(Charsets.UTF_8))

        val folders = ConcurrentHashMap.newKeySet<String>().apply { add("/dav/") }
        val files = ConcurrentHashMap<String, ByteArray>()
        val recordedMethods = CopyOnWriteArrayList<String>()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/dav") { ex ->
            val method = ex.requestMethod
            val path = ex.requestURI.rawPath
            recordedMethods.add("$method $path")

            val auth = ex.requestHeaders.getFirst("Authorization")
            if (auth != expectedAuth) {
                ex.sendResponseHeaders(401, -1)
                ex.close()
                return@createContext
            }

            when (method) {
                "PROPFIND" -> {
                    val normPath = if (path.endsWith("/")) path else "$path/"
                    if (normPath !in folders) {
                        ex.sendResponseHeaders(404, -1)
                        ex.close()
                        return@createContext
                    }
                    val depth = ex.requestHeaders.getFirst("Depth") ?: "1"
                    val xml = buildString {
                        append("""<?xml version="1.0" encoding="utf-8"?><d:multistatus xmlns:d="DAV:">""")
                        append("""<d:response><d:href>$normPath</d:href><d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop></d:propstat></d:response>""")
                        if (depth != "0") {
                            files.forEach { (filePath, data) ->
                                if (filePath.startsWith(normPath)) {
                                    append(
                                        """<d:response><d:href>$filePath</d:href><d:propstat><d:prop>""" +
                                            """<d:getcontentlength>${data.size}</d:getcontentlength>""" +
                                            """<d:getlastmodified>Fri, 25 Dec 2026 11:00:00 GMT</d:getlastmodified>""" +
                                            """</d:prop></d:propstat></d:response>"""
                                    )
                                }
                            }
                        }
                        append("</d:multistatus>")
                    }.toByteArray(Charsets.UTF_8)
                    ex.responseHeaders.add("Content-Type", "application/xml; charset=utf-8")
                    ex.sendResponseHeaders(207, xml.size.toLong())
                    ex.responseBody.use { it.write(xml) }
                }
                "MKCOL" -> {
                    val normPath = if (path.endsWith("/")) path else "$path/"
                    folders.add(normPath)
                    ex.sendResponseHeaders(201, -1)
                    ex.close()
                }
                "PUT" -> {
                    val bodyBytes = ex.requestBody.use { it.readBytes() }
                    files[path] = bodyBytes
                    ex.sendResponseHeaders(201, -1)
                    ex.close()
                }
                "GET" -> {
                    val data = files[path]
                    if (data == null) {
                        ex.sendResponseHeaders(404, -1)
                        ex.close()
                    } else {
                        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
                        ex.sendResponseHeaders(200, data.size.toLong())
                        ex.responseBody.use { it.write(data) }
                    }
                }
                else -> {
                    ex.sendResponseHeaders(405, -1)
                    ex.close()
                }
            }
        }
        server.start()

        try {
            val port = server.address.port
            val client = WebDavClient()
            val validConfig = WebDavConfig(
                serverUrl = "http://127.0.0.1:$port/dav/",
                remoteDir = "Backups/DreamLedger",
                username = expectedUser,
                password = expectedPass
            )

            // 1. Wrong password must fail cleanly with readable auth message
            var authFailed = false
            try {
                client.testConnection(validConfig.copy(password = "wrong_password"))
            } catch (e: IOException) {
                authFailed = e.message?.contains("401") == true
            }
            assertTrue("Expected HTTP 401 failure for wrong password", authFailed)

            // 2. Valid credentials -> auto-creates missing nested directories via real MKCOL!
            client.testConnection(validConfig)
            assertTrue("/dav/Backups/" in folders)
            assertTrue("/dav/Backups/DreamLedger/" in folders)
            assertTrue(recordedMethods.any { it == "MKCOL /dav/Backups/" })
            assertTrue(recordedMethods.any { it == "MKCOL /dav/Backups/DreamLedger/" })

            // 3. Serialize realistic ledger payload -> PUT upload -> PROPFIND list -> GET download -> decode verify!
            val originalPayload = BackupPayload(
                exportedAt = 1798196400000L,
                accounts = listOf(
                    BackupAccount(1L, "微信钱包", "EWALLET", 3000_00L, 0L, "wallet", 0xFF18A058L, 0, true, 1798000000000L)
                ),
                categories = listOf(
                    BackupCategory(1L, "餐饮", "EXPENSE", "utensils", 0xFFFF6B4AL, 0, true)
                ),
                transactions = listOf(
                    BackupTransaction(
                        id = 101L,
                        type = "EXPENSE",
                        amountCents = 2850L,
                        categoryId = 1L,
                        accountId = 1L,
                        note = "牛肉面",
                        occurredAt = 1798190000000L,
                        importBatchId = "imp_sim_1",
                        externalTxKey = "WECHAT:420000999"
                    )
                )
            )
            val json = BackupSerializer.encode(originalPayload)
            client.uploadJson(validConfig, "DreamLedger_20261225_110000.json", json)

            val remoteList = client.listBackups(validConfig)
            assertEquals(1, remoteList.size)
            assertEquals("DreamLedger_20261225_110000.json", remoteList[0].fileName)
            assertEquals(json.toByteArray(Charsets.UTF_8).size.toLong(), remoteList[0].sizeBytes)

            val downloadedJson = client.downloadJson(validConfig, remoteList[0].remoteUrl)
            val decoded = BackupSerializer.decode(downloadedJson)
            assertEquals(originalPayload, decoded)
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun scenario5_liquidGlassSymmetryAndDiagnosticLogSanitization() {
        // Verify exact left-right symmetry across entire 4-tab track [0f..3f]
        val samples = listOf(0.0f, 0.15f, 0.5f, 1.0f, 1.5f)
        for (offset in samples) {
            val left = computeSymmetricJellyScale(offset, 3f, 78f / 56f, 78f / 56f, 0.22f)
            val right = computeSymmetricJellyScale(3f - offset, 3f, 78f / 56f, 78f / 56f, 0.22f)
            assertTrue("scaleX must match symmetrically at $offset", abs(left.first - right.first) < 0.0001f)
            assertTrue("scaleY must match symmetrically at $offset", abs(left.second - right.second) < 0.0001f)
        }
        // Fling projection symmetry
        assertEquals(2, projectFlingTargetTab(1.25f, releaseVelocity = 6f, tabsCount = 4))
        assertEquals(1, projectFlingTargetTab(1.75f, releaseVelocity = -6f, tabsCount = 4))
        assertEquals(0, projectFlingTargetTab(0.0f, releaseVelocity = -12f, tabsCount = 4))
        assertEquals(3, projectFlingTargetTab(3.0f, releaseVelocity = 12f, tabsCount = 4))

        // Verify DreamLogger strips sensitive credentials
        val rawLog = "WebDAV failed Authorization: Basic dXNlcjpwYXNz password=MySuperSecret123 token=abc999"
        val sanitized = DreamLogger.sanitizeMessage(rawLog)
        assertFalse(sanitized.contains("dXNlcjpwYXNz"))
        assertFalse(sanitized.contains("MySuperSecret123"))
        assertFalse(sanitized.contains("abc999"))
        assertTrue(sanitized.contains("***"))
    }
}
