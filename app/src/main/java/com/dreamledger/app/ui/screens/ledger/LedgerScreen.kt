package com.dreamledger.app.ui.screens.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.R
import com.dreamledger.app.domain.model.DailyTransactionGroup
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.AmountExpressionEvaluator
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.components.calendar.AnimatedPeriodPill
import com.dreamledger.app.ui.components.calendar.MonthYearPickerDialog
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.components.kernelsu.HeroStatusCard
import com.dreamledger.app.ui.components.kernelsu.MetricPairCards
import com.dreamledger.app.ui.components.kernelsu.MonthlyBudgetHeroFooter
import com.dreamledger.app.ui.components.onboarding.LocalOnboardingRegistry
import com.dreamledger.app.ui.components.onboarding.OnboardingTarget
import com.dreamledger.app.ui.components.onboarding.onboardingTarget
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.LocalPrivacyMaskEnabled
import com.dreamledger.app.ui.util.PrivacyMoneyFormatter
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun LedgerScreen(
    viewModel: LedgerViewModel,
    bottomContentPadding: Dp,
    onEditTransaction: (Long) -> Unit,
    onOpenStats: (TransactionType) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    val onboardingRegistry = LocalOnboardingRegistry.current
    var showMonthPicker by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var quickActionRecord by remember { mutableStateOf<TransactionRecord?>(null) }
    val searchState = rememberTextFieldState(initialText = state.searchQuery)

    LaunchedEffect(searchState) {
        snapshotFlow { searchState.text.toString() }
            .distinctUntilChanged()
            .collect { query ->
                if (query != viewModel.uiState.value.searchQuery) {
                    viewModel.updateSearchQuery(query)
                }
            }
    }

    LaunchedEffect(state.isSearchActive) {
        if (!state.isSearchActive && searchState.text.isNotEmpty()) {
            searchState.clearText()
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        if (state.feedbackMessage != null) {
            delay(2400L)
            viewModel.consumeFeedback()
        }
    }

    val masked = LocalPrivacyMaskEnabled.current || state.privacyMaskEnabled
    val maskedMoney = "${state.currencySymbol}••••"

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // KernelSU-style crisp top bar with animated Month picker capsule & search toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.onboardingTarget(OnboardingTarget.LEDGER_PERIOD_BAR, onboardingRegistry)
                ) {
                    Text(
                        text = "夢账",
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    AnimatedPeriodPill(
                        label = "${state.selectedYearMonth.year}年${state.selectedYearMonth.monthValue}月",
                        sortKey = state.selectedYearMonth.year * 100 + state.selectedYearMonth.monthValue,
                        onPrevious = viewModel::previousMonth,
                        onNext = viewModel::nextMonth,
                        onLabelClick = { showMonthPicker = true }
                    )
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable(onClick = viewModel::toggleSearch),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(
                            if (state.isSearchActive) LucideR.drawable.lucide_ic_x
                            else LucideR.drawable.lucide_ic_search
                        ),
                        contentDescription = "搜索账单",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            state.feedbackMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 8.dp)
                        .clip(RoundedRectangle(14.dp))
                        .background(dreamColors.accentBlue.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = msg,
                        color = dreamColors.accentBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            AnimatedVisibility(visible = state.isSearchActive) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        state = searchState,
                        label = "搜索备注、分类或账户...",
                        useLabelAsPlaceholder = true,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(LedgerSearchRange.entries, key = { it.name }) { range ->
                            LedgerFilterChip(
                                label = range.label,
                                selected = state.searchRange == range,
                                onClick = { viewModel.setSearchRange(range) }
                            )
                        }
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(LedgerSearchTypeFilter.entries, key = { it.name }) { filter ->
                            LedgerFilterChip(
                                label = filter.label,
                                selected = state.searchTypeFilter == filter,
                                onClick = { viewModel.setSearchTypeFilter(filter) }
                            )
                        }
                    }

                    state.searchMatchSummary?.let { match ->
                        val parts = buildList {
                            add("命中 ${match.count} 笔")
                            if (match.expenseCents > 0L) {
                                add(
                                    "支出 ${
                                        PrivacyMoneyFormatter.formatCents(
                                            cents = match.expenseCents,
                                            currencySymbol = state.currencySymbol,
                                            masked = masked
                                        )
                                    }"
                                )
                            }
                            if (match.incomeCents > 0L) {
                                add(
                                    "收入 ${
                                        PrivacyMoneyFormatter.formatCents(
                                            cents = match.incomeCents,
                                            currencySymbol = state.currencySymbol,
                                            masked = masked
                                        )
                                    }"
                                )
                            }
                            if (match.transferCents > 0L) {
                                add(
                                    "转账 ${
                                        PrivacyMoneyFormatter.formatCents(
                                            cents = match.transferCents,
                                            currencySymbol = state.currencySymbol,
                                            masked = masked
                                        )
                                    }"
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedRectangle(12.dp))
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = parts.joinToString(" · "),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 12.sp,
                                style = TextStyle(fontFeatureSettings = "tnum"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Scrollable ledger content that flows cleanly underneath the floating Liquid Glass Dock
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .dreamScrollEndHaptic(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = bottomContentPadding
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "hero_card", contentType = "hero") {
                    val summary = state.summary
                    val statusText = when {
                        summary.transactionCount == 0 -> "本月暂无记录"
                        summary.netCents >= 0L -> "收支盈余 · 本月已记 ${summary.transactionCount} 笔"
                        else -> "支出偏高 · 本月已记 ${summary.transactionCount} 笔"
                    }
                    val primaryReadout = if (masked) {
                        maskedMoney
                    } else {
                        MoneyFormatter.formatCents(
                            cents = summary.netCents,
                            currencySymbol = state.currencySymbol,
                            showPositiveSign = summary.netCents > 0L
                        )
                    }

                    HeroStatusCard(
                        title = "${summary.year}年${summary.month}月结余",
                        primaryValue = primaryReadout,
                        statusLabel = statusText,
                        iconRes = LucideR.drawable.lucide_ic_sparkles,
                        onClick = { onOpenStats(TransactionType.EXPENSE) },
                        trailingAction = {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .clip(Capsule())
                                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.62f))
                                        .clickable { showBudgetDialog = true }
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(LucideR.drawable.lucide_ic_target),
                                        contentDescription = "设置月度预算",
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = if (state.monthlyBudgetCents > 0L) "改预算" else "设预算",
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(Capsule())
                                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.62f))
                                        .clickable(onClick = viewModel::togglePrivacyMask),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(
                                            if (masked) LucideR.drawable.lucide_ic_eye_off
                                            else LucideR.drawable.lucide_ic_eye
                                        ),
                                        contentDescription = if (masked) "显示金额" else "隐藏金额",
                                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        },
                        footerContent = state.budgetProgress?.let { progress ->
                            {
                                MonthlyBudgetHeroFooter(
                                    budget = progress,
                                    currencySymbol = state.currencySymbol,
                                    privacyMaskEnabled = masked
                                )
                            }
                        }
                    )
                }

                item(key = "metric_pair", contentType = "metrics") {
                    MetricPairCards(
                        leftTitle = "本月支出",
                        leftValue = if (masked) {
                            maskedMoney
                        } else {
                            MoneyFormatter.formatCents(
                                cents = state.summary.expenseCents,
                                currencySymbol = state.currencySymbol
                            )
                        },
                        leftAccent = dreamColors.expense,
                        leftIconRes = LucideR.drawable.lucide_ic_receipt_text,
                        rightTitle = "本月收入",
                        rightValue = if (masked) {
                            maskedMoney
                        } else {
                            MoneyFormatter.formatCents(
                                cents = state.summary.incomeCents,
                                currencySymbol = state.currencySymbol
                            )
                        },
                        rightAccent = dreamColors.income,
                        rightIconRes = LucideR.drawable.lucide_ic_trending_up,
                        onLeftClick = { onOpenStats(TransactionType.EXPENSE) },
                        onRightClick = { onOpenStats(TransactionType.INCOME) }
                    )
                }

                if (state.dailyGroups.isEmpty() && !state.isLoading) {
                    item(key = "empty_ledger", contentType = "empty") {
                        DreamSectionCard(insideMargin = PaddingValues(vertical = 36.dp, horizontal = 20.dp)) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CategoryIconBadge(
                                    iconRes = LucideR.drawable.lucide_ic_receipt_text,
                                    accentColor = dreamColors.accentBlue,
                                    size = 52.dp,
                                    iconSize = 24.dp,
                                    cornerRadius = 16.dp
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (state.searchMatchSummary != null) "未找到符合条件的账单" else "本月还没有流水记录",
                                    color = MiuixTheme.colorScheme.onSurface,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (state.searchMatchSummary != null) {
                                        "可尝试切换时间范围（如「近3个月」或「全部」）或更换关键词"
                                    } else {
                                        "单击右下角「+」记一笔，长按可用口语一句话批量记账"
                                    },
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = state.dailyGroups,
                        key = { it.dayKey },
                        contentType = { "day_group" }
                    ) { group ->
                        DailyTransactionCard(
                            group = group,
                            currencySymbol = state.currencySymbol,
                            privacyMaskEnabled = masked,
                            onRecordClick = onEditTransaction,
                            onRecordLongClick = { rec -> quickActionRecord = rec }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.undoDeleteBanner != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 92.dp)
        ) {
            state.undoDeleteBanner?.let { banner ->
                val progress = remember(banner.token) { Animatable(1f) }
                LaunchedEffect(banner.token) {
                    progress.snapTo(1f)
                    progress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(
                            durationMillis = banner.durationMs.toInt().coerceAtLeast(100),
                            easing = LinearEasing
                        )
                    )
                }
                val remainingSeconds = kotlin.math.ceil(
                    progress.value * banner.durationMs / 1000.0
                ).toInt().coerceAtLeast(1)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedRectangle(18.dp))
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .border(
                            width = 1.dp,
                            color = MiuixTheme.colorScheme.dividerLine,
                            shape = RoundedRectangle(18.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pref_undo),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = banner.message,
                            color = MiuixTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(Capsule())
                                .background(MiuixTheme.colorScheme.primary)
                                .clickable(onClick = viewModel::undoLastDelete)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "撤销 ${remainingSeconds}s",
                                color = MiuixTheme.colorScheme.onPrimary,
                                style = TextStyle(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(Capsule())
                                .clickable(onClick = viewModel::dismissUndoDelete),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(LucideR.drawable.lucide_ic_x),
                                contentDescription = "关闭撤销提示",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(progress.value.coerceIn(0f, 1f))
                                .height(3.dp)
                                .background(MiuixTheme.colorScheme.primary)
                        )
                    }
                }
            }
        }
    }

    MonthYearPickerDialog(
        show = showMonthPicker,
        initialYear = state.selectedYearMonth.year,
        initialMonth = state.selectedYearMonth.monthValue,
        yearOnly = false,
        onDismiss = { showMonthPicker = false },
        onConfirm = { y, m -> viewModel.selectYearMonth(y, m) }
    )

    MonthlyBudgetDialog(
        show = showBudgetDialog,
        currentBudgetCents = state.monthlyBudgetCents,
        currencySymbol = state.currencySymbol,
        onDismiss = { showBudgetDialog = false },
        onSave = { cents ->
            viewModel.setMonthlyBudgetCents(cents)
            showBudgetDialog = false
        }
    )

    val activeQuickRecord = quickActionRecord
    OverlayDialog(
        show = activeQuickRecord != null,
        title = activeQuickRecord?.category?.name ?: "账单快捷操作",
        summary = activeQuickRecord?.let { rec ->
            val amt = PrivacyMoneyFormatter.formatCents(rec.amountCents, state.currencySymbol, masked)
            if (rec.note.isNotBlank()) "${rec.account.name} · $amt · ${rec.note}" else "${rec.account.name} · $amt"
        },
        onDismissRequest = { quickActionRecord = null }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedRectangle(14.dp))
                    .background(dreamColors.accentBlue.copy(alpha = 0.12f))
                    .clickable {
                        activeQuickRecord?.let(viewModel::duplicateTransactionNow)
                        quickActionRecord = null
                    }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_copy_plus),
                    contentDescription = null,
                    tint = dreamColors.accentBlue,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "再来一笔（按当前时间入账）",
                        color = dreamColors.accentBlue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "复制金额、分类、账户与备注，适合高频复购",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedRectangle(14.dp))
                    .background(dreamColors.expense.copy(alpha = 0.11f))
                    .clickable {
                        activeQuickRecord?.let(viewModel::deleteTransaction)
                        quickActionRecord = null
                    }
                    .padding(horizontal = 14.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_trash_2),
                    contentDescription = null,
                    tint = dreamColors.expense,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "删除这笔账单（自动回滚账户余额）",
                    color = dreamColors.expense,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(2.dp))
            TextButton(
                text = "取消",
                onClick = { quickActionRecord = null },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
            )
        }
    }
}

@Composable
private fun MonthlyBudgetDialog(
    show: Boolean,
    currentBudgetCents: Long,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Long) -> Unit
) {
    val budgetState = rememberTextFieldState()

    LaunchedEffect(show, currentBudgetCents) {
        if (show) {
            val initial = if (currentBudgetCents > 0L) {
                MoneyFormatter.formatPlainCents(currentBudgetCents).replace(",", "").removeSuffix(".00")
            } else {
                ""
            }
            if (budgetState.text.toString() != initial) {
                budgetState.setTextAndPlaceCursorAtEnd(initial)
            }
        }
    }

    OverlayDialog(
        show = show,
        title = "设置每月默认预算",
        summary = "全局默认预算将应用于各月份展示进度与剩余日均可用；留空或填 0 可关闭。",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextField(
                    state = budgetState,
                    label = "月度预算金额（如 3000，单位 $currencySymbol）",
                    useLabelAsPlaceholder = true,
                    inputTransformation = InputTransformation.maxLengthTrim(12),
                    lineLimits = TextFieldLineLimits.SingleLine,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("2000", "3000", "5000", "8000").forEach { preset ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(Capsule())
                                .background(MiuixTheme.colorScheme.surface)
                                .clickable { budgetState.setTextAndPlaceCursorAtEnd(preset) }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "$currencySymbol$preset",
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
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
                if (currentBudgetCents > 0L) {
                    TextButton(
                        text = "关闭预算",
                        onClick = { onSave(0L) },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    TextButton(
                        text = "取消",
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    )
                }
                TextButton(
                    text = "保存",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        val trimmed = budgetState.text.toString().trim()
                        val cents = if (trimmed.isEmpty()) 0L else {
                            (AmountExpressionEvaluator.evaluateToCents(trimmed) ?: 0L).coerceAtLeast(0L)
                        }
                        onSave(cents)
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DailyTransactionCard(
    group: DailyTransactionGroup,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    onRecordClick: (Long) -> Unit,
    onRecordLongClick: (TransactionRecord) -> Unit
) {
    val summaryParts = if (privacyMaskEnabled) {
        "${group.records.size} 笔"
    } else {
        buildList {
            if (group.expenseCents > 0L) {
                add("支 ${MoneyFormatter.formatCompactCents(group.expenseCents, currencySymbol)}")
            }
            if (group.incomeCents > 0L) {
                add("收 ${MoneyFormatter.formatCompactCents(group.incomeCents, currencySymbol)}")
            }
        }.joinToString("  ")
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        DreamSectionHeader(
            title = "${group.displayDate} · ${group.dayOfWeek}",
            trailingText = summaryParts
        )
        DreamSectionCard {
            group.records.forEachIndexed { index, record ->
                TransactionRow(
                    record = record,
                    currencySymbol = currencySymbol,
                    privacyMaskEnabled = privacyMaskEnabled,
                    onClick = { onRecordClick(record.id) },
                    onLongClick = { onRecordLongClick(record) }
                )
                if (index < group.records.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                        thickness = 0.6.dp,
                        color = MiuixTheme.colorScheme.dividerLine
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionRow(
    record: TransactionRecord,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val dreamColors = LocalDreamColors.current
    val timeLabel = Instant.ofEpochMilli(record.occurredAt)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(timeFormatter)

    val (iconRes, badgeColor, primaryLabel) = when (record.type) {
        TransactionType.TRANSFER -> Triple(
            LucideR.drawable.lucide_ic_arrow_left_right,
            dreamColors.transfer,
            "账户转账"
        )
        TransactionType.EXPENSE, TransactionType.INCOME -> {
            val cat = record.category
            Triple(
                CategoryIconRegistry.resolve(cat?.iconKey ?: "ellipsis"),
                cat?.let { Color(it.colorArgb) } ?: dreamColors.accentBlue,
                cat?.name ?: "未分类"
            )
        }
    }

    val subtitle = when (record.type) {
        TransactionType.TRANSFER -> {
            val route = "${record.account.name} → ${record.targetAccount?.name ?: "目标账户"}"
            if (record.note.isNotBlank()) "$route · ${record.note}" else "$timeLabel · $route"
        }
        TransactionType.EXPENSE, TransactionType.INCOME -> {
            if (record.note.isNotBlank()) "${record.note} · ${record.account.name}"
            else "$timeLabel · ${record.account.name}"
        }
    }

    val (amountText, amountColor) = when (record.type) {
        TransactionType.EXPENSE -> (if (privacyMaskEnabled) "-${currencySymbol}••" else "-${MoneyFormatter.formatCents(record.amountCents, currencySymbol)}") to MiuixTheme.colorScheme.onSurface
        TransactionType.INCOME -> (if (privacyMaskEnabled) "+${currencySymbol}••" else "+${MoneyFormatter.formatCents(record.amountCents, currencySymbol)}") to dreamColors.income
        TransactionType.TRANSFER -> (if (privacyMaskEnabled) "${currencySymbol}••" else MoneyFormatter.formatCents(record.amountCents, currencySymbol)) to dreamColors.transfer
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(
            iconRes = iconRes,
            accentColor = badgeColor
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = primaryLabel,
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = amountText,
            color = amountColor,
            style = TextStyle(
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1
        )
    }
}

@Composable
private fun LedgerFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(
                if (selected) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.surfaceContainer
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

