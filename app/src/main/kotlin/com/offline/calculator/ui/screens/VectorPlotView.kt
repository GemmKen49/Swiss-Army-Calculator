package com.offline.calculator.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.vectors.VectorPlot
import com.offline.calculator.vectors.Vectors
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin

/** One arrow on the plot: what it is called, its components and its colour. */
private class PlotArrow(val name: String, val parts: List<Double>, val color: Color)

private val NAMES = listOf("a", "b", "a + b", "a − b", "a × b", "a on b")

/** The vectors you can show, worked out from a and b; some only exist for certain sizes. */
private fun candidates(a: List<Double>, b: List<Double>, size: Int): List<Pair<String, List<Double>?>> = listOf(
    "a" to a,
    "b" to b,
    "a + b" to runCatching { Vectors.add(a, b) }.getOrNull(),
    "a − b" to runCatching { Vectors.subtract(a, b) }.getOrNull(),
    "a × b" to if (size == 3) runCatching { Vectors.cross(a, b) }.getOrNull() else null,
    "a on b" to runCatching { Vectors.projection(a, b).vector }.getOrNull(),
)

private val ARROW_COLORS = listOf(
    Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFF9A825), Color(0xFF8E24AA), Color(0xFF00897B),
)

/** The vectors a and b drawn as arrows from the origin, flat for two components and turnable for three. */
@Composable
internal fun VectorPlotPage(model: AppViewModel, size: Int, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val dims = if (size < 3) 2 else (model.statPref("vec.plot.dims", "3").toIntOrNull() ?: 3).coerceIn(2, 3)
    val shown = model.statPref("vec.plot.show", "a,b,a + b").split(',').toSet()
    var yaw by remember { mutableFloatStateOf(-0.6f) }
    var pitch by remember { mutableFloatStateOf(0.5f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // The vectors are the same ones as on the Operations page.
        var a: List<Double>? = null
        var b: List<Double>? = null
        val open = model.statPref("vec.plot.fields", "0") == "1"
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (size >= 3) {
                ChoiceRow(listOf(2, 3), dims, { "${it}D" }, { model.setStatPref("vec.plot.dims", it.toString()) }, Modifier.weight(1f))
            } else {
                Text("Flat view: drag to move, pinch to zoom", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { yaw = -0.6f; pitch = 0.5f; zoom = 1f; pan = Offset.Zero }) { Text("Reset view") }
        }
        Section(
            "Vectors a and b", isOpen = open,
            onToggle = { model.setStatPref("vec.plot.fields", if (open) "0" else "1") },
        ) {
            a = VectorRow(model, "vec.o.a", "Vector a", size, FIRST)
            b = VectorRow(model, "vec.o.b", "Vector b", size, SECOND)
        }
        // The boxes only exist while the section is open, so read the values again when it is shut.
        val av = a ?: readVector(model, "vec.o.a", size, FIRST)
        val bv = b ?: readVector(model, "vec.o.b", size, SECOND)
        if (av == null || bv == null) {
            ErrorLine("Enter a number in every box of a and b.")
            return@Column
        }
        val all = candidates(av, bv, size)
        Sideways(Modifier.fillMaxWidth()) {
            all.forEachIndexed { i, (name, parts) ->
                if (parts != null) {
                    Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = name in shown, onCheckedChange = { on ->
                            val next = NAMES.filter { n -> if (n == name) on else n in shown }
                            model.setStatPref("vec.plot.show", next.joinToString(","))
                        })
                        Text(name, color = ARROW_COLORS[i % ARROW_COLORS.size], fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        val arrows = all.mapIndexedNotNull { i, (name, parts) ->
            if (parts != null && name in shown) PlotArrow(name, VectorPlot.firstComponents(parts, dims), ARROW_COLORS[i % ARROW_COLORS.size]) else null
        }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            Canvas(
                Modifier.fillMaxSize().background(colors.surfaceContainerLowest)
                    .pointerInput(dims) {
                        detectTransformGestures { _, drag, change, _ ->
                            zoom = (zoom * change).coerceIn(0.2f, 20f)
                            if (dims == 3) {
                                // Dragging turns the view: sideways spins it, up and down tips it.
                                yaw += drag.x * 0.01f
                                pitch = (pitch + drag.y * 0.01f).coerceIn(-1.5f, 1.5f)
                            } else {
                                pan += drag
                            }
                        }
                    },
            ) {
                val reach = VectorPlot.reach(arrows.map { it.parts })
                val ink = colors.onSurface
                val faint = colors.outlineVariant
                val label = TextStyle(color = ink, fontSize = 12.sp)
                if (dims == 2) {
                    drawFlat(arrows, reach, zoom, pan, measurer, label, ink, faint)
                } else {
                    drawSpace(arrows, reach, zoom, yaw.toDouble(), pitch.toDouble(), measurer, label, ink, faint)
                }
            }
        }
        if (dims == 3) {
            Text("Drag to turn the view, pinch to zoom. The dotted lines drop each tip onto the floor.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The numbers of a vector row without drawing its boxes, or null if one is not a number. */
private fun readVector(model: AppViewModel, key: String, size: Int, defaults: List<String>): List<Double>? {
    val values = List(size) { i ->
        val text = model.statPref("$key.$i", defaults.getOrElse(i) { "0" })
        com.offline.calculator.engine.ExpressionParser.parse(text.ifBlank { "0" }).let { e ->
            runCatching { e.eval(com.offline.calculator.engine.EvalContext()) }.getOrNull()
        }
    }
    return if (values.any { it == null || !it.isFinite() }) null else values.filterNotNull()
}

private fun DrawScope.arrowHead(from: Offset, to: Offset, color: Color, width: Float) {
    drawLine(color, from, to, width)
    val angle = atan2(to.y - from.y, to.x - from.x)
    val length = 11.dp.toPx()
    val spread = 0.45f
    val head = Path().apply {
        moveTo(to.x, to.y)
        lineTo(to.x - length * cos(angle - spread), to.y - length * sin(angle - spread))
        lineTo(to.x - length * cos(angle + spread), to.y - length * sin(angle + spread))
        close()
    }
    drawPath(head, color)
}

private fun nice(v: Double): String = com.offline.calculator.engine.NumberFormat.format(v, 6)

private fun DrawScope.drawFlat(
    arrows: List<PlotArrow>,
    reach: Double,
    zoom: Float,
    pan: Offset,
    measurer: androidx.compose.ui.text.TextMeasurer,
    label: TextStyle,
    ink: Color,
    faint: Color,
) {
    val unit = (min(size.width, size.height) / 2f / (reach * 1.25).toFloat()) * zoom
    val centre = Offset(size.width / 2f, size.height / 2f) + pan
    fun at(x: Double, y: Double) = Offset(centre.x + (x * unit).toFloat(), centre.y - (y * unit).toFloat())
    val step = VectorPlot.tickStep(reach / zoom).coerceAtLeast(1e-9)
    // Grid lines across the part of the plane that is on screen.
    val left = (-centre.x / unit).toDouble()
    val right = ((size.width - centre.x) / unit).toDouble()
    val bottom = (-(size.height - centre.y) / unit).toDouble()
    val top = (centre.y / unit).toDouble()
    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
    var k = ceil(left / step).toInt()
    while (k * step <= right && k < 4000) {
        val x = k * step
        drawLine(faint, at(x, bottom), at(x, top), if (k == 0) 2.dp.toPx() else 0.7.dp.toPx(), pathEffect = if (k == 0) null else dash)
        if (k != 0) drawText(measurer.measure(nice(x), label), topLeft = at(x, 0.0) + Offset(2.dp.toPx(), 2.dp.toPx()))
        k++
    }
    k = ceil(bottom / step).toInt()
    while (k * step <= top && k < 4000) {
        val y = k * step
        drawLine(faint, at(left, y), at(right, y), if (k == 0) 2.dp.toPx() else 0.7.dp.toPx(), pathEffect = if (k == 0) null else dash)
        if (k != 0) drawText(measurer.measure(nice(y), label), topLeft = at(0.0, y) + Offset(4.dp.toPx(), -16.dp.toPx()))
        k++
    }
    drawText(measurer.measure("x", label.copy(fontWeight = FontWeight.Bold)), topLeft = Offset(size.width - 14.dp.toPx(), centre.y + 4.dp.toPx()))
    drawText(measurer.measure("y", label.copy(fontWeight = FontWeight.Bold)), topLeft = Offset(centre.x + 6.dp.toPx(), 2.dp.toPx()))
    arrows.forEach { arrow ->
        val tip = at(arrow.parts[0], arrow.parts[1])
        arrowHead(centre, tip, arrow.color, 3.dp.toPx())
        val text = "${arrow.name} (${nice(arrow.parts[0])}, ${nice(arrow.parts[1])})"
        drawText(measurer.measure(text, label.copy(color = arrow.color, fontWeight = FontWeight.Bold)), topLeft = tip + Offset(6.dp.toPx(), -18.dp.toPx()))
    }
}

private fun DrawScope.drawSpace(
    arrows: List<PlotArrow>,
    reach: Double,
    zoom: Float,
    yaw: Double,
    pitch: Double,
    measurer: androidx.compose.ui.text.TextMeasurer,
    label: TextStyle,
    ink: Color,
    faint: Color,
) {
    val unit = (min(size.width, size.height) / 2f / (reach * 1.9).toFloat()) * zoom
    val centre = Offset(size.width / 2f, size.height / 2f)
    fun seen(x: Double, y: Double, z: Double) = VectorPlot.rotate(x, y, z, yaw, pitch)
    fun at(x: Double, y: Double, z: Double): Offset {
        val s = seen(x, y, z)
        return Offset(centre.x + (s.right * unit).toFloat(), centre.y - (s.up * unit).toFloat())
    }
    val step = VectorPlot.tickStep(reach)
    // A grid on the floor (z = 0), so the height of each tip can be judged.
    var k = -floor(reach / step).toInt()
    while (k * step <= reach + 1e-9) {
        val v = k * step
        drawLine(faint, at(v, -reach, 0.0), at(v, reach, 0.0), 0.7.dp.toPx())
        drawLine(faint, at(-reach, v, 0.0), at(reach, v, 0.0), 0.7.dp.toPx())
        k++
    }
    val bold = label.copy(fontWeight = FontWeight.Bold)
    val axes = listOf(
        Triple("x", Color(0xFFE53935), doubleArrayOf(reach, 0.0, 0.0)),
        Triple("y", Color(0xFF43A047), doubleArrayOf(0.0, reach, 0.0)),
        Triple("z", Color(0xFF1E88E5), doubleArrayOf(0.0, 0.0, reach)),
    )
    axes.forEach { (name, color, end) ->
        drawLine(color, at(-end[0], -end[1], -end[2]), at(end[0], end[1], end[2]), 1.5.dp.toPx())
        val tip = at(end[0], end[1], end[2])
        drawText(measurer.measure("$name ${nice(reach)}", bold.copy(color = color)), topLeft = tip + Offset(4.dp.toPx(), -8.dp.toPx()))
    }
    val dotted = PathEffect.dashPathEffect(floatArrayOf(4f, 6f))
    // Far arrows first, so near ones are drawn over them.
    arrows.sortedBy { seen(it.parts[0], it.parts[1], it.parts[2]).toward }.forEach { arrow ->
        val (x, y, z) = arrow.parts
        val tip = at(x, y, z)
        drawLine(arrow.color.copy(alpha = 0.6f), tip, at(x, y, 0.0), 1.dp.toPx(), pathEffect = dotted)
        arrowHead(at(0.0, 0.0, 0.0), tip, arrow.color, 3.dp.toPx())
        val text = "${arrow.name} (${nice(x)}, ${nice(y)}, ${nice(z)})"
        drawText(measurer.measure(text, bold.copy(color = arrow.color)), topLeft = tip + Offset(6.dp.toPx(), -18.dp.toPx()))
    }
}
