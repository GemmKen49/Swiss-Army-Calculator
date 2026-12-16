package com.offline.calculator.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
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
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
import com.offline.calculator.data.Settings
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.theme.Style
import com.offline.calculator.venn.VennLayout
import com.offline.calculator.venn.VennSets
import com.offline.calculator.venn.VennText
import kotlin.math.PI
import kotlin.math.min

private fun listText(elements: List<String>) = if (elements.isEmpty()) "∅" else elements.joinToString(", ", "{", "}")

/** Two to four sets of elements, drawn as a Venn diagram you can zoom and pan. */
@Composable
fun VennScreen(model: AppViewModel, settings: Settings) {
    val count = (model.statPref("venn.n", "3").toIntOrNull() ?: 3).coerceIn(2, VennSets.MAX_SETS)
    val letters = "ABCD".take(count).toList()
    val texts = letters.map { model.statPref("venn.$it") }
    val sets = remember(count, texts) { VennSets(letters, texts.map(VennSets::parse)) }
    val shapes = remember(count) { VennLayout.shapes(count) }
    val anchors = remember(count) { VennLayout.anchors(shapes) }
    var picked by remember(count) { mutableIntStateOf(-1) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            ChoiceRow(listOf(2, 3, 4), count, { "$it sets" }, { model.setStatPref("venn.n", it.toString()) }, Modifier.weight(1f))
            TextButton(onClick = { model.ask(Prompt.Menu(MenuKind.MODE), model.calculator) }) { Text("Mode") }
        }
        Section("Sets") {
            Text(
                "Type each set's elements separated by commas, e.g. 1, 2, 3 or red, blue.",
                style = MaterialTheme.typography.bodySmall,
            )
            letters.forEachIndexed { i, letter ->
                OutlinedTextField(
                    value = texts[i],
                    onValueChange = { model.setStatPref("venn.$letter", it.take(3000)) },
                    label = { Text("Set $letter  (${sets.elements[i].size})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                )
            }
        }

        val style = TextStyle(color = colors.onSurface, fontSize = 13.sp)
        val bold = style.copy(fontWeight = FontWeight.Bold)
        Canvas(
            Modifier.fillMaxWidth().height(380.dp).clipToBounds().background(colors.surfaceContainerLowest)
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
                        val unit = min(size.width, size.height) * 0.95f
                        val u = (at.x - size.width / 2f - offset.x) / (unit * scale) + 0.5
                        val v = (at.y - size.height / 2f - offset.y) / (unit * scale) + 0.5
                        val mask = VennLayout.maskAt(shapes, u, v)
                        picked = if (mask == 0 || mask == picked) -1 else mask
                    }
                },
        ) {
            val unit = min(size.width, size.height) * 0.95f
            fun sx(u: Double) = size.width / 2f + ((u - 0.5) * unit * scale).toFloat() + offset.x
            fun sy(v: Double) = size.height / 2f + ((v - 0.5) * unit * scale).toFloat() + offset.y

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
                val name = measurer.measure("${sets.letters[i]}", bold.copy(color = color, fontSize = 18.sp))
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
                val reach = (anchor.room * unit * scale).toFloat()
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
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Pinch to zoom, drag to pan, tap a region.", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { scale = 1f; offset = Offset.Zero }) { Text("Reset view") }
        }
        if (picked > 0) {
            val elements = sets.region(picked)
            Sideways(Modifier.fillMaxWidth()) {
                Text("${sets.describe(picked)} (${elements.size}): ${listText(elements)}", maxLines = 1, softWrap = false)
            }
        }
        Section("Results", startOpen = false) {
            sets.results().forEach { (label, elements) ->
                Sideways(Modifier.fillMaxWidth()) {
                    Text("$label = ${listText(elements)}  (${elements.size})", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}
