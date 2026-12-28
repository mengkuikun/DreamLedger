package com.dreamledger.app.ui.components.glass

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceAtMost
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.ui.components.onboarding.LocalOnboardingRegistry
import com.dreamledger.app.ui.components.onboarding.OnboardingTarget
import com.dreamledger.app.ui.components.onboarding.onboardingTarget
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tanh

enum class DreamTab(
    val route: String,
    val label: String,
    @DrawableRes val iconRes: Int
) {
    LEDGER("ledger", "账单", LucideR.drawable.lucide_ic_receipt_text),
    STATS("stats", "统计", LucideR.drawable.lucide_ic_chart_pie),
    ASSETS("assets", "资产", LucideR.drawable.lucide_ic_wallet),
    SETTINGS("settings", "设置", LucideR.drawable.lucide_ic_settings)
}

private val LocalLiquidTabScale = compositionLocalOf<() -> Float> { { 1f } }

/**
 * Unified optical glass material shared between the left 4-tab pill and the right '+' orb
 * so both halves of the split floating dock read as a single coherent piece of liquid glass.
 */
private data class DockGlassMaterialSpec(
    val containerColor: Color,
    val fullBlurRadius: Dp,
    val lightBlurRadius: Dp,
    val lensRefractionHeight: Dp,
    val lensRefractionAmount: Dp,
    val solidBorderBrush: Brush
)

private fun resolveDockGlassMaterial(
    effectiveTier: GlassMode,
    isDark: Boolean
): DockGlassMaterialSpec {
    val containerColor = if (isDark) {
        Color(0xFF141414).copy(alpha = if (effectiveTier == GlassMode.FULL_LIQUID) 0.20f else 0.78f)
    } else {
        Color(0xFFFAFAFA).copy(alpha = if (effectiveTier == GlassMode.FULL_LIQUID) 0.22f else 0.84f)
    }
    return DockGlassMaterialSpec(
        containerColor = containerColor,
        fullBlurRadius = 4.dp,
        lightBlurRadius = 10.dp,
        lensRefractionHeight = 20.dp,
        lensRefractionAmount = 24.dp,
        solidBorderBrush = Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (isDark) 0.25f else 0.82f),
                Color.Black.copy(alpha = 0.10f)
            )
        )
    )
}

/**
 * Split Floating Liquid Glass Dock faithfully built on Kyant0/AndroidLiquidGlass 2.0.2
 * and KernelSU / RiseDiary LiquidGlassBottomBar + LiquidGlassButton patterns:
 *
 * - Left: 4-Tab Liquid Glass pill with dual-backdrop combined sampling (`backdrop` + `tabsBackdrop`),
 *   real lens refraction & chromatic aberration over icons/labels, KernelSU-calibrated buoyant
 *   droplet swell (78/56) with symmetric velocity-driven jelly stretch, whole-dock elastic
 *   `panelOffset`, and radial AGSL highlight.
 * - Right: Identical-material circular Liquid Glass '+' action orb supporting:
 *   - Single tap -> Quick-Add editor
 *   - Long press -> Natural-language spoken bookkeeping sheet
 *
 * Gracefully degrades across API 33+ (Full AGSL Lens), API 31-32 (Blur), and API 26-30 (Frosted).
 */
@Composable
fun SplitLiquidGlassDock(
    backdrop: Backdrop,
    selectedTab: DreamTab,
    glassMode: GlassMode,
    onTabSelected: (DreamTab) -> Unit,
    onQuickAddClick: () -> Unit,
    onQuickAddLongClick: () -> Unit,
    hasSettingsUpdateBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tabs = remember { DreamTab.entries }
    val dreamColors = LocalDreamColors.current
    val onboardingRegistry = LocalOnboardingRegistry.current
    val haptic = LocalHapticFeedback.current
    val effectiveTier = resolveEffectiveGlassTier(glassMode)
    val material = remember(effectiveTier, dreamColors.isDark) {
        resolveDockGlassMaterial(effectiveTier, dreamColors.isDark)
    }

    val dockHeight = 64.dp
    val contentColor = if (dreamColors.isDark) Color.White else Color(0xFF111827)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiquidGlassTabBar(
            tabs = tabs,
            selectedIndex = selectedTab.ordinal,
            onTabSelected = { idx, emitHaptic ->
                val target = tabs[idx]
                if (target != selectedTab) {
                    if (emitHaptic) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onTabSelected(target)
                }
            },
            backdrop = backdrop,
            effectiveTier = effectiveTier,
            material = material,
            containerHeight = dockHeight,
            contentColor = contentColor,
            accentColor = dreamColors.accentBlue,
            isDark = dreamColors.isDark,
            hasSettingsUpdateBadge = hasSettingsUpdateBadge,
            modifier = Modifier
                .weight(1f)
                .selectableGroup()
                .onboardingTarget(OnboardingTarget.DOCK_TABS, onboardingRegistry)
        )

        LiquidGlassActionButton(
            backdrop = backdrop,
            effectiveTier = effectiveTier,
            material = material,
            accentColor = dreamColors.accentBlue,
            contentColor = contentColor,
            size = dockHeight,
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onQuickAddClick()
            },
            onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onQuickAddLongClick()
            },
            modifier = Modifier.onboardingTarget(OnboardingTarget.DOCK_QUICK_ADD, onboardingRegistry)
        )
    }
}

@Composable
private fun LiquidGlassTabBar(
    tabs: List<DreamTab>,
    selectedIndex: Int,
    onTabSelected: (index: Int, emitHaptic: Boolean) -> Unit,
    backdrop: Backdrop,
    effectiveTier: GlassMode,
    material: DockGlassMaterialSpec,
    containerHeight: Dp,
    contentColor: Color,
    accentColor: Color,
    isDark: Boolean,
    hasSettingsUpdateBadge: Boolean = false,
    modifier: Modifier = Modifier
) {
    val tabsCount = tabs.size
    val contentPadding = 4.dp
    val selectionHeight = containerHeight - contentPadding * 2
    val capsuleShape = remember { Capsule() }
    val containerColor = material.containerColor

    val tabsBackdrop = rememberLayerBackdrop()
    val combinedSelectionBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val animationScope = rememberCoroutineScope()
    val currentSelectedIndex by rememberUpdatedState(selectedIndex)
    val currentOnTabSelected by rememberUpdatedState(onTabSelected)
    val currentHaptic by rememberUpdatedState(LocalHapticFeedback.current)

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val maxWidthPx = constraints.maxWidth.coerceAtLeast(1).toFloat()
        val tabWidth = with(density) {
            ((maxWidthPx - (contentPadding * 2).toPx()) / tabsCount)
                .coerceAtLeast(1f)
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, maxWidthPx) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / maxWidthPx).fastCoerceIn(-1f, 1f)
                with(density) {
                    5.5.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        var currentIndex by remember { mutableIntStateOf(selectedIndex) }
        var lastHoveredTab by remember { mutableIntStateOf(selectedIndex) }

        val contentPaddingPx = with(density) { contentPadding.toPx() }
        val dampedDragAnimation = remember(animationScope, tabsCount, tabWidth, isLtr, maxWidthPx, contentPaddingPx) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = currentSelectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = { downPos ->
                    lastHoveredTab = currentIndex
                    val rawPos = ((downPos.x - contentPaddingPx) / tabWidth - 0.5f)
                        .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    val touchedValue = if (isLtr) rawPos else (tabsCount - 1) - rawPos
                    if (abs(touchedValue - dragValue) > 0.75f) {
                        syncDragAnchor(touchedValue)
                    }
                },
                onDragStopped = { releaseVel ->
                    val targetIndex = projectFlingTargetTab(
                        currentValue = dragValue,
                        releaseVelocity = releaseVel,
                        tabsCount = tabsCount
                    )
                    currentIndex = targetIndex
                    if (targetIndex != currentSelectedIndex) {
                        // Drag crossing already emitted haptic feedback; avoid double-buzz on lift
                        currentOnTabSelected(targetIndex, false)
                    }
                    animateToValue(targetIndex.toFloat(), initialVelocity = releaseVel)
                    animationScope.launch {
                        // Under-damped elastic dock rebound back to center
                        offsetAnimation.animateTo(0f, spring(0.52f, 280f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount, uptimeMillis ->
                    val nextVal = (dragValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                        .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    updateDragValue(nextVal, uptimeMillis)
                    val hovered = nextVal.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    if (hovered != lastHoveredTab) {
                        lastHoveredTab = hovered
                        currentHaptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    animationScope.launch {
                        val clampedOffset = (offsetAnimation.value + dragAmount.x)
                            .fastCoerceIn(-maxWidthPx, maxWidthPx)
                        offsetAnimation.snapTo(clampedOffset)
                    }
                }
            )
        }

        // Sync only external programmatic tab changes; tap & drag call animateToValue directly
        // so fling releaseVelocity is never canceled by a competing snapshotFlow emission.
        LaunchedEffect(selectedIndex) {
            if (selectedIndex != currentIndex) {
                currentIndex = selectedIndex
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        val interactiveHighlight = remember(animationScope, dampedDragAnimation, tabWidth, isLtr) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        x = if (isLtr) {
                            (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        } else {
                            size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        },
                        y = size.height / 2f
                    )
                },
                intensity = { 0.85f }
            )
        }

        val tabContent: @Composable RowScope.(interactive: Boolean) -> Unit = { interactive ->
            tabs.forEachIndexed { idx, tab ->
                val isSelected = idx == selectedIndex
                val tabScale = LocalLiquidTabScale.current
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(capsuleShape)
                        .let { base ->
                            if (interactive) {
                                base
                                    .semantics { selected = isSelected }
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Tab
                                    ) {
                                        currentIndex = idx
                                        currentOnTabSelected(idx, true)
                                        dampedDragAnimation.animateToValue(idx.toFloat())
                                    }
                            } else {
                                base
                            }
                        }
                        .graphicsLayer {
                            val s = tabScale()
                            scaleX = s
                            scaleY = s
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier.size(width = 26.dp, height = 21.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = if (interactive) tab.label else null,
                            tint = contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                        if (tab == DreamTab.SETTINGS && hasSettingsUpdateBadge) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(6.dp)
                                    .clip(capsuleShape)
                                    .background(Color(0xFFEF4444))
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        color = contentColor,
                        fontSize = 11.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }

        // Common gesture container above Layers A/B/C so PointerEventPass.Initial always receives
        // whole-bar drags in FULL_LIQUID, LIGHT_BLUR, and SOLID tiers alike.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(dampedDragAnimation.wholeBarDragModifier)
                .then(interactiveHighlight.gestureModifier),
            contentAlignment = Alignment.CenterStart
        ) {
            // Layer A: Outer Dock Glass Shell + Interactive Base Tabs
            val outerModifier = Modifier
                .graphicsLayer {
                    translationX = panelOffset
                }
                .let { base ->
                    when (effectiveTier) {
                        GlassMode.FULL_LIQUID -> base.drawBackdrop(
                            backdrop = backdrop,
                            shape = { capsuleShape },
                            effects = {
                                vibrancy()
                                blur(material.fullBlurRadius.toPx())
                                lens(
                                    material.lensRefractionHeight.toPx(),
                                    material.lensRefractionAmount.toPx()
                                )
                            },
                            highlight = { Highlight.Default },
                            shadow = { Shadow.Default },
                            layerBlock = {
                                val progress = dampedDragAnimation.pressProgress
                                val scale = lerp(1f, 1f + 12.dp.toPx() / size.width.coerceAtLeast(1f), progress)
                                scaleX = scale
                                scaleY = scale
                            },
                            onDrawSurface = { drawRect(containerColor) }
                        )
                        GlassMode.LIGHT_BLUR -> base.drawBackdrop(
                            backdrop = backdrop,
                            shape = { capsuleShape },
                            effects = { blur(material.lightBlurRadius.toPx()) },
                            highlight = { Highlight.Ambient },
                            shadow = { Shadow.Default },
                            onDrawSurface = { drawRect(containerColor) }
                        )
                        GlassMode.SOLID -> base
                            .shadow(10.dp, capsuleShape, clip = false)
                            .clip(capsuleShape)
                            .background(containerColor)
                            .border(0.8.dp, material.solidBorderBrush, capsuleShape)
                    }
                }
                .then(interactiveHighlight.modifier)
                .height(containerHeight)
                .fillMaxWidth()
                .padding(contentPadding)

            Row(
                modifier = outerModifier,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabContent(true)
            }

            // Layer B: Hidden Non-Interactive Accented Sampling Source (`tabsBackdrop`) for Lens Refraction.
            // CRITICAL: `interactive = false` ensures this `alpha(0f)` sibling NEVER intercepts touches!
            if (effectiveTier == GlassMode.FULL_LIQUID) {
                CompositionLocalProvider(
                    LocalLiquidTabScale provides {
                        lerp(1f, 1.15f, dampedDragAnimation.pressProgress)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .clearAndSetSemantics {}
                            .alpha(0f)
                            .layerBackdrop(tabsBackdrop)
                            .graphicsLayer {
                                translationX = panelOffset
                            }
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { capsuleShape },
                                effects = {
                                    vibrancy()
                                    blur(material.fullBlurRadius.toPx())
                                    lens(
                                        material.lensRefractionHeight.toPx(),
                                        material.lensRefractionAmount.toPx()
                                    )
                                },
                                layerBlock = {
                                    val progress = dampedDragAnimation.pressProgress
                                    val scale = lerp(1f, 1f + 12.dp.toPx() / size.width.coerceAtLeast(1f), progress)
                                    scaleX = scale
                                    scaleY = scale
                                },
                                onDrawSurface = { drawRect(containerColor) }
                            )
                            .then(interactiveHighlight.modifier)
                            .height(containerHeight)
                            .fillMaxWidth()
                            .padding(contentPadding)
                            .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        tabContent(false)
                    }
                }
            }

            // Layer C: Floating Refracting Jelly-Lens Indicator Pill (inertial overshoot + symmetric brake rebound)
            val selectionModifier = Modifier
                .padding(horizontal = contentPadding)
                .graphicsLayer {
                    // Soft-clamp outer overshoot to ±0.14 tab widths so forward momentum feels lively
                    // without colliding into the right '+' orb across the 12dp split gap
                    val visualPos = dampedDragAnimation.value.fastCoerceIn(-0.14f, (tabsCount - 1) + 0.14f)
                    translationX = if (isLtr) {
                        visualPos * tabWidth + panelOffset
                    } else {
                        size.width - (visualPos + 1f) * tabWidth + panelOffset
                    }
                }
                .let { base ->
                    if (effectiveTier == GlassMode.FULL_LIQUID) {
                        base.drawBackdrop(
                            backdrop = combinedSelectionBackdrop,
                            shape = { capsuleShape },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                lens(
                                    refractionHeight = 10.dp.toPx() * progress,
                                    refractionAmount = 14.dp.toPx() * progress,
                                    depthEffect = false,
                                    chromaticAberration = true
                                )
                            },
                            highlight = {
                                val progress = dampedDragAnimation.pressProgress
                                Highlight.Default.copy(alpha = progress)
                            },
                            shadow = {
                                val progress = dampedDragAnimation.pressProgress
                                Shadow(alpha = progress)
                            },
                            innerShadow = {
                                val progress = dampedDragAnimation.pressProgress
                                InnerShadow(
                                    radius = 8.dp * progress,
                                    alpha = progress
                                )
                            },
                            layerBlock = {
                                val (sx, sy) = computeSymmetricJellyScale(
                                    pos = dampedDragAnimation.value,
                                    maxIndex = (tabsCount - 1).toFloat(),
                                    baseScaleX = dampedDragAnimation.scaleX,
                                    baseScaleY = dampedDragAnimation.scaleY,
                                    stretch = dampedDragAnimation.stretch
                                )
                                scaleX = sx
                                scaleY = sy
                            },
                            onDrawBehind = {
                                drawRect(Color.Transparent, blendMode = BlendMode.Clear)
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress
                                drawRect(
                                    if (isDark) Color.White.copy(alpha = 0.14f)
                                    else Color.Black.copy(alpha = 0.08f),
                                    alpha = 1f - progress
                                )
                                drawRect(Color.Black.copy(alpha = 0.03f * progress))
                            }
                        )
                    } else {
                        // Symmetric inertial jelly fallback pill for LIGHT_BLUR / SOLID / API < 33
                        base
                            .graphicsLayer {
                                val (sx, sy) = computeSymmetricJellyScale(
                                    pos = dampedDragAnimation.value,
                                    maxIndex = (tabsCount - 1).toFloat(),
                                    baseScaleX = dampedDragAnimation.scaleX,
                                    baseScaleY = dampedDragAnimation.scaleY,
                                    stretch = dampedDragAnimation.stretch
                                )
                                scaleX = sx
                                scaleY = sy
                            }
                            .clip(capsuleShape)
                            .background(
                                if (isDark) accentColor.copy(alpha = 0.22f)
                                else accentColor.copy(alpha = 0.14f)
                            )
                            .border(
                                width = 0.8.dp,
                                color = accentColor.copy(alpha = 0.35f),
                                shape = capsuleShape
                            )
                    }
                }
                .height(selectionHeight)
                .fillMaxWidth(1f / tabsCount)

            Box(modifier = selectionModifier)
        }
    }
}

/**
 * Projects a finger fling onto the intended destination tab using release velocity so a quick
 * horizontal flick carries forward inertia into the neighboring tab instead of snapping back.
 */
internal fun projectFlingTargetTab(
    currentValue: Float,
    releaseVelocity: Float,
    tabsCount: Int
): Int {
    val inertiaOffset = (releaseVelocity * 0.09f).fastCoerceIn(-0.65f, 0.65f)
    return (currentValue + inertiaOffset).fastRoundToInt().fastCoerceIn(0, (tabsCount - 1).coerceAtLeast(0))
}

/**
 * Computes strictly left/right-symmetric area-preserving jelly scale from an under-damped
 * `stretch` spring:
 * - `stretch > 0` during motion (either left or right): stretches horizontally (`scaleX ↑`) and
 *   squashes vertically (`scaleY ↓`).
 * - `stretch < 0` on arrival braking overshoot: compresses horizontally (`scaleX ↓`) and pops
 *   vertically (`scaleY ↑`) for lively jelly rebound!
 */
internal fun computeSymmetricJellyScale(
    pos: Float,
    maxIndex: Float,
    baseScaleX: Float,
    baseScaleY: Float,
    stretch: Float
): Pair<Float, Float> {
    val clampedStretch = stretch.fastCoerceIn(-0.14f, 0.26f)
    val edgeMargin = 0.30f
    val edgeProximity = when {
        maxIndex <= 0f -> 1f
        pos < edgeMargin -> (edgeMargin - pos) / edgeMargin
        pos > maxIndex - edgeMargin -> (pos - (maxIndex - edgeMargin)) / edgeMargin
        else -> 0f
    }.fastCoerceIn(0f, 1f)
    val baseEdgeGuard = lerp(1f, 0.90f, edgeProximity)
    // Only tame positive horizontal stretch at outer edges; keep full braking squash (< 0) everywhere!
    val stretchEdgeGuard = if (clampedStretch > 0f) lerp(1f, 0.60f, edgeProximity) else 1f
    val dampedBaseX = lerp(1f, baseScaleX, baseEdgeGuard)
    val sx = dampedBaseX * (1f + clampedStretch * stretchEdgeGuard)
    val sy = baseScaleY * (1f - clampedStretch * 0.45f)
    return sx to sy
}

/**
 * Matching standalone circular Liquid Glass '+' action orb.
 * Uses the exact same `DockGlassMaterialSpec` optics as `LiquidGlassTabBar` so both pieces look
 * cut from one sheet of liquid glass; visual CTA hierarchy comes purely from the accent '+' glyph.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LiquidGlassActionButton(
    backdrop: Backdrop,
    effectiveTier: GlassMode,
    material: DockGlassMaterialSpec,
    accentColor: Color,
    contentColor: Color,
    size: Dp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val capsuleShape = remember { Capsule() }
    val animationScope = rememberCoroutineScope()
    val pressExpansion = 3.dp

    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(
            animationScope = animationScope,
            intensity = { 0.55f },
            radiusMultiplier = { 1.15f }
        )
    }

    val buttonModifier = modifier
        .size(size)
        .let { base ->
            when (effectiveTier) {
                GlassMode.FULL_LIQUID -> base.drawBackdrop(
                    backdrop = backdrop,
                    shape = { capsuleShape },
                    effects = {
                        vibrancy()
                        blur(material.fullBlurRadius.toPx())
                        lens(
                            material.lensRefractionHeight.toPx(),
                            material.lensRefractionAmount.toPx()
                        )
                    },
                    highlight = { Highlight.Default },
                    shadow = { Shadow.Default },
                    layerBlock = {
                        val w = this.size.width
                        val h = this.size.height
                        if (w > 0f && h > 0f) {
                            val progress = interactiveHighlight.pressProgress
                            val baseScale = lerp(1f, 1f + pressExpansion.toPx() / h, progress)
                            val maxOffset = this.size.minDimension
                            val offset = interactiveHighlight.offset
                            if (maxOffset > 0f) {
                                translationX = maxOffset * tanh(0.055f * offset.x / maxOffset)
                                translationY = maxOffset * tanh(0.055f * offset.y / maxOffset)
                            }
                            val maxDragScale = pressExpansion.toPx() / h
                            val angle = atan2(offset.y, offset.x)
                            scaleX = baseScale + maxDragScale * abs(cos(angle) * offset.x / this.size.maxDimension) * (w / h).fastCoerceAtMost(1f)
                            scaleY = baseScale + maxDragScale * abs(sin(angle) * offset.y / this.size.maxDimension) * (h / w).fastCoerceAtMost(1f)
                        }
                    },
                    onDrawSurface = { drawRect(material.containerColor) }
                )
                GlassMode.LIGHT_BLUR -> base
                    .graphicsLayer {
                        val s = lerp(1f, 1.05f, interactiveHighlight.pressProgress)
                        scaleX = s
                        scaleY = s
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { capsuleShape },
                        effects = { blur(material.lightBlurRadius.toPx()) },
                        highlight = { Highlight.Ambient },
                        shadow = { Shadow.Default },
                        onDrawSurface = { drawRect(material.containerColor) }
                    )
                GlassMode.SOLID -> base
                    .graphicsLayer {
                        val s = lerp(1f, 1.05f, interactiveHighlight.pressProgress)
                        scaleX = s
                        scaleY = s
                    }
                    .shadow(10.dp, capsuleShape, clip = false)
                    .clip(capsuleShape)
                    .background(material.containerColor)
                    .border(0.8.dp, material.solidBorderBrush, capsuleShape)
            }
        }
        .clip(capsuleShape)
        .combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick
        )
        .then(interactiveHighlight.modifier)
        .then(interactiveHighlight.gestureModifier)

    Box(
        modifier = buttonModifier,
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(LucideR.drawable.lucide_ic_plus),
            contentDescription = "记一笔（长按口语记账）",
            tint = accentColor,
            modifier = Modifier.size(26.dp)
        )
        // Subtle top-right spark dot hinting long-press natural-language smart entry
        Icon(
            painter = painterResource(LucideR.drawable.lucide_ic_sparkles),
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.42f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 12.dp, end = 12.dp)
                .size(10.dp)
        )
    }
}
