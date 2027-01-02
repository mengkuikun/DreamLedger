package com.dreamledger.app.data.repository

import androidx.room.withTransaction
import com.dreamledger.app.data.local.DreamDatabase
import com.dreamledger.app.data.local.dao.AccountDao
import com.dreamledger.app.data.local.dao.TransactionDao
import com.dreamledger.app.data.local.dao.VoucherDao
import com.dreamledger.app.data.local.entity.AccountEntity
import com.dreamledger.app.data.local.entity.TransactionEntity
import com.dreamledger.app.data.local.entity.VoucherEntity
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.VoucherModel
import com.dreamledger.app.domain.model.VoucherStatus
import com.dreamledger.app.domain.model.VoucherSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure-Kotlin single-transaction coordinator for group-buy vouchers & multi-use punch cards.
 * Keeps real cash accounts, the prepaid voucher account, and voucher cards strictly balanced
 * down to the exact integer cent across purchase, redemption, refund (with optional fee),
 * expiration loss, and unused rollback deletion.
 */
class VoucherCoordinator(
    private val accountDao: AccountDao,
    private val transactionDao: TransactionDao,
    private val voucherDao: VoucherDao,
    private val runInTransaction: suspend (suspend () -> Unit) -> Unit
) {

    suspend fun ensureVoucherAccountId(): Long {
        val all = accountDao.getAll()
        val existing = all.firstOrNull {
            it.type == AccountType.PREPAID.name && it.name == DEFAULT_VOUCHER_ACCOUNT_NAME
        } ?: all.firstOrNull { it.type == AccountType.PREPAID.name }
        if (existing != null) return existing.id

        val maxSort = all.maxOfOrNull { it.sortOrder } ?: -1
        return accountDao.insert(
            AccountEntity(
                name = DEFAULT_VOUCHER_ACCOUNT_NAME,
                type = AccountType.PREPAID.name,
                balanceCents = 0L,
                iconKey = "ticket",
                accentColorArgb = 0xFFF59E0BL,
                sortOrder = maxSort + 1,
                includeInNetWorth = true
            )
        )
    }

    suspend fun createVoucher(
        title: String,
        totalPaidCents: Long,
        totalCount: Int,
        sourceAccountId: Long?,
        deductSourceAccount: Boolean,
        categoryId: Long?,
        purchasedAt: Long,
        expiresAt: Long?,
        note: String
    ): Long {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "请输入团购券名称" }
        require(totalPaidCents > 0L) { "实付金额必须大于 0" }
        require(totalCount in 1..999) { "总次数需在 1 到 999 之间" }

        var insertedId = 0L
        runInTransaction {
            val voucherAccountId = ensureVoucherAccountId()
            val cleanNote = note.trim()
            val purchaseTxId: Long? = if (deductSourceAccount) {
                require(sourceAccountId != null) { "请选择购买支付账户" }
                require(sourceAccountId != voucherAccountId) { "购买账户不能与团购卡券账户相同" }
                require(accountDao.getById(sourceAccountId) != null) { "所选支付账户不存在" }

                val txNote = if (cleanNote.isNotBlank()) "囤券：$cleanTitle · $cleanNote" else "囤券：$cleanTitle"
                val txId = transactionDao.insert(
                    TransactionEntity(
                        type = TransactionType.TRANSFER.name,
                        amountCents = totalPaidCents,
                        categoryId = null,
                        accountId = sourceAccountId,
                        targetAccountId = voucherAccountId,
                        note = txNote.take(80),
                        occurredAt = purchasedAt
                    )
                )
                accountDao.adjustBalance(sourceAccountId, -totalPaidCents)
                accountDao.adjustBalance(voucherAccountId, totalPaidCents)
                txId
            } else {
                // Register an already-paid voucher without double-deducting the source cash account
                accountDao.adjustBalance(voucherAccountId, totalPaidCents)
                null
            }

            insertedId = voucherDao.insert(
                VoucherEntity(
                    title = cleanTitle,
                    totalPaidCents = totalPaidCents,
                    remainingCents = totalPaidCents,
                    totalCount = totalCount,
                    usedCount = 0,
                    sourceAccountId = sourceAccountId?.takeIf { it != voucherAccountId },
                    voucherAccountId = voucherAccountId,
                    categoryId = categoryId,
                    purchasedAt = purchasedAt,
                    expiresAt = expiresAt,
                    status = VoucherStatus.ACTIVE.name,
                    purchaseTxId = purchaseTxId,
                    note = cleanNote
                )
            )
        }
        return insertedId
    }

    suspend fun redeemVoucher(
        voucherId: Long,
        amountCents: Long,
        categoryId: Long?,
        occurredAt: Long,
        note: String = ""
    ) {
        require(amountCents > 0L) { "核销金额必须大于 0" }
        runInTransaction {
            val voucher = voucherDao.getById(voucherId)
                ?: throw IllegalArgumentException("未找到该团购券")
            require(voucher.status == VoucherStatus.ACTIVE.name && voucher.remainingCents > 0L) {
                "该团购券已核销完或已结束"
            }
            require(amountCents <= voucher.remainingCents) {
                "核销金额不能超过剩余可用金额"
            }
            require(accountDao.getById(voucher.voucherAccountId) != null) {
                "关联的团购卡券账户不存在"
            }

            val nextUsed = voucher.usedCount + 1
            val nextRemaining = voucher.remainingCents - amountCents
            val nextTotalCount = if (nextRemaining > 0L && nextUsed >= voucher.totalCount) {
                nextUsed + 1
            } else {
                voucher.totalCount
            }
            val nextStatus = if (nextRemaining == 0L) {
                VoucherStatus.USED_UP.name
            } else {
                VoucherStatus.ACTIVE.name
            }

            val cleanNote = note.trim()
            val countSuffix = if (nextTotalCount > 1) "（第${nextUsed}次）" else ""
            val txNote = when {
                cleanNote.isNotBlank() -> "${voucher.title}$countSuffix · $cleanNote"
                voucher.note.isNotBlank() -> "${voucher.title}$countSuffix · ${voucher.note}"
                else -> "${voucher.title}$countSuffix"
            }.take(80)

            transactionDao.insert(
                TransactionEntity(
                    type = TransactionType.EXPENSE.name,
                    amountCents = amountCents,
                    categoryId = categoryId ?: voucher.categoryId,
                    accountId = voucher.voucherAccountId,
                    targetAccountId = null,
                    note = txNote,
                    occurredAt = occurredAt
                )
            )
            accountDao.adjustBalance(voucher.voucherAccountId, -amountCents)
            voucherDao.update(
                voucher.copy(
                    usedCount = nextUsed,
                    totalCount = nextTotalCount,
                    remainingCents = nextRemaining,
                    status = nextStatus
                )
            )
        }
    }

    suspend fun refundVoucher(
        voucherId: Long,
        refundAmountCents: Long,
        targetAccountId: Long,
        feeCategoryId: Long?,
        occurredAt: Long,
        note: String = ""
    ) {
        require(refundAmountCents >= 0L) { "退款金额不能为负数" }
        runInTransaction {
            val voucher = voucherDao.getById(voucherId)
                ?: throw IllegalArgumentException("未找到该团购券")
            require(voucher.status == VoucherStatus.ACTIVE.name && voucher.remainingCents > 0L) {
                "该团购券已无可退余额"
            }
            require(refundAmountCents <= voucher.remainingCents) {
                "退款金额不能超过团购券剩余金额"
            }
            require(accountDao.getById(voucher.voucherAccountId) != null) {
                "关联的团购卡券账户不存在"
            }

            val feeCents = voucher.remainingCents - refundAmountCents
            val cleanNote = note.trim()

            if (refundAmountCents > 0L) {
                require(targetAccountId != voucher.voucherAccountId) { "退回账户不能与团购卡券账户相同" }
                require(accountDao.getById(targetAccountId) != null) { "所选退回账户不存在" }
                val transferNote = if (cleanNote.isNotBlank()) {
                    "退券回款：${voucher.title} · $cleanNote"
                } else {
                    "退券回款：${voucher.title}"
                }.take(80)
                transactionDao.insert(
                    TransactionEntity(
                        type = TransactionType.TRANSFER.name,
                        amountCents = refundAmountCents,
                        categoryId = null,
                        accountId = voucher.voucherAccountId,
                        targetAccountId = targetAccountId,
                        note = transferNote,
                        occurredAt = occurredAt
                    )
                )
                accountDao.adjustBalance(voucher.voucherAccountId, -refundAmountCents)
                accountDao.adjustBalance(targetAccountId, refundAmountCents)
            }

            if (feeCents > 0L) {
                val feeNote = if (cleanNote.isNotBlank()) {
                    "退券手续费：${voucher.title} · $cleanNote"
                } else {
                    "退券手续费：${voucher.title}"
                }.take(80)
                transactionDao.insert(
                    TransactionEntity(
                        type = TransactionType.EXPENSE.name,
                        amountCents = feeCents,
                        categoryId = feeCategoryId ?: voucher.categoryId,
                        accountId = voucher.voucherAccountId,
                        targetAccountId = null,
                        note = feeNote,
                        occurredAt = occurredAt
                    )
                )
                accountDao.adjustBalance(voucher.voucherAccountId, -feeCents)
            }

            voucherDao.update(
                voucher.copy(
                    remainingCents = 0L,
                    status = VoucherStatus.REFUNDED.name
                )
            )
        }
    }

    suspend fun expireVoucher(
        voucherId: Long,
        lossCategoryId: Long?,
        occurredAt: Long,
        note: String = ""
    ) {
        runInTransaction {
            val voucher = voucherDao.getById(voucherId)
                ?: throw IllegalArgumentException("未找到该团购券")
            require(voucher.status == VoucherStatus.ACTIVE.name && voucher.remainingCents > 0L) {
                "该团购券已核销完或已结束"
            }
            require(accountDao.getById(voucher.voucherAccountId) != null) {
                "关联的团购卡券账户不存在"
            }

            val cleanNote = note.trim()
            val lossNote = if (cleanNote.isNotBlank()) {
                "团购券过期作废：${voucher.title} · $cleanNote"
            } else {
                "团购券过期作废：${voucher.title}"
            }.take(80)

            transactionDao.insert(
                TransactionEntity(
                    type = TransactionType.EXPENSE.name,
                    amountCents = voucher.remainingCents,
                    categoryId = lossCategoryId ?: voucher.categoryId,
                    accountId = voucher.voucherAccountId,
                    targetAccountId = null,
                    note = lossNote,
                    occurredAt = occurredAt
                )
            )
            accountDao.adjustBalance(voucher.voucherAccountId, -voucher.remainingCents)
            voucherDao.update(
                voucher.copy(
                    remainingCents = 0L,
                    status = VoucherStatus.EXPIRED_LOST.name
                )
            )
        }
    }

    /**
     * Deletes a voucher card safely:
     * - Unused active voucher (`usedCount == 0`): reverses its purchase transfer (if still present)
     *   or reverts the registered voucher balance cleanly.
     * - Archived voucher (`USED_UP`/`REFUNDED`/`EXPIRED_LOST`): removes only the card record,
     *   never mutating historical transactions or balances.
     * - Partially redeemed active voucher: blocked so remaining cents are never orphaned.
     */
    suspend fun deleteVoucher(voucherId: Long): DeleteVoucherResult {
        var result = DeleteVoucherResult.NOT_FOUND
        runInTransaction {
            val voucher = voucherDao.getById(voucherId) ?: return@runInTransaction
            val isUnusedActive = voucher.status == VoucherStatus.ACTIVE.name &&
                voucher.usedCount == 0 &&
                voucher.remainingCents == voucher.totalPaidCents

            when {
                isUnusedActive -> {
                    val txId = voucher.purchaseTxId
                    if (txId != null) {
                        val existingTx = transactionDao.getById(txId)
                        if (existingTx != null) {
                            transactionDao.deleteById(txId)
                            accountDao.adjustBalance(existingTx.accountId, existingTx.amountCents)
                            existingTx.targetAccountId?.let { targetId ->
                                accountDao.adjustBalance(targetId, -existingTx.amountCents)
                            }
                        }
                    } else if (accountDao.getById(voucher.voucherAccountId) != null) {
                        accountDao.adjustBalance(voucher.voucherAccountId, -voucher.remainingCents)
                    }
                    voucherDao.deleteById(voucherId)
                    result = DeleteVoucherResult.UNDONE_PURCHASE
                }
                voucher.status != VoucherStatus.ACTIVE.name -> {
                    voucherDao.deleteById(voucherId)
                    result = DeleteVoucherResult.REMOVED_ARCHIVED
                }
                else -> {
                    result = DeleteVoucherResult.BLOCKED_PARTIALLY_USED
                }
            }
        }
        return result
    }

    enum class DeleteVoucherResult {
        UNDONE_PURCHASE,
        REMOVED_ARCHIVED,
        BLOCKED_PARTIALLY_USED,
        NOT_FOUND
    }

    companion object {
        const val DEFAULT_VOUCHER_ACCOUNT_NAME = "团购卡券"
    }
}

@Singleton
class VoucherRepository @Inject constructor(
    private val database: DreamDatabase
) {
    private val coordinator = VoucherCoordinator(
        accountDao = database.accountDao(),
        transactionDao = database.transactionDao(),
        voucherDao = database.voucherDao(),
        runInTransaction = { block -> database.withTransaction { block() } }
    )

    fun observeVouchers(): Flow<List<VoucherModel>> = combine(
        database.voucherDao().observeAll(),
        database.accountDao().observeAll(),
        database.categoryDao().observeAll()
    ) { entities, accounts, categories ->
        val accountMap = accounts.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }
        entities.map { entity ->
            val voucherAcc = accountMap[entity.voucherAccountId]
            val sourceAcc = entity.sourceAccountId?.let { accountMap[it] }
            val cat = entity.categoryId?.let { categoryMap[it] }
            VoucherModel(
                id = entity.id,
                title = entity.title,
                totalPaidCents = entity.totalPaidCents,
                remainingCents = entity.remainingCents,
                totalCount = entity.totalCount,
                usedCount = entity.usedCount,
                sourceAccountId = entity.sourceAccountId,
                sourceAccountName = sourceAcc?.name,
                voucherAccountId = entity.voucherAccountId,
                voucherAccountName = voucherAcc?.name ?: VoucherCoordinator.DEFAULT_VOUCHER_ACCOUNT_NAME,
                categoryId = entity.categoryId,
                categoryName = cat?.name ?: "其他",
                categoryIconKey = cat?.iconKey ?: "ticket",
                categoryColorArgb = cat?.colorArgb ?: 0xFFF59E0BL,
                purchasedAt = entity.purchasedAt,
                expiresAt = entity.expiresAt,
                status = runCatching { VoucherStatus.valueOf(entity.status) }
                    .getOrDefault(VoucherStatus.ACTIVE),
                purchaseTxId = entity.purchaseTxId,
                note = entity.note
            )
        }
    }

    fun observeVoucherSummary(): Flow<VoucherSummary> =
        database.voucherDao().observeAll().combine(database.accountDao().observeAll()) { list, _ ->
            val active = list.filter { it.status == VoucherStatus.ACTIVE.name && it.remainingCents > 0L }
            val soonCutoff = System.currentTimeMillis() + 3L * 24L * 60L * 60L * 1000L
            VoucherSummary(
                activeCount = active.size,
                totalRemainingCents = active.sumOf { it.remainingCents },
                expiringSoonCount = active.count { it.expiresAt != null && it.expiresAt <= soonCutoff }
            )
        }

    suspend fun createVoucher(
        title: String,
        totalPaidCents: Long,
        totalCount: Int,
        sourceAccountId: Long?,
        deductSourceAccount: Boolean,
        categoryId: Long?,
        purchasedAt: Long,
        expiresAt: Long?,
        note: String
    ): Long = coordinator.createVoucher(
        title = title,
        totalPaidCents = totalPaidCents,
        totalCount = totalCount,
        sourceAccountId = sourceAccountId,
        deductSourceAccount = deductSourceAccount,
        categoryId = categoryId,
        purchasedAt = purchasedAt,
        expiresAt = expiresAt,
        note = note
    )

    suspend fun redeemVoucher(
        voucherId: Long,
        amountCents: Long,
        categoryId: Long?,
        occurredAt: Long,
        note: String = ""
    ) = coordinator.redeemVoucher(
        voucherId = voucherId,
        amountCents = amountCents,
        categoryId = categoryId,
        occurredAt = occurredAt,
        note = note
    )

    suspend fun refundVoucher(
        voucherId: Long,
        refundAmountCents: Long,
        targetAccountId: Long,
        feeCategoryId: Long?,
        occurredAt: Long,
        note: String = ""
    ) = coordinator.refundVoucher(
        voucherId = voucherId,
        refundAmountCents = refundAmountCents,
        targetAccountId = targetAccountId,
        feeCategoryId = feeCategoryId,
        occurredAt = occurredAt,
        note = note
    )

    suspend fun expireVoucher(
        voucherId: Long,
        lossCategoryId: Long?,
        occurredAt: Long,
        note: String = ""
    ) = coordinator.expireVoucher(
        voucherId = voucherId,
        lossCategoryId = lossCategoryId,
        occurredAt = occurredAt,
        note = note
    )

    suspend fun deleteVoucher(voucherId: Long): VoucherCoordinator.DeleteVoucherResult =
        coordinator.deleteVoucher(voucherId)
}
