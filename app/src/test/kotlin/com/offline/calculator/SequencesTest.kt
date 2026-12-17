package com.offline.calculator

import com.offline.calculator.engine.CalcException
import com.offline.calculator.sequences.Arithmetic
import com.offline.calculator.sequences.GeneralSequence
import com.offline.calculator.sequences.Geometric
import com.offline.calculator.sequences.Show
import com.offline.calculator.sequences.wholeNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SequencesTest {
    @Test
    fun arithmetic() {
        assertEquals(39.0, Arithmetic.term(3.0, 4.0, 10), 1e-12)
        assertEquals(210.0, Arithmetic.sum(3.0, 4.0, 10), 1e-12)
        assertEquals(listOf(3.0, 7.0, 11.0), Arithmetic.terms(3.0, 4.0, 3))
        assertEquals(10L, Arithmetic.positionOf(3.0, 4.0, 39.0))
        assertNull(Arithmetic.positionOf(3.0, 4.0, 40.0))
        assertNull(Arithmetic.positionOf(3.0, 4.0, -1.0))
        val (a, d) = Arithmetic.fromTwoTerms(2, 7.0, 5, 19.0)!!
        assertEquals(3.0, a, 1e-12)
        assertEquals(4.0, d, 1e-12)
        assertNull(Arithmetic.fromTwoTerms(2, 7.0, 2, 7.0))
        // The sum agrees with adding the terms one by one.
        assertEquals(Arithmetic.terms(1.5, -0.25, 40).sum(), Arithmetic.sum(1.5, -0.25, 40), 1e-9)
    }

    @Test
    fun geometric() {
        assertEquals(162.0, Geometric.term(2.0, 3.0, 5), 1e-9)
        assertEquals(242.0, Geometric.sum(2.0, 3.0, 5), 1e-9)
        assertEquals(10.0, Geometric.sum(2.0, 1.0, 5), 1e-12)
        assertEquals(2.0, Geometric.infiniteSum(1.0, 0.5)!!, 1e-12)
        assertNull(Geometric.infiniteSum(1.0, 1.5))
        assertNull(Geometric.infiniteSum(1.0, -1.0))
        assertEquals(5L, Geometric.positionOf(2.0, 3.0, 162.0))
        assertNull(Geometric.positionOf(2.0, 3.0, 100.0))
        assertEquals(Geometric.terms(2.0, 0.5, 30).sum(), Geometric.sum(2.0, 0.5, 30), 1e-9)
        // The 2nd term is 6 and the 4th is 54: a ratio of 3 (first term 2) or −3 (first term −2).
        val fits = Geometric.fromTwoTerms(2, 6.0, 4, 54.0)
        assertEquals(2, fits.size)
        assertTrue(fits.any { (a, r) -> Math.abs(a - 2) < 1e-9 && Math.abs(r - 3) < 1e-9 })
        assertTrue(fits.any { (a, r) -> Math.abs(a + 2) < 1e-9 && Math.abs(r + 3) < 1e-9 })
        // Odd gap: one answer. The 1st term is 2 and the 4th is −16, so the ratio is −2.
        val odd = Geometric.fromTwoTerms(1, 2.0, 4, -16.0)
        assertEquals(1, odd.size)
        assertEquals(-2.0, odd[0].second, 1e-9)
        // Backwards: the 4th term is 54 and the 2nd is 6, still a ratio of ±3.
        assertEquals(2, Geometric.fromTwoTerms(4, 54.0, 2, 6.0).size)
        assertTrue(Geometric.fromTwoTerms(1, 4.0, 3, -9.0).isEmpty())
    }

    @Test
    fun showingValues() {
        assertEquals("3/8 (0.375)", Show.value(0.375))
        assertEquals("2", Show.value(2.0))
        assertEquals("−1/3 (-0.3333333333)", Show.value(-1.0 / 3))
        assertEquals("undefined", Show.value(Double.NaN))
    }

    @Test
    fun byFormula() {
        val run = GeneralSequence.byFormula("n^2+1", 1, 5)
        assertEquals(listOf(2.0, 5.0, 10.0, 17.0, 26.0), run.shown)
        assertEquals(60.0, run.sum, 1e-12)
        assertEquals(26.0, run.last, 1e-12)
        assertFalse(run.settles)
        val geometric = GeneralSequence.byFormula("1/2^n", 1, 40)
        assertEquals(1.0, geometric.sum, 1e-9)
        assertTrue(geometric.settles)
        assertEquals(40, geometric.count)
        assertEquals(GeneralSequence.byFormula("2*n", 3, 5).shown, listOf(6.0, 8.0, 10.0))
        assertFalse(GeneralSequence.byFormula("n", 1, 100).settles)
        // Harmonic terms shrink, but the sums keep growing; alternating terms never die away.
        assertFalse(GeneralSequence.byFormula("1/n", 1, 100).settles)
        assertFalse(GeneralSequence.byFormula("(-1)^n", 1, 100).settles)
        assertTrue(GeneralSequence.byFormula("1/n^2", 1, 100000).sumBeforeLastQuarter > 1.6)
    }

    @Test
    fun byRecurrence() {
        val run = GeneralSequence.byRecurrence("2*a+1", 1.0, 5)
        assertEquals(listOf(1.0, 3.0, 7.0, 15.0, 31.0), run.shown)
        assertEquals(57.0, run.sum, 1e-12)
        // Fibonacci needs two terms back, but a rule with n works: aₙ = aₙ₋₁ + n gives the triangular numbers.
        assertEquals(listOf(1.0, 3.0, 6.0, 10.0, 15.0), GeneralSequence.byRecurrence("a+n", 1.0, 5).shown)
        assertEquals(40, GeneralSequence.byRecurrence("a", 2.0, 1000).shown.size)
    }

    @Test
    fun badInputs() {
        try { GeneralSequence.byFormula("1/(n-3)", 1, 5); fail() } catch (e: CalcException) { assertTrue(e.message!!.contains("n = 3")) }
        try { GeneralSequence.byFormula("n", 5, 1); fail() } catch (e: CalcException) { }
        try { GeneralSequence.byFormula("n", 1, 1_000_000); fail() } catch (e: CalcException) { }
        try { GeneralSequence.byFormula("q+", 1, 3); fail() } catch (e: CalcException) { }
        assertEquals(7L, wholeNumber(7.0))
        assertNull(wholeNumber(7.5))
        assertNull(wholeNumber(0.0))
        assertNull(wholeNumber(Double.NaN))
        assertEquals(0L, wholeNumber(0.0, min = 0))
    }
}
