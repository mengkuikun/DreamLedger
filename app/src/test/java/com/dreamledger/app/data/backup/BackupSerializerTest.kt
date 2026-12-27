package com.dreamledger.app.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSerializerTest {

    @Test
    fun roundTripsV2BackupPayloadLosslessly() {
        val original = BackupPayload(
            schemaVersion = BackupPayload.CURRENT_SCHEMA_VERSION,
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
                    occurredAt = 1766490000000L,
                    importBatchId = "batch_wx_01",
                    externalTxKey = "wechat:420000123456"
                )
            ),
            importBatches = listOf(
                BackupImportBatch(
                    batchId = "batch_wx_01",
                    platform = "WECHAT",
                    fileName = "微信支付账单.xlsx",
                    importedCount = 1,
                    expenseCents = 3650L,
                    incomeCents = 0L,
                    importedAt = 1766495000000L,
                    affectsBalance = false
                )
            ),
            merchantRules = listOf(
                BackupMerchantRule(
                    merchantKey = "EXPENSE|星巴克",
                    type = "EXPENSE",
                    categoryId = 10L,
                    accountId = 1L,
                    updatedAt = 1766496000000L
                )
            ),
            settings = BackupSettings(
                monthlyBudgetCents = 3000_00L,
                currencySymbol = "¥"
            )
        )

        val encoded = BackupSerializer.encode(original)
        val decoded = BackupSerializer.decode(encoded)

        assertEquals(original, decoded)
    }

    @Test
    fun decodesLegacyV1BackupPayloadWithSafeDefaults() {
        val legacyV1Json = """
            {
              "schemaVersion": 1,
              "exportedAt": 1766000000000,
              "accounts": [
                {
                  "id": 1,
                  "name": "支付宝",
                  "type": "EWALLET",
                  "balanceCents": 50000,
                  "iconKey": "smartphone",
                  "accentColorArgb": 4279076095
                }
              ],
              "categories": [
                {
                  "id": 2,
                  "name": "交通",
                  "type": "EXPENSE",
                  "iconKey": "car",
                  "colorArgb": 4281631487
                }
              ],
              "transactions": [
                {
                  "id": 9,
                  "type": "EXPENSE",
                  "amountCents": 600,
                  "categoryId": 2,
                  "accountId": 1,
                  "note": "地铁",
                  "occurredAt": 1765999000000
                }
              ]
            }
        """.trimIndent()

        val decoded = BackupSerializer.decode(legacyV1Json)
        assertEquals(1, decoded.schemaVersion)
        assertEquals(1, decoded.accounts.size)
        assertEquals(1, decoded.transactions.size)
        assertTrue(decoded.importBatches.isEmpty())
        assertTrue(decoded.merchantRules.isEmpty())
        assertNull(decoded.settings)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsFutureUnsupportedSchemaVersion() {
        val futureJson = """{"schemaVersion":99,"exportedAt":0,"accounts":[],"categories":[],"transactions":[]}"""
        BackupSerializer.decode(futureJson)
    }
}
