package com.offline.calculator.indexes

import com.offline.calculator.engine.CalcException
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/** Price index numbers: one item, a weighted table of items, chains of years, and the usual aggregate indices. */
object IndexNumbers {
    /** I = Q₁ ÷ Q₀ × 100, for a price in the base year Q₀ and in the year in question Q₁. */
    fun index(q0: Double, q1: Double): Double {
        if (q0 == 0.0) throw CalcException("The base price cannot be 0")
        return q1 / q0 * 100
    }

    fun price(q0: Double, index: Double): Double = q0 * index / 100

    fun basePrice(q1: Double, index: Double): Double {
        if (index == 0.0) throw CalcException("The index cannot be 0")
        return q1 * 100 / index
    }

    /** One line of a weighted table. */
    class Item(val q0: Double, val q1: Double, val weight: Double)

    class CompositeRow(val index: Double, val weighted: Double)

    /** Ī = ΣIw ÷ Σw. */
    class Composite(val rows: List<CompositeRow>, val sumWeights: Double, val sumWeighted: Double, val value: Double)

    fun composite(items: List<Item>): Composite {
        if (items.isEmpty()) throw CalcException("Add at least one item")
        val rows = items.map { CompositeRow(index(it.q0, it.q1), index(it.q0, it.q1) * it.weight) }
        val sumWeights = items.sumOf { it.weight }
        if (sumWeights == 0.0) throw CalcException("The weights cannot add up to 0")
        val sumWeighted = rows.sumOf { it.weighted }
        return Composite(rows, sumWeights, sumWeighted, sumWeighted / sumWeights)
    }

    /** The one value found by [missing], and what it is. */
    class Missing(val name: String, val value: Double)

    /**
     * Rows of (index, weight) and the composite index they must give. Exactly one of all the numbers is left null
     * and is worked out from Ī·Σw = ΣIw.
     */
    fun missing(rows: List<Pair<Double?, Double?>>, target: Double): Missing {
        val blanks = rows.sumOf { (if (it.first == null) 1 else 0) + (if (it.second == null) 1 else 0) }
        if (blanks != 1) throw CalcException("Leave exactly one box empty")
        val at = rows.indexOfFirst { it.first == null || it.second == null }
        val others = rows.filterIndexed { i, _ -> i != at }.map { (it.first ?: 0.0) to (it.second ?: 0.0) }
        val sumIw = others.sumOf { it.first * it.second }
        val sumW = others.sumOf { it.second }
        val row = rows[at]
        return if (row.first == null) {
            val w = row.second ?: 0.0
            if (w == 0.0) throw CalcException("The weight of that row cannot be 0")
            Missing("Index of row ${at + 1}", (target * (sumW + w) - sumIw) / w)
        } else {
            val i = row.first ?: 0.0
            if (target == i) throw CalcException("Cannot be found: that index equals the composite index")
            Missing("Weight of row ${at + 1}", (sumIw - target * sumW) / (target - i))
        }
    }

    /** I(2 on 0) from I(1 on 0) and I(2 on 1): the index of year 2 on year 0 when year 1 is in between. */
    fun chain(first: Double, second: Double): Double = first * second / 100

    /** A series of indices moved to a new base: the entry at [base] becomes 100. */
    fun rebase(series: List<Double>, base: Int): List<Double> {
        val at = series.getOrNull(base) ?: throw CalcException("There is no such year")
        if (at == 0.0) throw CalcException("The index of the new base year cannot be 0")
        return series.map { it / at * 100 }
    }

    /** A rise of 20% is an index of 120, so the change is the index minus 100. */
    fun percentChange(index: Double): Double = index - 100

    /** What money of a later year is worth in base-year terms: value ÷ index × 100. */
    fun deflate(value: Double, index: Double): Double {
        if (index == 0.0) throw CalcException("The index cannot be 0")
        return value * 100 / index
    }

    /** Prices and quantities of one item in the base year (0) and the year in question (1). */
    class Price(val p0: Double, val p1: Double, val q0: Double, val q1: Double)

    class Aggregates(
        val laspeyres: Double, val paasche: Double, val fisher: Double, val marshallEdgeworth: Double,
        val dutot: Double, val carli: Double, val jevons: Double,
    )

    fun aggregates(items: List<Price>): Aggregates {
        if (items.isEmpty()) throw CalcException("Add at least one item")
        fun ratio(top: Double, bottom: Double, what: String): Double {
            if (bottom == 0.0) throw CalcException("$what cannot be worked out: a total is 0")
            return top / bottom * 100
        }
        val laspeyres = ratio(items.sumOf { it.p1 * it.q0 }, items.sumOf { it.p0 * it.q0 }, "Laspeyres")
        val paasche = ratio(items.sumOf { it.p1 * it.q1 }, items.sumOf { it.p0 * it.q1 }, "Paasche")
        val marshall = ratio(items.sumOf { it.p1 * (it.q0 + it.q1) }, items.sumOf { it.p0 * (it.q0 + it.q1) }, "Marshall–Edgeworth")
        val dutot = ratio(items.sumOf { it.p1 }, items.sumOf { it.p0 }, "Dutot")
        if (items.any { it.p0 <= 0 || it.p1 <= 0 }) throw CalcException("Carli and Jevons need positive prices")
        val relatives = items.map { it.p1 / it.p0 }
        return Aggregates(
            laspeyres, paasche, sqrt(laspeyres * paasche), marshall, dutot,
            relatives.average() * 100, exp(relatives.sumOf { ln(it) } / relatives.size) * 100,
        )
    }
}
