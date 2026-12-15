package com.offline.calculator.solver

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat

enum class SolverKind(val label: String) {
    POLYNOMIAL("Polynomial"), SIMULTANEOUS("Simultaneous"), EQUATION("Any equation")
}

const val MAX_DEGREE = 10
const val MAX_UNKNOWNS = 10
const val MAX_EQUATIONS = 20

/** The names of the unknowns, in order. */
const val UNKNOWNS = "xyzwvutsrq"

/**
 * The coefficient boxes of equation mode. Each row is one equation: for a polynomial its
 * coefficients, highest power first; for simultaneous equations the coefficient of each unknown
 * and then the number after "=". An empty box counts as 0.
 */
data class SolverForm(
    val kind: SolverKind = SolverKind.POLYNOMIAL,
    val degree: Int = 2,
    val unknowns: Int = 2,
    val rows: List<List<String>> = listOf(List(3) { "" }),
    /** False while the setup page is showing. */
    val configured: Boolean = false,
) {
    /** How many boxes each equation has. */
    val width get() = widthOf(kind, degree, unknowns)

    fun text(row: Int, column: Int): String = rows[row][column]

    fun with(row: Int, column: Int, text: String): SolverForm =
        copy(rows = rows.mapIndexed { r, boxes -> if (r == row) boxes.mapIndexed { c, old -> if (c == column) text else old } else boxes })

    fun addRow(): SolverForm = if (rows.size >= MAX_EQUATIONS) this else copy(rows = rows + listOf(List(width) { "" }))

    /** There is always at least one equation. */
    fun removeRow(index: Int): SolverForm =
        if (rows.size <= 1 || index !in rows.indices) this else copy(rows = rows.filterIndexed { i, _ -> i != index })

    /** The form for a new setup. The equations are kept if the shape did not change. */
    fun created(kind: SolverKind, degree: Int, unknowns: Int): SolverForm {
        val same = kind == this.kind && widthOf(kind, degree, unknowns) == width
        if (same && kind != SolverKind.EQUATION) return copy(degree = degree, unknowns = unknowns, configured = true)
        val count = if (kind == SolverKind.SIMULTANEOUS) unknowns else 1
        return SolverForm(kind, degree, unknowns, List(count) { List(widthOf(kind, degree, unknowns)) { "" } }, true)
    }

    private fun number(row: Int, column: Int): Double {
        val text = text(row, column)
        return if (text.isBlank()) 0.0 else ExpressionParser.evaluate(text)
    }

    val valid get() = rows.indices.all { r -> (0 until width).all { c -> runCatching { number(r, c) }.isSuccess } }

    /** The equations in words, for history. */
    fun summary(): String {
        fun shown(r: Int, c: Int) = text(r, c).ifBlank { "0" }
        val all = rows.indices.joinToString("; ") { r -> (0 until width).joinToString(", ") { shown(r, it) } }
        return (if (kind == SolverKind.POLYNOMIAL) "Polynomial " else "Equations ") + all
    }

    /** One line per solution, or the reason there is none. */
    fun solve(): List<String> = try {
        if (kind == SolverKind.POLYNOMIAL) {
            rows.indices.flatMap { r ->
                val header = if (rows.size > 1) listOf("Equation ${r + 1}") else emptyList()
                header + try {
                    Polynomial.roots(List(width) { number(r, it) }).mapIndexed { i, root ->
                        val fraction = if (root.im == 0.0) NumberFormat.fraction(root.re) else null
                        val exact = fraction?.takeIf { it.denominator <= 10_000 }
                            ?.let { "  (${if (it.negative) "-" else ""}${it.numerator}/${it.denominator})" }.orEmpty()
                        "x${i + 1} = ${root.text()}$exact"
                    }
                } catch (e: CalcException) {
                    // One bad equation should not hide the others.
                    if (rows.size > 1) listOf(e.message ?: "Cannot solve") else throw e
                }
            }
        } else {
            Equations.describe(List(rows.size) { r -> List(width) { number(r, it) } }, unknowns, UNKNOWNS)
        }
    } catch (e: CalcException) {
        listOf(e.message ?: "Cannot solve")
    }

    companion object {
        fun widthOf(kind: SolverKind, degree: Int, unknowns: Int) = if (kind == SolverKind.POLYNOMIAL) degree + 1 else unknowns + 1
    }
}
