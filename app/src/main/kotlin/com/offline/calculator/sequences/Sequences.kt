package com.offline.calculator.sequences

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/** Showing numbers the way the tools list them. */
object Show {
    /** A value as a decimal, with the simple fraction beside it when there is one: "3/8 (0.375)". */
    fun value(v: Double): String {
        if (v.isNaN()) return "undefined"
        if (v.isInfinite()) return if (v > 0) "∞" else "−∞"
        val decimal = NumberFormat.format(v, 10)
        val fraction = NumberFormat.fraction(v)
        return if (fraction != null && fraction.denominator != 1L && fraction.denominator <= 10_000) {
            "${if (fraction.negative) "−" else ""}${fraction.numerator}/${fraction.denominator} ($decimal)"
        } else {
            decimal
        }
    }

    /** A shorter form for long lists. */
    fun short(v: Double): String = if (v.isNaN()) "undefined" else NumberFormat.format(v, 8)
}

/** a, a + d, a + 2d … */
object Arithmetic {
    fun term(a: Double, d: Double, n: Long) = a + (n - 1) * d

    fun sum(a: Double, d: Double, n: Long) = n / 2.0 * (2 * a + (n - 1) * d)

    fun terms(a: Double, d: Double, count: Int) = List(count) { term(a, d, it + 1L) }

    /** The position of [value] in the sequence if it is a term, or null. */
    fun positionOf(a: Double, d: Double, value: Double): Long? {
        if (abs(d) < 1e-12) return if (abs(value - a) < 1e-9) 1L else null
        val n = (value - a) / d + 1
        val rounded = Math.rint(n)
        return if (abs(n - rounded) < 1e-9 * max(1.0, abs(n)) && rounded >= 1) rounded.toLong() else null
    }

    /** The first term and common difference from the p-th term and the q-th term, or null if p = q. */
    fun fromTwoTerms(p: Long, ap: Double, q: Long, aq: Double): Pair<Double, Double>? {
        if (p == q) return null
        val d = (aq - ap) / (q - p)
        return (ap - (p - 1) * d) to d
    }
}

/** a, ar, ar² … */
object Geometric {
    fun term(a: Double, r: Double, n: Long) = a * r.pow((n - 1).toDouble())

    fun sum(a: Double, r: Double, n: Long): Double =
        if (abs(r - 1) < 1e-12) n * a else a * (1 - r.pow(n.toDouble())) / (1 - r)

    fun terms(a: Double, r: Double, count: Int) = List(count) { term(a, r, it + 1L) }

    /** The sum of all the terms, when there is one: only if the ratio is between −1 and 1. */
    fun infiniteSum(a: Double, r: Double): Double? = when {
        a == 0.0 -> 0.0
        abs(r) < 1 -> a / (1 - r)
        else -> null
    }

    /** The position of [value] if it is a term, or null. */
    fun positionOf(a: Double, r: Double, value: Double): Long? {
        if (a == 0.0) return if (value == 0.0) 1L else null
        if (r <= 0 || abs(r - 1) < 1e-12) return if (abs(value - a) < 1e-9 * max(1.0, abs(a))) 1L else null
        val ratio = value / a
        if (ratio <= 0) return null
        val n = 1 + ln(ratio) / ln(r)
        val rounded = Math.rint(n)
        return if (abs(n - rounded) < 1e-9 * max(1.0, abs(n)) && rounded >= 1) rounded.toLong() else null
    }

    /** Every (first term, ratio) that fits the p-th and q-th terms; two when the gap is even. */
    fun fromTwoTerms(p: Long, ap: Double, q: Long, aq: Double): List<Pair<Double, Double>> {
        if (p == q || ap == 0.0) return emptyList()
        val gap = abs(q - p).toInt()
        val whole = aq / ap
        val root = when {
            whole > 0 -> whole.pow(1.0 / gap)
            gap % 2 == 1 -> -(-whole).pow(1.0 / gap)
            else -> return emptyList()
        }
        // Going from the p-th to the q-th term multiplies by r^(q−p); backwards it divides.
        val ratio = if (q > p) root else 1 / root
        val ratios = if (whole > 0 && gap % 2 == 0) listOf(ratio, -ratio) else listOf(ratio)
        return ratios.map { r -> (ap / r.pow((p - 1).toDouble())) to r }
    }
}

/** One run of terms from a formula or a rule: the first few, and totals over all of them. */
class Run(
    val firstIndex: Int,
    val count: Int,
    /** Up to [SHOWN] terms from the start. */
    val shown: List<Double>,
    val sum: Double,
    /** The sum up to the last quarter of the terms, to tell whether the sums are settling down. */
    val sumBeforeLastQuarter: Double,
    val last: Double,
) {
    /** Terms that die away and a last quarter that adds next to nothing suggest the series adds up to a fixed number. */
    val settles
        get() = count >= 20 &&
            abs(last) <= 1e-6 * max(1.0, abs(sum)) &&
            abs(sum - sumBeforeLastQuarter) <= 1e-6 * max(1.0, abs(sum))

    companion object {
        const val SHOWN = 40
    }
}

/** Sequences given by a formula in n, or by a rule for the next term from the one before. */
object GeneralSequence {
    const val MAX_TERMS = 100_000

    private fun run(first: Int, count: Int, term: (Int) -> Double): Run {
        if (count < 1) throw CalcException("There must be at least one term")
        if (count > MAX_TERMS) throw CalcException("At most $MAX_TERMS terms")
        val shown = ArrayList<Double>()
        var sum = 0.0
        var beforeLastQuarter = 0.0
        var last = 0.0
        for (k in 0 until count) {
            val index = first + k
            val value = term(index)
            if (!value.isFinite()) throw CalcException("Undefined at n = $index")
            if (k < Run.SHOWN) shown += value
            sum += value
            if (k + 1 == count - count / 4) beforeLastQuarter = sum
            last = value
        }
        return Run(first, count, shown, sum, beforeLastQuarter, last)
    }

    /** Terms f(n) for n from [from] to [to]; the formula uses n for the position. */
    fun byFormula(formula: String, from: Int, to: Int): Run {
        if (to < from) throw CalcException("The last n must not be below the first")
        val expression = ExpressionParser.parse(formula, setOf('n'))
        return run(from, to - from + 1) { n -> expression.eval(EvalContext(named = mapOf("n" to n.toDouble()))) }
    }

    /** a₁ = [first]; each next term comes from the rule, which uses a for the term before and n for its own position. */
    fun byRecurrence(rule: String, first: Double, count: Int): Run {
        val expression = ExpressionParser.parse(rule, setOf('n', 'a'))
        var previous = first
        return run(1, count) { n ->
            val value = if (n == 1) first else expression.eval(EvalContext(named = mapOf("n" to n.toDouble(), "a" to previous)))
            previous = value
            value
        }
    }
}

/** Whole-number input such as the number of terms, or null if it is not one in range. */
fun wholeNumber(value: Double?, min: Long = 1, max: Long = 1_000_000_000L): Long? {
    if (value == null || !value.isFinite() || value != floor(value)) return null
    val n = value.toLong()
    return if (n in min..max) n else null
}
