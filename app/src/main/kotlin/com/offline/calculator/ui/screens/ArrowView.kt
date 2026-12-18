package com.offline.calculator.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.graph.ArrowDiagram
import com.offline.calculator.graph.GraphTab
import com.offline.calculator.graph.Relation
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

private const val ROW_DP = 40
private const val TOP_DP = 32

/** Where the values put into an arrow diagram are saved for a plot. */
internal fun arrowDomainKey(tabId: Int) = "graph.arrow.$tabId"

private fun DrawScope.arrow(from: Offset, to: Offset, color: Color, width: Float, head: Float) {
    drawLine(color, from, to, strokeWidth = width)
    val angle = atan2(to.y - from.y, to.x - from.x)
    val spread = 0.45f
    drawLine(color, to, Offset(to.x - head * cos(angle - spread), to.y - head * sin(angle - spread)), width)
    drawLine(color, to, Offset(to.x - head * cos(angle + spread), to.y - head * sin(angle + spread)), width)
}

/** Two columns of values joined by arrows: what goes into each function and what comes out. */
@Composable
internal fun ArrowView(model: AppViewModel, tab: GraphTab, plots: List<Plot>, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val key = arrowDomainKey(tab.id)
    var text by rememberSaveable(tab.id) { mutableStateOf(model.statPref(key, ArrowDiagram.DEFAULT)) }
    var inSelected by rememberSaveable(tab.id) { mutableStateOf<Double?>(null) }
    var outSelected by rememberSaveable(tab.id) { mutableStateOf<Double?>(null) }

    val parsed = remember(text) { runCatching { ArrowDiagram.parseDomain(text) } }
    val domain = parsed.getOrNull().orEmpty()
    // Only y = f(x) lines have arrows; shaded inequalities and curves do not.
    val lines = plots.filter { it.relation == Relation.EQUAL }
    val skipped = plots.size - lines.size
    val maps = remember(domain, lines) { lines.map { ArrowDiagram.arrows(domain, it.f) } }
    val outputs = remember(maps) { ArrowDiagram.outputs(maps) }
    val rows = maxOf(domain.size, outputs.size, 1)
    val inPick = inSelected?.takeIf { it in domain }
    val outPick = outSelected?.takeIf { it in outputs }

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = text,
            onValueChange = {
                text = it.take(200)
                inSelected = null
                outSelected = null
                if (runCatching { ArrowDiagram.parseDomain(text) }.isSuccess) model.setStatPref(key, text.trim())
            },
            label = { Text("Values to put in") },
            supportingText = {
                Text(parsed.exceptionOrNull()?.let { it.message ?: "Check the values" }
                    ?: "A list like 1, 2, 5 or a range like -3..3 step 0.5")
            },
            isError = parsed.isFailure,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            modifier = Modifier.fillMaxWidth(),
        )
        if (parsed.isSuccess && lines.isEmpty()) {
            Text(
                "Add a function under Functions, such as y = x² or y = 2x + 1, to see its arrows.",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (parsed.isSuccess && lines.isNotEmpty()) {
            val plain = TextStyle(color = colors.onSurface, fontSize = 15.sp)
            val bold = TextStyle(color = colors.primary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            val label = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp)
            val outline = colors.outline
            val fill = colors.surfaceVariant.copy(alpha = 0.35f)

            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height((TOP_DP + ROW_DP * rows + 8).dp)
                    .pointerInput(domain, outputs) {
                        detectTapGestures { at ->
                            val rowPx = ROW_DP.dp.toPx()
                            val top = TOP_DP.dp.toPx()
                            val left = at.x < size.width / 2
                            val count = if (left) domain.size else outputs.size
                            val gap = (rows - count) * rowPx / 2
                            val index = floor((at.y - top - gap) / rowPx).toInt()
                            if (index !in 0 until count) return@detectTapGestures
                            if (left) {
                                val value = domain[index]
                                inSelected = if (inSelected == value) null else value
                                outSelected = null
                            } else {
                                val value = outputs[index]
                                outSelected = if (outSelected == value) null else value
                                inSelected = null
                            }
                        }
                    },
            ) {
                val rowPx = ROW_DP.dp.toPx()
                val top = TOP_DP.dp.toPx()
                val dotLeft = size.width * 0.34f
                val dotRight = size.width * 0.66f
                val pad = 6.dp.toPx()
                fun y(index: Int, count: Int) = top + (rows - count) * rowPx / 2 + (index + 0.5f) * rowPx

                // The two ovals that hold the values.
                for (side in 0..1) {
                    val x0 = if (side == 0) size.width * 0.04f else size.width * 0.60f
                    val topLeft = Offset(x0, top - pad)
                    val box = Size(size.width * 0.36f, rows * rowPx + pad * 2)
                    drawRoundRect(fill, topLeft, box, CornerRadius(28.dp.toPx()))
                    drawRoundRect(outline, topLeft, box, CornerRadius(28.dp.toPx()), style = Stroke(2f))
                    val name = measurer.measure(if (side == 0) "Input  x" else "Output  y", label)
                    drawText(name, topLeft = Offset(x0 + (box.width - name.size.width) / 2, 4.dp.toPx()))
                }

                // Arrows first, so the values sit on top of them.
                val dim = inPick != null || outPick != null
                lines.forEachIndexed { k, plot ->
                    maps[k].forEach { link ->
                        val from = Offset(dotLeft, y(domain.indexOf(link.from), domain.size))
                        val related = !dim || link.from == inPick || (link.to != null && link.to == outPick)
                        val color = plot.color.copy(alpha = if (related) 1f else 0.2f)
                        val width = if (related && dim) 4f else 2.5f
                        val end = link.to
                        if (end == null) {
                            // No value there: a short arrow that stops at a cross.
                            val stop = Offset(from.x + 26.dp.toPx(), from.y)
                            drawLine(color, from, stop, strokeWidth = width)
                            val c = 5.dp.toPx()
                            drawLine(color, Offset(stop.x - c, stop.y - c), Offset(stop.x + c, stop.y + c), width)
                            drawLine(color, Offset(stop.x - c, stop.y + c), Offset(stop.x + c, stop.y - c), width)
                        } else {
                            val to = Offset(dotRight - 4.dp.toPx(), y(outputs.indexOf(end), outputs.size))
                            arrow(from, to, color, width, 9.dp.toPx())
                        }
                    }
                }

                domain.forEachIndexed { i, value ->
                    val at = y(i, domain.size)
                    val picked = value == inPick
                    val shown = measurer.measure(short(value), if (picked) bold else plain)
                    drawCircle(if (picked) colors.primary else colors.onSurface, if (picked) 5.dp.toPx() else 3.dp.toPx(), Offset(dotLeft, at))
                    drawText(shown, topLeft = Offset(dotLeft - 10.dp.toPx() - shown.size.width, at - shown.size.height / 2f))
                }
                outputs.forEachIndexed { i, value ->
                    val at = y(i, outputs.size)
                    val picked = value == outPick
                    val shown = measurer.measure(short(value), if (picked) bold else plain)
                    drawCircle(if (picked) colors.primary else colors.onSurface, if (picked) 5.dp.toPx() else 3.dp.toPx(), Offset(dotRight, at))
                    drawText(shown, topLeft = Offset(dotRight + 10.dp.toPx(), at - shown.size.height / 2f))
                }
            }

            // What the tapped value does, in words.
            val reading = when {
                inPick != null -> lines.indices.joinToString("    ") { k ->
                    val end = maps[k].first { it.from == inPick }.to
                    "${lines[k].name}(${short(inPick)}) = ${end?.let(::short) ?: "undefined"}"
                }
                outPick != null -> lines.indices.joinToString("    ") { k ->
                    val from = maps[k].filter { it.to == outPick }.map { short(it.from) }
                    "${lines[k].name}: " + if (from.isEmpty()) "no input" else "x = " + from.joinToString(", ")
                }
                else -> "Tap a value to follow its arrows."
            }
            Text(reading, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)

            lines.forEachIndexed { k, plot ->
                val gaps = maps[k].filter { it.to == null }.map { short(it.from) }
                Text(
                    buildString {
                        append(plot.name).append(": ").append(ArrowDiagram.kind(maps[k]).label)
                        if (gaps.isNotEmpty()) append("  (no value at x = ").append(gaps.joinToString(", ")).append(")")
                    },
                    color = plot.color,
                    fontWeight = FontWeight.Medium,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (skipped > 0) {
                Text(
                    "Inequalities and curves such as x² + y² = 10 are not drawn here.",
                    color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
        }
    }
}
