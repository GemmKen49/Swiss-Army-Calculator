package com.offline.calculator.ui.screens

import com.offline.calculator.ui.common.TabbedTool
import com.offline.calculator.ui.common.ToolTabs
import android.widget.Toast
import androidx.compose.foundation.Canvas
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.keysAway
import kotlin.math.pow
import kotlin.math.log10
import kotlin.math.hypot
import kotlin.math.floor
import kotlin.math.ceil
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.graph.GraphPoint
import com.offline.calculator.stats.Probability
import com.offline.calculator.stats.Statistics
import com.offline.calculator.stats.Summary
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.KeypadField
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.SimpleKeypad
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.SidewaysTable
import com.offline.calculator.ui.common.TableRow
import com.offline.calculator.ui.common.ToolbarHeight
import com.offline.calculator.ui.common.applyNumberKey

private enum class StatisticsPage(val label: String) { DATA("Data"), CHARTS("Charts"), PROBABILITY("Probability") }

private enum class ChartKind(val label: String) { HISTOGRAM("Histogram"), BOX("Box plot"), SCATTER("Scatter") }

private enum class Distribution(val label: String, val fields: List<Pair<String, String>>) {
    NORMAL("Normal", listOf("Lower" to "-1", "Upper" to "1", "Mean μ" to "0", "Deviation σ" to "1")),
    INVERSE("Inverse normal", listOf("Area to the left" to "0.95", "Mean μ" to "0", "Deviation σ" to "1")),
    BINOMIAL("Binomial", listOf("Trials n" to "10", "Chance p" to "0.5", "Successes k" to "5")),
}

private const val PLOT_LIMIT = 100

private fun figure(value: Double) = NumberFormat.format(value, 8)

/** Statistics in browser-style tabs, each with its own list, charts and probability boxes. */
@Composable
fun StatisticsScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val tabs = remember(model) {
        ToolTabs(model, "stat", "Statistics", listOf("stats.", "prob.", "chart.", "hist.", "box.", "scatter."), withStatistics = true)
    }
    TabbedTool(tabs, "statistics tab") { StatisticsBody(model, settings, panelHeight) }
}

/** One list of numbers with its figures and charts, and probability distributions. */
@Composable
private fun StatisticsBody(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val page = StatisticsPage.entries.firstOrNull { it.name == model.statPref("stats.page") } ?: StatisticsPage.DATA
    // The choice and the numbers typed in each distribution are kept between visits and sessions.
    val distribution = Distribution.entries.firstOrNull { it.name == model.statPref("prob.dist") } ?: Distribution.NORMAL
    val values = model.statPref("prob.${distribution.name}", distribution.fields.joinToString("|") { it.second })
    var focused by rememberSaveable(distribution) { mutableIntStateOf(0) }
    var cursor by remember(distribution, focused) { mutableStateOf(TextRange(Int.MAX_VALUE)) }
    val boxes = remember(distribution) { List(distribution.fields.size) { FocusRequester() } }
    // The keys always write into a box that is visibly focused, also after switching distribution.
    val away = keysAway(settings)
    UnfocusWhen(away)
    LaunchedEffect(page, distribution, focused, away) {
        if (page != StatisticsPage.PROBABILITY || away) return@LaunchedEffect
        withFrameNanos { }
        runCatching { boxes[focused.coerceIn(0, boxes.lastIndex)].requestFocus() }
    }

    fun text(index: Int) = values.split('|').getOrElse(index) { "" }

    fun value(index: Int): TextFieldValue {
        val text = text(index)
        val at = if (index == focused) cursor else TextRange(text.length)
        return TextFieldValue(text, TextRange(at.start.coerceAtMost(text.length), at.end.coerceAtMost(text.length)))
    }

    fun change(index: Int, next: TextFieldValue) {
        cursor = next.selection
        val texts = distribution.fields.indices.map { text(it) }.toMutableList()
        texts[index] = next.text.replace("|", "")
        model.setStatPref("prob.${distribution.name}", texts.joinToString("|"))
    }

    fun press(key: SciKey) {
        if (page == StatisticsPage.DATA) {
            if (key.primary == Cmd.Equals) model.addStatistics()
            else applyNumberKey(model.statisticsInput, key)?.let { model.statisticsInput = it }
        } else {
            if (key.primary == Cmd.Equals) focused = (focused + 1) % distribution.fields.size
            else applyNumberKey(value(focused), key)?.let { change(focused, it) }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChoiceRow(StatisticsPage.entries, page, { it.label }, { model.setStatPref("stats.page", it.name) }, Modifier.weight(1f))
        }
        val body = Modifier.weight(1f).fillMaxWidth()
        when (page) {
            StatisticsPage.DATA -> DataPage(model, settings, body)
            StatisticsPage.CHARTS -> ChartPage(model, body)
            StatisticsPage.PROBABILITY -> Column(body.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoiceRow(Distribution.entries, distribution, { it.label }, { model.setStatPref("prob.dist", it.name) })
                distribution.fields.indices.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { index ->
                            KeypadField(
                                value(index), { change(index, it) }, distribution.fields[index].first,
                                settings.systemKeyboard, Modifier.weight(1f).focusRequester(boxes[index]),
                            ) { focused = index }
                        }
                    }
                }
                val numbers = distribution.fields.indices.map { runCatching { ExpressionParser.evaluate(text(it)) }.getOrNull() }
                ProbabilityResult(distribution, numbers)
            }
        }
        // Charts have nothing to type, so they get the whole screen.
        if (page != StatisticsPage.CHARTS && !settings.systemKeyboard) {
            SimpleKeypad(model, settings, ScientificKeys.statistics, ::press, panelHeight)
        }
    }
}

@Composable
private fun DataPage(model: AppViewModel, settings: Settings, modifier: Modifier) {
    val data = model.statistics
    val context = LocalContext.current
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KeypadField(
                model.statisticsInput, { model.statisticsInput = it }, "Numbers, e.g. 4, 7, 9",
                settings.systemKeyboard, Modifier.weight(1f),
            ) {}
            Button(onClick = model::addStatistics) { Text("Add") }
        }
        model.statisticsError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        if (data.isEmpty()) return@Column
        SidewaysTable(
            listOf(TableRow("#", List(data.size) { "${it + 1}" }), TableRow("x", data.map(::figure))),
            onColumn = { index -> model.editStatistics(data.filterIndexed { i, _ -> i != index }) },
        )
        Text("Tap a value to remove it.", style = MaterialTheme.typography.labelSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val count = minOf(data.size, PLOT_LIMIT)
                val points = List(count) { GraphPoint(it + 1.0, data[it]) }
                val tab = model.book.tab
                model.updateTab(tab.id) { it.copy(points = it.points + points) }
                Toast.makeText(context, "Added $count points to ${tab.name}", Toast.LENGTH_SHORT).show()
            }) { Text("Plot on graph") }
            TextButton(onClick = { model.editStatistics(emptyList()) }) { Text("Clear list") }
        }
        val summary = remember(data) { Statistics.summary(data) }
        if (summary != null) Section("Results") { Figures(summary) }
    }
}

@Composable
private fun Figures(s: Summary) {
    val modes = when {
        s.modes.isEmpty() -> "none"
        s.modes.size > 5 -> "${s.modes.size} values tie"
        else -> s.modes.joinToString { figure(it) }
    }
    listOf(
        "Count n" to "${s.count}",
        "Sum Σx" to figure(s.sum),
        "Sum of squares Σx²" to figure(s.sumOfSquares),
        "Mean x̄" to figure(s.mean),
        "Median" to figure(s.median),
        "Mode" to modes,
        "Population deviation σ" to figure(s.populationDeviation),
        "Sample deviation s" to (s.sampleDeviation?.let(::figure) ?: "needs 2 values"),
        "Minimum" to figure(s.min),
        "Lower quartile Q1" to figure(s.lowerQuartile),
        "Upper quartile Q3" to figure(s.upperQuartile),
        "Maximum" to figure(s.max),
    ).forEach { (name, value) ->
        Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(name, Modifier.weight(1f))
            Sideways(Modifier.weight(1f), end = true) { Text(value, maxLines = 1, softWrap = false) }
        }
    }
}

/** A number typed in a set-up box: blank is automatic, null means it cannot be read. */
private fun fieldNumber(text: String): Result<Double?> {
    if (text.isBlank()) return Result.success(null)
    val value = runCatching { ExpressionParser.evaluate(text) }.getOrNull()?.takeIf { it.isFinite() }
    return if (value == null) Result.failure(CalcException("\"$text\" is not a number")) else Result.success(value)
}

/** Boxes for a chart's range; every box left blank is chosen automatically. */
@Composable
private fun ChartSetup(model: AppViewModel, prefix: String, labels: List<Pair<String, String>>, onShow: () -> Unit) {
    val texts = labels.map { model.statPref("$prefix.${it.first}") }
    val problem = texts.firstNotNullOfOrNull { fieldNumber(it).exceptionOrNull()?.message }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Leave a box blank to choose it automatically.", style = MaterialTheme.typography.bodyMedium)
        labels.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (key, label) ->
                    OutlinedTextField(
                        value = model.statPref("$prefix.$key"),
                        onValueChange = { model.setStatPref("$prefix.$key", it.take(24)) },
                        label = { Text(label) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Text),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onShow, enabled = problem == null) { Text("Show chart") }
            TextButton(onClick = { labels.forEach { model.setStatPref("$prefix.${it.first}", "") } }) { Text("All automatic") }
        }
    }
}

/** A grid spacing of 1, 2 or 5 times a power of ten that gives about [wanted] marks across [span]. */
private fun niceMark(span: Double, wanted: Int): Double {
    val raw = span / wanted
    val magnitude = 10.0.pow(floor(log10(raw)))
    val scaled = raw / magnitude
    return magnitude * when {
        scaled < 1.5 -> 1
        scaled < 3.5 -> 2
        scaled < 7.5 -> 5
        else -> 10
    }
}

/** Where a tap landed among points of a chart, within [reach] pixels. */
private fun nearest(at: Offset, points: List<Offset?>, reach: Float): Int? =
    points.withIndex()
        .mapNotNull { (i, p) -> p?.let { i to hypot((it.x - at.x).toDouble(), (it.y - at.y).toDouble()) } }
        .minByOrNull { it.second }?.takeIf { it.second <= reach }?.first

@Composable
private fun ChartPage(model: AppViewModel, modifier: Modifier) {
    val data = model.statistics
    // Which chart is showing, and which ones have been set up, are remembered: a chart left on its
    // set-up stays there, and one that was created stays on its picture.
    val kind = ChartKind.entries.firstOrNull { it.name == model.statPref("chart.kind") } ?: ChartKind.HISTOGRAM
    val shown = model.statPref("chart.shown")
    val setupOpen = kind.name !in shown.split(',')
    fun open(value: Boolean) {
        val names = shown.split(',').filter { it.isNotEmpty() && it != kind.name }
        model.setStatPref("chart.shown", (if (value) names else names + kind.name).joinToString(","))
    }
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChoiceRow(ChartKind.entries, kind, { it.label }, { model.setStatPref("chart.kind", it.name) }, Modifier.weight(1f))
            TextButton(onClick = { open(!setupOpen) }) { Text(if (setupOpen) "Chart" else "Setup") }
        }
        val summary = remember(data) { Statistics.summary(data) }
        if (summary == null) {
            Text("Add numbers on the Data page first.", Modifier.padding(top = 12.dp))
            return@Column
        }
        if (setupOpen) {
            val labels = when (kind) {
                ChartKind.HISTOGRAM -> listOf("from" to "Start at", "to" to "End at", "step" to "Step (group width)")
                ChartKind.BOX -> listOf("from" to "Start at", "to" to "End at", "step" to "Step (axis marks)")
                ChartKind.SCATTER -> listOf("xFrom" to "x from", "xTo" to "x to", "yFrom" to "y from", "yTo" to "y to")
            }
            val prefix = when (kind) { ChartKind.HISTOGRAM -> "hist"; ChartKind.BOX -> "box"; ChartKind.SCATTER -> "scatter" }
            ChartSetup(model, prefix, labels) { open(false) }
            return@Column
        }
        when (kind) {
            ChartKind.HISTOGRAM -> HistogramChart(model, data, Modifier.weight(1f).fillMaxWidth())
            ChartKind.BOX -> BoxChart(model, summary, Modifier.weight(1f).fillMaxWidth())
            ChartKind.SCATTER -> ScatterChart(model, data, summary, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

@Composable
private fun HistogramChart(model: AppViewModel, data: List<Double>, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = colors.onSurface, fontSize = 11.sp)
    val from = fieldNumber(model.statPref("hist.from")).getOrNull()
    val to = fieldNumber(model.statPref("hist.to")).getOrNull()
    val step = fieldNumber(model.statPref("hist.step")).getOrNull()
    val result = remember(data, from, to, step) { runCatching { Statistics.histogramOf(data, from, to, step) } }
    val histogram = result.getOrNull()
    if (histogram == null) {
        Text(result.exceptionOrNull()?.message ?: "Cannot be drawn", Modifier.padding(top = 12.dp), color = colors.error)
        return
    }
    val groups = histogram.groups
    var picked by remember(groups) { mutableIntStateOf(-1) }
    Column(modifier) {
        Canvas(
            Modifier.weight(1f).fillMaxWidth().padding(8.dp).pointerInput(groups) {
                detectTapGestures { at ->
                    val index = floor(at.x / (size.width.toFloat() / groups.size)).toInt().coerceIn(0, groups.lastIndex)
                    picked = if (picked == index) -1 else index
                }
            },
        ) {
            /** Text centred on [x], kept inside the drawing. */
            fun label(text: String, x: Float, y: Float) {
                val measured = measurer.measure(text, style)
                val left = (x - measured.size.width / 2f).coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                drawText(measured, topLeft = Offset(left, y.coerceIn(0f, (size.height - measured.size.height).coerceAtLeast(0f))))
            }
            val room = 18.dp.toPx()
            val floorY = size.height - room
            val tallest = maxOf(1, groups.maxOf { it.count })
            val width = size.width / groups.size
            groups.forEachIndexed { i, group ->
                val height = (floorY - room) * group.count / tallest
                val corner = Offset(i * width, floorY - height)
                drawRect(if (i == picked) colors.primary.copy(alpha = 0.45f) else colors.primaryContainer, corner, Size(width, height))
                drawRect(colors.primary, corner, Size(width, height), style = Stroke(if (i == picked) 3.dp.toPx() else 1.5.dp.toPx()))
                if (group.count > 0) label("${group.count}", i * width + width / 2, floorY - height - room)
                // Every other edge is labelled when the bars are narrow.
                if (groups.size <= 6 || i % 2 == 0) label(NumberFormat.format(group.from, 4), i * width, floorY + 2)
                if (i == groups.lastIndex) label(NumberFormat.format(group.to, 4), size.width, floorY + 2)
            }
            drawLine(colors.onSurface, Offset(0f, floorY), Offset(size.width, floorY), strokeWidth = 2f)
        }
        val group = groups.getOrNull(picked)
        Sideways(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            Text(
                if (group == null) "Tap a bar to see the values in it."
                else "${figure(group.from)} to ${figure(group.to)}  (${group.count}): " +
                    (group.values.sorted().joinToString(", ") { figure(it) }.ifEmpty { "none" }),
                maxLines = 1, softWrap = false,
            )
        }
        if (histogram.outside > 0) {
            Text("${histogram.outside} value${if (histogram.outside == 1) "" else "s"} outside the range", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BoxChart(model: AppViewModel, summary: Summary, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = colors.onSurface, fontSize = 11.sp)
    val from = fieldNumber(model.statPref("box.from")).getOrNull() ?: summary.min
    val to = fieldNumber(model.statPref("box.to")).getOrNull() ?: summary.max
    val marks = fieldNumber(model.statPref("box.step")).getOrNull()
    val problem = when {
        marks != null && marks <= 0 -> "The step must be above 0"
        from > to -> "The end must be above the start"
        marks != null && from < to && (to - from) / marks > 100 -> "That makes more than 100 axis marks"
        else -> null
    }
    if (problem != null) {
        Text(problem, modifier.padding(top = 12.dp), color = colors.error)
        return
    }
    Canvas(modifier.padding(8.dp)) {
        /** Text placed on [x]: centred, or ending at it (-1), or starting at it (1); kept inside the drawing. */
        fun label(text: String, x: Float, y: Float, side: Int = 0) {
            val measured = measurer.measure(text, style)
            val start = when (side) { -1 -> x - measured.size.width; 1 -> x; else -> x - measured.size.width / 2f }
            val left = start.coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
            drawText(measured, topLeft = Offset(left, y.coerceIn(0f, (size.height - measured.size.height).coerceAtLeast(0f))))
        }
        val room = 18.dp.toPx()
        val floorY = size.height - room
        val span = (to - from).takeIf { it > 0 } ?: 1.0
        fun across(value: Double) =
            if (to == from) size.width / 2
            else (room + (value.coerceIn(from, to) - from) / span * (size.width - 2 * room)).toFloat()

        // The axis, with marks at the chosen step or about five of them.
        val gap = marks ?: if (to > from) niceMark(span, 5) else 1.0
        drawLine(colors.outline, Offset(room, floorY), Offset(size.width - room, floorY), strokeWidth = 2f)
        var mark = ceil(from / gap - 1e-9) * gap
        var drawn = 0
        while (mark <= to + gap * 1e-9 && drawn < 101) {
            val x = across(mark)
            drawLine(colors.outline, Offset(x, floorY), Offset(x, floorY + 5.dp.toPx()), strokeWidth = 2f)
            label(NumberFormat.format(mark, 6), x, floorY + 6.dp.toPx())
            mark += gap
            drawn++
        }

        val middle = floorY / 2
        val half = minOf(floorY / 5, 48.dp.toPx())
        val low = across(summary.lowerQuartile)
        val high = across(summary.upperQuartile)
        val line = 2.dp.toPx()
        drawLine(colors.onSurface, Offset(across(summary.min), middle), Offset(low, middle), line)
        drawLine(colors.onSurface, Offset(high, middle), Offset(across(summary.max), middle), line)
        listOf(summary.min, summary.max).forEach {
            drawLine(colors.onSurface, Offset(across(it), middle - half / 2), Offset(across(it), middle + half / 2), line)
        }
        drawRect(colors.primaryContainer, Offset(low, middle - half), Size(high - low, half * 2))
        drawRect(colors.primary, Offset(low, middle - half), Size(high - low, half * 2), style = Stroke(line))
        val median = across(summary.median)
        drawLine(colors.primary, Offset(median, middle - half), Offset(median, middle + half), line * 2)
        // Q1 ends at its edge of the box and Q3 starts at its edge, so the two share a row and never touch.
        label("Q1 ${figure(summary.lowerQuartile)}", low, middle - half - room, side = -1)
        label("Q3 ${figure(summary.upperQuartile)}", high, middle - half - room, side = 1)
        label("Median ${figure(summary.median)}", median, middle + half + 4)
        // Minimum and maximum share a row unless they would touch; one value gets one label.
        val below = middle + half + room + 4
        val minText = "Min ${figure(summary.min)}"
        val maxText = "Max ${figure(summary.max)}"
        if (summary.min == summary.max) {
            label("Min = Max = ${figure(summary.min)}", across(summary.min), below)
        } else {
            val reach = (measurer.measure(minText, style).size.width + measurer.measure(maxText, style).size.width) / 2f
            val crowded = across(summary.max) - across(summary.min) < reach + 8.dp.toPx()
            label(minText, across(summary.min), below)
            label(maxText, across(summary.max), if (crowded) below + room else below)
        }
    }
}

@Composable
private fun ScatterChart(model: AppViewModel, data: List<Double>, summary: Summary, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = colors.onSurface, fontSize = 11.sp)
    val tipStyle = TextStyle(color = colors.inverseOnSurface, fontSize = 13.sp)
    val xFrom = fieldNumber(model.statPref("scatter.xFrom")).getOrNull() ?: 1.0
    val xTo = fieldNumber(model.statPref("scatter.xTo")).getOrNull() ?: maxOf(data.size.toDouble(), xFrom + 1)
    val yFrom = fieldNumber(model.statPref("scatter.yFrom")).getOrNull() ?: summary.min.let { if (summary.min == summary.max) it - 1 else it }
    val yTo = fieldNumber(model.statPref("scatter.yTo")).getOrNull() ?: summary.max.let { if (summary.min == summary.max) it + 1 else it }
    if (xFrom >= xTo || yFrom >= yTo) {
        Text("Each range must end above where it starts.", modifier.padding(top = 12.dp), color = colors.error)
        return
    }
    var picked by remember(data) { mutableIntStateOf(-1) }
    val room = with(LocalDensity.current) { 18.dp.toPx() }
    val reach = with(LocalDensity.current) { 28.dp.toPx() }

    /** Pixel position of value number [i] in a drawing this big, or null if it is outside the ranges. */
    fun place(i: Int, width: Float, height: Float): Offset? {
        val x = i + 1.0
        val y = data[i]
        if (x < xFrom || x > xTo || y < yFrom || y > yTo) return null
        val left = room * 2
        return Offset(
            (left + (x - xFrom) / (xTo - xFrom) * (width - left - room)).toFloat(),
            ((height - room) - (y - yFrom) / (yTo - yFrom) * (height - room * 2)).toFloat(),
        )
    }
    Canvas(
        modifier.padding(8.dp).pointerInput(data, xFrom, xTo, yFrom, yTo) {
            detectTapGestures { at ->
                val spots = data.indices.map { place(it, size.width.toFloat(), size.height.toFloat()) }
                picked = nearest(at, spots, reach)?.takeIf { it != picked } ?: -1
            }
        },
    ) {
        fun label(text: String, x: Float, y: Float) {
            val measured = measurer.measure(text, style)
            val left = (x - measured.size.width / 2f).coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
            drawText(measured, topLeft = Offset(left, y.coerceIn(0f, (size.height - measured.size.height).coerceAtLeast(0f))))
        }
        val floorY = size.height - room
        drawLine(colors.onSurface, Offset(room, 0f), Offset(room, floorY), strokeWidth = 2f)
        drawLine(colors.onSurface, Offset(room, floorY), Offset(size.width, floorY), strokeWidth = 2f)
        val meanY = ((floorY) - (summary.mean - yFrom) / (yTo - yFrom) * (floorY - room)).toFloat()
        if (summary.mean in yFrom..yTo) {
            drawLine(colors.tertiary, Offset(room, meanY), Offset(size.width, meanY), strokeWidth = 2f)
            label("mean ${figure(summary.mean)}", size.width - 40.dp.toPx(), meanY - room)
        }
        data.indices.forEach { i ->
            place(i, size.width, size.height)?.let {
                drawCircle(if (i == picked) colors.tertiary else colors.primary, if (i == picked) 6.dp.toPx() else 4.dp.toPx(), it)
            }
        }
        label(figure(yTo), room * 2, 0f)
        label(figure(yFrom), room * 2, floorY - room)
        label(figure(xFrom), room * 2, floorY + 2)
        label(figure(xTo), size.width - room, floorY + 2)
        // A small bubble above the chosen point, or below it near the top edge.
        picked.takeIf { it in data.indices }?.let { place(it, size.width, size.height) }?.let { spot ->
            val text = measurer.measure("#${picked + 1}: ${figure(data[picked])}", tipStyle)
            val padding = 6.dp.toPx()
            val boxWidth = text.size.width + padding * 2
            val boxHeight = text.size.height + padding * 2
            val left = (spot.x - boxWidth / 2).coerceIn(0f, (size.width - boxWidth).coerceAtLeast(0f))
            val above = spot.y - 12.dp.toPx() - boxHeight
            val top = if (above >= 0f) above else spot.y + 12.dp.toPx()
            drawRoundRect(colors.inverseSurface, Offset(left, top), Size(boxWidth, boxHeight), CornerRadius(8.dp.toPx()))
            drawText(text, topLeft = Offset(left + padding, top + padding))
        }
    }
}

@Composable
private fun ProbabilityResult(distribution: Distribution, numbers: List<Double?>) {
    if (numbers.any { it == null }) {
        Text("Fill in every box with a number.")
        return
    }
    val n = numbers.filterNotNull()
    val outcome: Result<List<String>> = remember(distribution, n) {
        runCatching {
            when (distribution) {
                Distribution.NORMAL ->
                    listOf("P(${figure(n[0])} < X < ${figure(n[1])}) = ${figure(Probability.normalBetween(n[0], n[1], n[2], n[3]))}")
                Distribution.INVERSE -> listOf("x = ${figure(Probability.inverseNormal(n[0], n[1], n[2]))}")
                Distribution.BINOMIAL -> {
                    val chances = Probability.binomial(n[0], n[1])
                    val k = n[2].toInt()
                    if (n[2] != k.toDouble() || k !in chances.indices) throw CalcException("k must be a whole number from 0 to n")
                    listOf(
                        "P(X = $k) = ${figure(chances[k])}",
                        "P(X ≤ $k) = ${figure(chances.take(k + 1).sum().coerceAtMost(1.0))}",
                        "P(X ≥ $k) = ${figure(chances.drop(k).sum().coerceAtMost(1.0))}",
                    )
                }
            }
        }
    }
    val lines = outcome.getOrNull()
    if (lines == null) {
        Text(outcome.exceptionOrNull()?.message ?: "Cannot be worked out", color = MaterialTheme.colorScheme.error)
        return
    }
    lines.forEach { line ->
        Sideways(Modifier.fillMaxWidth()) { Text(line, fontSize = 20.sp, maxLines = 1, softWrap = false) }
    }
    DistributionPicture(distribution, n)
}

/** The bell curve or the bars, with the part being asked about filled in. */
@Composable
private fun DistributionPicture(distribution: Distribution, n: List<Double>) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(120.dp).padding(top = 4.dp)) {
        if (distribution == Distribution.BINOMIAL) {
            val chances = Probability.binomial(n[0], n[1])
            val tallest = chances.max()
            // With many trials only the part around the peak is visible anyway.
            val centre = (n[0] * n[1]).toInt()
            val first = maxOf(0, minOf(centre - 40, chances.size - 81))
            val last = minOf(chances.lastIndex, first + 80)
            val width = size.width / (last - first + 1)
            for (k in first..last) {
                val height = (size.height * chances[k] / tallest).toFloat()
                drawRect(
                    if (k == n[2].toInt()) colors.primary else colors.primaryContainer,
                    Offset((k - first) * width + 1, size.height - height), Size(maxOf(width - 2, 1f), height),
                )
            }
        } else {
            val mean = if (distribution == Distribution.NORMAL) n[2] else n[1]
            val deviation = if (distribution == Distribution.NORMAL) n[3] else n[2]
            val low = if (distribution == Distribution.NORMAL) n[0] else mean - 4 * deviation
            val high = if (distribution == Distribution.NORMAL) n[1] else Probability.inverseNormal(n[0], mean, deviation)
            val peak = Probability.normalDensity(mean, mean, deviation)
            fun at(i: Int) = mean + deviation * (i / 25.0 - 4)
            fun point(x: Double) = Offset(
                ((x - mean) / deviation / 8 + 0.5).toFloat() * size.width,
                (size.height - Probability.normalDensity(x, mean, deviation) / peak * (size.height - 4)).toFloat(),
            )
            val from = low.coerceIn(mean - 4 * deviation, mean + 4 * deviation)
            val to = high.coerceIn(mean - 4 * deviation, mean + 4 * deviation)
            val shade = Path()
            shade.moveTo(point(from).x, size.height)
            for (i in 0..100) {
                val p = point(from + (to - from) * i / 100)
                shade.lineTo(p.x, p.y)
            }
            shade.lineTo(point(to).x, size.height)
            shade.close()
            drawPath(shade, colors.primaryContainer)
            val curve = Path()
            for (i in 0..200) {
                val p = point(at(i))
                if (i == 0) curve.moveTo(p.x, p.y) else curve.lineTo(p.x, p.y)
            }
            drawPath(curve, colors.primary, style = Stroke(2.dp.toPx()))
            drawLine(colors.onSurface, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2f)
        }
    }
}
