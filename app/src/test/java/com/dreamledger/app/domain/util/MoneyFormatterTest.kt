package com.dreamledger.app.domain.util

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatterTest {

    @Test
    fun formatsPositiveNegativeAndThousandsSeparators() {
        assertEquals("¥0.00", MoneyFormatter.formatCents(0L))
        assertEquals("¥1,234.56", MoneyFormatter.formatCents(123456L))
        assertEquals("-¥98.50", MoneyFormatter.formatCents(-9850L))
        assertEquals("+¥500.00", MoneyFormatter.formatCents(50000L, showPositiveSign = true))
        assertEquals("$42.10", MoneyFormatter.formatCents(4210L, currencySymbol = "$"))
    }

    @Test
    fun formatsCompactAmountsForChartLabels() {
        assertEquals("¥200", MoneyFormatter.formatCompactCents(20000L))
        assertEquals("¥12.50", MoneyFormatter.formatCompactCents(1250L))
        assertEquals("¥12.5w", MoneyFormatter.formatCompactCents(12_500_000L))
    }
}
