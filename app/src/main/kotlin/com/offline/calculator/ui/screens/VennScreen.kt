package com.offline.calculator.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.R
import com.offline.calculator.data.Settings
import com.offline.calculator.graph.middleTruncate
import com.offline.calculator.ui.common.BrowserTabs
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.IconKey
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.phoneKeyboardOpen
import com.offline.calculator.ui.theme.Style
import com.offline.calculator.venn.VennLayout
import com.offline.calculator.venn.VennSets
import com.offline.calculator.venn.VennText
import kotlin.math.PI
import kotlin.math.min

private const val DEFAULT_NAMES = "ABCD"
private const val NAME_MAX = 12

// The diagram sits in a unit square. The box around it reaches a little beyond, and has a band
// underneath for the elements that belong to no set.
private const val LEFT = -0.04
private const val RIGHT = 1.04
private const val TOP = -0.04
private const val BOTTOM = 1.26
private const val STRIP_TOP = 1.05
private const val CENTRE_V = 0.61

/** How many pixels one unit of the diagram is, before zooming. */
private fun unitOf(width: Float, height: Float) = min(width, height / 1.32f) * 0.95f

private fun listText(elements: List<String>) = if (elements.isEmpty()) "∅" else elements.joinToString(", ", "{", "}")

/** The Venn tabs and what each holds, kept with the other saved settings so they survive closing the app. */
private class VennBook(private val model: AppViewModel) {
    val ids: List<Int> get() = model.statPref("venn.tabs").split(',').mapNotNull { it.toIntOrNull() }

    val active: Int
        get() {
            val all = ids
            val saved = model.statPref("venn.active").toIntOrNull()
            return if (saved != null && saved in all) saved else all.firstOrNull() ?: -1
        }

    fun name(id: Int) = model.statPref("venn.$id.name", "Venn")
    fun configured(id: Int) = model.statPref("venn.$id.done") == "1"
    fun count(id: Int) = (model.statPref("venn.$id.count", "3").toIntOrNull() ?: 3).coerceIn(2, VennSets.MAX_SETS)

    /** Names for all four possible sets; only the first [count] are used. */
    fun names(id: Int): List<String> {
        // One saved value per set: the saving code drops line breaks, so a joined list merged into one name.
        return List(VennSets.MAX_SETS) { i -> model.statPref("venn.$id.name.$i").takeIf { it.isNotBlank() } ?: DEFAULT_NAMES[i].toString() }
    }

    fun text(id: Int, index: Int) = model.statPref("venn.$id.text.$index")
    fun none(id: Int) = model.statPref("venn.$id.none")
    fun hasContent(id: Int) = (0 until VennSets.MAX_SETS).any { text(id, it).isNotBlank() } || none(id).isNotBlank()

    fun select(id: Int) = model.setStatPref("venn.active", id.toString())

    fun add() {
        val all = ids
        val used = all.map { name(it) }
        var n = 1
        while ("Venn $n" in used) n++
        val id = (model.statPref("venn.next", "1").toIntOrNull() ?: 1).coerceAtLeast((all.maxOrNull() ?: 0) + 1)
        model.setStatPref("venn.next", (id + 1).toString())
        model.setStatPref("venn.$id.name", "Venn $n")
        model.setStatPref("venn.tabs", (all + id).joinToString(","))
        model.setStatPref("venn.active", id.toString())
    }

    fun close(id: Int) {
        val all = ids
        val rest = all - id
        model.removeStatPrefs("venn.$id.")
        if (rest.isEmpty()) {
            model.setStatPref("venn.tabs", "")
            add()
        } else {
            val wasActive = active == id
            model.setStatPref("venn.tabs", rest.joinToString(","))
            if (wasActive) model.setStatPref("venn.active", rest[(all.indexOf(id) - 1).coerceAtLeast(0)].toString())
        }
    }

    fun configure(id: Int, name: String, count: Int, names: List<String>) {
        model.setStatPref("venn.$id.name", name)
        model.setStatPref("venn.$id.count", count.toString())
        names.forEachIndexed { i, each -> model.setStatPref("venn.$id.name.$i", each) }
        model.setStatPref("venn.$id.done", "1")
    }
}

/** Venn diagrams in browser-style tabs. A new tab asks for its sets first. */
@Composable
fun VennScreen(model: AppViewModel, settings: Settings) {
    val book = remember(model) { VennBook(model) }
    val ids = book.ids
    LaunchedEffect(ids.isEmpty()) { if (book.ids.isEmpty()) book.add() }
    if (ids.isEmpty()) return
    val active = book.active
    var closing by remember { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxSize()) {
        BrowserTabs(
            ids.map { middleTruncate(book.name(it)) }, ids.indexOf(active),
            onSelect = { book.select(ids[it]) },
            onClose = { which ->
                val id = ids[which]
                if (book.hasContent(id)) closing = id else book.close(id)
            },
            onAdd = { book.add() },
        )
        key(active) {
            var editing by remember { mutableStateOf(false) }
            val created = book.configured(active)
            if (!created || editing) {
                VennSetup(book, active, creating = !created, onDone = { editing = false })
            } else {
                VennPage(model, settings, book, active, onSetup = { editing = true })
            }
        }
    }
    closing?.let { id ->
        AlertDialog(
            onDismissRequest = { closing = null },
            title = { Text("Close \"${book.name(id)}\"?") },
            text = { Text("Its sets and settings will be deleted.") },
            confirmButton = { TextButton(onClick = { book.close(id); closing = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { closing = null }) { Text("Cancel") } },
        )
    }
}

/** How many sets there are and what each is called. */
@Composable
private fun VennSetup(book: VennBook, id: Int, creating: Boolean, onDone: () -> Unit) {
    var name by remember(id) { mutableStateOf(book.name(id)) }
    var count by remember(id) { mutableIntStateOf(book.count(id)) }
    val names = remember(id) { mutableStateListOf(*book.names(id).toTypedArray()) }
    UnfocusWhen(!phoneKeyboardOpen())

    val cleaned = List(count) { names[it].trim().ifEmpty { DEFAULT_NAMES[it].toString() } }
    val problem = if (cleaned.map { it.lowercase() }.toSet().size < count) "Every set needs a different name." else null

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(if (creating) "New Venn diagram" else "Venn diagram setup", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            name, { name = it.take(40) }, Modifier.fillMaxWidth(),
            label = { Text("Name") }, singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        )
        Text("Number of sets", style = MaterialTheme.typography.labelLarge)
        ChoiceRow((2..VennSets.MAX_SETS).toList(), count, { "$it" }, { count = it })
        repeat(count) { i ->
            OutlinedTextField(
                names[i], { names[i] = it.take(NAME_MAX) }, Modifier.fillMaxWidth(),
                label = { Text("Set ${i + 1} name") }, singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            )
        }
        if (problem != null) Text(problem, color = MaterialTheme.colorScheme.error)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = problem == null,
                onClick = {
                    book.configure(id, name.trim().ifEmpty { book.name(id) }, count, List(VennSets.MAX_SETS) { i ->
                        if (i < count) cleaned[i] else names[i].trim().ifEmpty { DEFAULT_NAMES[i].toString() }
                    })
                    onDone()
                },
            ) { Text(if (creating) "Create" else "Apply") }
            if (!creating) TextButton(onClick = onDone) { Text("Cancel") }
        }
    }
}

private enum class VennView(val label: String) { DIAGRAM("Diagram"), SETS("Sets"), RESULTS("Results") }

/** The sets of one tab. The diagram fills the space like the graph; the sets and results have their own pills. */
@Composable
private fun VennPage(model: AppViewModel, settings: Settings, book: VennBook, id: Int, onSetup: () -> Unit) {
    val count = book.count(id)
    val names = book.names(id).take(count)
    val texts = List(count) { book.text(id, it) }
    val noneText = book.none(id)
    val sets = remember(names, texts, noneText) { VennSets(names, texts.map(VennSets::parse), VennSets.parse(noneText)) }
    val shapes = remember(count) { VennLayout.shapes(count) }
    val anchors = remember(count) { VennLayout.anchors(shapes) }
    var picked by remember(count) { mutableIntStateOf(-1) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val view = VennView.entries.firstOrNull { it.name == model.statPref("venn.$id.view") } ?: VennView.DIAGRAM
    UnfocusWhen(!phoneKeyboardOpen())

    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChoiceRow(VennView.entries, view, { it.label }, { model.setStatPref("venn.$id.view", it.name) }, Modifier.weight(1f))
            TextButton(onClick = onSetup) { Text("Setup") }
        }
        when (view) {
            VennView.DIAGRAM -> {
                val style = TextStyle(color = colors.onSurface, fontSize = 13.sp)
                val bold = style.copy(fontWeight = FontWeight.Bold)
                Box(Modifier.weight(1f).fillMaxWidth().padding(top = 4.dp).clipToBounds()) {
                    Canvas(
                        Modifier.fillMaxSize().background(colors.surfaceContainerLowest)
                            .pointerInput(Unit) {
                                detectTransformGestures { centroid, pan, zoom, _ ->
                                    val next = (scale * zoom).coerceIn(0.6f, 12f)
                                    val factor = next / scale
                                    val middle = Offset(size.width / 2f, size.height / 2f)
                                    // The point under the fingers stays put while zooming.
                                    offset = centroid + pan - middle - (centroid - middle - offset) * factor
                                    scale = next
                                }
                            }
                            .pointerInput(count) {
                                detectTapGestures { at ->
                                    val unit = unitOf(size.width.toFloat(), size.height.toFloat()) * scale
                                    val u = (at.x - size.width / 2f - offset.x) / unit + 0.5
                                    val v = (at.y - size.height / 2f - offset.y) / unit + CENTRE_V
                                    // Inside the box but outside every set means "no set".
                                    picked = if (u < LEFT || u > RIGHT || v < TOP || v > BOTTOM) {
                                        -1
                                    } else {
                                        VennLayout.maskAt(shapes, u, v).let { if (it == picked) -1 else it }
                                    }
                                }
                            },
                    ) {
                        val unit = unitOf(size.width, size.height) * scale
                        fun sx(u: Double) = size.width / 2f + ((u - 0.5) * unit).toFloat() + offset.x
                        fun sy(v: Double) = size.height / 2f + ((v - CENTRE_V) * unit).toFloat() + offset.y

                        // The box around everything, with the "no set" band along its bottom.
                        val boxTopLeft = Offset(sx(LEFT), sy(TOP))
                        val boxSize = Size(((RIGHT - LEFT) * unit).toFloat(), ((BOTTOM - TOP) * unit).toFloat())
                        drawRoundRect(colors.surfaceContainerLow, boxTopLeft, boxSize, CornerRadius(12.dp.toPx()))
                        drawRoundRect(
                            if (picked == 0) colors.primary else colors.outline, boxTopLeft, boxSize, CornerRadius(12.dp.toPx()),
                            style = Stroke(if (picked == 0) 3.dp.toPx() else 1.5.dp.toPx()),
                        )
                        drawLine(colors.outlineVariant, Offset(boxTopLeft.x, sy(STRIP_TOP)), Offset(boxTopLeft.x + boxSize.width, sy(STRIP_TOP)), 1.dp.toPx())

                        shapes.forEachIndexed { i, shape ->
                            val color = Style.graphColors[i % Style.graphColors.size]
                            val outline = Path()
                            for (step in 0..72) {
                                val (x, y) = shape.at(2 * PI * step / 72)
                                if (step == 0) outline.moveTo(sx(x), sy(y)) else outline.lineTo(sx(x), sy(y))
                            }
                            outline.close()
                            drawPath(outline, color.copy(alpha = 0.2f))
                            drawPath(outline, color, style = Stroke(2.dp.toPx()))
                            // The set's name beside the outline, away from the middle.
                            val (nx, ny) = VennLayout.nameSpot(shape)
                            val name = measurer.measure(sets.names[i], bold.copy(color = color, fontSize = 18.sp))
                            val away = Offset((nx - 0.5).toFloat(), (ny - 0.5).toFloat()).let { it / (it.getDistance().takeIf { d -> d > 0f } ?: 1f) }
                            val spot = Offset(sx(nx), sy(ny)) + away * 16.dp.toPx() - Offset(name.size.width / 2f, name.size.height / 2f)
                            drawText(name, topLeft = spot)
                        }

                        val line = 15.dp.toPx()
                        val charWidth = 7.dp.toPx()
                        anchors.forEach { (mask, anchor) ->
                            val centre = Offset(sx(anchor.x), sy(anchor.y))
                            if (centre.x < -40f || centre.x > size.width + 40f || centre.y < -40f || centre.y > size.height + 40f) return@forEach
                            val elements = sets.region(mask)
                            val reach = (anchor.room * unit).toFloat()
                            if (mask == picked) {
                                drawCircle(colors.primary, minOf(reach, 28.dp.toPx()) + 4.dp.toPx(), centre, style = Stroke(2.dp.toPx()))
                            }
                            if (elements.isEmpty()) return@forEach
                            // The count always shows; the elements join it once there is room for them.
                            val rows = mutableListOf(elements.size.toString())
                            val fit = ((reach * 2 - line) / line).toInt().coerceAtMost(8)
                            if (fit >= 1 && reach > 30.dp.toPx()) {
                                rows += VennText.pack(elements, ((reach * 2) / charWidth).toInt(), fit)
                            }
                            var y = centre.y - rows.size * line / 2
                            rows.forEachIndexed { index, row ->
                                val measured = measurer.measure(row, if (index == 0) bold else style)
                                drawText(measured, topLeft = Offset(centre.x - measured.size.width / 2f, y))
                                y += line
                            }
                        }

                        // Elements in no set: a title, then as many as fit along the band.
                        val outside = sets.outside
                        val bandLeft = boxTopLeft.x + 8.dp.toPx()
                        val bandTop = sy(STRIP_TOP) + 4.dp.toPx()
                        val bandWidth = boxSize.width - 16.dp.toPx()
                        val bandHeight = (BOTTOM - STRIP_TOP).toFloat() * unit - 8.dp.toPx()
                        val bandRows = mutableListOf(if (outside.isEmpty()) "No set" else "No set (${outside.size})")
                        val bandLines = (bandHeight / line).toInt() - 1
                        val bandChars = (bandWidth / charWidth).toInt()
                        if (outside.isNotEmpty() && bandLines >= 1 && bandChars >= 8) {
                            bandRows += VennText.pack(outside, bandChars, bandLines.coerceAtMost(6))
                        }
                        bandRows.forEachIndexed { index, row ->
                            val measured = measurer.measure(row, if (index == 0) bold else style)
                            drawText(measured, topLeft = Offset(bandLeft, bandTop + index * line))
                        }
                    }
                    IconKey(R.drawable.ic_reset, "Reset the view", settings, Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                        scale = 1f
                        offset = Offset.Zero
                    }
                    if (picked >= 0) {
                        val elements = sets.region(picked)
                        Surface(
                            Modifier.align(Alignment.BottomStart).padding(8.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = colors.surfaceContainerHigh,
                            shadowElevation = 4.dp,
                        ) {
                            Sideways(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text("${sets.describe(picked)} (${elements.size}): ${listText(elements)}", maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
            VennView.SETS -> Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                names.forEachIndexed { i, name ->
                    OutlinedTextField(
                        value = texts[i],
                        onValueChange = { model.setStatPref("venn.$id.text.$i", it.take(3000)) },
                        label = { Text("$name  (${sets.elements[i].size})") },
                        placeholder = { Text("1, 2, 3") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                OutlinedTextField(
                    value = noneText,
                    onValueChange = { model.setStatPref("venn.$id.none", it.take(3000)) },
                    label = { Text("No set  (${sets.outside.size})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            VennView.RESULTS -> Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sets.results().forEach { (label, elements) ->
                    Sideways(Modifier.fillMaxWidth()) {
                        Text("$label = ${listText(elements)}  (${elements.size})", maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}
