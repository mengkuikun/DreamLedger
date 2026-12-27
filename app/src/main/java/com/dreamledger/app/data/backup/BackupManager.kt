package com.dreamledger.app.data.backup

import androidx.room.withTransaction
import com.dreamledger.app.data.local.DreamDatabase
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.CategoryEntity
import com.dreamledger.app.data.local.entity.ImportBatchEntity
import com.dreamledger.app.data.local.entity.MerchantRuleEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class BackupPayload(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAt: Long,
    val accounts: List<BackupAccount>,
    val categories: List<BackupCategory>,
    val transactions: List<BackupTransaction>,
    val importBatches: List<BackupImportBatch> = emptyList(),
    val merchantRules: List<BackupMerchantRule> = emptyList(),
    val settings: BackupSettings? = null
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 2
    }
}

@Serializable
data class BackupAccount(
    val id: Long,
    val name: String,
    val type: String,
    val balanceCents: Long,
    val creditLimitCents: Long = 0L,
    val iconKey: String,
    val accentColorArgb: Long,
    val sortOrder: Int = 0,
    val includeInNetWorth: Boolean = true,
    val createdAt: Long = 0L
)

@Serializable
data class BackupCategory(
    val id: Long,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorArgb: Long,
    val sortOrder: Int = 0,
    val isSystem: Boolean = true
)

@Serializable
data class BackupTransaction(
    val id: Long,
    val type: String,
    val amountCents: Long,
    val categoryId: Long? = null,
    val accountId: Long,
    val targetAccountId: Long? = null,
    val note: String = "",
    val occurredAt: Long,
    val createdAt: Long = 0L,
    val importBatchId: String? = null,
    val externalTxKey: String? = null
)

@Serializable
data class BackupImportBatch(
    val batchId: String,
    val platform: String,
    val fileName: String,
    val importedCount: Int,
    val expenseCents: Long,
    val incomeCents: Long,
    val importedAt: Long,
    val affectsBalance: Boolean = true
)

@Serializable
data class BackupMerchantRule(
    val merchantKey: String,
    val type: String,
    val categoryId: Long,
    val accountId: Long? = null,
    val updatedAt: Long = 0L
)

@Serializable
data class BackupSettings(
    val monthlyBudgetCents: Long = 0L,
    val currencySymbol: String = "¥"
)

object BackupSerializer {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(payload: BackupPayload): String = json.encodeToString(payload)

    fun decode(rawJson: String): BackupPayload {
        val payload = json.decodeFromString<BackupPayload>(rawJson)
        require(payload.schemaVersion in 1..BackupPayload.CURRENT_SCHEMA_VERSION) {
            "不支持的备份版本: v${payload.schemaVersion}"
        }
        return payload
    }
}

@Singleton
class BackupManager @Inject constructor(
    private val database: DreamDatabase,
    private val preferencesRepository: UserPreferencesRepository
) {
    suspend fun exportToJson(): String = withContext(Dispatchers.IO) {
        val accounts = database.accountDao().getAll().map {
            BackupAccount(
                id = it.id,
                name = it.name,
                type = it.type,
                balanceCents = it.balanceCents,
                creditLimitCents = it.creditLimitCents,
                iconKey = it.iconKey,
                accentColorArgb = it.accentColorArgb,
                sortOrder = it.sortOrder,
                includeInNetWorth = it.includeInNetWorth,
                createdAt = it.createdAt
            )
        }
        val categories = database.categoryDao().getAll().map {
            BackupCategory(
                id = it.id,
                name = it.name,
                type = it.type,
                iconKey = it.iconKey,
                colorArgb = it.colorArgb,
                sortOrder = it.sortOrder,
                isSystem = it.isSystem
            )
        }
        val transactions = database.transactionDao().getAll().map {
            BackupTransaction(
                id = it.id,
                type = it.type,
                amountCents = it.amountCents,
                categoryId = it.categoryId,
                accountId = it.accountId,
                targetAccountId = it.targetAccountId,
                note = it.note,
                occurredAt = it.occurredAt,
                createdAt = it.createdAt,
                importBatchId = it.importBatchId,
                externalTxKey = it.externalTxKey
            )
        }
        val importBatches = database.importBatchDao().getAll().map {
            BackupImportBatch(
                batchId = it.batchId,
                platform = it.platform,
                fileName = it.fileName,
                importedCount = it.importedCount,
                expenseCents = it.expenseCents,
                incomeCents = it.incomeCents,
                importedAt = it.importedAt,
                affectsBalance = it.affectsBalance
            )
        }
        val merchantRules = database.merchantRuleDao().getAll().map {
            BackupMerchantRule(
                merchantKey = it.merchantKey,
                type = it.type,
                categoryId = it.categoryId,
                accountId = it.accountId,
                updatedAt = it.updatedAt
            )
        }
        val prefs = preferencesRepository.preferencesFlow.first()
        val settings = BackupSettings(
            monthlyBudgetCents = prefs.monthlyBudgetCents.coerceAtLeast(0L),
            currencySymbol = prefs.currencySymbol.ifBlank { "¥" }
        )

        BackupSerializer.encode(
            BackupPayload(
                schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
                exportedAt = System.currentTimeMillis(),
                accounts = accounts,
                categories = categories,
                transactions = transactions,
                importBatches = importBatches,
                merchantRules = merchantRules,
                settings = settings
            )
        )
    }

    suspend fun importFromJson(rawJson: String): Int = withContext(Dispatchers.IO) {
        val payload = BackupSerializer.decode(rawJson)
        val validAccountIds = payload.accounts.map { it.id }.toSet()
        val validCategoryIds = payload.categories.map { it.id }.toSet()

        val accounts = payload.accounts.map {
            AccountEntity(
                id = it.id,
                name = it.name,
                type = it.type,
                balanceCents = it.balanceCents,
                creditLimitCents = it.creditLimitCents,
                iconKey = it.iconKey,
                accentColorArgb = it.accentColorArgb,
                sortOrder = it.sortOrder,
                includeInNetWorth = it.includeInNetWorth,
                createdAt = it.createdAt
            )
        }
        val categories = payload.categories.map {
            CategoryEntity(
                id = it.id,
                name = it.name,
                type = it.type,
                iconKey = it.iconKey,
                colorArgb = it.colorArgb,
                sortOrder = it.sortOrder,
                isSystem = it.isSystem
            )
        }
        val seenExternalKeys = HashSet<String>()
        val transactions = payload.transactions
            .filter { tx ->
                tx.accountId in validAccountIds &&
                    (tx.targetAccountId == null || tx.targetAccountId in validAccountIds)
            }
            .map { tx ->
                val safeExternalKey = tx.externalTxKey
                    ?.takeIf { it.isNotBlank() && seenExternalKeys.add(it) }
                TransactionEntity(
                    id = tx.id,
                    type = tx.type,
                    amountCents = tx.amountCents,
                    categoryId = tx.categoryId?.takeIf { it in validCategoryIds },
                    accountId = tx.accountId,
                    targetAccountId = tx.targetAccountId,
                    note = tx.note,
                    occurredAt = tx.occurredAt,
                    createdAt = tx.createdAt,
                    importBatchId = tx.importBatchId,
                    externalTxKey = safeExternalKey
                )
            }

        val importBatches = payload.importBatches
            .filter { it.batchId.isNotBlank() }
            .distinctBy { it.batchId }
            .map {
                ImportBatchEntity(
                    batchId = it.batchId,
                    platform = it.platform,
                    fileName = it.fileName,
                    importedCount = it.importedCount,
                    expenseCents = it.expenseCents,
                    incomeCents = it.incomeCents,
                    importedAt = it.importedAt,
                    affectsBalance = it.affectsBalance
                )
            }

        val merchantRules = payload.merchantRules
            .filter { rule ->
                rule.merchantKey.isNotBlank() &&
                    rule.categoryId in validCategoryIds &&
                    (rule.accountId == null || rule.accountId in validAccountIds)
            }
            .distinctBy { it.merchantKey }
            .map {
                MerchantRuleEntity(
                    merchantKey = it.merchantKey,
                    type = it.type,
                    categoryId = it.categoryId,
                    accountId = it.accountId,
                    updatedAt = it.updatedAt
                )
            }

        database.withTransaction {
            database.transactionDao().deleteAll()
            database.importBatchDao().deleteAll()
            database.merchantRuleDao().deleteAll()
            database.categoryDao().deleteAll()
            database.accountDao().deleteAll()

            database.accountDao().insertAll(accounts)
            database.categoryDao().insertAll(categories)
            database.transactionDao().insertAll(transactions)
            if (importBatches.isNotEmpty()) {
                database.importBatchDao().insertAll(importBatches)
            }
            if (merchantRules.isNotEmpty()) {
                database.merchantRuleDao().upsertAll(merchantRules)
            }
        }

        payload.settings?.let { restored ->
            preferencesRepository.setMonthlyBudgetCents(restored.monthlyBudgetCents.coerceAtLeast(0L))
            if (restored.currencySymbol.isNotBlank()) {
                preferencesRepository.setCurrencySymbol(restored.currencySymbol)
            }
        }

        transactions.size
    }
}
