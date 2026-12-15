package com.offline.calculator.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.offline.calculator.graph.LineStyle
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** Name and colour of a function; a blank name or no colour means automatic. */
@Composable
internal fun FunctionDialog(
    title: String,
    current: LineStyle,
    defaultName: String,
    autoColor: Color,
    confirm: String,
    onDismiss: () -> Unit,
    onSave: (LineStyle) -> Unit,
) {
    var name by remember { mutableStateOf(current.name) }
    var color by remember { mutableStateOf(current.color) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = LineStyle.cleanName(it.take(LineStyle.MAX_NAME + 5)) },
                    label = { Text("Name (blank for $defaultName)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = KeyboardCapitalization.None),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Colour")
                    Box(
                        Modifier.size(36.dp).background(color?.let { Color(it) } ?: autoColor, CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable { picking = true },
                    )
                    Text(if (color == null) "Auto" else "Chosen", Modifier.weight(1f))
                    if (color != null) TextButton(onClick = { color = null }) { Text("Auto") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(LineStyle(LineStyle.cleanName(name), color, current.legacy)) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    if (picking) {
        ColorDialog(color?.let { Color(it) } ?: autoColor, { picking = false }) {
            color = it.toArgb()
            picking = false
        }
    }
}

@Composable
private fun ColorDialog(start: Color, onDismiss: () -> Unit, onPick: (Color) -> Unit) {
    var chosen by remember { mutableStateOf(start) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Colour") },
        text = {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ColorWheel(start) { chosen = it }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(32.dp).background(chosen, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    Text("#%06X".format(chosen.toArgb() and 0xFFFFFF))
                }
            }
        },
        confirmButton = { TextButton(onClick = { onPick(chosen) }) { Text("Use colour") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private const val WHEEL_DP = 240

/**
 * A hue ring with a triangle inside it: drag the ring for the colour, the triangle for how much
 * white or black is mixed in (its corners are the pure colour, white and black).
 */
@Composable
internal fun ColorWheel(start: Color, onColor: (Color) -> Unit) {
    val density = LocalDensity.current
    val size = with(density) { WHEEL_DP.dp.toPx() }
    val hsv = remember(start) {
        FloatArray(3).also { android.graphics.Color.colorToHSV(start.toArgb(), it) }
    }
    var hue by remember(start) { mutableFloatStateOf(hsv[0]) }
    var saturation by remember(start) { mutableFloatStateOf(hsv[1]) }
    var value by remember(start) { mutableFloatStateOf(hsv[2]) }
    val geometry = remember(size) { WheelGeometry(size) }
    val picture = remember(hue, size) { geometry.draw(hue).asImageBitmap() }

    fun report() = onColor(Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, value))))

    Box(
        Modifier.size(WHEEL_DP.dp).pointerInput(geometry) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val onRing = geometry.onRing(down.position)
                fun handle(at: Offset) {
                    if (onRing) {
                        hue = geometry.hueAt(at)
                    } else {
                        val (s, v) = geometry.mixAt(at)
                        saturation = s
                        value = v
                    }
                    report()
                }
                handle(down.position)
                down.consume()
                do {
                    val event = awaitPointerEvent()
                    event.changes.firstOrNull { it.id == down.id }?.let {
                        handle(it.position)
                        it.consume()
                    }
                } while (event.changes.any { it.pressed })
            }
        },
    ) {
        Image(picture, null, Modifier.size(WHEEL_DP.dp))
        Canvas(Modifier.size(WHEEL_DP.dp)) {
            fun marker(at: Offset) {
                drawCircle(Color.Black, 9.dp.toPx(), at, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
                drawCircle(Color.White, 9.dp.toPx(), at, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
            marker(geometry.ringPoint(hue))
            marker(geometry.trianglePoint(saturation, value))
        }
    }
}

/** Where the ring and triangle sit in a square of [side] pixels. */
private class WheelGeometry(val side: Float) {
    private val centre = Offset(side / 2, side / 2)
    private val outer = side / 2 - 1f
    private val inner = outer * 0.80f
    private val reach = inner * 0.90f

    // The triangle's corners: the pure colour on the right, then white and black.
    private val colourCorner = corner(0.0)
    private val whiteCorner = corner(2 * PI / 3)
    private val blackCorner = corner(4 * PI / 3)

    private fun corner(angle: Double) =
        Offset(centre.x + reach * cos(angle).toFloat(), centre.y + reach * sin(angle).toFloat())

    fun onRing(at: Offset) = hypot(at.x - centre.x, at.y - centre.y) > (inner + reach) / 2

    fun hueAt(at: Offset): Float {
        val degrees = Math.toDegrees(atan2((at.y - centre.y).toDouble(), (at.x - centre.x).toDouble())).toFloat()
        return (degrees + 360f) % 360f
    }

    fun ringPoint(hue: Float): Offset {
        val angle = Math.toRadians(hue.toDouble())
        val radius = (inner + outer) / 2
        return Offset(centre.x + radius * cos(angle).toFloat(), centre.y + radius * sin(angle).toFloat())
    }

    /** Weights of the three corners at [at], pulled back inside the triangle. */
    private fun weights(at: Offset): FloatArray {
        val d = (whiteCorner.y - blackCorner.y) * (colourCorner.x - blackCorner.x) +
            (blackCorner.x - whiteCorner.x) * (colourCorner.y - blackCorner.y)
        val a = ((whiteCorner.y - blackCorner.y) * (at.x - blackCorner.x) + (blackCorner.x - whiteCorner.x) * (at.y - blackCorner.y)) / d
        val b = ((blackCorner.y - colourCorner.y) * (at.x - blackCorner.x) + (colourCorner.x - blackCorner.x) * (at.y - blackCorner.y)) / d
        return floatArrayOf(a, b, 1 - a - b)
    }

    /** Saturation and value for a touch at [at]. */
    fun mixAt(at: Offset): Pair<Float, Float> {
        val w = weights(at).map { it.coerceAtLeast(0f) }
        val total = w.sum().takeIf { it > 0f } ?: 1f
        val colour = w[0] / total
        val white = w[1] / total
        val value = colour + white
        return (if (value > 0f) colour / value else 0f) to value
    }

    fun trianglePoint(saturation: Float, value: Float): Offset {
        val colour = value * saturation
        val white = value * (1 - saturation)
        val black = 1 - value
        return Offset(
            colour * colourCorner.x + white * whiteCorner.x + black * blackCorner.x,
            colour * colourCorner.y + white * whiteCorner.y + black * blackCorner.y,
        )
    }

    /** The ring and the triangle for [hue], with soft edges. */
    fun draw(hue: Float): Bitmap {
        val n = side.toInt()
        val pixels = IntArray(n * n)
        val pure = android.graphics.Color.HSVToColor(floatArrayOf(hue, 1f, 1f))
        val pr = (pure shr 16 and 255)
        val pg = (pure shr 8 and 255)
        val pb = (pure and 255)
        val height = reach * 1.5f
        for (y in 0 until n) for (x in 0 until n) {
            val at = Offset(x + 0.5f, y + 0.5f)
            val distance = hypot(at.x - centre.x, at.y - centre.y)
            val edge = min(distance - inner, outer - distance)
            if (edge > -1f && distance > inner - 1f) {
                val alpha = (edge + 0.5f).coerceIn(0f, 1f)
                val rgb = android.graphics.Color.HSVToColor(floatArrayOf(hueAt(at), 1f, 1f)) and 0xFFFFFF
                pixels[y * n + x] = ((alpha * 255).toInt() shl 24) or rgb
                continue
            }
            val w = weights(at)
            val nearest = w.min()
            if (nearest * height > -1f) {
                val alpha = (nearest * height + 0.5f).coerceIn(0f, 1f)
                val c = w.map { it.coerceAtLeast(0f) }
                val total = c.sum().takeIf { it > 0f } ?: 1f
                val red = ((c[0] * pr + c[1] * 255) / total).toInt().coerceIn(0, 255)
                val green = ((c[0] * pg + c[1] * 255) / total).toInt().coerceIn(0, 255)
                val blue = ((c[0] * pb + c[1] * 255) / total).toInt().coerceIn(0, 255)
                pixels[y * n + x] = ((alpha * 255).toInt() shl 24) or (red shl 16) or (green shl 8) or blue
            }
        }
        return Bitmap.createBitmap(pixels, n, n, Bitmap.Config.ARGB_8888)
    }
}
