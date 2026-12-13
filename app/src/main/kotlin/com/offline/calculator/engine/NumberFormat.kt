package com.offline.calculator.engine

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs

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
}
