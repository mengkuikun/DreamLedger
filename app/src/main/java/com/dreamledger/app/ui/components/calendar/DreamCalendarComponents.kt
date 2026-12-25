package com.dreamledger.app.ui.components.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate
import java.time.YearMonth

/**
 * Unified, tactile period switcher capsule (e.g., "<  2026年12月  >") with directional
 * vertical/horizontal AnimatedContent transitions, press spring scaling, and tap-to-open picker.
 */
@Composable
fun AnimatedPeriodPill(
    label: String,
    sortKey: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onLabelClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dreamColors = LocalDreamColors.current
    val haptic = LocalHapticFeedback.current
    val capsuleShape = remember { Capsule() }

    Row(
        modifier = modifier
            .clip(capsuleShape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .border(
                width = 0.6.dp,
                color = MiuixTheme.colorScheme.dividerLine.copy(alpha = 0.65f),
                shape = capsuleShape
            )
            .padding(horizontal = 4.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        PeriodStepButton(
            iconRes = LucideR.drawable.lucide_ic_chevron_left,
            contentDescription = "上一周期",
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onPrevious()
            }
        )

        Row(
            modifier = Modifier
                .clip(capsuleShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onLabelClick()
                }
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                painter = painterResource(LucideR.drawable.lucide_ic_calendar),
                contentDescription = null,
                tint = dreamColors.accentBlue,
                modifier = Modifier.size(13.dp)
            )
            AnimatedContent(
                targetState = sortKey to label,
                transitionSpec = {
                    val forward = targetState.first >= initialState.first
                    directionalVerticalSlide(forward)
                },
                label = "period_label_anim"
            ) { (_, text) ->
                Text(
                    text = text,
                    color = MiuixTheme.colorScheme.onSurface,
                    style = TextStyle(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1
                )
            }
        }

        PeriodStepButton(
            iconRes = LucideR.drawable.lucide_ic_chevron_right,
            contentDescription = "下一周期",
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onNext()
            }
        )
    }
}

@Composable
private fun PeriodStepButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "step_btn_scale"
    )
    Box(
        modifier = Modifier
            .size(28.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(
                if (pressed) MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                else Color.Transparent
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(15.dp)
        )
    }
}

/**
 * Interactive Month-Year Grid Picker Dialog (for Ledger and Stats monthly/yearly quick jump).
 */
@Composable
fun MonthYearPickerDialog(
    show: Boolean,
    initialYear: Int,
    initialMonth: Int,
    yearOnly: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (year: Int, month: Int) -> Unit
) {
    val now = remember { YearMonth.now() }
    var browsingYear by remember(show, initialYear) { mutableIntStateOf(initialYear) }
    var selectedMonth by remember(show, initialMonth) { mutableIntStateOf(initialMonth) }
    val dreamColors = LocalDreamColors.current
    val haptic = LocalHapticFeedback.current

    OverlayDialog(
        show = show,
        title = if (yearOnly) "选择统计年份" else "选择年月",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Year stepper bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PeriodStepButton(
                    iconRes = LucideR.drawable.lucide_ic_chevron_left,
                    contentDescription = "前一年",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        browsingYear -= if (yearOnly) 6 else 1
                    }
                )

                AnimatedContent(
                    targetState = browsingYear,
                    transitionSpec = {
                        directionalHorizontalSlide(targetState >= initialState)
                    },
                    label = "year_header_anim"
                ) { yr ->
                    Text(
                        text = if (yearOnly) "${yr - 5} – ${yr + 6}" else "${yr}年",
                        color = MiuixTheme.colorScheme.onSurface,
                        style = TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }

                PeriodStepButton(
                    iconRes = LucideR.drawable.lucide_ic_chevron_right,
                    contentDescription = "后一年",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        browsingYear += if (yearOnly) 6 else 1
                    }
                )
            }

            if (yearOnly) {
                val years = remember(browsingYear) { ((browsingYear - 5)..(browsingYear + 6)).toList() }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    years.chunked(3).forEach { rowYears ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowYears.forEach { yr ->
                                val isSelected = yr == initialYear
                                val isCurrent = yr == now.year
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedRectangle(13.dp))
                                        .background(
                                            when {
                                                isSelected -> dreamColors.accentBlue
                                                isCurrent -> dreamColors.accentBlue.copy(alpha = 0.12f)
                                                else -> MiuixTheme.colorScheme.surface
                                            }
                                        )
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onConfirm(yr, selectedMonth)
                                            onDismiss()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${yr}年",
                                        color = when {
                                            isSelected -> Color.White
                                            isCurrent -> dreamColors.accentBlue
                                            else -> MiuixTheme.colorScheme.onSurface
                                        },
                                        style = TextStyle(
                                            fontSize = 14.sp,
                                            fontWeight = if (isSelected || isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                AnimatedContent(
                    targetState = browsingYear,
                    transitionSpec = {
                        directionalHorizontalSlide(targetState >= initialState)
                    },
                    label = "month_grid_anim"
                ) { yr ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (1..12).chunked(4).forEach { rowMonths ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowMonths.forEach { m ->
                                    val isSelected = yr == browsingYear && m == selectedMonth && yr == initialYear
                                    val isTodayMonth = yr == now.year && m == now.monthValue
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(42.dp)
                                            .clip(RoundedRectangle(13.dp))
                                            .background(
                                                when {
                                                    isSelected -> dreamColors.accentBlue
                                                    isTodayMonth -> dreamColors.accentBlue.copy(alpha = 0.12f)
                                                    else -> MiuixTheme.colorScheme.surface
                                                }
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                selectedMonth = m
                                                onConfirm(yr, m)
                                                onDismiss()
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${m}月",
                                            color = when {
                                                isSelected -> Color.White
                                                isTodayMonth -> dreamColors.accentBlue
                                                else -> MiuixTheme.colorScheme.onSurface
                                            },
                                            style = TextStyle(
                                                fontSize = 14.sp,
                                                fontWeight = if (isSelected || isTodayMonth) FontWeight.SemiBold else FontWeight.Medium,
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

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    text = if (yearOnly) "回到今年" else "回到本月",
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onConfirm(now.year, now.monthValue)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "关闭",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

/**
 * Full Compact Interactive Calendar Picker Dialog inspired by RiseDiary's CompactCalendarPicker,
 * with smooth horizontal month-flip animation, today ring highlight, and quick-jump presets.
 */
@Composable
fun DreamCalendarPickerDialog(
    show: Boolean,
    initialDate: LocalDate,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate) -> Unit
) {
    val today = remember { LocalDate.now() }
    var selectedDate by remember(show, initialDate) { mutableStateOf(initialDate) }
    var visibleMonth by remember(show, initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    val dreamColors = LocalDreamColors.current
    val haptic = LocalHapticFeedback.current
    val weekdays = remember { listOf("一", "二", "三", "四", "五", "六", "日") }

    OverlayDialog(
        show = show,
        title = "选择记账日期",
        onDismissRequest = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick preset pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "今天" to today,
                    "昨天" to today.minusDays(1),
                    "前天" to today.minusDays(2)
                ).forEach { (label, presetDate) ->
                    val active = selectedDate == presetDate
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(Capsule())
                            .background(
                                if (active) dreamColors.accentBlue.copy(alpha = 0.16f)
                                else MiuixTheme.colorScheme.surface
                            )
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                selectedDate = presetDate
                                visibleMonth = YearMonth.from(presetDate)
                            }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (active) dreamColors.accentBlue else MiuixTheme.colorScheme.onSurface,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }

            // Month navigation row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                AnimatedContent(
                    targetState = visibleMonth,
                    transitionSpec = {
                        directionalVerticalSlide(targetState >= initialState)
                    },
                    label = "cal_month_title"
                ) { ym ->
                    Text(
                        text = "${ym.year}年${ym.monthValue}月",
                        color = MiuixTheme.colorScheme.onSurface,
                        style = TextStyle(
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum"
                        )
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PeriodStepButton(
                        iconRes = LucideR.drawable.lucide_ic_chevron_left,
                        contentDescription = "上个月",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            visibleMonth = visibleMonth.minusMonths(1)
                        }
                    )
                    PeriodStepButton(
                        iconRes = LucideR.drawable.lucide_ic_chevron_right,
                        contentDescription = "下个月",
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            visibleMonth = visibleMonth.plusMonths(1)
                        }
                    )
                }
            }

            // Weekday labels
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdays.forEach { wd ->
                    Text(
                        text = wd,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Animated Month Grid
            AnimatedContent(
                targetState = visibleMonth,
                transitionSpec = {
                    directionalHorizontalSlide(targetState >= initialState)
                },
                label = "cal_month_grid"
            ) { ym ->
                val firstOffset = ym.atDay(1).dayOfWeek.value - 1
                val totalDays = ym.lengthOfMonth()
                val cellCount = if (firstOffset + totalDays <= 35) 35 else 42
                val cells = remember(ym) {
                    List(cellCount) { idx ->
                        val day = idx - firstOffset + 1
                        if (day in 1..totalDays) ym.atDay(day) else null
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    cells.chunked(7).forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            week.forEach { date ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (date != null) {
                                        val isSelected = date == selectedDate
                                        val isToday = date == today
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        isSelected -> dreamColors.accentBlue
                                                        isToday -> dreamColors.accentBlue.copy(alpha = 0.14f)
                                                        else -> Color.Transparent
                                                    }
                                                )
                                                .then(
                                                    if (isToday && !isSelected) {
                                                        Modifier.border(
                                                            1.dp,
                                                            dreamColors.accentBlue.copy(alpha = 0.55f),
                                                            CircleShape
                                                        )
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .clickable {
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedDate = date
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = date.dayOfMonth.toString(),
                                                color = when {
                                                    isSelected -> Color.White
                                                    isToday -> dreamColors.accentBlue
                                                    else -> MiuixTheme.colorScheme.onSurface
                                                },
                                                style = TextStyle(
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSelected || isToday) FontWeight.SemiBold else FontWeight.Normal,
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
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    text = "确定",
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        onConfirm(selectedDate)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun directionalVerticalSlide(forward: Boolean): ContentTransform {
    val direction = if (forward) 1 else -1
    return (slideInVertically(animationSpec = tween(180)) { it * direction / 2 } +
        fadeIn(animationSpec = tween(160)))
        .togetherWith(
            slideOutVertically(animationSpec = tween(160)) { -it * direction / 2 } +
                fadeOut(animationSpec = tween(120))
        )
}

private fun directionalHorizontalSlide(forward: Boolean): ContentTransform {
    val direction = if (forward) 1 else -1
    return (slideInHorizontally(animationSpec = tween(210)) { it * direction / 3 } +
        fadeIn(animationSpec = tween(180)))
        .togetherWith(
            slideOutHorizontally(animationSpec = tween(180)) { -it * direction / 3 } +
                fadeOut(animationSpec = tween(140))
        )
}
