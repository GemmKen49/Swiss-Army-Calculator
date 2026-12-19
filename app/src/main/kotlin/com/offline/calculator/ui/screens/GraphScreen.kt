package com.offline.calculator.ui.screens

import androidx.compose.runtime.LaunchedEffect
import com.offline.calculator.functions.LetterAssignment
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.R
import com.offline.calculator.calc.Line
import com.offline.calculator.calc.MemoryName
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.Budget
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.engine.Numerics
import com.offline.calculator.graph.GraphMath
import com.offline.calculator.graph.GraphPoint
import com.offline.calculator.graph.GraphSlider
import com.offline.calculator.graph.GraphTab
import com.offline.calculator.graph.ArrowDiagram
import com.offline.calculator.graph.GraphType
import com.offline.calculator.graph.ImplicitGrid
import com.offline.calculator.graph.ImplicitTrace
import com.offline.calculator.graph.LineStyle
import com.offline.calculator.graph.RelationParts
import com.offline.calculator.graph.RelationText
import com.offline.calculator.graph.lineName
import com.offline.calculator.graph.Relation
import com.offline.calculator.graph.Transforms
import com.offline.calculator.graph.Viewport
import com.offline.calculator.graph.middleTruncate
import com.offline.calculator.graph.pointNames
import com.offline.calculator.graph.sameSpot
import com.offline.calculator.graph.snap
import com.offline.calculator.graph.visibleArea
import com.offline.calculator.mathedit.Cursor
import com.offline.calculator.mathedit.Linearizer
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.EditorPanel
import com.offline.calculator.ui.common.IconKey
import com.offline.calculator.ui.common.KeyboardCapture
import com.offline.calculator.ui.common.LabelKey
import com.offline.calculator.ui.common.MathView
import com.offline.calculator.ui.common.keypadPanel
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.saveImage
import com.offline.calculator.ui.theme.Style
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.launch

private enum class GraphMode(val label: String) {
    PLOT("Plot"), EDIT("Functions"), SHAPES("Points"), KEYS("Key points"), TABLE("Table"), SETUP("Display")
}

private enum class AxisScale(val label: String) { EVEN("Even 1 : 1"), CUSTOM("Custom"), STRETCH("Stretch to fit") }

internal class Plot(
    val index: Int,
    val f: (Double) -> Double,
    val relation: Relation,
    /** What the line is called: y1, r1 … or the name the user chose. */
    val name: String,
    val color: Color,
)

/** One label beside a traced point. */
private class TraceLabel(val name: String, val color: Color, val point: Offset, val text: String, val tangent: String?)

/** An equation in x and y, such as x²+y²=10, drawn as a curve or a shaded region. */
internal class Curve(
    val index: Int,
    /** Zero on the curve; below or above zero on its two sides. */
    val f: (Double, Double) -> Double,
    val relation: Relation,
    val name: String,
    val color: Color,
)

/** The outcome of reading one function line. */
private class Compiled(
    val f: ((Double) -> Double)?,
    val relation: Relation,
    val error: String?,
    val implicit: ((Double, Double) -> Double)? = null,
    /** Shown under the row without being a mistake, such as "a = 2 is stored". */
    val note: String? = null,
    /** A row such as a=2 gives a letter its value instead of drawing anything. */
    val assign: Pair<Char, Double>? = null,
)

internal fun short(value: Double) = NumberFormat.format(value, 6)

internal fun colorOf(index: Int) = Style.graphColors[index % Style.graphColors.size]

/** Turns a function line into f(x) with its relation, or explains why it cannot be drawn. */
private fun compile(
    line: Line,
    memories: Map<Char, Double>,
    named: Map<String, Double>,
    angle: AngleMode,
    letters: Set<Char>,
    names: List<String>,
    polar: Boolean,
): Compiled {
    val style = LineStyle.of(line.tag)
    if (line.editor.isEmpty) return Compiled(null, style.legacy, null)
    return try {
        val text = Linearizer.code(line.editor.nodes)
        LetterAssignment.read(text)?.takeIf { (letter, value) -> isAssignmentRow(letter, value, names) }?.let { (letter, value) ->
            return assignmentRow(letter, value, memories, named, angle, letters, style)
        }
        val parts = RelationText.parts(text)
        if (parts == null && RelationText.usesY(text)) {
            throw CalcException("An equation in x and y needs = < > ≤ or ≥, for example x²+y²=10")
        }
        if (parts != null && (!RelationText.isPlainLeft(parts.left, names) || RelationText.usesY(parts.right))) {
            if (polar) throw CalcException("Equations in x and y need a standard plot, not a radial one")
            return compileImplicit(parts, memories, named, angle, letters)
        }
        val (typed, code) = RelationText.split(text, names)
        val relation = typed ?: style.legacy
        val expression = ExpressionParser.parse(code, letters)
        fun context(x: Double) = EvalContext(angle, x = x, variables = memories, named = named, budget = Budget(5_000))
        // Surfaces mistakes that are only found on evaluation.
        try {
            expression.eval(context(1.0))
        } catch (e: CalcException) {
            if (e.message?.contains("answer") == true) return Compiled(null, relation, "Ans cannot be used in graphs")
        }
        val f: (Double) -> Double = { x ->
            try {
                expression.eval(context(x))
            } catch (_: CalcException) {
                Double.NaN
            }
        }
        Compiled(f, relation, null)
    } catch (e: CalcException) {
        val hint = if (e.message?.startsWith("Unknown name") == true) ". Give a letter a value on its own row (a=2) or add a slider with + Slider" else ""
        Compiled(null, style.legacy, e.message + hint)
    }
}

/** a=2 is a row that stores a value when its left side is a letter other than the plot's own names and its right side has no x or y. */
private fun isAssignmentRow(letter: Char, value: String, names: List<String>): Boolean =
    letter.lowercaseChar() !in "xyr" && names.none { it.equals(letter.toString(), ignoreCase = true) } &&
        !RelationText.usesY(value) && !Regex("(?<![A-Za-z])x(?![A-Za-z])").containsMatchIn(value)

private fun assignmentRow(
    letter: Char,
    value: String,
    memories: Map<Char, Double>,
    named: Map<String, Double>,
    angle: AngleMode,
    letters: Set<Char>,
    style: LineStyle,
): Compiled {
    MemoryName.refusal(letter)?.let { return Compiled(null, style.legacy, it) }
    return try {
        val number = ExpressionParser.parse(value, letters)
            .eval(EvalContext(angle, variables = memories, named = named, budget = Budget(5_000)))
        if (!number.isFinite()) throw CalcException("That is not a number")
        Compiled(null, style.legacy, null, note = "$letter = ${short(number)} is stored", assign = letter to number)
    } catch (e: CalcException) {
        val hint = if (e.message?.startsWith("Unknown name") == true) ". Give that letter a value first" else ""
        Compiled(null, style.legacy, e.message + hint)
    }
}

/** x²+y²=10 becomes F(x, y) = x²+y²−10, compared with 0 by the relation. */
private fun compileImplicit(
    parts: RelationParts,
    memories: Map<Char, Double>,
    named: Map<String, Double>,
    angle: AngleMode,
    letters: Set<Char>,
): Compiled {
    val source = if (parts.left.isEmpty()) parts.right else "(${parts.left})−(${parts.right})"
    val expression = ExpressionParser.parse(source, letters + 'y')
    val f: (Double, Double) -> Double = { x, y ->
        try {
            expression.eval(EvalContext(angle, x = x, variables = memories, named = named + ("y" to y), budget = Budget(5_000)))
        } catch (_: CalcException) {
            Double.NaN
        }
    }
    return Compiled(null, parts.relation, null, f)
}

/** Names a line answers to on the left of its relation: y (or r), and its own name. */
private fun leftNames(name: String, polar: Boolean) = listOf(if (polar) "r" else "y", name)

/** The colour of line [index]: the one chosen, or the next in the usual sequence. */
internal fun lineColor(style: LineStyle, index: Int) = style.color?.let { Color(it) } ?: colorOf(index)

@Composable
fun GraphScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val book = model.book
    val tab = book.tab
    // The panel you were on is kept for each tab, also after the app is closed.
    val modeKey = "graph.mode.${tab.id}"
    // An arrow diagram has no points, key points or table, so those panels are left out.
    val arrow = tab.type == GraphType.ARROW
    val modes = if (arrow) listOf(GraphMode.PLOT, GraphMode.EDIT, GraphMode.SETUP) else GraphMode.entries
    val mode = (GraphMode.entries.firstOrNull { it.name == model.statPref(modeKey) }
        ?: if (tab.functions.lines.all { it.editor.isEmpty }) GraphMode.EDIT else GraphMode.PLOT)
        .let { if (it in modes) it else GraphMode.PLOT }
    fun showMode(next: GraphMode) = model.setStatPref(modeKey, next.name)
    val memories = model.notebook.variables
    val lines = tab.functions.lines
    val letters = graphLetters(tab, model.notebook.named)
    // Slider values are looked up by name, like the named memories.
    val named = model.notebook.named + tab.sliders.associate { it.name.toString() to it.value }
    val drawn = remember(lines.map { it.editor.nodes to it.tag }, memories, named, letters, tab.angle, tab.type) {
        val polar = tab.type == GraphType.POLAR
        val compiled = lines.mapIndexed { i, line ->
            val style = LineStyle.of(line.tag)
            val name = lineName(style, i, polar)
            val result = compile(line, memories, named, tab.angle, letters, leftNames(name, polar), polar)
            Triple(i, Triple(name, lineColor(style, i), result), line)
        }
        val functions = compiled.mapNotNull { (i, info, _) ->
            info.third.f?.let { Plot(i, it, info.third.relation, info.first, info.second) }
        }
        val curves = compiled.mapNotNull { (i, info, _) ->
            info.third.implicit?.let { Curve(i, it, info.third.relation, info.first, info.second) }
        }
        val assignments = compiled.mapNotNull { (i, info, _) -> info.third.assign?.let { Triple(i, it.first, it.second) } }
        Triple(functions, curves, assignments)
    }
    val plots = drawn.first
    val curves = drawn.second
    // An a=2 row gives a its value once for each change of the row.
    LaunchedEffect(drawn.third, tab.id) {
        drawn.third.forEach { (row, letter, value) -> model.applyRowAssignment("graph:${tab.id}:$row", letter, value) }
    }
    Column(Modifier.fillMaxSize()) {
        TabStrip(model)
        if (!tab.configured) {
            SetupPage(model, tab, "Create plot") { next ->
                model.updateTab(tab.id) { next }
                showMode(GraphMode.EDIT)
            }
        } else {
            ChoiceRow(modes, mode, { it.label }, { showMode(it) }, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
            val body = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 8.dp)
            when (mode) {
                GraphMode.PLOT ->
                    if (arrow) ArrowView(model, tab, plots, body) else PlotView(model, settings, tab, plots, curves, body)
                GraphMode.EDIT -> FunctionEditor(model, settings, tab, memories, named, panelHeight, body)
                GraphMode.SHAPES -> ShapesPage(model, tab, plots, body)
                GraphMode.KEYS -> KeyPointsPage(tab, plots, body)
                GraphMode.TABLE -> TablePage(model, tab, plots, body)
                GraphMode.SETUP -> Box(body) {
                    SetupPage(model, tab, "Apply") { next ->
                        model.updateTab(tab.id) { next }
                        showMode(GraphMode.PLOT)
                    }
                }
            }
        }
    }
}

/**
 * The letters a function may use besides x: the plot's sliders, and the letters given a value in the calculator
 * (a=2), except x, y and r, which a graph already uses for itself.
 */
private fun graphLetters(tab: GraphTab, named: Map<String, Double>): Set<Char> =
    tab.sliders.map { it.name }.toSet() +
        named.keys.mapNotNull { it.singleOrNull() }.filter { it in MemoryName.BY_NAME && it !in "xyr" }

/** Browser-style tabs named after their plots. */
@Composable
private fun TabStrip(model: AppViewModel) {
    val colors = MaterialTheme.colorScheme
    val book = model.book
    var closing by remember { mutableStateOf<GraphTab?>(null) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        book.tabs.forEachIndexed { index, tab ->
            val active = index == book.active
            Surface(
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                color = if (active) colors.secondaryContainer else colors.surfaceContainer,
                contentColor = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        middleTruncate(tab.name),
                        Modifier.clickable { model.selectTab(index) }.padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        maxLines = 1,
                    )
                    Text(
                        "✕",
                        Modifier.clickable {
                            if (tab.functions.lines.all { it.editor.isEmpty }) model.closeTab(tab.id) else closing = tab
                        }.padding(horizontal = 10.dp, vertical = 10.dp),
                    )
                }
            }
        }
        TextButton(onClick = model::addTab) { Text("+", fontSize = 24.sp) }
    }
    closing?.let { tab ->
        AlertDialog(
            onDismissRequest = { closing = null },
            title = { Text("Close \"${tab.name}\"?") },
            text = { Text("Its functions and settings will be deleted.") },
            confirmButton = { TextButton(onClick = { model.closeTab(tab.id); closing = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { closing = null }) { Text("Cancel") } },
        )
    }
}

/** Name, type, axis ranges and grid spacing. */
@Composable
private fun SetupPage(model: AppViewModel, tab: GraphTab, button: String, onDone: (GraphTab) -> Unit) {
    fun text(value: Double?) = value?.let { NumberFormat.format(it, 12) }.orEmpty()
    var name by rememberSaveable(tab.id) { mutableStateOf(tab.name) }
    var type by rememberSaveable(tab.id) { mutableStateOf(tab.type) }
    var xMin by rememberSaveable(tab.id) { mutableStateOf(text(tab.bounds.xMin)) }
    var xMax by rememberSaveable(tab.id) { mutableStateOf(text(tab.bounds.xMax)) }
    var yMin by rememberSaveable(tab.id) { mutableStateOf(text(tab.bounds.yMin)) }
    var yMax by rememberSaveable(tab.id) { mutableStateOf(text(tab.bounds.yMax)) }
    var xStep by rememberSaveable(tab.id) { mutableStateOf(text(tab.xStep)) }
    var yStep by rememberSaveable(tab.id) { mutableStateOf(text(tab.yStep)) }
    var tapStep by rememberSaveable(tab.id) { mutableStateOf(text(tab.traceStep)) }
    var radius by rememberSaveable(tab.id) { mutableStateOf(text(tab.bounds.xMax)) }
    // θ is stored in radians and shown in the tab's angle unit.
    val unit = tab.angle.perRadian
    var from by rememberSaveable(tab.id, tab.angle) { mutableStateOf(text(tab.thetaFrom * unit)) }
    var to by rememberSaveable(tab.id, tab.angle) {
        mutableStateOf(if (tab.angle == AngleMode.RAD && tab.thetaTo == 2 * PI) "2π" else text(tab.thetaTo * unit))
    }
    var scale by rememberSaveable(tab.id) {
        mutableStateOf(when (tab.ratio) { null -> AxisScale.STRETCH; 1.0 -> AxisScale.EVEN; else -> AxisScale.CUSTOM })
    }
    var ratioX by rememberSaveable(tab.id) { mutableStateOf(text(tab.ratio ?: 1.0)) }
    var ratioY by rememberSaveable(tab.id) { mutableStateOf("1") }

    // Fields accept expressions such as 2π.
    fun number(value: String) = runCatching { ExpressionParser.evaluate(value) }.getOrNull()
    fun step(value: String) = if (value.isBlank()) null else number(value)?.takeIf { it > 0 }
    fun badStep(value: String) = value.isNotBlank() && step(value) == null

    val polar = type == GraphType.POLAR
    val arrow = type == GraphType.ARROW
    var domain by rememberSaveable(tab.id) { mutableStateOf(model.statPref(arrowDomainKey(tab.id), ArrowDiagram.DEFAULT)) }
    val domainOk = !arrow || runCatching { ArrowDiagram.parseDomain(domain) }.isSuccess
    // An arrow diagram has no axes, so the plot keeps the ranges it already had.
    val bounds: Viewport? = if (arrow) tab.bounds else if (polar) {
        number(radius)?.takeIf { it > 0 }?.let { Viewport(-it, it, -it, it) }
    } else {
        val a = number(xMin)
        val b = number(xMax)
        val c = number(yMin)
        val d = number(yMax)
        if (a != null && b != null && c != null && d != null) Viewport(a, b, c, d) else null
    }
    val usable = bounds != null && bounds.width in 1e-6..1e7 && bounds.height in 1e-6..1e7
    val thetaFrom = number(from)?.let { it / unit }
    val thetaTo = number(to)?.let { it / unit }
    val across = number(ratioX)?.takeIf { it > 0 }
    val up = number(ratioY)?.takeIf { it > 0 }
    val custom = if (across != null && up != null) (across / up).takeIf { it in 0.001..1000.0 } else null
    val angles = !polar || (thetaFrom != null && thetaTo != null && thetaTo > thetaFrom && thetaTo - thetaFrom <= 200 * PI)
    val steps = !badStep(xStep) && !badStep(tapStep) && (polar || !badStep(yStep))

    @Composable
    fun Field(label: String, value: String, error: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            isError = error,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = modifier,
        )
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Plot display", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(60) },
            label = { Text("Plot name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ChoiceRow(GraphType.entries, type, { it.label }, { type = it })
        val half = Arrangement.spacedBy(8.dp)
        if (arrow) {
            Field("Values to put in", domain, !domainOk, Modifier.fillMaxWidth()) { domain = it.take(200) }
            Text(
                "A list like 1, 2, 5 or a range like -3..3 step 0.5. Each function draws one arrow from every value to its result.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else if (polar) {
            Row(horizontalArrangement = half) {
                Field("Radius shown", radius, !usable, Modifier.weight(1f)) { radius = it }
                Field("Ring step (auto)", xStep, badStep(xStep), Modifier.weight(1f)) { xStep = it }
            }
            Row(horizontalArrangement = half) {
                Field("θ from", from, !angles, Modifier.weight(1f)) { from = it }
                Field("θ to", to, !angles, Modifier.weight(1f)) { to = it }
            }
        } else {
            Row(horizontalArrangement = half) {
                Field("x min", xMin, !usable, Modifier.weight(1f)) { xMin = it }
                Field("x max", xMax, !usable, Modifier.weight(1f)) { xMax = it }
            }
            Row(horizontalArrangement = half) {
                Field("y min", yMin, !usable, Modifier.weight(1f)) { yMin = it }
                Field("y max", yMax, !usable, Modifier.weight(1f)) { yMax = it }
            }
            Row(horizontalArrangement = half) {
                Field("x grid step (auto)", xStep, badStep(xStep), Modifier.weight(1f)) { xStep = it }
                Field("y grid step (auto)", yStep, badStep(yStep), Modifier.weight(1f)) { yStep = it }
            }
        }
        if (!arrow) {
            Field(
                if (polar) "Tap step for θ (blank = free)" else "Tap step for x (blank = free)",
                tapStep, badStep(tapStep), Modifier.fillMaxWidth(),
            ) { tapStep = it }
            Text("Axis scale (x : y)", style = MaterialTheme.typography.titleMedium)
            ChoiceRow(AxisScale.entries, scale, { it.label }, { scale = it })
            if (scale == AxisScale.CUSTOM) {
                Row(horizontalArrangement = half) {
                    Field("x length", ratioX, custom == null, Modifier.weight(1f)) { ratioX = it }
                    Field("y length", ratioY, custom == null, Modifier.weight(1f)) { ratioY = it }
                }
            }
        }
        Button(
            enabled = usable && angles && steps && domainOk && name.isNotBlank() && (scale != AxisScale.CUSTOM || custom != null),
            onClick = {
                if (arrow) model.setStatPref(arrowDomainKey(tab.id), domain.trim())
                bounds?.let { range ->
                    onDone(
                        tab.copy(
                            name = name.trim(),
                            type = type,
                            bounds = range,
                            view = range,
                            xStep = step(xStep),
                            yStep = if (polar) null else step(yStep),
                            traceStep = step(tapStep),
                            thetaFrom = thetaFrom ?: tab.thetaFrom,
                            thetaTo = thetaTo ?: tab.thetaTo,
                            ratio = when (scale) {
                                AxisScale.EVEN -> 1.0
                                AxisScale.CUSTOM -> custom
                                AxisScale.STRETCH -> null
                            },
                            configured = true,
                        ),
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        ) { Text(button) }
    }
}

private fun area(tab: GraphTab, view: Viewport, width: Float, height: Float) =
    visibleArea(view, tab.ratio, width.toDouble(), height.toDouble())

@Composable
private fun PlotView(
    model: AppViewModel,
    settings: Settings,
    tab: GraphTab,
    plots: List<Plot>,
    curves: List<Curve>,
    modifier: Modifier,
) {
    var trace by remember(tab.id) { mutableStateOf<Double?>(null) }
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val labelStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = 10.sp)
    val view = tab.view
    val polar = tab.type == GraphType.POLAR
    val latest by rememberUpdatedState(tab)
    // Radial plots sample θ in radians; functions expect the tab's unit.
    val unit = tab.angle.perRadian
    fun radial(plot: Plot): (Double) -> Double = { angle -> plot.f(angle * unit) }

    var tangent by rememberSaveable(tab.id) { mutableStateOf(false) }
    // Kept with the other saved settings, so it survives closing the app.
    val slidersKey = "sliders.open.${tab.id}"
    val slidersOpen = model.statPref(slidersKey, "1") == "1"
    var askArea by remember { mutableStateOf(false) }
    var askLock by remember { mutableStateOf(false) }
    var areaPlot by rememberSaveable(tab.id) { mutableIntStateOf(-1) }
    var areaFrom by rememberSaveable(tab.id) { mutableStateOf(0.0) }
    var areaTo by rememberSaveable(tab.id) { mutableStateOf(1.0) }
    val shaded = plots.firstOrNull { it.index == areaPlot }
    // The number under the shading, or why it cannot be worked out.
    val areaText = shaded?.let { plot ->
        remember(plot, areaFrom, areaTo, polar) {
            try {
                val size = if (polar) {
                    val r = radial(plot)
                    Numerics.integrate(areaFrom, areaTo) { r(it) * r(it) / 2 }
                } else {
                    Numerics.integrate(areaFrom, areaTo, plot.f)
                }
                "Area ${if (polar) "" else "∫"}${plot.name} from ${short(areaFrom * if (polar) unit else 1.0)} " +
                    "to ${short(areaTo * if (polar) unit else 1.0)} = ${short(size)}"
            } catch (e: CalcException) {
                e.message
            }
        }
    }
    val layer = rememberGraphicsLayer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    /** Puts the trace where a finger touches, on a multiple of the tap step if there is one. */
    fun place(at: Offset, width: Int, height: Int) {
        val current = latest
        val shown = area(current, current.view, width.toFloat(), height.toFloat())
        val x = shown.xMin + shown.width * at.x / width
        val y = shown.yMax - shown.height * at.y / height
        trace = if (current.type == GraphType.POLAR) {
            var angle = atan2(y, x)
            while (angle < current.thetaFrom) angle += 2 * PI
            // The step is in the unit on screen, so snap there.
            val perRadian = current.angle.perRadian
            snap(angle * perRadian, current.traceStep) / perRadian
        } else {
            snap(x, current.traceStep)
        }
    }

    Column(modifier) {
      Box(Modifier.weight(1f).fillMaxWidth()) {
        Canvas(
            Modifier
                .fillMaxSize()
                // Keeps a copy of the drawing for "Save as image".
                .drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                }
                .background(colors.surface)
                .clipToBounds()
                .pointerInput(tab.id) {
                    detectPlotGestures(
                        traceByDrag = { latest.lockX },
                        onTrace = { at -> place(at, size.width, size.height) },
                        onTransform = { centroid, pan, zoom ->
                            // Read from the model, which is up to date even between frames.
                            model.book.tabs.firstOrNull { it.id == tab.id }?.let { current ->
                                val area = area(current, current.view, size.width.toFloat(), size.height.toFloat())
                                val dx = if (current.lockX) 0.0 else -pan.x.toDouble() * area.width / size.width
                                val dy = if (current.lockY) 0.0 else pan.y.toDouble() * area.height / size.height
                                val moved = Viewport(
                                    current.view.xMin + dx, current.view.xMax + dx,
                                    current.view.yMin + dy, current.view.yMax + dy,
                                )
                                val shown = area(current, moved, size.width.toFloat(), size.height.toFloat())
                                // Zooming about the centre keeps a locked direction from drifting.
                                val focusX = if (current.lockX) (shown.xMin + shown.xMax) / 2
                                else shown.xMin + shown.width * centroid.x / size.width
                                val focusY = if (current.lockY) (shown.yMin + shown.yMax) / 2
                                else shown.yMax - shown.height * centroid.y / size.height
                                val factor = if (current.lockZoom) 1.0 else zoom.toDouble()
                                model.updateTab(tab.id) { it.copy(view = moved.zoom(factor, focusX, focusY)) }
                            }
                        },
                    )
                },
        ) {
            val area = area(tab, view, size.width, size.height)
            fun px(x: Double) = ((x - area.xMin) / area.width * size.width).toFloat()
                .coerceIn(-size.width, size.width * 2)
            fun py(y: Double) = ((area.yMax - y) / area.height * size.height).toFloat()
                .coerceIn(-size.height, size.height * 2)

            fun label(value: Double, x: Float, y: Float) {
                // Floating point can leave 5.5E-17 where the axis should read 0.
                val clean = if (abs(value) < 1e-9 * maxOf(area.width, area.height)) 0.0 else value
                val measured = measurer.measure(short(clean), labelStyle)
                val left = x.coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                val top = y.coerceIn(0f, (size.height - measured.size.height).coerceAtLeast(0f))
                drawText(measured, topLeft = Offset(left, top))
            }

            /** The chosen spacing, unless it would draw an unreadable number of lines. */
            fun spacing(chosen: Double?, span: Double, lines: Int) =
                chosen?.takeIf { span / it <= 100 } ?: niceStep(span / lines)

            if (polar) {
                val farthest = hypot(maxOf(abs(area.xMin), abs(area.xMax)), maxOf(abs(area.yMin), abs(area.yMax)))
                val step = spacing(tab.xStep, farthest, 5)
                val origin = Offset(px(0.0), py(0.0))
                val perX = size.width / area.width
                val perY = size.height / area.height
                var ring = step
                var count = 0
                while (ring <= farthest && count++ < 100) {
                    val wide = (ring * perX).toFloat()
                    val tall = (ring * perY).toFloat()
                    drawOval(colors.outlineVariant, Offset(origin.x - wide, origin.y - tall), Size(wide * 2, tall * 2), style = Stroke(1f))
                    label(ring, px(ring) + 2, py(0.0) + 2)
                    ring += step
                }
                for (i in 0 until 12) {
                    val angle = i * PI / 6
                    drawLine(colors.outlineVariant, origin, Offset(px(farthest * cos(angle)), py(farthest * sin(angle))))
                }
            } else {
                val xStep = spacing(tab.xStep, area.width, 6)
                var x = ceil(area.xMin / xStep) * xStep
                while (x <= area.xMax) {
                    drawLine(colors.outlineVariant, Offset(px(x), 0f), Offset(px(x), size.height))
                    label(x, px(x) + 2, py(0.0) + 2)
                    x += xStep
                }
                // With a fixed ratio an automatic y step matches x, so the grid stays regular.
                val yStep = if (tab.yStep == null && tab.ratio != null) xStep else spacing(tab.yStep, area.height, 8)
                var y = ceil(area.yMin / yStep) * yStep
                while (y <= area.yMax) {
                    drawLine(colors.outlineVariant, Offset(0f, py(y)), Offset(size.width, py(y)))
                    if (abs(y) > yStep / 2) label(y, px(0.0) + 4, py(y))
                    y += yStep
                }
            }
            drawLine(colors.onSurface, Offset(px(0.0), 0f), Offset(px(0.0), size.height), strokeWidth = 3f)
            drawLine(colors.onSurface, Offset(0f, py(0.0)), Offset(size.width, py(0.0)), strokeWidth = 3f)

            if (shaded != null) {
                val shade = Path()
                val from = areaFrom
                val to = areaTo
                if (polar) shade.moveTo(px(0.0), py(0.0)) else shade.moveTo(px(from), py(0.0))
                val f = if (polar) radial(shaded) else shaded.f
                for (i in 0..300) {
                    val at = from + (to - from) * i / 300
                    val value = f(at)
                    if (!value.isFinite()) continue
                    if (polar) shade.lineTo(px(value * cos(at)), py(value * sin(at))) else shade.lineTo(px(at), py(value))
                }
                if (!polar) shade.lineTo(px(to), py(0.0))
                shade.close()
                drawPath(shade, shaded.color.copy(alpha = 0.3f))
            }

            val dashes = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
            plots.forEach { plot ->
                val changes = tab.transforms.filter { it.target == plot.index }
                val move = if (changes.isEmpty()) null else Transforms.mapper(changes, GraphPoint(0.0, 0.0))
                // The original stays faintly visible behind its transformed copy.
                val fade = if (move == null) 1f else 0.35f
                val path = Path()
                val segments = if (polar) GraphMath.polar(tab.thetaFrom, tab.thetaTo, f = radial(plot))
                else GraphMath.segments(area, f = plot.f)
                segments.forEach { segment ->
                    path.moveTo(px(segment.first().x), py(segment.first().y))
                    segment.drop(1).forEach { path.lineTo(px(it.x), py(it.y)) }
                }
                val relation = plot.relation
                if (relation != Relation.EQUAL) {
                    val shade = Path()
                    // Outside a radial curve is everything except its inside.
                    if (polar && relation.above) {
                        shade.fillType = PathFillType.EvenOdd
                        shade.addRect(Rect(0f, 0f, size.width, size.height))
                    }
                    segments.forEach { segment ->
                        val first = segment.first()
                        if (polar) {
                            shade.moveTo(px(0.0), py(0.0))
                            segment.forEach { shade.lineTo(px(it.x), py(it.y)) }
                        } else {
                            // Between the curve and the top or bottom edge.
                            val edge = if (relation.above) 0f else size.height
                            shade.moveTo(px(first.x), py(first.y))
                            segment.forEach { shade.lineTo(px(it.x), py(it.y)) }
                            shade.lineTo(px(segment.last().x), edge)
                            shade.lineTo(px(first.x), edge)
                        }
                        shade.close()
                    }
                    drawPath(shade, plot.color.copy(alpha = 0.18f * fade))
                }
                // A dashed line means the curve itself is not part of the answer.
                drawPath(
                    path, plot.color.copy(alpha = fade),
                    style = Stroke(width = 2.5.dp.toPx(), pathEffect = if (relation.strict) dashes else null),
                )
                if (move != null) {
                    val source = if (polar) segments
                    else GraphMath.segments(Transforms.preimage(move, area), 1600, plot.f)
                    val copy = Path()
                    source.forEach { segment ->
                        segment.forEachIndexed { i, point ->
                            val moved = move(GraphPoint(point.x, point.y))
                            if (i == 0) copy.moveTo(px(moved.x), py(moved.y)) else copy.lineTo(px(moved.x), py(moved.y))
                        }
                    }
                    drawPath(
                        copy, plot.color,
                        style = Stroke(width = 2.5.dp.toPx(), pathEffect = if (relation.strict) dashes else null),
                    )
                }
            }

            // Equations in x and y: sampled on a grid the size of a few finger-widths per cell.
            curves.forEach { curve ->
                val cellPx = 6.dp.toPx()
                val grid = ImplicitGrid.sample(
                    curve.f, area.xMin, area.xMax, area.yMin, area.yMax,
                    (size.width / cellPx).toInt().coerceIn(20, 160), (size.height / cellPx).toInt().coerceIn(20, 200),
                )
                if (curve.relation != Relation.EQUAL) {
                    val inside = grid.region(curve.relation)
                    val w = size.width / grid.nx
                    val h = size.height / grid.ny
                    inside.forEachIndexed { cell, on ->
                        if (on) {
                            val i = cell % grid.nx
                            val j = cell / grid.nx
                            // Row j counts up from the bottom of the view.
                            drawRect(curve.color.copy(alpha = 0.18f), Offset(i * w, size.height - (j + 1) * h), Size(w + 0.7f, h + 0.7f))
                        }
                    }
                }
                val outline = Path()
                grid.pieces().forEach {
                    outline.moveTo(px(it.x1), py(it.y1))
                    outline.lineTo(px(it.x2), py(it.y2))
                }
                drawPath(
                    outline, curve.color,
                    style = Stroke(width = 2.5.dp.toPx(), pathEffect = if (curve.relation.strict) dashes else null),
                )
            }

            /** Dots with their names; points outside the view are left out. */
            fun dots(points: List<GraphPoint>, names: List<String>, mark: String, color: Color, which: (Int) -> Boolean) {
                points.forEachIndexed { i, point ->
                    if (!which(i)) return@forEachIndexed
                    if (point.x < area.xMin || point.x > area.xMax || point.y < area.yMin || point.y > area.yMax) {
                        return@forEachIndexed
                    }
                    val at = Offset(px(point.x), py(point.y))
                    drawCircle(color, 5.dp.toPx(), at)
                    val text = "${names[i]}$mark (${short(point.x)}, ${short(point.y)})"
                    val measured = measurer.measure(text, TextStyle(color = color, fontSize = 11.sp))
                    drawText(
                        measured,
                        topLeft = Offset(
                            (at.x + 6.dp.toPx()).coerceAtMost((size.width - measured.size.width).coerceAtLeast(0f)),
                            (at.y - measured.size.height - 2.dp.toPx()).coerceAtLeast(0f),
                        ),
                    )
                }
            }
            val moved = Transforms.points(tab.points, tab.transforms)
            val names = pointNames(tab.points)
            val changed = moved.indices.filter { !moved[it].sameSpot(tab.points[it]) }.toSet()
            dots(tab.points, names, "", colors.onSurface) { it !in changed }
            // The original of a moved point stays faintly visible.
            dots(tab.points, names, "", colors.onSurface.copy(alpha = 0.35f)) { it in changed }
            dots(moved, names, "′", colors.tertiary) { it in changed }

            trace?.let { at ->
                if (polar) {
                    drawLine(colors.primary, Offset(px(0.0), py(0.0)),
                        Offset(px(area.width * cos(at)), py(area.width * sin(at))), strokeWidth = 2f)
                } else {
                    drawLine(colors.primary, Offset(px(at), 0f), Offset(px(at), size.height), strokeWidth = 2f)
                }
                plots.forEach { plot ->
                    val value = if (polar) radial(plot)(at) else plot.f(at)
                    if (value.isFinite()) {
                        val point = if (polar) Offset(px(value * cos(at)), py(value * sin(at))) else Offset(px(at), py(value))
                        drawCircle(plot.color, 5.dp.toPx(), point)
                    }
                    val line = if (tangent) tangentAt(at, polar, if (polar) radial(plot) else plot.f) else null
                    if (line != null) {
                        // Not limited like px and py, which would bend a steep line.
                        fun screen(x: Double, y: Double) = Offset(
                            ((x - area.xMin) / area.width * size.width).toFloat(),
                            ((area.yMax - y) / area.height * size.height).toFloat(),
                        )
                        val reach = hypot(area.width, area.height) / hypot(line.dx, line.dy)
                        drawLine(
                            plot.color,
                            screen(line.x - line.dx * reach, line.y - line.dy * reach),
                            screen(line.x + line.dx * reach, line.y + line.dy * reach),
                            strokeWidth = 1.5.dp.toPx(),
                        )
                    }
                }
                // Labels beside the points, moved down where they would cover each other.
                val placed = mutableListOf<Rect>()
                val pad = 4.dp.toPx()
                val onFunctions = plots.mapNotNull { plot ->
                    val value = if (polar) radial(plot)(at) else plot.f(at)
                    if (!value.isFinite()) return@mapNotNull null
                    val x = if (polar) value * cos(at) else at
                    val y = if (polar) value * sin(at) else value
                    val outside = x < area.xMin || x > area.xMax || y < area.yMin || y > area.yMax
                    if (outside) {
                        null
                    } else {
                        val line = if (tangent) tangentAt(at, polar, if (polar) radial(plot) else plot.f) else null
                        TraceLabel(
                            plot.name, plot.color, Offset(px(x), py(y)),
                            if (polar) ": (θ=${short(at * unit)}, r=${short(value)})" else ": (${short(at)}, ${short(value)})",
                            if (tangent) "tan: ${line?.describe() ?: "none here"}" else null,
                        )
                    }
                }
                // Equations in x and y meet the traced line wherever F(x, y) changes sign.
                val onCurves = if (polar) emptyList() else curves.flatMap { curve ->
                    ImplicitTrace.along(curve.f, at, area.yMin, area.yMax).map { y ->
                        TraceLabel(curve.name, curve.color, Offset(px(at), py(y)), ": (${short(at)}, ${short(y)})", null)
                    }
                }
                onCurves.forEach { drawCircle(it.color, 5.dp.toPx(), it.point) }
                (onFunctions + onCurves).sortedBy { it.point.y }.forEach { item ->
                    val point = item.point
                    val label = buildAnnotatedString {
                        withStyle(SpanStyle(color = item.color, fontWeight = FontWeight.Bold)) {
                            append(item.name)
                        }
                        append(item.text)
                        item.tangent?.let { append("\n$it") }
                    }
                    val measured = measurer.measure(label, TextStyle(color = colors.onSurface, fontSize = 12.sp))
                    val width = measured.size.width + pad * 2
                    val height = measured.size.height + pad * 2
                    val right = point.x + 10.dp.toPx()
                    val left = (if (right + width <= size.width) right else point.x - 10.dp.toPx() - width)
                        .coerceIn(0f, (size.width - width).coerceAtLeast(0f))
                    var box = Rect(Offset(left, (point.y - height / 2).coerceAtLeast(0f)), Size(width, height))
                    repeat(onFunctions.size + onCurves.size) {
                        placed.firstOrNull { it.overlaps(box) }?.let { other -> box = box.translate(0f, other.bottom - box.top + 2f) }
                    }
                    if (box.bottom > size.height) box = box.translate(0f, size.height - box.bottom)
                    placed += box
                    drawRoundRect(colors.surface.copy(alpha = 0.92f), box.topLeft, box.size, CornerRadius(pad * 2))
                    drawRoundRect(item.color, box.topLeft, box.size, CornerRadius(pad * 2), style = Stroke(1.5.dp.toPx()))
                    drawText(measured, topLeft = Offset(box.left + pad, box.top + pad))
                }
            }
        }
        IconKey(R.drawable.ic_save, "Save as image", settings, Modifier.align(Alignment.TopEnd).padding(8.dp).size(42.dp)) {
            scope.launch {
                val saved = runCatching {
                    saveImage(context, layer.toImageBitmap().asAndroidBitmap(), tab.name)
                }.getOrDefault(false)
                val message = if (saved) "Saved to Pictures/Calculator" else "Could not save the image"
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
        Column(Modifier.align(Alignment.BottomStart).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            IconKey(R.drawable.ic_tangent, "Tangent line", settings, selected = tangent) { tangent = !tangent }
            IconKey(
                R.drawable.ic_area, "Area under a curve", settings,
                selected = shaded != null, enabled = plots.isNotEmpty(),
            ) { askArea = true }
        }
        Column(Modifier.align(Alignment.BottomEnd).padding(8.dp), horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val centreX = (view.xMin + view.xMax) / 2
            val centreY = (view.yMin + view.yMax) / 2
            IconKey(R.drawable.ic_zoom_in, "Zoom in", settings, enabled = !tab.lockZoom) {
                model.updateTab(tab.id) { it.copy(view = view.zoom(1.5, centreX, centreY)) }
            }
            IconKey(R.drawable.ic_zoom_out, "Zoom out", settings, enabled = !tab.lockZoom) {
                model.updateTab(tab.id) { it.copy(view = view.zoom(1 / 1.5, centreX, centreY)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconKey(
                        R.drawable.ic_lock, "Lock and centre the view", settings,
                        selected = tab.lockX || tab.lockY || tab.lockZoom,
                    ) { askLock = true }
                    // DRG: degrees, radians, gradians.
                    LabelKey(tab.angle.name, "Change angle unit", settings) {
                        val next = AngleMode.entries[(tab.angle.ordinal + 1) % AngleMode.entries.size]
                        model.updateTab(tab.id) { it.copy(angle = next) }
                    }
                }
                IconKey(R.drawable.ic_reset, "Reset view", settings) {
                    model.updateTab(tab.id) { it.copy(view = it.bounds) }
                    trace = null
                }
            }
        }
      }
        if (askLock) {
            LockDialog(tab, { askLock = false }) { next ->
                model.updateTab(tab.id) { next }
                askLock = false
            }
        }
        if (askArea && plots.isNotEmpty()) {
            AreaDialog(
                plots.map { it.index }, polar, if (polar) unit else 1.0,
                shaded?.let { AreaChoice(it.index, areaFrom, areaTo) }, { askArea = false },
            ) { choice ->
                areaPlot = choice?.plot ?: -1
                if (choice != null) {
                    areaFrom = choice.from
                    areaTo = choice.to
                }
                askArea = false
            }
        }
        if (tab.sliders.isNotEmpty()) {
            Sliders(tab.sliders, slidersOpen, { model.setStatPref(slidersKey, if (slidersOpen) "0" else "1") }) { next ->
                model.updateTab(tab.id) { current ->
                    current.copy(sliders = current.sliders.map { if (it.name == next.name) next else it })
                }
            }
        }
        areaText?.let { Sideways(Modifier.fillMaxWidth()) { Text(it, style = MaterialTheme.typography.labelLarge, maxLines = 1) } }
    }
}

/** A point on a curve and the direction the curve is heading there. */
private class Tangent(val x: Double, val y: Double, val dx: Double, val dy: Double) {
    fun describe(): String {
        if (abs(dx) < 1e-9 * abs(dy)) return "x = ${short(x)}"
        val slope = dy / dx
        val start = y - slope * x
        val sign = if (start < 0) "−" else "+"
        return "y = ${short(slope)}x $sign ${short(abs(start))}"
    }
}

/** [at] is x for y = f(x), or θ in radians for r = f(θ). Null where the curve has no tangent. */
private fun tangentAt(at: Double, polar: Boolean, f: (Double) -> Double): Tangent? = try {
    val value = f(at)
    val line = if (polar) {
        Tangent(
            value * cos(at), value * sin(at),
            Numerics.derivative(at) { f(it) * cos(it) }, Numerics.derivative(at) { f(it) * sin(it) },
        )
    } else {
        Tangent(at, value, 1.0, Numerics.derivative(at, f))
    }
    line.takeIf { value.isFinite() && (it.dx != 0.0 || it.dy != 0.0) }
} catch (_: CalcException) {
    null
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

/** The same keypad, ALPHA keyboard and editing as the calculator; each line is one function. */
@Composable
private fun FunctionEditor(
    model: AppViewModel,
    settings: Settings,
    tab: GraphTab,
    memories: Map<Char, Double>,
    named: Map<String, Double>,
    panelHeight: Dp,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val session = remember(tab.id) { model.graphSession(tab.id) }
    val state = tab.functions
    val polar = tab.type == GraphType.POLAR
    var reopen by remember { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    var changing by remember(tab.id) { mutableStateOf<Int?>(null) }
    var sliderDialog by remember(tab.id) { mutableStateOf(false) }
    var editedSlider by remember(tab.id) { mutableStateOf<GraphSlider?>(null) }
    val letters = graphLetters(tab, named)

    Box(modifier.padding(bottom = 4.dp)) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                state.lines.forEachIndexed { index, line ->
                    val active = index == state.active
                    val style = LineStyle.of(line.tag)
                    val name = lineName(style, index, polar)
                    val select = {
                        session.select(index, Cursor(emptyList(), line.editor.nodes.size))
                        reopen++
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(if (active) colors.surfaceContainerHigh else colors.surface)
                            .clickable { select() }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(12.dp).background(lineColor(style, index), CircleShape))
                        // Tapping the name changes it and the colour.
                        Text(
                            " $name: ",
                            Modifier.clickable { changing = index }.padding(vertical = 8.dp),
                            fontSize = 18.sp,
                        )
                        Sideways(Modifier.weight(1f)) {
                            MathView(
                                nodes = line.editor.nodes,
                                size = 24.sp,
                                color = colors.onSurface,
                                maxWidth = Float.POSITIVE_INFINITY,
                                cursor = if (active) line.editor.cursor else null,
                                cursorColor = colors.primary,
                                onTap = { cursor ->
                                    session.select(index, cursor)
                                    reopen++
                                },
                            )
                        }
                        TextButton(onClick = { session.removeLine(index) }) { Text("✕") }
                    }
                    val compiled = compile(line, memories, named, tab.angle, letters, leftNames(name, polar), polar)
                    compiled.error?.let {
                        Text(it, color = colors.error, style = MaterialTheme.typography.labelMedium)
                    }
                    compiled.note?.let {
                        Text(it, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
                    }
                }
                tab.sliders.forEach { slider ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Sideways(
                            Modifier.weight(1f).clickable {
                                editedSlider = slider
                                sliderDialog = true
                            }.padding(vertical = 10.dp),
                        ) {
                            Text(
                                "Slider ${slider.name} = ${short(slider.value)}   (${short(slider.min)} to " +
                                    "${short(slider.max)}, step ${short(slider.step)})",
                                maxLines = 1, softWrap = false,
                            )
                        }
                        TextButton(onClick = {
                            model.updateTab(tab.id) { current -> current.copy(sliders = current.sliders - slider) }
                        }) { Text("✕") }
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = {
                            editedSlider = null
                            sliderDialog = true
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("+ Slider") }
                    TextButton(onClick = { adding = true }, modifier = Modifier.weight(1f)) { Text("+ Function") }
                }
            }
            val panel = if (settings.systemKeyboard) Modifier else Modifier.height(settings.keypadPanel(panelHeight))
            EditorPanel(model, settings, session, if (polar) ScientificKeys.polar else ScientificKeys.graph, panel.fillMaxWidth())
        }
        if (settings.systemKeyboard) KeyboardCapture(reopen, session::type, session::backspace)
    }

    if (adding) {
        // An empty current line is reused; otherwise the new one goes right after it.
        val newIndex = if (state.line.editor.isEmpty) state.active else state.active + 1
        FunctionDialog(
            title = "Add a function",
            current = LineStyle(),
            defaultName = lineName(LineStyle(), newIndex, polar),
            autoColor = colorOf(newIndex),
            confirm = "Add",
            onDismiss = { adding = false },
        ) { style ->
            session.addLine(style.encode())
            adding = false
            reopen++
        }
    }
    changing?.let { index ->
        val current = LineStyle.of(state.lines.getOrNull(index)?.tag.orEmpty())
        FunctionDialog(
            title = "Function ${index + 1}",
            current = current,
            defaultName = lineName(LineStyle(), index, polar),
            autoColor = colorOf(index),
            confirm = "Save",
            onDismiss = { changing = null },
        ) { style ->
            session.setTag(index, style.encode())
            changing = null
        }
    }
    if (sliderDialog) {
        val edited = editedSlider
        SliderDialog(edited, tab.sliders.map { it.name }, { sliderDialog = false }) { slider ->
            model.updateTab(tab.id) { current ->
                val index = current.sliders.indexOfFirst { it.name == edited?.name }
                val next = current.sliders.toMutableList()
                if (index >= 0) next[index] = slider else next.add(slider)
                current.copy(sliders = next)
            }
            sliderDialog = false
        }
    }
}
