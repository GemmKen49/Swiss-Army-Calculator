package com.offline.calculator

import com.offline.calculator.graph.ImplicitGrid
import com.offline.calculator.graph.ImplicitTrace
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImplicitTest {
    @Test
    fun traceFindsBothSidesOfACircle() {
        val roots = ImplicitTrace.along({ x, y -> x * x + y * y - 10 }, 1.0, -6.0, 6.0)
        assertEquals(2, roots.size)
        assertEquals(-3.0, roots[0], 1e-6)
        assertEquals(3.0, roots[1], 1e-6)
    }

    @Test
    fun traceFindsCrossingLines() {
        val roots = ImplicitTrace.along({ x, y -> y * y - x * x }, 2.0, -10.0, 10.0)
        assertEquals(listOf(-2.0, 2.0), roots.map { Math.round(it * 1e6) / 1e6 })
        assertTrue(ImplicitTrace.along({ x, _ -> x - 100 }, 2.0, -10.0, 10.0).isEmpty())
    }

    @Test
    fun crossingAtTheOriginIsTwoCleanLines() {
        // y² = x² over a view centred on the origin used to leave a small knot there.
        val grid = ImplicitGrid.sample({ x, y -> y * y - x * x }, -10.0, 10.0, -10.0, 10.0, 100, 100)
        val pieces = grid.pieces()
        // Every piece lies on y = x or y = -x, to within a grid cell.
        val off = pieces.filter { !(abs(abs(it.x1) - abs(it.y1)) < 0.25 && abs(abs(it.x2) - abs(it.y2)) < 0.25) }
        assertTrue("off: ${off.map { listOf(it.x1, it.y1, it.x2, it.y2) }}", off.isEmpty())
        assertTrue(pieces.all { abs(abs(it.x1) - abs(it.y1)) < 0.25 && abs(abs(it.x2) - abs(it.y2)) < 0.25 })
        // Nothing wanders off the two lines near the middle either.
        val near = pieces.count { abs(it.x1) < 0.5 && abs(it.y1) < 0.5 }
        assertTrue("near=$near", near in 4..24)
    }
}
