package com.offline.calculator.stats

import com.offline.calculator.engine.CalcException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.sqrt

/** The usual figures for one list of numbers. */
data class Summary(
    val count: Int,
    val sum: Double,
    val sumOfSquares: Double,
    val mean: Double,
    val median: Double,
    /** The most frequent values; empty when every value appears once. */
    val modes: List<Double>,
    val min: Double,
    val max: Double,
    val lowerQuartile: Double,
    val upperQuartile: Double,
    /** Spread of the whole population (σ). */
    val populationDeviation: Double,
    /** Estimate from a sample (s); null for a single value. */
    val sampleDeviation: Double?,
)

object Statistics {
    private fun median(sorted: List<Double>): Double {
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[middle] else sorted[middle - 1] / 2 + sorted[middle] / 2
    }

    /** Quartiles are the medians of the two halves, leaving out the middle value, as Casio does. */
    fun summary(data: List<Double>): Summary? {
        if (data.isEmpty()) return null
        val sorted = data.sorted()
        val n = sorted.size
        val sum = sorted.sum()
        val mean = sum / n
        val squares = sorted.sumOf { (it - mean) * (it - mean) }
        val counts = sorted.groupingBy { it }.eachCount()
        val most = counts.values.max()
        val half = n / 2
        return Summary(
            count = n,
            sum = sum,
            sumOfSquares = sorted.sumOf { it * it },
            mean = mean,
            median = median(sorted),
            modes = if (most == 1) emptyList() else counts.filterValues { it == most }.keys.sorted(),
            min = sorted.first(),
            max = sorted.last(),
            lowerQuartile = if (half == 0) sorted[0] else median(sorted.take(half)),
            upperQuartile = if (half == 0) sorted[0] else median(sorted.takeLast(half)),
            populationDeviation = sqrt(squares / n),
            sampleDeviation = if (n > 1) sqrt(squares / (n - 1)) else null,
        )
    }

    /** Equal-width groups for a histogram: (from, to, how many). The last includes its upper end. */
    fun histogram(data: List<Double>): List<Triple<Double, Double, Int>> {
        if (data.isEmpty()) return emptyList()
        val min = data.min()
        val max = data.max()
        if (min == max) return listOf(Triple(min - 0.5, max + 0.5, data.size))
        val groups = ceil(log2(data.size.toDouble()) + 1).toInt().coerceIn(1, 20)
        val width = (max - min) / groups
        val counts = IntArray(groups)
        data.forEach { counts[floor((it - min) / width).toInt().coerceIn(0, groups - 1)]++ }
        return List(groups) { Triple(min + it * width, min + (it + 1) * width, counts[it]) }
    }
}

object Probability {
    fun normalDensity(x: Double, mean: Double, deviation: Double): Double {
        val z = (x - mean) / deviation
        return exp(-z * z / 2) / (deviation * sqrt(2 * PI))
    }

    /** The chance that a standard normal value is below [z]. */
    private fun standard(z: Double): Double {
        val x = abs(z) / sqrt(2.0)
        val tail = if (x < 2.5) {
            // Series for erf, accurate near the middle.
            var term = x
            var total = x
            var n = 0
            while (abs(term) > 1e-17 && n < 200) {
                n++
                term *= -x * x / n
                total += term / (2 * n + 1)
            }
            1 - 2 / sqrt(PI) * total
        } else {
            // Continued fraction for erfc, accurate in the tails.
            var fraction = x
            for (k in 60 downTo 1) fraction = x + k / 2.0 / fraction
            exp(-x * x) / sqrt(PI) / fraction
        }
        return if (z >= 0) 1 - tail / 2 else tail / 2
    }

    private fun checkSpread(mean: Double, deviation: Double) {
        if (!mean.isFinite() || !deviation.isFinite() || deviation <= 0) {
            throw CalcException("The standard deviation must be above 0")
        }
    }

    /** P(low < X < high) for a normal distribution. */
    fun normalBetween(low: Double, high: Double, mean: Double, deviation: Double): Double {
        checkSpread(mean, deviation)
        if (low > high) throw CalcException("The lower limit is above the upper limit")
        val a = (low - mean) / deviation
        val b = (high - mean) / deviation
        // Using the near tail keeps small answers accurate.
        return if (a > 0) standard(-a) - standard(-b) else standard(b) - standard(a)
    }

    /** The value with [area] of the distribution below it. */
    fun inverseNormal(area: Double, mean: Double, deviation: Double): Double {
        checkSpread(mean, deviation)
        if (!(area > 0 && area < 1)) throw CalcException("The area must be between 0 and 1")
        var low = -40.0
        var high = 40.0
        repeat(200) {
            val middle = (low + high) / 2
            if (standard(middle) < area) low = middle else high = middle
        }
        return mean + deviation * (low + high) / 2
    }

    /** P(X = k) for every k from 0 to [trials]. */
    fun binomial(trials: Double, chance: Double): DoubleArray {
        if (trials != floor(trials) || trials < 0 || trials > 10_000) {
            throw CalcException("Trials must be a whole number up to 10 000")
        }
        if (!(chance in 0.0..1.0)) throw CalcException("The probability must be between 0 and 1")
        val n = trials.toInt()
        if (chance == 0.0 || chance == 1.0) return DoubleArray(n + 1) { if (it == (chance * n).toInt()) 1.0 else 0.0 }
        // Logarithms keep very large and very small factors in range.
        var choose = 0.0
        return DoubleArray(n + 1) { k ->
            if (k > 0) choose += ln((n - k + 1).toDouble()) - ln(k.toDouble())
            exp(choose + k * ln(chance) + (n - k) * ln(1 - chance))
        }
    }
}
