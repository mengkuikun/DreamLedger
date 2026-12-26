package com.dreamledger.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dreamledger.app.domain.model.DreamColorSpec
import com.dreamledger.app.domain.model.DreamPaletteStyle
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.domain.model.SubPageTransitionStyle
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserPreferencesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MONET_ENABLED = booleanPreferencesKey("monet_enabled")
        val MONET_KEY_COLOR = longPreferencesKey("monet_key_color")
        val MONET_PALETTE_STYLE = stringPreferencesKey("monet_palette_style")
        val MONET_COLOR_SPEC = stringPreferencesKey("monet_color_spec")
        val GLASS_MODE = stringPreferencesKey("glass_mode")
        val HIGH_REFRESH_RATE = booleanPreferencesKey("high_refresh_rate")
        val SHOW_FPS_HUD = booleanPreferencesKey("show_fps_hud")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SCROLL_END_HAPTICS_ENABLED = booleanPreferencesKey("scroll_end_haptics_enabled")
        val VERBOSE_DEBUG_LOG = booleanPreferencesKey("verbose_debug_log")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val MONTHLY_BUDGET_CENTS = longPreferencesKey("monthly_budget_cents")
        val PRIVACY_MASK_ENABLED = booleanPreferencesKey("privacy_mask_enabled")
        val ASSETS_WALLET_VIEW_ENABLED = booleanPreferencesKey("assets_wallet_view_enabled")
        val PREDICTIVE_BACK_ENABLED = booleanPreferencesKey("predictive_back_enabled")
        val SUBPAGE_TRANSITION_STYLE = stringPreferencesKey("subpage_transition_style")
    }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        val rawThemeMode = prefs[Keys.THEME_MODE]
        val legacyWasMonet = rawThemeMode == "MONET_SYSTEM"
        val resolvedThemeMode = when (rawThemeMode) {
            "LIGHT" -> ThemeMode.LIGHT
            "DARK" -> ThemeMode.DARK
            else -> ThemeMode.SYSTEM
        }
        val monetEnabled = prefs[Keys.MONET_ENABLED] ?: legacyWasMonet

        val transitionStyle = prefs[Keys.SUBPAGE_TRANSITION_STYLE]
            ?.let { runCatching { SubPageTransitionStyle.valueOf(it) }.getOrNull() }
            ?: if (prefs[Keys.PREDICTIVE_BACK_ENABLED] == false) {
                SubPageTransitionStyle.OFF
            } else {
                SubPageTransitionStyle.KERNELSU_REVEAL
            }

        UserPreferences(
            themeMode = resolvedThemeMode,
            monetEnabled = monetEnabled,
            monetKeyColorArgb = prefs[Keys.MONET_KEY_COLOR] ?: 0L,
            monetPaletteStyle = prefs[Keys.MONET_PALETTE_STYLE]
                ?.let { runCatching { DreamPaletteStyle.valueOf(it) }.getOrNull() }
                ?: DreamPaletteStyle.TONAL_SPOT,
            monetColorSpec = prefs[Keys.MONET_COLOR_SPEC]
                ?.let { runCatching { DreamColorSpec.valueOf(it) }.getOrNull() }
                ?: DreamColorSpec.SPEC_2021,
            glassMode = prefs[Keys.GLASS_MODE]
                ?.let { runCatching { GlassMode.valueOf(it) }.getOrNull() }
                ?: GlassMode.FULL_LIQUID,
            highRefreshRateEnabled = prefs[Keys.HIGH_REFRESH_RATE] ?: true,
            showFpsHud = prefs[Keys.SHOW_FPS_HUD] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            scrollEndHapticsEnabled = prefs[Keys.SCROLL_END_HAPTICS_ENABLED] ?: true,
            verboseDebugLogEnabled = prefs[Keys.VERBOSE_DEBUG_LOG] ?: false,
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "¥",
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            monthlyBudgetCents = (prefs[Keys.MONTHLY_BUDGET_CENTS] ?: 0L).coerceAtLeast(0L),
            privacyMaskEnabled = prefs[Keys.PRIVACY_MASK_ENABLED] ?: false,
            assetsWalletViewEnabled = prefs[Keys.ASSETS_WALLET_VIEW_ENABLED] ?: true,
            subPageTransitionStyle = transitionStyle
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setMonetEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.MONET_ENABLED] = enabled }
    }

    suspend fun setMonetKeyColorArgb(argb: Long) {
        dataStore.edit { it[Keys.MONET_KEY_COLOR] = argb }
    }

    suspend fun setMonetPaletteStyle(style: DreamPaletteStyle) {
        dataStore.edit { it[Keys.MONET_PALETTE_STYLE] = style.name }
    }

    suspend fun setMonetColorSpec(spec: DreamColorSpec) {
        dataStore.edit { it[Keys.MONET_COLOR_SPEC] = spec.name }
    }

    suspend fun setGlassMode(mode: GlassMode) {
        dataStore.edit { it[Keys.GLASS_MODE] = mode.name }
    }

    suspend fun setHighRefreshRateEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HIGH_REFRESH_RATE] = enabled }
    }

    suspend fun setShowFpsHud(enabled: Boolean) {
        dataStore.edit { it[Keys.SHOW_FPS_HUD] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTICS_ENABLED] = enabled }
    }

    suspend fun setScrollEndHapticsEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.SCROLL_END_HAPTICS_ENABLED] = enabled }
    }

    suspend fun setVerboseDebugLogEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.VERBOSE_DEBUG_LOG] = enabled }
    }

    suspend fun setCurrencySymbol(symbol: String) {
        dataStore.edit { it[Keys.CURRENCY_SYMBOL] = symbol }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setMonthlyBudgetCents(cents: Long) {
        dataStore.edit { it[Keys.MONTHLY_BUDGET_CENTS] = cents.coerceAtLeast(0L) }
    }

    suspend fun setPrivacyMaskEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.PRIVACY_MASK_ENABLED] = enabled }
    }

    suspend fun setAssetsWalletViewEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.ASSETS_WALLET_VIEW_ENABLED] = enabled }
    }

    suspend fun setSubPageTransitionStyle(style: SubPageTransitionStyle) {
        dataStore.edit {
            it[Keys.SUBPAGE_TRANSITION_STYLE] = style.name
            it[Keys.PREDICTIVE_BACK_ENABLED] = style != SubPageTransitionStyle.OFF
        }
    }
}
