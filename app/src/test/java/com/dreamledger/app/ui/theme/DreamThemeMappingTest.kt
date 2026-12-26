package com.dreamledger.app.ui.theme

import com.dreamledger.app.domain.model.DreamColorSpec
import com.dreamledger.app.domain.model.DreamPaletteStyle
import com.dreamledger.app.domain.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.theme.ThemePaletteStyle

class DreamThemeMappingTest {

    @Test
    fun allSixColorSchemeModesResolveAccuratelyForLightDarkSystemAndMonet() {
        assertEquals(ColorSchemeMode.System, resolveColorSchemeMode(ThemeMode.SYSTEM, monetEnabled = false))
        assertEquals(ColorSchemeMode.Light, resolveColorSchemeMode(ThemeMode.LIGHT, monetEnabled = false))
        assertEquals(ColorSchemeMode.Dark, resolveColorSchemeMode(ThemeMode.DARK, monetEnabled = false))
        assertEquals(ColorSchemeMode.MonetSystem, resolveColorSchemeMode(ThemeMode.SYSTEM, monetEnabled = true))
        assertEquals(ColorSchemeMode.MonetLight, resolveColorSchemeMode(ThemeMode.LIGHT, monetEnabled = true))
        assertEquals(ColorSchemeMode.MonetDark, resolveColorSchemeMode(ThemeMode.DARK, monetEnabled = true))
    }

    @Test
    fun allNinePaletteStylesAndBothColorSpecsMapOneToOneWithMiuix() {
        assertEquals(ThemePaletteStyle.entries.size, DreamPaletteStyle.entries.size)
        val mappedStyles = DreamPaletteStyle.entries.map { it.toMiuixPaletteStyle() }.toSet()
        assertEquals(ThemePaletteStyle.entries.toSet(), mappedStyles)

        assertEquals(ThemeColorSpec.Spec2021, DreamColorSpec.SPEC_2021.toMiuixColorSpec())
        assertEquals(ThemeColorSpec.Spec2025, DreamColorSpec.SPEC_2025.toMiuixColorSpec())
        assertTrue(DreamMonetAccentPresets.first().argb == 0L)
    }
}
