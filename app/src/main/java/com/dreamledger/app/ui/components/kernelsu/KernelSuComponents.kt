package com.dreamledger.app.ui.components.kernelsu

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dreamledger.app.domain.model.BudgetAlertLevel
import com.dreamledger.app.domain.model.MonthlyBudgetProgress
import com.dreamledger.app.domain.util.MoneyFormatter
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * Authentic KernelSU / HyperOS tonal Hero status card:
 * - Derives surface tones from [MiuixTheme.colorScheme] (automatically honoring Monet dynamic color)
 *   rather than garish hardcoded high-saturation gradients.
 * - Uses Miuix's native 3D [PressFeedbackType.Tilt] card physics for tactile flagship feel.
 * - Features a soft radial corner glow, crisp 0.85dp specular top rim highlight, and a subtle
 *   large-scale Lucide watermark icon in the bottom-right corner.
 */
@Composable
fun HeroStatusCard(
    title: String,
    primaryValue: String,
    statusLabel: String,
    @DrawableRes iconRes: Int,
    modifier: Modifier = Modifier,
    toneAccent: Color? = null,
    onClick: (() -> Unit)? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    footerContent: (@Composable () -> Unit)? = null
) {
    val dreamColors = LocalDreamColors.current
    val colorScheme = MiuixTheme.colorScheme
    val isDark = dreamColors.isDark
    val effectiveAccent = toneAccent ?: colorScheme.primary

    // Restrained HyperOS / KernelSU low-saturation tonal surface blended with Monet primaryContainer
    val containerBase = if (toneAccent != null) {
        lerp(
            colorScheme.surfaceContainer,
            toneAccent,
            if (isDark) 0.17f else 0.10f
        )
    } else {
        lerp(
            colorScheme.surfaceContainer,
            colorScheme.primaryContainer,
            if (isDark) 0.55f else 0.72f
        )
    }

    val titleColor = colorScheme.onSurfaceVariantSummary
    val valueColor = colorScheme.onSurface
    val pillBg = effectiveAccent.copy(alpha = if (isDark) 0.22f else 0.13f)
    val pillContentColor = if (isDark) {
        lerp(effectiveAccent, Color.White, 0.35f)
    } else {
        lerp(effectiveAccent, Color.Black, 0.12f)
    }
    val rimBorderBrush = Brush.verticalGradient(
        colors = listOf(
            Color.White.copy(alpha = if (isDark) 0.18f else 0.85f),
            effectiveAccent.copy(alpha = if (isDark) 0.10f else 0.12f)
        )
    )
    val cardShape = RoundedRectangle(22.dp)

    val cardBody: @Composable ColumnScope.() -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(cardShape)
                .border(0.85.dp, rimBorderBrush, cardShape)
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                effectiveAccent.copy(alpha = if (isDark) 0.20f else 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.12f),
                            radius = size.maxDimension * 0.78f
                        )
                    )
                }
        ) {
            // Signature KernelSU-style low-opacity watermark icon anchored bottom-right
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = effectiveAccent.copy(alpha = if (isDark) 0.11f else 0.08f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 12.dp, y = 14.dp)
                    .size(102.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .clip(Capsule())
                            .background(pillBg)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(pillContentColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = statusLabel,
                            color = pillContentColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (trailingAction != null) {
                        trailingAction()
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = title,
                    color = titleColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = primaryValue,
                    color = valueColor,
                    style = TextStyle(
                        fontSize = 33.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.6).sp,
                        fontFeatureSettings = "tnum"
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (footerContent != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    footerContent()
                }
            }
        }
    }

    if (onClick != null) {
        Card(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(color = containerBase),
            pressFeedbackType = PressFeedbackType.Tilt,
            showIndication = true,
            onClick = onClick,
            content = cardBody
        )
    } else {
        Card(
            modifier = modifier.fillMaxWidth(),
            cornerRadius = 22.dp,
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(color = containerBase),
            content = cardBody
        )
    }
}

/**
 * Embedded Miuix capsule progress strip displaying monthly budget utilization inside the Hero card.
 */
@Composable
fun MonthlyBudgetHeroFooter(
    budget: MonthlyBudgetProgress,
    currencySymbol: String,
    privacyMaskEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val dreamColors = LocalDreamColors.current
    val indicatorColor = when (budget.alertLevel) {
        BudgetAlertLevel.HEALTHY -> dreamColors.income
        BudgetAlertLevel.WARNING -> Color(0xFFF59E0B)
        BudgetAlertLevel.EXCEEDED -> dreamColors.expense
    }
    val trackColor = indicatorColor.copy(alpha = if (dreamColors.isDark) 0.22f else 0.16f)

    val statusText = if (privacyMaskEnabled) {
        "预算已用 ${budget.percentageInt}% · 隐私隐藏中"
    } else if (budget.remainingCents >= 0L) {
        if (budget.isPastMonth) {
            "当月预算结余 ${MoneyFormatter.formatCompactCents(budget.remainingCents, currencySymbol)}"
        } else {
            "剩余 ${MoneyFormatter.formatCompactCents(budget.remainingCents, currencySymbol)} · 日均可用 ${
                MoneyFormatter.formatCompactCents(budget.dailyAllowanceCents, currencySymbol)
            }"
        }
    } else {
        "已超支 ${MoneyFormatter.formatCompactCents(-budget.remainingCents, currencySymbol)}"
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusText,
                color = if (budget.alertLevel == BudgetAlertLevel.EXCEEDED) {
                    dreamColors.expense
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${budget.percentageInt}%",
                color = indicatorColor,
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                )
            )
        }
        LinearProgressIndicator(
            progress = budget.progressRatio,
            colors = ProgressIndicatorDefaults.progressIndicatorColors(
                foregroundColor = indicatorColor,
                backgroundColor = trackColor
            ),
            height = 6.dp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * KernelSU-style paired compact metric cards sitting cleanly beneath the Hero card,
 * upgraded with Miuix native [PressFeedbackType.Sink] tactile bounce when clickable.
 */
@Composable
fun MetricPairCards(
    leftTitle: String,
    leftValue: String,
    leftAccent: Color,
    @DrawableRes leftIconRes: Int,
    rightTitle: String,
    rightValue: String,
    rightAccent: Color,
    @DrawableRes rightIconRes: Int,
    modifier: Modifier = Modifier,
    onLeftClick: (() -> Unit)? = null,
    onRightClick: (() -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SingleMetricCard(
            title = leftTitle,
            value = leftValue,
            accent = leftAccent,
            iconRes = leftIconRes,
            onClick = onLeftClick,
            modifier = Modifier.weight(1f)
        )
        SingleMetricCard(
            title = rightTitle,
            value = rightValue,
            accent = rightAccent,
            iconRes = rightIconRes,
            onClick = onRightClick,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SingleMetricCard(
    title: String,
    value: String,
    accent: Color,
    @DrawableRes iconRes: Int,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val content: @Composable ColumnScope.() -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedRectangle(9.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = title,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = value,
            color = MiuixTheme.colorScheme.onSurface,
            style = TextStyle(
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }

    if (onClick != null) {
        Card(
            modifier = modifier,
            cornerRadius = 18.dp,
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer
            ),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            pressFeedbackType = PressFeedbackType.Sink,
            showIndication = true,
            onClick = onClick,
            content = content
        )
    } else {
        Card(
            modifier = modifier,
            cornerRadius = 18.dp,
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer
            ),
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            content = content
        )
    }
}

@Composable
fun DreamSectionCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    insideMargin: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = cornerRadius,
        insideMargin = insideMargin,
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surfaceContainer
        ),
        content = content
    )
}

@Composable
fun CategoryIconBadge(
    @DrawableRes iconRes: Int,
    accentColor: Color,
    size: Dp = 40.dp,
    iconSize: Dp = 19.dp,
    cornerRadius: Dp = 13.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedRectangle(cornerRadius))
            .background(accentColor.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
fun DreamSectionHeader(
    title: String,
    trailingText: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = TextStyle(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}
