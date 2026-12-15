package com.offline.calculator.solver

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.NumberFormat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

data class Complex(val re: Double, val im: Double = 0.0) {
    operator fun plus(o: Complex) = Complex(re + o.re, im + o.im)
    operator fun minus(o: Complex) = Complex(re - o.re, im - o.im)
    operator fun times(o: Complex) = Complex(re * o.re - im * o.im, re * o.im + im * o.re)
    operator fun div(o: Complex): Complex {
        val d = o.re * o.re + o.im * o.im
        return Complex((re * o.re + im * o.im) / d, (im * o.re - re * o.im) / d)
    }
    val size get() = hypot(re, im)

    fun text(): String {
        if (im == 0.0) return NumberFormat.format(re, 10)
        val imaginary = NumberFormat.format(abs(im), 10).let { if (it == "1") "i" else "${it}i" }
        if (re == 0.0) return if (im < 0) "−$imaginary" else imaginary
        return NumberFormat.format(re, 10) + (if (im < 0) " − " else " + ") + imaginary
    }
}

/** Roots of polynomials, including complex and repeated ones. */
object Polynomial {
    private fun value(c: DoubleArray, z: Complex) = c.fold(Complex(0.0)) { total, a -> total * z + Complex(a) }

    private fun derivative(c: DoubleArray) = DoubleArray(c.size - 1) { c[it] * (c.size - 1 - it) }

    /** How large the terms are at z, to judge whether a residual is really zero. */
    private fun scale(c: DoubleArray, z: Complex) = c.fold(0.0) { total, a -> total * z.size + abs(a) }

    /** [coefficients] run from the highest power down to the constant. */
    fun roots(coefficients: List<Double>): List<Complex> {
        if (coefficients.any { !it.isFinite() }) throw CalcException("Check the numbers")
        val first = coefficients.indexOfFirst { it != 0.0 }
        if (first < 0) throw CalcException("Every x is a solution")
        var c = coefficients.drop(first).toDoubleArray()
        if (c.size == 1) throw CalcException("No solution")
        var zeros = 0
        while (c.last() == 0.0) {
            c = c.copyOf(c.size - 1)
            zeros++
        }
        val monic = DoubleArray(c.size) { c[it] / c[0] }
        val found = List(zeros) { Complex(0.0) } + if (monic.size > 1) polish(monic, iterate(monic)) else emptyList()
        return found.map(::tidy).sortedWith(compareBy({ abs(it.im) }, { it.re }, { -it.im }))
    }

    /** Durand–Kerner: improves all the roots together. */
    private fun iterate(c: DoubleArray): List<Complex> {
        val n = c.size - 1
        val radius = (1..n).maxOf { abs(c[it]).pow(1.0 / it) }
        val z = MutableList(n) { Complex(radius * cos(2 * PI * it / n + 0.4), radius * sin(2 * PI * it / n + 0.4)) }
        repeat(1000) {
            var moved = 0.0
            for (i in 0 until n) {
                var others = Complex(1.0)
                for (j in 0 until n) if (j != i) others *= z[i] - z[j]
                if (others.size == 0.0) others = Complex(1e-12, 1e-12)
                val step = value(c, z[i]) / others
                z[i] -= step
                moved = max(moved, step.size / max(1.0, z[i].size))
            }
            if (moved < 1e-15) return z
        }
        return z
    }

    /** Repeated roots come out as a small cluster; this replaces each cluster by one accurate value. */
    private fun polish(c: DoubleArray, roots: List<Complex>): List<Complex> {
        val left = roots.toMutableList()
        val result = mutableListOf<Complex>()
        while (left.isNotEmpty()) {
            val seed = left.removeAt(0)
            val cluster = listOf(seed) + left.filter { (it - seed).size <= 0.02 * max(1.0, seed.size) }
            var accepted = false
            for (count in cluster.size downTo 2) {
                val members = cluster.sortedBy { (it - seed).size }.take(count)
                // A root repeated m times is a simple root of the (m−1)th derivative.
                var d = c
                repeat(count - 1) { d = derivative(d) }
                var z = members.fold(Complex(0.0)) { a, b -> a + b } / Complex(count.toDouble())
                val slope = derivative(d)
                repeat(50) {
                    val gradient = value(slope, z)
                    if (gradient.size > 0.0) z -= value(d, z) / gradient
                }
                if (value(c, z).size <= 1e-11 * scale(c, z) && (z - seed).size <= 0.02 * max(1.0, seed.size)) {
                    members.drop(1).forEach { left.remove(it) }
                    repeat(count) { result += z }
                    accepted = true
                    break
                }
            }
            if (!accepted) result += seed
        }
        return result
    }

    private fun tidy(z: Complex): Complex {
        fun near(v: Double) = Math.rint(v).let { if (abs(v - it) < 1e-9 * max(1.0, abs(v))) it + 0.0 else v }
        val small = 1e-9 * max(1.0, z.size)
        return Complex(if (abs(z.re) < small) 0.0 else near(z.re), if (abs(z.im) < small) 0.0 else near(z.im))
    }
}

/** Simultaneous linear equations. */
object LinearSystem {
    /** Each row holds the coefficients followed by the number after "=". */
    fun solve(rows: List<List<Double>>): List<Double> {
        val n = rows.size
        if (rows.any { row -> row.size != n + 1 || row.any { !it.isFinite() } }) throw CalcException("Check the numbers")
        val m = Array(n) { rows[it].toDoubleArray() }
        // Scaling each equation makes "almost zero" mean the same for all of them.
        m.forEach { row ->
            val largest = (0 until n).maxOf { abs(row[it]) }
            if (largest > 0) for (i in row.indices) row[i] /= largest
        }
        var rank = 0
        for (column in 0 until n) {
            val pivot = (rank until n).maxBy { abs(m[it][column]) }
            if (abs(m[pivot][column]) < 1e-10) continue
            m[pivot] = m[rank].also { m[rank] = m[pivot] }
            for (r in 0 until n) {
                if (r == rank) continue
                val factor = m[r][column] / m[rank][column]
                for (k in column..n) m[r][k] -= factor * m[rank][k]
            }
            rank++
        }
        if (rank < n) {
            val impossible = (rank until n).any { abs(m[it][n]) > 1e-9 * max(1.0, abs(m[it][n])) }
            throw CalcException(if (impossible) "No solution" else "Infinitely many solutions")
        }
        return (0 until n).map { i ->
            val x = m[i][n] / m[i][i]
            if (abs(x) < 1e-12) 0.0 else x
        }
    }
}

/** Systems with any number of equations and unknowns. */
object Equations {
    private fun format(value: Double) = NumberFormat.format(if (abs(value) < 1e-12) 0.0 else value, 10)

    /** "3 − 2y + z" style text for a constant and the multiples of the free unknowns. */
    private fun expression(constant: Double, terms: List<Pair<Double, Char>>): String {
        val used = terms.filter { abs(it.first) >= 1e-12 }
        val text = StringBuilder()
        if (abs(constant) >= 1e-12 || used.isEmpty()) text.append(format(constant))
        used.forEach { (factor, name) ->
            val size = format(abs(factor)).let { if (it == "1") "" else it }
            if (text.isEmpty()) text.append(if (factor < 0) "−" else "").append(size).append(name)
            else text.append(if (factor < 0) " − " else " + ").append(size).append(name)
        }
        return text.toString()
    }

    /**
     * Solves the equations in [rows] (each holds the [unknowns] coefficients, then the number after "=").
     * There may be more or fewer equations than unknowns. Returns lines to show: the values, a
     * description of all solutions when there are many, or the reason there is none.
     */
    fun describe(rows: List<List<Double>>, unknowns: Int, names: String): List<String> {
        if (rows.isEmpty()) throw CalcException("Add an equation")
        if (rows.any { row -> row.size != unknowns + 1 || row.any { !it.isFinite() } }) throw CalcException("Check the numbers")
        val m = Array(rows.size) { rows[it].toDoubleArray() }
        // Scaling each equation makes "almost zero" mean the same for all of them.
        m.forEach { row ->
            val largest = row.maxOf { abs(it) }
            if (largest > 0) for (i in row.indices) row[i] /= largest
        }
        val pivotColumns = mutableListOf<Int>()
        var rank = 0
        for (column in 0 until unknowns) {
            if (rank == m.size) break
            val pivot = (rank until m.size).maxBy { abs(m[it][column]) }
            if (abs(m[pivot][column]) < 1e-10) continue
            m[pivot] = m[rank].also { m[rank] = m[pivot] }
            val divisor = m[rank][column]
            for (k in column..unknowns) m[rank][k] /= divisor
            for (r in m.indices) {
                if (r == rank) continue
                val factor = m[r][column]
                if (factor != 0.0) for (k in column..unknowns) m[r][k] -= factor * m[rank][k]
            }
            pivotColumns += column
            rank++
        }
        if ((rank until m.size).any { abs(m[it][unknowns]) > 1e-9 }) {
            // The equations disagree. With more equations than unknowns, give the closest fit.
            if (rank == unknowns && rows.size > unknowns) {
                val normal = List(unknowns) { i ->
                    List(unknowns + 1) { j -> rows.sumOf { it[i] * it[j] } }
                }
                val fit = runCatching { LinearSystem.solve(normal) }.getOrNull()
                if (fit != null) {
                    return listOf("No exact solution. Closest fit:") + fit.mapIndexed { i, v -> "${names[i]} = ${format(v)}" }
                }
            }
            throw CalcException("No solution")
        }
        if (rank == unknowns) {
            return List(unknowns) { i -> "${names[pivotColumns[i]]} = ${format(m[i][unknowns])}" }
        }
        val free = (0 until unknowns).filter { it !in pivotColumns }
        val lines = mutableListOf("Infinitely many solutions")
        for (column in 0 until unknowns) {
            val row = pivotColumns.indexOf(column)
            lines += if (row < 0) {
                "${names[column]} = any value"
            } else {
                "${names[column]} = " + expression(m[row][unknowns], free.map { -m[row][it] to names[it] })
            }
        }
        return lines
    }
}

/** Finds out whether a function is a polynomial, and if so which. */
object PolynomialFit {
    private const val NODES = MAX_DEGREE + 1

    /**
     * The coefficients (highest power first, without leading zeros) of [f] if it is a polynomial of
     * degree up to [MAX_DEGREE], else null. A constant gives a single coefficient.
     */
    fun of(f: (Double) -> Double): List<Double>? {
        val values = DoubleArray(NODES) { f(it.toDouble()) }
        if (values.any { !it.isFinite() }) return null
        val scale = max(1.0, values.maxOf { abs(it) })
        // Newton's forward differences at 0, 1, 2 … give the polynomial in the basis x(x-1)(x-2)…
        val diffs = values.copyOf()
        val newton = DoubleArray(NODES)
        var factorial = 1.0
        for (k in 0 until NODES) {
            newton[k] = diffs[0] / factorial
            for (i in 0 until NODES - k - 1) diffs[i] = diffs[i + 1] - diffs[i]
            factorial *= (k + 1)
        }
        var degree = 0
        for (k in 0 until NODES) {
            // Rounding noise in a k-th difference is about 2^k times the size of the values.
            val noise = 1e-9 * scale * 2.0.pow(k) / (1..k).fold(1.0) { a, b -> a * b }
            if (abs(newton[k]) > noise) degree = k
        }
        // Expand the Newton form into powers of x.
        var powers = doubleArrayOf(0.0)
        var basis = doubleArrayOf(1.0)
        for (k in 0..degree) {
            powers = DoubleArray(max(powers.size, basis.size)) { i -> powers.getOrElse(i) { 0.0 } + newton[k] * basis.getOrElse(i) { 0.0 } }
            // basis *= (x - k), stored from the constant up
            val next = DoubleArray(basis.size + 1)
            for (i in basis.indices) {
                next[i + 1] += basis[i]
                next[i] -= k * basis[i]
            }
            basis = next
        }
        val coefficients = powers.copyOf(degree + 1).reversed()
        // A real polynomial also fits everywhere else; most other functions do not.
        for (x in doubleArrayOf(-3.7, 0.123, 5.5, 12.25, -8.1, 0.5)) {
            val expected = f(x)
            val actual = coefficients.fold(0.0) { total, c -> total * x + c }
            val magnitude = coefficients.fold(0.0) { total, c -> total * abs(x) + abs(c) }
            if (!expected.isFinite() || abs(expected - actual) > 1e-7 * (1 + abs(expected) + magnitude)) return null
        }
        // Tidy numbers that rounding left a hair off a whole or simple value.
        return coefficients.map { c -> Math.rint(c * 1e9) / 1e9 }.map { if (abs(it) < 1e-12) 0.0 else it }
            .let { list -> list.dropWhile { it == 0.0 }.ifEmpty { listOf(0.0) } }
    }
}
