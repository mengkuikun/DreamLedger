package com.dreamledger.app.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.R as LucideR
import com.dreamledger.app.domain.model.DreamColorSpec
import com.dreamledger.app.domain.model.DreamPaletteStyle
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.domain.model.SubPageTransitionStyle
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.UserPreferences
import com.dreamledger.app.ui.components.glass.describeDeviceGlassCapability
import com.dreamledger.app.ui.components.kernelsu.DreamSectionCard
import com.dreamledger.app.ui.components.kernelsu.DreamSectionHeader
import com.dreamledger.app.ui.theme.DreamMonetAccentPresets
import com.dreamledger.app.ui.theme.LocalDreamColors
import com.dreamledger.app.ui.util.dreamScrollEndHaptic
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.OkHsvColorPicker
import top.yukonga.miuix.kmp.basic.SliderDefaults
import top.yukonga.miuix.kmp.basic.TabRowWithContour
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * KernelSU-inspired full Monet Theme & Visual Studio sub-page:
 * - Live miniature phone preview reacting instantly to every color/mode/style change.
 * - Independent System / Light / Dark segmented bar.
 * - Complete Miuix 0.9.4 Monet engine: Monet switch, Accent preset + OkHsv custom color picker,
 *   all 9 ThemePaletteStyle options, and SPEC_2021 / SPEC_2025 color spec.
 * - Liquid Glass dock tier & dual-style sub-page predictive back controls.
 */
@Composable
fun ThemeSubScreen(
    preferences: UserPreferences,
    onBack: () -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSetMonetEnabled: (Boolean) -> Unit,
    onSetMonetKeyColor: (Long) -> Unit,
    onSetMonetPaletteStyle: (DreamPaletteStyle) -> Unit,
    onSetMonetColorSpec: (DreamColorSpec) -> Unit,
    onSetGlassMode: (GlassMode) -> Unit,
    onSetSubPageTransitionStyle: (SubPageTransitionStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val themeModes = remember { ThemeMode.entries }
    val paletteStyles = remember { DreamPaletteStyle.entries }
    val colorSpecs = remember { DreamColorSpec.entries }
    val glassModes = remember { GlassMode.entries }
    val transitionStyles = remember { SubPageTransitionStyle.entries }

    val presetLabels = remember {
        DreamMonetAccentPresets.map { it.label } + "自定义取色"
    }
    val matchedPresetIdx = remember(preferences.monetKeyColorArgb) {
        DreamMonetAccentPresets.indexOfFirst { it.argb == preferences.monetKeyColorArgb }
    }
    var showCustomPicker by remember(preferences.monetKeyColorArgb) {
        mutableStateOf(matchedPresetIdx < 0 && preferences.monetKeyColorArgb != 0L)
    }
    val selectedAccentIdx = if (matchedPresetIdx >= 0 && !showCustomPicker) {
        matchedPresetIdx
    } else {
        DreamMonetAccentPresets.size
    }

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
            Text(
                text = "主题设置",
                color = MiuixTheme.colorScheme.onSurface,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .dreamScrollEndHaptic(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. KernelSU-style miniature live phone theme mockup
            item(key = "theme_preview_phone") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    ThemeLivePhonePreview(glassMode = preferences.glassMode)
                }
            }

            // 2. Three-way System / Light / Dark segmented bar (works seamlessly with Monet ON or OFF!)
            item(key = "theme_mode_tabs") {
                TabRowWithContour(
                    tabs = themeModes.map { it.label },
                    selectedTabIndex = themeModes.indexOf(preferences.themeMode).coerceAtLeast(0),
                    onTabSelected = { idx -> onSetThemeMode(themeModes[idx]) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // 3. Complete Monet Color Palette card
            item(key = "theme_monet_card") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "Monet 动态配色引擎")
                    DreamSectionCard {
                        SwitchPreference(
                            checked = preferences.monetEnabled,
                            onCheckedChange = onSetMonetEnabled,
                            title = "启用 Monet 颜色",
                            summary = "支持浅色、深色与跟随系统全模式动态莫奈取色",
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_auto_awesome) }
                        )

                        AnimatedVisibility(visible = preferences.monetEnabled) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.6.dp,
                                    color = MiuixTheme.colorScheme.dividerLine
                                )
                                OverlayDropdownPreference(
                                    title = "强调色",
                                    summary = if (preferences.monetKeyColorArgb == 0L) {
                                        "自动提取当前系统壁纸主题色"
                                    } else {
                                        "固定种子色 #${
                                            (preferences.monetKeyColorArgb and 0xFFFFFFL)
                                                .toString(16)
                                                .uppercase()
                                                .padStart(6, '0')
                                        }"
                                    },
                                    startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_colorize) },
                                    items = presetLabels,
                                    selectedIndex = selectedAccentIdx.coerceIn(0, presetLabels.lastIndex),
                                    onSelectedIndexChange = { idx ->
                                        if (idx < DreamMonetAccentPresets.size) {
                                            showCustomPicker = false
                                            onSetMonetKeyColor(DreamMonetAccentPresets[idx].argb)
                                        } else {
                                            showCustomPicker = true
                                            if (preferences.monetKeyColorArgb == 0L) {
                                                onSetMonetKeyColor(0xFF6750A4L)
                                            }
                                        }
                                    }
                                )

                                AnimatedVisibility(visible = showCustomPicker) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        Color(
                                                            if (preferences.monetKeyColorArgb != 0L) preferences.monetKeyColorArgb
                                                            else 0xFF6750A4L
                                                        )
                                                    )
                                            )
                                            Text(
                                                text = "自定义 Monet 强调种子色（OkHsv）",
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        OkHsvColorPicker(
                                            color = Color(
                                                if (preferences.monetKeyColorArgb != 0L) preferences.monetKeyColorArgb
                                                else 0xFF6750A4L
                                            ),
                                            onColorChanged = { picked ->
                                                val argb = picked.copy(alpha = 1f).toArgb().toLong() and 0xFFFFFFFFL
                                                onSetMonetKeyColor(argb)
                                            },
                                            showPreview = false,
                                            hapticEffect = SliderDefaults.SliderHapticEffect.Step,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }

                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.6.dp,
                                    color = MiuixTheme.colorScheme.dividerLine
                                )
                                OverlayDropdownPreference(
                                    title = "色彩风格",
                                    summary = preferences.monetPaletteStyle.displayName,
                                    startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_style) },
                                    items = paletteStyles.map { it.label },
                                    selectedIndex = paletteStyles.indexOf(preferences.monetPaletteStyle).coerceAtLeast(0),
                                    onSelectedIndexChange = { idx ->
                                        onSetMonetPaletteStyle(paletteStyles[idx])
                                    }
                                )
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    thickness = 0.6.dp,
                                    color = MiuixTheme.colorScheme.dividerLine
                                )
                                OverlayDropdownPreference(
                                    title = "色彩标准",
                                    summary = preferences.monetColorSpec.displayName,
                                    startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_tune) },
                                    items = colorSpecs.map { it.label },
                                    selectedIndex = colorSpecs.indexOf(preferences.monetColorSpec).coerceAtLeast(0),
                                    onSelectedIndexChange = { idx ->
                                        onSetMonetColorSpec(colorSpecs[idx])
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 4. Liquid Glass & Sub-page Predictive Back Motion card
            item(key = "theme_motion_card") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DreamSectionHeader(title = "材质与页面动效")
                    DreamSectionCard {
                        OverlayDropdownPreference(
                            title = "液态玻璃底栏材质",
                            summary = describeDeviceGlassCapability(),
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_layers) },
                            items = glassModes.map { it.label },
                            selectedIndex = glassModes.indexOf(preferences.glassMode).coerceAtLeast(0),
                            onSelectedIndexChange = { idx -> onSetGlassMode(glassModes[idx]) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = MiuixTheme.colorScheme.dividerLine
                        )
                        OverlayDropdownPreference(
                            title = "二级页返回动效",
                            summary = preferences.subPageTransitionStyle.summary,
                            startAction = { SettingsLeadingIcon(com.dreamledger.app.R.drawable.ic_pref_animation) },
                            items = transitionStyles.map { it.label },
                            selectedIndex = transitionStyles.indexOf(preferences.subPageTransitionStyle).coerceAtLeast(0),
                            onSelectedIndexChange = { idx -> onSetSubPageTransitionStyle(transitionStyles[idx]) }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Miniature live phone shell matching Miuix Theme Settings top preview:
 * visibly updates in real time for color scheme, Monet accent/style, AND all 3 GlassMode tiers
 * (FULL_LIQUID crystal droplet refraction vs LIGHT_BLUR frosted mist vs SOLID opaque dock).
 */
@Composable
private fun ThemeLivePhonePreview(glassMode: GlassMode) {
    val scheme = MiuixTheme.colorScheme
    val isDark = LocalDreamColors.current.isDark
    val shellShape = RoundedRectangle(26.dp)
    val heroTint = lerp(scheme.surfaceContainer, scheme.primaryContainer, if (isDark) 0.55f else 0.78f)
    val blockTint = lerp(scheme.surfaceContainer, scheme.onSurface, if (isDark) 0.08f else 0.06f)

    val dockBg = when (glassMode) {
        GlassMode.FULL_LIQUID -> if (isDark) {
            Color(0xFF141414).copy(alpha = 0.34f)
        } else {
            Color.White.copy(alpha = 0.42f)
        }
        GlassMode.LIGHT_BLUR -> scheme.surfaceContainer.copy(alpha = 0.76f)
        GlassMode.SOLID -> scheme.surfaceContainer
    }
    val dockBorderColor = when (glassMode) {
        GlassMode.FULL_LIQUID -> Color.White.copy(alpha = if (isDark) 0.46f else 0.92f)
        GlassMode.LIGHT_BLUR -> scheme.outline.copy(alpha = 0.30f)
        GlassMode.SOLID -> scheme.outline.copy(alpha = 0.16f)
    }
    val dockBorderWidth = when (glassMode) {
        GlassMode.FULL_LIQUID -> 1.15.dp
        GlassMode.LIGHT_BLUR -> 0.75.dp
        GlassMode.SOLID -> 0.6.dp
    }

    Box(
        modifier = Modifier
            .width(176.dp)
            .height(232.dp)
            .clip(shellShape)
            .background(scheme.surface)
            .border(
                width = 1.2.dp,
                color = scheme.outline.copy(alpha = if (isDark) 0.35f else 0.45f),
                shape = shellShape
            )
            .padding(10.dp)
    ) {
        // Underlying scrollable content extends underneath the floating dock so glass transparency shows clearly!
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1.05f)
                        .fillMaxSize()
                        .clip(RoundedRectangle(12.dp))
                        .background(heroTint)
                )
                Column(
                    modifier = Modifier
                        .weight(0.95f)
                        .fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedRectangle(9.dp))
                            .background(blockTint)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedRectangle(9.dp))
                            .background(blockTint)
                    )
                }
            }

            // Middle main list card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(78.dp)
                    .clip(RoundedRectangle(12.dp))
                    .background(blockTint)
            )

            // Bottom list strip visible behind translucent FULL_LIQUID / LIGHT_BLUR docks, occluded by SOLID
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedRectangle(12.dp))
                    .background(
                        if (glassMode == GlassMode.SOLID) blockTint.copy(alpha = 0.45f)
                        else heroTint.copy(alpha = 0.85f)
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(scheme.primary.copy(alpha = 0.55f))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(Capsule())
                        .background(scheme.onSurface.copy(alpha = 0.16f))
                )
            }
        }

        // Floating dock overlay whose shape, sheen, droplet highlight, and opacity visibly react to GlassMode
        if (glassMode == GlassMode.SOLID) {
            // Solid anchored classic bar look
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedRectangle(12.dp))
                    .background(dockBg)
                    .border(dockBorderWidth, dockBorderColor, RoundedRectangle(12.dp))
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(4) { idx ->
                    Box(
                        modifier = Modifier
                            .height(14.dp)
                            .width(if (idx == 0) 24.dp else 12.dp)
                            .clip(Capsule())
                            .background(
                                if (idx == 0) scheme.primary
                                else scheme.onSurface.copy(alpha = 0.45f)
                            )
                    )
                }
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(scheme.primary)
                )
            }
        } else {
            // Floating split glass dock (FULL_LIQUID crystal droplet vs LIGHT_BLUR soft frosted mist)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 2.dp)
                    .height(32.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clip(Capsule())
                        .background(dockBg)
                        .border(dockBorderWidth, dockBorderColor, Capsule())
                        .padding(horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { idx ->
                        val active = idx == 0
                        Box(
                            modifier = Modifier
                                .height(20.dp)
                                .width(if (active) 28.dp else 18.dp)
                                .clip(Capsule())
                                .background(
                                    when {
                                        active && glassMode == GlassMode.FULL_LIQUID ->
                                            Color.White.copy(alpha = if (isDark) 0.24f else 0.72f)
                                        active -> scheme.primary.copy(alpha = 0.22f)
                                        else -> Color.Transparent
                                    }
                                )
                                .then(
                                    if (active && glassMode == GlassMode.FULL_LIQUID) {
                                        Modifier.border(
                                            0.8.dp,
                                            Color.White.copy(alpha = if (isDark) 0.55f else 0.95f),
                                            Capsule()
                                        )
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(RoundedRectangle(3.dp))
                                    .background(
                                        if (active) scheme.primary
                                        else scheme.onSurface.copy(alpha = 0.68f)
                                    )
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(dockBg)
                        .border(dockBorderWidth, dockBorderColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(11.dp)
                            .clip(CircleShape)
                            .background(scheme.primary)
                    )
                }
            }
        }
    }
}
