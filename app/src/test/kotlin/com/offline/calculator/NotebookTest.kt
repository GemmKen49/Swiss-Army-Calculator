package com.offline.calculator

import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.Format
import com.offline.calculator.calc.Notebook
import com.offline.calculator.calc.NotebookCodec
import com.offline.calculator.calc.NotebookLogic
import com.offline.calculator.calc.Outcome
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.mathedit.BoxKind
import com.offline.calculator.mathedit.Cursor
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.Linearizer
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.mathedit.MathLayout
import com.offline.calculator.mathedit.Node
import com.offline.calculator.mathedit.TextWidth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class NotebookTest {
    private val logic = NotebookLogic(AngleMode.RAD)
    private val keys = (ScientificKeys.numbers + ScientificKeys.functions).flatten()
    private fun key(label: String): SciKey = keys.first { it.label == label }

    /** Presses keys by label; "S:" uses SHIFT, "A:" uses the ALPHA keyboard, arrows move the cursor. */
    private fun press(vararg labels: String, from: Notebook = Notebook()): Notebook = labels.fold(from) { state, label ->
        when {
            label == ">" -> logic.right(state)
            label == "<" -> logic.left(state)
            label == "down" -> logic.vertical(state, false)
            label == "up" -> logic.vertical(state, true)
            label.startsWith("S:") -> logic.press(state.copy(shift = true), key(label.drop(2))).state
            label.startsWith("A:") -> logic.type(state, label[2]).state
            else -> logic.press(state, key(label)).state
        }
    }

    private fun result(state: Notebook) = state.line.answer?.text() ?: "error: ${state.line.error}"

    private fun calc(text: String, angle: AngleMode = AngleMode.RAD) =
        NumberFormat.format(ExpressionParser.evaluate(text, EvalContext(angle = angle)))

    @Test fun calculus() {
        assertEquals("1", calc("integ(cos(X),0,π÷2)"))
        assertEquals("0.333333333333", calc("integ(X^2,0,1)"))
        assertEquals("2", calc("integ(2X,0,1)+1"))
        assertEquals(2.0, ExpressionParser.evaluate("integ(1÷sqrt(X),0,1)"), 1e-4)
        assertEquals("55", calc("sigma(X,1,10)"))
        assertEquals("6", calc("deriv(X^2,3)"))
        assertEquals("3", calc("logb(2,8)"))
        assertEquals("-2", calc("root(3,−8)"))
        assertEquals("1.5", calc("1°30°0°"))
        assertEquals("5", calc("pol(3,4)"))
        assertEquals("90", calc("rad(π÷2)", AngleMode.DEG))
        assertEquals("1", calc("sin(100)", AngleMode.GRA))
    }

    @Test fun formats() {
        assertEquals(NumberFormat.Fraction(false, 3, 4), NumberFormat.fraction(0.75))
        assertEquals(NumberFormat.Fraction(true, 1, 3), NumberFormat.fraction(-1.0 / 3))
        assertNull(NumberFormat.fraction(PI))
        assertNull(NumberFormat.fraction(2.0))
        assertEquals("1°30°0°", NumberFormat.sexagesimal(1.5))
        assertEquals("12.345E3", NumberFormat.engineering(12345.0))
        assertEquals("12345E0", NumberFormat.engineering(12345.0, -1))
    }

    @Test fun integralFromKeys() {
        // The example on the photo: ∫ from 0 to π/2 of cos(X) dx.
        val state = press("∫", "0", ">", "▫/▫", "S:×10ˣ", ">", "2", ">", ">", "cos", "A:X", ")", "=")
        assertEquals("1", result(state))
        assertEquals("integ(cos(X),0,((π)÷(2)))", Linearizer.code(state.line.editor.nodes))
    }

    @Test fun linesAndAnswers() {
        var state = press("2", "+", "3", "=")
        assertEquals("5", result(state))
        state = press("×", "4", "=", from = state)
        assertEquals(2, state.lines.size)
        assertEquals("20", result(state))
        state = press("7", from = state)
        assertEquals(3, state.lines.size)
        state = press("up", "up", from = state)
        assertEquals(0, state.active)
        // Editing an old line clears only its own answer.
        state = press("DEL", "9", from = state)
        assertNull(state.line.answer)
        assertEquals("20", state.lines[1].answer?.text())
        assertEquals(3, state.lines.size)
    }

    @Test fun fractionsAndAnswerCycling() {
        var state = press("▫/▫", "1", "down", "3", ">", "+", "▫/▫", "1", "down", "6", "=")
        assertEquals("1/2", result(state))
        state = logic.cycleFormat(state, 0)
        assertEquals("0.5", result(state))
        assertEquals("1/2", result(logic.cycleFormat(state, 0)))
        // The example asked for: 5/2 > 2 1/2 > 2.5 > 5/2.
        state = press("▫/▫", "5", "down", "2", "=")
        val seen = (1..4).map { result(state).also { state = logic.cycleFormat(state, 0) } }
        assertEquals(listOf("5/2", "2 1/2", "2.5", "5/2"), seen)
        state = press("▫/▫", "down", "2", "=", from = Notebook())
        assertTrue(state.line.error!!.contains("empty box"))
        assertEquals("9", result(press("3", "x²", "=")))
        assertEquals("2000", result(press("2", "×10ˣ", "3", "=")))
        assertEquals("0.25", result(press("4", "x⁻¹", "=")))
    }

    @Test fun memories() {
        var state = press("4", "2", "=")
        val asked = logic.press(state.copy(shift = true), key("RCL")).prompt as Prompt.Store
        assertEquals(42.0, asked.value, 0.0)
        state = logic.store(state, "A", asked.value)
        state = press("AC", "AC", "A:A", "×", "2", "=", from = state)
        assertEquals("84", result(state))
        state = press("M+", "M+", "S:M+", from = state)
        assertEquals(84.0, state.variables.getValue('M'), 0.0)
        assertTrue(logic.press(state, key("RCL")).prompt is Prompt.Recall)
        assertEquals("126", result(logic.evaluate(logic.recall(press("+", from = state), "A").state).state))
    }

    @Test fun solveAndCalc() {
        val equation = press("2", "A:X", "+", "1", "A:=", "9")
        assertEquals("X = 4", result(press("S:CALC", from = equation)))
        assertEquals("X = 4", result(press("=", from = equation)))
        val formula = press("A:X", "x²", "+", "A:A")
        val asked = logic.press(formula, key("CALC"))
        assertEquals(setOf('A', 'X'), (asked.prompt as Prompt.Values).variables.keys)
        assertEquals("11", result(logic.calculateWith(formula, mapOf('A' to 2.0, 'X' to 3.0)).state))
    }

    @Test fun hyperbolicDeleteAndClear() {
        val state = press("hyp", "sin", "0", "=")
        assertEquals("sinh(0", Linearizer.code(state.lines[0].editor.nodes))
        // DEL steps into a filled structure and removes an empty one.
        val box = press("√", "DEL")
        assertTrue(box.line.editor.isEmpty)
        assertEquals("sqrt(4)", Linearizer.code(press("√", "4", ">", "DEL", "DEL", "4").line.editor.nodes))
        assertTrue(press("1", "AC").line.editor.isEmpty)
    }

    @Test fun phoneKeyboard() {
        var state = Notebook()
        "12/4".forEach { state = logic.type(state, it).state }
        assertEquals("((12)÷(4))", Linearizer.code(state.line.editor.nodes))
        state = logic.type(state, '\n').state
        assertEquals("3", result(state))
        "+sin(0)".forEach { state = logic.type(state, it).state }
        assertEquals("3", result(logic.type(state, '\n').state))
    }

    @Test fun savingAndLayout() {
        val state = press("∫", "0", ">", "1", ">", "A:X", ">", "+", "▫/▫", "1", "down", "2", "=")
        assertEquals("1", result(state))
        val restored = NotebookCodec.decode(NotebookCodec.encode(state))
        assertEquals(state.lines[0].editor.nodes, restored.lines[0].editor.nodes)
        assertEquals(state.lines[0].answer, restored.lines[0].answer)
        assertEquals(state.ans, restored.ans)
        assertEquals(Notebook(), NotebookCodec.decode("junk"))
        MathCodec.decode("\u0005Z\u0002broken")

        val layout = MathLayout(TextWidth { text, size -> text.length * size * 0.6f }, 40f)
        BoxKind.entries.forEach { kind ->
            val editor = Editor().box(kind)
            val picture = layout.layout(editor.nodes)
            assertNotNull(kind.name, picture.caret(editor.cursor))
            assertTrue(picture.width > 0 && picture.height > 0)
        }
        val long = List(60) { Node.Token("8") }
        val wrapped = layout.layout(long, wrapAt = 300f)
        assertTrue(wrapped.width <= 300f && wrapped.height > 150f)
        assertEquals(Cursor(emptyList(), 0), wrapped.nearest(0f, 0f))
        assertEquals(61, wrapped.carets.size)
    }

    @Test fun everyKeyIsSafe() {
        // No key in any mode may crash, on an empty line or a filled one.
        val starts = listOf(Notebook(), press("5", "="), press("▫/▫"), press("1", "+"))
        starts.forEach { start ->
            keys.forEach { key ->
                logic.press(start, key)
                logic.press(start.copy(shift = true), key)
            }
        }
        (ScientificKeys.constants + ScientificKeys.conversions + ScientificKeys.angles).forEach { (name, command) ->
            val done: Outcome = logic.run(logic.run(press("2"), command).state, Cmd.Equals)
            if (!name.startsWith("Value")) assertNotNull(name, done.state.line.answer)
        }
        assertEquals(Format.DECIMAL, logic.cycleFormat(press("5", "="), 0).line.answer?.format)
    }
}
