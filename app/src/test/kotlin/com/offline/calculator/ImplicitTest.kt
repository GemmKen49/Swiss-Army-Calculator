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

    private fun assertOnTheLines(xMin: Double, xMax: Double, yMin: Double, yMax: Double, n: Int) {
        // y² = x² used to wobble within a cell or two of the middle, where F bends sharply.
        val grid = ImplicitGrid.sample({ x, y -> y * y - x * x }, xMin, xMax, yMin, yMax, n, n)
        val pieces = grid.pieces()
        val off = pieces.filter { abs(abs(it.x1) - abs(it.y1)) > 0.01 || abs(abs(it.x2) - abs(it.y2)) > 0.01 }
        assertTrue("off: ${off.map { listOf(it.x1, it.y1, it.x2, it.y2) }.take(5)}", off.isEmpty())
        val near = pieces.count { abs(it.x1) < 0.5 && abs(it.y1) < 0.5 }
        assertTrue("near=$near", near >= 4)
    }

    @Test
    fun crossingAtTheOriginIsTwoCleanLines() {
        assertOnTheLines(-10.0, 10.0, -16.0, 16.0, 100)
        // Moved off centre, as when the view has been panned.
        assertOnTheLines(-6.0, 7.5, -11.0, 10.5, 90)
        assertOnTheLines(-0.35, 0.65, -0.5, 0.5, 60)
    }

    @Test
    fun parallelCurvesInOneCellStaySeparate() {
        // x² = 0.0001 is two lines 0.02 apart; in a cell 0.2 wide they must not be joined into an X.
        val grid = ImplicitGrid.sample({ x, _ -> x * x - 0.0001 }, -1.0, 1.0, -1.0, 1.0, 10, 10)
        assertTrue(grid.pieces().all { abs(abs((it.x1 + it.x2) / 2) - 0.01) < 0.0021 })
    }
}
