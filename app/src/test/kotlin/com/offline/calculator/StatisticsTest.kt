package com.offline.calculator

import com.offline.calculator.calc.Line
import com.offline.calculator.engine.CalcException
import com.offline.calculator.graph.GraphBook
import com.offline.calculator.graph.GraphCodec
import com.offline.calculator.graph.GraphPoint
import com.offline.calculator.graph.TRANSFORM_POINTS
import com.offline.calculator.graph.TableKind
import com.offline.calculator.graph.Transform
import com.offline.calculator.graph.TransformKind
import com.offline.calculator.graph.Transforms
import com.offline.calculator.graph.Viewport
import com.offline.calculator.graph.lastCharacter
import com.offline.calculator.graph.pointTarget
import com.offline.calculator.graph.sameSpot
import com.offline.calculator.graph.pointNames
import com.offline.calculator.graph.snap
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.stats.Probability
import com.offline.calculator.stats.Statistics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StatisticsTest {
    private fun line(text: String) = Line(Editor(MathCodec.fromText(text)).toEnd())

    @Test fun summary() {
        val s = Statistics.summary(listOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0))!!
        assertEquals(5.0, s.mean, 1e-12)
        assertEquals(4.5, s.median, 0.0)
        assertEquals(listOf(4.0), s.modes)
        assertEquals(4.0, s.lowerQuartile, 0.0)
        assertEquals(6.0, s.upperQuartile, 0.0)
        assertEquals(2.0, s.populationDeviation, 1e-12)
        assertEquals(null, Statistics.summary(listOf(3.0))!!.sampleDeviation)
        assertEquals(null, Statistics.summary(emptyList()))
        assertEquals(8, Statistics.histogram(listOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0)).sumOf { it.third })
    }

    @Test fun probability() {
        assertEquals(0.682689492137, Probability.normalBetween(-1.0, 1.0, 0.0, 1.0), 1e-11)
        assertEquals(0.999999998027, Probability.normalBetween(-6.0, 6.0, 0.0, 1.0), 1e-11)
        assertEquals(2.866515719e-7, Probability.normalBetween(5.0, 40.0, 0.0, 1.0), 1e-15)
        assertEquals(1.959963984540, Probability.inverseNormal(0.975, 0.0, 1.0), 1e-9)
        assertEquals(0.3125, Probability.binomial(5.0, 0.5)[2], 1e-12)
        assertEquals(1.0, Probability.binomial(1000.0, 0.3).sum(), 1e-9)
        assertThrows(CalcException::class.java) { Probability.binomial(2.5, 0.5) }
        assertThrows(CalcException::class.java) { Probability.normalBetween(0.0, 1.0, 0.0, 0.0) }
    }

    @Test fun transforms() {
        val points = listOf(GraphPoint(1.0, 0.0), GraphPoint(3.0, 0.0))
        fun one(kind: TransformKind, a: Double = 0.0, b: Double = 0.0) =
            Transforms.points(points, listOf(Transform(TRANSFORM_POINTS, kind, a, b)))
        assertEquals(listOf(GraphPoint(-1.0, 5.0), GraphPoint(1.0, 5.0)), one(TransformKind.MOVE_TO, 0.0, 5.0))
        assertEquals(listOf(GraphPoint(2.0, 0.0), GraphPoint(6.0, 0.0)), one(TransformKind.SIZE, 2.0))
        val turned = one(TransformKind.ROTATE, Math.PI / 2)
        assertEquals(0.0, turned[1].x, 1e-12)
        assertEquals(3.0, turned[1].y, 1e-12)
        assertEquals(emptyList<GraphPoint>(), Transforms.points(points, emptyList()))
        // One point alone: "Move to" puts that very point at the spot and leaves the other.
        val alone = Transforms.points(points, listOf(Transform(pointTarget(1), TransformKind.MOVE_TO, 7.0, 8.0)))
        assertEquals(listOf(GraphPoint(1.0, 0.0), GraphPoint(7.0, 8.0)), alone)
        // Steps for one point and for all of them are applied in the order they were added.
        val mixed = Transforms.points(
            points,
            listOf(Transform(pointTarget(0), TransformKind.MOVE_BY, 0.0, 5.0), Transform(TRANSFORM_POINTS, TransformKind.FLIP_Y)),
        )
        assertEquals(listOf(GraphPoint(-1.0, 5.0), GraphPoint(-3.0, 0.0)), mixed)
        assertEquals(emptyList<GraphPoint>(), Transforms.points(points, listOf(Transform(5, TransformKind.FLIP_Y))))
        assertEquals(points, Transforms.points(points, listOf(Transform(pointTarget(9), TransformKind.FLIP_Y))))
        assertEquals(true, GraphPoint(0.0, 0.0).sameSpot(GraphPoint(-0.0, 0.0, "A")))
        val removed = Transforms.afterRemovingPoint(
            listOf(Transform(pointTarget(0), TransformKind.FLIP_X), Transform(pointTarget(2), TransformKind.FLIP_X), Transform(1, TransformKind.FLIP_X)),
            0,
        )
        assertEquals(listOf(Transform(pointTarget(1), TransformKind.FLIP_X), Transform(1, TransformKind.FLIP_X)), removed)
        val move = Transforms.mapper(listOf(Transform(0, TransformKind.MOVE_BY, 5.0, 2.0)), GraphPoint(0.0, 0.0))
        assertEquals(Viewport(-15.0, 5.0, -12.0, 8.0), Transforms.preimage(move, Viewport()))
        val lines = listOf(line("x"), line("2x"), line("3x"))
        val flips = listOf(Transform(0, TransformKind.FLIP_X), Transform(2, TransformKind.FLIP_Y))
        // Removing the first function, adding one above, and editing one in place.
        assertEquals(listOf(Transform(1, TransformKind.FLIP_Y)), Transforms.follow(flips, lines, lines.drop(1)))
        assertEquals(listOf(1, 3), Transforms.follow(flips, lines, listOf(line("1")) + lines).map { it.target })
        assertEquals(flips, Transforms.follow(flips, lines, listOf(line("x+1"), lines[1], lines[2])))
    }

    @Test fun steps() {
        assertEquals(1.5, snap(1.62, 0.5), 0.0)
        assertEquals(0.3, snap(0.2999, 0.1), 0.0)
        assertEquals(-2.0, snap(-1.7, 1.0), 0.0)
        assertEquals(1.234, snap(1.234, null), 0.0)
    }

    @Test fun tabsAreNamedAfterWhatIsFree() {
        var book = GraphBook()
        assertEquals(listOf("Graph 1", "Graph 2"), book.add().tabs.map { it.name })
        // Closing the first tab frees "Graph 1" for the next one.
        book = book.add().close(1).add()
        assertEquals(listOf("Graph 2", "Graph 1"), book.tabs.map { it.name })
        assertEquals("Graph 3", book.add().tabs.last().name)
        assertEquals("Graph 1", GraphBook().close(1).tabs.single().name)
    }

    @Test fun pointNamesAndLabels() {
        val points = listOf(GraphPoint(0.0, 0.0), GraphPoint(1.0, 1.0, "A"), GraphPoint(2.0, 2.0), GraphPoint(3.0, 3.0, "Q"))
        // The automatic names skip the letters taken by labels.
        assertEquals(listOf("B", "A", "C", "Q"), pointNames(points))
        assertEquals("😀", lastCharacter("ab😀"))
        assertEquals("", lastCharacter(""))
    }

    @Test fun graphIsSaved() {
        val book = GraphBook().update(1) {
            it.copy(
                points = listOf(GraphPoint(1.5, -2.0, "P"), GraphPoint(0.0, 0.0)),
                transforms = listOf(Transform(TRANSFORM_POINTS, TransformKind.MOVE_BY, 1.0, 2.0)),
                tables = listOf(TableKind.POINTS, TableKind.CHECK),
                traceStep = 0.5,
                lockY = true,
            )
        }
        assertEquals(book, GraphCodec.decode(GraphCodec.encode(book)))
    }
}
