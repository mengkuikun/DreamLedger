package com.dreamledger.app.data.repository

import com.dreamledger.app.data.importer.ExternalBillPlatform
import com.dreamledger.app.data.importer.ExternalBillPreviewItem
import com.dreamledger.app.data.importer.ExternalBillRowStatus
import com.dreamledger.app.data.local.DatabaseSeeder
import com.dreamledger.app.data.local.dao.AccountDao
import com.dreamledger.app.data.local.dao.ImportBatchDao
import com.dreamledger.app.data.local.dao.MerchantRuleDao
import com.dreamledger.app.data.local.dao.TransactionDao
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.ImportBatchEntity
import com.dreamledger.app.data.local.entity.MerchantRuleEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.domain.model.TransactionType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Directly exercises the real production [LedgerTransactionCoordinator] (used by [LedgerRepository])
 * against stateful in-memory Room DAO implementations, covering every single-edit, single-delete,
 * account-switch, income, transfer, deduplication, and batch-undo balance scenario.
 */
class LedgerBalanceConsistencyTest {

    private class InMemoryAccountDao(initial: List<AccountEntity>) : AccountDao {
        private val items = LinkedHashMap<Long, AccountEntity>().apply {
            initial.forEach { put(it.id, it) }
        }
        private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1L
        private val flow = MutableStateFlow(items.values.toList())

        private fun publish() { flow.value = items.values.toList() }
        override fun observeAll(): Flow<List<AccountEntity>> = flow
        override suspend fun getAll(): List<AccountEntity> = items.values.toList()
        override suspend fun getById(id: Long): AccountEntity? = items[id]
        override suspend fun insert(entity: AccountEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            items[id] = entity.copy(id = id)
            publish()
            return id
        }
        override suspend fun insertAll(entities: List<AccountEntity>): List<Long> =
            entities.map { insert(it) }
        override suspend fun update(entity: AccountEntity) {
            items[entity.id] = entity
            publish()
        }
        override suspend fun adjustBalance(accountId: Long, deltaCents: Long) {
            val existing = items[accountId] ?: return
            items[accountId] = existing.copy(balanceCents = existing.balanceCents + deltaCents)
            publish()
        }
        override suspend fun deleteById(accountId: Long) {
            items.remove(accountId)
            publish()
        }
        override suspend fun deleteAll() {
            items.clear()
            publish()
        }
    }

    private class InMemoryTransactionDao : TransactionDao {
        private val items = LinkedHashMap<Long, TransactionEntity>()
        private var nextId = 1L
        private val flow = MutableStateFlow<List<TransactionEntity>>(emptyList())

        private fun publish() { flow.value = items.values.toList() }
        override fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>> =
            flow.map { list -> list.filter { it.occurredAt in startMillis until endMillis } }
        override fun observeRecentForAccount(accountId: Long, limit: Int): Flow<List<TransactionEntity>> =
            flow.map { list -> list.filter { it.accountId == accountId || it.targetAccountId == accountId }.take(limit) }
        override fun observeAll(): Flow<List<TransactionEntity>> = flow
        override suspend fun getAll(): List<TransactionEntity> = items.values.toList()
        override suspend fun getById(id: Long): TransactionEntity? = items[id]
        override suspend fun getByBatchId(batchId: String): List<TransactionEntity> =
            items.values.filter { it.importBatchId == batchId }
        override fun observeCountByBatchId(batchId: String): Flow<Int> =
            flow.map { list -> list.count { it.importBatchId == batchId } }
        override suspend fun countByBatchId(batchId: String): Int =
            items.values.count { it.importBatchId == batchId }
        override suspend fun getAllExternalTxKeys(): List<String> =
            items.values.mapNotNull { it.externalTxKey }
        override suspend fun countForAccount(accountId: Long): Int =
            items.values.count { it.accountId == accountId || it.targetAccountId == accountId }
        override suspend fun insert(entity: TransactionEntity): Long {
            val id = if (entity.id == 0L) nextId++ else entity.id
            items[id] = entity.copy(id = id)
            publish()
            return id
        }
        override suspend fun insertIgnore(entity: TransactionEntity): Long {
            val key = entity.externalTxKey
            if (key != null && items.values.any { it.externalTxKey == key }) {
                return -1L
            }
            return insert(entity)
        }
        override suspend fun insertAll(entities: List<TransactionEntity>) {
            entities.forEach { insert(it) }
        }
        override suspend fun update(entity: TransactionEntity) {
            items[entity.id] = entity
            publish()
        }
        override suspend fun deleteById(id: Long) {
            items.remove(id)
            publish()
        }
        override suspend fun deleteByBatchId(batchId: String) {
            items.entries.removeIf { it.value.importBatchId == batchId }
            publish()
        }
        override suspend fun deleteAll() {
            items.clear()
            publish()
        }
    }

    private class InMemoryImportBatchDao : ImportBatchDao {
        private val items = LinkedHashMap<String, ImportBatchEntity>()
        private val flow = MutableStateFlow<List<ImportBatchEntity>>(emptyList())

        private fun publish() { flow.value = items.values.toList() }
        override fun observeAll(): Flow<List<ImportBatchEntity>> = flow
        override suspend fun getAll(): List<ImportBatchEntity> = items.values.toList()
        override suspend fun getById(batchId: String): ImportBatchEntity? = items[batchId]
        override suspend fun insert(entity: ImportBatchEntity) {
            items[entity.batchId] = entity
            publish()
        }
        override suspend fun insertAll(entities: List<ImportBatchEntity>) {
            entities.forEach { items[it.batchId] = it }
            publish()
        }
        override suspend fun deleteById(batchId: String) {
            items.remove(batchId)
            publish()
        }
        override suspend fun deleteAll() {
            items.clear()
            publish()
        }
    }

    private class InMemoryMerchantRuleDao : MerchantRuleDao {
        private val items = LinkedHashMap<String, MerchantRuleEntity>()
        private val flow = MutableStateFlow<List<MerchantRuleEntity>>(emptyList())

        override fun observeAll(): Flow<List<MerchantRuleEntity>> = flow
        override suspend fun getAll(): List<MerchantRuleEntity> = items.values.toList()
        override suspend fun upsertAll(rules: List<MerchantRuleEntity>) {
            rules.forEach { items[it.merchantKey] = it }
            flow.value = items.values.toList()
        }
        override suspend fun deleteAll() {
            items.clear()
            flow.value = emptyList()
        }
    }

    private data class Harness(
        val accountDao: InMemoryAccountDao,
        val transactionDao: InMemoryTransactionDao,
        val importBatchDao: InMemoryImportBatchDao,
        val merchantRuleDao: InMemoryMerchantRuleDao,
        val coordinator: LedgerTransactionCoordinator
    )

    private fun createHarness(
        wechatBalanceCents: Long = 100_000L,
        alipayBalanceCents: Long = 50_000L
    ): Harness {
        val accDao = InMemoryAccountDao(
            listOf(
                AccountEntity(id = 1L, name = "微信钱包", type = "EWALLET", balanceCents = wechatBalanceCents, iconKey = "wallet", accentColorArgb = 0xFF10B981L),
                AccountEntity(id = 2L, name = "支付宝", type = "EWALLET", balanceCents = alipayBalanceCents, iconKey = "wallet", accentColorArgb = 0xFF0D84FFL)
            )
        )
        val txDao = InMemoryTransactionDao()
        val batchDao = InMemoryImportBatchDao()
        val ruleDao = InMemoryMerchantRuleDao()
        val coordinator = LedgerTransactionCoordinator(
            accountDao = accDao,
            transactionDao = txDao,
            importBatchDao = batchDao,
            merchantRuleDao = ruleDao,
            runInTransaction = { block -> block() }
        )
        return Harness(accDao, txDao, batchDao, ruleDao, coordinator)
    }

    private fun samplePreviewItem(
        id: String = "row1",
        type: TransactionType = TransactionType.EXPENSE,
        amountCents: Long = 10_000L,
        accountId: Long = 1L,
        externalTxKey: String? = "WECHAT:ORD001"
    ) = ExternalBillPreviewItem(
        id = id,
        status = ExternalBillRowStatus.IMPORTABLE,
        statusReason = "可导入",
        type = type,
        amountCents = amountCents,
        originalAmountCents = amountCents,
        occurredAt = 1_700_000_000_000L,
        counterparty = "星巴克",
        goods = "拿铁",
        note = "咖啡",
        externalTxKey = externalTxKey,
        merchantKey = "星巴克",
        categoryId = 1L,
        categoryName = "餐饮",
        categoryIconKey = "utensils",
        categoryColorArgb = 0xFFFF6B6BL,
        accountId = accountId,
        accountName = "微信钱包"
    )

    @Test
    fun recordsOnlyImport_singleDeleteEditAccountSwitchAndUndoNeverModifyRealBalances() = runTest {
        // Case 1: Delete single record from records-only batch (1000 yuan stays 1000 yuan)
        run {
            val h = createHarness(wechatBalanceCents = 100_000L)
            h.coordinator.importExternalBatch(
                platform = ExternalBillPlatform.WECHAT,
                fileName = "wx.xlsx",
                items = listOf(samplePreviewItem(amountCents = 10_000L)),
                updateAccountBalances = false
            )
            assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
            val txId = h.transactionDao.getAll().single().id

            h.coordinator.deleteTransaction(txId)
            assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
            assertTrue(h.transactionDao.getAll().isEmpty())
        }

        // Case 2: Edit amount (100 -> 80), switch account (1 -> 2), change to income, then undo batch -> balances untouched
        run {
            val h = createHarness(wechatBalanceCents = 100_000L, alipayBalanceCents = 50_000L)
            h.coordinator.importExternalBatch(
                platform = ExternalBillPlatform.WECHAT,
                fileName = "wx.xlsx",
                items = listOf(samplePreviewItem(amountCents = 10_000L)),
                updateAccountBalances = false
            )
            val tx = h.transactionDao.getAll().single()

            // Edit amount 100 -> 80
            h.coordinator.saveTransaction(
                existingId = tx.id,
                type = TransactionType.EXPENSE,
                amountCents = 8_000L,
                categoryId = 1L,
                accountId = 1L,
                targetAccountId = null,
                note = "改为80",
                occurredAt = tx.occurredAt
            )
            assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)

            // Switch account 1 -> 2 and type EXPENSE -> INCOME
            h.coordinator.saveTransaction(
                existingId = tx.id,
                type = TransactionType.INCOME,
                amountCents = 15_000L,
                categoryId = 2L,
                accountId = 2L,
                targetAccountId = null,
                note = "换账户改收入",
                occurredAt = tx.occurredAt
            )
            assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
            assertEquals(50_000L, h.accountDao.getById(2L)!!.balanceCents)

            // Undo entire batch after editing
            val undo = h.coordinator.undoImportBatch(tx.importBatchId!!)
            assertEquals(1, undo.removedCount)
            assertFalse(undo.rolledBackBalances)
            assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
            assertEquals(50_000L, h.accountDao.getById(2L)!!.balanceCents)
        }
    }

    @Test
    fun balanceSyncedImport_singleDeleteEditAccountSwitchAndUndoStayExactToTheCent() = runTest {
        // Case 1: Delete single record restores 900 -> 1000
        run {
            val h = createHarness(wechatBalanceCents = 100_000L)
            h.coordinator.importExternalBatch(
                platform = ExternalBillPlatform.ALIPAY,
                fileName = "ali.csv",
                items = listOf(samplePreviewItem(amountCents = 10_000L)),
                updateAccountBalances = true
            )
            assertEquals(90_000L, h.accountDao.getById(1L)!!.balanceCents)

            val tx = h.transactionDao.getAll().single()
            h.coordinator.deleteTransaction(tx.id)
            assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
        }

        // Case 2: Edit 100 -> 80 => 920; switch account 1 -> 2 => acc1=1000, acc2=420; undo batch => acc1=1000, acc2=500
        run {
            val h = createHarness(wechatBalanceCents = 100_000L, alipayBalanceCents = 50_000L)
            h.coordinator.importExternalBatch(
                platform = ExternalBillPlatform.WECHAT,
                fileName = "wx.xlsx",
                items = listOf(samplePreviewItem(amountCents = 10_000L)),
                updateAccountBalances = true
            )
            assertEquals(90_000L, h.accountDao.getById(1L)!!.balanceCents)

            val tx = h.transactionDao.getAll().single()
            h.coordinator.saveTransaction(
                existingId = tx.id,
                type = TransactionType.EXPENSE,
                amountCents = 8_000L,
                categoryId = 1L,
                accountId = 1L,
                targetAccountId = null,
                note = "改为80",
                occurredAt = tx.occurredAt
            )
            assertEquals(92_000L, h.accountDao.getById(1L)!!.balanceCents)

            h.coordinator.saveTransaction(
                existingId = tx.id,
                type = TransactionType.EXPENSE,
                amountCents = 8_000L,
                categoryId = 1L,
                accountId = 2L,
                targetAccountId = null,
                note = "换到支付宝",
                occurredAt = tx.occurredAt
            )
            assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
            assertEquals(42_000L, h.accountDao.getById(2L)!!.balanceCents)

            val undo = h.coordinator.undoImportBatch(tx.importBatchId!!)
            assertEquals(1, undo.removedCount)
            assertTrue(undo.rolledBackBalances)
            assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
            assertEquals(50_000L, h.accountDao.getById(2L)!!.balanceCents)
        }
    }

    @Test
    fun manualTransactionsTransfersDemoBatchAndDuplicateImportDeduplicationWorkProperly() = runTest {
        val h = createHarness(wechatBalanceCents = 100_000L, alipayBalanceCents = 50_000L)

        // Manual transfer 200 yuan from WeChat -> Alipay
        h.coordinator.saveTransaction(
            existingId = null,
            type = TransactionType.TRANSFER,
            amountCents = 20_000L,
            categoryId = null,
            accountId = 1L,
            targetAccountId = 2L,
            note = "提现",
            occurredAt = 1_700_000_000_000L
        )
        assertEquals(80_000L, h.accountDao.getById(1L)!!.balanceCents)
        assertEquals(70_000L, h.accountDao.getById(2L)!!.balanceCents)

        // Edit transfer to 150 yuan
        val transferTx = h.transactionDao.getAll().single()
        h.coordinator.saveTransaction(
            existingId = transferTx.id,
            type = TransactionType.TRANSFER,
            amountCents = 15_000L,
            categoryId = null,
            accountId = 1L,
            targetAccountId = 2L,
            note = "改150",
            occurredAt = transferTx.occurredAt
        )
        assertEquals(85_000L, h.accountDao.getById(1L)!!.balanceCents)
        assertEquals(65_000L, h.accountDao.getById(2L)!!.balanceCents)

        // Demo batch transaction affects balance properly when edited/deleted
        assertTrue(h.coordinator.shouldAffectBalance(DatabaseSeeder.DEMO_BATCH_ID))
        // Legacy missing importBatch row defaults to true
        assertTrue(h.coordinator.shouldAffectBalance("legacy_missing_batch"))

        // Duplicate import with identical externalTxKey does not double-insert or double-adjust balance
        val firstInserted = h.coordinator.importExternalBatch(
            platform = ExternalBillPlatform.WECHAT,
            fileName = "dup1.xlsx",
            items = listOf(samplePreviewItem(amountCents = 5_000L, externalTxKey = "WECHAT:UNIQUE_99")),
            updateAccountBalances = true
        )
        val secondInserted = h.coordinator.importExternalBatch(
            platform = ExternalBillPlatform.WECHAT,
            fileName = "dup2.xlsx",
            items = listOf(samplePreviewItem(amountCents = 5_000L, externalTxKey = "WECHAT:UNIQUE_99")),
            updateAccountBalances = true
        )
        assertEquals(1, firstInserted)
        assertEquals(0, secondInserted)
        assertEquals(80_000L, h.accountDao.getById(1L)!!.balanceCents)
    }

    @Test
    fun merchantRuleLearningSavesCategoryOnlyWithoutBindingAccountAndSkipsUninsertedDuplicates() = runTest {
        val h = createHarness()

        // M1/M3/M4: Same merchant across two different accounts with category edited -> rule stores accountId = null
        val rowA = samplePreviewItem(
            id = "r1",
            accountId = 1L,
            externalTxKey = "WECHAT:M1_A"
        ).copy(categoryId = 2L, userEditedCategory = true)
        val rowB = samplePreviewItem(
            id = "r2",
            accountId = 2L,
            externalTxKey = "WECHAT:M1_B"
        ).copy(categoryId = 2L, userEditedCategory = true)
        // Row with only account changed (userEditedCategory = false) -> must NOT create a merchant rule
        val rowAccountOnly = samplePreviewItem(
            id = "r3",
            accountId = 2L,
            externalTxKey = "WECHAT:M1_C"
        ).copy(merchantKey = "美团外卖|EXPENSE", categoryId = 1L, userEditedCategory = false)

        h.coordinator.importExternalBatch(
            platform = ExternalBillPlatform.WECHAT,
            fileName = "rules.xlsx",
            items = listOf(rowA, rowB, rowAccountOnly),
            updateAccountBalances = false
        )

        val rules = h.merchantRuleDao.getAll()
        assertEquals(1, rules.size)
        val learned = rules.single()
        assertEquals("星巴克", learned.merchantKey)
        assertEquals(2L, learned.categoryId)
        assertEquals(null, learned.accountId)

        // Duplicate row ignored by unique externalTxKey must NOT overwrite learned category rule
        val dupIgnored = rowA.copy(id = "r4", categoryId = 9L, userEditedCategory = true)
        val insertedDup = h.coordinator.importExternalBatch(
            platform = ExternalBillPlatform.WECHAT,
            fileName = "rules_dup.xlsx",
            items = listOf(dupIgnored),
            updateAccountBalances = false
        )
        assertEquals(0, insertedDup)
        assertEquals(2L, h.merchantRuleDao.getAll().single().categoryId)
    }

    @Test
    fun undoDeleteRestoresManualExpenseAndTransferBalancesLosslessly() = runTest {
        val h = createHarness(wechatBalanceCents = 100_000L, alipayBalanceCents = 50_000L)

        // Manual expense: 1000 -> 880 -> delete -> 1000 -> undo -> 880
        h.coordinator.saveTransaction(
            existingId = null,
            type = TransactionType.EXPENSE,
            amountCents = 12_000L,
            categoryId = 1L,
            accountId = 1L,
            targetAccountId = null,
            note = "晚餐",
            occurredAt = 1_700_000_000_000L
        )
        val expenseId = h.transactionDao.getAll().single().id
        assertEquals(88_000L, h.accountDao.getById(1L)!!.balanceCents)

        val expSnapshot = h.coordinator.deleteTransactionWithSnapshot(expenseId)!!
        assertTrue(expSnapshot.affectedBalance)
        assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
        assertTrue(h.transactionDao.getAll().isEmpty())

        assertTrue(h.coordinator.restoreDeletedTransaction(expSnapshot))
        assertEquals(88_000L, h.accountDao.getById(1L)!!.balanceCents)
        assertEquals(1, h.transactionDao.getAll().size)
        assertEquals("晚餐", h.transactionDao.getAll().single().note)

        // Manual transfer: 880/500 -> 680/700 -> delete -> 880/500 -> undo -> 680/700
        h.coordinator.saveTransaction(
            existingId = null,
            type = TransactionType.TRANSFER,
            amountCents = 20_000L,
            categoryId = null,
            accountId = 1L,
            targetAccountId = 2L,
            note = "转给支付宝",
            occurredAt = 1_700_000_100_000L
        )
        val transferId = h.transactionDao.getAll().first { it.type == TransactionType.TRANSFER.name }.id
        assertEquals(68_000L, h.accountDao.getById(1L)!!.balanceCents)
        assertEquals(70_000L, h.accountDao.getById(2L)!!.balanceCents)

        val trSnapshot = h.coordinator.deleteTransactionWithSnapshot(transferId)!!
        assertEquals(88_000L, h.accountDao.getById(1L)!!.balanceCents)
        assertEquals(50_000L, h.accountDao.getById(2L)!!.balanceCents)

        assertTrue(h.coordinator.restoreDeletedTransaction(trSnapshot))
        assertEquals(68_000L, h.accountDao.getById(1L)!!.balanceCents)
        assertEquals(70_000L, h.accountDao.getById(2L)!!.balanceCents)
    }

    @Test
    fun undoDeleteHonorsRecordsOnlyImportBatchAndGuardsAgainstUndoneBatchOrDuplicateKey() = runTest {
        // Records-only import: deleting and undoing must never touch real balance and must keep batchId + externalTxKey
        val h = createHarness(wechatBalanceCents = 100_000L)
        h.coordinator.importExternalBatch(
            platform = ExternalBillPlatform.WECHAT,
            fileName = "wx_undo.xlsx",
            items = listOf(samplePreviewItem(amountCents = 10_000L, externalTxKey = "WECHAT:UNDO_1")),
            updateAccountBalances = false
        )
        val imported = h.transactionDao.getAll().single()
        val batchId = imported.importBatchId!!

        val snap = h.coordinator.deleteTransactionWithSnapshot(imported.id)!!
        assertFalse(snap.affectedBalance)
        assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)

        assertTrue(h.coordinator.restoreDeletedTransaction(snap))
        assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
        val restored = h.transactionDao.getAll().single()
        assertEquals(batchId, restored.importBatchId)
        assertEquals("WECHAT:UNDO_1", restored.externalTxKey)

        // Duplicate externalTxKey guard: restoring the same snapshot a second time must fail without touching balance
        assertFalse(h.coordinator.restoreDeletedTransaction(snap))
        assertEquals(1, h.transactionDao.getAll().size)

        // Undone-batch guard: if user deletes a record and then undoes the entire batch, undo-delete must safely abort
        val snap2 = h.coordinator.deleteTransactionWithSnapshot(restored.id)!!
        h.coordinator.undoImportBatch(batchId)
        assertFalse(h.coordinator.restoreDeletedTransaction(snap2))
        assertTrue(h.transactionDao.getAll().isEmpty())
        assertEquals(100_000L, h.accountDao.getById(1L)!!.balanceCents)
    }
}

