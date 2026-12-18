package com.offline.calculator.graph

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import java.math.BigDecimal
import java.math.MathContext

/** What an arrow diagram says about a rule, for the values that were put in. */
enum class MappingKind(val label: String) {
    ONE_TO_ONE("One-to-one"),
    MANY_TO_ONE("Many-to-one"),
}

/** One arrow: [to] is null where the function has no value at [from]. */
data class Arrow(val from: Double, val to: Double?)

/** The two-column picture: values going in on the left, values coming out on the right. */
object ArrowDiagram {
    const val MAX_VALUES = 40
    const val DEFAULT = "-3..3"

    /**
     * Reads "1, 2, 5", a range such as "-3..3" (step 1), or a range with a step: "0..2 step 0.5".
     * Parts can be mixed with commas or semicolons, and each number may be an expression such as 2π.
     */
    fun parseDomain(text: String): List<Double> {
        val values = ArrayList<Double>()
        for (raw in text.split(',', ';')) {
            val part = raw.trim()
            if (part.isEmpty()) continue
            val dots = part.indexOf("..")
            if (dots < 0) {
                values += number(part)
            } else {
                val from = number(part.substring(0, dots))
                val rest = part.substring(dots + 2)
                val stepAt = Regex("\\s+step\\s+", RegexOption.IGNORE_CASE).find(rest)
                val to = number(if (stepAt == null) rest else rest.substring(0, stepAt.range.first))
                val step = stepAt?.let { number(rest.substring(it.range.last + 1)) } ?: 1.0
                if (step <= 0) throw CalcException("A step must be above 0")
                if (to < from) throw CalcException("A range must go upwards, like -3..3")
                val count = Math.floor((to - from) / step + 1e-9).toLong() + 1
                if (count + values.size > MAX_VALUES) throw CalcException("Use at most $MAX_VALUES values")
                for (i in 0 until count) values += from + i * step
            }
            if (values.size > MAX_VALUES) throw CalcException("Use at most $MAX_VALUES values")
        }
        if (values.isEmpty()) throw CalcException("Type the values to put in")
        // The same number twice would draw the same arrow twice.
        return values.map(::clean).distinct().sorted()
    }

    private fun number(text: String): Double {
        if (text.isBlank()) throw CalcException("A value is missing")
        return ExpressionParser.evaluate(text.trim())
    }

    /** Takes away noise such as 0.30000000000000004 that comes from adding steps. */
    private fun clean(value: Double) = if (value == 0.0) 0.0 else BigDecimal(value).round(MathContext(12)).toDouble()

    /** The arrows for one function; values the function cannot take get no end point. */
    fun arrows(domain: List<Double>, f: (Double) -> Double): List<Arrow> = domain.map { x ->
        val y = try { f(x) } catch (_: Exception) { Double.NaN }
        Arrow(x, if (y.isFinite()) clean(y) else null)
    }

    /** Every value that some arrow lands on, smallest first. */
    fun outputs(all: List<List<Arrow>>): List<Double> =
        all.flatten().mapNotNull { it.to }.distinct().sorted()

    /** One-to-one when no two inputs share an output. */
    fun kind(arrows: List<Arrow>): MappingKind {
        val ends = arrows.mapNotNull { it.to }
        return if (ends.size == ends.distinct().size) MappingKind.ONE_TO_ONE else MappingKind.MANY_TO_ONE
    }
}
