package com.dreamledger.app

import android.app.Application
import com.dreamledger.app.data.repository.LedgerRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            ledgerRepository.ensureInitialized()
        }
    }
}
