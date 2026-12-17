package com.offline.calculator

import com.offline.calculator.engine.CalcException
import com.offline.calculator.logexp.LogExp
import com.offline.calculator.trig.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class LogExpTest {
    @Test
    fun logarithms() {
        assertEquals(3.0, LogExp.log(2.0, 8.0), 0.0)
        assertEquals(3.0, LogExp.log(10.0, 1000.0), 0.0)
        assertEquals(-2.0, LogExp.log(2.0, 0.25), 0.0)
        assertEquals(0.5, LogExp.log(4.0, 2.0), 1e-12)
        assertEquals(1.0, LogExp.log(Math.E, Math.E), 1e-12)
        assertEquals(Math.log(5.0) / Math.log(3.0), LogExp.log(3.0, 5.0), 1e-12)
        for (bad in listOf(0.0 to 4.0, 1.0 to 4.0, -2.0 to 4.0, 2.0 to 0.0, 2.0 to -1.0)) {
            try { LogExp.log(bad.first, bad.second); fail("${bad.first}, ${bad.second}") } catch (e: CalcException) { }
        }
    }

    @Test
    fun exponentialEquations() {
        assertEquals(3.0, LogExp.solveExponential(2.0, 3.0, 1.0, 0.0, 54.0).value, 1e-12)
        // 2·3^(2x+1) = 54 → 3^(2x+1) = 27 → x = 1
        val solved = LogExp.solveExponential(2.0, 3.0, 2.0, 1.0, 54.0)
        assertEquals(1.0, solved.value, 1e-12)
        assertEquals(3, solved.steps.size)
        assertEquals(1.0 / 3, LogExp.solveExponential(1.0, 2.0, 3.0, 0.0, 2.0).value, 1e-12)
        for (bad in listOf(listOf(0.0, 3.0, 1.0, 0.0, 5.0), listOf(2.0, 1.0, 1.0, 0.0, 5.0), listOf(2.0, 3.0, 0.0, 0.0, 5.0), listOf(2.0, 3.0, 1.0, 0.0, -5.0))) {
            try { LogExp.solveExponential(bad[0], bad[1], bad[2], bad[3], bad[4]); fail("$bad") } catch (e: CalcException) { }
        }
    }

    @Test
    fun logarithmicEquations() {
        assertEquals(32.0, LogExp.solveLogarithm(2.0, 1.0, 0.0, 5.0).value, 1e-9)
        assertEquals(101.0 / 3, LogExp.solveLogarithm(10.0, 3.0, -1.0, 2.0).value, 1e-9)
        try { LogExp.solveLogarithm(2.0, 0.0, 0.0, 5.0); fail() } catch (e: CalcException) { }
    }

    @Test
    fun growthAndDecay() {
        val p = LogExp.growth(100.0, null, 0.1, 5.0)
        assertEquals("P", p.name)
        assertEquals(100 * Math.exp(0.5), p.value, 1e-9)
        assertTrue(p.doublingOrHalfLife!!.startsWith("Doubling time"))
        assertEquals(100.0, LogExp.growth(null, p.value, 0.1, 5.0).value, 1e-9)
        val k = LogExp.growth(100.0, 200.0, null, 10.0)
        assertEquals("k", k.name)
        assertEquals(Math.log(2.0) / 10, k.value, 1e-12)
        assertEquals(10.0, LogExp.growth(100.0, 200.0, Math.log(2.0) / 10, null).value, 1e-9)
        assertTrue(LogExp.growth(100.0, 50.0, -0.1, null).doublingOrHalfLife!!.startsWith("Half-life"))
        assertNull(LogExp.growth(100.0, null, 0.0, 5.0).doublingOrHalfLife)
        try { LogExp.growth(1.0, 2.0, 3.0, 4.0); fail() } catch (e: CalcException) { }
        try { LogExp.growth(null, null, 3.0, 4.0); fail() } catch (e: CalcException) { }
        try { LogExp.growth(100.0, -5.0, null, 2.0); fail() } catch (e: CalcException) { }
    }

    @Test
    fun lawsHold() {
        for (b in listOf(2.0, 10.0, 0.5, 7.3)) for (x in listOf(8.0, 0.3, 123.4)) for (y in listOf(4.0, 2.5)) {
            for (law in LogExp.logLaws(b, x, y, 3.0)) {
                if (law.verdict == Verdict.UNDEFINED) continue
                assertEquals("${law.name} at b=$b x=$x y=$y", Verdict.HOLDS, law.verdict)
            }
        }
        for (law in LogExp.exponentLaws(2.0, 3.0, 5.0)) assertEquals(law.name, Verdict.HOLDS, law.verdict)
        for (law in LogExp.exponentLaws(1.7, -2.5, 0.5)) assertEquals(law.name, Verdict.HOLDS, law.verdict)
        // x must be positive for logarithms, so nothing can be said there.
        assertTrue(LogExp.logLaws(2.0, -1.0, 4.0, 3.0).all { it.verdict == Verdict.UNDEFINED || it.name == "Log of the base" || it.name == "Log of 1" })
        assertNotNull(LogExp.logLaws(2.0, 8.0, 4.0, 3.0).firstOrNull { it.name == "Product" })
    }
}
