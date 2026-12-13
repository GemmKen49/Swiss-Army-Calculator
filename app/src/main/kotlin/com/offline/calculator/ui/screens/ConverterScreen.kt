package com.offline.calculator.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.ui.common.KeyAction
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.convert.ConversionUnit
import com.offline.calculator.convert.Units
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.ExpressionField
import com.offline.calculator.ui.common.applyKey
import com.offline.calculator.ui.theme.Style

@Composable
fun ConverterScreen(model: AppViewModel, settings: Settings) {
    var categoryIndex by rememberSaveable { mutableIntStateOf(0) }
    var fromIndex by rememberSaveable { mutableIntStateOf(0) }
    var toIndex by rememberSaveable { mutableIntStateOf(1) }
    var saved by rememberSaveable { mutableStateOf("1") }
    var input by remember { mutableStateOf(TextFieldValue(saved, androidx.compose.ui.text.TextRange(saved.length))) }
    fun change(next: TextFieldValue) {
        input = next
        saved = next.text
    }

    val category = Units.categories[categoryIndex]
    val from = category.units[fromIndex]
    val to = category.units[toIndex]
    val value = try {
        ExpressionParser.evaluate(input.text)
    } catch (_: CalcException) {
        null
    }
    fun converted(unit: ConversionUnit): String =
        value?.let { NumberFormat.format(Units.convert(it, from, unit), 10) } ?: "—"

    fun press(key: SciKey) {
        val action = when (val command = key.primary) {
            is Cmd.Type -> KeyAction.Insert(command.token.code)
            Cmd.TenPower -> {
                val before = input.text.getOrNull(input.selection.start - 1)
                val joins = before != null && (before.isDigit() || before == '.' || before == ')')
                KeyAction.Insert(if (joins) "×10^" else "10^")
            }
            Cmd.Delete -> KeyAction.Backspace
            Cmd.Clear -> KeyAction.Clear
            else -> return
        }
        change(applyKey(input, action))
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        // The same size of keypad as the calculator.
        val keypadHeight = maxHeight * 0.5f
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                ChoiceRow(Units.categories, category, { it.name }, {
                    categoryIndex = Units.categories.indexOf(it)
                    fromIndex = 0
                    toIndex = 1
                }, Modifier.fillMaxWidth())

                Row(verticalAlignment = Alignment.CenterVertically) {
                    UnitPicker(category.units, from, { fromIndex = it }, Modifier.weight(1f))
                    TextButton(onClick = { fromIndex = toIndex.also { toIndex = fromIndex } }) { Text("⇄", fontSize = 22.sp) }
                    UnitPicker(category.units, to, { toIndex = it }, Modifier.weight(1f))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ExpressionField(input, ::change, settings.systemKeyboard, TextStyle(fontSize = 34.sp), Modifier.weight(1f))
                    Text(" ${from.symbol}")
                }
                Text("= ${converted(to)} ${to.symbol}", fontSize = 28.sp, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth())
                Row {
                    TextButton(onClick = { model.update { it.copy(systemKeyboard = !it.systemKeyboard) } }) {
                        Text(if (settings.systemKeyboard) "Keypad" else "⌨ Keyboard")
                    }
                    TextButton(
                        enabled = value != null,
                        onClick = { model.record("${input.text} ${from.symbol} → ${to.symbol}", converted(to)) },
                    ) { Text("Save to history") }
                }
                HorizontalDivider()
                category.units.forEachIndexed { index, unit ->
                    Row(Modifier.fillMaxWidth().clickable { toIndex = index }.padding(vertical = 8.dp)) {
                        Text(unit.name, Modifier.weight(1f))
                        Text("${converted(unit)} ${unit.symbol}")
                    }
                }
            }
            if (!settings.systemKeyboard) {
                ScientificKeypad(ScientificKeys.converter, settings, ::press, Modifier.fillMaxWidth().height(keypadHeight))
            }
        }
    }
}

@Composable
private fun UnitPicker(units: List<ConversionUnit>, selected: ConversionUnit, onSelect: (Int) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(selected.name, maxLines = 1)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            units.forEachIndexed { index, unit ->
                DropdownMenuItem(
                    text = { Text("${unit.name} (${unit.symbol})") },
                    onClick = {
                        onSelect(index)
                        open = false
                    },
                )
            }
        }
    }
}
