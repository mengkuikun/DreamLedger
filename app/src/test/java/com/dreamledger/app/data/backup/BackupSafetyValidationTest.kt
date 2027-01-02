package com.dreamledger.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

class BackupSafetyValidationTest {

    private val currentNonEmpty = LedgerSummarySnapshot(
        accountCount = 5,
        categoryCount = 16,
        transactionCount = 42,
        latestOccurredAt = 1_766_000_000_000L
    )

    private fun sampleAccount(id: Long = 1L) = BackupAccount(
        id = id,
        name = "微信钱包",
        type = "EWALLET",
        balanceCents = 100_000L,
        iconKey = "wallet",
        accentColorArgb = 0xFF10B981L
    )

    private fun sampleCategory(id: Long = 1L) = BackupCategory(
        id = id,
        name = "餐饮",
        type = "EXPENSE",
        iconKey = "utensils",
        colorArgb = 0xFFFF6B6BL
    )

    @Test
    fun blocksEmptyAccountsOrEmptyCategoriesBackup() {
        val emptyPayload = BackupPayload(
            schemaVersion = 2,
            exportedAt = 1_766_000_000_000L,
            accounts = emptyList(),
            categories = emptyList(),
            transactions = emptyList()
        )
        val preview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(emptyPayload),
            sourceLabel = "empty.json",
            currentSummary = currentNonEmpty
        )
        assertFalse(preview.canProceed)
        assertNotNull(preview.blockingReason)
    }

    @Test
    fun flagsValidZeroTransactionBackupForExplicitConfirmationWhenCurrentHasData() {
        val zeroTxPayload = BackupPayload(
            schemaVersion = 2,
            exportedAt = 1_766_000_000_000L,
            accounts = listOf(sampleAccount(1L)),
            categories = listOf(sampleCategory(1L)),
            transactions = emptyList()
        )
        val preview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(zeroTxPayload),
            sourceLabel = "blank.json",
            currentSummary = currentNonEmpty
        )
        assertTrue(preview.canProceed)
        assertNull(preview.blockingReason)
        assertTrue(preview.requiresEmptyLedgerConfirm)

        // Even a 0-transaction safety snapshot must require explicit confirmation when overwriting a non-empty ledger
        val rollbackPreview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(zeroTxPayload),
            sourceLabel = "snapshot",
            currentSummary = currentNonEmpty,
            isSafetySnapshot = true
        )
        assertTrue(rollbackPreview.requiresEmptyLedgerConfirm)

        val emptyCurrent = LedgerSummarySnapshot(
            accountCount = 5,
            categoryCount = 16,
            transactionCount = 0,
            latestOccurredAt = null,
            nonZeroAccountCount = 0,
            importBatchCount = 0
        )
        assertFalse(BackupValidator.shouldCreateSafetySnapshot(emptyCurrent))
        assertTrue(BackupValidator.shouldCreateSafetySnapshot(currentNonEmpty))
    }

    @Test
    fun countsSkippedOrphanTransactionsAndBlocksWhenAllTransactionsInvalid() {
        val partialOrphan = BackupPayload(
            schemaVersion = 1,
            exportedAt = 1_766_000_000_000L,
            accounts = listOf(sampleAccount(1L)),
            categories = listOf(sampleCategory(1L)),
            transactions = listOf(
                BackupTransaction(id = 1L, type = "EXPENSE", amountCents = 2500L, categoryId = 1L, accountId = 1L, occurredAt = 1_766_000_000_000L),
                BackupTransaction(id = 2L, type = "EXPENSE", amountCents = 5000L, categoryId = 1L, accountId = 999L, occurredAt = 1_766_000_000_000L)
            )
        )
        val preview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(partialOrphan),
            sourceLabel = "v1.json",
            currentSummary = currentNonEmpty
        )
        assertTrue(preview.canProceed)
        assertEquals(1, preview.schemaVersion)
        assertEquals(1, preview.backupSummary.transactionCount)
        assertEquals(1, preview.skippedTransactionCount)

        val allBroken = partialOrphan.copy(
            transactions = listOf(
                BackupTransaction(id = 2L, type = "EXPENSE", amountCents = 5000L, categoryId = 1L, accountId = 999L, occurredAt = 1_766_000_000_000L)
            )
        )
        val blocked = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(allBroken),
            sourceLabel = "broken.json",
            currentSummary = currentNonEmpty
        )
        assertFalse(blocked.canProceed)
        assertNotNull(blocked.blockingReason)
    }

    @Test
    fun atomicSafetySnapshotWritesValidJsonAndThrowsOnFailureToAbortRestore() {
        val tempDir = Files.createTempDirectory("dreamledger_snapshot_test").toFile()
        try {
            val payload = BackupPayload(
                schemaVersion = 2,
                exportedAt = 1_766_000_000_000L,
                accounts = listOf(sampleAccount(1L)),
                categories = listOf(sampleCategory(1L)),
                transactions = listOf(
                    BackupTransaction(id = 1L, type = "EXPENSE", amountCents = 1200L, categoryId = 1L, accountId = 1L, occurredAt = 1_766_000_000_000L)
                )
            )
            val validJson = BackupSerializer.encode(payload)
            val snapshotFile = File(tempDir, "backups/pre_restore_safety.json")

            BackupValidator.writeSnapshotAtomicallyOrThrow(snapshotFile, validJson)
            assertTrue(snapshotFile.isFile)
            assertEquals(1, BackupSerializer.decode(snapshotFile.readText(Charsets.UTF_8)).transactions.size)

            // Invalid JSON content must fail verification and throw IOException
            var threw = false
            try {
                BackupValidator.writeSnapshotAtomicallyOrThrow(snapshotFile, "{not valid json")
            } catch (_: IOException) {
                threw = true
            }
            assertTrue("Expected IOException when snapshot content fails validation", threw)
            // Original valid safety snapshot must remain intact!
            assertEquals(1, BackupSerializer.decode(snapshotFile.readText(Charsets.UTF_8)).transactions.size)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun blocksDuplicateTransactionIdsToPreventSilentSqliteOverwrite() {
        val duplicateTxPayload = BackupPayload(
            schemaVersion = 2,
            exportedAt = 1_766_000_000_000L,
            accounts = listOf(sampleAccount(1L)),
            categories = listOf(sampleCategory(1L)),
            transactions = listOf(
                BackupTransaction(id = 7L, type = "EXPENSE", amountCents = 500L, categoryId = 1L, accountId = 1L, occurredAt = 1_766_000_000_000L),
                BackupTransaction(id = 7L, type = "EXPENSE", amountCents = 900L, categoryId = 1L, accountId = 1L, occurredAt = 1_766_000_010_000L)
            )
        )
        val preview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(duplicateTxPayload),
            sourceLabel = "dup_id.json",
            currentSummary = currentNonEmpty
        )
        assertFalse(preview.canProceed)
        assertNotNull(preview.blockingReason)
        assertTrue(preview.blockingReason!!.contains("#7"))
    }

    @Test
    fun blocksInvalidTransfersAndUnknownTransactionTypesWhileAllowingValidTransfers() {
        val acc1 = sampleAccount(1L)
        val acc2 = sampleAccount(2L).copy(name = "支付宝")

        // Missing targetAccountId
        val missingTarget = BackupPayload(
            schemaVersion = 2,
            exportedAt = 1_766_000_000_000L,
            accounts = listOf(acc1, acc2),
            categories = listOf(sampleCategory(1L)),
            transactions = listOf(
                BackupTransaction(id = 10L, type = "TRANSFER", amountCents = 10_000L, accountId = 1L, targetAccountId = null, occurredAt = 1_766_000_000_000L)
            )
        )
        val missingTargetPreview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(missingTarget),
            sourceLabel = "bad_transfer_null.json",
            currentSummary = currentNonEmpty
        )
        assertFalse(missingTargetPreview.canProceed)
        assertNotNull(missingTargetPreview.blockingReason)

        // Same source and target accountId
        val selfTransfer = missingTarget.copy(
            transactions = listOf(
                BackupTransaction(id = 11L, type = "TRANSFER", amountCents = 10_000L, accountId = 1L, targetAccountId = 1L, occurredAt = 1_766_000_000_000L)
            )
        )
        val selfTransferPreview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(selfTransfer),
            sourceLabel = "bad_transfer_self.json",
            currentSummary = currentNonEmpty
        )
        assertFalse(selfTransferPreview.canProceed)
        assertNotNull(selfTransferPreview.blockingReason)

        // Unknown transaction type
        val unknownType = missingTarget.copy(
            transactions = listOf(
                BackupTransaction(id = 12L, type = "BOGUS", amountCents = 1000L, accountId = 1L, occurredAt = 1_766_000_000_000L)
            )
        )
        val unknownTypePreview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(unknownType),
            sourceLabel = "bad_type.json",
            currentSummary = currentNonEmpty
        )
        assertFalse(unknownTypePreview.canProceed)
        assertNotNull(unknownTypePreview.blockingReason)

        // Valid transfer passes cleanly
        val validTransfer = missingTarget.copy(
            transactions = listOf(
                BackupTransaction(id = 13L, type = "TRANSFER", amountCents = 10_000L, accountId = 1L, targetAccountId = 2L, occurredAt = 1_766_000_000_000L)
            )
        )
        val validPreview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(validTransfer),
            sourceLabel = "valid_transfer.json",
            currentSummary = currentNonEmpty
        )
        assertTrue(validPreview.canProceed)
        assertNull(validPreview.blockingReason)
        assertEquals(1, validPreview.backupSummary.transactionCount)
    }

    @Test
    fun hasDataToClearProtectsZeroTransactionNonZeroBalancesAndLeftoverBatches() {
        // C1: 0 transactions, single account with 8,000 yuan balance -> must protect
        val c1Payload = BackupPayload(
            schemaVersion = 2,
            exportedAt = 1_766_000_000_000L,
            accounts = listOf(sampleAccount(1L).copy(balanceCents = 800_000L)),
            categories = listOf(sampleCategory(1L)),
            transactions = emptyList()
        )
        val c1Preview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(c1Payload),
            sourceLabel = "c1.json",
            currentSummary = currentNonEmpty,
            isSafetySnapshot = true
        )
        assertEquals(0, c1Preview.backupSummary.transactionCount)
        assertEquals(1, c1Preview.backupSummary.nonZeroAccountCount)
        assertTrue(c1Preview.backupSummary.hasDataToClear)

        // C2: 0 transactions, +8,000 and -8,000 (net worth 0, including liability / non-net-worth) -> must protect both
        val c2Payload = c1Payload.copy(
            accounts = listOf(
                sampleAccount(1L).copy(balanceCents = 800_000L, includeInNetWorth = true),
                sampleAccount(2L).copy(name = "信用账户", type = "CREDIT", balanceCents = -800_000L, includeInNetWorth = false)
            )
        )
        val c2Preview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(c2Payload),
            sourceLabel = "c2.json",
            currentSummary = currentNonEmpty,
            isSafetySnapshot = true
        )
        assertEquals(2, c2Preview.backupSummary.nonZeroAccountCount)
        assertTrue(c2Preview.backupSummary.hasDataToClear)

        // C3: 0 transactions, all zero balances, no import batches -> truly empty, preserve existing snapshot
        val c3Summary = LedgerSummarySnapshot(
            accountCount = 5,
            categoryCount = 16,
            transactionCount = 0,
            latestOccurredAt = null,
            nonZeroAccountCount = 0,
            importBatchCount = 0
        )
        assertFalse(c3Summary.hasDataToClear)

        // Leftover import batch alone also triggers snapshot protection
        val batchOnlySummary = c3Summary.copy(importBatchCount = 1)
        assertTrue(batchOnlySummary.hasDataToClear)
    }

    @Test
    fun atomicSnapshotOverwritesExistingValidFileCleanly() {
        val tempDir = Files.createTempDirectory("dreamledger_snapshot_replace").toFile()
        try {
            val snapshotFile = File(tempDir, "backups/pre_restore_safety.json")
            val firstPayload = BackupPayload(
                schemaVersion = 2,
                exportedAt = 1_766_000_000_000L,
                accounts = listOf(sampleAccount(1L).copy(balanceCents = 500_000L)),
                categories = listOf(sampleCategory(1L)),
                transactions = emptyList()
            )
            val secondPayload = firstPayload.copy(
                exportedAt = 1_766_000_999_000L,
                accounts = listOf(sampleAccount(1L).copy(balanceCents = 800_000L))
            )

            BackupValidator.writeSnapshotAtomicallyOrThrow(snapshotFile, BackupSerializer.encode(firstPayload))
            assertEquals(500_000L, BackupSerializer.decode(snapshotFile.readText()).accounts.single().balanceCents)

            BackupValidator.writeSnapshotAtomicallyOrThrow(snapshotFile, BackupSerializer.encode(secondPayload))
            assertEquals(800_000L, BackupSerializer.decode(snapshotFile.readText()).accounts.single().balanceCents)
            assertFalse("Temp sibling file should not linger", File(snapshotFile.parentFile, "${snapshotFile.name}.tmp").exists())
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun validatesSchemaV3VouchersAndProtectsVoucherOnlyLedger() {
        val v3Payload = BackupPayload(
            schemaVersion = 3,
            exportedAt = 1_766_000_000_000L,
            accounts = listOf(
                sampleAccount(1L),
                sampleAccount(2L).copy(name = "团购卡券", type = "PREPAID", balanceCents = 8_800L)
            ),
            categories = listOf(sampleCategory(1L)),
            transactions = emptyList(),
            vouchers = listOf(
                BackupVoucher(
                    id = 1L,
                    title = "火锅代金券",
                    totalPaidCents = 8_800L,
                    remainingCents = 8_800L,
                    totalCount = 1,
                    usedCount = 0,
                    sourceAccountId = 1L,
                    voucherAccountId = 2L,
                    categoryId = 1L,
                    purchasedAt = 1_766_000_000_000L,
                    status = "ACTIVE"
                ),
                // Orphan voucher pointing to non-existent account must be safely dropped
                BackupVoucher(
                    id = 2L,
                    title = "异常孤立券",
                    totalPaidCents = 1_000L,
                    remainingCents = 1_000L,
                    voucherAccountId = 999L,
                    purchasedAt = 1_766_000_000_000L
                )
            )
        )
        val encoded = BackupSerializer.encode(v3Payload)
        val validated = BackupValidator.validateAndNormalize(BackupSerializer.decode(encoded))
        assertEquals(1, validated.vouchers.size)
        assertEquals("火锅代金券", validated.vouchers.single().title)
        assertEquals(8_800L, validated.vouchers.single().remainingCents)

        val voucherOnlySummary = LedgerSummarySnapshot(
            accountCount = 2,
            categoryCount = 1,
            transactionCount = 0,
            latestOccurredAt = null,
            nonZeroAccountCount = 0,
            importBatchCount = 0,
            voucherCount = 1
        )
        assertTrue(voucherOnlySummary.hasDataToClear)
        assertTrue(BackupValidator.shouldCreateSafetySnapshot(voucherOnlySummary))
    }
}

