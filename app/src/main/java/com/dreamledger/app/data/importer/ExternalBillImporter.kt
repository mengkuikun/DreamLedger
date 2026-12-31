package com.dreamledger.app.data.importer

import androidx.compose.runtime.Immutable
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.domain.util.NaturalLanguageBillParser
import com.dreamledger.app.domain.util.ParsedNaturalBill
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.StringReader
import java.math.BigDecimal
import java.math.RoundingMode
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import kotlin.math.roundToLong

enum class ExternalBillPlatform(val label: String) {
    WECHAT("微信支付账单"),
    ALIPAY("支付宝账单")
}

enum class ExternalBillRowStatus(val label: String) {
    IMPORTABLE("将新增"),
    DUPLICATE("重复跳过"),
    SUSPECTED_DUPLICATE("疑似重复"),
    SKIPPED_NEUTRAL("中性跳过"),
    SKIPPED_CLOSED_OR_REFUNDED("关闭/退款")
}

@Immutable
data class ExistingBillSignature(
    val type: TransactionType,
    val amountCents: Long,
    val occurredAt: Long,
    val externalTxKey: String? = null
)

@Immutable
data class MerchantCategoryRule(
    val merchantKey: String,
    val type: TransactionType,
    val categoryId: Long,
    val accountId: Long? = null
)

@Immutable
data class ExternalBillPreviewItem(
    val id: String,
    val status: ExternalBillRowStatus,
    val statusReason: String = "",
    val type: TransactionType,
    val amountCents: Long,
    val originalAmountCents: Long,
    val refundedCents: Long = 0L,
    val occurredAt: Long,
    val counterparty: String,
    val goods: String,
    val note: String,
    val externalTxKey: String?,
    val merchantKey: String,
    val categoryId: Long?,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorArgb: Long,
    val accountId: Long,
    val accountName: String,
    val needsCategoryReview: Boolean = false,
    val userEditedCategory: Boolean = false
) {
    fun toParsedBill(): ParsedNaturalBill = ParsedNaturalBill(
        id = id,
        type = type,
        amountCents = amountCents,
        categoryId = categoryId,
        categoryName = categoryName,
        categoryIconKey = categoryIconKey,
        categoryColorArgb = categoryColorArgb,
        accountId = accountId,
        accountName = accountName,
        targetAccountId = null,
        targetAccountName = null,
        note = note,
        occurredAt = occurredAt,
        rawSegment = "$counterparty $goods"
    )
}

@Immutable
data class ExternalBillImportPreview(
    val platform: ExternalBillPlatform,
    val fileName: String,
    val dateRangeStartMillis: Long?,
    val dateRangeEndMillis: Long?,
    val totalDataRows: Int,
    val items: List<ExternalBillPreviewItem>
) {
    val importableItems: List<ExternalBillPreviewItem>
        get() = items.filter { it.status == ExternalBillRowStatus.IMPORTABLE }

    val importableBills: List<ParsedNaturalBill>
        get() = importableItems.map { it.toParsedBill() }

    val duplicateCount: Int
        get() = items.count { it.status == ExternalBillRowStatus.DUPLICATE }

    val suspectedDuplicateCount: Int
        get() = items.count { it.status == ExternalBillRowStatus.SUSPECTED_DUPLICATE }

    val neutralSkippedCount: Int
        get() = items.count { it.status == ExternalBillRowStatus.SKIPPED_NEUTRAL }

    val closedOrFullRefundCount: Int
        get() = items.count { it.status == ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED }

    val refundAdjustedCount: Int
        get() = items.count { it.status == ExternalBillRowStatus.IMPORTABLE && it.refundedCents > 0L }

    val skippedNeutralOrClosedCount: Int
        get() = neutralSkippedCount + closedOrFullRefundCount

    val totalExpenseCents: Long
        get() = importableItems.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }

    val totalIncomeCents: Long
        get() = importableItems.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
}

/**
 * Zero-dependency official WeChat Pay (.xlsx since July 2025 & legacy .csv) and
 * Alipay (new & legacy .csv, GB18030/UTF-8) bill importer.
 *
 * Key guarantees:
 * - Semantic header scanning (no brittle hardcoded skip-row counts).
 * - Full RFC 4180 CSV parser + zero-dependency `ZipInputStream` + `SAXParserFactory` XLSX reader.
 * - Order-ID deduplication (`source:orderId`, text-safe anti-scientific-notation) with fallback
 *   minute-hash flagged as `SUSPECTED_DUPLICATE`.
 * - Strict accounting rules: filters neutral transfers/credit repayments, skips closed/full-refund
 *   entries, and nets partial refunds against original expenses.
 * - Precedence categorization: User Merchant Rules > Alipay Official Category Map > Keyword/Custom
 *   Categories > fallback '其他' flagged with `needsCategoryReview = true`.
 */
object ExternalBillImporter {

    private const val MAX_CENTS = 999_999_999_99L
    private val DATE_FORMATTERS = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy-M-d H:m:s"),
        DateTimeFormatter.ofPattern("yyyy/M/d H:m:s")
    )
    private val EXCEL_EPOCH = LocalDate.of(1899, 12, 30)
    private val INLINE_REFUND_RE = Regex("""已(?:部分)?退款\s*[(（]\s*[¥￥]?\s*([0-9,]+(?:\.[0-9]{1,2})?)\s*[)）]""")

    private val NEUTRAL_FUND_KEYWORDS = listOf(
        "余额宝转入", "余额宝转出", "零钱通转入", "零钱通转出", "零钱提现", "零钱充值",
        "余额提现", "余额充值", "信用卡还款", "花呗还款", "花呗自动还款", "白条还款",
        "信用借还", "借呗还款", "微粒贷还款", "基金申购", "基金赎回", "定期理财转入", "转入零钱通"
    )

    // Official Alipay 交易分类 -> DreamLedger category names
    private val ALIPAY_OFFICIAL_CATEGORY_MAP = mapOf(
        "餐饮美食" to "餐饮",
        "交通出行" to "交通",
        "日用百货" to "日用",
        "服饰装扮" to "购物",
        "数码电器" to "购物",
        "家居家装" to "购物",
        "美容美发" to "购物",
        "母婴亲子" to "购物",
        "爱车养车" to "交通",
        "文化休闲" to "娱乐",
        "运动户外" to "娱乐",
        "酒店旅游" to "娱乐",
        "医疗健康" to "医疗",
        "住房物业" to "住房",
        "充值缴费" to "住房",
        "教育培训" to "学习",
        "投资理财" to "理财",
        "金融保险" to "理财",
        "工资" to "工资",
        "红包" to "红包"
    )

    private data class IntermediateRow(
        val rowIndex: Int,
        val rawDirection: String,
        val txType: TransactionType?,
        val originalCents: Long,
        var netCents: Long,
        var refundedCents: Long = 0L,
        var hasInlineRefund: Boolean = false,
        val occurredAt: Long,
        val counterparty: String,
        val goods: String,
        val categoryHint: String,
        val payMethod: String,
        val status: String,
        val orderId: String,
        val merchantOrderId: String,
        val extraNote: String,
        var forcedStatus: ExternalBillRowStatus? = null,
        var forcedReason: String = ""
    )

    private sealed interface RefundMatchResult {
        data class Matched(val target: IntermediateRow) : RefundMatchResult
        data object Ambiguous : RefundMatchResult
        data object AlreadyInlineRefunded : RefundMatchResult
        data object NotFound : RefundMatchResult
    }

    fun buildMerchantKey(counterparty: String, goods: String, type: TransactionType): String {
        val primary = counterparty.trim().takeIf { it.isNotEmpty() && it != "/" }
            ?: goods.trim().takeIf { it.isNotEmpty() && it != "/" }
            ?: ""
        val normalized = primary.lowercase().replace(Regex("""\s+"""), " ").take(48)
        return if (normalized.isEmpty()) "" else "$normalized|${type.name}"
    }

    fun parseBytes(
        bytes: ByteArray,
        fileName: String,
        accounts: List<AccountModel>,
        categories: List<CategoryModel>,
        existingSignatures: List<ExistingBillSignature> = emptyList(),
        merchantRules: List<MerchantCategoryRule> = emptyList(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ExternalBillImportPreview {
        require(bytes.isNotEmpty()) { "账单文件为空" }
        require(accounts.isNotEmpty()) { "请先至少创建一个账户" }

        val rows = if (isZipContainer(bytes) || fileName.endsWith(".xlsx", ignoreCase = true)) {
            readXlsxRows(bytes)
        } else {
            val text = decodeCsvText(bytes)
            parseCsvRows(text)
        }

        require(rows.isNotEmpty()) { "未能从文件中读取到有效表格数据" }

        // Semantic header scan (handles arbitrary preamble lengths on WeChat & Alipay new/legacy formats)
        val headerIndex = rows.indexOfFirst { row ->
            val joined = row.joinToString("|")
            (joined.contains("交易时间") || joined.contains("交易创建时间")) &&
                joined.contains("金额") &&
                (joined.contains("收/支") || joined.contains("交易对方"))
        }
        require(headerIndex >= 0) {
            "未识别到微信或支付宝账单表头，请确认导入的是官方导出的对账单（.xlsx 或 .csv）"
        }

        val headers = rows[headerIndex].map { cleanCell(it) }
        val preambleText = rows.take(headerIndex + 1).flatten().joinToString(" ")
        val platform = detectPlatform(headers, preambleText)

        val timeCol = findCol(headers, "交易时间", "付款时间", "交易创建时间")
        val typeCol = findCol(headers, "收/支")
        val amountCol = findCol(headers, "金额(元)", "金额（元）", "金额")
        val counterpartyCol = findCol(headers, "交易对方")
        val goodsCol = findCol(headers, "商品说明", "商品名称", "商品")
        val categoryHintCol = findCol(headers, "交易分类", "交易类型")
        val payMethodCol = findCol(headers, "收/付款方式", "支付方式")
        val statusCol = findCol(headers, "交易状态", "当前状态")
        val orderIdCol = findCol(headers, "交易单号", "交易订单号", "交易号")
        val merchantOrderCol = findCol(headers, "商户单号", "商家订单号")
        val noteCol = findCol(headers, "备注")

        require(timeCol >= 0 && amountCol >= 0 && typeCol >= 0) {
            "账单缺少必要字段（交易时间 / 收/支 / 金额）"
        }

        // Pass 1: Extract raw structured rows
        val rawEntries = ArrayList<IntermediateRow>()
        var minMillis: Long? = null
        var maxMillis: Long? = null

        for (rIdx in (headerIndex + 1) until rows.size) {
            val row = rows[rIdx]
            if (row.all { it.isBlank() }) continue

            val rawTime = row.getOrNull(timeCol)?.let(::cleanCell).orEmpty()
            val rawDirection = row.getOrNull(typeCol)?.let(::cleanCell).orEmpty()
            val rawAmount = row.getOrNull(amountCol)?.let(::cleanCell).orEmpty()
            if (rawTime.isEmpty() || rawAmount.isEmpty()) continue
            if (rawTime.startsWith("---") || rawTime.startsWith("共")) continue

            val amountCents = parseAmountCents(rawAmount) ?: continue
            val occurredAt = parseDateTimeMillis(rawTime, zoneId) ?: continue
            if (minMillis == null || occurredAt < minMillis) minMillis = occurredAt
            if (maxMillis == null || occurredAt > maxMillis) maxMillis = occurredAt

            val counterparty = row.getOrNull(counterpartyCol)?.let(::cleanCell).orEmpty()
            val goods = row.getOrNull(goodsCol)?.let(::cleanCell).orEmpty()
            val catHint = row.getOrNull(categoryHintCol)?.let(::cleanCell).orEmpty()
            val payMethod = row.getOrNull(payMethodCol)?.let(::cleanCell).orEmpty()
            val status = row.getOrNull(statusCol)?.let(::cleanCell).orEmpty()
            val orderId = normalizeOrderId(row.getOrNull(orderIdCol).orEmpty())
            val merchantOrderId = normalizeOrderId(row.getOrNull(merchantOrderCol).orEmpty())
            val extraNote = row.getOrNull(noteCol)?.let(::cleanCell).orEmpty()

            val txType = when {
                rawDirection.contains("支出") -> TransactionType.EXPENSE
                rawDirection.contains("收入") -> TransactionType.INCOME
                else -> null
            }

            rawEntries.add(
                IntermediateRow(
                    rowIndex = rIdx,
                    rawDirection = rawDirection,
                    txType = txType,
                    originalCents = amountCents,
                    netCents = amountCents,
                    occurredAt = occurredAt,
                    counterparty = counterparty,
                    goods = goods,
                    categoryHint = catHint,
                    payMethod = payMethod,
                    status = status,
                    orderId = orderId,
                    merchantOrderId = merchantOrderId,
                    extraNote = extraNote
                )
            )
        }

        // Pass 2: Handle closed/full-refund status, neutral fund movements, and partial refund netting
        for (entry in rawEntries) {
            // Check inline WeChat partial refund e.g. "已退款(￥12.50)"
            val inlineRefundMatch = INLINE_REFUND_RE.find(entry.status)
            if (inlineRefundMatch != null && entry.txType == TransactionType.EXPENSE) {
                val refundCents = parseAmountCents(inlineRefundMatch.groupValues[1]) ?: 0L
                if (refundCents > 0L) {
                    entry.hasInlineRefund = true
                    val remaining = entry.netCents - refundCents
                    if (remaining <= 0L) {
                        entry.netCents = 0L
                        entry.refundedCents = entry.originalCents
                        entry.forcedStatus = ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                        entry.forcedReason = "已全额退款"
                    } else {
                        entry.netCents = remaining
                        entry.refundedCents = refundCents
                        entry.forcedReason = "部分退款已冲减 ¥${MoneyFormatter.formatPlainCents(refundCents)}"
                    }
                    continue
                }
            }

            if (isClosedOrFullRefundStatus(entry.status)) {
                entry.forcedStatus = ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                entry.forcedReason = entry.status.ifBlank { "交易关闭或已退款" }
                continue
            }

            if (entry.txType == null || isNeutralFundMovement(entry)) {
                entry.forcedStatus = ExternalBillRowStatus.SKIPPED_NEUTRAL
                entry.forcedReason = when {
                    entry.rawDirection.isNotBlank() && entry.rawDirection != "/" && entry.txType == null ->
                        entry.rawDirection
                    else -> "不计收支 / 内部流转"
                }
            }
        }

        // Pass 2b: Net separate refund rows (Alipay / WeChat split refund entries) against original expenses
        for (refundRow in rawEntries) {
            if (!isSeparateRefundRow(refundRow)) continue
            when (val match = findOriginalExpenseForRefund(refundRow, rawEntries, zoneId)) {
                is RefundMatchResult.Matched -> {
                    val targetExpense = match.target
                    if (refundRow.originalCents > targetExpense.netCents) {
                        refundRow.forcedStatus = ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                        refundRow.forcedReason = "退款金额超出原支出净额，已跳过请核对"
                    } else {
                        val deduct = refundRow.originalCents
                        targetExpense.netCents -= deduct
                        targetExpense.refundedCents += deduct
                        if (targetExpense.netCents <= 0L) {
                            targetExpense.forcedStatus = ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                            targetExpense.forcedReason = "已由退款全额冲销"
                        } else {
                            targetExpense.forcedReason = "部分退款已冲减 ¥${MoneyFormatter.formatPlainCents(targetExpense.refundedCents)}"
                        }
                        refundRow.forcedStatus = ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                        refundRow.forcedReason = "退款行已冲减原支出"
                    }
                }
                RefundMatchResult.AlreadyInlineRefunded -> {
                    refundRow.forcedStatus = ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                    refundRow.forcedReason = "原支出已含内联退款，跳过防重复冲减"
                }
                RefundMatchResult.Ambiguous -> {
                    refundRow.forcedStatus = ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                    refundRow.forcedReason = "退款记录（同商户存在多笔候选支出，已跳过防误冲减）"
                }
                RefundMatchResult.NotFound -> {
                    if (refundRow.forcedStatus == null) {
                        refundRow.forcedStatus = ExternalBillRowStatus.SKIPPED_CLOSED_OR_REFUNDED
                        refundRow.forcedReason = "退款记录（未在本期找到原支出）"
                    }
                }
            }
        }

        // Pass 3: Deduplication, Account & Category inference (with MerchantRule > Alipay Official > Keyword)
        val existingExternalKeys = HashSet<String>(existingSignatures.size)
        val existingFallbackBuckets = HashSet<String>(existingSignatures.size * 3)
        val existingManualFallbackBuckets = HashSet<String>(existingSignatures.size * 3)
        for (sig in existingSignatures) {
            val extKey = sig.externalTxKey?.takeIf { it.isNotBlank() }
            if (extKey != null) {
                existingExternalKeys.add(extKey)
            }
            val minBucket = sig.occurredAt / 60_000L
            for (delta in -1L..1L) {
                val bucketKey = "${sig.type.name}|${sig.amountCents}|${minBucket + delta}"
                existingFallbackBuckets.add(bucketKey)
                if (extKey == null) {
                    existingManualFallbackBuckets.add(bucketKey)
                }
            }
        }

        val ruleMap = merchantRules.associateBy { it.merchantKey }
        val categoryById = categories.associateBy { it.id }
        val accountById = accounts.associateBy { it.id }
        val defaultPlatformAccount = when (platform) {
            ExternalBillPlatform.WECHAT ->
                NaturalLanguageBillParser.matchAccountExactOrAlias("微信", accounts) ?: accounts.first()
            ExternalBillPlatform.ALIPAY ->
                NaturalLanguageBillParser.matchAccountExactOrAlias("支付宝", accounts) ?: accounts.first()
        }

        val previewItems = ArrayList<ExternalBillPreviewItem>(rawEntries.size)

        for (entry in rawEntries) {
            val resolvedType = entry.txType ?: TransactionType.EXPENSE
            val externalKey = entry.orderId.takeIf { it.isNotEmpty() }?.let { "${platform.name}:$it" }
            val merchantKey = buildMerchantKey(entry.counterparty, entry.goods, resolvedType)

            val matchedRule = merchantKey.takeIf { it.isNotEmpty() }?.let { ruleMap[it] }
            val (matchedCategory, needsReview) = resolveCategoryWithPrecedence(
                entry = entry,
                type = resolvedType,
                categories = categories,
                categoryById = categoryById,
                matchedRule = matchedRule
            )

            val hasExplicitPayMethod = entry.payMethod.trim().let { it.isNotEmpty() && it != "/" }
            val matchedAccount = if (hasExplicitPayMethod) {
                resolvePaymentAccount(
                    payMethod = entry.payMethod,
                    platform = platform,
                    accounts = accounts,
                    defaultPlatformAccount = defaultPlatformAccount
                )
            } else {
                matchedRule?.accountId?.let { accountById[it] } ?: defaultPlatformAccount
            }

            val noteText = buildCleanNote(entry.counterparty, entry.goods, entry.extraNote, matchedCategory?.name)
            val fallbackBucketKey = "${resolvedType.name}|${entry.netCents}|${entry.occurredAt / 60_000L}"

            val (finalStatus, finalReason) = when {
                entry.forcedStatus != null -> entry.forcedStatus!! to entry.forcedReason
                externalKey != null && externalKey in existingExternalKeys ->
                    ExternalBillRowStatus.DUPLICATE to "交易单号已存在"
                externalKey != null && fallbackBucketKey in existingManualFallbackBuckets ->
                    ExternalBillRowStatus.SUSPECTED_DUPLICATE to "疑似与已有手记重复（时间与金额一致）"
                externalKey == null && fallbackBucketKey in existingFallbackBuckets ->
                    ExternalBillRowStatus.SUSPECTED_DUPLICATE to "无单号，时间与金额疑似重复"
                else -> ExternalBillRowStatus.IMPORTABLE to entry.forcedReason
            }

            if (finalStatus == ExternalBillRowStatus.IMPORTABLE) {
                if (externalKey != null) existingExternalKeys.add(externalKey)
                existingFallbackBuckets.add(fallbackBucketKey)
            }

            previewItems.add(
                ExternalBillPreviewItem(
                    id = "ext_${entry.rowIndex}_${entry.occurredAt}_${entry.netCents}",
                    status = finalStatus,
                    statusReason = finalReason,
                    type = resolvedType,
                    amountCents = entry.netCents,
                    originalAmountCents = entry.originalCents,
                    refundedCents = entry.refundedCents,
                    occurredAt = entry.occurredAt,
                    counterparty = entry.counterparty,
                    goods = entry.goods,
                    note = noteText,
                    externalTxKey = externalKey,
                    merchantKey = merchantKey,
                    categoryId = matchedCategory?.id,
                    categoryName = matchedCategory?.name ?: "其他",
                    categoryIconKey = matchedCategory?.iconKey ?: "ellipsis",
                    categoryColorArgb = matchedCategory?.colorArgb ?: 0xFF64748BL,
                    accountId = matchedAccount.id,
                    accountName = matchedAccount.name,
                    needsCategoryReview = finalStatus == ExternalBillRowStatus.IMPORTABLE && needsReview
                )
            )
        }

        return ExternalBillImportPreview(
            platform = platform,
            fileName = fileName,
            dateRangeStartMillis = minMillis,
            dateRangeEndMillis = maxMillis,
            totalDataRows = rawEntries.size,
            items = previewItems
        )
    }

    private fun resolveCategoryWithPrecedence(
        entry: IntermediateRow,
        type: TransactionType,
        categories: List<CategoryModel>,
        categoryById: Map<Long, CategoryModel>,
        matchedRule: MerchantCategoryRule?
    ): Pair<CategoryModel?, Boolean> {
        val scoped = categories.filter { it.type == type }
        val fallbackOther = scoped.firstOrNull { it.name == "其他" } ?: scoped.firstOrNull()

        // 1. User learned merchant rule (highest priority)
        if (matchedRule != null) {
            val fromRule = categoryById[matchedRule.categoryId]?.takeIf { it.type == type }
            if (fromRule != null) return fromRule to false
        }

        // 2. Official Alipay 交易分类 exact mapping
        if (entry.categoryHint.isNotBlank()) {
            ALIPAY_OFFICIAL_CATEGORY_MAP[entry.categoryHint]?.let { mappedName ->
                scoped.firstOrNull { it.name == mappedName }?.let { return it to false }
            }
            // Partial match on official category labels (e.g. "餐饮美食" -> "餐饮")
            for ((official, mappedName) in ALIPAY_OFFICIAL_CATEGORY_MAP) {
                if (entry.categoryHint.contains(official)) {
                    scoped.firstOrNull { it.name == mappedName }?.let { return it to false }
                }
            }
        }

        // 3. Keyword + custom category matcher
        val corpus = "${entry.categoryHint} ${entry.counterparty} ${entry.goods} ${entry.extraNote}"
        val detected = NaturalLanguageBillParser.detectCategory(corpus, type, categories)
        if (detected != null && detected.name != "其他") {
            return detected to false
        }
        // Check if text explicitly mentions "其他" vs fell through unmatched
        val explicitlyOther = corpus.contains("其他")
        return (detected ?: fallbackOther) to !explicitlyOther
    }

    /**
     * Resolves a WeChat/Alipay statement's `支付方式 / 收/付款方式` cell to a DreamLedger account
     * using platform-aware rules so WeChat `零钱` / `零钱通` never mis-maps to Cash (`现金`), and
     * unrelated bank cards don't silently deduct a different bank account.
     */
    internal fun resolvePaymentAccount(
        payMethod: String,
        platform: ExternalBillPlatform,
        accounts: List<AccountModel>,
        defaultPlatformAccount: AccountModel
    ): AccountModel {
        val raw = payMethod.trim()
        if (raw.isEmpty() || raw == "/") return defaultPlatformAccount
        val lower = raw.lowercase()

        // 1. Exact/substring match against user's actual Room account names (longest name first)
        accounts.sortedByDescending { it.name.length }.firstOrNull { acc ->
            acc.name.isNotBlank() && lower.contains(acc.name.lowercase())
        }?.let { return it }

        // 2. Platform-native wallet methods (prevents WeChat `零钱` from hitting Cash aliases!)
        when (platform) {
            ExternalBillPlatform.WECHAT -> {
                if (raw.contains("零钱") || raw.contains("亲属卡") || lower.contains("微信") || lower.contains("wechat")) {
                    return defaultPlatformAccount
                }
            }
            ExternalBillPlatform.ALIPAY -> {
                if (raw.contains("账户余额") || raw.contains("余额宝") || raw == "余额" ||
                    lower.contains("支付宝") || lower.contains("alipay")
                ) {
                    return defaultPlatformAccount
                }
            }
        }

        // 3. Credit instruments (花呗 / 信用卡 / 信用购 / 分付 / 白条)
        val creditKeywords = listOf("花呗", "信用卡", "信用购", "信用支付", "白条", "分付", "月付")
        if (creditKeywords.any { raw.contains(it) }) {
            accounts.firstOrNull { acc ->
                acc.type == com.dreamledger.app.domain.model.AccountType.CREDIT
            }?.let { return it }
            return defaultPlatformAccount
        }

        // 4. Specific bank card matching (match bank brand prefix against user's BANK accounts)
        val bankBrandAliases = listOf(
            listOf("招商", "招行"),
            listOf("工商", "工行"),
            listOf("建设", "建行"),
            listOf("农业", "农行"),
            listOf("中国银行", "中行"),
            listOf("交通", "交行"),
            listOf("邮储", "邮政"),
            listOf("平安"),
            listOf("中信"),
            listOf("民生"),
            listOf("浦发"),
            listOf("光大"),
            listOf("兴业"),
            listOf("广发"),
            listOf("华夏")
        )
        val bankAccounts = accounts.filter { it.type == com.dreamledger.app.domain.model.AccountType.BANK }
        for (brandGroup in bankBrandAliases) {
            if (brandGroup.any { raw.contains(it) }) {
                bankAccounts.firstOrNull { acc ->
                    brandGroup.any { alias -> acc.name.contains(alias) }
                }?.let { return it }
                // User has a generic unnamed bank card (e.g. "银行卡" / "储蓄卡") without conflicting brand
                bankAccounts.firstOrNull { acc ->
                    acc.name == "银行卡" || acc.name == "储蓄卡" || acc.name == "工资卡"
                }?.let { return it }
                return defaultPlatformAccount
            }
        }

        if (raw.contains("银行") || raw.contains("储蓄卡") || raw.contains("借记卡")) {
            bankAccounts.firstOrNull { acc ->
                acc.name == "银行卡" || acc.name == "储蓄卡" || acc.name == "工资卡"
            }?.let { return it }
            return defaultPlatformAccount
        }

        return defaultPlatformAccount
    }

    private fun isClosedOrFullRefundStatus(status: String): Boolean {
        if (status.isEmpty()) return false
        return status.contains("交易关闭") ||
            status.contains("等待付款") ||
            status.contains("已全额退款") ||
            status.contains("已撤销")
    }

    private fun isNeutralFundMovement(entry: IntermediateRow): Boolean {
        val text = "${entry.categoryHint} ${entry.counterparty} ${entry.goods} ${entry.extraNote}"
        return NEUTRAL_FUND_KEYWORDS.any { text.contains(it) }
    }

    private fun isSeparateRefundRow(entry: IntermediateRow): Boolean {
        if (entry.txType == TransactionType.EXPENSE) return false
        return entry.status.contains("退款成功") ||
            entry.goods.startsWith("退款-") ||
            entry.goods.startsWith("退款：") ||
            entry.categoryHint.contains("退款") ||
            (entry.txType == TransactionType.INCOME && entry.goods.contains("退款"))
    }

    private fun findOriginalExpenseForRefund(
        refund: IntermediateRow,
        allRows: List<IntermediateRow>,
        zoneId: ZoneId
    ): RefundMatchResult {
        val refundBaseOrder = refund.orderId.substringBefore('_').takeIf { it.length >= 8 }
        val cleanRefundGoods = refund.goods
            .removePrefix("退款-")
            .removePrefix("退款：")
            .removePrefix("退款:")
            .trim()

        // Priority 1: Match by merchantOrderId or orderId prefix
        if (refund.merchantOrderId.length >= 6 || refundBaseOrder != null) {
            val strongCandidates = allRows.filter { cand ->
                cand !== refund &&
                    cand.txType == TransactionType.EXPENSE &&
                    (
                        (refund.merchantOrderId.length >= 6 && cand.merchantOrderId == refund.merchantOrderId) ||
                            (refundBaseOrder != null && cand.orderId.isNotEmpty() && cand.orderId.startsWith(refundBaseOrder))
                        )
            }
            if (strongCandidates.isNotEmpty()) {
                val activeStrong = strongCandidates.filter {
                    it.forcedStatus == null && it.netCents > 0L && !it.hasInlineRefund
                }
                if (activeStrong.size == 1) {
                    return RefundMatchResult.Matched(activeStrong.single())
                }
                if (activeStrong.size > 1) {
                    val exactMerchant = activeStrong.filter {
                        refund.merchantOrderId.length >= 6 && it.merchantOrderId == refund.merchantOrderId
                    }
                    return if (exactMerchant.size == 1) {
                        RefundMatchResult.Matched(exactMerchant.single())
                    } else {
                        RefundMatchResult.Ambiguous
                    }
                }
                if (strongCandidates.any { it.hasInlineRefund }) {
                    return RefundMatchResult.AlreadyInlineRefunded
                }
            }
        }

        // Priority 2: Weak match same counterparty (+ goods hint) within 0..30 local calendar days prior
        val refundDate = Instant.ofEpochMilli(refund.occurredAt).atZone(zoneId).toLocalDate()
        val weakCandidates = allRows.filter { cand ->
            if (cand === refund || cand.txType != TransactionType.EXPENSE || cand.forcedStatus != null) {
                return@filter false
            }
            if (cand.hasInlineRefund || cand.netCents < refund.originalCents) return@filter false
            if (cand.counterparty.isBlank() || cand.counterparty != refund.counterparty) return@filter false
            if (cand.occurredAt > refund.occurredAt) return@filter false
            val candDate = Instant.ofEpochMilli(cand.occurredAt).atZone(zoneId).toLocalDate()
            val daysBetween = ChronoUnit.DAYS.between(candDate, refundDate)
            if (daysBetween !in 0L..30L) return@filter false
            cleanRefundGoods.isEmpty() ||
                cand.goods.contains(cleanRefundGoods) ||
                cleanRefundGoods.contains(cand.goods)
        }
        if (weakCandidates.size == 1) {
            return RefundMatchResult.Matched(weakCandidates.single())
        }
        if (weakCandidates.size > 1) {
            val exactFullRefund = weakCandidates.filter { it.netCents == refund.originalCents }
            return if (exactFullRefund.size == 1) {
                RefundMatchResult.Matched(exactFullRefund.single())
            } else {
                RefundMatchResult.Ambiguous
            }
        }
        return RefundMatchResult.NotFound
    }

    private fun detectPlatform(headers: List<String>, preamble: String): ExternalBillPlatform {
        val hJoin = headers.joinToString(" ")
        return when {
            preamble.contains("微信支付") || hJoin.contains("商户单号") || hJoin.contains("支付方式") ->
                ExternalBillPlatform.WECHAT
            preamble.contains("支付宝") || hJoin.contains("交易分类") || hJoin.contains("商家订单号") || hJoin.contains("商品说明") ->
                ExternalBillPlatform.ALIPAY
            else -> ExternalBillPlatform.WECHAT
        }
    }

    private fun findCol(headers: List<String>, vararg candidates: String): Int {
        for (candidate in candidates) {
            val exact = headers.indexOfFirst { it.equals(candidate, ignoreCase = true) }
            if (exact >= 0) return exact
        }
        for (candidate in candidates) {
            val partial = headers.indexOfFirst { it.contains(candidate, ignoreCase = true) }
            if (partial >= 0) return partial
        }
        return -1
    }

    internal fun normalizeOrderId(raw: String): String {
        val cleaned = cleanCell(raw).trimStart('\'').trim()
        if (cleaned.isEmpty() || cleaned == "/") return ""
        // Prevent scientific notation if an XLSX spreadsheet stored a long numeric ID as number cell
        if (cleaned.contains('E', ignoreCase = true)) {
            val plain = runCatching { BigDecimal(cleaned).toPlainString() }.getOrNull()
            if (!plain.isNullOrBlank()) return plain.substringBefore('.')
        }
        return cleaned
    }

    private fun buildCleanNote(
        counterparty: String,
        goods: String,
        extraNote: String,
        fallbackCategory: String?
    ): String {
        val parts = ArrayList<String>(3)
        if (counterparty.isNotBlank() && counterparty != "/") parts.add(counterparty)
        if (goods.isNotBlank() && goods != "/" && goods != counterparty) parts.add(goods)
        if (extraNote.isNotBlank() && extraNote != "/" && !parts.any { it.contains(extraNote) }) {
            parts.add(extraNote)
        }
        val combined = parts.joinToString(" · ").trim()
        return (combined.ifEmpty { fallbackCategory.orEmpty() }).take(48)
    }

    internal fun parseAmountCents(raw: String): Long? {
        val cleaned = raw
            .replace("¥", "")
            .replace("￥", "")
            .replace(",", "")
            .replace(" ", "")
            .trim()
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        val absBd = bd.abs()
        if (absBd <= BigDecimal.ZERO) return null
        val cents = absBd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
        val longVal = runCatching { cents.longValueExact() }.getOrNull() ?: return null
        return if (longVal in 1L..MAX_CENTS) longVal else null
    }

    internal fun parseDateTimeMillis(raw: String, zoneId: ZoneId): Long? {
        val cleaned = raw.trim()
        for (fmt in DATE_FORMATTERS) {
            val dt = runCatching { LocalDateTime.parse(cleaned, fmt) }.getOrNull()
            if (dt != null) {
                return dt.atZone(zoneId).toInstant().toEpochMilli()
            }
        }
        // Fallback for numeric Excel serial dates (e.g., 46376.52089)
        val serial = cleaned.toDoubleOrNull()
        if (serial != null && serial > 20_000.0 && serial < 90_000.0) {
            val wholeDays = serial.toLong()
            val secondsOfDay = ((serial - wholeDays) * 86_400.0).roundToLong().coerceIn(0L, 86_399L)
            val dt = EXCEL_EPOCH.plusDays(wholeDays).atStartOfDay().plusSeconds(secondsOfDay)
            return dt.atZone(zoneId).toInstant().toEpochMilli()
        }
        return null
    }

    private fun cleanCell(raw: String): String =
        raw.trim().removePrefix("\uFEFF").trim('"', '\t', ' ')

    private fun isZipContainer(bytes: ByteArray): Boolean =
        bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() &&
            bytes[1] == 0x4B.toByte() &&
            bytes[2] == 0x03.toByte() &&
            bytes[3] == 0x04.toByte()

    internal fun decodeCsvText(bytes: ByteArray): String {
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        val strictUtf8 = runCatching {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        }.getOrNull()
        if (strictUtf8 != null) return strictUtf8

        // Official Alipay CSV files are commonly GB18030 / GBK encoded
        return runCatching {
            String(bytes, Charset.forName("GB18030"))
        }.getOrElse {
            String(bytes, Charsets.UTF_8)
        }
    }

    internal fun parseCsvRows(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val currentRow = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val n = text.length

        while (i < n) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < n && text[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == ',' -> {
                    currentRow.add(field.toString())
                    field.clear()
                }
                ch == '\r' -> {
                    if (i + 1 < n && text[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.clear()
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                ch == '\n' -> {
                    currentRow.add(field.toString())
                    field.clear()
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }

    /**
     * Pure Kotlin XLSX reader supporting WeChat Pay's post-July-2025 `.xlsx` export format.
     * Parses `xl/sharedStrings.xml` and the first sheet XML without external dependencies.
     */
    internal fun readXlsxRows(bytes: ByteArray): List<List<String>> {
        var sharedStringsXml: String? = null
        var sheetXml: String? = null

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase()
                when {
                    name == "xl/sharedstrings.xml" -> {
                        sharedStringsXml = zis.readBytes().toString(Charsets.UTF_8)
                    }
                    name == "xl/worksheets/sheet1.xml" -> {
                        sheetXml = zis.readBytes().toString(Charsets.UTF_8)
                    }
                    sheetXml == null && name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml") -> {
                        sheetXml = zis.readBytes().toString(Charsets.UTF_8)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val worksheet = sheetXml ?: throw IllegalArgumentException(
            "该压缩文件不是有效的微信 .xlsx 账单（如果是带密码的 .zip 压缩包，请先用解压码解压后再导入里面的 .xlsx 或 .csv 文件）"
        )
        val sharedStrings = sharedStringsXml?.let(::parseSharedStrings).orEmpty()
        return parseSheetXml(worksheet, sharedStrings)
    }

    private fun newSecureSaxFactory(): SAXParserFactory =
        SAXParserFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }

    private fun parseSharedStrings(xml: String): List<String> {
        val list = ArrayList<String>()
        val handler = object : DefaultHandler() {
            private var inSi = false
            private var inT = false
            private val sb = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')
                if (tag == "si") {
                    inSi = true
                    sb.clear()
                } else if (inSi && tag == "t") {
                    inT = true
                }
            }

            override fun characters(ch: CharArray?, start: Int, length: Int) {
                if (inSi && inT && ch != null) {
                    sb.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')
                if (tag == "t") {
                    inT = false
                } else if (tag == "si") {
                    list.add(sb.toString())
                    inSi = false
                }
            }
        }
        newSecureSaxFactory().newSAXParser().parse(InputSource(StringReader(xml)), handler)
        return list
    }

    private fun parseSheetXml(xml: String, sharedStrings: List<String>): List<List<String>> {
        val rows = ArrayList<List<String>>()
        val handler = object : DefaultHandler() {
            private var currentRow = ArrayList<String>()
            private var inRow = false
            private var inCell = false
            private var cellType = ""
            private var cellColIndex = -1
            private var inValue = false
            private var inInlineT = false
            private val valueBuf = StringBuilder()

            override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes?) {
                val tag = localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')
                when (tag) {
                    "row" -> {
                        inRow = true
                        currentRow = ArrayList()
                    }
                    "c" -> if (inRow) {
                        inCell = true
                        cellType = attributes?.getValue("t").orEmpty()
                        val ref = attributes?.getValue("r").orEmpty()
                        cellColIndex = columnRefToIndex(ref).takeIf { it >= 0 } ?: currentRow.size
                        valueBuf.clear()
                    }
                    "v" -> if (inCell) inValue = true
                    "t" -> if (inCell) inInlineT = true
                }
            }

            override fun characters(ch: CharArray?, start: Int, length: Int) {
                if (inCell && (inValue || inInlineT) && ch != null) {
                    valueBuf.append(ch, start, length)
                }
            }

            override fun endElement(uri: String?, localName: String?, qName: String?) {
                val tag = localName?.takeIf { it.isNotEmpty() } ?: qName.orEmpty().substringAfter(':')
                when (tag) {
                    "v" -> inValue = false
                    "t" -> inInlineT = false
                    "c" -> if (inCell) {
                        val rawVal = valueBuf.toString()
                        val resolved = if (cellType == "s") {
                            val idx = rawVal.trim().toIntOrNull()
                            if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else rawVal
                        } else {
                            rawVal
                        }
                        while (currentRow.size <= cellColIndex) {
                            currentRow.add("")
                        }
                        currentRow[cellColIndex] = resolved
                        inCell = false
                    }
                    "row" -> if (inRow) {
                        rows.add(currentRow)
                        inRow = false
                    }
                }
            }
        }
        newSecureSaxFactory().newSAXParser().parse(InputSource(StringReader(xml)), handler)
        return rows
    }

    private fun columnRefToIndex(cellRef: String): Int {
        if (cellRef.isEmpty()) return -1
        var col = 0
        var hasLetter = false
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
                hasLetter = true
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
                hasLetter = true
            } else {
                break
            }
        }
        return if (hasLetter) col - 1 else -1
    }
}
