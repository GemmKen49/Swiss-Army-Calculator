package com.offline.calculator

import com.offline.calculator.graph.ImplicitGrid
import com.offline.calculator.graph.Relation
import com.offline.calculator.venn.VennLayout
import com.offline.calculator.venn.VennSets
import com.offline.calculator.venn.VennText
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VennTest {
    @Test
    fun parsingElements() {
        assertEquals(listOf("1", "2", "3"), VennSets.parse("1, 2, 3"))
        assertEquals(listOf("1", "2", "a"), VennSets.parse("{1; 2.0\n a, 1.0}"))
        assertEquals(listOf("x", "y", "z"), VennSets.parse("x y z"))
        assertEquals(listOf("big cat"), VennSets.parse("big cat,"))
        assertEquals(emptyList<String>(), VennSets.parse("  {}  "))
    }

    private val sets = VennSets(listOf("A", "B", "C"), listOf(listOf("1", "2", "3"), listOf("3", "4"), listOf("3", "5", "1")))

    @Test
    fun regions() {
        assertEquals(listOf("3"), sets.region(0b111))
        assertEquals(listOf("1"), sets.region(0b101))
        assertEquals(listOf("2"), sets.region(0b001))
        assertEquals(listOf("4"), sets.region(0b010))
        assertEquals(emptyList<String>(), sets.region(0b011))
        assertEquals("A only", sets.describe(0b001))
        assertEquals("A and C only", sets.describe(0b101))
        assertEquals("A, B and C only", sets.describe(0b111))
    }

    @Test
    fun resultsListUnionAndPairs() {
        val results = sets.results().toMap()
        assertEquals(listOf("1", "2", "3", "4", "5"), results["A ∪ B ∪ C"])
        assertEquals(listOf("3"), results["A ∩ B ∩ C"])
        assertEquals(listOf("1", "3"), results["A ∩ C"]!!.sorted())
        assertEquals(listOf("2"), results["A − C"])
        assertEquals(listOf("2", "5"), results["A △ C"])
    }

    @Test
    fun everyCombinationHasARegion() {
        for (count in 2..4) {
            val shapes = VennLayout.shapes(count)
            val anchors = VennLayout.anchors(shapes)
            assertEquals("regions for $count sets", (1 shl count) - 1, anchors.size)
            anchors.forEach { (mask, anchor) ->
                assertEquals(mask, VennLayout.maskAt(shapes, anchor.x, anchor.y))
                assertTrue(anchor.room > 0.0)
            }
            // Everything fits in the unit square.
            shapes.forEach { shape -> (0 until 90).forEach { val (x, y) = shape.at(it * 0.07); assertTrue(x in 0.0..1.0 && y in 0.0..1.0) } }
        }
    }

    @Test
    fun packingText() {
        assertEquals(listOf("1, 2, 3"), VennText.pack(listOf("1", "2", "3"), 12, 3))
        assertEquals(listOf("alpha,", "beta"), VennText.pack(listOf("alpha", "beta"), 8, 3))
        assertEquals(listOf("a, b,", "c, d…"), VennText.pack(listOf("a", "b", "c", "d", "e"), 5, 2))
        assertEquals(emptyList<String>(), VennText.pack(emptyList(), 10, 2))
    }

    @Test
    fun circleFromAnEquation() {
        // x² + y² = 10
        val grid = ImplicitGrid.sample({ x, y -> x * x + y * y - 10 }, -5.0, 5.0, -5.0, 5.0, 100, 100)
        val pieces = grid.pieces()
        assertTrue(pieces.size > 150)
        val radius = sqrt(10.0)
        pieces.forEach {
            assertEquals(radius, hypot(it.x1, it.y1), 0.05)
            assertEquals(radius, hypot(it.x2, it.y2), 0.05)
        }
        val inside = grid.region(Relation.LESS)
        val cells = inside.count { it }
        // The disc covers π·10 of 100 square units.
        assertEquals(Math.PI * 10 / 100 * inside.size, cells.toDouble(), inside.size * 0.03)
        assertTrue(grid.region(Relation.EQUAL).none { it })
        assertTrue(abs(grid.region(Relation.GREATER).count { it } + cells - inside.size) < 20)
    }

    @Test
    fun elementsOutsideEverySet() {
        val withOutside = VennSets(listOf("Cats", "Dogs"), listOf(listOf("1", "2"), listOf("2", "3")), listOf("9", "1", "8"))
        // 1 is in Cats, so it cannot also be outside.
        assertEquals(listOf("9", "8"), withOutside.outside)
        assertEquals(listOf("9", "8"), withOutside.region(0))
        assertEquals("Outside all the sets", withOutside.describe(0))
        assertEquals("Cats and Dogs only", withOutside.describe(3))
        val results = withOutside.results().toMap()
        assertEquals(listOf("2"), results["Cats ∩ Dogs"])
        assertEquals(listOf("9", "8"), results["Outside all sets"])
        // The union is only the sets themselves.
        assertEquals(listOf("1", "2", "3"), results["Cats ∪ Dogs"])
    }

    @Test
    fun crossingLinesAreDrawnWhole() {
        // x·y = 0 is both axes; the middle cell has four crossings.
        val grid = ImplicitGrid.sample({ x, y -> x * y }, -1.1, 1.1, -1.1, 1.1, 11, 11)
        val pieces = grid.pieces()
        assertTrue(pieces.any { abs(it.x1) < 0.01 && abs(it.x2) < 0.01 })
        assertTrue(pieces.any { abs(it.y1) < 0.01 && abs(it.y2) < 0.01 })
    }
}
