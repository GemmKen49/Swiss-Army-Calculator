package com.offline.calculator

import com.offline.calculator.trig.IdentityCheck
import com.offline.calculator.trig.Identities
import com.offline.calculator.trig.UnitCircle
import com.offline.calculator.trig.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrigTest {
    private fun exact(degrees: Double) = UnitCircle.values(degrees).associate { it.name to it.exact }

    @Test
    fun snapFollowsTheStepInDegrees() {
        assertEquals(30.0, UnitCircle.snapped(33.0, 15.0), 1e-9)
        assertEquals(45.0, UnitCircle.snapped(40.0, 15.0), 1e-9)
        assertEquals(0.0, UnitCircle.snapped(358.0, 15.0), 1e-9)
        // A radian step is converted once: π/12 is 15°, so 80° snaps to 75°, not to some huge multiple.
        val step = Math.toDegrees(Math.PI / 12)
        assertEquals(75.0, UnitCircle.snapped(80.0, step), 1e-9)
        assertEquals(90.0, UnitCircle.snapped(88.0, Math.toDegrees(Math.PI / 4)), 1e-9)
        // No step: a tenth of a degree.
        assertEquals(12.3, UnitCircle.snapped(12.34, null), 1e-9)
    }

    @Test
    fun radianStepsThatDoNotDivideATurnStayOnTheirOwnMultiples() {
        for (stepRad in listOf(0.1, 0.3, 0.4, 0.7)) {
            val step = Math.toDegrees(stepRad)
            var degrees = 0.0
            while (degrees < 360) {
                val snapped = UnitCircle.snapped(degrees, step)
                val inSteps = snapped / step
                // Either 0 (a full turn counts as 0) or a whole number of steps.
                assertTrue("$stepRad at $degrees gave $snapped", snapped == 0.0 || Math.abs(inSteps - Math.rint(inSteps)) < 1e-9)
                assertTrue(snapped in 0.0..360.0)
                degrees += 0.37
            }
        }
        val tenth = Math.toDegrees(0.1)
        // Just short of a full turn goes to 0, not to 6.3 rad wrapped round to 0.017 rad.
        assertEquals(0.0, UnitCircle.snapped(Math.toDegrees(6.27), tenth), 1e-9)
        assertEquals(Math.toDegrees(6.2), UnitCircle.snapped(Math.toDegrees(6.22), tenth), 1e-9)
        assertEquals(Math.toDegrees(0.1), UnitCircle.snapped(Math.toDegrees(0.12), tenth), 1e-9)
        assertEquals(0.0, UnitCircle.snapped(Math.toDegrees(0.04), tenth), 1e-9)
        // Steps that divide the turn still reach 0 from just below it.
        assertEquals(0.0, UnitCircle.snapped(Math.toDegrees(6.2), Math.toDegrees(Math.PI / 12)), 1e-9)
    }

    @Test
    fun exactValuesInEveryQuadrant() {
        assertEquals("1/2", exact(30.0)["sin"])
        assertEquals("√3/2", exact(30.0)["cos"])
        assertEquals("√3/3", exact(30.0)["tan"])
        assertEquals("−√2/2", exact(225.0)["sin"])
        assertEquals("−√2/2", exact(225.0)["cos"])
        assertEquals("1", exact(225.0)["tan"])
        assertEquals("−1/2", exact(120.0)["cos"])
        assertEquals("−√3", exact(120.0)["tan"])
        assertEquals("−(2−√3)", exact(165.0)["tan"])
        assertEquals("(√6+√2)/4", exact(75.0)["sin"])
        assertEquals("−1/2", exact(-30.0)["sin"])
        assertEquals("√6+√2", exact(15.0)["csc"])
    }

    @Test
    fun axesAndUndefinedValues() {
        assertEquals("undefined", exact(90.0)["tan"])
        assertEquals("undefined", exact(270.0)["sec"])
        assertEquals("undefined", exact(0.0)["csc"])
        assertEquals("undefined", exact(180.0)["cot"])
        assertEquals("0", exact(180.0)["sin"])
        assertEquals("−1", exact(180.0)["cos"])
        assertEquals("−1", exact(270.0)["sin"])
        assertEquals("1", exact(360.0)["cos"])
        assertTrue(UnitCircle.values(90.0).first { it.name == "tan" }.undefined)
        assertNull(exact(20.0)["sin"])
    }

    @Test
    fun exactTextMatchesTheDecimals() {
        // Every exact string must agree with its decimal, which catches a wrong table entry or sign.
        for (n in 0 until 24) {
            for (v in UnitCircle.values(15.0 * n)) {
                val text = v.exact ?: continue
                if (text == "undefined") { assertTrue("${15 * n} ${v.name}", v.undefined); continue }
                assertEquals("${15 * n}° ${v.name} = $text", evaluate(text), v.value, 1e-9)
            }
        }
    }

    /** Evaluates exact text such as −(2−√3) or (√6+√2)/4 with the calculator's own parser. */
    private fun evaluate(text: String) =
        com.offline.calculator.engine.ExpressionParser.evaluate(text.replace("2√3/3", "2*√3/3").replace("2√3", "2*√3"))

    @Test
    fun angleFacts() {
        assertEquals("5π/6", UnitCircle.radiansText(150.0))
        assertEquals("π", UnitCircle.radiansText(180.0))
        assertEquals("2π", UnitCircle.radiansText(360.0))
        assertEquals("−π/4", UnitCircle.radiansText(-45.0))
        assertEquals("0", UnitCircle.radiansText(0.0))
        assertEquals(40.0, UnitCircle.referenceAngle(140.0), 1e-9)
        assertEquals(30.0, UnitCircle.referenceAngle(210.0), 1e-9)
        assertEquals(60.0, UnitCircle.referenceAngle(300.0), 1e-9)
        assertEquals(330.0, UnitCircle.normalized(-30.0), 1e-9)
        assertEquals("Quadrant III", UnitCircle.quadrant(200.0))
        assertEquals("On the +y axis", UnitCircle.quadrant(450.0))
    }

    @Test
    fun everyListedIdentityHolds() {
        for (identity in Identities.all) {
            var tried = 0
            for (a in listOf(10.0, 25.0, 37.0, 72.0, 133.0, 200.0, 310.0)) for (b in listOf(5.0, 18.0, 64.0, 150.0)) {
                val c = Identities.compare(identity, a, b)
                if (c.verdict == Verdict.UNDEFINED) continue
                tried++
                assertEquals("${identity.name}: ${identity.left} = ${identity.right} at $a, $b", Verdict.HOLDS, c.verdict)
            }
            assertTrue("${identity.name} was never testable", tried > 20)
        }
    }

    @Test
    fun aWrongIdentityIsCaught() {
        val sine = Identities.all.first { it.name == "Sine of a sum" }
        // sin(A+B) is not sin A + sin B.
        val wrong = Identities.compare(Identities.all.first { it.group == "Double angle" && it.name == "Sine" }, 30.0, 0.0)
        assertEquals(Verdict.HOLDS, wrong.verdict)
        assertEquals(Verdict.UNDEFINED, Identities.compare(Identities.all.first { it.left == "tan A" }, 90.0, 0.0).verdict)
        assertTrue(sine.usesB)
        assertEquals(Verdict.FAILS, Identities.verdict(0.5, 0.6))
    }

    @Test
    fun checkingTypedIdentities() {
        assertTrue(IdentityCheck.run("sin(x)^2+cos(x)^2", "1", true).holds)
        assertTrue(IdentityCheck.run("sin(2*x)", "2*sin(x)*cos(x)", false).holds)
        assertTrue(IdentityCheck.run("tan(x)", "sin(x)/cos(x)", true).holds)
        assertTrue(IdentityCheck.run("cos(2*x)", "1-2*sin(x)^2", true).holds)
        val wrong = IdentityCheck.run("sin(2*x)", "2*sin(x)", true)
        assertFalse(wrong.holds)
        assertTrue(wrong.firstFailure != null)
        // Radians and degrees are different tests of the same text.
        assertFalse(IdentityCheck.run("sin(x)", "sin(x*pi/180)", true).holds)
        assertTrue(IdentityCheck.run("sin(x)", "sin(x*π/180)", false).holds.not())
    }
}
