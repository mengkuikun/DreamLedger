package com.dreamledger.app.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.dreamledger.app.BuildConfig
import com.dreamledger.app.domain.model.AutoUpdateCheckMode
import com.dreamledger.app.domain.model.DreamColorSpec
import com.dreamledger.app.domain.model.DreamPaletteStyle
import com.dreamledger.app.domain.model.GlassMode
import com.dreamledger.app.domain.model.SubPageTransitionStyle
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.UserPreferences
import com.dreamledger.app.domain.model.WalletDeckOrientation
import com.dreamledger.app.domain.util.SemVer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class UpdateCheckCacheMeta(
    val lastCheckedAtMs: Long = 0L,
    val etag: String? = null
)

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
        val WALLET_DECK_ORIENTATION = stringPreferencesKey("wallet_deck_orientation")
        val PREDICTIVE_BACK_ENABLED = booleanPreferencesKey("predictive_back_enabled")
        val SUBPAGE_TRANSITION_STYLE = stringPreferencesKey("subpage_transition_style")
        val AUTO_CHECK_UPDATES_ENABLED = booleanPreferencesKey("auto_check_updates_enabled")
        val AUTO_UPDATE_CHECK_MODE = stringPreferencesKey("auto_update_check_mode")
        val RECEIVE_PRERELEASE_UPDATES = booleanPreferencesKey("receive_prerelease_updates")
        val IGNORED_UPDATE_VERSION = stringPreferencesKey("ignored_update_version")
        val UPDATE_LAST_CHECKED_AT_MS = longPreferencesKey("update_last_checked_at_ms")
        val UPDATE_RELEASES_ETAG = stringPreferencesKey("update_releases_etag")
    }

    private val defaultReceivePreReleases: Boolean
        get() = SemVer.isPreReleaseVersion(BuildConfig.VERSION_NAME)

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

        val autoUpdateMode = prefs[Keys.AUTO_UPDATE_CHECK_MODE]
            ?.let { runCatching { AutoUpdateCheckMode.valueOf(it) }.getOrNull() }
            ?: when (prefs[Keys.AUTO_CHECK_UPDATES_ENABLED]) {
                true -> AutoUpdateCheckMode.BADGE_ONLY
                else -> AutoUpdateCheckMode.OFF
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
            walletDeckOrientation = prefs[Keys.WALLET_DECK_ORIENTATION]
                ?.let { runCatching { WalletDeckOrientation.valueOf(it) }.getOrNull() }
                ?: WalletDeckOrientation.VERTICAL,
            subPageTransitionStyle = transitionStyle,
            autoUpdateCheckMode = autoUpdateMode,
            receivePreReleaseUpdates = prefs[Keys.RECEIVE_PRERELEASE_UPDATES] ?: defaultReceivePreReleases,
            ignoredUpdateVersion = prefs[Keys.IGNORED_UPDATE_VERSION] ?: ""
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

    suspend fun setWalletDeckOrientation(orientation: WalletDeckOrientation) {
        dataStore.edit { it[Keys.WALLET_DECK_ORIENTATION] = orientation.name }
    }

    suspend fun setSubPageTransitionStyle(style: SubPageTransitionStyle) {
        dataStore.edit {
            it[Keys.SUBPAGE_TRANSITION_STYLE] = style.name
            it[Keys.PREDICTIVE_BACK_ENABLED] = style != SubPageTransitionStyle.OFF
        }
    }

    suspend fun setAutoUpdateCheckMode(mode: AutoUpdateCheckMode) {
        dataStore.edit {
            it[Keys.AUTO_UPDATE_CHECK_MODE] = mode.name
            it[Keys.AUTO_CHECK_UPDATES_ENABLED] = mode != AutoUpdateCheckMode.OFF
            if (mode != AutoUpdateCheckMode.OFF) {
                it[Keys.UPDATE_LAST_CHECKED_AT_MS] = 0L
            }
        }
    }

    suspend fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        setAutoUpdateCheckMode(if (enabled) AutoUpdateCheckMode.BADGE_ONLY else AutoUpdateCheckMode.OFF)
    }

    suspend fun setReceivePreReleaseUpdates(enabled: Boolean) {
        dataStore.edit {
            it[Keys.RECEIVE_PRERELEASE_UPDATES] = enabled
            // Reset ETag & cooldown when channel changes so the next check fetches the new channel accurately
            it.remove(Keys.UPDATE_RELEASES_ETAG)
            it[Keys.UPDATE_LAST_CHECKED_AT_MS] = 0L
        }
    }

    suspend fun setIgnoredUpdateVersion(versionName: String) {
        dataStore.edit { it[Keys.IGNORED_UPDATE_VERSION] = versionName.trim() }
    }

    suspend fun getUpdateCheckCacheMeta(): UpdateCheckCacheMeta {
        val prefs = dataStore.data.first()
        return UpdateCheckCacheMeta(
            lastCheckedAtMs = prefs[Keys.UPDATE_LAST_CHECKED_AT_MS] ?: 0L,
            etag = prefs[Keys.UPDATE_RELEASES_ETAG]
        )
    }

    suspend fun saveUpdateCheckCacheMeta(checkedAtMs: Long, etag: String?) {
        dataStore.edit {
            it[Keys.UPDATE_LAST_CHECKED_AT_MS] = checkedAtMs
            if (!etag.isNullOrBlank()) {
                it[Keys.UPDATE_RELEASES_ETAG] = etag
            } else {
                it.remove(Keys.UPDATE_RELEASES_ETAG)
            }
        }
    }
}
