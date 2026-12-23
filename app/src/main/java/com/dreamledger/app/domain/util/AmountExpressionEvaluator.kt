package com.dreamledger.app.domain.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Evaluates lightweight bookkeeping expressions such as "32.5+18-4.2" into exact integer cents.
 * Designed for zero-allocation-heavy rapid keypad input in the Quick-Add editor.
 */
object AmountExpressionEvaluator {

    private const val MAX_CENTS = 999_999_999_99L // ~1 billion yuan upper bound

    fun evaluateToCents(expression: String): Long? {
        val sanitized = expression.replace(" ", "").trim()
        if (sanitized.isEmpty()) return 0L

        // Strip trailing operator while user is mid-expression (e.g., "12+")
        val normalized = sanitized.trimEnd('+', '-')
        if (normalized.isEmpty()) return 0L

        var total = BigDecimal.ZERO
        var sign = 1
        var index = 0
        val length = normalized.length

        while (index < length) {
            val ch = normalized[index]
            if (ch == '+') {
                sign = 1
                index++
                continue
            } else if (ch == '-') {
                sign = -1
                index++
                continue
            }

            val start = index
            var dotCount = 0
            while (index < length && (normalized[index].isDigit() || normalized[index] == '.')) {
                if (normalized[index] == '.') {
                    dotCount++
                    if (dotCount > 1) return null
                }
                index++
            }

            if (index == start) return null
            val token = normalized.substring(start, index)
            val parsed = token.toBigDecimalOrNull() ?: return null
            total = if (sign >= 0) total.add(parsed) else total.subtract(parsed)
        }

        val centsDecimal = total
            .multiply(BigDecimal(100))
            .setScale(0, RoundingMode.HALF_UP)

        val centsLong = runCatching { centsDecimal.longValueExact() }.getOrNull() ?: return null
        if (centsLong > MAX_CENTS || centsLong < -MAX_CENTS) return null
        return centsLong
    }

    fun appendInput(current: String, token: String): String {
        if (token.isEmpty()) return current
        val ch = token[0]
        return when (ch) {
            in '0'..'9' -> {
                val segment = currentSegment(current)
                // Limit fractional digits to 2 places
                val dotIndex = segment.indexOf('.')
                if (dotIndex >= 0 && segment.length - dotIndex > 2) {
                    return current
                }
                // Limit integer digits per operand to 9
                val intPartLen = if (dotIndex >= 0) dotIndex else segment.length
                if (dotIndex < 0 && intPartLen >= 9) {
                    return current
                }
                if (segment == "0") {
                    current.dropLast(1) + ch
                } else {
                    current + ch
                }
            }
            '.' -> {
                val segment = currentSegment(current)
                when {
                    segment.contains('.') -> current
                    segment.isEmpty() -> "${current}0."
                    else -> "$current."
                }
            }
            '+', '-' -> {
                if (current.isEmpty()) {
                    return current
                }
                val last = current.last()
                when {
                    last == '+' || last == '-' -> current.dropLast(1) + ch
                    last == '.' -> current.dropLast(1) + ch
                    else -> current + ch
                }
            }
            else -> current
        }
    }

    fun backspace(current: String): String {
        return if (current.isEmpty()) "" else current.dropLast(1)
    }

    fun hasPendingOperator(expression: String): Boolean {
        val trimmed = expression.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.drop(1).any { it == '+' || it == '-' }
    }

    private fun currentSegment(expression: String): String {
        val lastOp = maxOf(expression.lastIndexOf('+'), expression.lastIndexOf('-'))
        return if (lastOp >= 0) expression.substring(lastOp + 1) else expression
    }
}
