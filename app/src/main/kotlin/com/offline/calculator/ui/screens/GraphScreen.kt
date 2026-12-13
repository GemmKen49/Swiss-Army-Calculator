package com.offline.calculator.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.graph.GraphMath
import com.offline.calculator.graph.Point
import com.offline.calculator.graph.Viewport
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.ExpressionField
import com.offline.calculator.ui.common.KeyLayouts
import com.offline.calculator.ui.common.Keypad
import com.offline.calculator.ui.common.applyKey
import com.offline.calculator.ui.theme.Style
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class GraphMode(val label: String) { PLOT("Plot"), EDIT("Functions"), POINTS("Roots & crossings"), TABLE("Table") }

private class Plot(val index: Int, val text: String, val f: (Double) -> Double)

private val ViewportSaver = listSaver<Viewport, Double>(
    save = { listOf(it.xMin, it.xMax, it.yMin, it.yMax) },
    restore = { Viewport(it[0], it[1], it[2], it[3]) },
)

private fun short(value: Double) = NumberFormat.format(value, 6)

/** Turns text into a function of x. Graphs always use radians. */
private fun compile(text: String): Pair<((Double) -> Double)?, String?> {
    if (text.isBlank()) return null to null
    return try {
        val expression = ExpressionParser.parse(text)
        // Surfaces mistakes that are only found on evaluation, such as using "ans".
        try {
            expression.eval(EvalContext(AngleMode.RAD, x = 1.0))
        } catch (e: CalcException) {
            if (e.message?.contains("answer") == true) return null to "ans cannot be used in graphs"
        }
        val f: (Double) -> Double = { x ->
            try {
                expression.eval(EvalContext(AngleMode.RAD, x = x))
            } catch (_: CalcException) {
                Double.NaN
            }
        }
        f to null
    } catch (e: CalcException) {
        null to e.message
    }
}

@Composable
fun GraphScreen(model: AppViewModel, settings: Settings) {
    var mode by rememberSaveable { mutableStateOf(GraphMode.PLOT) }
    var view by rememberSaveable(stateSaver = ViewportSaver) { mutableStateOf(Viewport()) }
    val texts = model.functions.map { it.text }
    val plots = remember(texts) {
        texts.mapIndexedNotNull { i, text -> compile(text).first?.let { Plot(i, text, it) } }
    }

    Column(Modifier.fillMaxSize().padding(Style.screenPadding)) {
        ChoiceRow(GraphMode.entries, mode, { it.label }, { mode = it }, Modifier.fillMaxWidth())
        when (mode) {
            GraphMode.PLOT -> PlotView(plots, view) { view = it }
            GraphMode.EDIT -> FunctionEditor(model, settings)
            GraphMode.POINTS -> PointList(plots, view)
            GraphMode.TABLE -> ValueTable(plots)
        }
    }
}

@Composable
private fun PlotView(plots: List<Plot>, view: Viewport, onView: (Viewport) -> Unit) {
    var traceX by rememberSaveable { mutableStateOf<Double?>(null) }
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val labelStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = 10.sp)
    val latestView by androidx.compose.runtime.rememberUpdatedState(view)

    Column(Modifier.fillMaxSize()) {
        Canvas(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .pointerInput(Unit) {
                    detectTapGestures { tap ->
                        traceX = latestView.xMin + latestView.width * tap.x / size.width
                    }
                }
                .pointerInput(Unit) {
                    // Gesture events can arrive faster than frames, so changes are accumulated here.
                    var current = latestView
                    var lastSeen = latestView
                    detectTransformGestures { centroid, pan, zoom, _ ->
                        if (latestView != lastSeen) {
                            current = latestView
                            lastSeen = latestView
                        }
                        val moved = current.pan(-pan.x.toDouble() / size.width, pan.y.toDouble() / size.height)
                        val focusX = moved.xMin + moved.width * centroid.x / size.width
                        val focusY = moved.yMax - moved.height * centroid.y / size.height
                        current = moved.zoom(zoom.toDouble(), focusX, focusY)
                        onView(current)
                    }
                },
        ) {
            fun px(x: Double) = ((x - view.xMin) / view.width * size.width).toFloat()
            fun py(y: Double) = ((view.yMax - y) / view.height * size.height).toFloat()
                .coerceIn(-size.height, size.height * 2)

            // Grid and labels
            val xStep = niceStep(view.width / 6)
            var x = kotlin.math.ceil(view.xMin / xStep) * xStep
            while (x <= view.xMax) {
                drawLine(colors.outlineVariant, Offset(px(x), 0f), Offset(px(x), size.height))
                val label = measurer.measure(short(x), labelStyle)
                val top = (py(0.0) + 2).coerceIn(0f, (size.height - label.size.height).coerceAtLeast(0f))
                drawText(label, topLeft = Offset(px(x) + 2, top))
                x += xStep
            }
            val yStep = niceStep(view.height / 8)
            var y = kotlin.math.ceil(view.yMin / yStep) * yStep
            while (y <= view.yMax) {
                drawLine(colors.outlineVariant, Offset(0f, py(y)), Offset(size.width, py(y)))
                if (kotlin.math.abs(y) > yStep / 2) {
                    val label = measurer.measure(short(y), labelStyle)
                    val left = (px(0.0) + 4).coerceIn(0f, (size.width - label.size.width).coerceAtLeast(0f))
                    drawText(label, topLeft = Offset(left, py(y)))
                }
                y += yStep
            }
            drawLine(colors.onSurface, Offset(px(0.0), 0f), Offset(px(0.0), size.height), strokeWidth = 3f)
            drawLine(colors.onSurface, Offset(0f, py(0.0)), Offset(size.width, py(0.0)), strokeWidth = 3f)

            plots.forEach { plot ->
                val color = Style.graphColors[plot.index % Style.graphColors.size]
                val path = Path()
                GraphMath.segments(view, f = plot.f).forEach { segment ->
                    path.moveTo(px(segment.first().x), py(segment.first().y))
                    segment.drop(1).forEach { path.lineTo(px(it.x), py(it.y)) }
                }
                drawPath(path, color, style = Stroke(width = 2.5.dp.toPx()))
            }

            traceX?.let { at ->
                drawLine(colors.primary, Offset(px(at), 0f), Offset(px(at), size.height), strokeWidth = 2f)
                plots.forEach { plot ->
                    val value = plot.f(at)
                    if (value.isFinite()) {
                        drawCircle(Style.graphColors[plot.index % Style.graphColors.size], 5.dp.toPx(), Offset(px(at), py(value)))
                    }
                }
            }
        }
        traceX?.let { at ->
            Text("x = ${short(at)}", style = MaterialTheme.typography.labelLarge)
            plots.forEach { plot ->
                val value = plot.f(at)
                Text(
                    "y${plot.index + 1} = ${if (value.isFinite()) short(value) else "undefined"}",
                    color = Style.graphColors[plot.index % Style.graphColors.size],
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val centreX = view.xMin + view.width / 2
            val centreY = view.yMin + view.height / 2
            TextButton(onClick = { onView(view.zoom(1.5, centreX, centreY)) }) { Text("Zoom in") }
            TextButton(onClick = { onView(view.zoom(1 / 1.5, centreX, centreY)) }) { Text("Zoom out") }
            TextButton(onClick = { onView(Viewport()); traceX = null }) { Text("Reset") }
        }
        Text("Tap to trace · drag to move · pinch to zoom · radians", style = MaterialTheme.typography.labelSmall)
    }
}

/** A grid spacing of 1, 2 or 5 times a power of ten. */
private fun niceStep(raw: Double): Double {
    val magnitude = 10.0.pow(floor(log10(raw)))
    val scaled = raw / magnitude
    return magnitude * when {
        scaled < 1.5 -> 1
        scaled < 3.5 -> 2
        scaled < 7.5 -> 5
        else -> 10
    }
}

@Composable
private fun FunctionEditor(model: AppViewModel, settings: Settings) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val functions = model.functions
    val active = selected.coerceIn(0, (functions.size - 1).coerceAtLeast(0))
    fun replace(index: Int, value: TextFieldValue) {
        model.updateFunctions(model.functions.toMutableList().also { if (index < it.size) it[index] = value })
    }

    Column(Modifier.fillMaxSize()) {
        Row {
            TextButton(onClick = { model.update { it.copy(systemKeyboard = !it.systemKeyboard) } }) {
                Text(if (settings.systemKeyboard) "Keypad" else "⌨ Keyboard")
            }
            TextButton(
                enabled = functions.size < Style.graphColors.size,
                onClick = {
                    model.updateFunctions(functions + TextFieldValue(""))
                    selected = functions.size
                },
            ) { Text("+ Add function") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            functions.forEachIndexed { index, value ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).background(Style.graphColors[index % Style.graphColors.size], CircleShape))
                    Text(" y${index + 1} = ", fontSize = 18.sp)
                    ExpressionField(
                        value = value,
                        onValueChange = { replace(index, it) },
                        useSystemKeyboard = settings.systemKeyboard,
                        textStyle = TextStyle(fontSize = 22.sp),
                        textAlign = TextAlign.Start,
                        autoFocus = index == active,
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (index == active) MaterialTheme.colorScheme.surfaceContainerHigh
                                else MaterialTheme.colorScheme.surface,
                            )
                            .padding(8.dp)
                            .onFocusChanged { if (it.isFocused) selected = index },
                    )
                    TextButton(onClick = {
                        model.updateFunctions(functions.filterIndexed { i, _ -> i != index })
                        selected = 0
                    }) { Text("✕") }
                }
                compile(value.text).second?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        if (!settings.systemKeyboard && functions.isNotEmpty()) {
            Keypad(
                KeyLayouts.graph,
                settings,
                { action -> model.functions.getOrNull(active)?.let { replace(active, applyKey(it, action)) } },
                Modifier.fillMaxWidth().height(300.dp),
            )
        }
    }
}

@Composable
private fun PointList(plots: List<Plot>, view: Viewport) {
    val lines by produceState<List<String>?>(null, plots, view.xMin, view.xMax) {
        value = null
        value = withContext(Dispatchers.Default) {
            buildList {
                plots.forEach { plot ->
                    val roots = GraphMath.roots(view.xMin, view.xMax, f = plot.f)
                    add("y${plot.index + 1} = 0 at: " + if (roots.isEmpty()) "none" else roots.joinToString { short(it) })
                }
                for (i in plots.indices) {
                    for (j in i + 1 until plots.size) {
                        val points: List<Point> = GraphMath.intersections(view.xMin, view.xMax, plots[i].f, plots[j].f)
                        val name = "y${plots[i].index + 1} and y${plots[j].index + 1}"
                        add("$name cross at: " + if (points.isEmpty()) "none" else
                            points.joinToString { "(${short(it.x)}, ${short(it.y)})" })
                    }
                }
            }
        }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text("Searching x from ${short(view.xMin)} to ${short(view.xMax)}. Move or zoom the plot to change the range.",
                style = MaterialTheme.typography.labelMedium)
        }
        items(lines ?: listOf("Calculating…")) { Text(it, Modifier.padding(vertical = 8.dp)) }
    }
}

@Composable
private fun ValueTable(plots: List<Plot>) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var startText by rememberSaveable { mutableStateOf("-5") }
    var stepText by rememberSaveable { mutableStateOf("1") }
    var count by rememberSaveable { mutableDoubleStateOf(21.0) }
    val plot = plots.firstOrNull { it.index == selected } ?: plots.firstOrNull()
    if (plot == null) {
        Text("Add a function first.")
        return
    }
    val start = startText.toDoubleOrNull()
    val step = stepText.toDoubleOrNull()

    Column(Modifier.fillMaxSize()) {
        ChoiceRow(plots, plot, { "y${it.index + 1} = ${it.text}" }, { selected = it.index })
        Row {
            listOf("Start" to startText, "Step" to stepText).forEach { (label, text) ->
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (label == "Start") startText = it else stepText = it },
                    label = { Text(label) },
                    isError = text.toDoubleOrNull() == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    modifier = Modifier.weight(1f).padding(end = 8.dp).heightIn(min = 56.dp),
                )
            }
        }
        if (start == null || step == null) return@Column
        LazyColumn(Modifier.weight(1f)) {
            items((0 until count.toInt()).toList()) { i ->
                val x = start + step * i
                val y = plot.f(x)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(NumberFormat.format(x, 10), Modifier.weight(1f))
                    Text(if (y.isFinite()) NumberFormat.format(y, 10) else "undefined", Modifier.weight(1f))
                }
            }
            item { TextButton(onClick = { count += 20 }, enabled = count < 500) { Text("Show more") } }
        }
    }
}
