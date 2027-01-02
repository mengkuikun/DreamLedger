package com.dreamledger.app.ui.screens.stats

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.dreamledger.app.domain.util.TrendChartScaleHelper
import com.dreamledger.app.ui.components.calendar.AnimatedPeriodPill
import com.dreamledger.app.ui.components.calendar.MonthYearPickerDialog
import com.dreamledger.app.ui.components.kernelsu.CategoryIconBadge
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.components.kernelsu.MetricPairCards
import com.dreamledger.app.ui.theme.CategoryIconRegistry
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.LocalPrivacyMaskEnabled
import com.dreamledger.app.ui.util.PrivacyMoneyFormatter
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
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
import com.patrykandpatrick.vico.compose.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.component.LineComponent
import com.patrykandpatrick.vico.compose.common.component.ShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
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
import kotlin.math.roundToInt

@Composable
fun StatsScreen(
    viewModel: StatsViewModel,
    bottomContentPadding: Dp,
    onCategoryClick: (period: StatsPeriod, year: Int, month: Int, type: TransactionType, stat: CategoryStat, currencySymbol: String) -> Unit = { _, _, _, _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val dreamColors = LocalDreamColors.current
    val masked = LocalPrivacyMaskEnabled.current || state.privacyMaskEnabled
    val isExpense = state.selectedType == TransactionType.EXPENSE
    val accentColor = if (isExpense) dreamColors.expense else dreamColors.income
    var showPeriodPicker by remember { mutableStateOf(false) }
    var compressedTrendScale by rememberSaveable { mutableStateOf(false) }

    val periodLabel = when (state.period) {
        StatsPeriod.MONTH -> "${state.year}年${state.month}月"
        StatsPeriod.YEAR -> "${state.year}年"
    }
    val periodSortKey = when (state.period) {
        StatsPeriod.MONTH -> state.year * 100 + state.month
        StatsPeriod.YEAR -> state.year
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

            AnimatedPeriodPill(
                label = periodLabel,
                sortKey = periodSortKey,
                onPrevious = { viewModel.stepPeriod(-1L) },
                onNext = { viewModel.stepPeriod(1L) },
                onLabelClick = { showPeriodPicker = true }
            )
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
            modifier = Modifier
                .fillMaxSize()
                .dreamScrollEndHaptic(),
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
                    leftValue = PrivacyMoneyFormatter.formatCents(
                        cents = state.snapshot.totalCents,
                        currencySymbol = state.currencySymbol,
                        masked = masked
                    ),
                    leftAccent = accentColor,
                    leftIconRes = if (isExpense) LucideR.drawable.lucide_ic_receipt_text else LucideR.drawable.lucide_ic_trending_up,
                    rightTitle = "$avgTitle · 共${state.snapshot.transactionCount}笔",
                    rightValue = PrivacyMoneyFormatter.formatCents(
                        cents = state.snapshot.averageCents,
                        currencySymbol = state.currencySymbol,
                        masked = masked
                    ),
                    rightAccent = dreamColors.accentBlue,
                    rightIconRes = LucideR.drawable.lucide_ic_calendar
                )
            }

            item(key = "trend_chart_card", contentType = "trend_chart") {
                val hasOutlier = remember(state.snapshot.trendPoints) {
                    TrendChartScaleHelper.hasExtremeOutlier(state.snapshot.trendPoints)
                }
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(
                        title = if (state.period == StatsPeriod.MONTH) "每日趋势" else "月度对比",
                        trailingText = periodLabel
                    )
                    DreamSectionCard(insideMargin = PaddingValues(16.dp)) {
                        if (state.snapshot.totalCents <= 0L || state.snapshot.trendPoints.isEmpty()) {
                            EmptyChartPlaceholder(text = "当前周期暂无${if (isExpense) "支出" else "收入"}趋势数据")
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when {
                                        compressedTrendScale -> "平缓缩放 · 滑动可看精确金额"
                                        hasOutlier -> "检测到高额峰值，可切平缓缩放"
                                        else -> "点按或滑动曲线查看精确金额"
                                    },
                                    color = if (hasOutlier && !compressedTrendScale) {
                                        accentColor
                                    } else {
                                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (hasOutlier && !compressedTrendScale) FontWeight.Medium else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 8.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .clip(Capsule())
                                        .background(MiuixTheme.colorScheme.surface)
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TrendScaleChip(
                                        label = "原比例",
                                        selected = !compressedTrendScale,
                                        onClick = { compressedTrendScale = false }
                                    )
                                    TrendScaleChip(
                                        label = "平缓缩放",
                                        selected = compressedTrendScale,
                                        onClick = { compressedTrendScale = true }
                                    )
                                }
                            }
                            // CRITICAL: key(state.snapshot.period) forces Vico's CartesianChartHost
                            // to cleanly dispose its remembered Line/Column DrawingModel state when
                            // switching between MONTH (LineCartesianLayer) and YEAR (ColumnCartesianLayer).
                            key(state.snapshot.period) {
                                if (state.snapshot.period == StatsPeriod.MONTH) {
                                    MonthlyLineTrendChart(
                                        points = state.snapshot.trendPoints,
                                        year = state.snapshot.year,
                                        month = state.snapshot.month,
                                        compressedScale = compressedTrendScale,
                                        accentColor = accentColor,
                                        currencySymbol = state.currencySymbol,
                                        privacyMaskEnabled = masked
                                    )
                                } else {
                                    YearlyColumnTrendChart(
                                        points = state.snapshot.trendPoints,
                                        year = state.snapshot.year,
                                        month = state.snapshot.month,
                                        compressedScale = compressedTrendScale,
                                        accentColor = accentColor,
                                        currencySymbol = state.currencySymbol,
                                        privacyMaskEnabled = masked
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "pie_breakdown_card", contentType = "pie_chart") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(
                        title = "分类占比",
                        trailingText = "${state.snapshot.categoryStats.size} 个分类 · 点击看明细"
                    )
                    DreamSectionCard(insideMargin = PaddingValues(16.dp)) {
                        if (state.snapshot.categoryStats.isEmpty()) {
                            EmptyChartPlaceholder(text = "记下第一笔账单即可生成环形占比分析")
                        } else {
                            CategoryDonutVicoChart(
                                stats = state.snapshot.categoryStats,
                                totalCents = state.snapshot.totalCents,
                                currencySymbol = state.currencySymbol,
                                centerLabel = if (isExpense) "总支出" else "总收入",
                                privacyMaskEnabled = masked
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
                                    currencySymbol = state.currencySymbol,
                                    privacyMaskEnabled = masked,
                                    onClick = {
                                        onCategoryClick(
                                            state.snapshot.period,
                                            state.snapshot.year,
                                            state.snapshot.month,
                                            state.snapshot.type,
                                            stat,
                                            state.currencySymbol
                                        )
                                    }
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

    MonthYearPickerDialog(
        show = showPeriodPicker,
        initialYear = state.year,
        initialMonth = state.month,
        yearOnly = state.period == StatsPeriod.YEAR,
        onDismiss = { showPeriodPicker = false },
        onConfirm = { y, m ->
            if (state.period == StatsPeriod.YEAR) {
                viewModel.selectYear(y)
            } else {
                viewModel.selectYearMonth(y, m)
            }
        }
    )
}

@Composable
private fun TrendScaleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(Capsule())
            .background(
                if (selected) MiuixTheme.colorScheme.primary
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            },
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun rememberDreamChartMarker(
    points: List<TrendPoint>,
    period: StatsPeriod,
    year: Int,
    month: Int,
    accentColor: Color,
    currencySymbol: String,
    privacyMaskEnabled: Boolean
): DefaultCartesianMarker {
    val labelBackground = rememberShapeComponent(
        fill = Fill(MiuixTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(10.dp),
        strokeFill = Fill(accentColor.copy(alpha = 0.55f)),
        strokeThickness = 1.dp
    )
    val label = rememberTextComponent(
        style = TextStyle(
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum"
        ),
        padding = Insets(horizontal = 8.dp, vertical = 4.dp),
        background = labelBackground
    )
    val guideline = rememberLineComponent(
        fill = Fill(accentColor.copy(alpha = 0.45f)),
        thickness = 1.dp
    )
    val valueFormatter = remember(points, period, year, month, currencySymbol, privacyMaskEnabled) {
        DefaultCartesianMarker.ValueFormatter { _, targets ->
            val xIdx = targets.firstOrNull()?.x?.roundToInt() ?: return@ValueFormatter ""
            val pt = points.getOrNull(xIdx) ?: return@ValueFormatter ""
            val datePrefix = if (period == StatsPeriod.MONTH) {
                "${month}月${xIdx + 1}日"
            } else {
                "${year}年${xIdx + 1}月"
            }
            val amountText = PrivacyMoneyFormatter.formatCents(
                cents = pt.amountCents,
                currencySymbol = currencySymbol,
                masked = privacyMaskEnabled
            )
            "$datePrefix · $amountText"
        }
    }
    return rememberDefaultCartesianMarker(
        label = label,
        valueFormatter = valueFormatter,
        labelPosition = DefaultCartesianMarker.LabelPosition.Top,
        indicator = { color ->
            ShapeComponent(
                fill = Fill(color),
                shape = CircleShape,
                strokeFill = Fill(Color.White),
                strokeThickness = 2.dp
            )
        },
        indicatorSize = 9.dp,
        guideline = guideline
    )
}

@Composable
private fun MonthlyLineTrendChart(
    points: List<TrendPoint>,
    year: Int,
    month: Int,
    compressedScale: Boolean,
    accentColor: Color,
    currencySymbol: String,
    privacyMaskEnabled: Boolean
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    val chartValues = remember(points, compressedScale) {
        points.map { TrendChartScaleHelper.toChartValue(it.amountCents, compressed = compressedScale) }
    }

    LaunchedEffect(chartValues) {
        if (chartValues.isNotEmpty()) {
            modelProducer.runTransaction {
                lineModel { series(chartValues) }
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

    val bottomFormatter = remember {
        CartesianValueFormatter { _, x, _ -> "${x.toInt() + 1}日" }
    }
    val startFormatter = remember(currencySymbol, privacyMaskEnabled, compressedScale) {
        CartesianValueFormatter { _, y, _ ->
            val realCents = TrendChartScaleHelper.fromChartValueToCents(y, compressed = compressedScale)
            PrivacyMoneyFormatter.formatAxisTick(realCents, currencySymbol, privacyMaskEnabled)
        }
    }
    val marker = rememberDreamChartMarker(
        points = points,
        period = StatsPeriod.MONTH,
        year = year,
        month = month,
        accentColor = accentColor,
        currencySymbol = currencySymbol,
        privacyMaskEnabled = privacyMaskEnabled
    )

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

    val chart = rememberCartesianChart(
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
        ),
        marker = marker
    )

    CartesianChartHost(
        chart = chart,
        modelProducer = modelProducer,
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
    )
}

@Composable
private fun YearlyColumnTrendChart(
    points: List<TrendPoint>,
    year: Int,
    month: Int,
    compressedScale: Boolean,
    accentColor: Color,
    currencySymbol: String,
    privacyMaskEnabled: Boolean
) {
    val modelProducer = remember { CartesianChartModelProducer() }
    val chartValues = remember(points, compressedScale) {
        points.map { TrendChartScaleHelper.toChartValue(it.amountCents, compressed = compressedScale) }
    }

    LaunchedEffect(chartValues) {
        if (chartValues.isNotEmpty()) {
            modelProducer.runTransaction {
                columnModel { series(chartValues) }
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

    val bottomFormatter = remember {
        CartesianValueFormatter { _, x, _ -> "${(x.toInt() + 1).coerceIn(1, 12)}月" }
    }
    val startFormatter = remember(currencySymbol, privacyMaskEnabled, compressedScale) {
        CartesianValueFormatter { _, y, _ ->
            val realCents = TrendChartScaleHelper.fromChartValueToCents(y, compressed = compressedScale)
            PrivacyMoneyFormatter.formatAxisTick(realCents, currencySymbol, privacyMaskEnabled)
        }
    }
    val marker = rememberDreamChartMarker(
        points = points,
        period = StatsPeriod.YEAR,
        year = year,
        month = month,
        accentColor = accentColor,
        currencySymbol = currencySymbol,
        privacyMaskEnabled = privacyMaskEnabled
    )

    val columnLayer = rememberColumnCartesianLayer(
        columnProvider = ColumnCartesianLayer.ColumnProvider.series(
            LineComponent(
                fill = Fill(accentColor),
                thickness = 12.dp,
                shape = RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp)
            )
        )
    )

    val chart = rememberCartesianChart(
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
        ),
        marker = marker
    )

    CartesianChartHost(
        chart = chart,
        modelProducer = modelProducer,
        modifier = Modifier
            .fillMaxWidth()
            .height(216.dp)
    )
}

@Composable
private fun CategoryDonutVicoChart(
    stats: List<CategoryStat>,
    totalCents: Long,
    currencySymbol: String,
    centerLabel: String,
    privacyMaskEnabled: Boolean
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
                text = PrivacyMoneyFormatter.formatCompactCents(
                    cents = totalCents,
                    currencySymbol = currencySymbol,
                    masked = privacyMaskEnabled
                ),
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
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    onClick: () -> Unit
) {
    val accent = Color(stat.category.colorArgb)
    val pctLabel = String.format(Locale.US, "%.1f%%", stat.percentage * 100f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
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
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${PrivacyMoneyFormatter.formatCents(stat.totalCents, currencySymbol, privacyMaskEnabled)} ($pctLabel)",
                        color = MiuixTheme.colorScheme.onSurface,
                        style = TextStyle(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                    Icon(
                        painter = painterResource(LucideR.drawable.lucide_ic_chevron_right),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.6f),
                        modifier = Modifier.size(14.dp)
                    )
                }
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
