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

        // Safety snapshot rollback should not require extra empty confirmation
        val rollbackPreview = BackupValidator.inspectForRestore(
            rawJson = BackupSerializer.encode(zeroTxPayload),
            sourceLabel = "snapshot",
            currentSummary = currentNonEmpty,
            isSafetySnapshot = true
        )
        assertFalse(rollbackPreview.requiresEmptyLedgerConfirm)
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
}
