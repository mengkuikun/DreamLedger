package com.dreamledger.app.ui.screens.stats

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.DailyTransactionGroup
import com.dreamledger.app.domain.model.StatsPeriod
import com.dreamledger.app.domain.model.TransactionRecord
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.util.LedgerStatsCalculator
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.LocalPrivacyMaskEnabled
import com.dreamledger.app.ui.util.PrivacyMoneyFormatter
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val detailTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
fun StatsCategoryDetailSubScreen(
    period: StatsPeriod,
    year: Int,
    month: Int,
    type: TransactionType,
    categoryId: Long,
    categoryName: String,
    categoryIconKey: String,
    categoryColorArgb: Long,
    currencySymbol: String,
    viewModel: StatsViewModel,
    onBack: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val dreamColors = LocalDreamColors.current
    val masked = LocalPrivacyMaskEnabled.current
    val recordsFlow = remember(period, year, month, type, categoryId) {
        viewModel.observeCategoryDetail(
            period = period,
            year = year,
            month = month,
            type = type,
            categoryId = categoryId
        )
    }
    val records by recordsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val dailyGroups = remember(records) { LedgerStatsCalculator.groupByDay(records) }
    val totalCents = remember(records) { records.sumOf { it.amountCents } }
    val avgCents = if (records.isNotEmpty()) totalCents / records.size else 0L

    val periodLabel = when (period) {
        StatsPeriod.MONTH -> "${year}年${month}月"
        StatsPeriod.YEAR -> "${year}年"
    }
    val typeLabel = if (type == TransactionType.EXPENSE) "支出" else "收入"
    val accent = Color(categoryColorArgb)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(Capsule())
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_arrow_left),
                    contentDescription = "返回",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$categoryName · $typeLabel",
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = periodLabel,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .dreamScrollEndHaptic(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "category_detail_summary") {
                DreamSectionCard(insideMargin = PaddingValues(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryIconBadge(
                            iconRes = CategoryIconRegistry.resolve(categoryIconKey),
                            accentColor = accent,
                            size = 44.dp,
                            iconSize = 21.dp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "共 ${records.size} 笔$typeLabel",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = PrivacyMoneyFormatter.formatCents(totalCents, currencySymbol, masked),
                                color = MiuixTheme.colorScheme.onSurface,
                                style = TextStyle(
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                maxLines = 1
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "单笔均价",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 11.sp
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = PrivacyMoneyFormatter.formatCents(avgCents, currencySymbol, masked),
                                color = accent,
                                style = TextStyle(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }
            }

            if (dailyGroups.isEmpty()) {
                item(key = "category_detail_empty") {
                    DreamSectionCard(insideMargin = PaddingValues(vertical = 32.dp, horizontal = 20.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "该分类下暂无流水记录",
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "可能已被修改分类或删除，返回统计页将自动刷新",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            } else {
                items(
                    items = dailyGroups,
                    key = { it.dayKey },
                    contentType = { "detail_day_group" }
                ) { group ->
                    CategoryDetailDayCard(
                        group = group,
                        currencySymbol = currencySymbol,
                        privacyMaskEnabled = masked,
                        incomeColor = dreamColors.income,
                        onRecordClick = onEditTransaction
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryDetailDayCard(
    group: DailyTransactionGroup,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    incomeColor: Color,
    onRecordClick: (Long) -> Unit
) {
    val summaryText = if (privacyMaskEnabled) {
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
            trailingText = summaryText
        )
        DreamSectionCard {
            group.records.forEachIndexed { idx, record ->
                CategoryDetailRow(
                    record = record,
                    currencySymbol = currencySymbol,
                    privacyMaskEnabled = privacyMaskEnabled,
                    incomeColor = incomeColor,
                    onClick = { onRecordClick(record.id) }
                )
                if (idx < group.records.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp),
                        thickness = 0.6.dp,
                        color = MiuixTheme.colorScheme.dividerLine
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryDetailRow(
    record: TransactionRecord,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    incomeColor: Color,
    onClick: () -> Unit
) {
    val timeLabel = Instant.ofEpochMilli(record.occurredAt)
        .atZone(ZoneId.systemDefault())
        .toLocalTime()
        .format(detailTimeFormatter)
    val title = record.note.ifBlank { record.category?.name ?: "未分类" }
    val subtitle = "$timeLabel · ${record.account.name}"
    val isIncome = record.type == TransactionType.INCOME
    val amountText = when {
        privacyMaskEnabled -> (if (isIncome) "+" else "-") + "${currencySymbol}••"
        isIncome -> "+${MoneyFormatter.formatCents(record.amountCents, currencySymbol)}"
        else -> "-${MoneyFormatter.formatCents(record.amountCents, currencySymbol)}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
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
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = amountText,
            color = if (isIncome) incomeColor else MiuixTheme.colorScheme.onSurface,
            style = TextStyle(
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            )
        )
    }
}
