package com.offline.calculator.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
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
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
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

/** One list of numbers with its figures and charts, and probability distributions. */
@Composable
fun StatisticsScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    var page by rememberSaveable { mutableStateOf(StatisticsPage.DATA) }
    var distribution by rememberSaveable { mutableStateOf(Distribution.NORMAL) }
    var values by rememberSaveable(distribution) { mutableStateOf(distribution.fields.joinToString("|") { it.second }) }
    var focused by rememberSaveable(distribution) { mutableIntStateOf(0) }
    var cursor by remember(distribution, focused) { mutableStateOf(TextRange(Int.MAX_VALUE)) }

    fun text(index: Int) = values.split('|').getOrElse(index) { "" }

    fun value(index: Int): TextFieldValue {
        val text = text(index)
        val at = if (index == focused) cursor else TextRange(text.length)
        return TextFieldValue(text, TextRange(at.start.coerceAtMost(text.length), at.end.coerceAtMost(text.length)))
    }

    fun change(index: Int, next: TextFieldValue) {
        cursor = next.selection
        values = values.split('|').toMutableList().also { it[index] = next.text.replace("|", "") }.joinToString("|")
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
            ChoiceRow(StatisticsPage.entries, page, { it.label }, { page = it }, Modifier.weight(1f))
            TextButton(onClick = { model.ask(Prompt.Menu(MenuKind.MODE), model.calculator) }) { Text("Mode") }
        }
        val body = Modifier.weight(1f).fillMaxWidth()
        when (page) {
            StatisticsPage.DATA -> DataPage(model, settings, body)
            StatisticsPage.CHARTS -> ChartPage(model.statistics, body)
            StatisticsPage.PROBABILITY -> Column(body.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoiceRow(Distribution.entries, distribution, { it.label }, { distribution = it })
                distribution.fields.indices.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { index ->
                            KeypadField(
                                value(index), { change(index, it) }, distribution.fields[index].first,
                                settings.systemKeyboard, Modifier.weight(1f),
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
            ScientificKeypad(
                ScientificKeys.statistics, settings, ::press,
                Modifier.fillMaxWidth().height(panelHeight - ToolbarHeight),
            )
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

@Composable
private fun ChartPage(data: List<Double>, modifier: Modifier) {
    var kind by rememberSaveable { mutableStateOf(ChartKind.HISTOGRAM) }
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = colors.onSurface, fontSize = 11.sp)
    Column(modifier) {
        ChoiceRow(ChartKind.entries, kind, { it.label }, { kind = it })
        val summary = remember(data) { Statistics.summary(data) }
        if (summary == null) {
            Text("Add numbers on the Data page first.", Modifier.padding(top = 12.dp))
            return@Column
        }
        val groups = remember(data) { Statistics.histogram(data) }
        Canvas(Modifier.weight(1f).fillMaxWidth().padding(8.dp)) {
            /** Text centred on [x], kept inside the drawing. */
            fun label(text: String, x: Float, y: Float) {
                val measured = measurer.measure(text, style)
                val left = (x - measured.size.width / 2f).coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                drawText(measured, topLeft = Offset(left, y.coerceIn(0f, (size.height - measured.size.height).coerceAtLeast(0f))))
            }
            val room = 18.dp.toPx()
            val floorY = size.height - room
            val span = (summary.max - summary.min).takeIf { it > 0 } ?: 1.0
            fun across(value: Double) =
                if (summary.max == summary.min) size.width / 2
                else (room + (value - summary.min) / span * (size.width - 2 * room)).toFloat()

            when (kind) {
                ChartKind.HISTOGRAM -> {
                    val tallest = groups.maxOf { it.third }
                    val width = size.width / groups.size
                    groups.forEachIndexed { i, (from, to, count) ->
                        val height = (floorY - room) * count / tallest
                        val corner = Offset(i * width, floorY - height)
                        drawRect(colors.primaryContainer, corner, Size(width, height))
                        drawRect(colors.primary, corner, Size(width, height), style = Stroke(1.5.dp.toPx()))
                        if (count > 0) label("$count", i * width + width / 2, floorY - height - room)
                        // Every other edge is labelled when the bars are narrow.
                        if (groups.size <= 6 || i % 2 == 0) label(NumberFormat.format(from, 4), i * width, floorY + 2)
                        if (i == groups.lastIndex) label(NumberFormat.format(to, 4), size.width, floorY + 2)
                    }
                    drawLine(colors.onSurface, Offset(0f, floorY), Offset(size.width, floorY), strokeWidth = 2f)
                }
                ChartKind.BOX -> {
                    val middle = size.height / 2
                    val half = minOf(size.height / 5, 48.dp.toPx())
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
                    label("Q1 ${figure(summary.lowerQuartile)}", low, middle - half - room)
                    label("Q3 ${figure(summary.upperQuartile)}", high, middle - half - room * 2)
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
                ChartKind.SCATTER -> {
                    // Each value against its position in the list.
                    fun up(value: Double) =
                        if (summary.max == summary.min) size.height / 2
                        else (floorY - (value - summary.min) / span * (floorY - room)).toFloat()
                    drawLine(colors.onSurface, Offset(room, 0f), Offset(room, floorY), strokeWidth = 2f)
                    drawLine(colors.onSurface, Offset(room, floorY), Offset(size.width, floorY), strokeWidth = 2f)
                    data.forEachIndexed { i, value ->
                        val x = room * 2 + (size.width - room * 3) * (if (data.size > 1) i / (data.size - 1f) else 0.5f)
                        drawCircle(colors.primary, 4.dp.toPx(), Offset(x, up(value)))
                    }
                    val mean = up(summary.mean)
                    drawLine(colors.tertiary, Offset(room, mean), Offset(size.width, mean), strokeWidth = 2f)
                    label("mean ${figure(summary.mean)}", size.width, mean - room)
                    label(figure(summary.max), 0f, 0f)
                    label(figure(summary.min), 0f, floorY - room)
                    label("1", room * 2, floorY + 2)
                    label("${data.size}", size.width - room, floorY + 2)
                }
            }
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
