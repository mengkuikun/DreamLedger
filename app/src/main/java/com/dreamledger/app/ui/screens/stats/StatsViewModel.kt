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
    val privacyMaskEnabled: Boolean = false,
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

    // Emit period/year/month/type and snapshot atomically inside flatMapLatest so UI never
    // observes a mismatched period (e.g., YEAR) paired with an old MONTH snapshot.
    val uiState: StateFlow<StatsUiState> = queryFlow
        .flatMapLatest { q ->
            combine(
                repository.observeStats(
                    period = q.period,
                    year = q.yearMonth.year,
                    month = q.yearMonth.monthValue,
                    type = q.type
                ),
                preferencesRepository.preferencesFlow
            ) { snapshot, prefs ->
                StatsUiState(
                    period = q.period,
                    year = q.yearMonth.year,
                    month = q.yearMonth.monthValue,
                    selectedType = q.type,
                    currencySymbol = prefs.currencySymbol,
                    privacyMaskEnabled = prefs.privacyMaskEnabled,
                    snapshot = snapshot
                )
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = StatsUiState()
        )

    fun setPeriod(period: StatsPeriod) {
        if (queryFlow.value.period != period) {
            queryFlow.value = queryFlow.value.copy(period = period)
        }
    }

    fun setType(type: TransactionType) {
        if ((type == TransactionType.EXPENSE || type == TransactionType.INCOME) &&
            queryFlow.value.type != type
        ) {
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

    fun selectYearMonth(year: Int, month: Int) {
        queryFlow.value = queryFlow.value.copy(yearMonth = YearMonth.of(year, month))
    }

    fun selectYear(year: Int) {
        val currentMonth = queryFlow.value.yearMonth.monthValue
        queryFlow.value = queryFlow.value.copy(yearMonth = YearMonth.of(year, currentMonth))
    }

    fun resetToCurrentPeriod() {
        queryFlow.value = queryFlow.value.copy(yearMonth = YearMonth.now())
    }

    fun observeCategoryDetail(
        period: StatsPeriod,
        year: Int,
        month: Int,
        type: TransactionType,
        categoryId: Long
    ) = repository.observeCategoryDetailTransactions(
        period = period,
        year = year,
        month = month,
        type = type,
        categoryId = categoryId
    )
}
