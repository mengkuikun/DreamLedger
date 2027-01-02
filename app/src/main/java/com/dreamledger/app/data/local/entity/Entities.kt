package com.dreamledger.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val type: String,
    val balanceCents: Long,
    val creditLimitCents: Long = 0L,
    val iconKey: String,
    val accentColorArgb: Long,
    val sortOrder: Int = 0,
    val includeInNetWorth: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
) {
    fun toModel(): AccountModel = AccountModel(
        id = id,
        name = name,
        type = runCatching { AccountType.valueOf(type) }.getOrDefault(AccountType.EWALLET),
        balanceCents = balanceCents,
        creditLimitCents = creditLimitCents,
        iconKey = iconKey,
        accentColorArgb = accentColorArgb,
        sortOrder = sortOrder,
        includeInNetWorth = includeInNetWorth,
        createdAt = createdAt
    )
}

@Entity(
    tableName = "categories",
    indices = [Index(value = ["type", "sortOrder"])]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val type: String,
    val iconKey: String,
    val colorArgb: Long,
    val sortOrder: Int = 0,
    val isSystem: Boolean = true
) {
    fun toModel(): CategoryModel = CategoryModel(
        id = id,
        name = name,
        type = runCatching { TransactionType.valueOf(type) }.getOrDefault(TransactionType.EXPENSE),
        iconKey = iconKey,
        colorArgb = colorArgb,
        sortOrder = sortOrder,
        isSystem = isSystem
    )
}

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["targetAccountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["occurredAt"]),
        Index(value = ["accountId"]),
        Index(value = ["targetAccountId"]),
        Index(value = ["categoryId"]),
        Index(value = ["type", "occurredAt"]),
        Index(value = ["importBatchId"]),
        Index(value = ["externalTxKey"], unique = true)
    ]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val amountCents: Long,
    val categoryId: Long?,
    val accountId: Long,
    val targetAccountId: Long? = null,
    val note: String = "",
    val occurredAt: Long,
    val createdAt: Long = System.currentTimeMillis(),
    val importBatchId: String? = null,
    val externalTxKey: String? = null
)

@Entity(
    tableName = "import_batches",
    indices = [Index(value = ["importedAt"])]
)
data class ImportBatchEntity(
    @PrimaryKey val batchId: String,
    val platform: String,
    val fileName: String,
    val importedCount: Int,
    val expenseCents: Long,
    val incomeCents: Long,
    val importedAt: Long,
    val affectsBalance: Boolean = true
)

@Entity(tableName = "merchant_rules")
data class MerchantRuleEntity(
    @PrimaryKey val merchantKey: String,
    val type: String,
    val categoryId: Long,
    val accountId: Long? = null,
    val updatedAt: Long
)

@Entity(
    tableName = "vouchers",
    indices = [
        Index(value = ["status", "expiresAt"]),
        Index(value = ["voucherAccountId"])
    ]
)
data class VoucherEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val totalPaidCents: Long,
    val remainingCents: Long,
    val totalCount: Int = 1,
    val usedCount: Int = 0,
    val sourceAccountId: Long? = null,
    val voucherAccountId: Long,
    val categoryId: Long? = null,
    val purchasedAt: Long,
    val expiresAt: Long? = null,
    val status: String = "ACTIVE",
    val purchaseTxId: Long? = null,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

