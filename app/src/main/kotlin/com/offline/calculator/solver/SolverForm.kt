package com.offline.calculator.solver

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat

enum class SolverKind(val label: String) {
    POLYNOMIAL("Polynomial"), SIMULTANEOUS("Simultaneous"), EQUATION("Any equation")
}

/** The coefficient boxes of equation mode. An empty box counts as 0. */
data class SolverForm(
    val kind: SolverKind = SolverKind.POLYNOMIAL,
    val degree: Int = 2,
    val unknowns: Int = 2,
    /** Coefficients, highest power first. */
    val polynomial: List<String> = List(MAX_DEGREE + 1) { "" },
    /** Six equations of seven boxes each; fewer unknowns use the top left part. */
    val system: List<String> = List(MAX_UNKNOWNS * (MAX_UNKNOWNS + 1)) { "" },
) {
    /** How many boxes the current kind shows. */
    val boxes get() = if (kind == SolverKind.POLYNOMIAL) degree + 1 else unknowns * (unknowns + 1)

    /** Position in [system] of visible box [index]; the constant is always the last of its row. */
    private fun slot(index: Int): Int {
        val row = index / (unknowns + 1)
        val column = index % (unknowns + 1)
        return row * (MAX_UNKNOWNS + 1) + if (column == unknowns) MAX_UNKNOWNS else column
    }

    fun text(index: Int): String =
        if (kind == SolverKind.POLYNOMIAL) polynomial[index] else system[slot(index)]

    fun with(index: Int, text: String): SolverForm =
        if (kind == SolverKind.POLYNOMIAL) copy(polynomial = polynomial.toMutableList().also { it[index] = text })
        else copy(system = system.toMutableList().also { it[slot(index)] = text })

    private fun number(index: Int): Double {
        val text = text(index)
        return if (text.isBlank()) 0.0 else ExpressionParser.evaluate(text)
    }

    val valid get() = (0 until boxes).all { runCatching { number(it) }.isSuccess }

    /** The equation in words, for history. */
    fun summary(): String {
        fun shown(i: Int) = text(i).ifBlank { "0" }
        return if (kind == SolverKind.POLYNOMIAL) {
            "Polynomial " + (0..degree).joinToString(", ") { shown(it) }
        } else {
            "Equations " + (0 until unknowns).joinToString("; ") { row ->
                (0..unknowns).joinToString(", ") { shown(row * (unknowns + 1) + it) }
            }
        }
    }

    /** One line per solution, or the reason there is none. */
    fun solve(): List<String> = try {
        if (kind == SolverKind.POLYNOMIAL) {
            Polynomial.roots(List(degree + 1) { number(it) }).mapIndexed { i, root ->
                val fraction = if (root.im == 0.0) NumberFormat.fraction(root.re) else null
                val exact = fraction?.takeIf { it.denominator <= 10_000 }
                    ?.let { "  (${if (it.negative) "-" else ""}${it.numerator}/${it.denominator})" }.orEmpty()
                "x${i + 1} = ${root.text()}$exact"
            }
        } else {
            val rows = List(unknowns) { row -> List(unknowns + 1) { number(row * (unknowns + 1) + it) } }
            LinearSystem.solve(rows).mapIndexed { i, value -> "${UNKNOWNS[i]} = ${NumberFormat.format(value, 10)}" }
        }
    } catch (e: CalcException) {
        listOf(e.message ?: "Cannot solve")
    }
}

const val MAX_DEGREE = 10
const val MAX_UNKNOWNS = 6

/** The names of the unknowns, in order. */
const val UNKNOWNS = "xyzwuv"
