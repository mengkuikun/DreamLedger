package com.dreamledger.app.data.repository

import androidx.room.withTransaction
import com.dreamledger.app.data.local.DatabaseSeeder
import com.dreamledger.app.data.local.DreamDatabase
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.CategoryEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.domain.model.AccountGroup
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.AssetsOverview
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.StatsPeriod
import com.dreamledger.app.domain.model.StatsSnapshot
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.LedgerStatsCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

@Singleton
class LedgerRepository @Inject constructor(
    private val database: DreamDatabase,
    private val seeder: DatabaseSeeder
) {
    private val accountDao get() = database.accountDao()
    private val categoryDao get() = database.categoryDao()
    private val transactionDao get() = database.transactionDao()

    suspend fun ensureInitialized() {
        seeder.ensureSeeded()
    }

    fun observeAccounts(): Flow<List<AccountModel>> =
        accountDao.observeAll().map { list -> list.map { it.toModel() } }

    fun observeAssetsOverview(): Flow<AssetsOverview> =
        observeAccounts()
            .map { accounts ->
                var assets = 0L
                var liabilities = 0L
                for (acc in accounts) {
                    if (!acc.includeInNetWorth) continue
                    if (acc.balanceCents >= 0L) {
                        assets += acc.balanceCents
                    } else {
                        liabilities += abs(acc.balanceCents)
                    }
                }
                val groups = AccountType.entries.mapNotNull { type ->
                    val items = accounts.filter { it.type == type }
                    if (items.isEmpty()) null
                    else AccountGroup(
                        type = type,
                        totalCents = items.sumOf { it.balanceCents },
                        accounts = items
                    )
                }
                AssetsOverview(
                    netWorthCents = assets - liabilities,
                    totalAssetsCents = assets,
                    totalLiabilitiesCents = liabilities,
                    accountCount = accounts.size,
                    groups = groups
                )
            }
            .flowOn(Dispatchers.Default)

    fun observeCategories(): Flow<List<CategoryModel>> =
        categoryDao.observeAll().map { list -> list.map { it.toModel() } }

    fun observeTransactionsBetween(
        startMillis: Long,
        endMillis: Long
    ): Flow<List<TransactionRecord>> = combine(
        transactionDao.observeBetween(startMillis, endMillis),
        accountDao.observeAll(),
        categoryDao.observeAll()
    ) { transactions, accounts, categories ->
        val accountMap = accounts.associateBy({ it.id }, { it.toModel() })
        val categoryMap = categories.associateBy({ it.id }, { it.toModel() })
        transactions.mapNotNull { tx ->
            val account = accountMap[tx.accountId] ?: return@mapNotNull null
            TransactionRecord(
                id = tx.id,
                type = runCatching { TransactionType.valueOf(tx.type) }.getOrDefault(TransactionType.EXPENSE),
                amountCents = tx.amountCents,
                category = tx.categoryId?.let { categoryMap[it] },
                account = account,
                targetAccount = tx.targetAccountId?.let { accountMap[it] },
                note = tx.note,
                occurredAt = tx.occurredAt,
                createdAt = tx.createdAt
            )
        }
    }.flowOn(Dispatchers.Default)

    fun observeStats(
        period: StatsPeriod,
        year: Int,
        month: Int,
        type: TransactionType
    ): Flow<StatsSnapshot> {
        val (start, end) = when (period) {
            StatsPeriod.MONTH -> LedgerStatsCalculator.monthRangeMillis(year, month)
            StatsPeriod.YEAR -> LedgerStatsCalculator.yearRangeMillis(year)
        }
        return observeTransactionsBetween(start, end)
            .map { records ->
                LedgerStatsCalculator.buildStatsSnapshot(
                    period = period,
                    year = year,
                    month = month,
                    type = type,
                    records = records
                )
            }
            .flowOn(Dispatchers.Default)
    }

    suspend fun getTransactionById(id: Long): TransactionEntity? =
        transactionDao.getById(id)

    suspend fun saveTransaction(
        existingId: Long?,
        type: TransactionType,
        amountCents: Long,
        categoryId: Long?,
        accountId: Long,
        targetAccountId: Long?,
        note: String,
        occurredAt: Long
    ) {
        require(amountCents > 0L) { "Amount must be positive" }
        if (type == TransactionType.TRANSFER) {
            require(targetAccountId != null && targetAccountId != accountId) {
                "Transfer requires two distinct accounts"
            }
        }

        database.withTransaction {
            val previous = existingId?.let { transactionDao.getById(it) }
            if (previous != null) {
                applyBalanceImpact(previous, reverse = true)
                val updated = previous.copy(
                    type = type.name,
                    amountCents = amountCents,
                    categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                    accountId = accountId,
                    targetAccountId = if (type == TransactionType.TRANSFER) targetAccountId else null,
                    note = note.trim(),
                    occurredAt = occurredAt
                )
                transactionDao.update(updated)
                applyBalanceImpact(updated, reverse = false)
            } else {
                val created = TransactionEntity(
                    type = type.name,
                    amountCents = amountCents,
                    categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                    accountId = accountId,
                    targetAccountId = if (type == TransactionType.TRANSFER) targetAccountId else null,
                    note = note.trim(),
                    occurredAt = occurredAt
                )
                transactionDao.insert(created)
                applyBalanceImpact(created, reverse = false)
            }
        }
    }

    suspend fun deleteTransaction(id: Long) {
        database.withTransaction {
            val previous = transactionDao.getById(id) ?: return@withTransaction
            applyBalanceImpact(previous, reverse = true)
            transactionDao.deleteById(id)
        }
    }

    suspend fun saveAccount(
        existingId: Long?,
        name: String,
        type: AccountType,
        balanceCents: Long,
        iconKey: String,
        accentColorArgb: Long,
        includeInNetWorth: Boolean
    ) {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Account name cannot be empty" }
        database.withTransaction {
            val existing = existingId?.let { accountDao.getById(it) }
            if (existing != null) {
                accountDao.update(
                    existing.copy(
                        name = cleanName,
                        type = type.name,
                        balanceCents = balanceCents,
                        iconKey = iconKey,
                        accentColorArgb = accentColorArgb,
                        includeInNetWorth = includeInNetWorth
                    )
                )
            } else {
                val nextOrder = accountDao.getAll().size
                accountDao.insert(
                    AccountEntity(
                        name = cleanName,
                        type = type.name,
                        balanceCents = balanceCents,
                        iconKey = iconKey,
                        accentColorArgb = accentColorArgb,
                        sortOrder = nextOrder,
                        includeInNetWorth = includeInNetWorth
                    )
                )
            }
        }
    }

    suspend fun deleteAccountIfUnused(accountId: Long): Boolean {
        return database.withTransaction {
            val count = transactionDao.countForAccount(accountId)
            if (count > 0) {
                false
            } else {
                accountDao.deleteById(accountId)
                true
            }
        }
    }

    suspend fun addCustomCategory(
        name: String,
        type: TransactionType,
        iconKey: String,
        colorArgb: Long
    ) {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty())
        require(type == TransactionType.EXPENSE || type == TransactionType.INCOME)
        val existingCount = categoryDao.getAll().count { it.type == type.name }
        categoryDao.insert(
            CategoryEntity(
                name = cleanName,
                type = type.name,
                iconKey = iconKey,
                colorArgb = colorArgb,
                sortOrder = existingCount,
                isSystem = false
            )
        )
    }

    suspend fun deleteCustomCategory(categoryId: Long) {
        categoryDao.deleteCustomById(categoryId)
    }

    suspend fun clearAllTransactionsAndResetBalances() {
        seeder.clearAllTransactionsAndResetBalances()
    }

    private suspend fun applyBalanceImpact(entity: TransactionEntity, reverse: Boolean) {
        val factor = if (reverse) -1L else 1L
        val txType = runCatching { TransactionType.valueOf(entity.type) }.getOrDefault(TransactionType.EXPENSE)
        when (txType) {
            TransactionType.EXPENSE -> {
                accountDao.adjustBalance(entity.accountId, -entity.amountCents * factor)
            }
            TransactionType.INCOME -> {
                accountDao.adjustBalance(entity.accountId, entity.amountCents * factor)
            }
            TransactionType.TRANSFER -> {
                accountDao.adjustBalance(entity.accountId, -entity.amountCents * factor)
                entity.targetAccountId?.let { targetId ->
                    accountDao.adjustBalance(targetId, entity.amountCents * factor)
                }
            }
        }
    }
}
