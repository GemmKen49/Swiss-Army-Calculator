package com.offline.calculator.engine

import com.offline.calculator.graph.GraphMath
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

/** Numerical ∫, d/dx, Σ and SOLVE. */
object Numerics {
    private val inner = sqrt(5 - 2 * sqrt(10.0 / 7)) / 3
    private val outer = sqrt(5 + 2 * sqrt(10.0 / 7)) / 3
    private val nodes = doubleArrayOf(0.0, -inner, inner, -outer, outer)
    private val innerWeight = (322 + 13 * sqrt(70.0)) / 900
    private val outerWeight = (322 - 13 * sqrt(70.0)) / 900
    private val weights = doubleArrayOf(128.0 / 225, innerWeight, innerWeight, outerWeight, outerWeight)

    /** Five point Gauss–Legendre rule; it never evaluates the end points themselves. */
    private fun gauss(a: Double, b: Double, f: (Double) -> Double): Double {
        val middle = (a + b) / 2
        val half = (b - a) / 2
        var total = 0.0
        for (i in nodes.indices) {
            val y = f(middle + half * nodes[i])
            if (!y.isFinite()) throw CalcException("Cannot integrate: undefined inside the range")
            total += weights[i] * y
        }
        return total * half
    }

    fun integrate(a: Double, b: Double, f: (Double) -> Double): Double {
        if (!a.isFinite() || !b.isFinite()) throw CalcException("Integral limits must be finite")
        if (a == b) return 0.0
        val pieces = 16
        val width = (b - a) / pieces
        val coarse = DoubleArray(pieces) { gauss(a + it * width, a + (it + 1) * width, f) }
        val tolerance = 1e-11 * max(1.0, coarse.sumOf { abs(it) }) / pieces
        var unresolved = 0.0
        var intervals = 0
        fun refine(low: Double, high: Double, whole: Double, depth: Int): Double {
            if (++intervals > 20_000) throw CalcException("Cannot integrate accurately")
            val middle = (low + high) / 2
            val left = gauss(low, middle, f)
            val right = gauss(middle, high, f)
            val error = abs(left + right - whole)
            if (error <= tolerance) return left + right
            if (depth >= 40) {
                unresolved += error
                return left + right
            }
            return refine(low, middle, left, depth + 1) + refine(middle, high, right, depth + 1)
        }
        var total = 0.0
        for (i in 0 until pieces) total += refine(a + i * width, a + (i + 1) * width, coarse[i], 0)
        if (unresolved > 1e-6 * max(1.0, abs(total))) throw CalcException("Integral does not converge")
        return if (abs(total) < 1e-13) 0.0 else total
    }

    /** Central differences with Richardson extrapolation. */
    fun derivative(at: Double, f: (Double) -> Double): Double {
        val h = 1e-3 * max(1.0, abs(at))
        fun central(step: Double) = (f(at + step) - f(at - step)) / (2 * step)
        val d1 = central(h)
        val d2 = central(h / 2)
        val d3 = central(h / 4)
        val r1 = (4 * d2 - d1) / 3
        val r2 = (4 * d3 - d2) / 3
        val value = (16 * r2 - r1) / 15
        if (!value.isFinite() || abs(r2 - r1) > 1e-3 * max(1.0, abs(value))) {
            throw CalcException("No derivative at this point")
        }
        return if (abs(value) < 1e-9) 0.0 else value
    }

    fun sum(from: Double, to: Double, f: (Double) -> Double): Double {
        if (from != floor(from) || to != floor(to) || from > to || abs(from) > 1e9 || abs(to) > 1e9) {
            throw CalcException("Σ needs whole numbers, lower then upper")
        }
        if (to - from > 100_000) throw CalcException("Σ has too many terms")
        var total = 0.0
        var k = from
        while (k <= to) {
            total += f(k)
            k++
        }
        return total
    }

    /** A root of f, preferring the one closest to [guess]; wider ranges are tried if needed. */
    fun solve(guess: Double, f: (Double) -> Double): Double {
        for (reach in doubleArrayOf(10.0, 1_000.0, 100_000.0)) {
            val roots = GraphMath.roots(guess - reach, guess + reach, samples = 2000, limit = 200, f = f)
            roots.minByOrNull { abs(it - guess) }?.let { root ->
                val rounded = Math.rint(root * 1e9) / 1e9
                return if (abs(f(rounded)) <= abs(f(root))) rounded else root
            }
        }
        throw CalcException("No solution found")
    }
}
