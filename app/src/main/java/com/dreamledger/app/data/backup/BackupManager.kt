package com.dreamledger.app.data.backup

import androidx.room.withTransaction
import com.dreamledger.app.data.local.DreamDatabase
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.CategoryEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import kotlinx.coroutines.Dispatchers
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
    val transactions: List<BackupTransaction>
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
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
    private val database: DreamDatabase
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
        BackupSerializer.encode(
            BackupPayload(
                exportedAt = System.currentTimeMillis(),
                accounts = accounts,
                categories = categories,
                transactions = transactions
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

        database.withTransaction {
            database.transactionDao().deleteAll()
            database.importBatchDao().deleteAll()
            database.categoryDao().deleteAll()
            database.accountDao().deleteAll()

            database.accountDao().insertAll(accounts)
            database.categoryDao().insertAll(categories)
            database.transactionDao().insertAll(transactions)
        }
        transactions.size
    }
}
