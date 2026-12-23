package com.dreamledger.app.ui.screens.stats

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.domain.model.StatsPeriod
import com.dreamledger.app.domain.model.StatsSnapshot
import com.dreamledger.app.domain.model.TransactionType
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
data class StatsUiState(
    val period: StatsPeriod = StatsPeriod.MONTH,
    val year: Int = YearMonth.now().year,
    val month: Int = YearMonth.now().monthValue,
    val selectedType: TransactionType = TransactionType.EXPENSE,
    val currencySymbol: String = "¥",
    val snapshot: StatsSnapshot = StatsSnapshot(
        period = StatsPeriod.MONTH,
        year = YearMonth.now().year,
        month = YearMonth.now().monthValue,
        type = TransactionType.EXPENSE,
        totalCents = 0L,
        averageCents = 0L,
        transactionCount = 0,
        trendPoints = emptyList(),
        categoryStats = emptyList()
    )
)

private data class StatsQuery(
    val period: StatsPeriod,
    val yearMonth: YearMonth,
    val type: TransactionType
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel @Inject constructor(
    private val repository: LedgerRepository,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val queryFlow = MutableStateFlow(
        StatsQuery(
            period = StatsPeriod.MONTH,
            yearMonth = YearMonth.now(),
            type = TransactionType.EXPENSE
        )
    )

    private val snapshotFlow = queryFlow.flatMapLatest { q ->
        repository.observeStats(
            period = q.period,
            year = q.yearMonth.year,
            month = q.yearMonth.monthValue,
            type = q.type
        )
    }

    val uiState: StateFlow<StatsUiState> = combine(
        queryFlow,
        snapshotFlow,
        preferencesRepository.preferencesFlow
    ) { q, snapshot, prefs ->
        StatsUiState(
            period = q.period,
            year = q.yearMonth.year,
            month = q.yearMonth.monthValue,
            selectedType = q.type,
            currencySymbol = prefs.currencySymbol,
            snapshot = snapshot
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = StatsUiState()
        )

    fun setPeriod(period: StatsPeriod) {
        queryFlow.value = queryFlow.value.copy(period = period)
    }

    fun setType(type: TransactionType) {
        if (type == TransactionType.EXPENSE || type == TransactionType.INCOME) {
            queryFlow.value = queryFlow.value.copy(type = type)
        }
    }

    fun stepPeriod(delta: Long) {
        val current = queryFlow.value
        val nextYm = when (current.period) {
            StatsPeriod.MONTH -> current.yearMonth.plusMonths(delta)
            StatsPeriod.YEAR -> current.yearMonth.plusYears(delta)
        }
        queryFlow.value = current.copy(yearMonth = nextYm)
    }
}
