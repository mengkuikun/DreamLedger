package com.dreamledger.app.ui.screens.editor

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import com.dreamledger.app.data.repository.VoucherRepository
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.AccountType
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.AmountExpressionEvaluator
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.domain.util.NaturalLanguageBillParser
import com.dreamledger.app.domain.util.ParsedNaturalBill
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class NaturalBatchDraftState(
    val rawText: String = "",
    val bills: List<ParsedNaturalBill> = emptyList(),
    val errorMessage: String? = null,
    val warningMessage: String? = null,
    val editingBatchItemId: String? = null
)

@Immutable
data class RecordEditorDraft(
    val sessionToken: Long = 0L,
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
    private val voucherRepository: VoucherRepository,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private var draftSessionCounter = 0L
    private val draftFlow = MutableStateFlow(RecordEditorDraft())
    private val naturalBatchFlow = MutableStateFlow(NaturalBatchDraftState())
    val naturalBatchState: StateFlow<NaturalBatchDraftState> = naturalBatchFlow.asStateFlow()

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
        naturalBatchFlow.update { it.copy(editingBatchItemId = null) }
        draftFlow.value = RecordEditorDraft(
            sessionToken = ++draftSessionCounter,
            editingId = null,
            type = initialType,
            expression = "",
            selectedAccountId = initialAccountId,
            occurredAt = System.currentTimeMillis()
        )
    }

    fun startEdit(transactionId: Long) {
        naturalBatchFlow.update { it.copy(editingBatchItemId = null) }
        viewModelScope.launch {
            val entity = repository.getTransactionById(transactionId) ?: return@launch
            val txType = runCatching { TransactionType.valueOf(entity.type) }.getOrDefault(TransactionType.EXPENSE)
            val plainAmount = MoneyFormatter.formatPlainCents(entity.amountCents).replace(",", "")
                .removeSuffix(".00")
            draftFlow.value = RecordEditorDraft(
                sessionToken = ++draftSessionCounter,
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

        // If editing one preview row from QuickNaturalBillSheet, apply changes back into the
        // batch preview in-place instead of writing only 1 item and dropping the rest!
        val editingBatchId = naturalBatchFlow.value.editingBatchItemId
        if (editingBatchId != null) {
            val selectedAccount = state.accounts.firstOrNull { it.id == accountId } ?: return
            val targetAccount = if (draft.type == TransactionType.TRANSFER) {
                state.accounts.firstOrNull { it.id == draft.selectedTargetAccountId }
            } else {
                null
            }
            val selectedCategory = if (draft.type == TransactionType.TRANSFER) {
                null
            } else {
                state.activeCategories.firstOrNull { it.id == draft.selectedCategoryId }
            }

            naturalBatchFlow.update { batch ->
                val updatedBills = batch.bills.map { existing ->
                    if (existing.id != editingBatchId) {
                        existing
                    } else {
                        existing.copy(
                            type = draft.type,
                            amountCents = cents,
                            categoryId = selectedCategory?.id,
                            categoryName = when (draft.type) {
                                TransactionType.TRANSFER -> "账户转账"
                                else -> selectedCategory?.name ?: "其他"
                            },
                            categoryIconKey = when (draft.type) {
                                TransactionType.TRANSFER -> "arrow_left_right"
                                else -> selectedCategory?.iconKey ?: "ellipsis"
                            },
                            categoryColorArgb = when (draft.type) {
                                TransactionType.TRANSFER -> 0xFF0D84FFL
                                else -> selectedCategory?.colorArgb ?: 0xFF64748BL
                            },
                            accountId = selectedAccount.id,
                            accountName = selectedAccount.name,
                            targetAccountId = targetAccount?.id,
                            targetAccountName = targetAccount?.name,
                            note = draft.note.trim(),
                            occurredAt = draft.occurredAt,
                            accountWarning = null,
                            saveAsVoucher = if (draft.type == TransactionType.EXPENSE) existing.saveAsVoucher else false,
                            voucherCount = if (draft.type == TransactionType.EXPENSE) existing.voucherCount else 1
                        )
                    }
                }
                batch.copy(bills = updatedBills, editingBatchItemId = null)
            }
            onSaved()
            return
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

    // ---- Natural-Language Spoken Batch Preview State ----

    fun updateNaturalInput(text: String) {
        val clipped = text.take(300)
        val state = uiState.value
        val allCategories = state.expenseCategories + state.incomeCategories
        val result = NaturalLanguageBillParser.parseBatch(
            input = clipped,
            accounts = state.accounts,
            categories = allCategories
        )
        naturalBatchFlow.update {
            it.copy(
                rawText = clipped,
                bills = result.bills,
                errorMessage = result.errorMessage,
                warningMessage = result.warningMessage,
                editingBatchItemId = null
            )
        }
    }

    fun removeNaturalBatchItem(itemId: String) {
        naturalBatchFlow.update { current ->
            current.copy(bills = current.bills.filterNot { it.id == itemId })
        }
    }

    fun toggleNaturalBatchItemVoucher(itemId: String) {
        val accounts = uiState.value.accounts
        naturalBatchFlow.update { current ->
            current.copy(
                bills = current.bills.map { bill ->
                    if (bill.id != itemId || bill.type != TransactionType.EXPENSE) {
                        bill
                    } else {
                        val nextSaveAsVoucher = !bill.saveAsVoucher
                        if (nextSaveAsVoucher) {
                            val currentAcc = accounts.firstOrNull { it.id == bill.accountId }
                            val fallbackAcc = if (currentAcc?.type == AccountType.PREPAID) {
                                accounts.firstOrNull { it.type != AccountType.PREPAID }
                            } else {
                                null
                            }
                            bill.copy(
                                saveAsVoucher = true,
                                accountId = fallbackAcc?.id ?: bill.accountId,
                                accountName = fallbackAcc?.name ?: bill.accountName
                            )
                        } else {
                            bill.copy(saveAsVoucher = false)
                        }
                    }
                }
            )
        }
    }

    fun clearNaturalBatch() {
        naturalBatchFlow.value = NaturalBatchDraftState()
    }

    fun startEditingNaturalBatchItem(bill: ParsedNaturalBill) {
        naturalBatchFlow.update { it.copy(editingBatchItemId = bill.id) }
        startFromParsed(bill)
    }

    fun cancelEditingNaturalBatchItem() {
        naturalBatchFlow.update { it.copy(editingBatchItemId = null) }
    }

    fun startFromParsed(bill: ParsedNaturalBill) {
        val plainAmount = MoneyFormatter.formatPlainCents(bill.amountCents)
            .replace(",", "")
            .removeSuffix(".00")
        draftFlow.value = RecordEditorDraft(
            sessionToken = ++draftSessionCounter,
            editingId = null,
            type = bill.type,
            expression = plainAmount,
            selectedCategoryId = bill.categoryId,
            selectedAccountId = bill.accountId,
            selectedTargetAccountId = bill.targetAccountId,
            note = bill.note,
            occurredAt = bill.occurredAt
        )
    }

    fun startFromDeepLink(
        rawUri: String,
        onReady: () -> Unit
    ) {
        naturalBatchFlow.update { it.copy(editingBatchItemId = null) }
        viewModelScope.launch {
            runCatching {
                repository.ensureInitialized()
                val accounts = repository.getAccountsSnapshot()
                val categories = repository.getCategoriesSnapshot()
                com.dreamledger.app.domain.util.DreamDeepLinkParser.parseUriString(
                    rawUri = rawUri,
                    accounts = accounts,
                    categories = categories
                )
            }.onSuccess { parsed ->
                if (parsed != null) {
                    com.dreamledger.app.core.logging.DreamLogger.i(
                        "DeepLink",
                        "Prefilled editor from dreamledger://add (type=${parsed.type})",
                        alwaysRecord = true
                    )
                    startFromParsed(parsed)
                    onReady()
                } else {
                    com.dreamledger.app.core.logging.DreamLogger.w(
                        "DeepLink",
                        "Ignored unrecognized dreamledger URI"
                    )
                }
            }.onFailure { err ->
                com.dreamledger.app.core.logging.DreamLogger.e("DeepLink", "Failed to parse incoming URI", err)
            }
        }
    }

    fun saveNaturalBatch(
        bills: List<ParsedNaturalBill>,
        onSaved: () -> Unit
    ) {
        if (bills.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val (voucherBills, normalBills) = bills.partition {
                    it.saveAsVoucher && it.type == TransactionType.EXPENSE
                }
                if (normalBills.isNotEmpty()) {
                    repository.saveTransactionsBatch(normalBills)
                }
                if (voucherBills.isNotEmpty()) {
                    val accounts = repository.getAccountsSnapshot()
                    for (bill in voucherBills) {
                        val resolvedSource = accounts.firstOrNull {
                            it.id == bill.accountId && it.type != AccountType.PREPAID
                        } ?: accounts.firstOrNull { it.type != AccountType.PREPAID }
                        voucherRepository.createVoucher(
                            title = bill.note.ifBlank { "${bill.categoryName}团购券" },
                            totalPaidCents = bill.amountCents,
                            totalCount = bill.voucherCount.coerceIn(1, 999),
                            sourceAccountId = resolvedSource?.id,
                            deductSourceAccount = resolvedSource != null,
                            categoryId = bill.categoryId,
                            purchasedAt = bill.occurredAt,
                            expiresAt = null,
                            note = ""
                        )
                    }
                }
                normalBills.size to voucherBills.size
            }.onSuccess { (normalCount, voucherCount) ->
                com.dreamledger.app.core.logging.DreamLogger.i(
                    "NaturalBill",
                    "Saved $normalCount spoken bill(s) and $voucherCount voucher(s)"
                )
                naturalBatchFlow.value = NaturalBatchDraftState()
                onSaved()
            }.onFailure { err ->
                com.dreamledger.app.core.logging.DreamLogger.e("NaturalBill", "Batch save failed", err)
                naturalBatchFlow.update {
                    it.copy(errorMessage = err.message ?: "保存失败，请检查账户或金额后重试")
                }
            }
        }
    }
}
