package com.dreamledger.app.ui.screens.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.domain.model.DailyTransactionGroup
import com.dreamledger.app.domain.model.MonthlyBudgetProgress
import com.dreamledger.app.domain.model.MonthlySummary
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.util.LedgerStatsCalculator
import com.dreamledger.app.domain.util.MonthlyBudgetCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import javax.inject.Inject

@Immutable
data class LedgerUiState(
    val selectedYearMonth: YearMonth = YearMonth.now(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val currencySymbol: String = "¥",
    val monthlyBudgetCents: Long = 0L,
    val budgetProgress: MonthlyBudgetProgress? = null,
    val privacyMaskEnabled: Boolean = false,
    val feedbackMessage: String? = null,
    val summary: MonthlySummary = MonthlySummary(
        year = YearMonth.now().year,
        month = YearMonth.now().monthValue,
        expenseCents = 0L,
        incomeCents = 0L,
        netCents = 0L,
        transactionCount = 0
    ),
    val dailyGroups: List<DailyTransactionGroup> = emptyList(),
    val isLoading: Boolean = true
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class LedgerViewModel @Inject constructor(
    private val repository: LedgerRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val searchQuery = MutableStateFlow("")
    private val searchActive = MutableStateFlow(false)
    private val feedbackMessage = MutableStateFlow<String?>(null)

    private val monthRecordsFlow = selectedMonth.flatMapLatest { ym ->
        val (start, end) = LedgerStatsCalculator.monthRangeMillis(ym.year, ym.monthValue)
        repository.observeTransactionsBetween(start, end)
    }

    private val queryStateFlow = combine(selectedMonth, searchQuery, searchActive) { ym, q, active ->
        Triple(ym, q, active)
    }

    val uiState: StateFlow<LedgerUiState> = combine(
        queryStateFlow,
        monthRecordsFlow,
        preferencesRepository.preferencesFlow,
        feedbackMessage
    ) { (ym, query, isSearching), records, prefs, feedback ->
        val trimmed = query.trim()
        val filtered = if (trimmed.isEmpty()) {
            records
        } else {
            records.filter { record ->
                record.note.contains(trimmed, ignoreCase = true) ||
                    (record.category?.name?.contains(trimmed, ignoreCase = true) == true) ||
                    record.account.name.contains(trimmed, ignoreCase = true) ||
                    (record.targetAccount?.name?.contains(trimmed, ignoreCase = true) == true)
            }
        }
        val summary = LedgerStatsCalculator.buildMonthlySummary(ym.year, ym.monthValue, records)
        LedgerUiState(
            selectedYearMonth = ym,
            searchQuery = query,
            isSearchActive = isSearching,
            currencySymbol = prefs.currencySymbol,
            monthlyBudgetCents = prefs.monthlyBudgetCents,
            budgetProgress = MonthlyBudgetCalculator.calculate(
                budgetCents = prefs.monthlyBudgetCents,
                spentCents = summary.expenseCents,
                selectedMonth = ym
            ),
            privacyMaskEnabled = prefs.privacyMaskEnabled,
            feedbackMessage = feedback,
            summary = summary,
            dailyGroups = LedgerStatsCalculator.groupByDay(filtered),
            isLoading = false
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = LedgerUiState()
        )

    fun previousMonth() {
        selectedMonth.value = selectedMonth.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedMonth.value = selectedMonth.value.plusMonths(1)
    }

    fun resetToCurrentMonth() {
        selectedMonth.value = YearMonth.now()
    }

    fun selectYearMonth(year: Int, month: Int) {
        selectedMonth.value = YearMonth.of(year, month)
    }

    fun toggleSearch() {
        val next = !searchActive.value
        searchActive.value = next
        if (!next) {
            searchQuery.value = ""
        }
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun togglePrivacyMask() {
        val next = !uiState.value.privacyMaskEnabled
        viewModelScope.launch {
            preferencesRepository.setPrivacyMaskEnabled(next)
        }
    }

    fun setMonthlyBudgetCents(cents: Long) {
        viewModelScope.launch {
            preferencesRepository.setMonthlyBudgetCents(cents.coerceAtLeast(0L))
            feedbackMessage.value = if (cents > 0L) "已更新每月默认预算" else "已关闭月度预算提醒"
            DreamLogger.i("Budget", "Updated monthly budget (enabled=${cents > 0L})")
        }
    }

    fun duplicateTransactionNow(record: TransactionRecord) {
        viewModelScope.launch {
            runCatching {
                repository.saveTransaction(
                    existingId = null,
                    type = record.type,
                    amountCents = record.amountCents,
                    categoryId = record.category?.id,
                    accountId = record.account.id,
                    targetAccountId = record.targetAccount?.id,
                    note = record.note,
                    occurredAt = System.currentTimeMillis()
                )
            }.onSuccess {
                feedbackMessage.value = "已快速再记一笔「${record.category?.name ?: "转账"}」"
                DreamLogger.i("Ledger", "Duplicated transaction #${record.id}")
            }.onFailure { err ->
                feedbackMessage.value = err.message ?: "快速复购失败"
            }
        }
    }

    fun deleteTransaction(record: TransactionRecord) {
        viewModelScope.launch {
            runCatching {
                repository.deleteTransaction(record.id)
            }.onSuccess {
                feedbackMessage.value = "已删除「${record.category?.name ?: "转账"}」记录"
                DreamLogger.i("Ledger", "Deleted transaction #${record.id} via quick menu")
            }.onFailure { err ->
                feedbackMessage.value = err.message ?: "删除失败"
            }
        }
    }

    fun consumeFeedback() {
        feedbackMessage.value = null
    }
}
