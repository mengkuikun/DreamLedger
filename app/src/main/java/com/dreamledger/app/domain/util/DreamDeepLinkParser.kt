package com.dreamledger.app.domain.util

import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.net.URI
import java.net.URLDecoder
import java.time.LocalDateTime
import java.time.ZoneId

enum class DreamShortcutAction {
    EXPENSE,
    SPOKEN,
    TRANSFER
}

/**
 * Parses standard external bookkeeping DeepLinks for AutoAccounting / Tasker / Shortcuts:
 *
 * 1) Structured form:
 *    `dreamledger://add?type=expense&amount=28.5&account=微信&category=餐饮&note=牛肉面&time=1766500000000`
 *    `dreamledger://add?type=transfer&amount=500&account=招行&toAccount=微信&note=转账`
 *
 * 2) Spoken natural-language form:
 *    `dreamledger://add?text=昨天午饭用微信28.5`
 *
 * 3) Static Launcher App Shortcuts:
 *    `dreamledger://shortcut?action=expense|spoken|transfer`
 */
object DreamDeepLinkParser {

    private const val MAX_CENTS = 999_999_999_99L

    fun parseShortcutAction(rawUri: String): DreamShortcutAction? {
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("dreamledger", ignoreCase = true) ||
            !uri.host.equals("shortcut", ignoreCase = true)
        ) {
            return null
        }
        val params = parseQueryParams(uri.rawQuery.orEmpty())
        val action = (params["action"] ?: uri.path.orEmpty().trim('/')).trim().lowercase()
        return when (action) {
            "expense", "add", "new" -> DreamShortcutAction.EXPENSE
            "spoken", "voice", "natural", "quick" -> DreamShortcutAction.SPOKEN
            "transfer" -> DreamShortcutAction.TRANSFER
            else -> null
        }
    }

    fun parseUriString(
        rawUri: String,
        accounts: List<AccountModel>,
        categories: List<CategoryModel>,
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedNaturalBill? {
        if (accounts.isEmpty()) return null
        val uri = runCatching { URI(rawUri.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("dreamledger", ignoreCase = true) ||
            !uri.host.equals("add", ignoreCase = true)
        ) {
            return null
        }

        val params = parseQueryParams(uri.rawQuery.orEmpty())

        // Shortcut mode: delegate free-form spoken text directly to NaturalLanguageBillParser
        val spokenText = params["text"]?.trim().orEmpty()
        if (spokenText.isNotEmpty()) {
            return NaturalLanguageBillParser.parseBatch(
                input = spokenText,
                accounts = accounts,
                categories = categories,
                now = now,
                zoneId = zoneId
            ).bills.firstOrNull()
        }

        val amountStr = params["amount"] ?: params["money"] ?: return null
        val amountCents = parsePositiveCents(amountStr) ?: return null

        val rawType = (params["type"] ?: "expense").trim().lowercase()
        val resolvedType = when (rawType) {
            "income", "in", "1", "收入" -> TransactionType.INCOME
            "transfer", "2", "转账" -> if (accounts.size >= 2) TransactionType.TRANSFER else TransactionType.EXPENSE
            else -> TransactionType.EXPENSE
        }

        val accountHint = params["account"] ?: params["from"] ?: ""
        val fromAccount = if (accountHint.isNotBlank()) {
            NaturalLanguageBillParser.detectSingleAccount(accountHint, accounts)
        } else {
            accounts.first()
        }

        val targetAccount = if (resolvedType == TransactionType.TRANSFER) {
            val toHint = params["toAccount"] ?: params["to"] ?: ""
            val matchedTo = if (toHint.isNotBlank()) {
                NaturalLanguageBillParser.matchAccountExactOrAlias(toHint, accounts)
            } else {
                null
            }
            matchedTo?.takeIf { it.id != fromAccount.id }
                ?: accounts.firstOrNull { it.id != fromAccount.id }
        } else {
            null
        }

        val note = (params["note"] ?: params["remark"] ?: params["shop"] ?: "").trim().take(60)
        val categoryHint = (params["category"] ?: params["cat"] ?: "").trim()
        val resolvedCategory = if (resolvedType == TransactionType.TRANSFER) {
            null
        } else {
            val corpus = listOf(categoryHint, note).filter { it.isNotBlank() }.joinToString(" ")
            NaturalLanguageBillParser.detectCategory(corpus, resolvedType, categories)
        }

        val occurredAt = params["time"]?.trim()?.toLongOrNull()?.let { ts ->
            // Accept both epoch seconds (10 digits) and epoch millis (13 digits)
            if (ts in 1_000_000_000L..9_999_999_999L) ts * 1000L else ts
        } ?: now.atZone(zoneId).toInstant().toEpochMilli()

        return ParsedNaturalBill(
            id = "deeplink_${occurredAt}_${amountCents}",
            type = resolvedType,
            amountCents = amountCents,
            categoryId = resolvedCategory?.id,
            categoryName = when (resolvedType) {
                TransactionType.TRANSFER -> "账户转账"
                else -> resolvedCategory?.name ?: "其他"
            },
            categoryIconKey = when (resolvedType) {
                TransactionType.TRANSFER -> "arrow_left_right"
                else -> resolvedCategory?.iconKey ?: "ellipsis"
            },
            categoryColorArgb = when (resolvedType) {
                TransactionType.TRANSFER -> 0xFF0D84FFL
                else -> resolvedCategory?.colorArgb ?: 0xFF64748BL
            },
            accountId = fromAccount.id,
            accountName = fromAccount.name,
            targetAccountId = targetAccount?.id,
            targetAccountName = targetAccount?.name,
            note = note,
            occurredAt = occurredAt,
            rawSegment = rawUri
        )
    }

    private fun parseQueryParams(rawQuery: String): Map<String, String> {
        if (rawQuery.isBlank()) return emptyMap()
        val map = LinkedHashMap<String, String>()
        for (pair in rawQuery.split('&')) {
            if (pair.isBlank()) continue
            val eqIdx = pair.indexOf('=')
            val key = if (eqIdx >= 0) pair.substring(0, eqIdx) else pair
            val value = if (eqIdx >= 0) pair.substring(eqIdx + 1) else ""
            val decodedKey = runCatching { URLDecoder.decode(key, "UTF-8") }.getOrDefault(key)
            val decodedValue = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
            if (decodedKey.isNotEmpty()) {
                map[decodedKey] = decodedValue
            }
        }
        return map
    }

    private fun parsePositiveCents(raw: String): Long? {
        val cleaned = raw.replace("¥", "").replace("￥", "").replace(",", "").trim()
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        val absBd = bd.abs()
        if (absBd <= BigDecimal.ZERO) return null
        val cents = absBd.multiply(BigDecimal(100)).setScale(0, RoundingMode.HALF_UP)
        val longVal = runCatching { cents.longValueExact() }.getOrNull() ?: return null
        return if (longVal in 1L..MAX_CENTS) longVal else null
    }
}
