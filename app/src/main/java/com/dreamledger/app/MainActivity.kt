package com.dreamledger.app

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
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val maxRefreshRateHz = HighRefreshRateController.queryMaxRefreshRateHz(this)
        HighRefreshRateController.applyPreferredRefreshRate(this, enableHighRefreshRate = true)

        setContent {
            val preferences by preferencesRepository.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = UserPreferences()
            )
            val systemDark = isSystemInDarkTheme()
            val isDark = when (preferences.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM, ThemeMode.MONET_SYSTEM -> systemDark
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

            DreamTheme(themeMode = preferences.themeMode) {
                DreamAppShell(
                    preferences = preferences,
                    maxRefreshRateHz = maxRefreshRateHz
                )
            }
        }
    }
}
