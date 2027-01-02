package com.dreamledger.app.data.repository

import com.dreamledger.app.data.local.dao.AccountDao
import com.dreamledger.app.data.local.dao.TransactionDao
import com.dreamledger.app.data.local.dao.VoucherDao
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.data.local.entity.VoucherEntity
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.VoucherStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Verifies exact integer-cent double-entry invariants for [VoucherCoordinator]:
 * - Purchasing a voucher transfers from cash account to prepaid voucher account (no expense spike)
 * - Registering a pre-existing voucher without deduction does not double-deduct cash account
 * - Redeeming single-use & multi-use punch cards records exact expenses on usage date (zero 1-cent drift)
 * - Refunding fully keeps expense/income untouched; refunding with fee books exact fee expense & zeros card
 * - Expiring a non-refundable voucher books exact loss expense & zeros card
 * - Undoing an unused voucher reverses purchase transfer & restores both balances cleanly
 */
class VoucherCoordinatorTest {

    private class FakeAccountDao(initial: List<AccountEntity>) : AccountDao {
        private val items = LinkedHashMap<Long, AccountEntity>()
        private var nextId = 10L
        private val flow = MutableStateFlow<List<AccountEntity>>(emptyList())

        init {
            initial.forEach { items[it.id] = it }
            flow.value = items.values.toList()
        }

        override fun observeAll(): Flow<List<AccountEntity>> = flow
        override suspend fun getAll(): List<AccountEntity> = items.values.toList()
        override suspend fun getById(id: Long): AccountEntity? = items[id]
        override suspend fun insert(entity: AccountEntity): Long {
            val id = if (entity.id > 0L) entity.id else nextId++
            items[id] = entity.copy(id = id)
            flow.value = items.values.toList()
            return id
        }
        override suspend fun insertAll(entities: List<AccountEntity>): List<Long> = entities.map { insert(it) }
        override suspend fun update(entity: AccountEntity) {
            items[entity.id] = entity
            flow.value = items.values.toList()
        }
        override suspend fun adjustBalance(accountId: Long, deltaCents: Long) {
            val cur = items[accountId] ?: return
            items[accountId] = cur.copy(balanceCents = cur.balanceCents + deltaCents)
            flow.value = items.values.toList()
        }
        override suspend fun deleteById(accountId: Long) {
            items.remove(accountId)
            flow.value = items.values.toList()
        }
        override suspend fun deleteAll() {
            items.clear()
            flow.value = emptyList()
        }
    }

    private class FakeTransactionDao : TransactionDao {
        private val items = LinkedHashMap<Long, TransactionEntity>()
        private var nextId = 100L
        private val flow = MutableStateFlow<List<TransactionEntity>>(emptyList())

        override fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>> = flow
        override fun observeRecentForAccount(accountId: Long, limit: Int): Flow<List<TransactionEntity>> = flow
        override fun observeAll(): Flow<List<TransactionEntity>> = flow
        override suspend fun getAll(): List<TransactionEntity> = items.values.toList()
        override suspend fun getById(id: Long): TransactionEntity? = items[id]
        override suspend fun getByBatchId(batchId: String): List<TransactionEntity> = emptyList()
        override fun observeCountByBatchId(batchId: String): Flow<Int> = flow.map { 0 }
        override suspend fun countByBatchId(batchId: String): Int = 0
        override suspend fun getAllExternalTxKeys(): List<String> = emptyList()
        override suspend fun countForAccount(accountId: Long): Int =
            items.values.count { it.accountId == accountId || it.targetAccountId == accountId }
        override suspend fun insert(entity: TransactionEntity): Long {
            val id = if (entity.id > 0L) entity.id else nextId++
            items[id] = entity.copy(id = id)
            flow.value = items.values.toList()
            return id
        }
        override suspend fun insertIgnore(entity: TransactionEntity): Long = insert(entity)
        override suspend fun insertAll(entities: List<TransactionEntity>) { entities.forEach { insert(it) } }
        override suspend fun update(entity: TransactionEntity) { items[entity.id] = entity }
        override suspend fun deleteById(id: Long) { items.remove(id) }
        override suspend fun deleteByBatchId(batchId: String) {}
        override suspend fun deleteAll() { items.clear() }
    }

    private class FakeVoucherDao : VoucherDao {
        private val items = LinkedHashMap<Long, VoucherEntity>()
        private var nextId = 1L
        private val flow = MutableStateFlow<List<VoucherEntity>>(emptyList())

        override fun observeAll(): Flow<List<VoucherEntity>> = flow
        override suspend fun getAll(): List<VoucherEntity> = items.values.toList()
        override suspend fun getById(id: Long): VoucherEntity? = items[id]
        override suspend fun countForAccount(accountId: Long): Int =
            items.values.count { it.voucherAccountId == accountId || it.sourceAccountId == accountId }
        override suspend fun insert(entity: VoucherEntity): Long {
            val id = if (entity.id > 0L) entity.id else nextId++
            items[id] = entity.copy(id = id)
            flow.value = items.values.toList()
            return id
        }
        override suspend fun insertAll(entities: List<VoucherEntity>) { entities.forEach { insert(it) } }
        override suspend fun update(entity: VoucherEntity) {
            items[entity.id] = entity
            flow.value = items.values.toList()
        }
        override suspend fun deleteById(id: Long) {
            items.remove(id)
            flow.value = items.values.toList()
        }
        override suspend fun deleteAll() {
            items.clear()
            flow.value = emptyList()
        }
    }

    private data class Harness(
        val accounts: FakeAccountDao,
        val transactions: FakeTransactionDao,
        val vouchers: FakeVoucherDao,
        val coordinator: VoucherCoordinator
    )

    private fun createHarness(wechatCents: Long = 100_000L): Harness {
        val accDao = FakeAccountDao(
            listOf(
                AccountEntity(1L, "微信钱包", AccountType.EWALLET.name, wechatCents, 0L, "wallet", 0xFF18A058L),
                AccountEntity(2L, "支付宝", AccountType.EWALLET.name, 50_000L, 0L, "smartphone", 0xFF0D84FFL)
            )
        )
        val txDao = FakeTransactionDao()
        val vDao = FakeVoucherDao()
        return Harness(
            accounts = accDao,
            transactions = txDao,
            vouchers = vDao,
            coordinator = VoucherCoordinator(accDao, txDao, vDao) { it() }
        )
    }

    @Test
    fun purchaseAndRedeemMultiUseCardSplitsCentsWithZeroDrift() = runTest {
        val h = createHarness(wechatCents = 100_000L)
        // Buy a 3-use ¥100.00 voucher from WeChat
        val vId = h.coordinator.createVoucher(
            title = "咖啡3次卡",
            totalPaidCents = 10_000L,
            totalCount = 3,
            sourceAccountId = 1L,
            deductSourceAccount = true,
            categoryId = 3L,
            purchasedAt = 1_700_000_000_000L,
            expiresAt = 1_702_592_000_000L,
            note = "美团"
        )
        val voucher = h.vouchers.getById(vId)!!
        val prepaidId = voucher.voucherAccountId

        // Purchase created a TRANSFER, NOT an expense; WeChat -100, Prepaid +100
        assertEquals(90_000L, h.accounts.getById(1L)!!.balanceCents)
        assertEquals(10_000L, h.accounts.getById(prepaidId)!!.balanceCents)
        assertEquals(TransactionType.TRANSFER.name, h.transactions.getAll().single().type)

        // Redeem 3 times: 33.33 + 33.33 + 33.34 = 100.00
        h.coordinator.redeemVoucher(vId, 3_333L, 3L, 1_700_100_000_000L)
        h.coordinator.redeemVoucher(vId, 3_333L, 3L, 1_700_200_000_000L)
        assertEquals(VoucherStatus.ACTIVE.name, h.vouchers.getById(vId)!!.status)
        assertEquals(3_334L, h.vouchers.getById(vId)!!.remainingCents)

        // Partially used active voucher cannot be deleted directly
        assertEquals(
            VoucherCoordinator.DeleteVoucherResult.BLOCKED_PARTIALLY_USED,
            h.coordinator.deleteVoucher(vId)
        )

        h.coordinator.redeemVoucher(vId, 3_334L, 3L, 1_700_300_000_000L)
        val done = h.vouchers.getById(vId)!!
        assertEquals(VoucherStatus.USED_UP.name, done.status)
        assertEquals(0L, done.remainingCents)
        assertEquals(0L, h.accounts.getById(prepaidId)!!.balanceCents)
        assertEquals(
            10_000L,
            h.transactions.getAll().filter { it.type == TransactionType.EXPENSE.name }.sumOf { it.amountCents }
        )
    }

    @Test
    fun refundWithOptionalFeeAndExpirationAndUnusedUndoMaintainExactBalances() = runTest {
        val h = createHarness(wechatCents = 100_000L)

        // 1. Full refund -> zero expense, balances restored to original
        val vFull = h.coordinator.createVoucher(
            title = "火锅代金券",
            totalPaidCents = 8_800L,
            totalCount = 1,
            sourceAccountId = 1L,
            deductSourceAccount = true,
            categoryId = 1L,
            purchasedAt = 1_700_000_000_000L,
            expiresAt = null,
            note = ""
        )
        val prepaidId = h.vouchers.getById(vFull)!!.voucherAccountId
        assertEquals(91_200L, h.accounts.getById(1L)!!.balanceCents)

        h.coordinator.refundVoucher(vFull, 8_800L, 1L, 9L, 1_700_050_000_000L)
        assertEquals(100_000L, h.accounts.getById(1L)!!.balanceCents)
        assertEquals(0L, h.accounts.getById(prepaidId)!!.balanceCents)
        assertEquals(0, h.transactions.getAll().count { it.type == TransactionType.EXPENSE.name })
        assertEquals(VoucherStatus.REFUNDED.name, h.vouchers.getById(vFull)!!.status)

        // 2. Partial refund with ¥2.00 handling fee -> transfer ¥37.90 back + expense ¥2.00 fee, prepaid hits 0
        val vFee = h.coordinator.createVoucher(
            title = "网吧通宵券",
            totalPaidCents = 3_990L,
            totalCount = 1,
            sourceAccountId = 1L,
            deductSourceAccount = true,
            categoryId = 5L,
            purchasedAt = 1_700_100_000_000L,
            expiresAt = null,
            note = ""
        )
        h.coordinator.refundVoucher(vFee, 3_790L, 1L, 9L, 1_700_120_000_000L)
        assertEquals(99_800L, h.accounts.getById(1L)!!.balanceCents)
        assertEquals(0L, h.accounts.getById(prepaidId)!!.balanceCents)
        val feeTx = h.transactions.getAll().single { it.type == TransactionType.EXPENSE.name }
        assertEquals(200L, feeTx.amountCents)

        // 3. Expiration writes off remaining cents to expense and zeros prepaid
        val vExp = h.coordinator.createVoucher(
            title = "过期电影券",
            totalPaidCents = 3_500L,
            totalCount = 1,
            sourceAccountId = 1L,
            deductSourceAccount = false, // pre-existing voucher without deducting WeChat
            categoryId = 5L,
            purchasedAt = 1_700_200_000_000L,
            expiresAt = 1_700_300_000_000L,
            note = ""
        )
        assertEquals(99_800L, h.accounts.getById(1L)!!.balanceCents) // WeChat untouched!
        assertEquals(3_500L, h.accounts.getById(prepaidId)!!.balanceCents)
        h.coordinator.expireVoucher(vExp, 9L, 1_700_400_000_000L)
        assertEquals(0L, h.accounts.getById(prepaidId)!!.balanceCents)
        assertEquals(VoucherStatus.EXPIRED_LOST.name, h.vouchers.getById(vExp)!!.status)

        // 4. Undo unused purchase cleanly reverses transfer and deletes voucher
        val vUndo = h.coordinator.createVoucher(
            title = "误录测试券",
            totalPaidCents = 5_000L,
            totalCount = 1,
            sourceAccountId = 1L,
            deductSourceAccount = true,
            categoryId = 1L,
            purchasedAt = 1_700_500_000_000L,
            expiresAt = null,
            note = ""
        )
        val txId = h.vouchers.getById(vUndo)!!.purchaseTxId
        assertNotNull(txId)
        assertEquals(94_800L, h.accounts.getById(1L)!!.balanceCents)
        assertEquals(5_000L, h.accounts.getById(prepaidId)!!.balanceCents)

        assertEquals(
            VoucherCoordinator.DeleteVoucherResult.UNDONE_PURCHASE,
            h.coordinator.deleteVoucher(vUndo)
        )
        assertNull(h.vouchers.getById(vUndo))
        assertNull(h.transactions.getById(txId!!))
        assertEquals(99_800L, h.accounts.getById(1L)!!.balanceCents)
        assertEquals(0L, h.accounts.getById(prepaidId)!!.balanceCents)
    }
}
