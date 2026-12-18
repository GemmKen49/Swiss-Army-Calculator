package com.offline.calculator

import com.offline.calculator.engine.CalcException
import com.offline.calculator.functions.Expr
import com.offline.calculator.functions.ExprParser
import com.offline.calculator.functions.FunctionWork
import com.offline.calculator.functions.eval
import com.offline.calculator.functions.show
import com.offline.calculator.functions.toPoly
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class FunctionsTest {
    private fun p(text: String, defs: Map<String, Expr> = emptyMap()) = ExprParser.parse(text, defs)

    private fun solve(text: String): String {
        val sides = text.split('=')
        return try {
            FunctionWork.solve(p(sides[0]), p(sides.getOrElse(1) { "0" })).answer.orEmpty()
        } catch (e: CalcException) {
            throw CalcException("$text: ${e.message}")
        }
    }

    private fun refuses(block: () -> Unit) {
        try { block(); fail("expected a CalcException") } catch (e: CalcException) { }
    }

    @Test
    fun readsAndShowsExpressions() {
        assertEquals("2x + 3", show(p("2x+3")))
        assertEquals("x² − 1", show(p("x^2-1")))
        assertEquals("3(x + 1)²", show(p("3(x+1)^2")))
        assertEquals("√x", show(p("sqrt(x)")))
        assertEquals("(x − 2) / 3", show(p("(x-2)/3")))
        assertEquals("x² + 4x + 1", show(p("x² + 4x + 1")))
        assertEquals("−x²", show(p("-x^2")))
        assertEquals("e^(2x)", show(p("e^(2x)")))
        assertEquals("x(x + 1)", show(p("x(x+1)")))
        assertEquals(-4.0, eval(p("-x^2"), mapOf("x" to 2.0)), 1e-12)
        assertEquals(0.125, eval(p("2^-3")), 1e-12)
        assertEquals(512.0, eval(p("2^3^2")), 1e-12)
        assertEquals(7.0, eval(p("2x+3"), mapOf("x" to 2.0)), 1e-12)
        refuses { p("2x+") }
        refuses { p("") }
        refuses { p("2 $ 3") }
    }

    @Test
    fun namedFunctionsCanBeCalled() {
        val f = p("2x+3")
        val g = p("x^2-1")
        val defs = mapOf("f" to f, "g" to g)
        assertEquals(2.0 * (3.0 * 3.0 - 1) + 3, eval(p("f(g(3))", defs)), 1e-12)
        assertEquals("2(x² − 1) + 3", show(p("f(g(x))", defs)))
        assertEquals(11.0, eval(p("f(4)", defs)), 1e-12)
    }

    @Test
    fun polynomialForm() {
        val poly = toPoly(p("(x+1)^2 - (x-1)^2"))
        assertNotNull(poly)
        assertEquals(1, poly!!.degree)
        assertEquals("4x", show(poly.toExpr()))
        assertEquals(null, toPoly(p("sqrt(x)")))
        assertEquals(null, toPoly(p("1/x")))
    }

    @Test
    fun evaluatesStepByStep() {
        val w = FunctionWork.evaluate(p("3x+1"), "f", 2.0)
        assertEquals("f(2) = 7", w.answer)
        assertEquals("f(2) = 3 × 2 + 1", w.steps[1].text)
        assertTrue(w.steps.any { it.text == "= 6 + 1" })
        val negative = FunctionWork.evaluate(p("x^2+1"), "f", -2.0)
        assertEquals("f(−2) = 5", negative.answer)
        refuses { FunctionWork.evaluate(p("1/x"), "f", 0.0) }
    }

    @Test
    fun composesFunctions() {
        val f = p("2x+3")
        val g = p("x^2-1")
        assertEquals("f(g(x)) = 2x² + 1", FunctionWork.composite(f, "f", g, "g").answer)
        assertEquals("g(f(x)) = 4x² + 12x + 8", FunctionWork.composite(g, "g", f, "f").answer)
        val roots = FunctionWork.composite(p("sqrt(x)"), "f", p("x+4"), "g")
        assertEquals("f(g(x)) = √(x + 4)", roots.answer)
        assertTrue(roots.steps.last().text.contains("✓"))
    }

    @Test
    fun invertsFunctions() {
        assertEquals("f⁻¹(x) = (x − 2) / 3", FunctionWork.inverse(p("3x+2"), "f").answer)
        assertEquals("f⁻¹(x) = 2 / (x − 1)", FunctionWork.inverse(p("2/x+1"), "f").answer)
        assertEquals("f⁻¹(x) = (x − 2)² + 1", FunctionWork.inverse(p("sqrt(x-1)+2"), "f").answer)
        assertEquals("f⁻¹(x) = (x + 1) / (x − 1)", FunctionWork.inverse(p("(x+1)/(x-1)"), "f").answer)
        assertEquals("g⁻¹(x) = ln(x) / ln(2)", FunctionWork.inverse(p("2^x"), "g").answer)
        assertEquals("f⁻¹(x) = ln(x)", FunctionWork.inverse(p("e^x"), "f").answer)
        val quadratic = FunctionWork.inverse(p("x^2-4x+7"), "f")
        assertEquals("f⁻¹(x) = 2 + √(x − 3)", quadratic.answer)
        assertTrue(quadratic.warnings.isNotEmpty())
        refuses { FunctionWork.inverse(p("5"), "f") }
        refuses { FunctionWork.inverse(p("x^3+x^2"), "f") }
        refuses { FunctionWork.inverse(p("(2x+2)/(x+1)"), "f") }
        // the working ends with y on the left and x alone
        val steps = FunctionWork.inverse(p("3x+2"), "f").steps.map { it.text }
        assertTrue("y − 2 = 3x" in steps)
        assertTrue("(y − 2) / 3 = x" in steps)
    }

    @Test
    fun solvesByIsolatingX() {
        assertEquals("x = 3", solve("3x+2=11"))
        assertEquals("x = −3  or  x = 3", solve("x^2=9"))
        assertEquals("x = 8", solve("sqrt(x+1)=3"))
        assertEquals("No real solution", solve("sqrt(x)=-2"))
        assertEquals("x = 4", solve("2(x+1)=10"))
        assertTrue(solve("e^(2x)=5").startsWith("x = 0.80471895"))
        assertTrue(solve("ln(x)=2").startsWith("x = 7.389056"))
        val steps = FunctionWork.solve(p("3x+2"), p("11")).steps.map { it.text }
        assertTrue("3x = 9" in steps)
        assertTrue("x = 3" in steps)
    }

    @Test
    fun solvesPolynomials() {
        assertEquals("x = 2  or  x = 3", solve("x^2-5x+6=0"))
        assertEquals("x = 2  or  x = 3", solve("x^2+6=5x"))
        assertEquals("x = 1  or  x = 2  or  x = 3", solve("x^3-6x^2+11x-6=0"))
        assertEquals("x = −2  or  x = 0  or  x = 2", solve("x^3=4x"))
        val quartic = solve("x^4-5x^2+4=0")
        assertEquals("x = −2  or  x = −1  or  x = 1  or  x = 2", quartic)
        assertEquals("x = 2", solve("x^2-4x+4=0").substringBefore("  ("))
        assertEquals("No real solution", solve("x^2+1=0"))
        refuses { solve("x+1=x+2") }
    }

    @Test
    fun solvesNumericallyWhenNeeded() {
        val answer = solve("cos(x)=x")
        assertTrue(answer, answer.startsWith("x = 0.739085"))
        refuses { solve("2=3") }
    }

    @Test
    fun quadraticFormula() {
        assertEquals("x = 1  or  x = 2", FunctionWork.quadratic(1.0, -3.0, 2.0).answer)
        assertEquals("x = −2  or  x = 1/2", FunctionWork.quadratic(2.0, 3.0, -2.0).answer)
        assertEquals("x = −1  (repeated)", FunctionWork.quadratic(1.0, 2.0, 1.0).answer)
        val surd = FunctionWork.quadratic(1.0, -2.0, -1.0).answer.orEmpty()
        assertTrue(surd, surd.startsWith("x = 1 ± √2"))
        assertTrue(surd, surd.contains("−0.41421356") && surd.contains("2.41421356"))
        val complex = FunctionWork.quadratic(1.0, 2.0, 5.0).answer.orEmpty()
        assertTrue(complex, complex.startsWith("x = −1 ± 2i"))
        val half = FunctionWork.quadratic(2.0, 2.0, 1.0).answer.orEmpty()
        assertTrue(half, half.startsWith("x = (−1 ± i) / 2"))
        val reduced = FunctionWork.quadratic(2.0, -4.0, -3.0).answer.orEmpty()
        assertTrue(reduced, reduced.startsWith("x = (2 ± √10) / 2"))
        val decimals = FunctionWork.quadratic(0.5, -1.5, 0.25).answer.orEmpty()
        assertTrue(decimals, decimals.startsWith("x ≈"))
        refuses { FunctionWork.quadratic(0.0, 1.0, 1.0) }
        val steps = FunctionWork.quadratic(1.0, -3.0, 2.0).steps.map { it.text }
        assertTrue(steps.any { it.startsWith("Δ = b² − 4ac") })
        assertTrue(steps.any { it == "x = (−b ± √Δ) / 2a" })
    }

    @Test
    fun parabolaFacts() {
        val w = FunctionWork.parabola(1.0, -4.0, 3.0)
        val text = w.steps.map { it.text }
        assertTrue(text.any { it.contains("Vertex") && it.contains("(2, −1)") })
        assertTrue(text.any { it.contains("Factorised: y = (x − 1)(x − 3)") || it.contains("Factorised: y = (x − 3)(x − 1)") })
        assertTrue(text.any { it.startsWith("Completed square: y = (x − 2)² − 1") })
        assertTrue(text.any { it.startsWith("No x-intercepts") }.not())
        val none = FunctionWork.parabola(1.0, 0.0, 1.0).steps.map { it.text }
        assertTrue(none.any { it.startsWith("No x-intercepts") })
        val down = FunctionWork.parabola(-2.0, 4.0, 1.0).steps.map { it.text }
        assertTrue(down.any { it.contains("maximum") })
    }
}
