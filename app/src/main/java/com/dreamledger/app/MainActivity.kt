package com.dreamledger.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.domain.model.ThemeMode
import com.dreamledger.app.domain.model.UserPreferences
import com.dreamledger.app.ui.DreamAppShell
import com.dreamledger.app.ui.theme.DreamTheme
import com.dreamledger.app.ui.util.HighRefreshRateController
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    private val pendingDeepLinkFlow = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)
        enableEdgeToEdge()
        val maxRefreshRateHz = HighRefreshRateController.queryMaxRefreshRateHz(this)
        HighRefreshRateController.applyPreferredRefreshRate(this, enableHighRefreshRate = true)

        setContent {
            val loadedPreferences by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = null
            )
            val preferences = loadedPreferences ?: UserPreferences()
            val preferencesLoaded = loadedPreferences != null
            val pendingDeepLink by pendingDeepLinkFlow.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (preferences.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> systemDark
            }

            LaunchedEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    }
                )
            }

            LaunchedEffect(preferences.highRefreshRateEnabled) {
                HighRefreshRateController.applyPreferredRefreshRate(
                    activity = this@MainActivity,
                    enableHighRefreshRate = preferences.highRefreshRateEnabled
                )
            }

            DreamTheme(preferences = preferences) {
                DreamAppShell(
                    preferences = preferences,
                    preferencesLoaded = preferencesLoaded,
                    maxRefreshRateHz = maxRefreshRateHz,
                    pendingDeepLinkUri = pendingDeepLink,
                    onConsumeDeepLink = { pendingDeepLinkFlow.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val uriStr = intent?.dataString ?: return
        if (uriStr.startsWith("dreamledger://", ignoreCase = true)) {
            pendingDeepLinkFlow.value = uriStr
        }
    }
}
