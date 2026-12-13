package com.offline.calculator.ui.screens

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.ui.common.ExpressionField
import com.offline.calculator.ui.common.KeyAction
import com.offline.calculator.ui.common.KeyLayouts
import com.offline.calculator.ui.common.Keypad
import com.offline.calculator.ui.theme.Style

@Composable
fun CalculatorScreen(model: AppViewModel, settings: Settings) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(Style.screenPadding)) {
        val landscape = maxWidth > maxHeight && !settings.systemKeyboard
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Display(model, settings, Modifier.weight(0.4f).fillMaxHeight().padding(end = 12.dp))
                Row(Modifier.weight(0.6f).fillMaxHeight()) {
                    if (settings.scientific) {
                        Keypad(KeyLayouts.scientific, settings, model::onKey, Modifier.weight(1f).fillMaxHeight().padding(end = 8.dp))
                    }
                    Keypad(KeyLayouts.basic, settings, model::onKey, Modifier.weight(1f).fillMaxHeight())
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Display(model, settings, Modifier.weight(if (settings.systemKeyboard) 1f else 0.3f).fillMaxWidth())
                // The phone keyboard replaces the built-in keys while it is in use.
                if (!settings.systemKeyboard) {
                    if (settings.scientific) {
                        Keypad(KeyLayouts.scientific, settings, model::onKey,
                            Modifier.weight(0.33f).fillMaxWidth().padding(bottom = settings.keySpacing.dp))
                        Keypad(KeyLayouts.basic, settings, model::onKey, Modifier.weight(0.37f).fillMaxWidth())
                    } else {
                        Keypad(KeyLayouts.basic, settings, model::onKey, Modifier.weight(0.7f).fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun Display(model: AppViewModel, settings: Settings, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { model.update { it.copy(systemKeyboard = !it.systemKeyboard) } }) {
                Text(if (settings.systemKeyboard) "Keypad" else "⌨ Keyboard")
            }
            TextButton(onClick = { model.update { it.copy(scientific = !it.scientific) } }) {
                Text(if (settings.scientific) "Basic" else "Scientific")
            }
            TextButton(onClick = {
                model.update { it.copy(angleMode = if (it.angleMode == AngleMode.DEG) AngleMode.RAD else AngleMode.DEG) }
            }) { Text(settings.angleMode.name) }
        }
        Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.End) {
            ExpressionField(
                value = model.input,
                onValueChange = model::onTextChange,
                useSystemKeyboard = settings.systemKeyboard,
                textStyle = TextStyle(fontSize = Style.expressionTextSize),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                onDone = { model.onKey(KeyAction.Equals) },
            )
            val error = model.error
            Text(
                text = error ?: model.preview()?.let { "= $it" }.orEmpty(),
                fontSize = Style.resultTextSize,
                color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 2,
            )
        }
    }
}
