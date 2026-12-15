package com.offline.calculator

import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.EditorSession
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.Notebook
import com.offline.calculator.calc.Record
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.graph.GraphBook
import com.offline.calculator.graph.GraphCodec
import com.offline.calculator.graph.GraphMath
import com.offline.calculator.graph.GraphType
import com.offline.calculator.graph.Viewport
import com.offline.calculator.graph.middleTruncate
import com.offline.calculator.graph.visibleArea
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.Linearizer
import com.offline.calculator.mathedit.MathText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class SessionTest {
    private var state = Notebook()
    private val records = mutableListOf<Record>()
    private fun session(graph: Boolean = false) =
        EditorSession({ state }, { state = it }, { AngleMode.RAD }, graph, onRecord = { records += it })

    private fun key(rows: List<List<SciKey>>, label: String) = rows.flatten().first { it.label == label }
    private fun code(line: Int = state.active) = Linearizer.code(state.lines[line].editor.nodes)

    @Test fun undoAndRedo() {
        val s = session()
        assertFalse(s.canUndo)
        s.press(key(ScientificKeys.numbers, "1"))
        s.press(key(ScientificKeys.numbers, "2"))
        s.left() // moving the cursor is not an undo step
        s.undo()
        assertEquals("1", code())
        s.redo()
        assertEquals("12", code())
        s.undo()
        s.undo()
        assertEquals("", code())
        assertNull(state.line.answer)
        s.redo()
        s.press(key(ScientificKeys.numbers, "3"))
        assertFalse(s.canRedo)
        s.press(key(ScientificKeys.numbers, "="))
        assertEquals(1, records.size)
    }

    @Test fun alphaKeyboard() {
        val s = session()
        s.toggleAlpha()
        "sin".forEach { s.letter(it) }
        s.letter('(')
        s.toggleShift()
        s.letter('a')
        assertTrue("the keyboard stays open", state.alpha)
        assertFalse("shift is for one letter", state.shift)
        assertEquals("sin(A", code())
    }

    @Test fun graphLinesAreNotEvaluated() {
        val s = session(graph = true)
        s.press(key(ScientificKeys.graph, "x"))
        // "=" types an equals sign; it no longer starts a new function.
        s.press(key(ScientificKeys.graph, "="))
        s.press(key(ScientificKeys.polar, "θ"))
        assertEquals(1, state.lines.size)
        assertEquals("x=x", code(0))
        s.newLine()
        s.press(key(ScientificKeys.graph, "x"))
        assertEquals("x", code(1))
        assertTrue(records.isEmpty())
        assertNull(s.press(key(ScientificKeys.functions, "CALC")))
        s.removeLine(0)
        assertEquals(1, state.lines.size)
        assertEquals("x", code())
        s.removeLine(0)
        assertEquals("", code())
    }

    @Test fun converterKeys() {
        val labels = ScientificKeys.converter.flatten().map { it.label }
        assertTrue("(" in labels && ")" in labels)
        assertFalse("Ans" in labels || "=" in labels)
        assertTrue(ScientificKeys.converter.flatten().all { it.shift == null && it.shiftLabel.isEmpty() })
    }

    @Test fun graphTabs() {
        var book = GraphBook().add().add()
        assertEquals(listOf(1, 2, 3), book.tabs.map { it.id })
        book = book.update(2) {
            it.copy(name = "Rose curve", type = GraphType.POLAR, bounds = Viewport(-2.0, 2.0, -2.0, 2.0),
                xStep = 0.5, thetaTo = PI, configured = true,
                functions = Notebook(lines = listOf(com.offline.calculator.calc.Line(
                    Editor().insert(com.offline.calculator.mathedit.Node.Token("x")).toEnd()))))
        }
        val restored = GraphCodec.decode(GraphCodec.encode(book))!!
        assertEquals(book, restored)
        assertEquals(2, book.close(1).active.let { book.close(1).tabs[it].id }.let { 2 })
        assertEquals(1, book.close(3).active)
        assertEquals(1, GraphBook().close(1).tabs.size)
        assertNull(GraphCodec.decode(""))
    }

    @Test fun axisRatio() {
        val view = Viewport(-10.0, 10.0, -10.0, 10.0)
        val tall = visibleArea(view, 1.0, 400.0, 800.0)
        assertEquals(20.0, tall.width, 1e-9)
        assertEquals(40.0, tall.height, 1e-9)
        val double = visibleArea(view, 2.0, 400.0, 400.0)
        assertEquals(20.0, double.width, 1e-9)
        assertEquals(40.0, double.height, 1e-9)
        assertEquals(view, visibleArea(view, null, 400.0, 800.0))
    }

    @Test fun angleAndRatioAreSaved() {
        val book = GraphBook().update(1) { it.copy(angle = AngleMode.DEG, ratio = null) }
        assertEquals(book, GraphCodec.decode(GraphCodec.encode(book)))
        // A tab saved by the previous version still opens.
        val old = GraphCodec.encode(book).split('\u0012').dropLast(8).joinToString("\u0012")
        val opened = GraphCodec.decode(old)!!.tab
        assertEquals(AngleMode.RAD, opened.angle)
        assertEquals(1.0, opened.ratio!!, 0.0)
    }

    @Test fun names() {
        assertEquals("short", middleTruncate("short"))
        assertEquals("abcdefghij", middleTruncate("abcdefghij"))
        assertEquals("Tempe…ture", middleTruncate("Temperature"))
        assertEquals(10, middleTruncate("a very long plot name").length)
    }

    @Test fun radialSamplingAndReadableText() {
        val circle = GraphMath.polar(0.0, 2 * PI) { 2.0 }
        assertEquals(1, circle.size)
        assertTrue(circle[0].all { kotlin.math.abs(it.x * it.x + it.y * it.y - 4) < 1e-9 })
        val s = session()
        s.press(key(ScientificKeys.functions, "▫/▫"))
        s.press(key(ScientificKeys.numbers, "5"))
        s.vertical(false)
        s.press(key(ScientificKeys.numbers, "2"))
        assertEquals("5/2", MathText.plain(state.line.editor.nodes))
    }

    @Test fun relationKeys() {
        val equals = ScientificKeys.graph.flatten().first { it.label == "=" }
        assertEquals("< > ≤ ≥", equals.shiftLabel)
        val shifted = session(graph = true)
        shifted.toggleShift()
        val prompt = shifted.press(equals)
        assertEquals(Prompt.Menu(MenuKind.RELATIONS), prompt)
        assertEquals(listOf("<", ">", "≤", "≥"), ScientificKeys.relations.map { (it.second as Cmd.Type).token.show })
        shifted.run(ScientificKeys.relations[3].second)
        assertEquals("≥", code(0))
    }
}
