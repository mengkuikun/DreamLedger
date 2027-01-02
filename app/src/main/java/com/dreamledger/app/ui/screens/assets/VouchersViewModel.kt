package com.dreamledger.app.ui.screens.assets

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.data.repository.VoucherCoordinator
import com.dreamledger.app.data.repository.VoucherRepository
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.VoucherModel
import com.dreamledger.app.domain.model.VoucherStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class VouchersUiState(
    val activeVouchers: List<VoucherModel> = emptyList(),
    val archivedVouchers: List<VoucherModel> = emptyList(),
    val cashAccounts: List<AccountModel> = emptyList(),
    val expenseCategories: List<CategoryModel> = emptyList(),
    val totalActiveRemainingCents: Long = 0L,
    val expiringSoonCount: Int = 0,
    val currencySymbol: String = "¥",
    val privacyMaskEnabled: Boolean = false,
    val feedbackMessage: String? = null
)

@HiltViewModel
class VouchersViewModel @Inject constructor(
    private val voucherRepository: VoucherRepository,
    private val ledgerRepository: LedgerRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)

    val uiState: StateFlow<VouchersUiState> = combine(
        voucherRepository.observeVouchers(),
        ledgerRepository.observeAccounts(),
        ledgerRepository.observeCategories(),
        preferencesRepository.preferencesFlow,
        feedback
    ) { vouchers, accounts, categories, prefs, msg ->
        val active = vouchers.filter { it.status == VoucherStatus.ACTIVE }
        val archived = vouchers.filter { it.status != VoucherStatus.ACTIVE }
        val soonCutoff = System.currentTimeMillis() + 3L * 24L * 60L * 60L * 1000L
        VouchersUiState(
            activeVouchers = active,
            archivedVouchers = archived,
            cashAccounts = accounts.filter { it.type != AccountType.PREPAID },
            expenseCategories = categories.filter { it.type == TransactionType.EXPENSE },
            totalActiveRemainingCents = active.sumOf { it.remainingCents },
            expiringSoonCount = active.count { it.expiresAt != null && it.expiresAt <= soonCutoff },
            currencySymbol = prefs.currencySymbol,
            privacyMaskEnabled = prefs.privacyMaskEnabled,
            feedbackMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = VouchersUiState()
    )

    fun createVoucher(
        title: String,
        totalPaidCents: Long,
        totalCount: Int,
        sourceAccountId: Long?,
        deductSourceAccount: Boolean,
        categoryId: Long?,
        purchasedAt: Long,
        expiresAt: Long?,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                voucherRepository.createVoucher(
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
            }.onSuccess { id ->
                DreamLogger.i("Voucher", "Created voucher #$id (count=$totalCount, deductSource=$deductSourceAccount)")
                feedback.value = if (deductSourceAccount) {
                    "已囤入「${title.trim()}」并自动完成转账入卡"
                } else {
                    "已补登「${title.trim()}」（未重复扣减原支付账户）"
                }
                onSuccess()
            }.onFailure { err ->
                DreamLogger.e("Voucher", "Create voucher failed", err)
                feedback.value = err.message ?: "新增团购券失败"
            }
        }
    }

    fun redeemVoucher(
        voucher: VoucherModel,
        amountCents: Long,
        categoryId: Long?,
        occurredAt: Long,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            runCatching {
                voucherRepository.redeemVoucher(
                    voucherId = voucher.id,
                    amountCents = amountCents,
                    categoryId = categoryId,
                    occurredAt = occurredAt,
                    note = note
                )
            }.onSuccess {
                DreamLogger.i("Voucher", "Redeemed voucher #${voucher.id}")
                feedback.value = "已核销「${voucher.title}」并计入对应日期支出"
                onSuccess()
            }.onFailure { err ->
                DreamLogger.e("Voucher", "Redeem voucher failed", err)
                feedback.value = err.message ?: "核销失败"
            }
        }
    }

    fun refundVoucher(
        voucher: VoucherModel,
        refundAmountCents: Long,
        targetAccountId: Long,
        occurredAt: Long,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val otherCategoryId = uiState.value.expenseCategories.firstOrNull { it.name == "其他" }?.id
            ?: voucher.categoryId
        viewModelScope.launch {
            runCatching {
                voucherRepository.refundVoucher(
                    voucherId = voucher.id,
                    refundAmountCents = refundAmountCents,
                    targetAccountId = targetAccountId,
                    feeCategoryId = otherCategoryId,
                    occurredAt = occurredAt,
                    note = note
                )
            }.onSuccess {
                DreamLogger.i("Voucher", "Refunded voucher #${voucher.id}")
                feedback.value = if (refundAmountCents < voucher.remainingCents) {
                    "已退券回款，手续费差额已自动平账"
                } else {
                    "已退券并原路回款，未污染收支统计"
                }
                onSuccess()
            }.onFailure { err ->
                DreamLogger.e("Voucher", "Refund voucher failed", err)
                feedback.value = err.message ?: "退券失败"
            }
        }
    }

    fun expireVoucher(
        voucher: VoucherModel,
        occurredAt: Long,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val otherCategoryId = uiState.value.expenseCategories.firstOrNull { it.name == "其他" }?.id
            ?: voucher.categoryId
        viewModelScope.launch {
            runCatching {
                voucherRepository.expireVoucher(
                    voucherId = voucher.id,
                    lossCategoryId = otherCategoryId,
                    occurredAt = occurredAt,
                    note = note
                )
            }.onSuccess {
                DreamLogger.i("Voucher", "Expired voucher #${voucher.id}")
                feedback.value = "已将「${voucher.title}」剩余价值记为作废支出并平账"
                onSuccess()
            }.onFailure { err ->
                DreamLogger.e("Voucher", "Expire voucher failed", err)
                feedback.value = err.message ?: "作废处理失败"
            }
        }
    }

    fun deleteVoucher(voucher: VoucherModel) {
        viewModelScope.launch {
            runCatching {
                voucherRepository.deleteVoucher(voucher.id)
            }.onSuccess { result ->
                feedback.value = when (result) {
                    VoucherCoordinator.DeleteVoucherResult.UNDONE_PURCHASE ->
                        "已撤回「${voucher.title}」并还原对应账户余额"
                    VoucherCoordinator.DeleteVoucherResult.REMOVED_ARCHIVED ->
                        "已清理归档记录「${voucher.title}」（不影响历史账单）"
                    VoucherCoordinator.DeleteVoucherResult.BLOCKED_PARTIALLY_USED ->
                        "该券已部分核销，请对剩余金额选择「核销」「退券」或「作废」"
                    VoucherCoordinator.DeleteVoucherResult.NOT_FOUND ->
                        "该团购券不存在"
                }
            }.onFailure { err ->
                DreamLogger.e("Voucher", "Delete voucher failed", err)
                feedback.value = err.message ?: "删除团购券失败"
            }
        }
    }

    fun consumeFeedback() {
        feedback.value = null
    }
}
