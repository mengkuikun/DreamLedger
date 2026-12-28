package com.dreamledger.app.data.backup

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.room.withTransaction
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.data.local.DreamDatabase
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.CategoryEntity
import com.dreamledger.app.data.local.entity.ImportBatchEntity
import com.dreamledger.app.data.local.entity.MerchantRuleEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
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

@Immutable
data class LedgerSummarySnapshot(
    val accountCount: Int,
    val categoryCount: Int,
    val transactionCount: Int,
    val latestOccurredAt: Long?
)

@Immutable
data class BackupRestorePreview(
    val sourceLabel: String,
    val rawJson: String,
    val schemaVersion: Int,
    val exportedAt: Long,
    val currentSummary: LedgerSummarySnapshot,
    val backupSummary: LedgerSummarySnapshot,
    val skippedTransactionCount: Int,
    val skippedMerchantRuleCount: Int,
    val blockingReason: String?,
    val requiresEmptyLedgerConfirm: Boolean,
    val isSafetySnapshot: Boolean = false
) {
    val canProceed: Boolean
        get() = blockingReason == null
}

@Immutable
data class SafetySnapshotMeta(
    val savedAtMs: Long,
    val accountCount: Int,
    val transactionCount: Int,
    val latestOccurredAt: Long?,
    val sizeBytes: Long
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

/**
 * Pure Kotlin backup integrity validator and pre-restore inspection engine.
 * Shared by local JSON restore, WebDAV restore, safety-snapshot rollback, and JVM unit tests.
 */
object BackupValidator {

    data class ValidatedBackup(
        val accounts: List<AccountEntity>,
        val categories: List<CategoryEntity>,
        val transactions: List<TransactionEntity>,
        val importBatches: List<ImportBatchEntity>,
        val merchantRules: List<MerchantRuleEntity>,
        val skippedTransactionCount: Int,
        val skippedMerchantRuleCount: Int,
        val latestOccurredAt: Long?
    )

    fun validateAndNormalize(payload: BackupPayload): ValidatedBackup {
        val uniqueAccounts = payload.accounts.distinctBy { it.id }
        val uniqueCategories = payload.categories.distinctBy { it.id }
        val validAccountIds = uniqueAccounts.map { it.id }.toSet()
        val validCategoryIds = uniqueCategories.map { it.id }.toSet()

        val accounts = uniqueAccounts.map {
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
        val categories = uniqueCategories.map {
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
        var skippedTransactions = 0
        val transactions = ArrayList<TransactionEntity>(payload.transactions.size)
        for (tx in payload.transactions) {
            val validRefs = tx.accountId in validAccountIds &&
                (tx.targetAccountId == null || tx.targetAccountId in validAccountIds) &&
                tx.amountCents > 0L
            if (!validRefs) {
                skippedTransactions++
                continue
            }
            val safeExternalKey = tx.externalTxKey
                ?.takeIf { it.isNotBlank() && seenExternalKeys.add(it) }
            transactions.add(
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

        var skippedRules = 0
        val merchantRules = ArrayList<MerchantRuleEntity>()
        val seenRuleKeys = HashSet<String>()
        for (rule in payload.merchantRules) {
            val valid = rule.merchantKey.isNotBlank() &&
                rule.categoryId in validCategoryIds &&
                (rule.accountId == null || rule.accountId in validAccountIds)
            if (!valid) {
                skippedRules++
                continue
            }
            if (seenRuleKeys.add(rule.merchantKey)) {
                merchantRules.add(
                    MerchantRuleEntity(
                        merchantKey = rule.merchantKey,
                        type = rule.type,
                        categoryId = rule.categoryId,
                        accountId = rule.accountId,
                        updatedAt = rule.updatedAt
                    )
                )
            }
        }

        return ValidatedBackup(
            accounts = accounts,
            categories = categories,
            transactions = transactions,
            importBatches = importBatches,
            merchantRules = merchantRules,
            skippedTransactionCount = skippedTransactions,
            skippedMerchantRuleCount = skippedRules,
            latestOccurredAt = transactions.maxOfOrNull { it.occurredAt }
        )
    }

    fun inspectForRestore(
        rawJson: String,
        sourceLabel: String,
        currentSummary: LedgerSummarySnapshot,
        isSafetySnapshot: Boolean = false
    ): BackupRestorePreview {
        val payload = BackupSerializer.decode(rawJson)
        val validated = validateAndNormalize(payload)

        val blockingReason = when {
            validated.accounts.isEmpty() || validated.categories.isEmpty() ->
                "该备份缺少有效账户或分类（账户 ${validated.accounts.size} 个、分类 ${validated.categories.size} 个），继续恢复会导致账本无法使用，已自动拦截。"
            payload.transactions.isNotEmpty() && validated.transactions.isEmpty() ->
                "该备份中的 ${payload.transactions.size} 笔流水均引用了不存在的账户或金额无效，数据不完整，已自动拦截。"
            else -> null
        }

        val requiresEmptyConfirm = !isSafetySnapshot &&
            blockingReason == null &&
            validated.transactions.isEmpty() &&
            currentSummary.transactionCount > 0

        return BackupRestorePreview(
            sourceLabel = sourceLabel,
            rawJson = rawJson,
            schemaVersion = payload.schemaVersion,
            exportedAt = payload.exportedAt,
            currentSummary = currentSummary,
            backupSummary = LedgerSummarySnapshot(
                accountCount = validated.accounts.size,
                categoryCount = validated.categories.size,
                transactionCount = validated.transactions.size,
                latestOccurredAt = validated.latestOccurredAt
            ),
            skippedTransactionCount = validated.skippedTransactionCount,
            skippedMerchantRuleCount = validated.skippedMerchantRuleCount,
            blockingReason = blockingReason,
            requiresEmptyLedgerConfirm = requiresEmptyConfirm,
            isSafetySnapshot = isSafetySnapshot
        )
    }

    /**
     * Atomically writes [jsonContent] into [targetFile] via a temporary sibling file + fsync + decode check.
     * Throws [IOException] if anything fails so callers MUST abort destructive restore operations.
     */
    fun writeSnapshotAtomicallyOrThrow(targetFile: File, jsonContent: String) {
        if (jsonContent.isBlank()) {
            throw IOException("安全快照内容为空，已中止恢复以保护现有账本。")
        }
        val parent = targetFile.parentFile
            ?: throw IOException("无法定位安全快照目录，已中止恢复。")
        if (!parent.exists() && !parent.mkdirs()) {
            throw IOException("无法创建安全快照目录，已中止恢复。")
        }
        val tempFile = File(parent, "${targetFile.name}.tmp")
        try {
            FileOutputStream(tempFile).use { fos ->
                fos.write(jsonContent.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            // Verify readability before replacing previous safety snapshot
            val verifyText = tempFile.readText(Charsets.UTF_8)
            BackupSerializer.decode(verifyText)

            if (targetFile.exists() && !targetFile.delete()) {
                // On POSIX systems renameTo overwrites, but copy fallback handles edge cases
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            } else if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            if (!targetFile.isFile || targetFile.length() <= 0L) {
                throw IOException("安全快照落盘校验失败，已中止恢复。")
            }
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            if (e is IOException) throw e
            throw IOException("创建恢复前安全快照失败：${e.message ?: "磁盘写入异常"}", e)
        }
    }
}

@Singleton
class BackupManager @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val database: DreamDatabase,
    private val preferencesRepository: UserPreferencesRepository
) {
    private val safetySnapshotFile: File
        get() = File(File(context.filesDir, "backups"), SAFETY_SNAPSHOT_FILE_NAME)

    suspend fun getCurrentLedgerSummary(): LedgerSummarySnapshot = withContext(Dispatchers.IO) {
        val accounts = database.accountDao().getAll()
        val categories = database.categoryDao().getAll()
        val transactions = database.transactionDao().getAll()
        LedgerSummarySnapshot(
            accountCount = accounts.size,
            categoryCount = categories.size,
            transactionCount = transactions.size,
            latestOccurredAt = transactions.maxOfOrNull { it.occurredAt }
        )
    }

    suspend fun inspectBackup(
        rawJson: String,
        sourceLabel: String,
        isSafetySnapshot: Boolean = false
    ): BackupRestorePreview = withContext(Dispatchers.IO) {
        val current = getCurrentLedgerSummary()
        BackupValidator.inspectForRestore(
            rawJson = rawJson,
            sourceLabel = sourceLabel,
            currentSummary = current,
            isSafetySnapshot = isSafetySnapshot
        )
    }

    suspend fun getSafetySnapshotMeta(): SafetySnapshotMeta? = withContext(Dispatchers.IO) {
        val file = safetySnapshotFile
        if (!file.isFile || file.length() <= 0L) return@withContext null
        runCatching {
            val payload = BackupSerializer.decode(file.readText(Charsets.UTF_8))
            val validated = BackupValidator.validateAndNormalize(payload)
            SafetySnapshotMeta(
                savedAtMs = if (payload.exportedAt > 0L) payload.exportedAt else file.lastModified(),
                accountCount = validated.accounts.size,
                transactionCount = validated.transactions.size,
                latestOccurredAt = validated.latestOccurredAt,
                sizeBytes = file.length()
            )
        }.getOrNull()
    }

    suspend fun inspectSafetySnapshot(): BackupRestorePreview = withContext(Dispatchers.IO) {
        val file = safetySnapshotFile
        if (!file.isFile || file.length() <= 0L) {
            throw IOException("当前没有可回滚的安全快照。")
        }
        val raw = file.readText(Charsets.UTF_8)
        inspectBackup(
            rawJson = raw,
            sourceLabel = "恢复前自动安全快照",
            isSafetySnapshot = true
        )
    }

    suspend fun createSafetySnapshotOrThrow() = withContext(Dispatchers.IO) {
        val currentJson = exportToJson()
        BackupValidator.writeSnapshotAtomicallyOrThrow(safetySnapshotFile, currentJson)
        DreamLogger.i(
            "Backup",
            "Created pre-restore safety snapshot (${safetySnapshotFile.length()} bytes)",
            alwaysRecord = true
        )
    }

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

    /**
     * Validates backup integrity, creates a mandatory local safety snapshot (aborting restore
     * immediately if snapshot creation fails), and atomically replaces Room tables inside a transaction.
     */
    suspend fun importFromJson(
        rawJson: String,
        allowEmptyTransactions: Boolean = false,
        createSafetySnapshot: Boolean = true
    ): Int = withContext(Dispatchers.IO) {
        val current = getCurrentLedgerSummary()
        val preview = BackupValidator.inspectForRestore(
            rawJson = rawJson,
            sourceLabel = "backup",
            currentSummary = current,
            isSafetySnapshot = !createSafetySnapshot
        )
        preview.blockingReason?.let { reason ->
            throw IllegalArgumentException(reason)
        }
        if (preview.requiresEmptyLedgerConfirm && !allowEmptyTransactions) {
            throw IllegalArgumentException(
                "备份中不含任何流水记录，而当前账本已有 ${current.transactionCount} 笔账单；请先在预览中确认后再覆盖。"
            )
        }

        if (createSafetySnapshot) {
            // Mandatory: snapshot failure throws and aborts restore before touching Room
            createSafetySnapshotOrThrow()
        }

        val payload = BackupSerializer.decode(rawJson)
        val validated = BackupValidator.validateAndNormalize(payload)

        database.withTransaction {
            database.transactionDao().deleteAll()
            database.importBatchDao().deleteAll()
            database.merchantRuleDao().deleteAll()
            database.categoryDao().deleteAll()
            database.accountDao().deleteAll()

            database.accountDao().insertAll(validated.accounts)
            database.categoryDao().insertAll(validated.categories)
            if (validated.transactions.isNotEmpty()) {
                database.transactionDao().insertAll(validated.transactions)
            }
            if (validated.importBatches.isNotEmpty()) {
                database.importBatchDao().insertAll(validated.importBatches)
            }
            if (validated.merchantRules.isNotEmpty()) {
                database.merchantRuleDao().upsertAll(validated.merchantRules)
            }
        }

        payload.settings?.let { restored ->
            preferencesRepository.setMonthlyBudgetCents(restored.monthlyBudgetCents.coerceAtLeast(0L))
            if (restored.currencySymbol.isNotBlank()) {
                preferencesRepository.setCurrencySymbol(restored.currencySymbol)
            }
        }

        validated.transactions.size
    }

    companion object {
        const val SAFETY_SNAPSHOT_FILE_NAME = "pre_restore_safety.json"
    }
}
