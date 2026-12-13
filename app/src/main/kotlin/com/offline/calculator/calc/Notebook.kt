package com.offline.calculator.calc

import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.Budget
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.engine.Numerics
import com.offline.calculator.mathedit.BoxKind
import com.offline.calculator.mathedit.Cursor
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.Linearizer
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.mathedit.Node
import kotlin.math.abs

enum class Format { DECIMAL, FRACTION, MIXED, DMS, ENG }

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

data class Line(val editor: Editor = Editor(), val answer: Answer? = null, val error: String? = null)

enum class MemoryMode { STORE, RECALL }

data class Notebook(
    val lines: List<Line> = listOf(Line()),
    val active: Int = 0,
    /** Just evaluated: the next thing typed starts a new line. */
    val fresh: Boolean = false,
    val shift: Boolean = false,
    val alpha: Boolean = false,
    val hyp: Boolean = false,
    val memoryMode: MemoryMode? = null,
    val variables: Map<Char, Double> = emptyMap(),
    val ans: Double? = null,
) {
    val line get() = lines[active.coerceIn(0, lines.lastIndex)]
}

data class Record(val expression: String, val result: String)

sealed interface Prompt {
    data class Menu(val kind: MenuKind) : Prompt
    /** CALC: ask for the value of each memory used. */
    data class Values(val variables: Map<Char, Double>) : Prompt
}

data class Outcome(val state: Notebook, val record: Record? = null, val prompt: Prompt? = null)

/** All calculator behaviour, free of Android types so it can be tested. */
class NotebookLogic(private val angle: AngleMode) {
    private val maxLines = 50

    fun press(state: Notebook, key: SciKey): Outcome {
        val command = when {
            // While STO / RCL waits for a letter, only memory letters take their ALPHA meaning.
            state.memoryMode != null -> key.alpha?.takeIf { memoryName(it) != null } ?: key.primary
            state.shift -> key.shift ?: key.primary
            state.alpha -> key.alpha ?: key.primary
            else -> key.primary
        }
        return run(state.copy(shift = false, alpha = false), command)
    }

    private fun memoryName(command: Cmd): Char? =
        (command as? Cmd.Type)?.token?.code?.singleOrNull()?.takeIf { it in ExpressionParser.VARIABLES }

    fun run(start: Notebook, command: Cmd): Outcome {
        var state = start
        val mode = state.memoryMode
        if (mode != null) {
            state = state.copy(memoryMode = null)
            val name = memoryName(command)
            if (name != null) {
                return if (mode == MemoryMode.STORE) store(state, name) else insert(state, command)
            }
        }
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
            Cmd.Equals -> evaluate(state)
            Cmd.Delete -> Outcome(delete(state))
            Cmd.Clear -> Outcome(clear(state))
            Cmd.Solve -> solve(state)
            Cmd.Calc -> calc(state)
            Cmd.Store -> Outcome(state.copy(memoryMode = MemoryMode.STORE))
            Cmd.Recall -> Outcome(state.copy(memoryMode = MemoryMode.RECALL))
            is Cmd.MemoryAdd -> memoryAdd(state, command.sign)
            Cmd.ToggleFraction -> Outcome(reformat(state) {
                if (it.format == Format.FRACTION || it.format == Format.MIXED) it.copy(format = Format.DECIMAL)
                else if (NumberFormat.fraction(it.value) != null) it.copy(format = Format.FRACTION) else it.copy(format = Format.DECIMAL)
            })
            Cmd.ToggleMixed -> Outcome(reformat(state) {
                if (NumberFormat.fraction(it.value) == null) it
                else it.copy(format = if (it.format == Format.MIXED) Format.FRACTION else Format.MIXED)
            })
            Cmd.Dms ->
                if (state.line.answer != null && state.fresh) {
                    Outcome(reformat(state) { it.copy(format = if (it.format == Format.DMS) Format.DECIMAL else Format.DMS) })
                } else {
                    insert(state, Cmd.Type(Node.Token("°")))
                }
            is Cmd.Eng -> Outcome(reformat(state) {
                if (it.format == Format.ENG) it.copy(engShift = (it.engShift + command.step).coerceIn(-3, 3))
                else it.copy(format = Format.ENG, engShift = 0)
            })
            is Cmd.Menu -> Outcome(state, prompt = Prompt.Menu(command.kind))
        }
    }

    // Editing

    private fun edit(state: Notebook, editor: Editor): Notebook {
        val line = state.line
        val next = if (editor.nodes == line.editor.nodes) line.copy(editor = editor) else Line(editor)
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
        val state = start.copy(shift = false, alpha = false, hyp = false, memoryMode = null)
        return when (char) {
            '\n' -> evaluate(state)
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
        EvalContext(angle = angle, ans = state.ans, variables = state.variables, budget = budget)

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
            if ('=' in code) return solve(state)
            val context = context(state)
            val expression = ExpressionParser.parse(code)
            val value = finite(expression.eval(context))
            val label = when {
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
            val answer = Answer(value, format, label = label)
            val next = state.copy(ans = value, variables = state.variables + context.outputs)
            Outcome(finish(next, answer, null), record(next, answer))
        } catch (e: CalcException) {
            Outcome(finish(state, null, e.message))
        }
    }

    private fun usesFraction(nodes: List<Node>): Boolean = nodes.any { node ->
        node is Node.Box && (node.kind == BoxKind.FRACTION || node.kind == BoxKind.MIXED ||
            node.slots.any { usesFraction(it) })
    }

    /** Solves for X. Without "=" the expression is set equal to zero. */
    private fun solve(state: Notebook): Outcome {
        if (state.line.editor.isEmpty) return Outcome(state)
        return try {
            val sides = Linearizer.code(state.line.editor.nodes).split('=')
            if (sides.size > 2) throw CalcException("Use only one =")
            val left = ExpressionParser.parse(sides[0])
            val right = sides.getOrNull(1)?.let { ExpressionParser.parse(it) }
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

    private fun calc(state: Notebook): Outcome {
        if (state.line.editor.isEmpty) return Outcome(state)
        return try {
            val used = ExpressionParser.parse(Linearizer.code(state.line.editor.nodes)).variables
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

    private fun store(state: Notebook, name: Char): Outcome {
        val done = answered(state)
        val value = done.state.line.answer?.value ?: done.state.ans.takeIf { state.line.editor.isEmpty } ?: return done
        return done.copy(state = done.state.copy(variables = done.state.variables + (name to value)))
    }

    private fun memoryAdd(state: Notebook, sign: Int): Outcome {
        val done = answered(state)
        val value = done.state.line.answer?.value ?: return done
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
            NumberFormat.format(finite(ExpressionParser.parse(code).eval(context(state, Budget(10_000)))))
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
        val memories = state.variables.entries.joinToString("$ITEM") { "${it.key}$FIELD${it.value}" }
        val lines = state.lines.joinToString("$ITEM") { line ->
            val a = line.answer
            listOf(
                MathCodec.encode(line.editor.nodes), a?.value?.toString().orEmpty(), a?.format?.name.orEmpty(),
                a?.engShift?.toString().orEmpty(), a?.label.orEmpty(),
            ).joinToString("$FIELD")
        }
        return listOf(state.ans?.toString().orEmpty(), state.active.toString(), memories, lines).joinToString("$SECTION")
    }

    fun decode(text: String): Notebook {
        val parts = text.split(SECTION)
        if (parts.size != 4) return Notebook()
        val memories = parts[2].split(ITEM).mapNotNull {
            val pair = it.split(FIELD)
            val name = pair[0].singleOrNull()
            val value = pair.getOrNull(1)?.toDoubleOrNull()
            if (name == null || value == null) null else name to value
        }.toMap()
        val lines = parts[3].split(ITEM).map {
            val f = it.split(FIELD)
            val value = f.getOrNull(1)?.toDoubleOrNull()
            val answer = value?.let { v ->
                Answer(
                    v, Format.entries.firstOrNull { e -> e.name == f.getOrNull(2) } ?: Format.DECIMAL,
                    f.getOrNull(3)?.toIntOrNull() ?: 0, f.getOrNull(4)?.ifEmpty { null },
                )
            }
            Line(Editor(MathCodec.decode(f[0])).toEnd(), answer)
        }
        val active = (parts[1].toIntOrNull() ?: 0).coerceIn(0, lines.lastIndex)
        return Notebook(lines, active, variables = memories, ans = parts[0].toDoubleOrNull())
    }
}
