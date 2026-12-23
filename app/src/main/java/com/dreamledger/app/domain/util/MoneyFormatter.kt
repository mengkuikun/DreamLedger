package com.dreamledger.app.domain.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

object MoneyFormatter {

    private val numberFormat: ThreadLocal<DecimalFormat> = ThreadLocal.withInitial {
        DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US))
    }

    private val integerFormat: ThreadLocal<DecimalFormat> = ThreadLocal.withInitial {
        DecimalFormat("#,##0", DecimalFormatSymbols(Locale.US))
    }

    fun formatCents(
        cents: Long,
        currencySymbol: String = "¥",
        showPositiveSign: Boolean = false
    ): String {
        val sign = when {
            cents < 0L -> "-"
            cents > 0L && showPositiveSign -> "+"
            else -> ""
        }
        val absYuan = abs(cents) / 100.0
        val formatted = numberFormat.get()!!.format(absYuan)
        return "$sign$currencySymbol$formatted"
    }

    fun formatPlainCents(cents: Long): String {
        val sign = if (cents < 0L) "-" else ""
        val absYuan = abs(cents) / 100.0
        return "$sign${numberFormat.get()!!.format(absYuan)}"
    }

    fun formatCompactCents(cents: Long, currencySymbol: String = "¥"): String {
        val sign = if (cents < 0L) "-" else ""
        val absYuan = abs(cents) / 100.0
        return when {
            absYuan >= 100_000.0 -> {
                val wan = absYuan / 10_000.0
                String.format(Locale.US, "%s%s%.1fw", sign, currencySymbol, wan)
            }
            abs(cents) % 100L == 0L -> {
                "$sign$currencySymbol${integerFormat.get()!!.format(absYuan)}"
            }
            else -> formatCents(cents, currencySymbol)
        }
    }
}
