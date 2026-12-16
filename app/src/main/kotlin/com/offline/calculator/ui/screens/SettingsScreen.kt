package com.offline.calculator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.data.Accent
import com.offline.calculator.data.KeyShape
import com.offline.calculator.data.Settings
import com.offline.calculator.data.ThemeMode
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.theme.Style

private fun pretty(value: Enum<*>) = value.name.lowercase().replaceFirstChar { it.uppercase() }

@Composable
fun SettingsScreen(model: AppViewModel, settings: Settings) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Style.screenPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Theme", style = MaterialTheme.typography.titleMedium)
        ChoiceRow(ThemeMode.entries, settings.themeMode, ::pretty, { v -> model.update { it.copy(themeMode = v) } })
        Text("Colour", style = MaterialTheme.typography.titleMedium)
        ChoiceRow(Accent.entries, settings.accent, ::pretty, { v -> model.update { it.copy(accent = v) } })
        Text("Button shape", style = MaterialTheme.typography.titleMedium)
        ChoiceRow(KeyShape.entries, settings.keyShape, ::pretty, { v -> model.update { it.copy(keyShape = v) } })

        SettingSlider("Button spacing", settings.keySpacing, 2f..16f) { v -> model.update { it.copy(keySpacing = v) } }
        SettingSlider("Button text size", settings.keyTextScale, 0.7f..1.4f) { v -> model.update { it.copy(keyTextScale = v) } }

        Text("Angle unit", style = MaterialTheme.typography.titleMedium)
        ChoiceRow(AngleMode.entries, settings.angleMode, { it.name }, { v -> model.update { it.copy(angleMode = v) } })

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Vibrate on key press", Modifier.weight(1f))
            Switch(settings.haptics, { v -> model.update { it.copy(haptics = v) } })
        }

        Text("Preview", style = MaterialTheme.typography.titleMedium)
        ScientificKeypad(ScientificKeys.numbers.takeLast(2), settings, {}, Modifier.fillMaxWidth().height(130.dp))

        TextButton(onClick = {
            model.update {
                Settings(
                    angleMode = it.angleMode, functionKeys = it.functionKeys,
                    systemKeyboard = it.systemKeyboard, keypadCollapsed = it.keypadCollapsed,
                )
            }
        }) { Text("Reset appearance") }
    }
}

/** Saves only when the finger lifts, to avoid writing to disk on every movement. */
@Composable
private fun SettingSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, onSave: (Float) -> Unit) {
    var current by remember(value) { mutableFloatStateOf(value) }
    Text(title, style = MaterialTheme.typography.titleMedium)
    Slider(current, { current = it }, valueRange = range, onValueChangeFinished = { onSave(current) })
}
