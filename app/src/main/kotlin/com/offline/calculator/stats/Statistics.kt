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
    fun histogram(data: List<Double>): List<Triple<Double, Double, Int>> =
        histogramOf(data).groups.map { Triple(it.from, it.to, it.count) }

    /** The most groups a histogram may have. */
    const val MAX_GROUPS = 200

    /**
     * Groups of width [step] from [from] to [to]; any of the three left null is chosen automatically.
     * A value belongs to the group whose lower end it reaches; the last group also holds [to] itself.
     * Values outside the range are counted in [Histogram.outside].
     */
    fun histogramOf(data: List<Double>, from: Double? = null, to: Double? = null, step: Double? = null): Histogram {
        if (data.isEmpty()) return Histogram(emptyList(), 0)
        if (listOfNotNull(from, to, step).any { !it.isFinite() }) throw CalcException("Use ordinary numbers")
        if (step != null && step <= 0) throw CalcException("The step must be above 0")
        val low = from ?: data.min()
        val high = to ?: data.max()
        if (low >= high) {
            // Every value equal and nothing chosen: one group around it.
            if (from == null && to == null && data.min() == data.max()) {
                return Histogram(listOf(Group(low - 0.5, high + 0.5, data)), 0)
            }
            throw CalcException("The end must be above the start")
        }
        val width = step ?: ((high - low) / ceil(log2(data.size.toDouble()) + 1).toInt().coerceIn(1, 20))
        val needed = ceil((high - low) / width - 1e-9)
        if (needed > MAX_GROUPS) throw CalcException("That makes ${needed.toLong()} groups; the most is $MAX_GROUPS")
        val count = needed.toInt().coerceAtLeast(1)
        val buckets = List(count) { mutableListOf<Double>() }
        var outside = 0
        val slack = 1e-9 * maxOf(1.0, abs(low), abs(high))
        data.forEach { value ->
            if (value < low - slack || value > high + slack) {
                outside++
            } else {
                buckets[floor((value - low) / width + 1e-9).toInt().coerceIn(0, count - 1)].add(value)
            }
        }
        return Histogram(
            List(count) { Group(low + it * width, minOf(low + (it + 1) * width, high), buckets[it]) },
            outside,
        )
    }
}

/** One bar of a histogram and the values in it. */
data class Group(val from: Double, val to: Double, val values: List<Double>) {
    val count get() = values.size
}

data class Histogram(val groups: List<Group>, val outside: Int)

/** Texts the statistics screens keep between sessions: chart set-ups and probability boxes. */
object StatsPrefs {
    private const val ITEM = '\u001D'
    private const val FIELD = '\u001E'

    fun encode(values: Map<String, String>) =
        values.entries.joinToString("$ITEM") { "${it.key}$FIELD${it.value.filter { c -> c >= ' ' }}" }

    fun decode(text: String): Map<String, String> = text.split(ITEM).mapNotNull {
        val pair = it.split(FIELD, limit = 2)
        if (pair.size == 2 && pair[0].isNotEmpty()) pair[0] to pair[1] else null
    }.toMap()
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
