package com.offline.calculator.calc

import com.offline.calculator.functions.Expr
import com.offline.calculator.functions.ExprParser
import com.offline.calculator.functions.FunctionWork
import com.offline.calculator.functions.bindLetters
import com.offline.calculator.functions.freeLetters as exprLetters
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.Budget
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.Expression
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.engine.Numerics
import com.offline.calculator.solver.Polynomial
import com.offline.calculator.solver.PolynomialFit
import com.offline.calculator.graph.GraphMath
import com.offline.calculator.mathedit.BoxKind
import com.offline.calculator.mathedit.Cursor
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.Linearizer
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.mathedit.MathText
import com.offline.calculator.mathedit.Node
import kotlin.math.abs

/** EXPONENT shows the number times a chosen power of ten; ENG is kept for answers saved earlier. */
enum class Format { DECIMAL, FRACTION, MIXED, DMS, ENG, EXPONENT }

data class Answer(
    val value: Double,
    val format: Format = Format.DECIMAL,
    val engShift: Int = 0,
    /** Replaces the number, for results such as "X = 2" or "r=5, θ=53". */
    val label: String? = null,
) {
    fun text(): String = label ?: when (format) {
        Format.DMS -> NumberFormat.sexagesimal(value)
        Format.ENG -> NumberFormat.engineering(value, engShift)
        Format.EXPONENT -> NumberFormat.withExponent(value, engShift)
        Format.FRACTION -> NumberFormat.fraction(value)
            ?.let { "${if (it.negative) "-" else ""}${it.numerator}/${it.denominator}" } ?: NumberFormat.format(value)
        Format.MIXED -> NumberFormat.fraction(value)?.let {
            val whole = it.numerator / it.denominator
            val sign = if (it.negative) "-" else ""
            val rest = "${it.numerator % it.denominator}/${it.denominator}"
            if (whole == 0L) sign + rest else "$sign$whole $rest"
        } ?: NumberFormat.format(value)
        Format.DECIMAL -> NumberFormat.format(value)
    }

    /** The result as textbook structure, so fractions are drawn stacked. */
    fun nodes(): List<Node> {
        val fraction = if (label == null && (format == Format.FRACTION || format == Format.MIXED)) {
            NumberFormat.fraction(value)
        } else {
            null
        }
        if (fraction == null) return MathCodec.fromText(text())
        fun digits(number: Long) = MathCodec.fromText(number.toString())
        val sign: List<Node> = if (fraction.negative) listOf(Node.Token("−")) else emptyList()
        val whole = fraction.numerator / fraction.denominator
        return sign + if (format == Format.MIXED && whole > 0) {
            Node.Box(BoxKind.MIXED, listOf(digits(whole), digits(fraction.numerator % fraction.denominator), digits(fraction.denominator)))
        } else {
            Node.Box(BoxKind.FRACTION, listOf(digits(fraction.numerator), digits(fraction.denominator)))
        }
    }
}

data class Line(
    val editor: Editor = Editor(),
    val answer: Answer? = null,
    val error: String? = null,
    /** Extra information kept with the line; graphs store the relation (>, ≤ …) here. */
    val tag: String = "",
)

data class Notebook(
    val lines: List<Line> = listOf(Line()),
    val active: Int = 0,
    /** Just evaluated: the next thing typed starts a new line. */
    val fresh: Boolean = false,
    val shift: Boolean = false,
    val alpha: Boolean = false,
    val hyp: Boolean = false,
    val variables: Map<Char, Double> = emptyMap(),
    val ans: Double? = null,
    /** Memories under names typed in the STO box. */
    val named: Map<String, Double> = emptyMap(),
) {
    val line get() = lines[active.coerceIn(0, lines.lastIndex)]
}

data class Record(val expression: String, val result: String)

sealed interface Prompt {
    data class Menu(val kind: MenuKind) : Prompt
    /** CALC: ask for the value of each memory used. */
    data class Values(val variables: Map<Char, Double>) : Prompt
    /** STO: ask for the letter or symbol that keeps [value]. */
    data class Store(val value: Double) : Prompt
    /** RCL: ask which stored value to insert. */
    data object Recall : Prompt
    /** ENG: pick the power of ten to show [value] with. */
    data class Exponent(val value: Double, val current: Int) : Prompt
}

/**
 * Every reading of an expression that holds ± signs: each ± becomes + or −, the + reading first.
 * An expression without ± gives just itself.
 */
fun expandPlusMinus(code: String): List<String> {
    val count = code.count { it == '±' }
    if (count == 0) return listOf(code)
    if (count > 3) throw CalcException("Use at most 3 ± signs")
    return (0 until (1 shl count)).map { mask ->
        var next = 0
        buildString {
            code.forEach { c ->
                if (c == '±') {
                    append(if ((mask shr next) and 1 == 0) '+' else '−')
                    next++
                } else {
                    append(c)
                }
            }
        }
    }
}

/** A line such as a=2: one letter, then a value. e, E and X are matched too, so they can say why they are refused. */
private val ASSIGNMENT = Regex("^([A-Za-z])=([^=]+)$")

/** Rules for the names typed in the STO box. */
object MemoryName {
    const val MAX = 3

    /** Removes what cannot be part of a name and keeps the first [MAX] characters. */
    fun clean(text: String): String =
        text.filter { !it.isWhitespace() && !it.isISOControl() && it != '«' && it != '»' }.take(MAX)

    /**
     * The letters that can hold a value: a–z and A–Z (a and A are different). Three keep their jobs and are left out:
     * e is Euler's number, E is the ×10ⁿ in 1.5E3 and X is what SOLVE solves for.
     */
    val ASSIGNABLE: Set<Char> = (('a'..'z') + ('A'..'Z')).filterNot { it in "eEX" }.toSet()

    /** The assignable letters kept by name, like the STO names: all but the built-in memories A–F, Y and M. */
    val BY_NAME: Set<Char> = ASSIGNABLE.filterNot { it in ExpressionParser.VARIABLES }.toSet()

    /** Why [letter] cannot be assigned, or null if it can. */
    fun refusal(letter: Char): String? = when (letter) {
        'e' -> "e is Euler's number, so it can't be assigned"
        'E' -> "E is the ×10ⁿ key, so it can't be assigned"
        'X' -> "X is kept for SOLVE, so it can't be assigned"
        else -> null
    }

    /** A–F, X, Y and M are the built-in memories, also reachable from the ALPHA keyboard. */
    fun isClassic(name: String) = name.length == 1 && name[0] in ExpressionParser.VARIABLES

    /** Everything stored, built-in memories first. */
    fun all(state: Notebook): List<Pair<String, Double>> =
        state.variables.entries.sortedBy { ExpressionParser.VARIABLES.indexOf(it.key) }.map { "${it.key}" to it.value } +
            state.named.toList()
}

data class Outcome(val state: Notebook, val record: Record? = null, val prompt: Prompt? = null)

/** All calculator behaviour, free of Android types so it can be tested. */
class NotebookLogic(
    private val angle: AngleMode,
    /** Equation mode: "=" solves the line for x. */
    private val solver: Boolean = false,
) {
    private val maxLines = 50

    fun press(state: Notebook, key: SciKey): Outcome {
        val command = if (state.shift) key.shift ?: key.primary else key.primary
        return run(state.copy(shift = false), command)
    }

    fun run(start: Notebook, command: Cmd): Outcome {
        var state = start
        val hyp = state.hyp
        if (command != Cmd.Hyp) state = state.copy(hyp = false)
        return when (command) {
            Cmd.Hyp -> Outcome(state.copy(hyp = !hyp))
            is Cmd.Trig -> {
                val name = command.name + if (hyp) "h" else ""
                val code = if (command.inverse) "a$name(" else "$name("
                val show = if (command.inverse) "$name⁻¹(" else "$name("
                insert(state, Cmd.Type(Node.Token(show, code)))
            }
            is Cmd.Type, is Cmd.Template, is Cmd.Power, Cmd.TenPower, Cmd.EPower -> insert(state, command)
            Cmd.Equals -> if (solver) solveAll(state) else evaluate(state)
            Cmd.Delete -> Outcome(delete(state))
            Cmd.Clear -> Outcome(clear(state))
            Cmd.Solve -> if (solver) solveAll(state) else solve(state)
            Cmd.Calc -> if (solver) solveAll(state) else calc(state)
            Cmd.Store -> askStore(state)
            Cmd.Recall -> Outcome(state, prompt = Prompt.Recall)
            is Cmd.MemoryAdd -> memoryAdd(state, command.sign)
            Cmd.Dms ->
                if (state.line.answer != null && state.fresh) {
                    Outcome(reformat(state) { it.copy(format = if (it.format == Format.DMS) Format.DECIMAL else Format.DMS) })
                } else {
                    insert(state, Cmd.Type(Node.Token("°")))
                }
            Cmd.Eng -> askExponent(state)
            is Cmd.Menu -> Outcome(state, prompt = Prompt.Menu(command.kind))
        }
    }

    // Editing

    private fun edit(state: Notebook, editor: Editor): Notebook {
        val line = state.line
        val next = if (editor.nodes == line.editor.nodes) line.copy(editor = editor) else Line(editor, tag = line.tag)
        return state.copy(lines = state.lines.toMutableList().also { it[state.active] = next }, fresh = false)
    }

    private fun insert(start: Notebook, command: Cmd): Outcome {
        val operator = (command is Cmd.Type && command.operator) || command is Cmd.Power
        var state = start
        // After "=", typing moves to a new line; an operator carries the answer with it.
        if (state.fresh && state.line.editor.atEnd()) {
            state = newLine(state)
            if (operator) state = edit(state, state.line.editor.insert(Node.Token("Ans", "ans")))
        }
        val editor = state.line.editor
        val next = when (command) {
            is Cmd.Type -> editor.insert(command.token)
            is Cmd.Template -> editor.box(command.kind)
            is Cmd.Power -> editor.box(
                BoxKind.POWER,
                listOf(command.exponent?.let { MathCodec.fromText(it.replace("−", "-")) } ?: emptyList()),
            )
            Cmd.TenPower, Cmd.EPower -> {
                val before = editor.before()
                val joins = before is Node.Box || (before is Node.Token &&
                    (before.code.lastOrNull()?.isDigit() == true || before.code in setOf(".", ")", "π", "e", "ans")))
                var base = editor
                if (joins) base = base.insert(Node.Token("×"))
                base = if (command == Cmd.TenPower) base.insert(Node.Token("1"), Node.Token("0")) else base.insert(Node.Token("e"))
                base.box(BoxKind.POWER)
            }
            else -> editor
        }
        return Outcome(edit(state, next))
    }

    /** A character from the phone keyboard. */
    fun type(start: Notebook, char: Char): Outcome {
        val state = start.copy(shift = false, hyp = false)
        return when (char) {
            '\n' -> if (solver) solveAll(state) else evaluate(state)
            ' ' -> Outcome(state)
            '^' -> insert(state, Cmd.Power())
            '/' -> {
                val ready = if (state.fresh && state.line.editor.atEnd()) {
                    val next = newLine(state)
                    edit(next, next.line.editor.insert(Node.Token("Ans", "ans")))
                } else {
                    state
                }
                Outcome(edit(ready, ready.line.editor.fractionFromNumber()))
            }
            '+', '-', '*', '%', '!' -> {
                val show = when (char) { '-' -> "−"; '*' -> "×"; else -> char.toString() }
                insert(state, Cmd.Type(Node.Token(show), operator = true))
            }
            else -> insert(state, Cmd.Type(Node.Token(char.toString())))
        }
    }

    fun newLine(state: Notebook): Notebook {
        val lines = state.lines.toMutableList()
        var at = state.active + 1
        if (at >= lines.size || !lines[at].editor.isEmpty) lines.add(at, Line())
        while (lines.size > maxLines) {
            lines.removeAt(0)
            at--
        }
        return state.copy(lines = lines, active = at, fresh = false)
    }

    private fun removeLine(state: Notebook): Notebook {
        val lines = state.lines.toMutableList().also { it.removeAt(state.active) }
        val active = (state.active - 1).coerceAtLeast(0)
        lines[active] = lines[active].copy(editor = lines[active].editor.toEnd())
        return state.copy(lines = lines, active = active, fresh = false)
    }

    fun delete(state: Notebook): Notebook =
        if (state.line.editor.isEmpty && state.lines.size > 1) removeLine(state)
        else edit(state, state.line.editor.delete())

    private fun clear(state: Notebook): Notebook = when {
        !state.line.editor.isEmpty -> edit(state, Editor())
        state.lines.size > 1 -> removeLine(state)
        else -> edit(state, Editor())
    }

    fun clearLines(state: Notebook) = state.copy(lines = listOf(Line()), active = 0, fresh = false)

    // Cursor movement

    fun left(state: Notebook) = edit(state, state.line.editor.left())

    fun right(state: Notebook) = edit(state, state.line.editor.right())

    /** Moves inside a fraction and similar first, otherwise to the line above or below. */
    fun vertical(state: Notebook, up: Boolean): Notebook {
        state.line.editor.vertical(up)?.let { return edit(state, it) }
        val target = state.active + if (up) -1 else 1
        if (target !in state.lines.indices) return state
        return select(state, target, Cursor(emptyList(), state.lines[target].editor.nodes.size))
    }

    fun select(state: Notebook, line: Int, cursor: Cursor): Notebook {
        if (line !in state.lines.indices) return state
        val next = state.copy(active = line, fresh = false)
        return edit(next, next.line.editor.copy(cursor = cursor))
    }

    /** Puts an expression from history on an empty line. */
    fun load(state: Notebook, nodes: List<Node>): Notebook {
        val ready = if (state.line.editor.isEmpty) state else newLine(state.copy(active = state.lines.lastIndex))
        return edit(ready, Editor(nodes).toEnd())
    }

    // Calculating

    private fun context(state: Notebook, budget: Budget = Budget()) =
        EvalContext(angle = angle, ans = state.ans, variables = state.variables, named = state.named, budget = budget)

    private fun finish(state: Notebook, answer: Answer?, error: String?): Notebook {
        val line = state.line.copy(editor = state.line.editor.toEnd(), answer = answer, error = error)
        return state.copy(lines = state.lines.toMutableList().also { it[state.active] = line }, fresh = answer != null)
    }

    private fun record(state: Notebook, answer: Answer) =
        Record(MathCodec.PREFIX + MathCodec.encode(state.line.editor.nodes), answer.text())

    private fun finite(value: Double): Double {
        if (value.isNaN()) throw CalcException("Undefined")
        if (value.isInfinite()) throw CalcException("Result is too large or divides by zero")
        return value
    }

    fun evaluate(state: Notebook): Outcome {
        if (state.line.editor.isEmpty) return Outcome(state)
        return try {
            val code = Linearizer.code(state.line.editor.nodes)
            ASSIGNMENT.matchEntire(code.trim())?.let { return assign(state, it.groupValues[1][0], it.groupValues[2]) }
            if ('=' in code) return solve(state)
            val context = context(state)
            val readings = expandPlusMinus(code)
            val expressions = readings.map { ExpressionParser.parse(it, MemoryName.BY_NAME) }
            // A letter with no value yet stays a letter: a+1+1 gives a+2, and a*2 gives 2a.
            var collapsed: Double? = null
            val free = freeLetters(state, expressions)
            if (free.isNotEmpty()) {
                val fits = expressions.map { fit(state, it, free) }
                val single = fits.singleOrNull()?.let { Algebra.constantOf(it) }
                if (single != null) {
                    // The letters cancelled out, as in a-a+3, so it is an ordinary number after all.
                    collapsed = single
                } else {
                    val shown = if (fits.all { it != null }) {
                        val fractions = usesFraction(state.line.editor.nodes)
                        fits.map { Algebra.text(free, it!!, fractions) }.distinct().joinToString("  or  ")
                    } else {
                        MathText.plain(state.line.editor.nodes)
                    }
                    // Nothing was calculated, so Ans is left as it was.
                    val answer = Answer(Double.NaN, label = shown)
                    return Outcome(finish(state, answer, null), record(state, answer))
                }
            }
            val value = collapsed ?: finite(expressions[0].eval(context))
            val others = if (collapsed != null) emptyList() else expressions.drop(1).map { finite(it.eval(context)) }
            val label = when {
                others.isNotEmpty() -> null
                context.outputs.isEmpty() -> null
                code.startsWith("pol(") -> "r=${NumberFormat.format(context.outputs.getValue('X'), 10)}, " +
                    "θ=${NumberFormat.format(context.outputs.getValue('Y'), 10)}"
                code.startsWith("rec(") -> "x=${NumberFormat.format(context.outputs.getValue('X'), 10)}, " +
                    "y=${NumberFormat.format(context.outputs.getValue('Y'), 10)}"
                else -> null
            }
            val fraction = NumberFormat.fraction(value)
            val format = when {
                '°' in code && "deg(" !in code -> Format.DMS
                usesFraction(state.line.editor.nodes) && fraction != null && fraction.denominator <= 10_000 &&
                    abs(value) < 1e6 -> Format.FRACTION
                else -> Format.DECIMAL
            }
            // With ±, every different answer is listed: "3 or −1".
            val all = (listOf(value) + others).fold(emptyList<Double>()) { kept, v ->
                if (kept.any { abs(it - v) <= 1e-12 * maxOf(1.0, abs(v)) }) kept else kept + v
            }
            val shown = if (all.size > 1) all.joinToString("  or  ") { Answer(it, format).text() } else label
            val answer = Answer(value, format, label = shown)
            val next = state.copy(ans = value, variables = state.variables + context.outputs)
            Outcome(finish(next, answer, null), record(next, answer))
        } catch (e: CalcException) {
            Outcome(finish(state, null, e.message))
        }
    }

    /** The letters an expression uses that have no value yet, in the order they are written. */
    private fun freeLetters(state: Notebook, expressions: List<Expression>): List<Char> = expressions.flatMap { e ->
        // X is the SOLVE variable and, like Casio, reads 0 until it is set.
        e.variables.filter { it != 'X' && it !in state.variables } + e.letters.filter { it.toString() !in state.named }
    }.distinct().sortedWith(Algebra.letterOrder)

    /** [expression] as terms of the [free] letters, or null if it is not a sum of terms. */
    private fun fit(state: Notebook, expression: Expression, free: List<Char>): Map<Powers, Double>? =
        Algebra.fit(free.size) { values ->
            var variables = state.variables
            var named = state.named
            free.forEachIndexed { i, letter ->
                if (letter in ExpressionParser.VARIABLES) variables = variables + (letter to values[i])
                else named = named + (letter.toString() to values[i])
            }
            expression.eval(context(state).copy(variables = variables, named = named))
        }

    /** a=2 stores 2 under the letter a (any letter but e, E and X); the right side may use stored letters, so a=a+1 counts up. */
    private fun assign(state: Notebook, name: Char, right: String): Outcome {
        return try {
            MemoryName.refusal(name)?.let { throw CalcException(it) }
            val context = context(state)
            val expression = ExpressionParser.parse(right, MemoryName.BY_NAME)
            freeLetters(state, listOf(expression)).firstOrNull()?.let { throw CalcException("$it has no value yet") }
            val value = finite(expression.eval(context))
            val fraction = NumberFormat.fraction(value)
            val format = if (usesFraction(state.line.editor.nodes) && fraction != null && fraction.denominator <= 10_000 && abs(value) < 1e6) {
                Format.FRACTION
            } else {
                Format.DECIMAL
            }
            val answer = Answer(value, format, label = "$name = ${Answer(value, format).text()}")
            val next = if (name in ExpressionParser.VARIABLES) {
                state.copy(ans = value, variables = state.variables + context.outputs + (name to value))
            } else {
                state.copy(ans = value, variables = state.variables + context.outputs, named = state.named + (name.toString() to value))
            }
            Outcome(finish(next, answer, null), record(next, answer))
        } catch (e: CalcException) {
            Outcome(finish(state, null, e.message))
        }
    }

    private fun usesFraction(nodes: List<Node>): Boolean = nodes.any { node ->
        node is Node.Box && (node.kind == BoxKind.FRACTION || node.kind == BoxKind.MIXED ||
            node.slots.any { usesFraction(it) })
    }

    /** Letters with stored values in an equation; x stays the unknown. */
    private val SOLVE_LETTERS = MemoryName.BY_NAME - 'x'

    /** Solves for X. Without "=" the expression is set equal to zero. */
    private fun solve(state: Notebook): Outcome {
        if (state.line.editor.isEmpty) return Outcome(state)
        return try {
            val sides = Linearizer.code(state.line.editor.nodes).split('=')
            if (sides.size > 2) throw CalcException("Use only one =")
            val left = ExpressionParser.parse(sides[0], SOLVE_LETTERS)
            val right = sides.getOrNull(1)?.let { ExpressionParser.parse(it, SOLVE_LETTERS) }
            val budget = Budget(5_000_000)
            val base = context(state, budget)
            val value = Numerics.solve(state.variables['X'] ?: 0.0) { x ->
                val at = base.copy(variables = state.variables + ('X' to x), x = x)
                try {
                    left.eval(at) - (right?.eval(at) ?: 0.0)
                } catch (_: CalcException) {
                    Double.NaN
                }
            }
            val answer = Answer(value, label = "X = ${NumberFormat.format(value, 10)}")
            val next = state.copy(ans = value, variables = state.variables + ('X' to value))
            Outcome(finish(next, answer, null), record(next, answer))
        } catch (e: CalcException) {
            Outcome(finish(state, null, e.message))
        }
    }

    /** Every solution near zero, not just one. Without "=" the line is set equal to zero. */
    private fun solveAll(state: Notebook): Outcome {
        if (state.line.editor.isEmpty) return Outcome(state)
        return try {
            val code = Linearizer.code(state.line.editor.nodes)
            // a=2 gives a its value here too, but x=5 is still an equation to solve.
            ASSIGNMENT.matchEntire(code.trim())?.takeIf { it.groupValues[1][0] !in "xX" }
                ?.let { return assign(state, it.groupValues[1][0], it.groupValues[2]) }
            symbolicSolve(state, code)?.let { return it }
            if ('=' !in code) {
                // Something like 2+3 is just a calculation; it only needs solving when it holds x.
                try {
                    ExpressionParser.parse(code, SOLVE_LETTERS).eval(context(state))
                    return evaluate(state)
                } catch (e: CalcException) {
                    if (e.message?.startsWith("x is for") != true) return evaluate(state)
                }
            }
            val sides = code.split('=')
            if (sides.size > 2) throw CalcException("Use only one =")
            val left = ExpressionParser.parse(sides[0], SOLVE_LETTERS)
            val right = sides.getOrNull(1)?.let { ExpressionParser.parse(it, SOLVE_LETTERS) }
            val base = context(state, Budget(20_000_000))
            var failure: CalcException? = null
            val f = { x: Double ->
                val at = base.copy(variables = state.variables + ('X' to x), x = x)
                try {
                    left.eval(at) - (right?.eval(at) ?: 0.0)
                } catch (e: CalcException) {
                    failure = e
                    Double.NaN
                }
            }
            // A polynomial is solved exactly, including repeated, huge and complex roots.
            PolynomialFit.of(f)?.let { return polynomialAnswer(state, it) }
            // A fine pass close to zero, then coarser ones further out.
            val near = GraphMath.roots(-20.0, 20.0, samples = 4000, limit = 100, f = f)
            val far = GraphMath.roots(-1000.0, 1000.0, samples = 20_000, limit = 200, f = f)
            val farther = GraphMath.roots(-100_000.0, 100_000.0, samples = 40_000, limit = 100, f = f)
            val found = near + far.filter { abs(it) > 20.0 } + farther.filter { abs(it) > 1000.0 }
            val roots = found.ifEmpty { listOf(Numerics.solve(0.0, f)) }
                .map { root -> (Math.rint(root * 1e9) / 1e9).takeIf { abs(f(it)) <= abs(f(root)) } ?: root }
            if (roots.isEmpty()) throw failure ?: CalcException("No solution found")
            val shown = roots.sortedBy { abs(it) }.take(6).sorted()
            val more = if (roots.size > shown.size) ", …" else ""
            val closest = shown.minBy { abs(it) }
            val label = "x = " + shown.joinToString { NumberFormat.format(it, 10) } + more
            val answer = Answer(closest, label = label)
            val next = state.copy(ans = closest, variables = state.variables + ('X' to closest))
            Outcome(finish(next, answer, null), record(next, answer))
        } catch (e: CalcException) {
            Outcome(finish(state, null, e.message))
        }
    }

    /**
     * An equation with a letter that has no value, such as a·x + 1 = 7, answered with the letter kept (x = 6 / a).
     * Null when every letter has a value or the line is not one this can read, so the numeric solver takes over.
     */
    private fun symbolicSolve(state: Notebook, code: String): Outcome? {
        if ('E' in code) return null
        val sides = code.split('=')
        if (sides.size > 2) return null
        val stored = state.named + state.variables.filterKeys { it != 'X' }.mapKeys { it.key.toString() }
        val left: Expr
        val right: Expr
        try {
            left = bindLetters(ExprParser.parse(sides[0]), stored)
            right = bindLetters(sides.getOrNull(1)?.let { ExprParser.parse(it) } ?: Expr.Num(0.0), stored)
        } catch (_: CalcException) {
            return null
        }
        if (exprLetters(left).isEmpty() && exprLetters(right).isEmpty()) return null
        return try {
            val working = FunctionWork.solve(left, right)
            val answer = Answer(Double.NaN, label = working.answer ?: "No solution")
            Outcome(finish(state, answer, null), record(state, answer))
        } catch (e: CalcException) {
            Outcome(finish(state, null, e.message))
        }
    }

    /** The answer for an equation known to be a polynomial; [coefficients] run from the highest power down. */
    private fun polynomialAnswer(state: Notebook, coefficients: List<Double>): Outcome {
        if (coefficients.size == 1) {
            throw CalcException(if (coefficients[0] == 0.0) "Every x is a solution" else "No solution")
        }
        val roots = Polynomial.roots(coefficients)
        val real = roots.filter { it.im == 0.0 }.map { it.re }.sorted()
        if (real.isEmpty()) {
            throw CalcException("No real solution. Complex: x = " + roots.joinToString(", ") { it.text() })
        }
        val closest = real.minBy { abs(it) }
        // A repeated root is one solution.
        val answer = Answer(closest, label = "x = " + real.map { NumberFormat.format(it, 10) }.distinct().joinToString())
        val next = state.copy(ans = closest, variables = state.variables + ('X' to closest))
        return Outcome(finish(next, answer, null), record(next, answer))
    }

    private fun calc(state: Notebook): Outcome {
        if (state.line.editor.isEmpty) return Outcome(state)
        return try {
            val used = ExpressionParser.parse(expandPlusMinus(Linearizer.code(state.line.editor.nodes)).first(), MemoryName.BY_NAME).variables
            if (used.isEmpty()) evaluate(state)
            else Outcome(state, prompt = Prompt.Values(used.sorted().associateWith { state.variables[it] ?: 0.0 }))
        } catch (e: CalcException) {
            Outcome(finish(state, null, e.message))
        }
    }

    fun calculateWith(state: Notebook, values: Map<Char, Double>): Outcome =
        evaluate(state.copy(variables = state.variables + values))

    /** The current answer, evaluating the line first if needed. */
    private fun answered(state: Notebook): Outcome =
        if (state.line.answer != null) Outcome(state) else evaluate(state)

    private fun askStore(state: Notebook): Outcome {
        val done = answered(state)
        // An answer such as "a+2" has no number to store.
        val value = done.state.line.answer?.let { it.value.takeIf { v -> !v.isNaN() } ?: return done }
            ?: done.state.ans.takeIf { state.line.editor.isEmpty } ?: return done
        return done.copy(prompt = Prompt.Store(value))
    }

    fun store(state: Notebook, name: String, value: Double): Notebook {
        val clean = MemoryName.clean(name)
        return when {
            clean.isEmpty() -> state
            MemoryName.isClassic(clean) -> state.copy(variables = state.variables + (clean[0] to value))
            else -> state.copy(named = state.named + (clean to value))
        }
    }

    /** RCL: puts the chosen memory into the expression. */
    fun recall(state: Notebook, name: String): Outcome {
        val code = if (MemoryName.isClassic(name)) name else "«$name»"
        return insert(state, Cmd.Type(Node.Token(name, code)))
    }

    private fun askExponent(state: Notebook): Outcome {
        val done = answered(state)
        val answer = done.state.line.answer ?: return done
        if (answer.label != null) return done
        val current = if (answer.format == Format.EXPONENT) answer.engShift else 0
        return done.copy(prompt = Prompt.Exponent(answer.value, current))
    }

    fun setExponent(state: Notebook, exponent: Int) =
        reformat(state) { it.copy(format = Format.EXPONENT, engShift = exponent) }

    /** Tapping an answer cycles fraction, mixed number and decimal, as far as each applies. */
    fun cycleFormat(state: Notebook, index: Int): Notebook {
        val line = state.lines.getOrNull(index) ?: return state
        val answer = line.answer ?: return state
        if (answer.label != null) return state
        val fraction = NumberFormat.fraction(answer.value)
        val next = when {
            fraction == null -> Format.DECIMAL
            answer.format == Format.FRACTION && fraction.numerator > fraction.denominator -> Format.MIXED
            answer.format == Format.FRACTION || answer.format == Format.MIXED -> Format.DECIMAL
            else -> Format.FRACTION
        }
        val lines = state.lines.toMutableList().also { it[index] = line.copy(answer = answer.copy(format = next)) }
        return state.copy(lines = lines)
    }

    private fun memoryAdd(state: Notebook, sign: Int): Outcome {
        val done = answered(state)
        val value = done.state.line.answer?.value?.takeIf { !it.isNaN() } ?: return done
        val total = (done.state.variables['M'] ?: 0.0) + sign * value
        return done.copy(state = done.state.copy(variables = done.state.variables + ('M' to total)))
    }

    private fun reformat(state: Notebook, change: (Answer) -> Answer): Notebook {
        val answer = state.line.answer ?: return state
        if (answer.label != null) return state
        val line = state.line.copy(answer = change(answer))
        return state.copy(lines = state.lines.toMutableList().also { it[state.active] = line })
    }

    /** Live result while typing; skipped for slow or random expressions. */
    fun preview(state: Notebook): String? {
        val line = state.line
        if (line.answer != null || line.error != null || line.editor.isEmpty) return null
        return try {
            val code = Linearizer.code(line.editor.nodes)
            val skip = listOf("integ(", "sigma(", "ran", "pol(", "rec(", "=")
            if (skip.any { it in code } || code.toDoubleOrNull() != null) return null
            val expression = ExpressionParser.parse(code, MemoryName.BY_NAME)
            // A letter with no value will give a tidied-up expression, not a number.
            if (freeLetters(state, listOf(expression)).isNotEmpty()) return null
            NumberFormat.format(finite(expression.eval(context(state, Budget(10_000)))))
        } catch (_: CalcException) {
            null
        }
    }
}

/** Saves lines and memories so they survive closing the app. */
object NotebookCodec {
    private const val SECTION = '\u001C'
    private const val ITEM = '\u001D'
    private const val FIELD = '\u001E'

    fun encode(state: Notebook): String {
        val memories = MemoryName.all(state).joinToString("$ITEM") { "${it.first}$FIELD${it.second}" }
        val lines = state.lines.joinToString("$ITEM") { line ->
            val a = line.answer
            listOf(
                MathCodec.encode(line.editor.nodes), a?.value?.toString().orEmpty(), a?.format?.name.orEmpty(),
                a?.engShift?.toString().orEmpty(), a?.label.orEmpty(), line.tag,
            ).joinToString("$FIELD")
        }
        return listOf(state.ans?.toString().orEmpty(), state.active.toString(), memories, lines).joinToString("$SECTION")
    }

    fun decode(text: String): Notebook {
        val parts = text.split(SECTION)
        if (parts.size != 4) return Notebook()
        val stored = parts[2].split(ITEM).mapNotNull {
            val pair = it.split(FIELD)
            val value = pair.getOrNull(1)?.toDoubleOrNull()
            if (pair[0].isEmpty() || value == null) null else pair[0] to value
        }
        val memories = stored.filter { MemoryName.isClassic(it.first) }.associate { it.first[0] to it.second }
        val named = stored.filterNot { MemoryName.isClassic(it.first) }.toMap()
        val lines = parts[3].split(ITEM).map {
            val f = it.split(FIELD)
            val value = f.getOrNull(1)?.toDoubleOrNull()
            val answer = value?.let { v ->
                Answer(
                    v, Format.entries.firstOrNull { e -> e.name == f.getOrNull(2) } ?: Format.DECIMAL,
                    f.getOrNull(3)?.toIntOrNull() ?: 0, f.getOrNull(4)?.ifEmpty { null },
                )
            }
            Line(Editor(MathCodec.decode(f[0])).toEnd(), answer, tag = f.getOrNull(5).orEmpty())
        }
        val active = (parts[1].toIntOrNull() ?: 0).coerceIn(0, lines.lastIndex)
        return Notebook(lines, active, variables = memories, ans = parts[0].toDoubleOrNull(), named = named)
    }
}
