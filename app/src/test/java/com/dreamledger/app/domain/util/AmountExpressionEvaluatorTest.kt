package com.dreamledger.app.domain.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountExpressionEvaluatorTest {

    @Test
    fun evaluatesSimpleAndDecimalNumbersToExactCents() {
        assertEquals(0L, AmountExpressionEvaluator.evaluateToCents(""))
        assertEquals(1250L, AmountExpressionEvaluator.evaluateToCents("12.5"))
        assertEquals(1255L, AmountExpressionEvaluator.evaluateToCents("12.55"))
        assertEquals(10000L, AmountExpressionEvaluator.evaluateToCents("100"))
    }

    @Test
    fun evaluatesAdditionAndSubtractionChainsExactly() {
        assertEquals(4050L, AmountExpressionEvaluator.evaluateToCents("28.5+12"))
        assertEquals(4630L, AmountExpressionEvaluator.evaluateToCents("32.5+18-4.2"))
        assertEquals(30L, AmountExpressionEvaluator.evaluateToCents("0.1+0.2"))
        assertEquals(2850L, AmountExpressionEvaluator.evaluateToCents("28.5+"))
    }

    @Test
    fun rejectsMalformedExpressions() {
        assertNull(AmountExpressionEvaluator.evaluateToCents("12.3.4"))
        assertNull(AmountExpressionEvaluator.evaluateToCents("abc"))
    }

    @Test
    fun appendInputEnforcesPrecisionAndOperatorRules() {
        var expr = ""
        expr = AmountExpressionEvaluator.appendInput(expr, ".")
        assertEquals("0.", expr)
        expr = AmountExpressionEvaluator.appendInput(expr, "5")
        expr = AmountExpressionEvaluator.appendInput(expr, "6")
        expr = AmountExpressionEvaluator.appendInput(expr, "7") // 3rd decimal digit ignored
        assertEquals("0.56", expr)

        expr = AmountExpressionEvaluator.appendInput(expr, "+")
        expr = AmountExpressionEvaluator.appendInput(expr, "-") // replaces trailing +
        assertEquals("0.56-", expr)
        assertTrue(AmountExpressionEvaluator.hasPendingOperator(expr))

        expr = AmountExpressionEvaluator.backspace(expr)
        assertEquals("0.56", expr)
        assertFalse(AmountExpressionEvaluator.hasPendingOperator(expr))
    }
}
