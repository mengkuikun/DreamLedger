package com.dreamledger.app.ui.util

import org.junit.Assert.assertEquals
import org.junit.Test

class PrivacyMoneyFormatterTest {

    @Test
    fun masksAllAmountRepresentationsConsistentlyWhenPrivacyEnabled() {
        assertEquals("¥••••", PrivacyMoneyFormatter.formatCents(12_345L, "¥", masked = true))
        assertEquals("¥••••", PrivacyMoneyFormatter.formatCompactCents(12_345L, "¥", masked = true))
        assertEquals("••", PrivacyMoneyFormatter.formatAxisTick(12_345L, "¥", masked = true))

        assertEquals("¥123.45", PrivacyMoneyFormatter.formatCents(12_345L, "¥", masked = false))
        assertEquals("¥123.45", PrivacyMoneyFormatter.formatCompactCents(12_345L, "¥", masked = false))
    }
}
