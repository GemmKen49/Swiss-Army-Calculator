package com.offline.calculator.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.data.Accent
import com.offline.calculator.data.KeyShape

/**
 * THE PLACE TO CUSTOMISE THE LOOK.
 * Change colours and sizes here; change which keys appear in calc/ScientificKeys.kt.
 */
object Style {
    /** Main colour of each preset. WALLPAPER is taken from the phone instead. */
    fun accentColor(accent: Accent): Color = when (accent) {
        Accent.WALLPAPER, Accent.BLUE -> Color(0xFF2962FF)
        Accent.GREEN -> Color(0xFF2E7D32)
        Accent.ORANGE -> Color(0xFFE65100)
        Accent.PURPLE -> Color(0xFF6A3FB5)
        Accent.RED -> Color(0xFFC62828)
        Accent.TEAL -> Color(0xFF00796B)
    }

    fun keyShape(shape: KeyShape): Shape = when (shape) {
        KeyShape.CIRCLE -> CircleShape
        KeyShape.ROUNDED -> RoundedCornerShape(18.dp)
        KeyShape.SQUARE -> RoundedCornerShape(4.dp)
    }

    /** Outline of the small icon buttons; percentages so each shape stays recognisable when small. */
    fun iconShape(shape: KeyShape): Shape = when (shape) {
        KeyShape.CIRCLE -> CircleShape
        KeyShape.ROUNDED -> RoundedCornerShape(percent = 30)
        KeyShape.SQUARE -> RoundedCornerShape(percent = 10)
    }

    /** Outline of the home-screen cards; a full circle would cut into the text. */
    fun cardShape(shape: KeyShape): Shape = when (shape) {
        KeyShape.CIRCLE, KeyShape.ROUNDED -> RoundedCornerShape(24.dp)
        KeyShape.SQUARE -> RoundedCornerShape(6.dp)
    }

    val graphColors = listOf(
        Color(0xFF2979FF), Color(0xFFE53935), Color(0xFF43A047),
        Color(0xFFFB8C00), Color(0xFF8E24AA), Color(0xFF00ACC1),
    )

    /** Small labels above keys for SHIFT. */
    fun shiftColor(dark: Boolean) = if (dark) Color(0xFFF2C94C) else Color(0xFF8A6100)

    val calculatorKeyTextSize = 20.sp
    val calculatorKeyLabelSize = 10.sp
    val mathSize = 30.sp
    val answerSize = 26.sp

    val keyTextSize = 26.sp
    val scientificKeyTextSize = 17.sp
    val screenPadding = 12.dp
}
