package com.offline.calculator.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.offline.calculator.R
import com.offline.calculator.ui.common.IconKey
import com.offline.calculator.ui.common.LabelKey
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import com.offline.calculator.AppViewModel
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.trig.Identities
import com.offline.calculator.trig.IdentityCheck
import com.offline.calculator.trig.UnitCircle
import com.offline.calculator.trig.Verdict
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.phoneKeyboardOpen
import com.offline.calculator.ui.theme.Style
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

private enum class TrigPage(val label: String) { CIRCLE("Unit circle"), IDENTITIES("Identities"), CHECK("Check") }

private fun number(value: Double) = if (value.isNaN()) "undefined" else NumberFormat.format(value, 8)

/** A unit circle you can drag, a list of identities to try at your own angles, and a checker for ones you type. */
@Composable
fun TrigScreen(model: AppViewModel, settings: Settings) {
    val page = TrigPage.entries.firstOrNull { it.name == model.statPref("trig.page", "CIRCLE") } ?: TrigPage.CIRCLE
    // The boxes here use the phone keyboard; closing it lets go of the box that was being typed in.
    UnfocusWhen(!phoneKeyboardOpen())
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        ChoiceRow(TrigPage.entries, page, { it.label }, { model.setStatPref("trig.page", it.name) }, Modifier.fillMaxWidth())
        if (page == TrigPage.CIRCLE) {
            // The circle is a space to move around in, so this page does not scroll.
            CirclePage(model, settings, Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp))
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (page) {
                    TrigPage.IDENTITIES -> IdentitiesPage(model)
                    TrigPage.CHECK -> CheckPage(model)
                    TrigPage.CIRCLE -> Unit
                }
            }
        }
    }
}

private val specialAngles = listOf(0, 30, 45, 60, 90, 120, 135, 150, 180, 210, 225, 240, 270, 300, 315, 330)

/** A grid spacing of 1, 2 or 5 times a power of ten. */
private fun niceGrid(raw: Double): Double {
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
private fun CirclePage(model: AppViewModel, settings: Settings, modifier: Modifier) {
    val degrees = model.statPref("trig.deg", "30").toDoubleOrNull() ?: 30.0
    val inRadians = model.statPref("trig.unit", "DEG") == "RAD"
    // Degrees and radians each keep their own snap step, in the same box.
    val snapKey = if (inRadians) "trig.snapStep.RAD" else "trig.snapStep.DEG"
    val snapText = model.statPref(snapKey, if (inRadians) "" else model.statPref("trig.snapStep", ""))
    val lockSide = model.statPref("trig.lockX", "0") == "1"
    val lockUpDown = model.statPref("trig.lockY", "0") == "1"
    val lockZoom = model.statPref("trig.lockZ", "0") == "1"
    val tangent = model.statPref("trig.tangent", "0") == "1"
    val valuesOpen = model.statPref("trig.values", "0") == "1"
    val detailsOpen = model.statPref("trig.details", "1") == "1"
    fun setAngle(value: Double) = model.setStatPref("trig.deg", value.toString())

    fun shown(value: Double) = NumberFormat.format(if (inRadians) Math.toRadians(value) else value, 10)
    fun parse(text: String): Double? = try {
        ExpressionParser.evaluate(text).let { if (inRadians) Math.toDegrees(it) else it }
    } catch (e: CalcException) {
        null
    }

    var field by remember { mutableStateOf(shown(degrees)) }
    // The box follows the circle, unless it already says the same angle.
    LaunchedEffect(degrees, inRadians) {
        val typed = parse(field)
        if (typed == null || abs(typed - degrees) > 1e-9) field = shown(degrees)
    }
    // A step in the unit on screen; blank or unreadable means the handle moves freely.
    val snapStep = if (snapText.isBlank()) null else parse(snapText)?.takeIf { it > 1e-9 }
    val latestSnap by rememberUpdatedState(snapStep)
    val latestRadians by rememberUpdatedState(inRadians)

    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = field,
                onValueChange = { text ->
                    field = text
                    parse(text)?.let { setAngle(it) }
                },
                modifier = Modifier.weight(1.6f),
                label = { Text(if (inRadians) "Angle, e.g. π/6" else "Angle, e.g. 30") },
                leadingIcon = {
                    LabelKey(if (inRadians) "rad" else "deg", if (inRadians) "Radians, tap for degrees" else "Degrees, tap for radians", settings) {
                        model.setStatPref("trig.unit", if (inRadians) "DEG" else "RAD")
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            )
            OutlinedTextField(
                value = snapText,
                onValueChange = { model.setStatPref(snapKey, it.take(14)) },
                modifier = Modifier.weight(1f),
                label = { Text(if (inRadians) "Snap (rad)" else "Snap (deg)") },
                placeholder = { Text("free") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            )
        }

        val colors = MaterialTheme.colorScheme
        val cosColor = Style.graphColors[0]
        val sinColor = Style.graphColors[1]
        val tanColor = Style.graphColors[2]
        val measurer = rememberTextMeasurer()
        var zoom by remember { mutableStateOf(1f) }
        var panX by remember { mutableStateOf(0f) }
        var panY by remember { mutableStateOf(0f) }
        var askLock by remember { mutableStateOf(false) }
        val latestDegrees by rememberUpdatedState(degrees)
        val latestLocks by rememberUpdatedState(Triple(lockSide, lockUpDown, lockZoom))
        val density = LocalDensity.current

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            val boxWidth = with(density) { maxWidth.toPx() }
            val boxHeight = with(density) { maxHeight.toPx() }

            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val unit = min(w, h) * 0.34f
                        fun centre() = Offset(w / 2 + panX, h / 2 + panY)

                        fun handle(): Offset {
                            val r = Math.toRadians(latestDegrees)
                            return Offset(centre().x + unit * zoom * cos(r).toFloat(), centre().y - unit * zoom * sin(r).toFloat())
                        }

                        fun pick(at: Offset) {
                            var angle = Math.toDegrees(atan2((centre().y - at.y).toDouble(), (at.x - centre().x).toDouble()))
                            angle = UnitCircle.normalized(angle)
                            val step = latestSnap?.let { if (latestRadians) Math.toDegrees(it) else it }
                            angle = if (step != null) (angle / step).roundToInt() * step else (angle * 10).roundToInt() / 10.0
                            setAngle(UnitCircle.normalized(angle))
                        }

                        val (lockX, lockY, lockZ) = latestLocks
                        fun transform(focus: Offset, pan: Offset, zoomChange: Float) {
                            val z = if (lockZ) 1f else zoomChange
                            val next = (zoom * z).coerceIn(0.15f, 80f)
                            val factor = next / zoom
                            // The spot under the fingers stays put while zooming; a locked direction does not move.
                            val fx = if (lockX) centre().x else focus.x
                            val fy = if (lockY) centre().y else focus.y
                            val nx = fx + (centre().x - fx) * factor + (if (lockX) 0f else pan.x)
                            val ny = fy + (centre().y - fy) * factor + (if (lockY) 0f else pan.y)
                            zoom = next
                            panX = nx - w / 2
                            panY = ny - h / 2
                        }

                        // A finger that starts on the handle turns it round the circle; anywhere else it moves the view.
                        // Nothing else turns the hand, so a stray touch cannot spoil an angle.
                        val onHandle = (down.position - handle()).getDistance() < 32.dp.toPx()
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                transform(event.calculateCentroid(), event.calculatePan(), event.calculateZoom())
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            } else if (pressed.size == 1) {
                                val change = pressed[0]
                                val delta = change.positionChange()
                                if (onHandle) {
                                    pick(change.position)
                                    change.consume()
                                } else if (delta != Offset.Zero) {
                                    transform(change.position, delta, 1f)
                                    change.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                },
            ) {
                val unit = min(size.width, size.height) * 0.34f * zoom
                val centre = Offset(size.width / 2 + panX, size.height / 2 + panY)
                fun sx(x: Double) = centre.x + (x * unit).toFloat()
                fun sy(y: Double) = centre.y - (y * unit).toFloat()
                val faint = colors.outlineVariant
                val labelStyle = TextStyle(color = colors.onSurfaceVariant, fontSize = 10.sp)

                // Grid and axis numbers, spaced like the graph's.
                val step = niceGrid(44.dp.toPx() / unit.toDouble())
                val xMin = (0 - centre.x) / unit.toDouble()
                val xMax = (size.width - centre.x) / unit.toDouble()
                val yMax = centre.y / unit.toDouble()
                val yMin = (centre.y - size.height) / unit.toDouble()
                fun clean(v: Double) = if (abs(v) < step * 1e-9) 0.0 else v
                var k = ceil(xMin / step).toLong()
                var drawn = 0
                while (k * step <= xMax && drawn++ < 150) {
                    val x = clean(k * step)
                    val axis = x == 0.0
                    drawLine(if (axis) colors.onSurfaceVariant else faint, Offset(sx(x), 0f), Offset(sx(x), size.height), if (axis) 1.5.dp.toPx() else 1f)
                    if (!axis) {
                        val text = measurer.measure(NumberFormat.format(x, 6), labelStyle)
                        val top = sy(0.0).coerceIn(0f, (size.height - text.size.height).coerceAtLeast(0f))
                        drawText(text, topLeft = Offset(sx(x) + 2, top + 2))
                    }
                    k++
                }
                k = ceil(yMin / step).toLong()
                drawn = 0
                while (k * step <= yMax && drawn++ < 150) {
                    val y = clean(k * step)
                    val axis = y == 0.0
                    drawLine(if (axis) colors.onSurfaceVariant else faint, Offset(0f, sy(y)), Offset(size.width, sy(y)), if (axis) 1.5.dp.toPx() else 1f)
                    if (!axis) {
                        val text = measurer.measure(NumberFormat.format(y, 6), labelStyle)
                        val left = sx(0.0).coerceIn(0f, (size.width - text.size.width).coerceAtLeast(0f))
                        drawText(text, topLeft = Offset(left + 3, sy(y) + 1))
                    }
                    k++
                }

                drawCircle(colors.outline, unit, centre, style = Stroke(1.5.dp.toPx()))
                if (unit > 90.dp.toPx()) {
                    val small = labelStyle.copy(textAlign = TextAlign.Center)
                    specialAngles.forEach { a ->
                        val rr = Math.toRadians(a.toDouble())
                        val dx = cos(rr).toFloat()
                        val dy = -sin(rr).toFloat()
                        drawLine(
                            colors.outline,
                            Offset(centre.x + dx * (unit - 4.dp.toPx()), centre.y + dy * (unit - 4.dp.toPx())),
                            Offset(centre.x + dx * (unit + 4.dp.toPx()), centre.y + dy * (unit + 4.dp.toPx())),
                            1.dp.toPx(),
                        )
                        val label = measurer.measure("$a°\n${UnitCircle.radiansText(a.toDouble())}", small)
                        val at = Offset(centre.x + dx * (unit + 28.dp.toPx()), centre.y + dy * (unit + 28.dp.toPx()))
                        drawText(label, topLeft = Offset(at.x - label.size.width / 2f, at.y - label.size.height / 2f))
                    }
                }

                val normal = UnitCircle.normalized(degrees)
                val r = Math.toRadians(degrees)
                val point = Offset(centre.x + unit * cos(r).toFloat(), centre.y - unit * sin(r).toFloat())
                val foot = Offset(point.x, centre.y)
                if (tangent && abs(cos(r)) > 1e-9) {
                    // The tangent of the angle is the height where the hand, carried on, meets the line x = 1.
                    val height = tan(r).coerceIn(-1e4, 1e4)
                    val top = Offset(sx(1.0), sy(height))
                    val base = Offset(sx(1.0), centre.y)
                    drawLine(
                        tanColor.copy(alpha = 0.7f), point, top, 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                    )
                    drawLine(tanColor, base, top, 3.dp.toPx())
                    drawCircle(tanColor, 4.dp.toPx(), top)
                    if (abs(top.y - base.y) > 24.dp.toPx()) {
                        val text = measurer.measure("tan", TextStyle(color = tanColor, fontSize = 11.sp, fontWeight = FontWeight.Bold))
                        drawText(text, topLeft = Offset(base.x + 6.dp.toPx(), (base.y + top.y) / 2 - text.size.height / 2f))
                    }
                }
                drawLine(cosColor, centre, foot, 3.dp.toPx())
                drawLine(sinColor, foot, point, 3.dp.toPx())
                drawLine(colors.primary, centre, point, 2.dp.toPx())
                val arc = unit * 0.25f
                drawArc(
                    colors.primary, 0f, -normal.toFloat(), false,
                    Offset(centre.x - arc, centre.y - arc), Size(arc * 2, arc * 2), style = Stroke(2.dp.toPx()),
                )
                val tag = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                if (abs(point.x - centre.x) > 24.dp.toPx()) {
                    val text = measurer.measure("cos", tag.copy(color = cosColor))
                    val above = sin(r) < 0
                    drawText(text, topLeft = Offset((centre.x + foot.x) / 2 - text.size.width / 2f, if (above) centre.y - text.size.height - 2.dp.toPx() else centre.y + 2.dp.toPx()))
                }
                if (abs(point.y - centre.y) > 24.dp.toPx()) {
                    val text = measurer.measure("sin", tag.copy(color = sinColor))
                    val left = cos(r) < 0
                    drawText(text, topLeft = Offset(if (left) point.x - text.size.width - 4.dp.toPx() else point.x + 4.dp.toPx(), (centre.y + point.y) / 2 - text.size.height / 2f))
                }

                // The handle: a round button with a four-way arrow, always sitting on the circle.
                drawCircle(colors.primary, 15.dp.toPx(), point)
                val arm = 8.dp.toPx()
                val head = 3.5.dp.toPx()
                val ink = colors.onPrimary
                listOf(Offset(1f, 0f), Offset(-1f, 0f), Offset(0f, 1f), Offset(0f, -1f)).forEach { d ->
                    val tip = point + d * arm
                    val side = Offset(-d.y, d.x)
                    drawLine(ink, point, tip, 1.8.dp.toPx())
                    drawLine(ink, tip, tip - d * head + side * head, 1.8.dp.toPx())
                    drawLine(ink, tip, tip - d * head - side * head, 1.8.dp.toPx())
                }
            }

            Column(Modifier.align(Alignment.TopEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                IconKey(R.drawable.ic_lock, "Lock the view", settings, selected = lockSide || lockUpDown || lockZoom) { askLock = true }
                IconKey(R.drawable.ic_tangent, "Tangent line", settings, selected = tangent) {
                    model.setStatPref("trig.tangent", if (tangent) "0" else "1")
                }
                IconKey(R.drawable.ic_values, "Values", settings, selected = valuesOpen) {
                    model.setStatPref("trig.values", if (valuesOpen) "0" else "1")
                }
                IconKey(R.drawable.ic_reset, "Reset the view", settings) { zoom = 1f; panX = 0f; panY = 0f }
            }

            if (valuesOpen) {
                var x by remember { mutableStateOf(model.statPref("trig.vx", "24").toFloatOrNull() ?: 24f) }
                var y by remember { mutableStateOf(model.statPref("trig.vy", "24").toFloatOrNull() ?: 24f) }
                val values = UnitCircle.values(degrees)
                Surface(
                    Modifier.offset { IntOffset(x.roundToInt(), y.roundToInt()) }.widthIn(max = 270.dp),
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surfaceContainerHigh,
                    shadowElevation = 8.dp,
                ) {
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Row(
                            Modifier.fillMaxWidth().pointerInput(Unit) {
                                detectDragGestures(
                                    onDragEnd = {
                                        model.setStatPref("trig.vx", x.toString())
                                        model.setStatPref("trig.vy", y.toString())
                                    },
                                ) { change, drag ->
                                    change.consume()
                                    x = (x + drag.x).coerceIn(0f, (boxWidth - 120.dp.toPx()).coerceAtLeast(0f))
                                    y = (y + drag.y).coerceIn(0f, (boxHeight - 48.dp.toPx()).coerceAtLeast(0f))
                                }
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("⠿ Values", Modifier.weight(1f).padding(vertical = 10.dp), fontWeight = FontWeight.Bold)
                            Text(
                                "✕", Modifier.clickable { model.setStatPref("trig.values", "0") }.padding(horizontal = 10.dp, vertical = 10.dp),
                            )
                        }
                        values.forEach { v ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(v.name, Modifier.width(36.dp), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Sideways(Modifier.weight(1f)) { Text(v.exact ?: "—", maxLines = 1, softWrap = false, fontSize = 13.sp) }
                                Text(number(v.value), Modifier.padding(start = 6.dp), maxLines = 1, fontSize = 13.sp)
                            }
                        }
                        val cosExact = values[1].exact
                        val sinExact = values[0].exact
                        Sideways(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            Text(
                                if (cosExact != null && sinExact != null) "Point ($cosExact, $sinExact)"
                                else "Point (${number(values[1].value)}, ${number(values[0].value)})",
                                maxLines = 1, softWrap = false, fontSize = 13.sp,
                            )
                        }
                        if (tangent) {
                            Sideways(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp)) {
                                Text(
                                    "Tangent line x = 1, reaching y = ${number(values[2].value)}",
                                    maxLines = 1, softWrap = false, fontSize = 13.sp, color = tanColor,
                                )
                            }
                        } else {
                            Text("", Modifier.padding(bottom = 6.dp))
                        }
                    }
                }
            }
        }

        if (askLock) {
            var side by remember { mutableStateOf(lockSide) }
            var upDown by remember { mutableStateOf(lockUpDown) }
            var zoomed by remember { mutableStateOf(lockZoom) }

            @Composable
            fun Check(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
                Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = checked, onCheckedChange = onChange)
                    Text(label)
                }
            }
            AlertDialog(
                onDismissRequest = { askLock = false },
                title = { Text("Lock view") },
                text = {
                    Column {
                        Check("Lock sideways movement", side) { side = it }
                        Check("Lock up and down movement", upDown) { upDown = it }
                        Check("Lock zoom", zoomed) { zoomed = it }
                        Text("The handle still turns round the circle.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        model.setStatPref("trig.lockX", if (side) "1" else "0")
                        model.setStatPref("trig.lockY", if (upDown) "1" else "0")
                        model.setStatPref("trig.lockZ", if (zoomed) "1" else "0")
                        askLock = false
                    }) { Text("Apply") }
                },
                dismissButton = { TextButton(onClick = { askLock = false }) { Text("Cancel") } },
            )
        }

        Section("Details", isOpen = detailsOpen, onToggle = { model.setStatPref("trig.details", if (detailsOpen) "0" else "1") }) {
            Sideways(Modifier.fillMaxWidth()) {
                Text("${UnitCircle.degreesText(degrees)} = ${UnitCircle.radiansText(degrees)} rad", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            Sideways(Modifier.fillMaxWidth()) {
                Text(
                    "${UnitCircle.quadrant(degrees)}, reference angle ${UnitCircle.degreesText(UnitCircle.referenceAngle(degrees))}",
                    maxLines = 1, softWrap = false,
                )
            }
            Sideways(Modifier.fillMaxWidth()) {
                Text(
                    "Same direction as ${UnitCircle.degreesText(degrees - 360)} and ${UnitCircle.degreesText(degrees + 360)}",
                    maxLines = 1, softWrap = false,
                )
            }
            Text(
                "Turn the hand with the round handle or the angle box. Drag elsewhere to move the view, pinch to zoom.",
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun IdentitiesPage(model: AppViewModel) {
    val group = Identities.groups.firstOrNull { it == model.statPref("trig.group") } ?: Identities.groups.first()
    ChoiceRow(Identities.groups, group, { it }, { model.setStatPref("trig.group", it) }, Modifier.fillMaxWidth())
    val aText = model.statPref("trig.A", "30")
    val bText = model.statPref("trig.B", "20")
    val a = aText.toDoubleOrNull()
    val b = bText.toDoubleOrNull()
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            aText, { model.setStatPref("trig.A", it.take(14)) }, Modifier.weight(1f),
            label = { Text("A (degrees)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        )
        OutlinedTextField(
            bText, { model.setStatPref("trig.B", it.take(14)) }, Modifier.weight(1f),
            label = { Text("B (degrees)") }, singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        )
    }
    if (a == null || b == null) Text("Enter A and B as numbers to test the identities.", color = MaterialTheme.colorScheme.error)
    Identities.all.filter { it.group == group }.forEach { identity ->
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(identity.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Sideways(Modifier.fillMaxWidth()) { Text("${identity.left}  =  ${identity.right}", maxLines = 1, softWrap = false) }
                if (a != null && b != null) {
                    val result = Identities.compare(identity, a, b)
                    Sideways(Modifier.fillMaxWidth()) {
                        Text("Left ${number(result.left)}    Right ${number(result.right)}", maxLines = 1, softWrap = false)
                    }
                    val (text, color) = when (result.verdict) {
                        Verdict.HOLDS -> "✓ Equal" to MaterialTheme.colorScheme.primary
                        Verdict.FAILS -> "✗ Not equal" to MaterialTheme.colorScheme.error
                        Verdict.UNDEFINED -> "Undefined at these angles" to MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(text, color = color, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private val examples = listOf(
    "sin(2*x)" to "2*sin(x)*cos(x)",
    "cos(2*x)" to "1-2*sin(x)^2",
    "tan(x)" to "sin(x)/cos(x)",
    "sin(x)^2" to "1-cos(x)^2",
    "sin(x)+cos(x)" to "sin(x)",
)

@Composable
private fun CheckPage(model: AppViewModel) {
    val left = model.statPref("trig.L", examples[0].first)
    val right = model.statPref("trig.R", examples[0].second)
    val degrees = model.statPref("trig.cu", "DEG") == "DEG"
    Text("Type both sides using x for the angle. Multiply with *, powers with ^.", style = MaterialTheme.typography.bodySmall)
    ChoiceRow<Pair<String, String>?>(
        examples, examples.firstOrNull { it.first == left && it.second == right }, { "${it?.first} = ${it?.second}" },
        { pair -> pair?.let { model.setStatPref("trig.L", it.first); model.setStatPref("trig.R", it.second) } },
    )
    OutlinedTextField(
        left, { model.setStatPref("trig.L", it.take(200)) }, Modifier.fillMaxWidth(),
        label = { Text("Left side") }, singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
    )
    OutlinedTextField(
        right, { model.setStatPref("trig.R", it.take(200)) }, Modifier.fillMaxWidth(),
        label = { Text("Right side") }, singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
    )
    ChoiceRow(listOf(true, false), degrees, { if (it) "x in degrees" else "x in radians" }, { model.setStatPref("trig.cu", if (it) "DEG" else "RAD") })

    val outcome = remember(left, right, degrees) {
        try {
            IdentityCheck.run(left, right, degrees) to null
        } catch (e: CalcException) {
            null to e.message
        }
    }
    val result = outcome.first
    if (result == null) {
        Text(outcome.second ?: "Check the expressions", color = MaterialTheme.colorScheme.error)
        return
    }
    val failure = result.firstFailure
    when {
        result.tested == 0 -> Text("Could not test: both sides are undefined at every angle tried.", color = MaterialTheme.colorScheme.error)
        failure != null -> {
            Text("Not equal", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Sideways(Modifier.fillMaxWidth()) {
                Text("At x = ${number(failure.x)}: left ${number(failure.left)}, right ${number(failure.right)}", maxLines = 1, softWrap = false)
            }
        }
        else -> {
            Text("✓ Equal at all ${result.tested} angles tried", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text("A numerical check, not a proof.", style = MaterialTheme.typography.bodySmall)
        }
    }
    Section("Angles tried", startOpen = false) {
        result.samples.forEach { s ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(number(s.x), Modifier.weight(1f), maxLines = 1)
                Text(number(s.left), Modifier.weight(1.2f), maxLines = 1)
                Text(number(s.right), Modifier.weight(1.2f), maxLines = 1)
                val mark = when (s.verdict) { Verdict.HOLDS -> "✓"; Verdict.FAILS -> "✗"; Verdict.UNDEFINED -> "—" }
                val tint: Color = when (s.verdict) {
                    Verdict.HOLDS -> MaterialTheme.colorScheme.primary
                    Verdict.FAILS -> MaterialTheme.colorScheme.error
                    Verdict.UNDEFINED -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Text(mark, color = tint, fontWeight = FontWeight.Bold)
            }
        }
    }
}
