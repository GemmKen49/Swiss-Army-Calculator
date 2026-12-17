package com.offline.calculator

import com.offline.calculator.engine.CalcException
import com.offline.calculator.vectors.Vectors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class VectorsTest {
    private fun assertVector(expected: List<Double>, actual: List<Double>) {
        assertEquals(expected.size, actual.size)
        expected.indices.forEach { assertEquals(expected[it], actual[it], 1e-9) }
    }

    private fun refuses(block: () -> Unit) {
        try { block(); fail("expected a CalcException") } catch (e: CalcException) { }
    }

    @Test
    fun basicOperations() {
        val a = listOf(3.0, 4.0, 5.0)
        val b = listOf(1.0, 2.0, 2.0)
        assertVector(listOf(4.0, 6.0, 7.0), Vectors.add(a, b))
        assertVector(listOf(2.0, 2.0, 3.0), Vectors.subtract(a, b))
        assertVector(listOf(6.0, 8.0, 10.0), Vectors.scale(2.0, a))
        assertEquals(21.0, Vectors.dot(a, b), 1e-9)
        assertEquals(3.0, Vectors.magnitude(b), 1e-9)
        refuses { Vectors.add(a, listOf(1.0, 2.0)) }
    }

    @Test
    fun anyNumberOfComponents() {
        val a = List(7) { 1.0 }
        assertEquals(7.0, Vectors.dot(a, a), 1e-9)
        assertEquals(Math.sqrt(7.0), Vectors.magnitude(a), 1e-9)
    }

    @Test
    fun anglesAndDirections() {
        assertEquals(90.0, Vectors.angleBetween(listOf(1.0, 0.0), listOf(0.0, 5.0)), 1e-9)
        assertEquals(180.0, Vectors.angleBetween(listOf(1.0, 0.0), listOf(-3.0, 0.0)), 1e-9)
        assertEquals(45.0, Vectors.angleBetween(listOf(1.0, 0.0), listOf(2.0, 2.0)), 1e-9)
        refuses { Vectors.angleBetween(listOf(0.0, 0.0), listOf(1.0, 1.0)) }
        val axes = Vectors.directionAngles(listOf(1.0, 1.0, 1.0))
        axes.forEach { assertEquals(54.7356103172, it, 1e-8) }
    }

    @Test
    fun crossProducts() {
        assertVector(listOf(0.0, 0.0, 1.0), Vectors.cross(listOf(1.0, 0.0, 0.0), listOf(0.0, 1.0, 0.0)))
        assertVector(listOf(-3.0, 6.0, -3.0), Vectors.cross(listOf(1.0, 2.0, 3.0), listOf(4.0, 5.0, 6.0)))
        assertEquals(-2.0, Vectors.crossZ(listOf(1.0, 2.0), listOf(3.0, 4.0)), 1e-9)
        refuses { Vectors.cross(listOf(1.0, 2.0), listOf(3.0, 4.0)) }
    }

    @Test
    fun projectionParallelAndPerpendicular() {
        val p = Vectors.projection(listOf(3.0, 4.0), listOf(1.0, 0.0))
        assertEquals(3.0, p.length, 1e-9)
        assertVector(listOf(3.0, 0.0), p.vector)
        refuses { Vectors.projection(listOf(1.0, 1.0), listOf(0.0, 0.0)) }
        assertTrue(Vectors.parallel(listOf(1.0, 2.0, 3.0), listOf(-2.0, -4.0, -6.0)))
        assertFalse(Vectors.parallel(listOf(1.0, 2.0, 3.0), listOf(2.0, 4.0, 7.0)))
        assertTrue(Vectors.perpendicular(listOf(1.0, 2.0), listOf(-2.0, 1.0)))
        assertFalse(Vectors.perpendicular(listOf(1.0, 2.0), listOf(1.0, 1.0)))
    }

    @Test
    fun threeVectors() {
        val a = listOf(1.0, 0.0, 0.0)
        val b = listOf(0.0, 2.0, 0.0)
        val c = listOf(0.0, 0.0, 3.0)
        assertEquals(6.0, Vectors.triple(a, b, c), 1e-9)
        assertEquals(0.0, Vectors.triple(a, b, listOf(1.0, 1.0, 0.0)), 1e-9)
        // a × (b × c) is the same as b(a·c) − c(a·b)
        val x = listOf(1.0, 2.0, 3.0)
        val y = listOf(4.0, 5.0, 6.0)
        val z = listOf(7.0, 8.0, 10.0)
        assertVector(Vectors.cross(x, Vectors.cross(y, z)), Vectors.vectorTriple(x, y, z))
    }

    @Test
    fun pointsAndLines() {
        val p = listOf(0.0, 0.0, 0.0)
        val q = listOf(6.0, 3.0, 6.0)
        assertEquals(9.0, Vectors.distance(p, q), 1e-9)
        assertVector(listOf(3.0, 1.5, 3.0), Vectors.midpoint(p, q))
        assertVector(listOf(2.0, 1.0, 2.0), Vectors.divide(p, q, 1.0, 2.0))
        // 3 : -1 is outside the segment, beyond Q
        assertVector(listOf(9.0, 4.5, 9.0), Vectors.divide(p, q, 3.0, -1.0))
        refuses { Vectors.divide(p, q, 1.0, -1.0) }
        val line = Vectors.lineDistance(listOf(0.0, 0.0), listOf(1.0, 0.0), listOf(3.0, 4.0))
        assertEquals(4.0, line.distance, 1e-9)
        assertEquals(3.0, line.t, 1e-9)
        assertVector(listOf(3.0, 0.0), line.foot)
        refuses { Vectors.lineDistance(listOf(0.0, 0.0), listOf(0.0, 0.0), listOf(1.0, 1.0)) }
        assertVector(listOf(2.0, 6.0), Vectors.pointOnLine(listOf(0.0, 2.0), listOf(1.0, 2.0), 2.0))
    }

    @Test
    fun polarAndBearing() {
        val polar = Vectors.toPolar(0.0, -2.0)
        assertEquals(2.0, polar.length, 1e-9)
        assertEquals(270.0, polar.degrees, 1e-9)
        val (x, y) = Vectors.fromPolar(5.0, 90.0)
        assertEquals(0.0, x, 0.0)
        assertEquals(5.0, y, 1e-9)
        assertEquals(0.0, Vectors.bearing(90.0), 1e-9)
        assertEquals(90.0, Vectors.bearing(0.0), 1e-9)
        assertEquals(270.0, Vectors.bearing(180.0), 1e-9)
    }

    @Test
    fun lengthsAsSurds() {
        assertEquals("2√5", Vectors.surd(20.0))
        assertEquals("√2", Vectors.surd(2.0))
        assertEquals("6", Vectors.surd(36.0))
        assertEquals(null, Vectors.surd(2.5))
        assertEquals("5", Vectors.lengthText(listOf(3.0, 4.0)))
        assertTrue(Vectors.lengthText(listOf(2.0, 4.0)).startsWith("2√5"))
        assertEquals("(1, 2.5, -3)", Vectors.format(listOf(1.0, 2.5, -3.0)))
    }
}
