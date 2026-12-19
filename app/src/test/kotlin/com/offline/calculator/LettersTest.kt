package com.offline.calculator

import com.offline.calculator.functions.Expr
import com.offline.calculator.functions.ExprParser
import com.offline.calculator.functions.FunctionWork
import com.offline.calculator.functions.SymbolicWork
import com.offline.calculator.functions.bindLetters
import com.offline.calculator.functions.eval
import com.offline.calculator.functions.freeLetters
import com.offline.calculator.functions.show
import com.offline.calculator.functions.tidy
import com.offline.calculator.tabs.TabSwap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LettersTest {
    private fun p(text: String, defs: Map<String, Expr> = emptyMap()) = ExprParser.parse(text, defs)

    @Test
    fun lettersKeepTheirCase() {
        assertEquals(listOf("A", "a"), freeLetters(p("a + A + x")))
        assertEquals(listOf("x"), listOf("x").filter { it == "x" })
        assertEquals(emptyList<String>(), freeLetters(p("X + 2x")))
    }

    @Test
    fun storedLettersBecomeNumbers() {
        val e = bindLetters(p("a x + b"), mapOf("a" to 2.0))
        assertEquals(listOf("b"), freeLetters(e))
        assertEquals(7.0, eval(bindLetters(p("a x + b"), mapOf("a" to 2.0, "b" to 1.0)), mapOf("x" to 3.0)), 1e-12)
    }

    @Test
    fun tidyCollectsLikeTerms() {
        assertEquals("3a", show(tidy(p("2a + a"))))
        assertEquals("a² + 2a + 1", show(tidy(p("(a + 1)^2"))))
        assertEquals("2ab", show(tidy(p("a * 2 * b"))))
        assertEquals("a + 2", show(tidy(p("a + 1 + 1"))))
    }

    @Test
    fun evaluatingKeepsUnknownLetters() {
        val w = FunctionWork.evaluate(p("a x"), "f", 2.0)
        assertEquals("f(2) = 2a", w.answer)
        assertTrue(w.warnings.isNotEmpty())
        assertEquals("f(3) = 3a + b", FunctionWork.evaluate(p("a x + b").let { bindLetters(it, emptyMap()) }, "f", 3.0).answer)
    }

    @Test
    fun solvingKeepsUnknownLetters() {
        assertEquals("x = 6 / a", FunctionWork.solve(p("a x + 1"), p("7")).answer)
        assertEquals("x = 3a", FunctionWork.solve(p("x / a"), p("3")).answer)
        assertEquals("x = 3a", FunctionWork.solve(p("x / a"), p("3")).answer)
        // x appears twice, so the coefficients are collected first.
        assertEquals("x = 6 / (a + 1)", FunctionWork.solve(p("a x + x"), p("6")).answer)
        val quad = FunctionWork.solve(p("x^2 + b x"), p("0")).answer.orEmpty()
        assertTrue(quad, quad.startsWith("x = ") && " or " in quad)
    }

    @Test
    fun quadraticWithLettersGivesTheFormula() {
        val w = SymbolicWork.quadratic(p("1"), p("b"), p("c"))
        assertTrue(w.answer.orEmpty(), "√(b² − 4c)" in w.answer.orEmpty() && "(−b" in w.answer.orEmpty())
        val roots = FunctionWork.solve(p("x^2 - 5x + c"), p("0")).answer.orEmpty()
        assertTrue(roots, "4c" in roots && "25" in roots)
    }

    @Test
    fun solvingStillWorksWithoutLetters() {
        assertEquals("x = 3", FunctionWork.solve(p("2x + 1"), p("7")).answer)
    }

    @Test
    fun compositeAndInverseKeepLetters() {
        val f = p("a x + 1")
        val g = p("x^2")
        assertEquals("f(g(x)) = ax² + 1", FunctionWork.composite(f, "f", g, "g").answer)
        assertEquals("f⁻¹(x) = (x − 1) / a", FunctionWork.inverse(f, "f").answer)
    }

    @Test
    fun labelsWithDigitsCanBeCalled() {
        val defs = mapOf("f1" to p("2x"), "g" to p("x + 1"))
        assertEquals(8.0, eval(p("f1(g(3))", defs)), 1e-12)
        assertEquals(6.0, eval(p("f1 (3)", defs)), 1e-12)
        // Without a definition the same text is a product.
        assertEquals(6.0, eval(p("f1", emptyMap()), mapOf("f" to 6.0)), 1e-12)
    }

    @Test
    fun tabsKeepTheirOwnValues() {
        val live = listOf("fn.")
        val start = mapOf("fn.f" to "2x", "fn.page" to "SOLVE", "other" to "keep", "tabs.fn.2.data.fn.f" to "x^2")
        // Leave tab 1 for tab 2.
        val moved = TabSwap.switch(start, live, "tabs.fn.1.data.", "tabs.fn.2.data.")
        assertEquals("x^2", moved["fn.f"])
        assertEquals(null, moved["fn.page"])
        assertEquals("2x", moved["tabs.fn.1.data.fn.f"])
        assertEquals("SOLVE", moved["tabs.fn.1.data.fn.page"])
        assertEquals("keep", moved["other"])
        assertEquals(null, moved["tabs.fn.2.data.fn.f"])
        // And back again.
        val back = TabSwap.switch(moved, live, "tabs.fn.2.data.", "tabs.fn.1.data.")
        assertEquals("2x", back["fn.f"])
        assertEquals("SOLVE", back["fn.page"])
        assertEquals("x^2", back["tabs.fn.2.data.fn.f"])
        // Tab 1 and tab 10 do not mix.
        val tens = TabSwap.switch(mapOf("fn.a" to "1", "tabs.fn.10.data.fn.a" to "ten"), live, "tabs.fn.1.data.", null)
        assertEquals("ten", tens["tabs.fn.10.data.fn.a"])
        assertEquals("1", tens["tabs.fn.1.data.fn.a"])
        // Closing: the live values are thrown away and another tab comes in.
        val closed = TabSwap.switch(back, live, null, "tabs.fn.2.data.")
        assertEquals("x^2", closed["fn.f"])
        assertTrue(closed.keys.none { it.startsWith("tabs.fn.2.data.") })
    }
}

class VectorPlotTest {
    private fun near(expected: Double, actual: Double) = assertEquals(expected, actual, 1e-9)

    @Test
    fun rotatingFromTheSide() {
        val x = com.offline.calculator.vectors.VectorPlot.rotate(1.0, 0.0, 0.0, 0.0, 0.0)
        near(1.0, x.right); near(0.0, x.up); near(0.0, x.toward)
        // y points away from the viewer, so it is "behind" (negative toward) and has no height from the side.
        val y = com.offline.calculator.vectors.VectorPlot.rotate(0.0, 1.0, 0.0, 0.0, 0.0)
        near(0.0, y.right); near(0.0, y.up); near(-1.0, y.toward)
        val z = com.offline.calculator.vectors.VectorPlot.rotate(0.0, 0.0, 1.0, 0.0, 0.0)
        near(1.0, z.up)
    }

    @Test
    fun lookingDownFromAbove() {
        val y = com.offline.calculator.vectors.VectorPlot.rotate(0.0, 1.0, 0.0, 0.0, Math.PI / 2)
        near(1.0, y.up); near(0.0, y.right)
        val z = com.offline.calculator.vectors.VectorPlot.rotate(0.0, 0.0, 1.0, 0.0, Math.PI / 2)
        near(0.0, z.up); near(1.0, z.toward)
    }

    @Test
    fun turningTheView() {
        val x = com.offline.calculator.vectors.VectorPlot.rotate(1.0, 0.0, 0.0, Math.PI / 2, 0.0)
        near(0.0, x.right); near(-1.0, x.toward)
        // A turn never changes a length.
        val s = com.offline.calculator.vectors.VectorPlot.rotate(3.0, 4.0, 12.0, 0.7, 0.4)
        near(13.0, Math.sqrt(s.right * s.right + s.up * s.up + s.toward * s.toward))
    }

    @Test
    fun axesFitTheVectors() {
        val v = com.offline.calculator.vectors.VectorPlot
        near(5.0, v.reach(listOf(listOf(3.0, 4.0))))
        near(10.0, v.reach(listOf(listOf(3.0, -7.5))))
        near(1.0, v.reach(listOf(listOf(0.2, 0.1))))
        near(1.0, v.reach(emptyList()))
        near(2.0, v.tickStep(10.0 / 2))
        assertEquals(listOf(3.0, 4.0, 0.0), v.firstComponents(listOf(3.0, 4.0), 3))
        assertEquals(listOf(3.0, 4.0), v.firstComponents(listOf(3.0, 4.0, 5.0, 6.0), 2))
    }
}

class LetterToolsTest {
    private val solver = com.offline.calculator.calc.NotebookLogic(com.offline.calculator.engine.AngleMode.RAD, solver = true)

    private fun enter(state: com.offline.calculator.calc.Notebook, text: String): com.offline.calculator.calc.Notebook {
        val typed = text.fold(state) { s, c -> solver.type(s, c).state }
        return solver.run(typed, com.offline.calculator.calc.Cmd.Equals).state
    }

    private fun shown(state: com.offline.calculator.calc.Notebook) = state.lines.last { it.answer != null }.answer?.text()

    @Test
    fun anEquationLineKeepsUnsetLetters() {
        assertEquals("x = 6 / a", shown(enter(com.offline.calculator.calc.Notebook(), "a×x+1=7")))
    }

    @Test
    fun anEquationLineUsesStoredLetters() {
        var state = enter(com.offline.calculator.calc.Notebook(), "a=2")
        assertEquals("a = 2", shown(state))
        state = enter(state, "a×x+1=7")
        assertEquals(state.line.error.orEmpty(), "x = 3", shown(state))
        // And x=5 is still an equation, not an assignment.
        assertEquals("x = 5", shown(enter(com.offline.calculator.calc.Notebook(), "x=5")))
    }

    @Test
    fun solverBoxesUseAndKeepLetters() {
        val form = com.offline.calculator.solver.SolverForm()
            .created(com.offline.calculator.solver.SolverKind.POLYNOMIAL, 1, 2)
            .with(0, 0, "a").with(0, 1, "-6")
        assertEquals(listOf("x = 6 / a", "a has no value. Type a=2 in a box to get numbers."), form.solve())
        val memory = com.offline.calculator.solver.SolverForm.Memory(named = mapOf("a" to 2.0))
        assertEquals(listOf("x1 = 3"), form.solve(memory).map { it.substringBefore("  (") })
        // A box such as a=2 reads as its value, and can be found so the letter gets stored.
        val boxed = form.with(0, 0, "a=2")
        assertEquals(listOf('a' to "2"), boxed.assignments())
        assertEquals(listOf("x1 = 3"), boxed.solve().map { it.substringBefore("  (") })
        // Simultaneous equations with a letter that has no value say so.
        var simultaneous = com.offline.calculator.solver.SolverForm().created(com.offline.calculator.solver.SolverKind.SIMULTANEOUS, 2, 2)
        listOf(listOf("1", "1", "b"), listOf("1", "-1", "1")).forEachIndexed { r, row -> row.forEachIndexed { c, t -> simultaneous = simultaneous.with(r, c, t) } }
        assertEquals("b has no value. Type b=2 in a box to give it one.", simultaneous.solve().single())
    }

    @Test
    fun assignmentsAreRead() {
        val read = com.offline.calculator.functions.LetterAssignment
        assertEquals('a' to "2+3", read.read(" a = 2+3 "))
        assertEquals(null, read.read("a<2"))
        assertEquals(null, read.read("ab=2"))
        assertEquals(null, read.read("2x+1"))
        assertEquals(5.0, read.valueOf("2+3", emptyMap()), 0.0)
        assertEquals(6.0, read.valueOf("a*3", mapOf("a" to 2.0)), 0.0)
        try { read.valueOf("b+1", emptyMap()); org.junit.Assert.fail() } catch (e: com.offline.calculator.engine.CalcException) { assertTrue(e.message.orEmpty(), "no value" in e.message.orEmpty()) }
    }
}
