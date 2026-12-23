package com.dreamledger.app.ui.screens.editor

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.AmountExpressionEvaluator
import com.dreamledger.app.domain.util.MoneyFormatter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class RecordEditorDraft(
    val editingId: Long? = null,
    val type: TransactionType = TransactionType.EXPENSE,
    val expression: String = "",
    val selectedCategoryId: Long? = null,
    val selectedAccountId: Long? = null,
    val selectedTargetAccountId: Long? = null,
    val note: String = "",
    val occurredAt: Long = System.currentTimeMillis(),
    val errorMessage: String? = null,
    val isSaving: Boolean = false
)

@Immutable
data class RecordEditorUiState(
    val draft: RecordEditorDraft = RecordEditorDraft(),
    val accounts: List<AccountModel> = emptyList(),
    val expenseCategories: List<CategoryModel> = emptyList(),
    val incomeCategories: List<CategoryModel> = emptyList(),
    val currencySymbol: String = "¥",
    val evaluatedCents: Long = 0L
) {
    val activeCategories: List<CategoryModel>
        get() = when (draft.type) {
            TransactionType.EXPENSE -> expenseCategories
            TransactionType.INCOME -> incomeCategories
            TransactionType.TRANSFER -> emptyList()
        }
}

@HiltViewModel
class RecordEditorViewModel @Inject constructor(
    private val repository: LedgerRepository,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val draftFlow = MutableStateFlow(RecordEditorDraft())

    val uiState: StateFlow<RecordEditorUiState> = combine(
        draftFlow,
        repository.observeAccounts(),
        repository.observeCategories(),
        preferencesRepository.preferencesFlow
    ) { draft, accounts, categories, prefs ->
        val expenseCats = categories.filter { it.type == TransactionType.EXPENSE }
        val incomeCats = categories.filter { it.type == TransactionType.INCOME }

        val resolvedAccountId = draft.selectedAccountId
            ?.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id
        val resolvedTargetId = draft.selectedTargetAccountId
            ?.takeIf { id -> id != resolvedAccountId && accounts.any { it.id == id } }
            ?: accounts.firstOrNull { it.id != resolvedAccountId }?.id

        val activeCats = if (draft.type == TransactionType.INCOME) incomeCats else expenseCats
        val resolvedCategoryId = if (draft.type == TransactionType.TRANSFER) {
            null
        } else {
            draft.selectedCategoryId
                ?.takeIf { id -> activeCats.any { it.id == id } }
                ?: activeCats.firstOrNull()?.id
        }

        val resolvedDraft = draft.copy(
            selectedAccountId = resolvedAccountId,
            selectedTargetAccountId = resolvedTargetId,
            selectedCategoryId = resolvedCategoryId
        )

        val evaluated = AmountExpressionEvaluator.evaluateToCents(resolvedDraft.expression) ?: 0L

        RecordEditorUiState(
            draft = resolvedDraft,
            accounts = accounts,
            expenseCategories = expenseCats,
            incomeCategories = incomeCats,
            currencySymbol = prefs.currencySymbol,
            evaluatedCents = evaluated
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = RecordEditorUiState()
    )

    fun startNew(
        initialType: TransactionType = TransactionType.EXPENSE,
        initialAccountId: Long? = null
    ) {
        draftFlow.value = RecordEditorDraft(
            editingId = null,
            type = initialType,
            expression = "",
            selectedAccountId = initialAccountId,
            occurredAt = System.currentTimeMillis()
        )
    }

    fun startEdit(transactionId: Long) {
        viewModelScope.launch {
            val entity = repository.getTransactionById(transactionId) ?: return@launch
            val txType = runCatching { TransactionType.valueOf(entity.type) }.getOrDefault(TransactionType.EXPENSE)
            val plainAmount = MoneyFormatter.formatPlainCents(entity.amountCents).replace(",", "")
                .removeSuffix(".00")
            draftFlow.value = RecordEditorDraft(
                editingId = entity.id,
                type = txType,
                expression = plainAmount,
                selectedCategoryId = entity.categoryId,
                selectedAccountId = entity.accountId,
                selectedTargetAccountId = entity.targetAccountId,
                note = entity.note,
                occurredAt = entity.occurredAt
            )
        }
    }

    fun selectType(type: TransactionType) {
        draftFlow.update {
            it.copy(
                type = type,
                selectedCategoryId = null,
                errorMessage = null
            )
        }
    }

    fun selectCategory(categoryId: Long) {
        draftFlow.update { it.copy(selectedCategoryId = categoryId, errorMessage = null) }
    }

    fun selectAccount(accountId: Long) {
        draftFlow.update { current ->
            val newTarget = if (current.selectedTargetAccountId == accountId) null else current.selectedTargetAccountId
            current.copy(
                selectedAccountId = accountId,
                selectedTargetAccountId = newTarget,
                errorMessage = null
            )
        }
    }

    fun selectTargetAccount(accountId: Long) {
        draftFlow.update { it.copy(selectedTargetAccountId = accountId, errorMessage = null) }
    }

    fun updateNote(note: String) {
        draftFlow.update { it.copy(note = note.take(60)) }
    }

    fun updateOccurredAt(epochMillis: Long) {
        draftFlow.update { it.copy(occurredAt = epochMillis) }
    }

    fun onKeypadInput(token: String) {
        draftFlow.update { current ->
            current.copy(
                expression = AmountExpressionEvaluator.appendInput(current.expression, token),
                errorMessage = null
            )
        }
    }

    fun onKeypadBackspace() {
        draftFlow.update { current ->
            current.copy(
                expression = AmountExpressionEvaluator.backspace(current.expression),
                errorMessage = null
            )
        }
    }

    fun onKeypadClear() {
        draftFlow.update { it.copy(expression = "", errorMessage = null) }
    }

    fun evaluateExpressionInPlace() {
        draftFlow.update { current ->
            val cents = AmountExpressionEvaluator.evaluateToCents(current.expression)
            if (cents == null || cents <= 0L) {
                current.copy(errorMessage = "请输入有效金额")
            } else {
                val formatted = MoneyFormatter.formatPlainCents(cents).replace(",", "").removeSuffix(".00")
                current.copy(expression = formatted, errorMessage = null)
            }
        }
    }

    fun submit(onSaved: () -> Unit) {
        val state = uiState.value
        val draft = state.draft
        val cents = AmountExpressionEvaluator.evaluateToCents(draft.expression)
        if (cents == null || cents <= 0L) {
            draftFlow.update { it.copy(errorMessage = "请输入大于 0 的金额") }
            return
        }
        val accountId = draft.selectedAccountId
        if (accountId == null) {
            draftFlow.update { it.copy(errorMessage = "请先创建至少一个账户") }
            return
        }
        if (draft.type == TransactionType.TRANSFER) {
            val targetId = draft.selectedTargetAccountId
            if (targetId == null || targetId == accountId) {
                draftFlow.update { it.copy(errorMessage = "请选择不同的转入账户") }
                return
            }
        }

        viewModelScope.launch {
            draftFlow.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                repository.saveTransaction(
                    existingId = draft.editingId,
                    type = draft.type,
                    amountCents = cents,
                    categoryId = draft.selectedCategoryId,
                    accountId = accountId,
                    targetAccountId = draft.selectedTargetAccountId,
                    note = draft.note,
                    occurredAt = draft.occurredAt
                )
            }.onSuccess {
                draftFlow.update { it.copy(isSaving = false) }
                onSaved()
            }.onFailure { err ->
                draftFlow.update {
                    it.copy(isSaving = false, errorMessage = err.message ?: "保存失败")
                }
            }
        }
    }

    fun deleteEditing(onDeleted: () -> Unit) {
        val id = draftFlow.value.editingId ?: return
        viewModelScope.launch {
            repository.deleteTransaction(id)
            onDeleted()
        }
    }
}
