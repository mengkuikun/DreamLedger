package com.dreamledger.app.ui.util

import androidx.compose.runtime.compositionLocalOf
import com.dreamledger.app.domain.util.MoneyFormatter

/**
 * Root-level privacy mask state provided by [com.dreamledger.app.ui.DreamAppShell] from
 * the already-resolved [com.dreamledger.app.domain.model.UserPreferences.privacyMaskEnabled],
 * eliminating initial-frame flicker when switching tabs or re-subscribing ViewModels.
 */
val LocalPrivacyMaskEnabled = compositionLocalOf { false }

object PrivacyMoneyFormatter {
    fun formatCents(
        cents: Long,
        currencySymbol: String,
        masked: Boolean
    ): String = if (masked) {
        "${currencySymbol}••••"
    } else {
        MoneyFormatter.formatCents(cents, currencySymbol)
    }

    fun formatCompactCents(
        cents: Long,
        currencySymbol: String,
        masked: Boolean
    ): String = if (masked) {
        "${currencySymbol}••••"
    } else {
        MoneyFormatter.formatCompactCents(cents, currencySymbol)
    }

    fun formatAxisTick(
        cents: Long,
        currencySymbol: String,
        masked: Boolean
    ): String = if (masked) {
        "••"
    } else {
        MoneyFormatter.formatCompactCents(cents, currencySymbol)
    }
}
