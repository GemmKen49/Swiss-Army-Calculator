package com.offline.calculator.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.graph.GraphMath
import com.offline.calculator.graph.GraphPoint
import com.offline.calculator.graph.GraphTab
import com.offline.calculator.graph.GraphType
import com.offline.calculator.graph.Relation
import com.offline.calculator.graph.TRANSFORM_POINTS
import com.offline.calculator.graph.TableKind
import com.offline.calculator.graph.Transform
import com.offline.calculator.graph.TransformKind
import com.offline.calculator.graph.Transforms
import com.offline.calculator.graph.pointTarget
import com.offline.calculator.graph.sameSpot
import com.offline.calculator.graph.Viewport
import com.offline.calculator.graph.lastCharacter
import com.offline.calculator.graph.pointNames
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Dropdown
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.SidewaysTable
import com.offline.calculator.ui.common.TableRow
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.hypot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val ZERO_COLOR = Color(0xFF43A047)
private val MINIMUM_COLOR = Color(0xFF1E88E5)
private val MAXIMUM_COLOR = Color(0xFFE53935)
private val CROSSING_COLOR = Color(0xFF8E24AA)

private fun number(text: String) = runCatching { ExpressionParser.evaluate(text) }.getOrNull()?.takeIf { it.isFinite() }

private fun cell(value: Double) = if (value.isFinite()) NumberFormat.format(value, 8) else "—"

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        isError = number(value) == null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        modifier = modifier,
    )
}

/** Adds, edits or removes one point. */
@Composable
private fun PointDialog(
    current: GraphPoint?,
    name: String,
    /** The names the other points have. */
    taken: List<String>,
    onDismiss: () -> Unit,
    onSave: (GraphPoint) -> Unit,
    onRemove: () -> Unit,
) {
    var x by remember { mutableStateOf(current?.let { NumberFormat.format(it.x, 12) }.orEmpty()) }
    var y by remember { mutableStateOf(current?.let { NumberFormat.format(it.y, 12) }.orEmpty()) }
    var label by remember { mutableStateOf(current?.label.orEmpty()) }
    val a = number(x)
    val b = number(y)
    val used = label.isNotEmpty() && label in taken
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Point $name") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("x", x, Modifier.weight(1f)) { x = it }
                    NumberField("y", y, Modifier.weight(1f)) { y = it }
                }
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = lastCharacter(it).trim() },
                    label = { Text("Label (one character, blank = automatic)") },
                    isError = used,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (used) Text("$label is already used by another point.", color = MaterialTheme.colorScheme.error)
                if (current != null) {
                    TextButton(onClick = onRemove) { Text("Remove point", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = a != null && b != null && !used, onClick = { if (a != null && b != null) onSave(GraphPoint(a, b, label)) }) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Shows the point dialog for [index], or for a new point when it is past the end of the list. */
@Composable
private fun EditPoint(model: AppViewModel, tab: GraphTab, index: Int, onClose: () -> Unit) {
    val names = pointNames(tab.points)
    PointDialog(
        tab.points.getOrNull(index), names.getOrElse(index) { "new" },
        names.filterIndexed { i, _ -> i != index }, onClose,
        onSave = { point ->
            model.updateTab(tab.id) { current ->
                val next = current.points.toMutableList()
                if (index in next.indices) next[index] = point else next.add(point)
                current.copy(points = next)
            }
            onClose()
        },
        onRemove = {
            model.updateTab(tab.id) { current ->
                current.copy(
                    points = current.points.filterIndexed { i, _ -> i != index },
                    transforms = Transforms.afterRemovingPoint(current.transforms, index),
                )
            }
            onClose()
        },
    )
}

private fun describe(transform: Transform, angle: AngleMode): String {
    fun at(x: Double, y: Double) = "(${short(x)}, ${short(y)})"
    return when (transform.kind) {
        TransformKind.MOVE_BY -> "Move by ${at(transform.a, transform.b)}"
        TransformKind.MOVE_TO -> "Move to ${at(transform.a, transform.b)}"
        TransformKind.SIZE -> "Resize ×${short(transform.a)} about ${at(transform.b, transform.c)}"
        TransformKind.ROTATE -> "Rotate ${short(transform.a * angle.perRadian)} ${angle.name} about ${at(transform.b, transform.c)}"
        else -> transform.kind.label
    }
}

@Composable
private fun TransformDialog(
    functions: List<Int>,
    pointNames: List<String>,
    variable: String,
    angle: AngleMode,
    onDismiss: () -> Unit,
    onSave: (Transform) -> Unit,
) {
    val targets = listOf(TRANSFORM_POINTS) + pointNames.indices.map { pointTarget(it) } + functions
    var target by remember { mutableIntStateOf(if (pointNames.isNotEmpty()) TRANSFORM_POINTS else functions.firstOrNull() ?: TRANSFORM_POINTS) }
    var kind by remember { mutableStateOf(TransformKind.MOVE_BY) }
    val quarter = when (angle) { AngleMode.DEG -> "90"; AngleMode.RAD -> "π÷2"; AngleMode.GRA -> "100" }
    var values by remember(kind) {
        mutableStateOf(
            when (kind) {
                TransformKind.SIZE -> listOf("2", "0", "0")
                TransformKind.ROTATE -> listOf(quarter, "0", "0")
                else -> listOf("0", "0", "0")
            },
        )
    }
    val numbers = kind.fields.indices.map { number(values[it]) }
    val ready = numbers.all { it != null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Transformation") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Apply to", style = MaterialTheme.typography.labelLarge)
                Dropdown(
                    targets, target,
                    {
                        when {
                            it == TRANSFORM_POINTS -> "All points"
                            it <= -2 -> "Point ${pointNames.getOrElse(-2 - it) { "?" }}"
                            else -> "$variable${it + 1}"
                        }
                    },
                    Modifier.fillMaxWidth(),
                ) { target = it }
                Text("Do", style = MaterialTheme.typography.labelLarge)
                Dropdown(TransformKind.entries, kind, { it.label }, Modifier.fillMaxWidth()) { kind = it }
                kind.fields.forEachIndexed { i, label ->
                    NumberField(label, values[i], Modifier.fillMaxWidth()) { text ->
                        values = values.toMutableList().also { it[i] = text }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = ready,
                onClick = {
                    val a = numbers.getOrNull(0) ?: 0.0
                    onSave(
                        Transform(
                            target, kind,
                            if (kind == TransformKind.ROTATE) a / angle.perRadian else a,
                            numbers.getOrNull(1) ?: 0.0,
                            numbers.getOrNull(2) ?: 0.0,
                        ),
                    )
                },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The points typed in by hand, and the transformations applied to them or to functions. */
@Composable
internal fun ShapesPage(model: AppViewModel, tab: GraphTab, plots: List<Plot>, modifier: Modifier) {
    val variable = if (tab.type == GraphType.POLAR) "r" else "y"
    var editing by remember(tab.id) { mutableStateOf<Int?>(null) }
    var adding by remember(tab.id) { mutableStateOf(false) }
    val moved = Transforms.points(tab.points, tab.transforms)
    val names = pointNames(tab.points)

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Section("Points") {
            if (tab.points.isEmpty()) Text("Points you add show as dots on the plot.")
            tab.points.forEachIndexed { index, point ->
                val copy = moved.getOrNull(index)?.takeIf { !it.sameSpot(point) }
                    ?.let { "  →  ${names[index]}′ (${short(it.x)}, ${short(it.y)})" }.orEmpty()
                Sideways(Modifier.fillMaxWidth().clickable { editing = index }.padding(vertical = 10.dp)) {
                    Text("${names[index]} (${short(point.x)}, ${short(point.y)})$copy", maxLines = 1, softWrap = false)
                }
            }
            TextButton(onClick = { editing = tab.points.size }, modifier = Modifier.fillMaxWidth()) { Text("+ Add point") }
        }
        Section("Transformations") {
            if (tab.transforms.isEmpty()) Text("Move, resize, rotate or flip. They apply in the order listed.")
            tab.transforms.forEachIndexed { index, transform ->
                val on = when {
                    transform.target == TRANSFORM_POINTS -> "All points"
                    transform.target <= -2 -> "Point ${names.getOrElse(-2 - transform.target) { "?" }}"
                    else -> "$variable${transform.target + 1}"
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Sideways(Modifier.weight(1f)) {
                        Text("$on: ${describe(transform, tab.angle)}", maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = {
                        model.updateTab(tab.id) { current ->
                            current.copy(transforms = current.transforms.filterIndexed { i, _ -> i != index })
                        }
                    }) { Text("✕") }
                }
            }
            TextButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Add transformation") }
        }
    }

    editing?.let { index -> EditPoint(model, tab, index) { editing = null } }
    if (adding) {
        TransformDialog(plots.map { it.index }, names, variable, tab.angle, { adding = false }) { transform ->
            model.updateTab(tab.id) { it.copy(transforms = it.transforms + transform) }
            adding = false
        }
    }
}

private class KeyRow(val color: Color, val text: String)

private class KeyGroup(val title: String, val color: Color?, val rows: List<KeyRow>)

/** Zeros, turning points and crossings of the functions in view. */
@Composable
internal fun KeyPointsPage(tab: GraphTab, plots: List<Plot>, modifier: Modifier) {
    val polar = tab.type == GraphType.POLAR
    val from = if (polar) tab.thetaFrom else tab.view.xMin
    val to = if (polar) tab.thetaTo else tab.view.xMax
    // Radial searches run in radians and are reported in the tab's unit.
    val unit = if (polar) tab.angle.perRadian else 1.0
    val groups by produceState<List<KeyGroup>?>(null, plots, from, to, unit) {
        value = null
        value = withContext(Dispatchers.Default) {
            val y = if (polar) "r" else "y"
            fun search(plot: Plot): (Double) -> Double = { value -> plot.f(value * unit) }
            fun at(x: Double, value: Double) =
                if (polar) "(θ=${short(x * unit)}, r=${short(value)})" else "(${short(x)}, ${short(value)})"
            fun row(color: Color, name: String, found: List<String>) =
                KeyRow(color, "$name: " + if (found.isEmpty()) "none" else found.joinToString())
            val functions = plots.map { plot ->
                val f = search(plot)
                KeyGroup(
                    "$y${plot.index + 1}", colorOf(plot.index),
                    listOf(
                        row(ZERO_COLOR, "$y = 0 at", GraphMath.roots(from, to, f = f).map { short(it * unit) }),
                        row(MINIMUM_COLOR, "Minimum", GraphMath.extrema(from, to, false, f = f).map { at(it.x, it.y) }),
                        row(MAXIMUM_COLOR, "Maximum", GraphMath.extrema(from, to, true, f = f).map { at(it.x, it.y) }),
                    ),
                )
            }
            val crossings = plots.indices.flatMap { i ->
                (i + 1 until plots.size).map { j ->
                    val found = GraphMath.intersections(from, to, search(plots[i]), search(plots[j]))
                    row(CROSSING_COLOR, "$y${plots[i].index + 1} and $y${plots[j].index + 1}", found.map { at(it.x, it.y) })
                }
            }
            if (crossings.isEmpty()) functions else functions + KeyGroup("Crossings", CROSSING_COLOR, crossings)
        }
    }
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (polar) "Searching θ from ${short(from * unit)} to ${short(to * unit)}."
            else "Searching x from ${short(from)} to ${short(to)}. Move or zoom the plot to change the range.",
            style = MaterialTheme.typography.labelMedium,
        )
        val found = groups
        if (found == null) Text("Calculating…") else if (found.isEmpty()) Text("Add a function first.")
        found?.forEach { group ->
            Section(group.title, group.color) {
                group.rows.forEach { line ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.padding(end = 8.dp).size(10.dp).background(line.color, CircleShape))
                        Sideways(Modifier.weight(1f)) { Text(line.text, maxLines = 1, softWrap = false) }
                    }
                }
            }
        }
    }
}

/** Whether [value] on the left side of [relation] satisfies it against [bound]. */
private fun holds(relation: Relation, value: Double, bound: Double) = when {
    relation.above -> if (relation.strict) value > bound else value >= bound
    else -> if (relation.strict) value < bound else value <= bound
}

/** The values table, followed by whichever extra tables were added. All of them lie sideways. */
@Composable
internal fun TablePage(model: AppViewModel, tab: GraphTab, plots: List<Plot>, modifier: Modifier) {
    var selected by rememberSaveable(tab.id) { mutableIntStateOf(0) }
    val polar = tab.type == GraphType.POLAR
    var startText by rememberSaveable(tab.id) { mutableStateOf(if (polar) "0" else "-5") }
    val polarStep = when (tab.angle) { AngleMode.DEG -> "30"; AngleMode.RAD -> "π÷6"; AngleMode.GRA -> "50" }
    var stepText by rememberSaveable(tab.id, tab.angle) { mutableStateOf(if (polar) polarStep else "1") }
    var count by rememberSaveable(tab.id) { mutableIntStateOf(21) }
    var editing by remember(tab.id) { mutableStateOf<Int?>(null) }
    var adding by remember(tab.id) { mutableStateOf(false) }

    val plot = plots.firstOrNull { it.index == selected } ?: plots.firstOrNull()
    val start = number(startText)
    val step = number(stepText)
    val variable = if (polar) "θ" else "x"
    val y = if (polar) "r" else "y"
    val xs = if (start == null || step == null) emptyList() else List(count) { start + step * it }
    val more = if (count < 500) ({ count += 20 }) else null

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NumberField("Start", startText, Modifier.weight(1f)) { startText = it }
            NumberField("Step", stepText, Modifier.weight(1f)) { stepText = it }
        }
        if (plots.size > 1 && plot != null) ChoiceRow(plots, plot, { "$y${it.index + 1}" }, { selected = it.index })
        Section("Values") {
            if (plot == null) {
                Text("Add a function first.", Modifier.padding(bottom = 8.dp))
            } else {
                val values = remember(plot, xs) { xs.map { plot.f(it) } }
                SidewaysTable(
                    listOf(
                        TableRow(variable, xs.map(::cell)),
                        TableRow("$y${plot.index + 1}", values.map(::cell), colorOf(plot.index)),
                    ),
                    onMore = more,
                )
            }
        }
        tab.tables.forEach { kind ->
            val remove: () -> Unit = { model.updateTab(tab.id) { it.copy(tables = it.tables - kind) } }
            Section(kind.label, onRemove = remove) {
                when (kind) {
                    TableKind.ALL_FUNCTIONS -> if (plots.isEmpty()) {
                        Text("Add a function first.", Modifier.padding(bottom = 8.dp))
                    } else {
                        val rows = remember(plots, xs) {
                            listOf(TableRow(variable, xs.map(::cell))) + plots.map { each ->
                                TableRow("$y${each.index + 1}", xs.map { cell(each.f(it)) }, colorOf(each.index))
                            }
                        }
                        SidewaysTable(rows, onMore = more)
                    }
                    TableKind.CHANGES -> if (plot == null) {
                        Text("Add a function first.", Modifier.padding(bottom = 8.dp))
                    } else {
                        val values = remember(plot, xs) { xs.map { plot.f(it) } }
                        val changes = values.indices.map { if (it == 0) Double.NaN else values[it] - values[it - 1] }
                        SidewaysTable(
                            listOf(
                                TableRow(variable, xs.map(::cell)),
                                TableRow("$y${plot.index + 1}", values.map(::cell), colorOf(plot.index)),
                                TableRow("Δ$y", changes.map(::cell)),
                                TableRow("Δ$y ÷ Δ$variable", changes.map { cell(it / (step ?: Double.NaN)) }),
                            ),
                            onMore = more,
                        )
                    }
                    TableKind.POINTS -> {
                        val moved = Transforms.points(tab.points, tab.transforms)
                        if (tab.points.isNotEmpty()) {
                            val own = pointNames(tab.points)
                            val changed = moved.indices.filter { !moved[it].sameSpot(tab.points[it]) }
                            val all = tab.points + changed.map { moved[it] }
                            val names = own + changed.map { "${own[it]}′" }
                            SidewaysTable(
                                listOf(
                                    TableRow("Point", names),
                                    TableRow("x", all.map { cell(it.x) }),
                                    TableRow("y", all.map { cell(it.y) }),
                                ),
                                // A transformed column opens the point it came from.
                                onColumn = { editing = it % tab.points.size },
                            )
                        }
                        TextButton(onClick = { editing = tab.points.size }) { Text("+ Add point") }
                    }
                    TableKind.CHECK -> {
                        val tested = plots.filter { it.relation != Relation.EQUAL }
                        if (tab.points.isEmpty() || tested.isEmpty()) {
                            Text("Needs a point and a function with >, <, ≤ or ≥.", Modifier.padding(bottom = 8.dp))
                        } else {
                            val rows = listOf(
                                TableRow("Point", pointNames(tab.points)),
                                TableRow("(x, y)", tab.points.map { "(${short(it.x)}, ${short(it.y)})" }),
                            ) + tested.map { each ->
                                TableRow(
                                    "$y${each.index + 1} ${each.relation.symbol}",
                                    tab.points.map { point ->
                                        var value = point.y
                                        var input = point.x
                                        if (polar) {
                                            // The point's own radius and angle, counted from where θ starts.
                                            val turn = 2 * PI
                                            val angle = atan2(point.y, point.x)
                                            input = (angle - turn * floor((angle - tab.thetaFrom) / turn)) * tab.angle.perRadian
                                            value = hypot(point.x, point.y)
                                        }
                                        val bound = each.f(input)
                                        if (!bound.isFinite()) "—" else if (holds(each.relation, value, bound)) "✓" else "✗"
                                    },
                                    colorOf(each.index),
                                )
                            }
                            SidewaysTable(rows)
                        }
                    }
                }
            }
        }
        if (tab.tables.size < TableKind.entries.size) {
            TextButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Add table") }
        }
    }

    editing?.let { index -> EditPoint(model, tab, index) { editing = null } }
    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text("Add table") },
            text = {
                Column {
                    TableKind.entries.filter { it !in tab.tables }.forEach { kind ->
                        Text(
                            kind.label,
                            Modifier.fillMaxWidth().clickable {
                                model.updateTab(tab.id) { it.copy(tables = it.tables + kind) }
                                adding = false
                            }.padding(vertical = 12.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { adding = false }) { Text("Cancel") } },
        )
    }
}

/** Stops the view moving or zooming by touch, and places its centre. */
@Composable
internal fun LockDialog(tab: GraphTab, onDismiss: () -> Unit, onApply: (GraphTab) -> Unit) {
    val view = tab.view
    val startX = remember { NumberFormat.format((view.xMin + view.xMax) / 2, 10) }
    val startY = remember { NumberFormat.format((view.yMin + view.yMax) / 2, 10) }
    var lockX by remember { mutableStateOf(tab.lockX) }
    var lockY by remember { mutableStateOf(tab.lockY) }
    var lockZoom by remember { mutableStateOf(tab.lockZoom) }
    var x by remember { mutableStateOf(startX) }
    var y by remember { mutableStateOf(startY) }
    val a = number(x)
    val b = number(y)

    @Composable
    fun Check(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = checked, onCheckedChange = onChange)
            Text(label)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Lock view") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Check("Lock sideways movement", lockX) { lockX = it }
                Check("Lock up and down movement", lockY) { lockY = it }
                Check("Lock zoom", lockZoom) { lockZoom = it }
                Text("Centre of the screen", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("x", x, Modifier.weight(1f)) { x = it }
                    NumberField("y", y, Modifier.weight(1f)) { y = it }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = a != null && b != null,
                onClick = {
                    if (a != null && b != null) {
                        // An untouched centre is left exactly where it is.
                        val moved = if (x == startX && y == startY) {
                            view
                        } else {
                            Viewport(a - view.width / 2, a + view.width / 2, b - view.height / 2, b + view.height / 2)
                        }
                        onApply(tab.copy(view = moved, lockX = lockX, lockY = lockY, lockZoom = lockZoom))
                    }
                },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
