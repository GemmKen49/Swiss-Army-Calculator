package com.offline.calculator.matrix

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.NumberFormat
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** A grid of numbers, stored row by row. */
data class Matrix(val rows: Int, val cols: Int, val values: List<Double>) {
    operator fun get(row: Int, col: Int) = values[row * cols + col]

    val square get() = rows == cols

    private fun build(r: Int, c: Int, f: (Int, Int) -> Double) = Matrix(r, c, List(r * c) { f(it / c, it % c) })

    fun map(f: (Double) -> Double) = copy(values = values.map(f))

    private fun combine(other: Matrix, sign: Int): Matrix {
        if (rows != other.rows || cols != other.cols) throw CalcException("+ and − need matrices of the same size")
        return copy(values = values.indices.map { values[it] + sign * other.values[it] })
    }

    operator fun plus(other: Matrix) = combine(other, 1)

    operator fun minus(other: Matrix) = combine(other, -1)

    operator fun times(other: Matrix): Matrix {
        if (cols != other.rows) {
            throw CalcException("× needs the columns of the first ($cols) to match the rows of the second (${other.rows})")
        }
        return build(rows, other.cols) { r, c -> (0 until cols).sumOf { this[r, it] * other[it, c] } }
    }

    fun transpose() = build(cols, rows) { r, c -> this[c, r] }

    /** Gaussian elimination. Returns the determinant and, when it is not zero, the inverse. */
    private fun eliminate(): Pair<Double, Matrix?> {
        val n = rows
        val m = Array(n) { r -> DoubleArray(2 * n) { c -> if (c < n) this[r, c] else if (c - n == r) 1.0 else 0.0 } }
        val largest = values.maxOf { abs(it) }
        var determinant = 1.0
        for (column in 0 until n) {
            val pivot = (column until n).maxBy { abs(m[it][column]) }
            // Tiny compared with the other numbers means zero apart from rounding.
            if (abs(m[pivot][column]) <= 1e-12 * largest) return 0.0 to null
            if (pivot != column) {
                m[pivot] = m[column].also { m[column] = m[pivot] }
                determinant = -determinant
            }
            val lead = m[column][column]
            determinant *= lead
            for (k in 0 until 2 * n) m[column][k] /= lead
            for (r in 0 until n) {
                if (r == column) continue
                val factor = m[r][column]
                for (k in 0 until 2 * n) m[r][k] -= factor * m[column][k]
            }
        }
        return determinant to build(n, n) { r, c -> m[r][c + n] }
    }

    fun determinant(): Double {
        if (!square) throw CalcException("Only square matrices have a determinant")
        return tidy(eliminate().first)
    }

    fun inverse(): Matrix {
        if (!square) throw CalcException("Only square matrices have an inverse")
        return eliminate().second ?: throw CalcException("This matrix has no inverse (its determinant is 0)")
    }

    fun power(exponent: Double): Matrix {
        if (!square) throw CalcException("Only square matrices have powers")
        if (exponent != floor(exponent) || abs(exponent) > 100) {
            throw CalcException("Powers must be whole numbers up to 100")
        }
        var result = build(rows, rows) { r, c -> if (r == c) 1.0 else 0.0 }
        val base = if (exponent < 0) inverse() else this
        repeat(abs(exponent).toInt()) { result *= base }
        return result
    }

    fun tidied() = map(::tidy)

    /** Compact one-line form for history. */
    fun text(): String = (0 until rows).joinToString(", ", "[", "]") { r ->
        (0 until cols).joinToString(", ", "[", "]") { c -> NumberFormat.format(this[r, c], 8) }
    }
}

/** Removes rounding noise such as 2.0000000000000004. */
private fun tidy(value: Double): Double {
    val whole = Math.rint(value)
    if (abs(value - whole) <= 1e-10 * max(1.0, abs(value))) return whole + 0.0
    return if (value.isFinite()) BigDecimal(value).round(MathContext(13)).toDouble() else value
}

sealed interface MatrixValue {
    data class Number(val value: Double) : MatrixValue
    data class Grid(val matrix: Matrix) : MatrixValue
}

/**
 * Calculations such as A×B, 2A+C, A⁻¹, Bᵀ, A^2 and det(A).
 * [names] maps A, B, C and M (the last answer) to matrices.
 */
object MatrixMath {
    private const val MAX_LENGTH = 200

    /**
     * [current] is the matrix being edited: a ⁻¹, ᵀ, ^ or det( with nothing before it applies to that one,
     * so typing only ⁻¹ in matrix A means A⁻¹.
     */
    fun evaluate(text: String, current: Char? = null, names: (Char) -> Matrix): MatrixValue {
        val source = text.replace(Regex("(?i)ans"), "M").replace('*', '×').replace('/', '÷').replace('-', '−')
            .filterNot { it.isWhitespace() }
        if (source.isEmpty()) throw CalcException("Enter a calculation such as A×B")
        if (source.length > MAX_LENGTH) throw CalcException("Too long")
        val result = Parser(source, current, names).run()
        val values = when (result) {
            is MatrixValue.Number -> listOf(result.value)
            is MatrixValue.Grid -> result.matrix.values
        }
        if (values.any { !it.isFinite() }) throw CalcException("Undefined or too large")
        return when (result) {
            is MatrixValue.Number -> MatrixValue.Number(tidy(result.value))
            is MatrixValue.Grid -> MatrixValue.Grid(result.matrix.tidied())
        }
    }

    private class Parser(private val source: String, private val current: Char?, private val names: (Char) -> Matrix) {
        private var at = 0
        private var depth = 0

        fun run(): MatrixValue {
            val value = sum()
            if (at < source.length) throw CalcException("Check the calculation")
            return value
        }

        /** The matrix being edited, for an operation written without one. */
        private fun currentGrid(): MatrixValue.Grid =
            MatrixValue.Grid(names(current ?: throw CalcException("Pick a matrix first")))

        private fun take(text: String): Boolean = source.startsWith(text, at).also { if (it) at += text.length }

        private fun sum(): MatrixValue {
            var left = product()
            while (true) {
                val sign = when {
                    take("+") -> 1
                    take("−") -> -1
                    else -> return left
                }
                val right = product()
                left = if (left is MatrixValue.Grid && right is MatrixValue.Grid) {
                    MatrixValue.Grid(if (sign > 0) left.matrix + right.matrix else left.matrix - right.matrix)
                } else if (left is MatrixValue.Number && right is MatrixValue.Number) {
                    MatrixValue.Number(left.value + sign * right.value)
                } else {
                    throw CalcException("A number cannot be added to a matrix")
                }
            }
        }

        private fun times(a: MatrixValue, b: MatrixValue): MatrixValue = when (a) {
            is MatrixValue.Number -> when (b) {
                is MatrixValue.Number -> MatrixValue.Number(a.value * b.value)
                is MatrixValue.Grid -> MatrixValue.Grid(b.matrix.map { it * a.value })
            }
            is MatrixValue.Grid -> when (b) {
                is MatrixValue.Number -> MatrixValue.Grid(a.matrix.map { it * b.value })
                is MatrixValue.Grid -> MatrixValue.Grid(a.matrix * b.matrix)
            }
        }

        private fun product(): MatrixValue {
            var left = unary()
            while (true) {
                left = when {
                    take("×") -> times(left, unary())
                    take("÷") -> {
                        val divisor = unary() as? MatrixValue.Number
                            ?: throw CalcException("Cannot divide by a matrix; use its inverse")
                        if (divisor.value == 0.0) throw CalcException("Cannot divide by zero")
                        times(left, MatrixValue.Number(1 / divisor.value))
                    }
                    // 2A and A(B+C) multiply without a sign.
                    at < source.length && (source[at] == 'M' || isMatrixName(source[at]) || source[at] == '(' || source.startsWith("det", at)) ->
                        times(left, unary())
                    else -> return left
                }
            }
        }

        private fun unary(): MatrixValue {
            if (++depth > 50) throw CalcException("Too deeply nested")
            val value = if (take("−")) times(MatrixValue.Number(-1.0), unary()) else power()
            depth--
            return value
        }

        private fun power(): MatrixValue {
            var value = primary()
            while (true) {
                value = when {
                    take("⁻¹") -> raise(value, -1.0)
                    take("ᵀ") -> (value as? MatrixValue.Grid)?.let { MatrixValue.Grid(it.matrix.transpose()) } ?: value
                    take("^") -> {
                        val exponent = unary() as? MatrixValue.Number ?: throw CalcException("The power must be a number")
                        raise(value, exponent.value)
                    }
                    else -> return value
                }
            }
        }

        private fun raise(value: MatrixValue, exponent: Double): MatrixValue = when (value) {
            is MatrixValue.Number -> MatrixValue.Number(Math.pow(value.value, exponent))
            is MatrixValue.Grid -> MatrixValue.Grid(value.matrix.power(exponent))
        }

        private fun primary(): MatrixValue {
            // ⁻¹, ᵀ and ^ with no matrix before them take the current one.
            if (source.startsWith("⁻¹", at) || source.startsWith("ᵀ", at) || source.startsWith("^", at)) return currentGrid()
            if (take("det")) {
                val inner = if (take("(")) {
                    // det() with nothing inside is the current matrix.
                    val matrix = if (at >= source.length || source[at] == ')') currentGrid() else sum() as? MatrixValue.Grid
                    if (!take(")") && at < source.length) throw CalcException("Missing )")
                    matrix ?: throw CalcException("det needs a matrix")
                } else if (at >= source.length || source[at] in "+−×÷)") {
                    currentGrid()
                } else {
                    throw CalcException("Put ( after det")
                }
                return MatrixValue.Number(inner.matrix.determinant())
            }
            if (take("(")) {
                val inner = sum()
                if (!take(")") && at < source.length) throw CalcException("Missing )")
                return inner
            }
            val c = source.getOrNull(at) ?: throw CalcException("The calculation is incomplete")
            if (c == 'M' || isMatrixName(c)) {
                at++
                return MatrixValue.Grid(names(c))
            }
            val start = at
            while (at < source.length && (source[at] in '0'..'9' || source[at] == '.')) at++
            if (at > start && source.getOrNull(at) == 'E') {
                at++
                if (at < source.length && source[at] in "+−") at++
                while (at < source.length && source[at] in '0'..'9') at++
            }
            val number = source.substring(start, at).replace('−', '-').toDoubleOrNull()
                ?: throw CalcException("Check the calculation")
            return MatrixValue.Number(number)
        }
    }
}
