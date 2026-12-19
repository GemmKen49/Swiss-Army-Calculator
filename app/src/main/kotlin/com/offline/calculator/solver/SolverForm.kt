package com.offline.calculator.solver

import com.offline.calculator.calc.MemoryName
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.functions.ExprParser
import com.offline.calculator.functions.LetterAssignment
import com.offline.calculator.functions.SymbolicWork
import com.offline.calculator.functions.bindLetters
import com.offline.calculator.functions.freeLetters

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

    /** A box holds a number or a calculation; letters use the stored values, and a=2 counts as its value 2. */
    private fun number(row: Int, column: Int, memory: Memory = Memory()): Double {
        val text = text(row, column)
        if (text.isBlank()) return 0.0
        val body = LetterAssignment.read(text)?.second ?: text
        return ExpressionParser.parse(body, MemoryName.BY_NAME).eval(EvalContext(variables = memory.variables, named = memory.named))
    }

    /** What is stored in the calculator's memories, so letters in the boxes have values. */
    class Memory(val variables: Map<Char, Double> = emptyMap(), val named: Map<String, Double> = emptyMap()) {
        val byName: Map<String, Double> get() = named + variables.mapKeys { it.key.toString() }
    }

    /** The letter and value of each box that holds something like a=2. */
    fun assignments(): List<Pair<Char, String>> = rows.flatten().mapNotNull { LetterAssignment.read(it) }

    fun valid(memory: Memory = Memory()) = rows.indices.all { r -> (0 until width).all { c -> runCatching { number(r, c, memory) }.isSuccess } }

    val valid get() = valid()

    /** The coefficients of polynomial row [r] as expressions, or null if some box cannot be read. */
    private fun expressions(r: Int, memory: Memory): List<com.offline.calculator.functions.Expr>? = try {
        List(width) { c ->
            val text = text(r, c)
            if (text.isBlank()) com.offline.calculator.functions.Expr.Num(0.0) else bindLetters(ExprParser.parse(LetterAssignment.read(text)?.second ?: text), memory.byName)
        }
    } catch (_: CalcException) {
        null
    }

    /** The equations in words, for history. */
    fun summary(): String {
        fun shown(r: Int, c: Int) = text(r, c).ifBlank { "0" }
        val all = rows.indices.joinToString("; ") { r -> (0 until width).joinToString(", ") { shown(r, it) } }
        return (if (kind == SolverKind.POLYNOMIAL) "Polynomial " else "Equations ") + all
    }

    /** One line per solution, or the reason there is none. */
    fun solve(memory: Memory = Memory()): List<String> = try {
        if (kind == SolverKind.POLYNOMIAL) {
            rows.indices.flatMap { r ->
                val header = if (rows.size > 1) listOf("Equation ${r + 1}") else emptyList()
                header + try {
                    Polynomial.roots(List(width) { number(r, it, memory) }).mapIndexed { i, root ->
                        val fraction = if (root.im == 0.0) NumberFormat.fraction(root.re) else null
                        val exact = fraction?.takeIf { it.denominator <= 10_000 }
                            ?.let { "  (${if (it.negative) "-" else ""}${it.numerator}/${it.denominator})" }.orEmpty()
                        "x${i + 1} = ${root.text()}$exact"
                    }
                } catch (e: CalcException) {
                    // A letter with no value stays a letter, as far as a formula can carry it.
                    val kept = expressions(r, memory)?.takeIf { list -> list.any { freeLetters(it).isNotEmpty() } }
                    when {
                        kept != null -> SymbolicWork.polynomialRoots(kept)
                        // One bad equation should not hide the others.
                        rows.size > 1 -> listOf(e.message ?: "Cannot solve")
                        else -> throw e
                    }
                }
            }
        } else {
            Equations.describe(List(rows.size) { r -> List(width) { number(r, it, memory) } }, unknowns, UNKNOWNS)
        }
    } catch (e: CalcException) {
        val message = e.message ?: "Cannot solve"
        val letter = message.removePrefix("Nothing is stored as ").takeIf { message.startsWith("Nothing is stored as ") }
        listOf(if (letter != null) "$letter has no value. Type $letter=2 in a box to give it one." else message)
    }

    companion object {
        fun widthOf(kind: SolverKind, degree: Int, unknowns: Int) = if (kind == SolverKind.POLYNOMIAL) degree + 1 else unknowns + 1
    }
}
