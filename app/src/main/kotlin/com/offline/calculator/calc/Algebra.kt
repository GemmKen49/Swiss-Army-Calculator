package com.offline.calculator.calc

import com.offline.calculator.engine.NumberFormat
import kotlin.math.abs
import kotlin.random.Random

/** One term's powers, one per letter in order: [2, 1] is a²b with the letters (a, b). */
typealias Powers = List<Int>

/**
 * Tidies an expression that still holds letters with no value, such as a+1+1 or a*2.
 *
 * The expression is only ever evaluated as numbers: it is tried at a handful of values for the letters and the
 * result is fitted to a sum of terms like 3a²b. The fit is checked at further values, so something that is not
 * such a sum (sin(a), 1/a, √a) is never reshaped wrongly; the caller then keeps what was typed.
 */
object Algebra {
    /** The highest total power tried, which shrinks as letters are added so the fit stays quick and steady. */
    private fun maxDegree(letters: Int): Int = when (letters) {
        1 -> 6
        2 -> 5
        3 -> 4
        4 -> 3
        else -> -1
    }

    /** Letters in the order they are written: a, A, b, B …. */
    val letterOrder: Comparator<Char> = compareBy<Char>({ it.lowercaseChar() }, { it.isUpperCase() })

    /**
     * The terms of [f] as powers of [count] letters, or null if [f] is not a sum of terms with whole-number powers
     * (or has too many letters). [f] gets one value per letter and may throw or return NaN where it is undefined.
     */
    fun fit(count: Int, f: (DoubleArray) -> Double): Map<Powers, Double>? {
        val top = maxDegree(count)
        if (top < 0) return null
        for (degree in 0..top) fitDegree(count, degree, f)?.let { return it }
        return null
    }

    private fun powersUpTo(count: Int, degree: Int): List<Powers> {
        val all = mutableListOf<Powers>()
        fun build(prefix: List<Int>, left: Int) {
            if (prefix.size == count) {
                all += prefix
                return
            }
            for (power in 0..left) build(prefix + power, left - power)
        }
        build(emptyList(), degree)
        return all.sortedWith(compareBy<Powers> { it.sum() }.thenBy { it.joinToString(",") })
    }

    private fun fitDegree(count: Int, degree: Int, f: (DoubleArray) -> Double): Map<Powers, Double>? {
        val shapes = powersUpTo(count, degree)
        val size = shapes.size
        val random = Random(7919 + count * 31 + degree)
        val checks = 12
        // Wide enough that a curve such as sin(a) in degrees, which is almost a straight line near 0, shows it is not one.
        val points = List(size + checks) { DoubleArray(count) { random.nextDouble(-3.0, 3.0) } }
        val values = DoubleArray(points.size)
        for (i in points.indices) {
            val v = try { f(points[i]) } catch (_: Exception) { return null }
            if (!v.isFinite()) return null
            values[i] = v
        }
        fun monomial(shape: Powers, point: DoubleArray): Double {
            var product = 1.0
            for (i in shape.indices) repeat(shape[i]) { product *= point[i] }
            return product
        }
        // Solve for the coefficients at the first points.
        val matrix = Array(size) { row -> DoubleArray(size + 1) { col -> if (col < size) monomial(shapes[col], points[row]) else values[row] } }
        for (col in 0 until size) {
            var best = col
            for (row in col + 1 until size) if (abs(matrix[row][col]) > abs(matrix[best][col])) best = row
            if (abs(matrix[best][col]) < 1e-12) return null
            val swap = matrix[col]; matrix[col] = matrix[best]; matrix[best] = swap
            for (row in 0 until size) {
                if (row == col) continue
                val factor = matrix[row][col] / matrix[col][col]
                if (factor != 0.0) for (k in col..size) matrix[row][k] -= factor * matrix[col][k]
            }
        }
        // Every coefficient has to be a plain fraction (2, 0.5, 1/3 …). That is what an expression made of
        // + − × ÷ and whole powers gives, and what stops a close-looking curve being passed off as a sum of terms.
        val exact = DoubleArray(size)
        for (k in 0 until size) {
            val c = matrix[k][size] / matrix[k][k]
            exact[k] = if (abs(c) < 1e-9) 0.0 else (ratio(abs(c))?.let { (top, bottom) -> Math.copySign(top.toDouble() / bottom, c) } ?: return null)
        }
        // The tidied terms must then agree with the real expression at points not used for the fit.
        for (i in size until points.size) {
            var predicted = 0.0
            var scale = abs(values[i])
            for (k in 0 until size) {
                val term = exact[k] * monomial(shapes[k], points[i])
                predicted += term
                scale += abs(term)
            }
            if (abs(predicted - values[i]) > 1e-10 * scale + 1e-12) return null
        }
        val kept = LinkedHashMap<Powers, Double>()
        for (k in 0 until size) if (exact[k] != 0.0) kept[shapes[k]] = exact[k]
        return kept
    }

    /** The number a fit reduced to when no letter is left in it. */
    fun constantOf(terms: Map<Powers, Double>): Double? =
        if (terms.keys.all { powers -> powers.all { it == 0 } }) terms.values.firstOrNull() ?: 0.0 else null

    /**
     * Writes the terms out: highest powers first, no spaces, e.g. a²+2a-3 or 2ab. With [fractions] a half is
     * written a/2; without it 0.5a, though a third is always written a/3 because it has no short decimal.
     */
    fun text(letters: List<Char>, terms: Map<Powers, Double>, fractions: Boolean): String {
        val ordered = terms.entries.sortedWith(
            compareByDescending<Map.Entry<Powers, Double>> { it.key.sum() }.thenByDescending { it.key.joinToString(",") { p -> "%02d".format(p) } },
        )
        if (ordered.isEmpty()) return "0"
        return buildString {
            ordered.forEachIndexed { index, (powers, coefficient) ->
                val negative = coefficient < 0
                if (index == 0) {
                    if (negative) append('-')
                } else {
                    append(if (negative) '-' else '+')
                }
                append(term(letters, powers, abs(coefficient), fractions))
            }
        }
    }

    private fun term(letters: List<Char>, powers: Powers, size: Double, fractions: Boolean): String {
        val variables = powers.indices.filter { powers[it] > 0 }.joinToString("") { letters[it] + superscript(powers[it]) }
        val ratio = ratio(size)
        if (ratio != null && ratio.second > 1 && (fractions || !terminates(ratio.second))) {
            val top = if (variables.isEmpty()) "${ratio.first}" else if (ratio.first == 1L) variables else "${ratio.first}$variables"
            return "$top/${ratio.second}"
        }
        val number = if (ratio != null && ratio.second == 1L) ratio.first.toString() else NumberFormat.format(size, 10)
        return when {
            variables.isEmpty() -> number
            number == "1" -> variables
            else -> number + variables
        }
    }

    /** [size] as whole number over whole number with a small bottom, or null (π, √2 …). */
    private fun ratio(size: Double): Pair<Long, Long>? {
        if (size >= 1e12) return null
        for (bottom in 1L..5000L) {
            val top = Math.round(size * bottom)
            if (top >= 1 && abs(size - top.toDouble() / bottom) <= 1e-8 * maxOf(1.0, size)) return top to bottom
        }
        return null
    }

    /** True when 1/[bottom] is a finite decimal: only 2s and 5s divide into it. */
    private fun terminates(bottom: Long): Boolean {
        var rest = bottom
        while (rest % 2 == 0L) rest /= 2
        while (rest % 5 == 0L) rest /= 5
        return rest == 1L
    }

    private fun superscript(power: Int): String =
        if (power == 1) "" else power.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")
}
