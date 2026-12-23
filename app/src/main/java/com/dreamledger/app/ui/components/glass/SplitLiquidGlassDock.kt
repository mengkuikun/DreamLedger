package com.dreamledger.app.ui.components.glass

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.kyant.backdrop.Backdrop
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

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

/**
 * Split Floating Liquid Glass Dock:
 * - Left: 4-tab Liquid Glass capsule with spring + drag jelly-stretch sliding indicator.
 * - Right: Standalone circular Liquid Glass '+' quick-add button.
 *
 * Strictly budgeted at 2 glass instances total; all animation values are consumed inside
 * graphicsLayer to guarantee zero recompositions during 120Hz / 144Hz interaction.
 */
@Composable
fun SplitLiquidGlassDock(
    backdrop: Backdrop,
    selectedTab: DreamTab,
    glassMode: GlassMode,
    onTabSelected: (DreamTab) -> Unit,
    onQuickAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = remember { DreamTab.entries }
    val selectedIndex = selectedTab.ordinal
    val dreamColors = LocalDreamColors.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val indicatorFraction = remember { Animatable(selectedIndex.toFloat()) }
    val dockPressScale = remember { Animatable(1f) }
    val addButtonScale = remember { Animatable(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var lastHapticTab by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex, isDragging) {
        if (!isDragging) {
            indicatorFraction.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = spring(
                    dampingRatio = 0.72f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            lastHapticTab = selectedIndex
        }
    }

    val capsuleShape = remember { Capsule() }
    val dockHeight = 64.dp

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: 4-Tab Liquid Glass Pill (Instance #1)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(dockHeight)
                .graphicsLayer {
                    val s = dockPressScale.value
                    scaleX = s
                    scaleY = s
                }
        ) {
            val density = LocalDensity.current
            val innerPadPx = with(density) { 5.dp.toPx() }
            val totalWidthPx = with(density) { maxWidth.toPx() }
            val usableWidthPx = (totalWidthPx - innerPadPx * 2f).coerceAtLeast(1f)
            val tabWidthPx = usableWidthPx / tabs.size
            val tabWidthDp = with(density) { tabWidthPx.toDp() }

            // Background-only Liquid Glass sampling layer
            LiquidGlassBackdropLayer(
                backdrop = backdrop,
                shape = capsuleShape,
                glassMode = glassMode,
                surfaceTint = dreamColors.glassSurfaceLightTint,
                blurRadius = 6.dp,
                refractionHeight = 16.dp,
                refractionAmount = 34.dp,
                modifier = Modifier.matchParentSize()
            )

            // Sliding jelly-stretch highlight lens capsule (pure graphicsLayer, 0 recompositions)
            val pillSurfaceColor = if (dreamColors.isDark) {
                Color(0x38FFFFFF)
            } else {
                Color(0xCCFFFFFF)
            }
            val pillBorderColor = if (dreamColors.isDark) {
                Color(0x52FFFFFF)
            } else {
                Color(0xF2FFFFFF)
            }

            Box(
                modifier = Modifier
                    .padding(5.dp)
                    .width(tabWidthDp)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val frac = indicatorFraction.value
                        val nearest = frac.roundToInt().toFloat()
                        val dist = abs(frac - nearest).coerceIn(0f, 0.5f) * 2f
                        // Smoothstep jelly stretch while travelling between tabs
                        val smoothStretch = dist * dist * (3f - 2f * dist)
                        val dragBoost = if (isDragging) 0.08f else 0f
                        translationX = frac * tabWidthPx
                        scaleX = 1f + smoothStretch * 0.14f + dragBoost
                        scaleY = 1f - smoothStretch * 0.05f + (if (isDragging) 0.04f else 0f)
                    }
                    .clip(capsuleShape)
                    .background(pillSurfaceColor)
                    .border(
                        width = 0.8.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(pillBorderColor, Color.Transparent)
                        ),
                        shape = capsuleShape
                    )
            )

            // Interactive Tab Foreground (sibling to glass layer -> razor-sharp icons & labels)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp)
                    .pointerInput(tabs.size, tabWidthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                isDragging = true
                                scope.launch {
                                    dockPressScale.animateTo(
                                        1.028f,
                                        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium)
                                    )
                                }
                            },
                            onDragEnd = {
                                isDragging = false
                                val targetIdx = indicatorFraction.value
                                    .roundToInt()
                                    .coerceIn(0, tabs.lastIndex)
                                scope.launch {
                                    dockPressScale.animateTo(
                                        1f,
                                        spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                                    )
                                }
                                if (targetIdx != selectedIndex) {
                                    onTabSelected(tabs[targetIdx])
                                } else {
                                    scope.launch {
                                        indicatorFraction.animateTo(
                                            targetIdx.toFloat(),
                                            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                scope.launch {
                                    dockPressScale.animateTo(1f)
                                    indicatorFraction.animateTo(selectedIndex.toFloat())
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val nextFrac = (indicatorFraction.value + dragAmount / tabWidthPx)
                                    .coerceIn(0f, tabs.lastIndex.toFloat())
                                scope.launch {
                                    indicatorFraction.snapTo(nextFrac)
                                }
                                val hovered = nextFrac.roundToInt().coerceIn(0, tabs.lastIndex)
                                if (hovered != lastHapticTab) {
                                    lastHapticTab = hovered
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val isSelected = index == selectedIndex
                    val activeColor = dreamColors.accentBlue
                    val inactiveColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                    val contentColor = if (isSelected) activeColor else inactiveColor

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(capsuleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onTabSelected(tab)
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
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
        }

        // Right: Standalone Circular Liquid Glass '+' Quick-Add Button (Instance #2)
        Box(
            modifier = Modifier
                .size(dockHeight)
                .graphicsLayer {
                    val s = addButtonScale.value
                    scaleX = s
                    scaleY = s
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            scope.launch {
                                addButtonScale.animateTo(
                                    0.90f,
                                    spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessHigh)
                                )
                            }
                            val released = tryAwaitRelease()
                            scope.launch {
                                addButtonScale.animateTo(
                                    1f,
                                    spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)
                                )
                            }
                            if (released) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onQuickAddClick()
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            val buttonGlassTint = if (dreamColors.isDark) {
                dreamColors.accentBlue.copy(alpha = 0.34f)
            } else {
                dreamColors.accentBlue.copy(alpha = 0.24f)
            }
            LiquidGlassBackdropLayer(
                backdrop = backdrop,
                shape = capsuleShape,
                glassMode = glassMode,
                surfaceTint = buttonGlassTint,
                blurRadius = 5.dp,
                refractionHeight = 14.dp,
                refractionAmount = 30.dp,
                modifier = Modifier.matchParentSize()
            )
            // Subtle accent inner halo so the '+' button reads clearly as the primary CTA
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(capsuleShape)
                    .background(dreamColors.accentBlue),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(LucideR.drawable.lucide_ic_plus),
                    contentDescription = "记一笔",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
