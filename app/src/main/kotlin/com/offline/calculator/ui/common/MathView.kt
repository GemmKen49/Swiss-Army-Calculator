package com.offline.calculator.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.offline.calculator.mathedit.Cursor
import com.offline.calculator.mathedit.Draw
import com.offline.calculator.mathedit.MathLayout
import com.offline.calculator.mathedit.Node
import com.offline.calculator.mathedit.TextWidth
import kotlin.math.ceil

/**
 * Draws an expression the way a textbook would.
 * With a [cursor] it shows the caret; with [onTap] a touch moves the caret there.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MathView(
    nodes: List<Node>,
    size: TextUnit,
    color: Color,
    maxWidth: Float,
    modifier: Modifier = Modifier,
    cursor: Cursor? = null,
    cursorColor: Color = color,
    onTap: ((Cursor) -> Unit)? = null,
) {
    val measurer = rememberTextMeasurer(cacheSize = 64)
    val density = LocalDensity.current
    val sizePx = with(density) { size.toPx() }
    fun style(px: Float) = TextStyle(color = color, fontSize = with(density) { px.toSp() })

    val picture = remember(nodes, sizePx, maxWidth, density) {
        val width = TextWidth { text, px -> measurer.measure(text, style(px)).size.width.toFloat() }
        MathLayout(width, sizePx).layout(nodes, maxWidth)
    }
    val tap by rememberUpdatedState(onTap)
    val requester = remember { BringIntoViewRequester() }
    // Keeps the caret on screen when the lines are taller than the display.
    LaunchedEffect(cursor, picture) {
        val caret = cursor?.let { picture.caret(it) } ?: return@LaunchedEffect
        requester.bringIntoView(Rect(caret.x, caret.top, caret.x + 4f, caret.bottom))
    }
    val width = with(density) { (ceil(picture.width) + 6f).toDp() }
    val height = with(density) { ceil(picture.height).toDp() }
    var canvas = modifier.size(width, height).bringIntoViewRequester(requester)
    if (onTap != null) {
        canvas = canvas.pointerInput(picture) {
            detectTapGestures { at -> picture.nearest(at.x, at.y)?.let { tap?.invoke(it) } }
        }
    }
    Canvas(canvas) {
        val stroke = 1.6.dp.toPx()
        picture.draws.forEach { draw ->
            when (draw) {
                is Draw.Text -> {
                    val measured = measurer.measure(draw.text, style(draw.size))
                    drawText(measured, color = color, topLeft = Offset(draw.x, draw.baseline - measured.firstBaseline))
                }
                is Draw.Line -> drawLine(color, Offset(draw.x1, draw.y1), Offset(draw.x2, draw.y2), stroke)
                is Draw.Empty -> drawRect(
                    color.copy(alpha = 0.5f), Offset(draw.x, draw.top), Size(draw.width, draw.height), style = Stroke(stroke),
                )
            }
        }
        cursor?.let { picture.caret(it) }?.let { caret ->
            drawLine(cursorColor, Offset(caret.x + 1f, caret.top), Offset(caret.x + 1f, caret.bottom), 2.dp.toPx())
        }
    }
}
