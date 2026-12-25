package com.dreamledger.app

import android.app.Application
import com.dreamledger.app.core.logging.DreamLogger
import com.dreamledger.app.data.preferences.UserPreferencesRepository
import com.dreamledger.app.data.repository.LedgerRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Keeps onCreate completely free of blocking disk/database work so cold-start TTID stays minimal.
 * Database initialization and first-launch seeding run asynchronously on Dispatchers.IO.
 */
@HiltAndroidApp
class DreamLedgerApplication : Application() {

    @Inject
    lateinit var ledgerRepository: LedgerRepository

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        DreamLogger.init(this, versionName = BuildConfig.VERSION_NAME)
        appScope.launch {
            runCatching { ledgerRepository.ensureInitialized() }
                .onFailure { DreamLogger.e("Init", "Database seeding failed", it) }
        }
        appScope.launch {
            preferencesRepository.preferencesFlow
                .map { it.verboseDebugLogEnabled }
                .distinctUntilChanged()
                .collect { enabled -> DreamLogger.setVerboseEnabled(enabled) }
        }
    }
}
