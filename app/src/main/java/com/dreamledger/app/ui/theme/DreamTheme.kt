package com.dreamledger.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.dreamledger.app.domain.model.ThemeMode
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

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

@Composable
fun DreamTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM, ThemeMode.MONET_SYSTEM -> systemDark
    }

    val colorSchemeMode = when (themeMode) {
        ThemeMode.SYSTEM -> ColorSchemeMode.System
        ThemeMode.LIGHT -> ColorSchemeMode.Light
        ThemeMode.DARK -> ColorSchemeMode.Dark
        ThemeMode.MONET_SYSTEM -> ColorSchemeMode.MonetSystem
    }

    val controller = remember(colorSchemeMode) {
        ThemeController(
            colorSchemeMode = colorSchemeMode,
            keyColor = Color(0xFF0D84FF)
        )
    }

    val semanticColors = if (isDark) DarkDreamColors else LightDreamColors

    MiuixTheme(controller = controller) {
        CompositionLocalProvider(LocalDreamColors provides semanticColors) {
            content()
        }
    }
}
