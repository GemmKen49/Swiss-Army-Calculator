package com.offline.calculator

import com.offline.calculator.engine.CalcException
import com.offline.calculator.graph.ArrowDiagram
import com.offline.calculator.graph.MappingKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ArrowDiagramTest {
    @Test
    fun readsListsAndRanges() {
        assertEquals(listOf(-2.0, 0.0, 1.5), ArrowDiagram.parseDomain("1.5, -2; 0"))
        assertEquals(listOf(-1.0, 0.0, 1.0, 2.0), ArrowDiagram.parseDomain("-1..2"))
        assertEquals(listOf(0.0, 0.5, 1.0, 1.5, 2.0), ArrowDiagram.parseDomain("0..2 step 0.5"))
        // Mixed parts are joined and sorted, with repeats dropped.
        assertEquals(listOf(0.0, 1.0, 2.0, 7.0), ArrowDiagram.parseDomain("7, 0..2, 1"))
        // Adding 0.1 ten times is not exactly 1, but the picture should not care.
        assertEquals(1.0, ArrowDiagram.parseDomain("0..1 step 0.1").last(), 0.0)
    }

    @Test
    fun rejectsBadDomains() {
        for (bad in listOf("", "  ", "a..b", "3..1", "0..5 step 0", "0..100")) {
            try {
                ArrowDiagram.parseDomain(bad)
                fail("accepted '$bad'")
            } catch (_: CalcException) {
            }
        }
    }

    @Test
    fun drawsArrowsAndSpotsUndefinedValues() {
        val arrows = ArrowDiagram.arrows(listOf(-1.0, 0.0, 1.0)) { 1 / it }
        assertEquals(-1.0, arrows[0].to!!, 0.0)
        assertNull(arrows[1].to)
        assertEquals(1.0, arrows[2].to!!, 0.0)
    }

    @Test
    fun tellsOneToOneFromManyToOne() {
        val domain = ArrowDiagram.parseDomain("-2..2")
        assertEquals(MappingKind.ONE_TO_ONE, ArrowDiagram.kind(ArrowDiagram.arrows(domain) { 2 * it + 1 }))
        assertEquals(MappingKind.MANY_TO_ONE, ArrowDiagram.kind(ArrowDiagram.arrows(domain) { it * it }))
        // A value with no output cannot share one.
        assertEquals(MappingKind.ONE_TO_ONE, ArrowDiagram.kind(ArrowDiagram.arrows(listOf(0.0, 1.0, -1.0)) { if (it == 0.0) Double.NaN else it * it * it }))
    }

    @Test
    fun collectsTheOutputColumn() {
        val domain = listOf(-1.0, 0.0, 1.0)
        val squares = ArrowDiagram.arrows(domain) { it * it }
        val shifted = ArrowDiagram.arrows(domain) { it + 1 }
        assertEquals(listOf(0.0, 1.0, 2.0), ArrowDiagram.outputs(listOf(squares, shifted)))
        assertTrue(ArrowDiagram.outputs(emptyList()).isEmpty())
    }
}
