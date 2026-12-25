package com.dreamledger.app.ui.screens.ledger

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.domain.model.DailyTransactionGroup
import com.dreamledger.app.domain.model.MonthlySummary
import com.dreamledger.app.domain.util.LedgerStatsCalculator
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
import java.time.YearMonth
import javax.inject.Inject

@Immutable
data class LedgerUiState(
    val selectedYearMonth: YearMonth = YearMonth.now(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val currencySymbol: String = "¥",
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
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val searchQuery = MutableStateFlow("")
    private val searchActive = MutableStateFlow(false)

    private val monthRecordsFlow = selectedMonth.flatMapLatest { ym ->
        val (start, end) = LedgerStatsCalculator.monthRangeMillis(ym.year, ym.monthValue)
        repository.observeTransactionsBetween(start, end)
    }

    val uiState: StateFlow<LedgerUiState> = combine(
        selectedMonth,
        searchQuery,
        searchActive,
        monthRecordsFlow,
        preferencesRepository.preferencesFlow
    ) { ym, query, isSearching, records, prefs ->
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
        LedgerUiState(
            selectedYearMonth = ym,
            searchQuery = query,
            isSearchActive = isSearching,
            currencySymbol = prefs.currencySymbol,
            summary = LedgerStatsCalculator.buildMonthlySummary(ym.year, ym.monthValue, records),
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
}
