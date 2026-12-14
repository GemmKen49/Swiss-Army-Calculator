package com.offline.calculator.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.R
import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.convert.ConversionUnit
import com.offline.calculator.convert.ConverterUnits
import com.offline.calculator.convert.Units
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.ui.common.ExpressionField
import com.offline.calculator.ui.common.IconKey
import com.offline.calculator.ui.common.KeyAction
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.common.ToolbarHeight
import com.offline.calculator.ui.common.applyKey

private val unitColumn = 140.dp

@Composable
fun ConverterScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val units = model.converterUnits
    val input = model.converterField
    val category = Units.categories[units.category]
    val from = category.units[units.from]
    val to = category.units[units.to]
    val value = try {
        ExpressionParser.evaluate(input.text)
    } catch (_: CalcException) {
        null
    }
    fun converted(unit: ConversionUnit): String =
        value?.let { NumberFormat.format(Units.convert(it, from, unit), 10) } ?: "—"

    fun change(next: TextFieldValue) = model.convert(field = next)

    fun press(key: SciKey) {
        val field = model.converterField
        val action = when (val command = key.primary) {
            is Cmd.Type -> KeyAction.Insert(command.token.code)
            Cmd.TenPower -> {
                val before = field.text.getOrNull(field.selection.start - 1)
                val joins = before != null && (before.isDigit() || before == '.' || before == ')')
                KeyAction.Insert(if (joins) "×10^" else "10^")
            }
            Cmd.Delete -> KeyAction.Backspace
            Cmd.Clear -> KeyAction.Clear
            else -> return
        }
        change(applyKey(field, action))
    }

    @Composable
    fun Fields(modifier: Modifier) {
        Column(modifier) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    enabled = value != null,
                    onClick = { model.record("${input.text} ${from.symbol} → ${to.symbol}", converted(to)) },
                ) { Text("Save to history") }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Picker(category.name, Units.categories.map { it.name }, Modifier.width(180.dp)) {
                        model.convert(ConverterUnits(category = it), input)
                    }
                }
            }

            // Source and target stay put; only the unit list below scrolls.
            val unitNames = category.units.map { "${it.name} (${it.symbol})" }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker(from.name, unitNames, Modifier.width(unitColumn)) { model.convert(units.copy(from = it)) }
                Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    ExpressionField(
                        input, ::change, settings.systemKeyboard, TextStyle(fontSize = 32.sp), Modifier.fillMaxWidth(),
                    )
                }
                Text(from.symbol)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(unitColumn), contentAlignment = Alignment.Center) {
                    IconKey(R.drawable.ic_swap, "Swap units", settings) { model.convert(units.swapped()) }
                }
                HorizontalDivider(Modifier.weight(1f), thickness = 2.dp, color = MaterialTheme.colorScheme.outline)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker(to.name, unitNames, Modifier.width(unitColumn)) { model.convert(units.copy(to = it)) }
                Answer(converted(to), Modifier.weight(1f).padding(horizontal = 8.dp))
                Text(to.symbol)
            }
            HorizontalDivider(Modifier.padding(top = 4.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                category.units.forEachIndexed { index, unit ->
                    Row(Modifier.fillMaxWidth().clickable { model.convert(units.copy(to = index)) }.padding(vertical = 8.dp)) {
                        Text(unit.name, Modifier.weight(1f))
                        Text("${converted(unit)} ${unit.symbol}")
                    }
                }
            }
        }
    }

    @Composable
    fun Keys(modifier: Modifier) {
        ScientificKeypad(ScientificKeys.converter, settings, ::press, modifier)
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        val showKeys = !settings.systemKeyboard
        if (maxWidth > maxHeight && showKeys) {
            // Sideways there is no room to stack them, so the keys sit beside the values.
            Row(Modifier.fillMaxSize()) {
                Fields(Modifier.weight(0.55f).fillMaxHeight().padding(end = 8.dp))
                Keys(Modifier.weight(0.45f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Fields(Modifier.weight(1f).fillMaxWidth())
                // No SHIFT / ALPHA row here, so the keys are exactly as tall as on the other screens.
                if (showKeys) Keys(Modifier.fillMaxWidth().height(panelHeight - ToolbarHeight))
            }
        }
    }
}

/** The result on one line, right aligned; long values scroll sideways and show their end. */
@Composable
private fun Answer(text: String, modifier: Modifier) {
    val scroll = rememberScrollState()
    LaunchedEffect(text) {
        withFrameNanos { }
        scroll.scrollTo(scroll.maxValue)
    }
    BoxWithConstraints(modifier) {
        val available = maxWidth
        Row(Modifier.horizontalScroll(scroll).widthIn(min = available), horizontalArrangement = Arrangement.End) {
            Text(text, fontSize = 32.sp, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun Picker(selected: String, options: List<String>, modifier: Modifier, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 10.dp),
        ) {
            Text("$selected ▾", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { index, name ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        onSelect(index)
                        open = false
                    },
                )
            }
        }
    }
}
