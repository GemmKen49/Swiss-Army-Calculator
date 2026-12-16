package com.offline.calculator.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.offline.calculator.ui.theme.Style
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class TrigPage(val label: String) { CIRCLE("Unit circle"), IDENTITIES("Identities"), CHECK("Check") }

private fun number(value: Double) = if (value.isNaN()) "undefined" else NumberFormat.format(value, 8)

/** A unit circle you can drag, a list of identities to try at your own angles, and a checker for ones you type. */
@Composable
fun TrigScreen(model: AppViewModel, settings: Settings) {
    val page = TrigPage.entries.firstOrNull { it.name == model.statPref("trig.page", "CIRCLE") } ?: TrigPage.CIRCLE
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        ChoiceRow(TrigPage.entries, page, { it.label }, { model.setStatPref("trig.page", it.name) }, Modifier.fillMaxWidth())
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (page) {
                TrigPage.CIRCLE -> CirclePage(model)
                TrigPage.IDENTITIES -> IdentitiesPage(model)
                TrigPage.CHECK -> CheckPage(model)
            }
        }
    }
}

private val specialAngles = listOf(0, 30, 45, 60, 90, 120, 135, 150, 180, 210, 225, 240, 270, 300, 315, 330)

@Composable
private fun CirclePage(model: AppViewModel) {
    val degrees = model.statPref("trig.deg", "30").toDoubleOrNull() ?: 30.0
    val snap = model.statPref("trig.snap", "1") == "1"
    val inRadians = model.statPref("trig.unit", "DEG") == "RAD"
    fun setAngle(value: Double) = model.setStatPref("trig.deg", value.toString())

    fun shown(value: Double) = NumberFormat.format(if (inRadians) Math.toRadians(value) else value, 10)
    fun parse(text: String): Double? = try {
        ExpressionParser.evaluate(text).let { if (inRadians) Math.toDegrees(it) else it }
    } catch (e: CalcException) {
        null
    }

    var field by remember { mutableStateOf(shown(degrees)) }
    // The box follows the circle and the chips, unless it already says the same angle.
    LaunchedEffect(degrees, inRadians) {
        val typed = parse(field)
        if (typed == null || abs(typed - degrees) > 1e-9) field = shown(degrees)
    }

    ChoiceRow(listOf(false, true), inRadians, { if (it) "Radians" else "Degrees" }, { model.setStatPref("trig.unit", if (it) "RAD" else "DEG") })
    OutlinedTextField(
        value = field,
        onValueChange = { text ->
            field = text
            parse(text)?.let { setAngle(it) }
        },
        label = { Text(if (inRadians) "Angle in radians, e.g. π/6" else "Angle in degrees, e.g. 30") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
    val normal = UnitCircle.normalized(degrees)
    ChoiceRow<Int?>(
        specialAngles, specialAngles.firstOrNull { abs(normal - it) < 1e-9 }, { "${it}°" },
        { it?.let { angle -> setAngle(angle.toDouble()) } },
    )
    ChoiceRow(listOf(true, false), snap, { if (it) "Snap to 15°" else "Free" }, { model.setStatPref("trig.snap", if (it) "1" else "0") })

    val colors = MaterialTheme.colorScheme
    val cosColor = Style.graphColors[0]
    val sinColor = Style.graphColors[1]
    val measurer = rememberTextMeasurer()

    fun pick(at: Offset, size: IntSize) {
        var angle = Math.toDegrees(atan2((size.height / 2f - at.y).toDouble(), (at.x - size.width / 2f).toDouble()))
        angle = UnitCircle.normalized(angle)
        angle = if (snap) (angle / 15).roundToInt() * 15.0 else (angle * 10).roundToInt() / 10.0
        setAngle(UnitCircle.normalized(angle))
    }

    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.widthIn(max = 360.dp).fillMaxWidth().aspectRatio(1f)
                .pointerInput(snap) { detectDragGestures(onDragStart = { pick(it, size) }, onDrag = { change, _ -> pick(change.position, size) }) }
                .pointerInput(snap) { detectTapGestures { pick(it, size) } },
        ) {
            val centre = Offset(size.width / 2, size.height / 2)
            val radius = min(size.width, size.height) * 0.34f
            val faint = colors.outlineVariant
            drawLine(faint, Offset(0f, centre.y), Offset(size.width, centre.y), 1.dp.toPx())
            drawLine(faint, Offset(centre.x, 0f), Offset(centre.x, size.height), 1.dp.toPx())
            drawCircle(colors.outline, radius, centre, style = Stroke(1.5.dp.toPx()))

            val small = TextStyle(color = colors.onSurfaceVariant, fontSize = 10.sp, textAlign = TextAlign.Center)
            specialAngles.forEach { a ->
                val r = Math.toRadians(a.toDouble())
                val dx = cos(r).toFloat()
                val dy = -sin(r).toFloat()
                drawLine(
                    colors.outline,
                    Offset(centre.x + dx * (radius - 4.dp.toPx()), centre.y + dy * (radius - 4.dp.toPx())),
                    Offset(centre.x + dx * (radius + 4.dp.toPx()), centre.y + dy * (radius + 4.dp.toPx())),
                    1.dp.toPx(),
                )
                val label = measurer.measure("$a°\n${UnitCircle.radiansText(a.toDouble())}", small)
                val at = Offset(centre.x + dx * (radius + 28.dp.toPx()), centre.y + dy * (radius + 28.dp.toPx()))
                drawText(label, topLeft = Offset(at.x - label.size.width / 2f, at.y - label.size.height / 2f))
            }

            val r = Math.toRadians(degrees)
            val point = Offset(centre.x + radius * cos(r).toFloat(), centre.y - radius * sin(r).toFloat())
            val foot = Offset(point.x, centre.y)
            drawLine(cosColor, centre, foot, 3.dp.toPx())
            drawLine(sinColor, foot, point, 3.dp.toPx())
            drawLine(colors.primary, centre, point, 2.dp.toPx())
            val arc = radius * 0.25f
            drawArc(
                colors.primary, 0f, -normal.toFloat(), false,
                Offset(centre.x - arc, centre.y - arc), Size(arc * 2, arc * 2), style = Stroke(2.dp.toPx()),
            )
            drawCircle(colors.primary, 6.dp.toPx(), point)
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
        }
    }

    Text("Drag around the circle, tap an angle above, or type one.", style = MaterialTheme.typography.bodySmall)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
    }
    val values = UnitCircle.values(degrees)
    Section("Values") {
        values.forEach { v ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(v.name, Modifier.weight(0.5f), fontWeight = FontWeight.Bold)
                Sideways(Modifier.weight(1.5f)) { Text(v.exact ?: "—", maxLines = 1, softWrap = false) }
                Text(number(v.value), Modifier.weight(1.2f), textAlign = TextAlign.End, maxLines = 1)
            }
        }
        val sinExact = values[0].exact
        val cosExact = values[1].exact
        if (sinExact != null && cosExact != null) {
            Sideways(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text("Point (cos, sin) = ($cosExact, $sinExact)", maxLines = 1, softWrap = false)
            }
        } else {
            Text("Exact values are shown for multiples of 15°.", style = MaterialTheme.typography.bodySmall)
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
