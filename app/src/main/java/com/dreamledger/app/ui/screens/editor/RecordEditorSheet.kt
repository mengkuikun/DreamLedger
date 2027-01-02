package com.dreamledger.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.AccountModel
import com.dreamledger.app.domain.model.CategoryModel
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.AmountExpressionEvaluator
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.components.calendar.DreamCalendarPickerDialog
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.LocalPrivacyMaskEnabled
import com.dreamledger.app.ui.util.PrivacyMoneyFormatter
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val dateLabelFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日")
private val crossYearDateLabelFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日")

@Composable
fun RecordEditorSheet(
    show: Boolean,
    viewModel: RecordEditorViewModel,
    onDismiss: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val batchState by viewModel.naturalBatchState.collectAsStateWithLifecycle()
    val isBatchPreviewEdit = batchState.editingBatchItemId != null
    val dreamColors = LocalDreamColors.current
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    var wasImeVisible by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val noteState = rememberTextFieldState(initialText = state.draft.note)

    // One-way sync: TextFieldState -> ViewModel without rewriting active IME composing buffer
    LaunchedEffect(noteState) {
        snapshotFlow { noteState.text.toString() }
            .distinctUntilChanged()
            .collect { text ->
                if (text != viewModel.uiState.value.draft.note) {
                    viewModel.updateNote(text)
                }
            }
    }

    // Sync external draft loads (new / edit / parsed / deeplink) into noteState
    LaunchedEffect(state.draft.sessionToken) {
        val target = state.draft.note
        if (noteState.text.toString() != target) {
            noteState.setTextAndPlaceCursorAtEnd(target)
        }
    }

    val clearNoteFocus: () -> Unit = {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    // Automatically remove blinking cursor when user dismisses system keyboard via Back gesture
    LaunchedEffect(imeVisible) {
        if (wasImeVisible && !imeVisible) {
            focusManager.clearFocus(force = true)
        }
        wasImeVisible = imeVisible
    }
    LaunchedEffect(show) {
        if (!show) clearNoteFocus()
    }

    val tabs = remember { listOf("支出", "收入", "转账") }
    val selectedTabIndex = when (state.draft.type) {
        TransactionType.EXPENSE -> 0
        TransactionType.INCOME -> 1
        TransactionType.TRANSFER -> 2
    }

    val accentColor = when (state.draft.type) {
        TransactionType.EXPENSE -> dreamColors.expense
        TransactionType.INCOME -> dreamColors.income
        TransactionType.TRANSFER -> dreamColors.transfer
    }

    OverlayBottomSheet(
        show = show,
        title = when {
            isBatchPreviewEdit -> "微调预览账单"
            state.draft.editingId == null -> "记一笔"
            else -> "编辑账单"
        },
        endAction = {
            if (state.draft.editingId != null) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(Capsule())
                        .background(dreamColors.expenseContainer)
                        .clickable {
                            clearNoteFocus()
                            showDeleteConfirm = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_trash_2),
                        contentDescription = "删除账单",
                        tint = dreamColors.expense,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        },
        onDismissRequest = {
            clearNoteFocus()
            onDismiss()
        },
        insideMargin = DpSize(16.dp, 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) { clearNoteFocus() }
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TabRowWithContour(
                tabs = tabs,
                selectedTabIndex = selectedTabIndex,
                onTabSelected = { idx ->
                    clearNoteFocus()
                    val nextType = when (idx) {
                        0 -> TransactionType.EXPENSE
                        1 -> TransactionType.INCOME
                        else -> TransactionType.TRANSFER
                    }
                    viewModel.selectType(nextType)
                }
            )

            // Amount display bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedRectangle(16.dp))
                    .background(MiuixTheme.colorScheme.surface)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { clearNoteFocus() }
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.currencySymbol,
                        color = accentColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = state.draft.expression.ifEmpty { "0.00" },
                            color = accentColor,
                            style = TextStyle(
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = "tnum"
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (AmountExpressionEvaluator.hasPendingOperator(state.draft.expression)) {
                            Text(
                                text = "= ${MoneyFormatter.formatCents(state.evaluatedCents, state.currencySymbol)}",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                style = TextStyle(fontSize = 12.sp, fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }

            // Category grid (Expense/Income) OR Account Transfer selector
            if (state.draft.type == TransactionType.TRANSFER) {
                TransferAccountSelector(
                    accounts = state.accounts,
                    fromAccountId = state.draft.selectedAccountId,
                    toAccountId = state.draft.selectedTargetAccountId,
                    currencySymbol = state.currencySymbol,
                    onSelectFrom = {
                        clearNoteFocus()
                        viewModel.selectAccount(it)
                    },
                    onSelectTo = {
                        clearNoteFocus()
                        viewModel.selectTargetAccount(it)
                    }
                )
            } else {
                CategorySelectorGrid(
                    categories = state.activeCategories,
                    selectedId = state.draft.selectedCategoryId,
                    onSelect = {
                        clearNoteFocus()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.selectCategory(it)
                    }
                )
            }

            // Account + Quick Date strip (for non-transfer) & Note field
            if (state.draft.type != TransactionType.TRANSFER) {
                AccountPickerStrip(
                    accounts = state.accounts,
                    selectedId = state.draft.selectedAccountId,
                    onSelect = {
                        clearNoteFocus()
                        viewModel.selectAccount(it)
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickDateChip(
                    occurredAt = state.draft.occurredAt,
                    onOpenPicker = clearNoteFocus,
                    onCycleDate = { nextEpoch -> viewModel.updateOccurredAt(nextEpoch) }
                )
                TextField(
                    state = noteState,
                    label = "添加备注（可选）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(60),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    onKeyboardAction = { clearNoteFocus() },
                    modifier = Modifier.weight(1f)
                )
            }

            state.draft.errorMessage?.let { err ->
                Text(
                    text = err,
                    color = dreamColors.expense,
                    fontSize = 12.sp
                )
            }

            // Built-in Financial Calculator Keypad (zero system keyboard flicker)
            CalculatorKeypad(
                accentColor = accentColor,
                hasPendingExpression = AmountExpressionEvaluator.hasPendingOperator(state.draft.expression),
                isSaving = state.draft.isSaving,
                onInput = { token ->
                    clearNoteFocus()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.onKeypadInput(token)
                },
                onBackspace = {
                    clearNoteFocus()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    viewModel.onKeypadBackspace()
                },
                onClear = {
                    clearNoteFocus()
                    viewModel.onKeypadClear()
                },
                onEvaluate = {
                    clearNoteFocus()
                    viewModel.evaluateExpressionInPlace()
                },
                onConfirm = {
                    clearNoteFocus()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    viewModel.submit(onSaved = onDismiss)
                }
            )
        }
    }

    OverlayDialog(
        show = showDeleteConfirm,
        title = "确认删除这笔账单？",
        summary = "删除后将自动回滚关联账户余额。",
        onDismissRequest = { showDeleteConfirm = false }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(
                text = "取消",
                onClick = { showDeleteConfirm = false },
                modifier = Modifier.weight(1f)
            )
            TextButton(
                text = "确认删除",
                colors = ButtonDefaults.textButtonColorsPrimary(),
                onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteEditing(onDeleted = onDismiss)
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CategorySelectorGrid(
    categories: List<CategoryModel>,
    selectedId: Long?,
    onSelect: (Long) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(5),
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items = categories, key = { it.id }) { cat ->
            val selected = cat.id == selectedId
            val accent = Color(cat.colorArgb)
            Column(
                modifier = Modifier
                    .clip(RoundedRectangle(14.dp))
                    .background(if (selected) accent.copy(alpha = 0.16f) else Color.Transparent)
                    .clickable { onSelect(cat.id) }
                    .padding(vertical = 6.dp, horizontal = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedRectangle(12.dp))
                        .background(if (selected) accent else accent.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(CategoryIconRegistry.resolve(cat.iconKey)),
                        contentDescription = cat.name,
                        tint = if (selected) Color.White else accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = cat.name,
                    color = if (selected) accent else MiuixTheme.colorScheme.onSurface,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AccountPickerStrip(
    accounts: List<AccountModel>,
    selectedId: Long?,
    onSelect: (Long) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items = accounts, key = { it.id }) { acc ->
            val selected = acc.id == selectedId
            val accent = Color(acc.accentColorArgb)
            Row(
                modifier = Modifier
                    .clip(Capsule())
                    .background(if (selected) accent.copy(alpha = 0.16f) else MiuixTheme.colorScheme.surface)
                    .then(
                        if (selected) Modifier.border(1.dp, accent.copy(alpha = 0.55f), Capsule())
                        else Modifier
                    )
                    .clickable { onSelect(acc.id) }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    painter = painterResource(CategoryIconRegistry.resolve(acc.iconKey)),
                    contentDescription = null,
                    tint = if (selected) accent else MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = acc.name,
                    color = if (selected) accent else MiuixTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
private fun TransferAccountSelector(
    accounts: List<AccountModel>,
    fromAccountId: Long?,
    toAccountId: Long?,
    currencySymbol: String,
    onSelectFrom: (Long) -> Unit,
    onSelectTo: (Long) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedRectangle(16.dp))
            .background(MiuixTheme.colorScheme.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "转出账户",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 12.sp
        )
        AccountPickerStrip(
            accounts = accounts,
            selectedId = fromAccountId,
            onSelect = onSelectFrom
        )
        Text(
            text = "转入账户",
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 12.sp
        )
        AccountPickerStrip(
            accounts = accounts.filter { it.id != fromAccountId },
            selectedId = toAccountId,
            onSelect = onSelectTo
        )
        val fromAcc = accounts.firstOrNull { it.id == fromAccountId }
        val privacyMasked = LocalPrivacyMaskEnabled.current
        if (fromAcc != null) {
            Text(
                text = "当前「${fromAcc.name}」余额：${PrivacyMoneyFormatter.formatCents(fromAcc.balanceCents, currencySymbol, privacyMasked)}",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun QuickDateChip(
    occurredAt: Long,
    onOpenPicker: () -> Unit,
    onCycleDate: (Long) -> Unit
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val selectedDate = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalDate()
    var showCalendar by remember { mutableStateOf(false) }

    val label = when {
        selectedDate == today -> "今天"
        selectedDate == today.minusDays(1) -> "昨天"
        selectedDate == today.minusDays(2) -> "前天"
        selectedDate.year != today.year -> selectedDate.format(crossYearDateLabelFormatter)
        else -> selectedDate.format(dateLabelFormatter)
    }

    Row(
        modifier = Modifier
            .clip(RoundedRectangle(14.dp))
            .background(MiuixTheme.colorScheme.surface)
            .clickable {
                onOpenPicker()
                showCalendar = true
            }
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            painter = painterResource(LucideR.drawable.lucide_ic_calendar),
            contentDescription = "选择日期",
            tint = LocalDreamColors.current.accentBlue,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }

    DreamCalendarPickerDialog(
        show = showCalendar,
        initialDate = selectedDate,
        onDismiss = { showCalendar = false },
        onConfirm = { pickedDate ->
            val time = Instant.ofEpochMilli(occurredAt).atZone(zone).toLocalTime()
            onCycleDate(pickedDate.atTime(time).atZone(zone).toInstant().toEpochMilli())
        }
    )
}

@Composable
private fun CalculatorKeypad(
    accentColor: Color,
    hasPendingExpression: Boolean,
    isSaving: Boolean,
    onInput: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onEvaluate: () -> Unit,
    onConfirm: () -> Unit
) {
    val keyBg = MiuixTheme.colorScheme.surface
    val keyShape = RoundedRectangle(14.dp)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        val rows = listOf(
            listOf("7", "8", "9", "+"),
            listOf("4", "5", "6", "-"),
            listOf("1", "2", "3", "⌫"),
            listOf(".", "0", "C", if (hasPendingExpression) "=" else "完成")
        )
        rows.forEach { rowKeys ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                rowKeys.forEach { key ->
                    val isPrimaryAction = key == "完成" || key == "="
                    val isOperator = key == "+" || key == "-" || key == "⌫" || key == "C"
                    val bgColor = when {
                        isPrimaryAction -> accentColor
                        isOperator -> accentColor.copy(alpha = 0.12f)
                        else -> keyBg
                    }
                    val fgColor = when {
                        isPrimaryAction -> Color.White
                        isOperator -> accentColor
                        else -> MiuixTheme.colorScheme.onSurface
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(keyShape)
                            .background(bgColor)
                            .clickable(enabled = !isSaving) {
                                when (key) {
                                    "⌫" -> onBackspace()
                                    "C" -> onClear()
                                    "=" -> onEvaluate()
                                    "完成" -> onConfirm()
                                    else -> onInput(key)
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (key == "⌫") {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_delete),
                                contentDescription = "退格",
                                tint = fgColor,
                                modifier = Modifier.size(19.dp)
                            )
                        } else {
                            Text(
                                text = key,
                                color = fgColor,
                                style = TextStyle(
                                    fontSize = if (isPrimaryAction) 16.sp else 19.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}
