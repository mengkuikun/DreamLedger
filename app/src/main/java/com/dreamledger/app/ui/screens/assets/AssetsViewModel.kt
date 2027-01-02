package com.dreamledger.app.ui.screens.assets

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.data.repository.VoucherRepository
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.AssetsOverview
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.VoucherSummary
import com.dreamledger.app.domain.model.WalletDeckOrientation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class AssetsUiState(
    val overview: AssetsOverview = AssetsOverview(
        netWorthCents = 0L,
        totalAssetsCents = 0L,
        totalLiabilitiesCents = 0L,
        accountCount = 0,
        groups = emptyList()
    ),
    val voucherSummary: VoucherSummary = VoucherSummary(),
    val currencySymbol: String = "¥",
    val privacyMaskEnabled: Boolean = false,
    val walletViewEnabled: Boolean = true,
    val walletDeckOrientation: WalletDeckOrientation = WalletDeckOrientation.VERTICAL,
    val expandedAccountId: Long? = null,
    val recentTransactions: List<TransactionRecord> = emptyList(),
    val feedbackMessage: String? = null
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class AssetsViewModel @Inject constructor(
    private val repository: LedgerRepository,
    private val voucherRepository: VoucherRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val feedback = MutableStateFlow<String?>(null)
    private val expandedAccountId = MutableStateFlow<Long?>(null)

    private val recentTransactionsFlow = expandedAccountId.flatMapLatest { accId ->
        if (accId == null) flowOf(emptyList())
        else repository.observeRecentTransactionsForAccount(accId, limit = 3)
    }

    private val primaryAssetsFlow = combine(
        repository.observeAssetsOverview(),
        voucherRepository.observeVoucherSummary(),
        preferencesRepository.preferencesFlow,
        expandedAccountId
    ) { overview, voucherSummary, prefs, expandedId ->
        Quadruple(overview, voucherSummary, prefs, expandedId)
    }

    val uiState: StateFlow<AssetsUiState> = combine(
        primaryAssetsFlow,
        recentTransactionsFlow,
        feedback
    ) { (overview, voucherSummary, prefs, expandedId), recent, msg ->
        AssetsUiState(
            overview = overview,
            voucherSummary = voucherSummary,
            currencySymbol = prefs.currencySymbol,
            privacyMaskEnabled = prefs.privacyMaskEnabled,
            walletViewEnabled = prefs.assetsWalletViewEnabled,
            walletDeckOrientation = prefs.walletDeckOrientation,
            expandedAccountId = expandedId,
            recentTransactions = recent,
            feedbackMessage = msg
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AssetsUiState()
    )

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun setExpandedAccount(accountId: Long?) {
        expandedAccountId.value = accountId
    }

    fun togglePrivacyMask() {
        val next = !uiState.value.privacyMaskEnabled
        viewModelScope.launch {
            preferencesRepository.setPrivacyMaskEnabled(next)
        }
    }

    fun toggleWalletView() {
        val next = !uiState.value.walletViewEnabled
        expandedAccountId.value = null
        viewModelScope.launch {
            preferencesRepository.setAssetsWalletViewEnabled(next)
        }
    }

    fun toggleWalletDeckOrientation() {
        val next = if (uiState.value.walletDeckOrientation == WalletDeckOrientation.VERTICAL) {
            WalletDeckOrientation.HORIZONTAL
        } else {
            WalletDeckOrientation.VERTICAL
        }
        viewModelScope.launch {
            preferencesRepository.setWalletDeckOrientation(next)
        }
    }

    fun saveAccount(
        existingId: Long?,
        name: String,
        type: AccountType,
        balanceCents: Long,
        iconKey: String,
        accentColorArgb: Long,
        includeInNetWorth: Boolean
    ) {
        viewModelScope.launch {
            runCatching {
                repository.saveAccount(
                    existingId = existingId,
                    name = name,
                    type = type,
                    balanceCents = balanceCents,
                    iconKey = iconKey,
                    accentColorArgb = accentColorArgb,
                    includeInNetWorth = includeInNetWorth
                )
            }.onSuccess {
                feedback.value = if (existingId == null) "已创建账户「$name」" else "已更新账户「$name」"
            }.onFailure { err ->
                feedback.value = err.message ?: "保存账户失败"
            }
        }
    }

    fun deleteAccount(accountId: Long, accountName: String) {
        viewModelScope.launch {
            val deleted = repository.deleteAccountIfUnused(accountId)
            if (deleted && expandedAccountId.value == accountId) {
                expandedAccountId.value = null
            }
            feedback.value = if (deleted) {
                "已删除账户「$accountName」"
            } else {
                "「$accountName」已有历史账单，请先处理相关记录"
            }
        }
    }

    fun consumeFeedback() {
        feedback.value = null
    }
}
