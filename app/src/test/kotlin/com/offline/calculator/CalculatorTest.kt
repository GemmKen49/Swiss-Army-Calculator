package com.offline.calculator

import com.offline.calculator.convert.Units
import com.offline.calculator.data.HistoryCodec
import com.offline.calculator.data.HistoryEntry
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.InputEditor
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.graph.GraphMath
import com.offline.calculator.graph.Viewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class CalculatorTest {
    private fun calc(text: String, angle: AngleMode = AngleMode.DEG) =
        NumberFormat.format(ExpressionParser.evaluate(text, EvalContext(angle = angle, ans = 7.0)))

    @Test fun basicArithmetic() {
        assertEquals("14", calc("2+3×4"))
        assertEquals("20", calc("(2+3)*4"))
        assertEquals("0.3", calc("0.1+0.2"))
        assertEquals("2.5", calc("10/4"))
        assertEquals("-4", calc("−2^2"))
        assertEquals("512", calc("2^3^2"))
        assertEquals("0.5", calc("2^−1"))
        assertEquals("2", calc("17 mod 5"))
    }

    @Test fun percentages() {
        assertEquals("220", calc("200+10%"))
        assertEquals("180", calc("200−10%"))
        assertEquals("20", calc("200×10%"))
        assertEquals("0.5", calc("50%"))
        assertEquals("200.1", calc("200+(10%)"))
    }

    @Test fun scientific() {
        assertEquals("0.5", calc("sin(30)"))
        assertEquals("0", calc("sin(π)", AngleMode.RAD))
        assertEquals("45", calc("atan(1)"))
        assertEquals("120", calc("5!"))
        assertEquals("10", calc("5nCr2"))
        assertEquals("20", calc("5 nPr 2"))
        assertEquals("3", calc("log(1000)"))
        assertEquals("1", calc("ln(e)"))
        assertEquals("6", calc("2√9"))
        assertEquals("4", calc("Sqrt(16"))
        assertEquals("6.28318530718", calc("2π"))
        assertEquals("1500", calc("1.5E3"))
        assertEquals("14", calc("2ans"))
    }

    @Test fun errors() {
        listOf("", "1÷0", "2+", "sqrt(−1)", "tan(90)", "x+1", "(1))", "2 3", "171!", "foo", "1.2.3", "sin30")
            .forEach { bad -> assertThrows(bad, CalcException::class.java) { calc(bad) } }
        assertThrows(CalcException::class.java) { calc("(".repeat(400)) }
    }

    @Test fun formatting() {
        assertEquals("1E12", NumberFormat.format(1e12))
        assertEquals("-2.5E-10", NumberFormat.format(-2.5e-10))
        assertEquals("100", NumberFormat.format(100.0))
    }

    @Test fun editing() {
        val sine = InputEditor.insert(InputEditor.Edit("2+", 2), "sin(")
        assertEquals("2+sin(", sine.text)
        assertEquals("2+", InputEditor.backspace(sine).text)
        assertEquals("5+", InputEditor.afterResult("5", "+").text)
        assertEquals("7", InputEditor.afterResult("5", "7").text)
        assertEquals("(-4)^2", InputEditor.afterResult("-4", "^2").text)
        assertEquals("2×10^", InputEditor.insert(InputEditor.Edit("2", 1), "10^").text)
        assertEquals("ac", InputEditor.backspace(InputEditor.Edit("abc", 1, 2)).text)
    }

    @Test fun rootsAndIntersections() {
        val roots = GraphMath.roots(-10.0, 10.0) { it * it - 4 }
        assertEquals(2, roots.size)
        assertEquals(-2.0, roots[0], 1e-6)
        assertEquals(2.0, roots[1], 1e-6)
        assertEquals(1, GraphMath.roots(-10.0, 10.0) { (it - 1.2345) * (it - 1.2345) }.size)
        assertTrue(GraphMath.roots(-10.0, 10.0) { 1 / (it - 0.0101) }.isEmpty())
        assertEquals(7, GraphMath.roots(-10.0, 10.0) { sin(it) }.size)
        val meet = GraphMath.intersections(-10.0, 10.0, { it }, { -it + 2 })
        assertEquals(1.0, meet.single().x, 1e-6)
        assertEquals(1.0, meet.single().y, 1e-6)
    }

    @Test fun plottingBreaksAtAsymptotes() {
        assertEquals(2, GraphMath.segments(Viewport()) { 1 / (it - 0.0101) }.size)
        assertEquals(1, GraphMath.segments(Viewport()) { 100 * it }.size)
    }

    @Test fun zooming() {
        val zoomed = Viewport().zoom(2.0, 0.0, 0.0)
        assertEquals(10.0, zoomed.width, 1e-9)
    }

    @Test fun conversions() {
        fun convert(category: String, value: Double, from: String, to: String): Double {
            val units = Units.categories.first { it.name == category }.units
            return Units.convert(value, units.first { it.symbol == from }, units.first { it.symbol == to })
        }
        assertEquals(212.0, convert("Temperature", 100.0, "°C", "°F"), 1e-9)
        assertEquals(-40.0, convert("Temperature", -40.0, "°F", "°C"), 1e-9)
        assertEquals(2.54, convert("Length", 1.0, "in", "cm"), 1e-12)
        assertEquals(PI, convert("Angle", 180.0, "°", "rad"), 1e-12)
        assertEquals(10.0, convert("Fuel economy", 10.0, "km/L", "L/100 km"), 1e-12)
        Units.categories.forEach { category ->
            category.units.forEach { unit -> assertEquals(unit.name, 3.0, unit.fromBase(unit.toBase(3.0)), 1e-9) }
        }
    }

    @Test fun historyRoundTrip() {
        val entries = listOf(HistoryEntry("1\t+\\n\n2", "3", 5L), HistoryEntry("π×2", "6.28", 6L))
        assertEquals(entries, HistoryCodec.decode(HistoryCodec.encode(entries)))
        assertEquals(1, HistoryCodec.decode("junk\n1\ta\tb").size)
        assertTrue(HistoryCodec.decode("").isEmpty())
    }
}
