package com.dreamledger.app.data.local

import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoSeederRollbackTest {

    @Test
    fun defaultAccountsStartCleanAtZeroBalance() {
        val accounts = DatabaseSeeder.defaultAccounts()
        assertEquals(5, accounts.size)
        assertTrue(accounts.all { it.balanceCents == 0L })
    }

    @Test
    fun loadingAndUndoingDemoBatchLeavesRealAccountBalancesWithZeroDrift() {
        val realInitialBalances = mutableMapOf(
            1L to 15234_56L, // WeChat
            2L to 8800_00L,  // Alipay
            3L to 50000_00L, // Bank
            4L to 320_00L,   // Cash
            5L to -1250_00L  // Credit
        )
        val workingBalances = realInitialBalances.toMutableMap()

        val demoBatch = listOf(
            TransactionEntity(
                type = TransactionType.INCOME.name,
                amountCents = 12800_00L,
                categoryId = 11L,
                accountId = 3L,
                note = "本月薪资入账",
                occurredAt = 1000L,
                importBatchId = DatabaseSeeder.DEMO_BATCH_ID
            ),
            TransactionEntity(
                type = TransactionType.TRANSFER.name,
                amountCents = 2000_00L,
                categoryId = null,
                accountId = 3L,
                targetAccountId = 1L,
                note = "充入微信零钱备用",
                occurredAt = 1001L,
                importBatchId = DatabaseSeeder.DEMO_BATCH_ID
            ),
            TransactionEntity(
                type = TransactionType.TRANSFER.name,
                amountCents = 500_00L,
                categoryId = null,
                accountId = 3L,
                targetAccountId = 4L,
                note = "ATM 取现备用零钱",
                occurredAt = 1002L,
                importBatchId = DatabaseSeeder.DEMO_BATCH_ID
            ),
            TransactionEntity(
                type = TransactionType.EXPENSE.name,
                amountCents = 36_50L,
                categoryId = 1L,
                accountId = 1L,
                note = "精品手冲与贝果早餐",
                occurredAt = 1003L,
                importBatchId = DatabaseSeeder.DEMO_BATCH_ID
            ),
            TransactionEntity(
                type = TransactionType.EXPENSE.name,
                amountCents = 299_00L,
                categoryId = 3L,
                accountId = 5L,
                note = "秋季极简纯棉卫衣",
                occurredAt = 1004L,
                importBatchId = DatabaseSeeder.DEMO_BATCH_ID
            )
        )

        // Apply demo batch deltas on top of real balances
        computeBatchBalanceDeltas(demoBatch, reverse = false).forEach { (accId, delta) ->
            workingBalances[accId] = (workingBalances[accId] ?: 0L) + delta
        }

        // Verify demo batch actually changed balances while loaded
        assertEquals(15234_56L + 2000_00L - 36_50L, workingBalances[1L])
        assertEquals(50000_00L + 12800_00L - 2000_00L - 500_00L, workingBalances[3L])
        assertEquals(-1250_00L - 299_00L, workingBalances[5L])

        // Undo demo batch: exact inverse deltas
        computeBatchBalanceDeltas(demoBatch, reverse = true).forEach { (accId, delta) ->
            workingBalances[accId] = (workingBalances[accId] ?: 0L) + delta
        }

        // Every single real account returns to its exact cent-for-cent original balance
        assertEquals(realInitialBalances, workingBalances)
    }
}
