package com.offline.calculator

import com.offline.calculator.calc.Line
import com.offline.calculator.calc.Notebook
import com.offline.calculator.engine.CalcException
import com.offline.calculator.graph.GraphBook
import com.offline.calculator.graph.GraphCodec
import com.offline.calculator.graph.GraphTab
import com.offline.calculator.graph.LineStyle
import com.offline.calculator.graph.Relation
import com.offline.calculator.graph.RelationText
import com.offline.calculator.graph.lineName
import com.offline.calculator.graph.withoutLegacyRelations
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.stats.Statistics
import com.offline.calculator.stats.StatsPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GraphLineTest {
    private val names = listOf("y", "y1")

    @Test
    fun noSymbolMeansPlainFunction() {
        assertEquals(null to "x*x", RelationText.split("x*x", names))
    }

    @Test
    fun relationCanLeadOrFollowTheName() {
        assertEquals(Relation.AT_LEAST to "x", RelationText.split("≥x", names))
        assertEquals(Relation.GREATER to "x*x", RelationText.split("y > x*x", names))
        assertEquals(Relation.EQUAL to "2x", RelationText.split("y1=2x", names))
        assertEquals(Relation.AT_MOST to "x", RelationText.split("y<=x", names))
        assertEquals(Relation.EQUAL to "x", RelationText.split("y1(x)=x", names))
    }

    @Test
    fun ownNameAndOtherLetters() {
        assertEquals(Relation.LESS to "x", RelationText.split("f<x", listOf("y", "f")))
        try {
            RelationText.split("q<x", names)
            fail()
        } catch (e: CalcException) {
            assertTrue(e.message!!.contains("before <"))
        }
    }

    @Test
    fun onlyOneSymbol() {
        try {
            RelationText.split("y<x<2", names)
            fail()
        } catch (e: CalcException) {
            assertTrue(e.message!!.contains("only one"))
        }
    }

    @Test
    fun namesAndColours() {
        val style = LineStyle("slope", 0xFF336699.toInt())
        assertEquals(style, LineStyle.of(style.encode()))
        assertEquals("", LineStyle().encode())
        assertEquals("y3", lineName(LineStyle(), 2, false))
        assertEquals("r1", lineName(LineStyle(), 0, true))
        assertEquals("slope", lineName(style, 0, false))
        assertEquals("abcdefghij", LineStyle.cleanName("  abcdefghijklmno "))
    }

    @Test
    fun oldRelationTagsStillRead() {
        assertEquals(Relation.GREATER, LineStyle.of("GREATER").legacy)
        assertEquals(Relation.EQUAL, LineStyle.of("").legacy)
        val old = Notebook(listOf(Line(Editor(MathCodec.fromText("x")), tag = "AT_LEAST"), Line()))
        val moved = withoutLegacyRelations(old)
        assertEquals("≥x", com.offline.calculator.mathedit.Linearizer.code(moved.lines[0].editor.nodes))
        assertEquals(Relation.EQUAL, LineStyle.of(moved.lines[0].tag).legacy)
    }

    @Test
    fun styleSurvivesSaving() {
        val style = LineStyle("g", 0xFFAA0000.toInt())
        val tab = GraphTab(1, "Graph 1", functions = Notebook(listOf(Line(Editor(MathCodec.fromText("x")), tag = style.encode()))), configured = true)
        val back = GraphCodec.decode(GraphCodec.encode(GraphBook(listOf(tab))))!!
        assertEquals(style, LineStyle.of(back.tab.functions.lines[0].tag))
    }

    @Test
    fun histogramRanges() {
        val data = listOf(1.0, 2.0, 2.0, 3.0, 4.0, 5.0, 9.0)
        val whole = Statistics.histogramOf(data, 0.0, 10.0, 5.0)
        assertEquals(listOf(5, 2), whole.groups.map { it.count })
        assertEquals(listOf(5.0, 9.0), whole.groups[1].values)
        val clipped = Statistics.histogramOf(data, 2.0, 5.0, 1.0)
        assertEquals(listOf(2, 1, 2), clipped.groups.map { it.count })
        assertEquals(2, clipped.outside)
        assertEquals(listOf(4.0, 5.0), clipped.groups[2].values)
        val auto = Statistics.histogramOf(data)
        assertEquals(data.size, auto.groups.sumOf { it.count })
        assertEquals(1, Statistics.histogramOf(listOf(3.0, 3.0)).groups.size)
        assertEquals(10.0, Statistics.histogramOf(data, 0.0, 10.0, 3.0).groups.last().to, 0.0)
        for (bad in listOf(Triple(5.0, 1.0, null), Triple(0.0, 10.0, 0.0), Triple(0.0, 1e6, 1.0))) {
            try {
                Statistics.histogramOf(data, bad.first, bad.second, bad.third)
                fail()
            } catch (_: CalcException) {
            }
        }
    }

    @Test
    fun statsPrefsRoundTrip() {
        val prefs = mapOf("hist.from" to "", "prob.NORMAL" to "-1|1|0|1", "box.step" to "2.5")
        assertEquals(prefs, StatsPrefs.decode(StatsPrefs.encode(prefs)))
        assertNull(StatsPrefs.decode("").get("anything"))
    }

    @Test
    fun equationsInXAndY() {
        val circle = RelationText.parts("x*x+y*y=10")!!
        assertEquals(Relation.EQUAL, circle.relation)
        assertEquals("x*x+y*y", circle.left)
        assertEquals("10", circle.right)
        assertTrue(RelationText.usesY(circle.left))
        assertTrue(!RelationText.isPlainLeft(circle.left, names))
        assertTrue(RelationText.isPlainLeft("y", names))
        assertTrue(RelationText.isPlainLeft("", names))
        assertTrue(RelationText.usesY("y>x"))
        assertTrue(!RelationText.usesY("sqrt(x)+cosy"))
        assertEquals(null, RelationText.parts("x*x"))
    }
}
