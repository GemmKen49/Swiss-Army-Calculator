package com.offline.calculator

import com.offline.calculator.calc.Algebra
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.sin

class AlgebraTest {
    private fun show(count: Int, fractions: Boolean = false, f: (DoubleArray) -> Double): String? {
        val letters = "abcd".take(count).toList()
        return Algebra.fit(count, f)?.let { Algebra.text(letters, it, fractions) }
    }

    @Test fun sumsOfTermsAreRewrittenTidily() {
        assertEquals("2a", show(1) { it[0] * 2 })
        assertEquals("a+2", show(1) { it[0] + 1 + 1 })
        assertEquals("a²-2a+1", show(1) { (it[0] - 1) * (it[0] - 1) })
        assertEquals("a³", show(1) { it[0] * it[0] * it[0] })
        assertEquals("a²+ab+b²", show(2) { it[0] * it[0] + it[0] * it[1] + it[1] * it[1] })
        assertEquals("2ab-c", show(3) { 2 * it[0] * it[1] - it[2] })
        assertEquals("a+b+c+d", show(4) { it[0] + it[1] + it[2] + it[3] })
        assertEquals("0", show(1) { it[0] - it[0] })
        assertEquals(5.0, Algebra.constantOf(Algebra.fit(1) { 5.0 }!!)!!, 0.0)
        assertNull(Algebra.constantOf(Algebra.fit(1) { it[0] }!!))
    }

    @Test fun fractionsFollowTheRequestedStyle() {
        assertEquals("0.5a", show(1, fractions = false) { it[0] / 2 })
        assertEquals("a/2", show(1, fractions = true) { it[0] / 2 })
        assertEquals("a/3", show(1, fractions = false) { it[0] / 3 })
        assertEquals("2a/3+1/4", show(1, fractions = false) { it[0] * 2 / 3 + 0.25 }?.replace("0.25", "1/4"))
        assertEquals("-a/3", show(1) { -it[0] / 3 })
    }

    @Test fun thingsThatAreNotSumsOfTermsAreLeftAlone() {
        assertNull(show(1) { sin(it[0]) })
        // a curve that is almost a straight line near zero, like sin in degrees, must not be passed off as one
        assertNull(show(1) { sin(Math.toRadians(it[0])) })
        assertNull(show(1) { 1 / it[0] })
        assertNull(show(1) { Math.sqrt(it[0]) })
        assertNull(show(1) { Math.exp(it[0]) })
        assertNull(show(1) { Math.abs(it[0]) })
        assertNull(show(1) { it[0] * Math.PI })
        assertNotNull(show(1) { it[0] * 3.14 })
        // five letters are too many to fit quickly
        assertNull(Algebra.fit(5) { it.sum() })
    }

    @Test fun lettersAreListedAlphabetically() {
        assertEquals(listOf('a', 'A', 'b', 'c', 'Z'), listOf('c', 'Z', 'A', 'b', 'a').sortedWith(Algebra.letterOrder))
    }
}
