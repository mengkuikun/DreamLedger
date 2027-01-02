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
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.LedgerStatsCalculator
import com.dreamledger.app.domain.util.MonthlyBudgetCalculator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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

enum class LedgerSearchRange(val label: String) {
    CURRENT_MONTH("本月"),
    LAST_3_MONTHS("近3个月"),
    THIS_YEAR("今年"),
    ALL("全部")
}

enum class LedgerSearchTypeFilter(val label: String) {
    ALL("全部"),
    EXPENSE("支出"),
    INCOME("收入"),
    TRANSFER("转账")
}

@Immutable
data class SearchMatchSummary(
    val count: Int,
    val expenseCents: Long,
    val incomeCents: Long,
    val transferCents: Long
)

@Immutable
data class UndoDeleteBannerState(
    val snapshot: LedgerRepository.DeletedTransactionSnapshot,
    val message: String,
    val token: Long,
    val durationMs: Long = UNDO_DELETE_DURATION_MS
)

private const val UNDO_DELETE_DURATION_MS = 4_000L

private data class LedgerQueryParams(
    val selectedYearMonth: YearMonth,
    val query: String,
    val isSearchActive: Boolean,
    val searchRange: LedgerSearchRange,
    val typeFilter: LedgerSearchTypeFilter
)

private data class LedgerFeedbackBundle(
    val feedbackMessage: String?,
    val undoDelete: UndoDeleteBannerState?
)

@Immutable
data class LedgerUiState(
    val selectedYearMonth: YearMonth = YearMonth.now(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val searchRange: LedgerSearchRange = LedgerSearchRange.CURRENT_MONTH,
    val searchTypeFilter: LedgerSearchTypeFilter = LedgerSearchTypeFilter.ALL,
    val searchMatchSummary: SearchMatchSummary? = null,
    val currencySymbol: String = "¥",
    val monthlyBudgetCents: Long = 0L,
    val budgetProgress: MonthlyBudgetProgress? = null,
    val privacyMaskEnabled: Boolean = false,
    val feedbackMessage: String? = null,
    val undoDeleteBanner: UndoDeleteBannerState? = null,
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
    private val searchRange = MutableStateFlow(LedgerSearchRange.CURRENT_MONTH)
    private val searchTypeFilter = MutableStateFlow(LedgerSearchTypeFilter.ALL)
    private val feedbackMessage = MutableStateFlow<String?>(null)
    private val undoDeleteBanner = MutableStateFlow<UndoDeleteBannerState?>(null)
    private var undoDismissJob: Job? = null

    private val monthRecordsFlow = selectedMonth.flatMapLatest { ym ->
        val (start, end) = LedgerStatsCalculator.monthRangeMillis(ym.year, ym.monthValue)
        repository.observeTransactionsBetween(start, end)
    }

    private val searchSourceRecordsFlow = combine(
        selectedMonth,
        searchActive,
        searchRange
    ) { ym, active, range ->
        Triple(ym, active, range)
    }.flatMapLatest { (ym, active, range) ->
        if (!active || range == LedgerSearchRange.CURRENT_MONTH) {
            val (start, end) = LedgerStatsCalculator.monthRangeMillis(ym.year, ym.monthValue)
            repository.observeTransactionsBetween(start, end)
        } else {
            when (range) {
                LedgerSearchRange.CURRENT_MONTH -> {
                    val (start, end) = LedgerStatsCalculator.monthRangeMillis(ym.year, ym.monthValue)
                    repository.observeTransactionsBetween(start, end)
                }
                LedgerSearchRange.LAST_3_MONTHS -> {
                    val (start, end) = LedgerStatsCalculator.lastMonthsRangeMillis(
                        monthCount = 3,
                        anchorMonth = YearMonth.now()
                    )
                    repository.observeTransactionsBetween(start, end)
                }
                LedgerSearchRange.THIS_YEAR -> {
                    val (start, end) = LedgerStatsCalculator.yearRangeMillis(YearMonth.now().year)
                    repository.observeTransactionsBetween(start, end)
                }
                LedgerSearchRange.ALL -> repository.observeAllTransactions()
            }
        }
    }

    private val queryStateFlow = combine(
        selectedMonth,
        searchQuery,
        searchActive,
        searchRange,
        searchTypeFilter
    ) { ym, q, active, range, typeFilter ->
        LedgerQueryParams(
            selectedYearMonth = ym,
            query = q,
            isSearchActive = active,
            searchRange = range,
            typeFilter = typeFilter
        )
    }

    private val feedbackBundleFlow = combine(
        feedbackMessage,
        undoDeleteBanner
    ) { feedback, undo ->
        LedgerFeedbackBundle(feedback, undo)
    }

    val uiState: StateFlow<LedgerUiState> = combine(
        queryStateFlow,
        monthRecordsFlow,
        searchSourceRecordsFlow,
        preferencesRepository.preferencesFlow,
        feedbackBundleFlow
    ) { params, monthRecords, sourceRecords, prefs, feedbackBundle ->
        val trimmed = params.query.trim()
        val isFiltering = params.isSearchActive && (
            trimmed.isNotEmpty() ||
                params.searchRange != LedgerSearchRange.CURRENT_MONTH ||
                params.typeFilter != LedgerSearchTypeFilter.ALL
            )

        val baseList = if (params.isSearchActive) sourceRecords else monthRecords
        val filtered = baseList.filter { record ->
            val typeOk = when (params.typeFilter) {
                LedgerSearchTypeFilter.ALL -> true
                LedgerSearchTypeFilter.EXPENSE -> record.type == TransactionType.EXPENSE
                LedgerSearchTypeFilter.INCOME -> record.type == TransactionType.INCOME
                LedgerSearchTypeFilter.TRANSFER -> record.type == TransactionType.TRANSFER
            }
            if (!typeOk) return@filter false
            if (trimmed.isEmpty()) return@filter true

            val catName = record.category?.name ?: if (record.type == TransactionType.TRANSFER) "转账" else "未分类"
            record.note.contains(trimmed, ignoreCase = true) ||
                catName.contains(trimmed, ignoreCase = true) ||
                record.account.name.contains(trimmed, ignoreCase = true) ||
                (record.targetAccount?.name?.contains(trimmed, ignoreCase = true) == true)
        }

        val matchSummary = if (isFiltering) {
            var exp = 0L
            var inc = 0L
            var tr = 0L
            for (rec in filtered) {
                when (rec.type) {
                    TransactionType.EXPENSE -> exp += rec.amountCents
                    TransactionType.INCOME -> inc += rec.amountCents
                    TransactionType.TRANSFER -> tr += rec.amountCents
                }
            }
            SearchMatchSummary(
                count = filtered.size,
                expenseCents = exp,
                incomeCents = inc,
                transferCents = tr
            )
        } else {
            null
        }

        val ym = params.selectedYearMonth
        val summary = LedgerStatsCalculator.buildMonthlySummary(ym.year, ym.monthValue, monthRecords)
        LedgerUiState(
            selectedYearMonth = ym,
            searchQuery = params.query,
            isSearchActive = params.isSearchActive,
            searchRange = params.searchRange,
            searchTypeFilter = params.typeFilter,
            searchMatchSummary = matchSummary,
            currencySymbol = prefs.currencySymbol,
            monthlyBudgetCents = prefs.monthlyBudgetCents,
            budgetProgress = MonthlyBudgetCalculator.calculate(
                budgetCents = prefs.monthlyBudgetCents,
                spentCents = summary.expenseCents,
                selectedMonth = ym
            ),
            privacyMaskEnabled = prefs.privacyMaskEnabled,
            feedbackMessage = feedbackBundle.feedbackMessage,
            undoDeleteBanner = feedbackBundle.undoDelete,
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
            searchRange.value = LedgerSearchRange.CURRENT_MONTH
            searchTypeFilter.value = LedgerSearchTypeFilter.ALL
        }
    }

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setSearchRange(range: LedgerSearchRange) {
        searchRange.value = range
    }

    fun setSearchTypeFilter(filter: LedgerSearchTypeFilter) {
        searchTypeFilter.value = filter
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
                repository.deleteTransactionWithSnapshot(record.id)
            }.onSuccess { snapshot ->
                if (snapshot != null) {
                    val label = record.category?.name
                        ?: if (record.type == TransactionType.TRANSFER) "转账" else "未分类"
                    val msg = if (snapshot.affectedBalance) {
                        "已删除「$label」记录"
                    } else {
                        "已删除「$label」（原账户余额不变）"
                    }
                    undoDismissJob?.cancel()
                    undoDeleteBanner.value = UndoDeleteBannerState(
                        snapshot = snapshot,
                        message = msg,
                        token = System.nanoTime(),
                        durationMs = UNDO_DELETE_DURATION_MS
                    )
                    undoDismissJob = viewModelScope.launch {
                        delay(UNDO_DELETE_DURATION_MS)
                        undoDeleteBanner.value = null
                    }
                    DreamLogger.i("Ledger", "Deleted transaction #${record.id} via quick menu (affectedBalance=${snapshot.affectedBalance})")
                }
            }.onFailure { err ->
                feedbackMessage.value = err.message ?: "删除失败"
            }
        }
    }

    fun undoLastDelete() {
        val current = undoDeleteBanner.value ?: return
        undoDismissJob?.cancel()
        undoDeleteBanner.value = null
        viewModelScope.launch {
            runCatching {
                repository.restoreDeletedTransaction(current.snapshot)
            }.onSuccess { restored ->
                feedbackMessage.value = if (restored) {
                    "已撤销删除并还原记录"
                } else {
                    "无法撤销：关联账户或导入批次已变动"
                }
                DreamLogger.i("Ledger", "Undo deleted transaction #${current.snapshot.entity.id} -> restored=$restored")
            }.onFailure { err ->
                DreamLogger.e("Ledger", "Undo delete failed", err)
                feedbackMessage.value = err.message ?: "撤销删除失败"
            }
        }
    }

    fun dismissUndoDelete() {
        undoDismissJob?.cancel()
        undoDeleteBanner.value = null
    }

    fun consumeFeedback() {
        feedbackMessage.value = null
    }
}
