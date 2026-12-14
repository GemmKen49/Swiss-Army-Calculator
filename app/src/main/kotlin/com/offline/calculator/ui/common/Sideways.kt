package com.offline.calculator.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * One line that scrolls sideways instead of wrapping. Taps still reach whatever is behind it.
 * [modifier] must give it a width, with fillMaxWidth or weight.
 */
@Composable
fun Sideways(modifier: Modifier, end: Boolean = false, content: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    BoxWithConstraints(modifier) {
        val available = maxWidth
        Row(
            Modifier.horizontalScroll(scroll).widthIn(min = available),
            horizontalArrangement = if (end) Arrangement.End else Arrangement.Start,
        ) { content() }
    }
}
