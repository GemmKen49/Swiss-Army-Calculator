package com.offline.calculator.ui.screens

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import kotlin.math.abs

private enum class Intent { UNDECIDED, TRACE, MOVE }

/**
 * Tells the plot's touches apart. A tap traces. Two fingers zoom and move. One finger that
 * drags moves the view, except that when [traceByDrag] is true (sideways movement is locked)
 * a mostly sideways drag follows the finger as a trace, while a mostly vertical one still scrolls.
 * The choice is made once the finger has moved past the touch slop.
 */
internal suspend fun PointerInputScope.detectPlotGestures(
    traceByDrag: () -> Boolean,
    onTrace: (Offset) -> Unit,
    onTransform: (centroid: Offset, pan: Offset, zoom: Float) -> Unit,
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var intent = Intent.UNDECIDED
        var moved = Offset.Zero
        do {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                intent = Intent.MOVE
                val zoom = event.calculateZoom()
                val pan = event.calculatePan()
                if (zoom != 1f || pan != Offset.Zero) onTransform(event.calculateCentroid(), pan, zoom)
                event.changes.forEach { if (it.positionChanged()) it.consume() }
            } else if (pressed.size == 1) {
                val change = pressed[0]
                val delta = change.positionChange()
                when (intent) {
                    Intent.UNDECIDED -> {
                        moved += delta
                        if (moved.getDistance() > viewConfiguration.touchSlop) {
                            if (traceByDrag() && abs(moved.x) > abs(moved.y)) {
                                intent = Intent.TRACE
                                onTrace(change.position)
                            } else {
                                intent = Intent.MOVE
                                onTransform(change.position, moved, 1f)
                            }
                            change.consume()
                        }
                    }
                    Intent.TRACE -> {
                        onTrace(change.position)
                        change.consume()
                    }
                    Intent.MOVE -> {
                        if (delta != Offset.Zero) onTransform(change.position, delta, 1f)
                        change.consume()
                    }
                }
            }
        } while (event.changes.any { it.pressed })
        if (intent == Intent.UNDECIDED) onTrace(down.position)
    }
}
