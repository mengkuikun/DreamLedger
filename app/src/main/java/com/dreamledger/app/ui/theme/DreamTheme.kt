package com.dreamledger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.dreamledger.app.domain.model.DreamColorSpec
import com.dreamledger.app.domain.model.DreamPaletteStyle
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.UserPreferences
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

@Immutable
data class DreamSemanticColors(
    val isDark: Boolean,
    val expense: Color,
    val expenseContainer: Color,
    val income: Color,
    val incomeContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val onHero: Color,
    val onHeroSecondary: Color,
    val heroPillBg: Color,
    val glassSurfaceLightTint: Color,
    val glassPillHighlight: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val accentBlue: Color
)

@Immutable
data class MonetAccentPreset(
    val label: String,
    val argb: Long // 0L = follow Android system wallpaper dynamic color
)

val DreamMonetAccentPresets: List<MonetAccentPreset> = listOf(
    MonetAccentPreset("跟随系统壁纸", 0L),
    MonetAccentPreset("澎湃蓝", 0xFF0D84FFL),
    MonetAccentPreset("深紫", 0xFF6750A4L),
    MonetAccentPreset("翡翠绿", 0xFF18A058L),
    MonetAccentPreset("青碧", 0xFF0D9488L),
    MonetAccentPreset("琥珀橙", 0xFFEA580CL),
    MonetAccentPreset("珊瑚红", 0xFFE11D48L),
    MonetAccentPreset("靛蓝", 0xFF4F46E5L),
    MonetAccentPreset("玫瑰粉", 0xFFDB2777L)
)

private val LightDreamColors = DreamSemanticColors(
    isDark = false,
    expense = Color(0xFFE5484D),
    expenseContainer = Color(0x1AE5484D),
    income = Color(0xFF18A058),
    incomeContainer = Color(0x1A18A058),
    transfer = Color(0xFF0D84FF),
    transferContainer = Color(0x1A0D84FF),
    heroStart = Color(0xFF0D84FF),
    heroEnd = Color(0xFF3366FF),
    onHero = Color(0xFFFFFFFF),
    onHeroSecondary = Color(0xD9FFFFFF),
    heroPillBg = Color(0x2EFFFFFF),
    glassSurfaceLightTint = Color(0xA8FFFFFF),
    glassPillHighlight = Color(0xD9FFFFFF),
    glassBorderTop = Color(0xCCFFFFFF),
    glassBorderBottom = Color(0x26000000),
    accentBlue = Color(0xFF0D84FF)
)

private val DarkDreamColors = DreamSemanticColors(
    isDark = true,
    expense = Color(0xFFFF6B6B),
    expenseContainer = Color(0x26FF6B6B),
    income = Color(0xFF34D399),
    incomeContainer = Color(0x2634D399),
    transfer = Color(0xFF5CA0FF),
    transferContainer = Color(0x265CA0FF),
    heroStart = Color(0xFF163A70),
    heroEnd = Color(0xFF1E293B),
    onHero = Color(0xFFF8FAFC),
    onHeroSecondary = Color(0xB8E2E8F0),
    heroPillBg = Color(0x29FFFFFF),
    glassSurfaceLightTint = Color(0x9C1C1C1E),
    glassPillHighlight = Color(0x40FFFFFF),
    glassBorderTop = Color(0x4DFFFFFF),
    glassBorderBottom = Color(0x33000000),
    accentBlue = Color(0xFF4C9BFF)
)

val LocalDreamColors = staticCompositionLocalOf { LightDreamColors }

fun resolveColorSchemeMode(themeMode: ThemeMode, monetEnabled: Boolean): ColorSchemeMode =
    if (monetEnabled) {
        when (themeMode) {
            ThemeMode.SYSTEM -> ColorSchemeMode.MonetSystem
            ThemeMode.LIGHT -> ColorSchemeMode.MonetLight
            ThemeMode.DARK -> ColorSchemeMode.MonetDark
        }
    } else {
        when (themeMode) {
            ThemeMode.SYSTEM -> ColorSchemeMode.System
            ThemeMode.LIGHT -> ColorSchemeMode.Light
            ThemeMode.DARK -> ColorSchemeMode.Dark
        }
    }

fun DreamPaletteStyle.toMiuixPaletteStyle(): ThemePaletteStyle = when (this) {
    DreamPaletteStyle.TONAL_SPOT -> ThemePaletteStyle.TonalSpot
    DreamPaletteStyle.VIBRANT -> ThemePaletteStyle.Vibrant
    DreamPaletteStyle.EXPRESSIVE -> ThemePaletteStyle.Expressive
    DreamPaletteStyle.NEUTRAL -> ThemePaletteStyle.Neutral
    DreamPaletteStyle.FIDELITY -> ThemePaletteStyle.Fidelity
    DreamPaletteStyle.CONTENT -> ThemePaletteStyle.Content
    DreamPaletteStyle.MONOCHROME -> ThemePaletteStyle.Monochrome
    DreamPaletteStyle.RAINBOW -> ThemePaletteStyle.Rainbow
    DreamPaletteStyle.FRUIT_SALAD -> ThemePaletteStyle.FruitSalad
}

fun DreamColorSpec.toMiuixColorSpec(): ThemeColorSpec = when (this) {
    DreamColorSpec.SPEC_2021 -> ThemeColorSpec.Spec2021
    DreamColorSpec.SPEC_2025 -> ThemeColorSpec.Spec2025
}

@Composable
fun DreamTheme(
    preferences: UserPreferences,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (preferences.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val colorSchemeMode = resolveColorSchemeMode(preferences.themeMode, preferences.monetEnabled)
    val keyColor = if (preferences.monetKeyColorArgb != 0L) Color(preferences.monetKeyColorArgb) else null
    val colorSpec = preferences.monetColorSpec.toMiuixColorSpec()
    val paletteStyle = preferences.monetPaletteStyle.toMiuixPaletteStyle()

    val controller = remember(colorSchemeMode, keyColor, colorSpec, paletteStyle) {
        ThemeController(
            colorSchemeMode = colorSchemeMode,
            keyColor = keyColor,
            colorSpec = colorSpec,
            paletteStyle = paletteStyle
        )
    }

    MiuixTheme(controller = controller) {
        val activePrimary = MiuixTheme.colorScheme.primary
        val baseSemantic = if (isDark) DarkDreamColors else LightDreamColors
        val dynamicSemantic = remember(baseSemantic, activePrimary) {
            baseSemantic.copy(
                accentBlue = activePrimary,
                transfer = activePrimary,
                transferContainer = activePrimary.copy(alpha = if (baseSemantic.isDark) 0.16f else 0.11f)
            )
        }
        CompositionLocalProvider(LocalDreamColors provides dynamicSemantic) {
            content()
        }
    }
}
