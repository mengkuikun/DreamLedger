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

    fun observeAllTransactions(): Flow<List<TransactionRecord>> = combine(
        transactionDao.observeAll(),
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

    fun observeRecentTransactionsForAccount(
        accountId: Long,
        limit: Int = 3
    ): Flow<List<TransactionRecord>> = combine(
        transactionDao.observeRecentForAccount(accountId, limit),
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

    fun observeCategoryDetailTransactions(
        period: StatsPeriod,
        year: Int,
        month: Int,
        type: TransactionType,
        categoryId: Long
    ): Flow<List<TransactionRecord>> {
        val (start, end) = when (period) {
            StatsPeriod.MONTH -> LedgerStatsCalculator.monthRangeMillis(year, month)
            StatsPeriod.YEAR -> LedgerStatsCalculator.yearRangeMillis(year)
        }
        val isUncategorized = categoryId == LedgerStatsCalculator.UNCATEGORIZED_CATEGORY_ID
        return observeTransactionsBetween(start, end)
            .map { records ->
                records.filter { record ->
                    record.type == type && if (isUncategorized) {
                        record.category == null
                    } else {
                        record.category?.id == categoryId
                    }
                }
            }
            .flowOn(Dispatchers.Default)
    }

    suspend fun getTransactionById(id: Long): TransactionEntity? =
        transactionDao.getById(id)

    private val coordinator: LedgerTransactionCoordinator by lazy {
        LedgerTransactionCoordinator(
            accountDao = accountDao,
            transactionDao = transactionDao,
            importBatchDao = database.importBatchDao(),
            merchantRuleDao = database.merchantRuleDao(),
            runInTransaction = { block -> database.withTransaction { block() } }
        )
    }

    suspend fun saveTransaction(
        existingId: Long?,
        type: TransactionType,
        amountCents: Long,
        categoryId: Long?,
        accountId: Long,
        targetAccountId: Long?,
        note: String,
        occurredAt: Long
    ) = coordinator.saveTransaction(
        existingId = existingId,
        type = type,
        amountCents = amountCents,
        categoryId = categoryId,
        accountId = accountId,
        targetAccountId = targetAccountId,
        note = note,
        occurredAt = occurredAt
    )

    data class DeletedTransactionSnapshot(
        val entity: TransactionEntity,
        val affectedBalance: Boolean
    )

    suspend fun deleteTransaction(id: Long) = coordinator.deleteTransaction(id)

    suspend fun deleteTransactionWithSnapshot(id: Long): DeletedTransactionSnapshot? =
        coordinator.deleteTransactionWithSnapshot(id)

    suspend fun restoreDeletedTransaction(snapshot: DeletedTransactionSnapshot): Boolean =
        coordinator.restoreDeletedTransaction(snapshot)

    suspend fun getAccountsSnapshot(): List<AccountModel> =
        accountDao.getAll().map { it.toModel() }

    suspend fun getCategoriesSnapshot(): List<CategoryModel> =
        categoryDao.getAll().map { it.toModel() }

    fun observeImportBatches(): Flow<List<com.dreamledger.app.data.local.entity.ImportBatchEntity>> =
        database.importBatchDao().observeAll()

    suspend fun getMerchantCategoryRules(): List<com.dreamledger.app.data.importer.MerchantCategoryRule> =
        database.merchantRuleDao().getAll().map { entity ->
            com.dreamledger.app.data.importer.MerchantCategoryRule(
                merchantKey = entity.merchantKey,
                type = runCatching { TransactionType.valueOf(entity.type) }.getOrDefault(TransactionType.EXPENSE),
                categoryId = entity.categoryId,
                accountId = entity.accountId
            )
        }

    suspend fun getExistingBillSignatures(): List<com.dreamledger.app.data.importer.ExistingBillSignature> =
        transactionDao.getAll().mapNotNull { entity ->
            if (entity.importBatchId == DatabaseSeeder.DEMO_BATCH_ID) return@mapNotNull null
            val txType = runCatching { TransactionType.valueOf(entity.type) }.getOrDefault(TransactionType.EXPENSE)
            if (txType == TransactionType.TRANSFER) return@mapNotNull null
            com.dreamledger.app.data.importer.ExistingBillSignature(
                type = txType,
                amountCents = entity.amountCents,
                occurredAt = entity.occurredAt,
                externalTxKey = entity.externalTxKey
            )
        }

    data class UndoImportResult(
        val removedCount: Int,
        val rolledBackBalances: Boolean
    )

    /**
     * Atomically imports an external WeChat/Alipay statement batch, records an `ImportBatchEntity`
     * for one-tap batch undo, deduplicates via DB unique `externalTxKey`, optionally updates
     * affected account balances (off by default for historical statements), and persists
     * user-edited merchant categorization rules.
     */
    suspend fun importExternalBatch(
        platform: com.dreamledger.app.data.importer.ExternalBillPlatform,
        fileName: String,
        items: List<com.dreamledger.app.data.importer.ExternalBillPreviewItem>,
        updateAccountBalances: Boolean = false
    ): Int = coordinator.importExternalBatch(
        platform = platform,
        fileName = fileName,
        items = items,
        updateAccountBalances = updateAccountBalances
    )

    /**
     * Atomically undoes an entire imported batch by removing all transactions in the batch,
     * rolling back account balances ONLY if that batch originally modified balances, and
     * deleting the batch history record.
     */
    suspend fun undoImportBatch(batchId: String): UndoImportResult =
        coordinator.undoImportBatch(batchId)

    suspend fun saveTransactionsBatch(bills: List<com.dreamledger.app.domain.util.ParsedNaturalBill>) =
        coordinator.saveTransactionsBatch(bills)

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
            val txCount = transactionDao.countForAccount(accountId)
            val voucherCount = database.voucherDao().countForAccount(accountId)
            if (txCount > 0 || voucherCount > 0) {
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

    fun observeHasDemoData(): Flow<Boolean> =
        transactionDao.observeCountByBatchId(DatabaseSeeder.DEMO_BATCH_ID).map { it > 0 }

    suspend fun loadDemoData(): Int = seeder.loadDemoData()

    suspend fun undoDemoData(): Int = seeder.undoDemoData()

    suspend fun clearAllTransactionsAndResetBalances() {
        seeder.clearAllTransactionsAndResetBalances()
    }
}

/**
 * Shared atomic transaction & balance-impact coordinator used by [LedgerRepository]
 * and directly exercised by JVM regression tests with in-memory DAOs.
 *
 * Single source of truth for whether a transaction affects real account balances:
 * - Manual / spoken / transfer entries (`importBatchId == null`): always affects balance.
 * - Reversible demo batch (`importBatchId == DatabaseSeeder.DEMO_BATCH_ID`): affects balance.
 * - External imported batches: strictly follows `ImportBatchEntity.affectsBalance`
 *   (defaults to `true` only when legacy backup lacks the batch row).
 */
internal class LedgerTransactionCoordinator(
    private val accountDao: com.dreamledger.app.data.local.dao.AccountDao,
    private val transactionDao: com.dreamledger.app.data.local.dao.TransactionDao,
    private val importBatchDao: com.dreamledger.app.data.local.dao.ImportBatchDao,
    private val merchantRuleDao: com.dreamledger.app.data.local.dao.MerchantRuleDao,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit
) {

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

        runInTransaction {
            val previous = existingId?.let { transactionDao.getById(it) }
            if (previous != null) {
                val affectsBalance = shouldAffectBalance(previous.importBatchId)
                if (affectsBalance) {
                    applyBalanceImpact(previous, reverse = true)
                }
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
                if (affectsBalance) {
                    applyBalanceImpact(updated, reverse = false)
                }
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
        deleteTransactionWithSnapshot(id)
    }

    suspend fun deleteTransactionWithSnapshot(id: Long): LedgerRepository.DeletedTransactionSnapshot? {
        var snapshot: LedgerRepository.DeletedTransactionSnapshot? = null
        runInTransaction {
            val previous = transactionDao.getById(id) ?: return@runInTransaction
            val affectsBalance = shouldAffectBalance(previous.importBatchId)
            if (affectsBalance) {
                applyBalanceImpact(previous, reverse = true)
            }
            transactionDao.deleteById(id)
            snapshot = LedgerRepository.DeletedTransactionSnapshot(
                entity = previous,
                affectedBalance = affectsBalance
            )
        }
        return snapshot
    }

    suspend fun restoreDeletedTransaction(snapshot: LedgerRepository.DeletedTransactionSnapshot): Boolean {
        var restored = false
        runInTransaction {
            val entity = snapshot.entity
            if (accountDao.getById(entity.accountId) == null) return@runInTransaction
            if (entity.type == TransactionType.TRANSFER.name) {
                val targetId = entity.targetAccountId ?: return@runInTransaction
                if (accountDao.getById(targetId) == null) return@runInTransaction
            }
            val batchId = entity.importBatchId
            if (!batchId.isNullOrBlank() && batchId != DatabaseSeeder.DEMO_BATCH_ID) {
                if (importBatchDao.getById(batchId) == null) return@runInTransaction
            }
            val insertedId = transactionDao.insertIgnore(entity)
            if (insertedId != -1L) {
                if (snapshot.affectedBalance) {
                    applyBalanceImpact(entity, reverse = false)
                }
                restored = true
            }
        }
        return restored
    }

    suspend fun importExternalBatch(
        platform: com.dreamledger.app.data.importer.ExternalBillPlatform,
        fileName: String,
        items: List<com.dreamledger.app.data.importer.ExternalBillPreviewItem>,
        updateAccountBalances: Boolean = false
    ): Int {
        val importable = items.filter {
            it.status == com.dreamledger.app.data.importer.ExternalBillRowStatus.IMPORTABLE &&
                it.amountCents > 0L
        }
        if (importable.isEmpty()) return 0

        val now = System.currentTimeMillis()
        val batchId = "imp_${now}_${java.util.UUID.randomUUID().toString().take(6)}"
        var insertedCount = 0
        var insertedExpenseCents = 0L
        var insertedIncomeCents = 0L
        val insertedItems = ArrayList<com.dreamledger.app.data.importer.ExternalBillPreviewItem>(importable.size)

        runInTransaction {
            for (item in importable) {
                val entity = TransactionEntity(
                    type = item.type.name,
                    amountCents = item.amountCents,
                    categoryId = if (item.type == TransactionType.TRANSFER) null else item.categoryId,
                    accountId = item.accountId,
                    targetAccountId = null,
                    note = item.note.trim(),
                    occurredAt = item.occurredAt,
                    importBatchId = batchId,
                    externalTxKey = item.externalTxKey
                )
                val insertedId = transactionDao.insertIgnore(entity)
                if (insertedId != -1L) {
                    if (updateAccountBalances) {
                        applyBalanceImpact(entity, reverse = false)
                    }
                    insertedCount++
                    insertedItems.add(item)
                    if (item.type == TransactionType.EXPENSE) {
                        insertedExpenseCents += item.amountCents
                    } else if (item.type == TransactionType.INCOME) {
                        insertedIncomeCents += item.amountCents
                    }
                }
            }

            if (insertedCount > 0) {
                importBatchDao.insert(
                    com.dreamledger.app.data.local.entity.ImportBatchEntity(
                        batchId = batchId,
                        platform = platform.label,
                        fileName = fileName,
                        importedCount = insertedCount,
                        expenseCents = insertedExpenseCents,
                        incomeCents = insertedIncomeCents,
                        importedAt = now,
                        affectsBalance = updateAccountBalances
                    )
                )
            }

            // Persist user category corrections as category-only merchant rules (never bind payment account)
            val learnedRules = insertedItems
                .filter { it.userEditedCategory && it.merchantKey.isNotBlank() && it.categoryId != null }
                .associateBy { it.merchantKey }
                .values
                .map { item ->
                    com.dreamledger.app.data.local.entity.MerchantRuleEntity(
                        merchantKey = item.merchantKey,
                        type = item.type.name,
                        categoryId = item.categoryId!!,
                        accountId = null,
                        updatedAt = now
                    )
                }
            if (learnedRules.isNotEmpty()) {
                merchantRuleDao.upsertAll(learnedRules)
            }
        }
        return insertedCount
    }

    suspend fun undoImportBatch(batchId: String): LedgerRepository.UndoImportResult {
        var removedCount = 0
        var rolledBackBalances = false
        runInTransaction {
            val shouldRollback = shouldAffectBalance(batchId)
            val batchTxs = transactionDao.getByBatchId(batchId)
            if (shouldRollback) {
                for (tx in batchTxs) {
                    applyBalanceImpact(tx, reverse = true)
                }
                rolledBackBalances = batchTxs.isNotEmpty()
            }
            transactionDao.deleteByBatchId(batchId)
            importBatchDao.deleteById(batchId)
            removedCount = batchTxs.size
        }
        return LedgerRepository.UndoImportResult(
            removedCount = removedCount,
            rolledBackBalances = rolledBackBalances
        )
    }

    suspend fun saveTransactionsBatch(bills: List<com.dreamledger.app.domain.util.ParsedNaturalBill>) {
        if (bills.isEmpty()) return
        runInTransaction {
            for (bill in bills) {
                require(bill.amountCents > 0L) { "Amount must be positive" }
                val entity = TransactionEntity(
                    type = bill.type.name,
                    amountCents = bill.amountCents,
                    categoryId = if (bill.type == TransactionType.TRANSFER) null else bill.categoryId,
                    accountId = bill.accountId,
                    targetAccountId = if (bill.type == TransactionType.TRANSFER) bill.targetAccountId else null,
                    note = bill.note.trim(),
                    occurredAt = bill.occurredAt
                )
                transactionDao.insert(entity)
                applyBalanceImpact(entity, reverse = false)
            }
        }
    }

    internal suspend fun shouldAffectBalance(importBatchId: String?): Boolean {
        if (importBatchId.isNullOrBlank()) return true
        if (importBatchId == DatabaseSeeder.DEMO_BATCH_ID) return true
        val batch = importBatchDao.getById(importBatchId)
        return batch?.affectsBalance ?: true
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
