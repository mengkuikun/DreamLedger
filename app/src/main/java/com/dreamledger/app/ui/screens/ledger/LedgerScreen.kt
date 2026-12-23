package com.dreamledger.app.ui.screens.ledger

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.dreamledger.app.domain.model.DailyTransactionGroup
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.components.kernelsu.HeroStatusCard
import com.dreamledger.app.ui.components.kernelsu.MetricPairCards
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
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
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        // KernelSU-style crisp top bar with Month selector pill & search toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = "夢账",
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(2.dp))
                MonthSwitcherPill(
                    year = state.selectedYearMonth.year,
                    month = state.selectedYearMonth.monthValue,
                    onPrevious = viewModel::previousMonth,
                    onNext = viewModel::nextMonth,
                    onReset = viewModel::resetToCurrentMonth
                )
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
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
                    modifier = Modifier.size(19.dp)
                )
            }
        }

        AnimatedVisibility(visible = state.isSearchActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
            ) {
                TextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearchQuery,
                    label = "搜索备注、分类或账户...",
                    useLabelAsPlaceholder = true,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Scrollable ledger content that flows cleanly underneath the floating Liquid Glass Dock
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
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
                HeroStatusCard(
                    title = "${summary.year}年${summary.month}月结余",
                    primaryValue = MoneyFormatter.formatCents(
                        cents = summary.netCents,
                        currencySymbol = state.currencySymbol,
                        showPositiveSign = summary.netCents > 0L
                    ),
                    statusLabel = statusText,
                    iconRes = LucideR.drawable.lucide_ic_sparkles
                )
            }

            item(key = "metric_pair", contentType = "metrics") {
                MetricPairCards(
                    leftTitle = "本月支出",
                    leftValue = MoneyFormatter.formatCents(
                        cents = state.summary.expenseCents,
                        currencySymbol = state.currencySymbol
                    ),
                    leftAccent = dreamColors.expense,
                    leftIconRes = LucideR.drawable.lucide_ic_receipt_text,
                    rightTitle = "本月收入",
                    rightValue = MoneyFormatter.formatCents(
                        cents = state.summary.incomeCents,
                        currencySymbol = state.currencySymbol
                    ),
                    rightAccent = dreamColors.income,
                    rightIconRes = LucideR.drawable.lucide_ic_trending_up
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
                                text = if (state.searchQuery.isNotBlank()) "未找到匹配的账单" else "本月还没有流水记录",
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "点击右下角液态玻璃「+」按钮，轻松记一笔",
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
                        onRecordClick = onEditTransaction
                    )
                }
            }
        }
    }
}

@Composable
private fun MonthSwitcherPill(
    year: Int,
    month: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onReset: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(Capsule())
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onPrevious),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_chevron_left),
                contentDescription = "上个月",
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.size(14.dp)
            )
        }

        Box(
            modifier = Modifier
                .clip(Capsule())
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onReset)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "${year}年${month}月",
                color = MiuixTheme.colorScheme.onSurface,
                style = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                )
            )
        }

        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(Capsule())
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onNext),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_chevron_right),
                contentDescription = "下个月",
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun DailyTransactionCard(
    group: DailyTransactionGroup,
    currencySymbol: String,
    onRecordClick: (Long) -> Unit
) {
    val summaryParts = buildList {
        if (group.expenseCents > 0L) {
            add("支 ${MoneyFormatter.formatCompactCents(group.expenseCents, currencySymbol)}")
        }
        if (group.incomeCents > 0L) {
            add("收 ${MoneyFormatter.formatCompactCents(group.incomeCents, currencySymbol)}")
        }
    }.joinToString("  ")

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
                    onClick = { onRecordClick(record.id) }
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

@Composable
private fun TransactionRow(
    record: TransactionRecord,
    currencySymbol: String,
    onClick: () -> Unit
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
        TransactionType.EXPENSE -> "-${MoneyFormatter.formatCents(record.amountCents, currencySymbol)}" to MiuixTheme.colorScheme.onSurface
        TransactionType.INCOME -> "+${MoneyFormatter.formatCents(record.amountCents, currencySymbol)}" to dreamColors.income
        TransactionType.TRANSFER -> MoneyFormatter.formatCents(record.amountCents, currencySymbol) to dreamColors.transfer
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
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
