package com.dreamledger.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.domain.util.ParsedNaturalBill
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val previewDateTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日 HH:mm")
private val previewCrossYearDateTimeFmt: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日 HH:mm")

/**
 * Long-press '+' Natural-Language Spoken Bookkeeping Sheet inspired by AstrBot-BlogWriter.
 * Supports single and multi-item spoken phrases with live structured preview, per-item
 * deletion or handoff to the detailed editor, and 1-tap atomic batch commit.
 */
@Composable
fun QuickNaturalBillSheet(
    show: Boolean,
    viewModel: RecordEditorViewModel,
    onDismiss: () -> Unit,
    onEditParsedItem: (ParsedNaturalBill) -> Unit
) {
    val editorState by viewModel.uiState.collectAsStateWithLifecycle()
    val batchState by viewModel.naturalBatchState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    val haptic = LocalHapticFeedback.current

    val inputState = rememberTextFieldState(initialText = batchState.rawText)
    val activeBills = batchState.bills

    // One-way sync: TextFieldState -> ViewModel (never overwrites active IME composing buffer!)
    LaunchedEffect(inputState) {
        snapshotFlow { inputState.text.toString() }
            .distinctUntilChanged()
            .collect { text ->
                if (text != viewModel.naturalBatchState.value.rawText) {
                    viewModel.updateNaturalInput(text)
                }
            }
    }

    // Only sync from ViewModel -> TextFieldState when sheet re-opens after an external clear/save
    LaunchedEffect(show) {
        if (show) {
            val externalText = viewModel.naturalBatchState.value.rawText
            if (inputState.text.toString() != externalText) {
                inputState.setTextAndPlaceCursorAtEnd(externalText)
            }
        }
    }

    val exampleChips = remember {
        listOf(
            "中午微信牛肉面28.5",
            "农行囤咖啡3次卡99",
            "昨天 午餐32，拿铁18，打车15",
            "发了1.2万工资到招行",
            "招行转微信500"
        )
    }

    val voucherBillsCount = activeBills.count { it.saveAsVoucher && it.type == TransactionType.EXPENSE }
    val normalBillsCount = activeBills.size - voucherBillsCount
    val submitButtonText = when {
        voucherBillsCount > 0 && normalBillsCount > 0 ->
            "入账 ${normalBillsCount} 笔 + 囤券 ${voucherBillsCount} 张"
        voucherBillsCount > 1 ->
            "囤入卡券（${voucherBillsCount} 张）"
        voucherBillsCount == 1 ->
            "囤入卡券"
        activeBills.size > 1 ->
            "一键入账（${activeBills.size} 笔）"
        else ->
            "确认入账"
    }

    OverlayBottomSheet(
        show = show,
        title = "口语极速记账",
        onDismissRequest = onDismiss,
        insideMargin = DpSize(16.dp, 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Flexible upper container ensures bottom action buttons ALWAYS keep full 46dp height
            // even with 3+ parsed bills while the soft keyboard is open.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "直接输入日常口语，支持连续记多笔、优惠立减与囤团购券，点击「转囤券」可随时切换。",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp
                )

                // Quick example chips
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(exampleChips) { sample ->
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(dreamColors.accentBlue.copy(alpha = 0.12f))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    inputState.setTextAndPlaceCursorAtEnd(sample)
                                }
                                .padding(horizontal = 11.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = sample,
                                color = dreamColors.accentBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                TextField(
                    state = inputState,
                    label = "试试说：午饭微信28，农行囤咖啡3次卡99",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(300),
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 4),
                    modifier = Modifier.fillMaxWidth()
                )

                // Live structured preview list
                if (activeBills.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "已识别 ${activeBills.size} 项（点击单笔可微调）",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        val totalNormalExpense = activeBills
                            .filter { it.type == TransactionType.EXPENSE && !it.saveAsVoucher }
                            .sumOf { it.amountCents }
                        val totalVoucherCents = activeBills
                            .filter { it.type == TransactionType.EXPENSE && it.saveAsVoucher }
                            .sumOf { it.amountCents }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (totalNormalExpense > 0L) {
                                Text(
                                    text = "支出 ${MoneyFormatter.formatCents(totalNormalExpense, editorState.currencySymbol)}",
                                    color = dreamColors.expense,
                                    style = TextStyle(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                            if (totalVoucherCents > 0L) {
                                Text(
                                    text = "囤券 ${MoneyFormatter.formatCents(totalVoucherCents, editorState.currencySymbol)}",
                                    color = Color(0xFFD97706),
                                    style = TextStyle(
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum"
                                    )
                                )
                            }
                        }
                    }

                    batchState.warningMessage?.let { warn ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedRectangle(12.dp))
                                .background(Color(0xFFF59E0B).copy(alpha = 0.14f))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = warn,
                                color = Color(0xFFD97706),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }

                    batchState.errorMessage?.let { errMsg ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedRectangle(12.dp))
                                .background(dreamColors.expenseContainer)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = errMsg,
                                color = dreamColors.expense,
                                fontSize = 12.sp
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 232.dp)
                            .clip(RoundedRectangle(16.dp))
                            .background(MiuixTheme.colorScheme.surface)
                            .dreamScrollEndHaptic()
                    ) {
                        items(items = activeBills, key = { it.id }) { bill ->
                            ParsedBillPreviewRow(
                                bill = bill,
                                currencySymbol = editorState.currencySymbol,
                                onEdit = { onEditParsedItem(bill) },
                                onToggleVoucher = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.toggleNaturalBatchItemVoucher(bill.id)
                                },
                                onRemove = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    viewModel.removeNaturalBatchItem(bill.id)
                                }
                            )
                            if (bill.id != activeBills.last().id) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 64.dp, end = 14.dp),
                                    thickness = 0.5.dp,
                                    color = MiuixTheme.colorScheme.dividerLine
                                )
                            }
                        }
                    }
                } else {
                    val errMsg = batchState.errorMessage
                    if (inputState.text.isNotBlank() && errMsg != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedRectangle(14.dp))
                                .background(dreamColors.expenseContainer)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = errMsg,
                                color = dreamColors.expense,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    text = "清空",
                    enabled = inputState.text.isNotEmpty(),
                    onClick = {
                        inputState.clearText()
                        viewModel.clearNaturalBatch()
                    },
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 46.dp)
                )
                TextButton(
                    text = submitButtonText,
                    enabled = activeBills.isNotEmpty(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.saveNaturalBatch(activeBills) {
                            inputState.clearText()
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .weight(1.6f)
                        .heightIn(min = 46.dp)
                )
            }
        }
    }
}

@Composable
private fun ParsedBillPreviewRow(
    bill: ParsedNaturalBill,
    currencySymbol: String,
    onEdit: () -> Unit,
    onToggleVoucher: () -> Unit,
    onRemove: () -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val currentYear = java.time.LocalDate.now().year
    val zoned = Instant.ofEpochMilli(bill.occurredAt).atZone(ZoneId.systemDefault())
    val dateTimeStr = zoned.format(
        if (zoned.year != currentYear) previewCrossYearDateTimeFmt else previewDateTimeFmt
    )
    val isVoucher = bill.saveAsVoucher && bill.type == TransactionType.EXPENSE

    val iconRes = when {
        isVoucher -> LucideR.drawable.lucide_ic_ticket
        bill.type == TransactionType.TRANSFER -> LucideR.drawable.lucide_ic_arrow_left_right
        else -> CategoryIconRegistry.resolve(bill.categoryIconKey)
    }
    val badgeAccent = if (isVoucher) Color(0xFFF59E0B) else Color(bill.categoryColorArgb)

    val (amountText, amountColor) = when {
        isVoucher -> MoneyFormatter.formatCents(bill.amountCents, currencySymbol) to Color(0xFFD97706)
        bill.type == TransactionType.EXPENSE -> "-${MoneyFormatter.formatCents(bill.amountCents, currencySymbol)}" to MiuixTheme.colorScheme.onSurface
        bill.type == TransactionType.INCOME -> "+${MoneyFormatter.formatCents(bill.amountCents, currencySymbol)}" to dreamColors.income
        else -> MoneyFormatter.formatCents(bill.amountCents, currencySymbol) to dreamColors.transfer
    }

    val accountDesc = when {
        isVoucher -> {
            val countSuffix = if (bill.voucherCount > 1) " · ${bill.voucherCount}次" else ""
            "${bill.accountName} → 团购卡券$countSuffix"
        }
        bill.type == TransactionType.TRANSFER ->
            "${bill.accountName} → ${bill.targetAccountName ?: "目标账户"}"
        else -> bill.accountName
    }

    val primaryTitle = if (isVoucher) {
        bill.note.ifBlank { "${bill.categoryName}团购券" }
    } else {
        bill.categoryName
    }
    val secondaryTitle = if (isVoucher) {
        bill.categoryName
    } else {
        bill.note.takeIf { it.isNotBlank() && it != bill.categoryName }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(
            iconRes = iconRes,
            accentColor = badgeAccent,
            size = 38.dp,
            iconSize = 18.dp
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = primaryTitle,
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!secondaryTitle.isNullOrBlank()) {
                    Text(
                        text = secondaryTitle,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "$dateTimeStr · $accountDesc",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = TextStyle(fontSize = 11.sp, fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            bill.accountWarning?.let { warning ->
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = warning,
                    color = Color(0xFFD97706),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = amountText,
                color = amountColor,
                style = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
            if (bill.type == TransactionType.EXPENSE) {
                Box(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(
                            if (isVoucher) {
                                Color(0xFFF59E0B).copy(alpha = 0.16f)
                            } else {
                                MiuixTheme.colorScheme.surfaceContainer
                            }
                        )
                        .clickable(onClick = onToggleVoucher)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (isVoucher) "囤入卡券" else "转囤券",
                        color = if (isVoucher) {
                            Color(0xFFD97706)
                        } else {
                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(Capsule())
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_x),
                contentDescription = "移除此笔",
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
