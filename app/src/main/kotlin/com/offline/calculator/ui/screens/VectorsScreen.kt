package com.offline.calculator.ui.screens

import com.offline.calculator.ui.common.ToolTabs
import com.offline.calculator.ui.common.TabbedTool
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.sequences.Show
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Dropdown
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.phoneKeyboardOpen
import com.offline.calculator.vectors.Vectors
import kotlin.math.abs
import kotlin.math.max

private enum class VectorPage(val label: String, val usesSize: Boolean) {
    OPERATIONS("Operations", true),
    POINTS("Points", true),
    LINES("Lines", true),
    THREE("Three vectors", false),
    DIRECTION("Direction", false),
    PLOT("Plot", true),
}

internal val FIRST = listOf("3", "4", "5", "1", "2", "3", "4", "5", "6", "7")
internal val SECOND = listOf("1", "2", "2", "3", "1", "2", "1", "2", "1", "2")
private val THIRD = listOf("2", "0", "1", "1", "1", "1", "1", "1", "1", "1")

private fun vec(v: List<Double>) = Vectors.format(v)

private fun yesNo(b: Boolean) = if (b) "yes" else "no"

private fun degreesAndRadians(degrees: Double) = "${Show.short(degrees)}°  (${Show.short(Math.toRadians(degrees))} rad)"

/** A result that may be refused, such as an angle with the zero vector: shows the answer or why not. */
@Composable
private fun Worked(label: String, block: () -> String) {
    val r = attempt(block)
    ResultLine(label, r.value ?: (r.error ?: ""))
}

/** Vectors in browser-style tabs. A new tab asks for a name and the number of components first. */
@Composable
fun VectorsScreen(model: AppViewModel) {
    val tabs = remember(model) { ToolTabs(model, "vec", "Vectors", listOf("vec.")) }
    TabbedTool(
        tabs, "vectors tab",
        extra = {
            val size = (model.statPref("vec.size", "3").toIntOrNull() ?: 3).coerceIn(2, Vectors.MAX_DIMENSION)
            Text("Components in each vector", style = MaterialTheme.typography.labelLarge)
            ChoiceRow((2..Vectors.MAX_DIMENSION).toList(), size, { "$it" }, { model.setStatPref("vec.size", it.toString()) })
        },
    ) { VectorsBody(model) }
}

/** Vectors of 2 to 10 components, points and lines, three vectors, and length and direction. */
@Composable
private fun VectorsBody(model: AppViewModel) {
    val page = VectorPage.entries.firstOrNull { it.name == model.statPref("vec.page") } ?: VectorPage.OPERATIONS
    val size = (model.statPref("vec.size", "3").toIntOrNull() ?: 3).coerceIn(2, Vectors.MAX_DIMENSION)
    UnfocusWhen(!phoneKeyboardOpen())
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChoiceRow(VectorPage.entries, page, { it.label }, { model.setStatPref("vec.page", it.name) }, Modifier.weight(1f))
            if (page.usesSize) {
                Dropdown((2..Vectors.MAX_DIMENSION).toList(), size, { "${it}D" }, Modifier.width(84.dp)) {
                    model.setStatPref("vec.size", it.toString())
                }
            }
        }
        if (page == VectorPage.PLOT) {
            // The plot is dragged and pinched, so it cannot sit inside a scrolling column.
            VectorPlotPage(model, size, Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp))
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (page) {
                    VectorPage.OPERATIONS -> OperationsPage(model, size)
                    VectorPage.POINTS -> PointsPage(model, size)
                    VectorPage.LINES -> LinesPage(model, size)
                    VectorPage.THREE -> ThreePage(model)
                    VectorPage.DIRECTION -> DirectionPage(model)
                    VectorPage.PLOT -> Unit
                }
            }
        }
    }
}

@Composable
private fun OperationsPage(model: AppViewModel, n: Int) {
    val a = VectorRow(model, "vec.o.a", "Vector a", n, FIRST)
    val b = VectorRow(model, "vec.o.b", "Vector b", n, SECOND)
    val k = ValueField(model, "vec.o.k", "Scalar k", "2", Modifier.fillMaxWidth())
    if (a == null || b == null) {
        ErrorLine("Enter a number in every box.")
        return
    }
    Worked("a + b =") { vec(Vectors.add(a, b)) }
    Worked("a − b =") { vec(Vectors.subtract(a, b)) }
    if (k.value != null) Worked("k·a =") { vec(Vectors.scale(k.value, a)) }
    Worked("|a| =") { Vectors.lengthText(a) }
    Worked("|b| =") { Vectors.lengthText(b) }
    Worked("Unit vector of a =") { vec(Vectors.unit(a)) }
    Worked("a · b =") { Show.value(Vectors.dot(a, b)) }
    Worked("Angle between a and b =") { degreesAndRadians(Vectors.angleBetween(a, b)) }
    Worked("Projection of a on b =") {
        val p = Vectors.projection(a, b)
        "length ${Show.short(p.length)}, vector ${vec(p.vector)}"
    }
    ResultLine("Parallel?", yesNo(Vectors.parallel(a, b)))
    ResultLine("Perpendicular?", yesNo(Vectors.perpendicular(a, b)))
    if (n == 3) {
        Worked("a × b =") { vec(Vectors.cross(a, b)) }
        Worked("Parallelogram area |a × b| =") { Show.value(Vectors.magnitude(Vectors.cross(a, b))) }
        Worked("Triangle area =") { Show.value(Vectors.magnitude(Vectors.cross(a, b)) / 2) }
    }
    if (n == 2) {
        Worked("a × b (its z part) =") { Show.value(Vectors.crossZ(a, b)) }
        Worked("Parallelogram area =") { Show.value(abs(Vectors.crossZ(a, b))) }
        Worked("Triangle area =") { Show.value(abs(Vectors.crossZ(a, b)) / 2) }
    }
    val open = model.statPref("vec.axes", "0") == "1"
    Section(
        "Angles with the axes", isOpen = open,
        onToggle = { model.setStatPref("vec.axes", if (open) "0" else "1") },
    ) {
        Worked("a with each axis") { Vectors.directionAngles(a).joinToString(", ") { Show.short(it) + "°" } }
        Worked("b with each axis") { Vectors.directionAngles(b).joinToString(", ") { Show.short(it) + "°" } }
    }
}

@Composable
private fun PointsPage(model: AppViewModel, n: Int) {
    val p = VectorRow(model, "vec.p.p", "Point P", n, FIRST)
    val q = VectorRow(model, "vec.p.q", "Point Q", n, SECOND)
    val m = readEntry(model, "vec.p.m", "1")
    val r = readEntry(model, "vec.p.n", "2")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "vec.p.m", "Ratio m", m, Modifier.weight(1f))
        ValueBox(model, "vec.p.n", "Ratio n", r, Modifier.weight(1f))
    }
    if (p == null || q == null) {
        ErrorLine("Enter a number in every box.")
        return
    }
    Worked("Vector PQ =") { vec(Vectors.subtract(q, p)) }
    Worked("Distance PQ =") { Vectors.lengthText(Vectors.subtract(q, p)) }
    Worked("Midpoint =") { vec(Vectors.midpoint(p, q)) }
    if (m.value != null && r.value != null) {
        Worked("Point dividing PQ in the ratio m : n =") { vec(Vectors.divide(p, q, m.value, r.value)) }
        Text("A negative ratio gives a point outside the segment.", style = MaterialTheme.typography.bodySmall)
    } else {
        ErrorLine("Enter m and n for the dividing point.")
    }
}

@Composable
private fun LinesPage(model: AppViewModel, n: Int) {
    Text("The line is r = A + t·d.", style = MaterialTheme.typography.bodySmall)
    val a = VectorRow(model, "vec.l.a", "Point A on the line", n, listOf("0", "2", "1", "0", "0", "0", "0", "0", "0", "0"))
    val d = VectorRow(model, "vec.l.d", "Direction d", n, listOf("1", "1", "0", "0", "0", "0", "0", "0", "0", "0"))
    val p = VectorRow(model, "vec.l.p", "Another point P", n, FIRST)
    val t = ValueField(model, "vec.l.t", "Parameter t", "2", Modifier.fillMaxWidth())
    if (a == null || d == null || p == null) {
        ErrorLine("Enter a number in every box.")
        return
    }
    Worked("Distance from P to the line =") { Show.value(Vectors.lineDistance(a, d, p).distance) }
    Worked("Foot of the perpendicular =") { vec(Vectors.lineDistance(a, d, p).foot) }
    Worked("Found at t =") { Show.value(Vectors.lineDistance(a, d, p).t) }
    Worked("P is on the line?") {
        val r = Vectors.lineDistance(a, d, p)
        yesNo(r.distance <= 1e-9 * max(1.0, Vectors.magnitude(p)))
    }
    if (t.value != null) Worked("Point at t =") { vec(Vectors.pointOnLine(a, d, t.value)) }
}

@Composable
private fun ThreePage(model: AppViewModel) {
    Text("Three vectors with 3 components each.", style = MaterialTheme.typography.bodySmall)
    val a = VectorRow(model, "vec.t.a", "Vector a", 3, FIRST)
    val b = VectorRow(model, "vec.t.b", "Vector b", 3, SECOND)
    val c = VectorRow(model, "vec.t.c", "Vector c", 3, THIRD)
    if (a == null || b == null || c == null) {
        ErrorLine("Enter a number in every box.")
        return
    }
    Worked("a · (b × c) =") { Show.value(Vectors.triple(a, b, c)) }
    Worked("Volume of the box =") { Show.value(abs(Vectors.triple(a, b, c))) }
    Worked("Volume of the tetrahedron =") { Show.value(abs(Vectors.triple(a, b, c)) / 6) }
    Worked("In one plane (coplanar)?") {
        val scale = max(1.0, Vectors.magnitude(a) * Vectors.magnitude(b) * Vectors.magnitude(c))
        yesNo(abs(Vectors.triple(a, b, c)) <= 1e-9 * scale)
    }
    Worked("a × (b × c) =") { vec(Vectors.vectorTriple(a, b, c)) }
    Worked("(a × b) × c =") { vec(Vectors.cross(Vectors.cross(a, b), c)) }
}

@Composable
private fun DirectionPage(model: AppViewModel) {
    Text("Two components: length and direction.", style = MaterialTheme.typography.bodySmall)
    val x = readEntry(model, "vec.d.x", "3")
    val y = readEntry(model, "vec.d.y", "4")
    Text("Components to length and direction", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "vec.d.x", "x", x, Modifier.weight(1f))
        ValueBox(model, "vec.d.y", "y", y, Modifier.weight(1f))
    }
    if (x.value == null || y.value == null) {
        ErrorLine("Enter x and y.")
    } else if (x.value == 0.0 && y.value == 0.0) {
        ErrorLine("The zero vector has no direction.")
    } else {
        val polar = Vectors.toPolar(x.value, y.value)
        ResultLine("Length =", Vectors.lengthText(listOf(x.value, y.value)))
        ResultLine("Direction from the x axis =", degreesAndRadians(polar.degrees))
        ResultLine("Bearing (clockwise from north) =", Show.short(Vectors.bearing(polar.degrees)) + "°")
    }

    val radians = model.statPref("vec.d.unit", "DEG") == "RAD"
    Text("Length and direction to components", style = MaterialTheme.typography.labelLarge)
    ChoiceRow(listOf(false, true), radians, { if (it) "Radians" else "Degrees" }, { model.setStatPref("vec.d.unit", if (it) "RAD" else "DEG") })
    val r = readEntry(model, "vec.d.r", "10")
    val theta = readEntry(model, "vec.d.theta", "30")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "vec.d.r", "Length", r, Modifier.weight(1f))
        ValueBox(model, "vec.d.theta", if (radians) "Angle (rad)" else "Angle (deg)", theta, Modifier.weight(1f))
    }
    if (r.value == null || theta.value == null) {
        ErrorLine("Enter a length and an angle.")
    } else {
        val degrees = if (radians) Math.toDegrees(theta.value) else theta.value
        val (px, py) = Vectors.fromPolar(r.value, degrees)
        ResultLine("Components =", vec(listOf(px, py)))
    }
}
