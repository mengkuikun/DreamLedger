package com.dreamledger.app.ui.components.onboarding

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.ui.components.glass.DreamTab
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

data class OnboardingStepSpec(
    val id: String,
    val requiredTab: DreamTab,
    val target: OnboardingTarget?,
    val title: String,
    val description: String,
    @DrawableRes val iconRes: Int,
    val isCapsuleCutout: Boolean = false
)

data class SpotlightCutout(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cornerRadiusPx: Float
)

val DreamOnboardingSteps: List<OnboardingStepSpec> = listOf(
    OnboardingStepSpec(
        id = "welcome",
        requiredTab = DreamTab.LEDGER,
        target = null,
        title = "欢迎使用「夢账」",
        description = "原生 120/144Hz 高刷与液态玻璃记账体验。花 30 秒了解一下最实用的隐藏交互吧！",
        iconRes = LucideR.drawable.lucide_ic_sparkles
    ),
    OnboardingStepSpec(
        id = "ledger_period",
        requiredTab = DreamTab.LEDGER,
        target = OnboardingTarget.LEDGER_PERIOD_BAR,
        title = "按月翻页与快速跳转",
        description = "点按年月胶囊可快速选择任意年份与月份；右侧搜索按钮可随时按备注、分类或账户筛选流水。",
        iconRes = LucideR.drawable.lucide_ic_compass,
        isCapsuleCutout = true
    ),
    OnboardingStepSpec(
        id = "dock_tabs",
        requiredTab = DreamTab.LEDGER,
        target = OnboardingTarget.DOCK_TABS,
        title = "可拖拽的液态玻璃底栏",
        description = "不仅支持点击切换，还可以直接按住底栏左右拖拽或快速甩动，体验实时折射与对称果冻回弹。",
        iconRes = LucideR.drawable.lucide_ic_layers,
        isCapsuleCutout = true
    ),
    OnboardingStepSpec(
        id = "dock_quick_add",
        requiredTab = DreamTab.LEDGER,
        target = OnboardingTarget.DOCK_QUICK_ADD,
        title = "单点精记 · 长按口语多笔",
        description = "单击「+」使用计算器精准记账；长按「+」呼出离线口语引擎，一句话记多笔还能原地微调！",
        iconRes = LucideR.drawable.lucide_ic_plus,
        isCapsuleCutout = true
    ),
    OnboardingStepSpec(
        id = "assets_wallet",
        requiredTab = DreamTab.ASSETS,
        target = OnboardingTarget.ASSETS_WALLET_DECK,
        title = "实体卡包 · 3D 循环切卡",
        description = "滑动或轻点后方卡缘即可循环翻牌切换账户，支持上下/左右一键切换方向，下方实时展示快捷操作与最近 3 笔流水；点右上角可切换分组列表。",
        iconRes = LucideR.drawable.lucide_ic_wallet_cards
    ),
    OnboardingStepSpec(
        id = "settings_sync",
        requiredTab = DreamTab.SETTINGS,
        target = OnboardingTarget.SETTINGS_DATA_CARD,
        title = "账单导入与加密备份",
        description = "支持离线导入微信/支付宝对账单（自动学习商户分类并支持整批撤销）、本地 JSON 与 WebDAV 云同步，还可随时加载或无损撤回演示数据。",
        iconRes = LucideR.drawable.lucide_ic_shield_check
    )
)

/**
 * Computes a viewport-safe spotlight cutout. Tall sections (like the Settings backup card or
 * Wallet deck) are capped to 44% of viewport height so the tooltip card is guaranteed unobstructed
 * vertical room and can NEVER overlap the highlighted content.
 */
fun computeSpotlightCutout(
    targetRect: Rect?,
    paddingPx: Float,
    containerWidth: Float,
    containerHeight: Float,
    defaultCornerPx: Float,
    isCapsule: Boolean
): SpotlightCutout? {
    if (targetRect == null || containerWidth <= 0f || containerHeight <= 0f) return null
    val left = (targetRect.left - paddingPx).coerceIn(0f, containerWidth)
    val top = (targetRect.top - paddingPx).coerceIn(0f, containerHeight)
    val right = (targetRect.right + paddingPx).coerceIn(left, containerWidth)
    val maxAllowedHeight = containerHeight * 0.44f
    val rawBottom = (targetRect.bottom + paddingPx).coerceIn(top, containerHeight)
    val bottom = minOf(rawBottom, top + maxAllowedHeight).coerceIn(top, containerHeight)
    val width = (right - left).coerceAtLeast(1f)
    val height = (bottom - top).coerceAtLeast(1f)
    val corner = if (isCapsule) {
        minOf(width, height) / 2f
    } else {
        defaultCornerPx.coerceAtMost(minOf(width, height) / 2f)
    }
    return SpotlightCutout(left = left, top = top, width = width, height = height, cornerRadiusPx = corner)
}

/**
 * Decides whether the tooltip card should float above the spotlight cutout (true) or below it (false)
 * by comparing actual available vertical clearance above vs. below the cutout.
 */
fun shouldPlaceTooltipAbove(cutout: SpotlightCutout?, containerHeight: Float): Boolean {
    if (cutout == null || containerHeight <= 0f) return false
    val spaceAbove = cutout.top
    val spaceBelow = (containerHeight - (cutout.top + cutout.height)).coerceAtLeast(0f)
    return spaceAbove > spaceBelow
}

/**
 * Computes the exact top-Y coordinate (in pixels) for the floating tooltip card so it smoothly
 * glides with spring physics and never overlaps the spotlight cutout or system bars.
 */
fun computeTooltipTopY(
    cutout: SpotlightCutout?,
    tooltipHeightPx: Float,
    containerHeightPx: Float,
    safeTopPx: Float,
    safeBottomPx: Float,
    gapPx: Float
): Float {
    val usableTop = safeTopPx
    val usableBottom = (containerHeightPx - safeBottomPx - tooltipHeightPx).coerceAtLeast(usableTop)
    if (cutout == null) {
        return ((containerHeightPx - tooltipHeightPx) * 0.5f).coerceIn(usableTop, usableBottom)
    }
    val placeAbove = shouldPlaceTooltipAbove(cutout, containerHeightPx)
    val preferred = if (placeAbove) {
        cutout.top - gapPx - tooltipHeightPx
    } else {
        cutout.top + cutout.height + gapPx
    }
    return preferred.coerceIn(usableTop, usableBottom)
}

/**
 * Zero-dependency TiYu-inspired spotlight onboarding overlay:
 * - Preserves the previous spotlight cutout during cross-tab transitions so the cutout NEVER
 *   collapses to zero width between tabs.
 * - Continuously spring-glides both the spotlight ring AND the floating tooltip card Y-position.
 * - Automatically notifies the host when a step requires scrolling a target into view.
 */
@Composable
fun SpotlightOnboardingOverlay(
    visible: Boolean,
    registry: OnboardingAnchorRegistry,
    onRequestTab: (DreamTab) -> Unit,
    onPrepareStep: (OnboardingStepSpec) -> Unit = {},
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!visible) return

    val steps = DreamOnboardingSteps
    var stepIndex by remember { mutableIntStateOf(0) }
    val step = steps[stepIndex.coerceIn(0, steps.lastIndex)]
    val density = LocalDensity.current
    val accentColor = MiuixTheme.colorScheme.primary

    var lastValidCutout by remember { mutableStateOf<SpotlightCutout?>(null) }
    var measuredTooltipHeightPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(step.id) {
        onRequestTab(step.requiredTab)
        onPrepareStep(step)
        if (step.target == null) {
            lastValidCutout = null
        }
    }

    BackHandler(enabled = true) {
        if (stepIndex > 0) {
            stepIndex--
        } else {
            onFinish()
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        val rootWidthPx = with(density) { maxWidth.toPx() }
        val rootHeightPx = with(density) { maxHeight.toPx() }
        val paddingPx = with(density) { 8.dp.toPx() }
        val defaultCornerPx = with(density) { 20.dp.toPx() }
        val safeTopPx = with(density) { 52.dp.toPx() }
        val safeBottomPx = with(density) { 44.dp.toPx() }
        val gapPx = with(density) { 18.dp.toPx() }
        val fallbackTooltipHeightPx = with(density) { 196.dp.toPx() }

        val targetRect = step.target?.let { registry.get(it) }
        val measuredCutout = computeSpotlightCutout(
            targetRect = targetRect,
            paddingPx = paddingPx,
            containerWidth = rootWidthPx,
            containerHeight = rootHeightPx,
            defaultCornerPx = defaultCornerPx,
            isCapsule = step.isCapsuleCutout
        )

        // Retain previous cutout briefly during cross-tab layout so spotlight glides cleanly with zero flash
        val effectiveCutout = when {
            step.target == null -> null
            measuredCutout != null -> {
                lastValidCutout = measuredCutout
                measuredCutout
            }
            else -> lastValidCutout
        }

        val heroSpring = spring<Float>(dampingRatio = 0.86f, stiffness = 260f)
        val hasCutout = effectiveCutout != null
        val animLeft by animateFloatAsState(
            targetValue = effectiveCutout?.left ?: (rootWidthPx * 0.5f),
            animationSpec = heroSpring,
            label = "spot_l"
        )
        val animTop by animateFloatAsState(
            targetValue = effectiveCutout?.top ?: (rootHeightPx * 0.5f),
            animationSpec = heroSpring,
            label = "spot_t"
        )
        val animWidth by animateFloatAsState(
            targetValue = effectiveCutout?.width ?: 0f,
            animationSpec = heroSpring,
            label = "spot_w"
        )
        val animHeight by animateFloatAsState(
            targetValue = effectiveCutout?.height ?: 0f,
            animationSpec = heroSpring,
            label = "spot_h"
        )
        val animCorner by animateFloatAsState(
            targetValue = effectiveCutout?.cornerRadiusPx ?: defaultCornerPx,
            animationSpec = heroSpring,
            label = "spot_c"
        )
        val ringAlpha by animateFloatAsState(
            targetValue = if (hasCutout) 0.92f else 0f,
            animationSpec = tween(220),
            label = "spot_ring"
        )

        // Offscreen Canvas dark scrim with BlendMode.Clear cutout + crisp glowing rim
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.72f))
            if (animWidth > 2f && animHeight > 2f) {
                val topLeft = Offset(animLeft, animTop)
                val rectSize = Size(animWidth, animHeight)
                val radius = CornerRadius(animCorner, animCorner)
                drawRoundRect(
                    color = Color.Transparent,
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = radius,
                    blendMode = BlendMode.Clear
                )
                drawRoundRect(
                    color = accentColor.copy(alpha = ringAlpha),
                    topLeft = topLeft,
                    size = rectSize,
                    cornerRadius = radius,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Smooth continuous spring-gliding Y position for the tooltip card
        val tooltipHeightPx = if (measuredTooltipHeightPx > 0) {
            measuredTooltipHeightPx.toFloat()
        } else {
            fallbackTooltipHeightPx
        }
        val targetTooltipY = computeTooltipTopY(
            cutout = effectiveCutout,
            tooltipHeightPx = tooltipHeightPx,
            containerHeightPx = rootHeightPx,
            safeTopPx = safeTopPx,
            safeBottomPx = safeBottomPx,
            gapPx = gapPx
        )
        val animTooltipY by animateFloatAsState(
            targetValue = targetTooltipY,
            animationSpec = heroSpring,
            label = "tooltip_y"
        )

        val cardShape = RoundedRectangle(24.dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .graphicsLayer { translationY = animTooltipY }
                .onSizeChanged { size ->
                    if (size.height > 0) measuredTooltipHeightPx = size.height
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .border(
                        width = 0.85.dp,
                        color = accentColor.copy(alpha = 0.28f),
                        shape = cardShape
                    )
                    .animateContentSize(animationSpec = spring(dampingRatio = 0.86f, stiffness = 340f))
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AnimatedContent(
                    targetState = stepIndex,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "onboarding_copy"
                ) { idx ->
                    val activeStep = steps[idx]
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(RoundedRectangle(12.dp))
                                        .background(accentColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        painter = painterResource(activeStep.iconRes),
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = activeStep.title,
                                    color = MiuixTheme.colorScheme.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Text(
                                text = "跳过",
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(Capsule())
                                    .clickable(onClick = onFinish)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }

                        Text(
                            text = activeStep.description,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }
                }

                // Stable footer with step dots + Back/Next controls (never jumps when text changes)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        steps.indices.forEach { dotIdx ->
                            val active = dotIdx == stepIndex
                            val dotWidth by animateFloatAsState(
                                targetValue = if (active) 18f else 6f,
                                animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f),
                                label = "dot_$dotIdx"
                            )
                            Box(
                                modifier = Modifier
                                    .height(6.dp)
                                    .width(dotWidth.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (active) accentColor
                                        else MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.25f)
                                    )
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (stepIndex > 0) {
                            TextButton(
                                text = "上一步",
                                onClick = { stepIndex = (stepIndex - 1).coerceAtLeast(0) },
                                modifier = Modifier.heightIn(min = 40.dp)
                            )
                        }
                        TextButton(
                            text = if (stepIndex == steps.lastIndex) "开始记账" else "下一步",
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                if (stepIndex < steps.lastIndex) {
                                    stepIndex++
                                } else {
                                    onFinish()
                                }
                            },
                            modifier = Modifier.heightIn(min = 40.dp)
                        )
                    }
                }
            }
        }
    }
}
