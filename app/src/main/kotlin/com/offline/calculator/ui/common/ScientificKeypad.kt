package com.offline.calculator.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.Tone
import com.offline.calculator.data.Settings
import com.offline.calculator.ui.theme.Style

/** Calculator keys with their SHIFT and ALPHA labels, filling the space given. */
@Composable
fun ScientificKeypad(
    rows: List<List<SciKey>>,
    settings: Settings,
    onKey: (SciKey) -> Unit,
    modifier: Modifier = Modifier,
    shift: Boolean = false,
    alpha: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    // Four rows must fit in half the screen, so the spacing setting is scaled down here.
    val gap = (settings.keySpacing * 0.6f).dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { key ->
                    val (background, foreground) = when (key.tone) {
                        Tone.NUMBER -> colors.surfaceContainerHigh to colors.onSurface
                        Tone.FUNCTION -> colors.surfaceContainer to colors.onSurface
                        Tone.ACTION -> colors.tertiaryContainer to colors.onTertiaryContainer
                        Tone.EQUALS -> colors.primary to colors.onPrimary
                    }
                    Surface(
                        onClick = {
                            if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onKey(key)
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        shape = Style.keyShape(settings.keyShape),
                        color = background,
                        contentColor = foreground,
                    ) {
                        Box(Modifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 1.dp)) {
                            Row(Modifier.align(Alignment.TopCenter), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                if (key.shiftLabel.isNotEmpty()) {
                                    Text(key.shiftLabel, color = Style.shiftColor(dark),
                                        fontSize = Style.calculatorKeyLabelSize, maxLines = 1, softWrap = false)
                                }
                                if (key.alphaLabel.isNotEmpty()) {
                                    Text(key.alphaLabel, color = Style.alphaColor(dark),
                                        fontSize = Style.calculatorKeyLabelSize, maxLines = 1, softWrap = false)
                                }
                            }
                            // While SHIFT or ALPHA is on, show what the key will do.
                            val active = when {
                                shift && key.shiftLabel.isNotEmpty() -> key.shiftLabel to Style.shiftColor(dark)
                                alpha && key.alphaLabel.isNotEmpty() -> key.alphaLabel to Style.alphaColor(dark)
                                else -> key.label to foreground
                            }
                            Text(
                                active.first,
                                color = if (key.tone == Tone.EQUALS) foreground else active.second,
                                fontSize = Style.calculatorKeyTextSize * settings.keyTextScale,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.align(Alignment.Center).padding(top = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
