package com.dreamledger.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Test

class BackupSerializerTest {

    @Test
    fun roundTripsBackupPayloadLosslessly() {
        val original = BackupPayload(
            exportedAt = 1766500000000L,
            accounts = listOf(
                BackupAccount(
                    id = 1L,
                    name = "微信钱包",
                    type = "EWALLET",
                    balanceCents = 12345L,
                    iconKey = "wallet",
                    accentColorArgb = 0xFF18A058L
                )
            ),
            categories = listOf(
                BackupCategory(
                    id = 10L,
                    name = "餐饮",
                    type = "EXPENSE",
                    iconKey = "utensils",
                    colorArgb = 0xFFFF6B4AL
                )
            ),
            transactions = listOf(
                BackupTransaction(
                    id = 100L,
                    type = "EXPENSE",
                    amountCents = 3650L,
                    categoryId = 10L,
                    accountId = 1L,
                    note = "手冲咖啡",
                    occurredAt = 1766490000000L
                )
            )
        )

        val encoded = BackupSerializer.encode(original)
        val decoded = BackupSerializer.decode(encoded)

        assertEquals(original, decoded)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFutureUnsupportedSchemaVersion() {
        val futureJson = """{"schemaVersion":99,"exportedAt":0,"accounts":[],"categories":[],"transactions":[]}"""
        BackupSerializer.decode(futureJson)
    }
}
