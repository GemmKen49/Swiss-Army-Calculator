package com.offline.calculator.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

object NumberFormat {
    /** Rounds to [digits] significant digits and switches to E notation for extreme values. */
    fun format(value: Double, digits: Int = 12): String {
        if (value.isNaN()) return "Undefined"
        if (value.isInfinite()) return if (value > 0) "∞" else "-∞"
        if (value == 0.0) return "0"
        val rounded = BigDecimal(value).round(MathContext(digits, RoundingMode.HALF_UP)).stripTrailingZeros()
        val magnitude = abs(rounded.toDouble())
        return if (magnitude >= 1e12 || magnitude < 1e-9) {
            val exponent = rounded.precision() - rounded.scale() - 1
            val mantissa = rounded.movePointLeft(exponent).stripTrailingZeros().toPlainString()
            "${mantissa}E$exponent"
        } else {
            rounded.toPlainString()
        }
    }

    data class Fraction(val negative: Boolean, val numerator: Long, val denominator: Long)

    /** The simplest fraction equal to [value] to about 12 digits, or null if there is none. */
    fun fraction(value: Double): Fraction? {
        if (!value.isFinite() || abs(value) >= 1e10) return null
        val target = abs(value)
        var previousTop = 0L
        var top = 1L
        var previousBottom = 1L
        var bottom = 0L
        var rest = target
        repeat(40) {
            val whole = floor(rest)
            if (whole > 1e10) return null
            val nextTop = whole.toLong() * top + previousTop
            val nextBottom = whole.toLong() * bottom + previousBottom
            if (nextBottom > 100_000L || nextTop > 10_000_000_000L) return null
            previousTop = top
            top = nextTop
            previousBottom = bottom
            bottom = nextBottom
            if (abs(top.toDouble() / bottom - target) <= 1e-12 * maxOf(1.0, target)) {
                return if (bottom == 1L) null else Fraction(value < 0, top, bottom)
            }
            val part = rest - whole
            if (part < 1e-15) return null
            rest = 1 / part
        }
        return null
    }

    /** Degrees, minutes and seconds: 1.5 becomes 1°30°0°. */
    fun sexagesimal(value: Double): String {
        if (!value.isFinite() || abs(value) >= 1e9) return format(value)
        val hundredths = (abs(value) * 360_000).roundToLong()
        val degrees = hundredths / 360_000
        val minutes = hundredths / 6_000 % 60
        val seconds = format((hundredths % 6_000) / 100.0)
        val sign = if (value < 0 && hundredths != 0L) "-" else ""
        return "$sign$degrees°$minutes°$seconds°"
    }

    /** [value] written as a number times ten to the power [exponent], for the ENG wheel. */
    fun withExponent(value: Double, exponent: Int): String {
        if (!value.isFinite() || value == 0.0) return format(value)
        val rounded = BigDecimal(value).round(MathContext(10, RoundingMode.HALF_UP))
        val mantissa = rounded.movePointLeft(exponent).stripTrailingZeros().toPlainString()
        return if (exponent == 0) mantissa else "${mantissa}E$exponent"
    }

    /** The power of ten of the first digit: 2 for 123.4. */
    fun order(value: Double): Int {
        if (!value.isFinite() || value == 0.0) return 0
        val rounded = BigDecimal(value).round(MathContext(10, RoundingMode.HALF_UP))
        return rounded.precision() - rounded.scale() - 1
    }

    /** Engineering notation: the exponent is a multiple of three, moved by [shift] steps. */
    fun engineering(value: Double, shift: Int = 0): String {
        if (!value.isFinite() || value == 0.0) return format(value)
        val rounded = BigDecimal(value).round(MathContext(10, RoundingMode.HALF_UP))
        val order = rounded.precision() - rounded.scale() - 1
        val exponent = Math.floorDiv(order, 3) * 3 + shift.coerceIn(-3, 3) * 3
        val mantissa = rounded.movePointLeft(exponent).stripTrailingZeros().toPlainString()
        return "${mantissa}E$exponent"
    }
}
