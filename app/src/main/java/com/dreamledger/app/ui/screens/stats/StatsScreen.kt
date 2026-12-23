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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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
import com.dreamledger.app.domain.model.CategoryStat
import com.dreamledger.app.domain.model.StatsPeriod
import com.dreamledger.app.domain.model.TransactionType
import com.dreamledger.app.domain.model.TrendPoint
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.components.kernelsu.MetricPairCards
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisLabelComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModelProducer
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.columnModel
import com.patrykandpatrick.vico.compose.cartesian.data.lineModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.pie.PieChart
import com.patrykandpatrick.vico.compose.pie.PieChartHost
import com.patrykandpatrick.vico.compose.pie.PieSize
import com.patrykandpatrick.vico.compose.pie.data.PieChartModelProducer
import com.patrykandpatrick.vico.compose.pie.data.pieModel
import com.patrykandpatrick.vico.compose.pie.rememberPieChart
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    bottomContentPadding: Dp,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    val isExpense = state.selectedType == TransactionType.EXPENSE
    val accentColor = if (isExpense) dreamColors.expense else dreamColors.income

    val periodLabel = when (state.period) {
        StatsPeriod.MONTH -> "${state.year}年${state.month}月"
        StatsPeriod.YEAR -> "${state.year}年"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MiuixTheme.colorScheme.surface)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "统计",
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )

            // Period navigation capsule
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable { viewModel.stepPeriod(-1L) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_chevron_left),
                        contentDescription = "上一周期",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = periodLabel,
                        color = MiuixTheme.colorScheme.onSurface,
                        style = TextStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(Capsule())
                        .background(MiuixTheme.colorScheme.surfaceContainer)
                        .clickable { viewModel.stepPeriod(1L) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_chevron_right),
                        contentDescription = "下一周期",
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        // Compact dual selector: Expense/Income + Month/Year
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TabRowWithContour(
                tabs = listOf("支出", "收入"),
                selectedTabIndex = if (isExpense) 0 else 1,
                onTabSelected = { idx ->
                    viewModel.setType(if (idx == 0) TransactionType.EXPENSE else TransactionType.INCOME)
                },
                modifier = Modifier.weight(1f)
            )
            TabRowWithContour(
                tabs = listOf("按月", "按年"),
                selectedTabIndex = if (state.period == StatsPeriod.MONTH) 0 else 1,
                onTabSelected = { idx ->
                    viewModel.setPeriod(if (idx == 0) StatsPeriod.MONTH else StatsPeriod.YEAR)
                },
                modifier = Modifier.weight(1f)
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 2.dp,
                bottom = bottomContentPadding
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "stats_metrics", contentType = "metrics") {
                val avgTitle = if (state.period == StatsPeriod.MONTH) "日均" else "月均"
                MetricPairCards(
                    leftTitle = if (isExpense) "总支出" else "总收入",
                    leftValue = MoneyFormatter.formatCents(state.snapshot.totalCents, state.currencySymbol),
                    leftAccent = accentColor,
                    leftIconRes = if (isExpense) LucideR.drawable.lucide_ic_receipt_text else LucideR.drawable.lucide_ic_trending_up,
                    rightTitle = "$avgTitle · 共${state.snapshot.transactionCount}笔",
                    rightValue = MoneyFormatter.formatCents(state.snapshot.averageCents, state.currencySymbol),
                    rightAccent = dreamColors.accentBlue,
                    rightIconRes = LucideR.drawable.lucide_ic_calendar
                )
            }

            item(key = "trend_chart_card", contentType = "trend_chart") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(
                        title = if (state.period == StatsPeriod.MONTH) "每日趋势" else "月度对比",
                        trailingText = periodLabel
                    )
                    DreamSectionCard(insideMargin = PaddingValues(16.dp)) {
                        if (state.snapshot.totalCents <= 0L) {
                            EmptyChartPlaceholder(text = "当前周期暂无${if (isExpense) "支出" else "收入"}趋势数据")
                        } else {
                            TrendVicoChart(
                                period = state.period,
                                points = state.snapshot.trendPoints,
                                accentColor = accentColor,
                                currencySymbol = state.currencySymbol
                            )
                        }
                    }
                }
            }

            item(key = "pie_breakdown_card", contentType = "pie_chart") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(
                        title = "分类占比",
                        trailingText = "${state.snapshot.categoryStats.size} 个分类"
                    )
                    DreamSectionCard(insideMargin = PaddingValues(16.dp)) {
                        if (state.snapshot.categoryStats.isEmpty()) {
                            EmptyChartPlaceholder(text = "记下第一笔账单即可生成环形占比分析")
                        } else {
                            CategoryDonutVicoChart(
                                stats = state.snapshot.categoryStats,
                                totalCents = state.snapshot.totalCents,
                                currencySymbol = state.currencySymbol,
                                centerLabel = if (isExpense) "总支出" else "总收入"
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(
                                thickness = 0.6.dp,
                                color = MiuixTheme.colorScheme.dividerLine
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            state.snapshot.categoryStats.forEachIndexed { idx, stat ->
                                CategoryRankRow(
                                    stat = stat,
                                    currencySymbol = state.currencySymbol
                                )
                                if (idx < state.snapshot.categoryStats.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 52.dp),
                                        thickness = 0.5.dp,
                                        color = MiuixTheme.colorScheme.dividerLine
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendVicoChart(
    period: StatsPeriod,
    points: List<TrendPoint>,
    accentColor: Color,
    currencySymbol: String
) {
    val modelProducer = remember(period) { CartesianChartModelProducer() }
    val valuesYuan = remember(points) {
        points.map { it.amountCents / 100.0 }
    }

    LaunchedEffect(period, valuesYuan) {
        if (valuesYuan.isNotEmpty()) {
            modelProducer.runTransaction {
                if (period == StatsPeriod.MONTH) {
                    lineModel { series(valuesYuan) }
                } else {
                    columnModel { series(valuesYuan) }
                }
            }
        }
    }

    val labelColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val gridColor = MiuixTheme.colorScheme.dividerLine
    val axisLabel = rememberAxisLabelComponent(
        style = TextStyle(
            color = labelColor,
            fontSize = 10.sp,
            fontFeatureSettings = "tnum"
        )
    )
    val guideline = rememberAxisGuidelineComponent(
        fill = Fill(gridColor.copy(alpha = 0.45f)),
        thickness = 0.6.dp
    )

    val bottomFormatter = remember(period) {
        CartesianValueFormatter { _, x, _ ->
            val idx = x.toInt() + 1
            if (period == StatsPeriod.MONTH) "${idx}日" else "${idx}月"
        }
    }
    val startFormatter = remember(currencySymbol) {
        CartesianValueFormatter { _, y, _ ->
            MoneyFormatter.formatCompactCents((y * 100.0).toLong(), currencySymbol)
        }
    }

    val chart = if (period == StatsPeriod.MONTH) {
        val lineLayer = rememberLineCartesianLayer(
            lineProvider = LineCartesianLayer.LineProvider.series(
                LineCartesianLayer.Line(
                    fill = LineCartesianLayer.LineFill.single(Fill(accentColor)),
                    areaFill = LineCartesianLayer.AreaFill.single(
                        Fill(
                            Brush.verticalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.28f),
                                    accentColor.copy(alpha = 0.01f)
                                )
                            )
                        )
                    )
                )
            )
        )
        rememberCartesianChart(
            lineLayer,
            startAxis = VerticalAxis.rememberStart(
                label = axisLabel,
                line = null,
                tick = null,
                guideline = guideline,
                valueFormatter = startFormatter
            ),
            bottomAxis = HorizontalAxis.rememberBottom(
                label = axisLabel,
                line = null,
                tick = null,
                guideline = null,
                valueFormatter = bottomFormatter
            )
        )
    } else {
        val columnLayer = rememberColumnCartesianLayer(
            columnProvider = ColumnCartesianLayer.ColumnProvider.series(
                LineComponent(
                    fill = Fill(accentColor),
                    thickness = 12.dp,
                    shape = RoundedRectangle(5.dp)
                )
            )
        )
        rememberCartesianChart(
            columnLayer,
            startAxis = VerticalAxis.rememberStart(
                label = axisLabel,
                line = null,
                tick = null,
                guideline = guideline,
                valueFormatter = startFormatter
            ),
            bottomAxis = HorizontalAxis.rememberBottom(
                label = axisLabel,
                line = null,
                tick = null,
                guideline = null,
                valueFormatter = bottomFormatter
            )
        )
    }

    CartesianChartHost(
        chart = chart,
        modelProducer = modelProducer,
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
    )
}

@Composable
private fun CategoryDonutVicoChart(
    stats: List<CategoryStat>,
    totalCents: Long,
    currencySymbol: String,
    centerLabel: String
) {
    val pieProducer = remember { PieChartModelProducer() }
    val sliceValues = remember(stats) { stats.map { it.totalCents.toDouble() } }
    val slices = remember(stats) {
        stats.map { stat ->
            PieChart.Slice(fill = Fill(Color(stat.category.colorArgb)))
        }
    }

    LaunchedEffect(sliceValues) {
        if (sliceValues.isNotEmpty()) {
            pieProducer.runTransaction {
                pieModel {
                    series(sliceValues)
                }
            }
        }
    }

    val pieChart = rememberPieChart(
        sliceProvider = PieChart.SliceProvider.series(slices),
        spacing = if (slices.size > 1) 2.5.dp else 0.dp,
        outerSize = PieSize.Outer.Fill,
        innerSize = PieSize.Inner.fixed(56.dp)
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp),
        contentAlignment = Alignment.Center
    ) {
        PieChartHost(
            chart = pieChart,
            modelProducer = pieProducer,
            modifier = Modifier.size(200.dp)
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = MoneyFormatter.formatCompactCents(totalCents, currencySymbol),
                color = MiuixTheme.colorScheme.onSurface,
                style = TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CategoryRankRow(
    stat: CategoryStat,
    currencySymbol: String
) {
    val accent = Color(stat.category.colorArgb)
    val pctLabel = String.format(Locale.US, "%.1f%%", stat.percentage * 100f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CategoryIconBadge(
            iconRes = CategoryIconRegistry.resolve(stat.category.iconKey),
            accentColor = accent,
            size = 38.dp,
            iconSize = 18.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${stat.category.name}  ·  ${stat.count}笔",
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${MoneyFormatter.formatCents(stat.totalCents, currencySymbol)} ($pctLabel)",
                    color = MiuixTheme.colorScheme.onSurface,
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    )
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(Capsule())
                    .background(accent.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(stat.percentage.coerceIn(0.03f, 1f))
                        .height(6.dp)
                        .clip(Capsule())
                        .background(accent)
                )
            }
        }
    }
}

@Composable
private fun EmptyChartPlaceholder(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 13.sp
        )
    }
}
