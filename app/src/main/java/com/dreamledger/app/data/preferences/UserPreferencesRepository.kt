package com.dreamledger.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dreamledger.app.domain.model.GlassMode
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
        val GLASS_MODE = stringPreferencesKey("glass_mode")
        val HIGH_REFRESH_RATE = booleanPreferencesKey("high_refresh_rate")
        val SHOW_FPS_HUD = booleanPreferencesKey("show_fps_hud")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val SCROLL_END_HAPTICS_ENABLED = booleanPreferencesKey("scroll_end_haptics_enabled")
        val VERBOSE_DEBUG_LOG = booleanPreferencesKey("verbose_debug_log")
        val CURRENCY_SYMBOL = stringPreferencesKey("currency_symbol")
    }

    val preferencesFlow: Flow<UserPreferences> = dataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            glassMode = prefs[Keys.GLASS_MODE]
                ?.let { runCatching { GlassMode.valueOf(it) }.getOrNull() }
                ?: GlassMode.FULL_LIQUID,
            highRefreshRateEnabled = prefs[Keys.HIGH_REFRESH_RATE] ?: true,
            showFpsHud = prefs[Keys.SHOW_FPS_HUD] ?: false,
            hapticsEnabled = prefs[Keys.HAPTICS_ENABLED] ?: true,
            scrollEndHapticsEnabled = prefs[Keys.SCROLL_END_HAPTICS_ENABLED] ?: true,
            verboseDebugLogEnabled = prefs[Keys.VERBOSE_DEBUG_LOG] ?: false,
            currencySymbol = prefs[Keys.CURRENCY_SYMBOL] ?: "¥"
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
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
}
