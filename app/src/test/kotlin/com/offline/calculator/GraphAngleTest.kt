package com.offline.calculator

import com.offline.calculator.engine.AngleMode
import com.offline.calculator.graph.GraphBook
import org.junit.Assert.assertEquals
import org.junit.Test

class GraphAngleTest {
    @Test fun newTabsStartInTheChosenAngleUnit() {
        assertEquals(AngleMode.DEG, GraphBook().tab.angle)
        assertEquals(AngleMode.DEG, GraphBook().add().tab.angle)
        assertEquals(AngleMode.RAD, GraphBook().add(AngleMode.RAD).tab.angle)
        assertEquals(AngleMode.GRA, GraphBook().add(AngleMode.GRA).tab.angle)
        // the tab that is already there keeps its own unit
        assertEquals(AngleMode.DEG, GraphBook().add(AngleMode.RAD).tabs.first().angle)
        // closing the only tab leaves a fresh one in the chosen unit
        val only = GraphBook()
        assertEquals(AngleMode.RAD, only.close(only.tab.id, AngleMode.RAD).tab.angle)
    }
}
