package com.dreamledger.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.dreamledger.app.data.local.dao.AccountDao
import com.dreamledger.app.data.local.dao.CategoryDao
import com.dreamledger.app.data.local.dao.ImportBatchDao
import com.dreamledger.app.data.local.dao.MerchantRuleDao
import com.dreamledger.app.data.local.dao.TransactionDao
import com.dreamledger.app.data.local.dao.VoucherDao
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.CategoryEntity
import com.dreamledger.app.data.local.entity.ImportBatchEntity
import com.dreamledger.app.data.local.entity.MerchantRuleEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.data.local.entity.VoucherEntity

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        ImportBatchEntity::class,
        MerchantRuleEntity::class,
        VoucherEntity::class
    ],
    version = 4,
    exportSchema = true
)
abstract class DreamDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun importBatchDao(): ImportBatchDao
    abstract fun merchantRuleDao(): MerchantRuleDao
    abstract fun voucherDao(): VoucherDao

    companion object {
        /**
         * Lossless v1 -> v2 migration preserving all user accounts, categories, and transactions.
         * Adds `importBatchId` & unique `externalTxKey` columns to `transactions`, plus
         * `import_batches` (batch undo) and `merchant_rules` (learned merchant categorization).
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `importBatchId` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `externalTxKey` TEXT DEFAULT NULL")
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_transactions_importBatchId` " +
                        "ON `transactions` (`importBatchId`)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_externalTxKey` " +
                        "ON `transactions` (`externalTxKey`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `import_batches` (
                        `batchId` TEXT NOT NULL,
                        `platform` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `importedCount` INTEGER NOT NULL,
                        `expenseCents` INTEGER NOT NULL,
                        `incomeCents` INTEGER NOT NULL,
                        `importedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`batchId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_import_batches_importedAt` " +
                        "ON `import_batches` (`importedAt`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `merchant_rules` (
                        `merchantKey` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `categoryId` INTEGER NOT NULL,
                        `accountId` INTEGER,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`merchantKey`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Lossless v2 -> v3 migration adding `affectsBalance` to `import_batches` (defaulting
         * existing v2 batches to 1/true so legacy batches still roll back balances on undo).
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `import_batches` ADD COLUMN `affectsBalance` INTEGER NOT NULL DEFAULT 1"
                )
            }
        }

        /**
         * Lossless v3 -> v4 migration adding the standalone `vouchers` table for group-buy
         * vouchers & multi-use punch cards while leaving all existing ledger tables untouched.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `vouchers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `totalPaidCents` INTEGER NOT NULL,
                        `remainingCents` INTEGER NOT NULL,
                        `totalCount` INTEGER NOT NULL,
                        `usedCount` INTEGER NOT NULL,
                        `sourceAccountId` INTEGER,
                        `voucherAccountId` INTEGER NOT NULL,
                        `categoryId` INTEGER,
                        `purchasedAt` INTEGER NOT NULL,
                        `expiresAt` INTEGER,
                        `status` TEXT NOT NULL,
                        `purchaseTxId` INTEGER,
                        `note` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_vouchers_status_expiresAt` " +
                        "ON `vouchers` (`status`, `expiresAt`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_vouchers_voucherAccountId` " +
                        "ON `vouchers` (`voucherAccountId`)"
                )
            }
        }
    }
}
