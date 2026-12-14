package com.offline.calculator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.ui.common.ChoiceRow
import kotlin.math.roundToInt

/** Which part of which curve is shaded. In radial plots [from] and [to] are radians. */
internal data class AreaChoice(val plot: Int, val from: Double, val to: Double)

/** Sliders for the letters used by the functions, so a curve can be changed while watching it. */
@Composable
internal fun Sliders(values: Map<Char, Double>, onChange: (Char, Double) -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(max = 112.dp).verticalScroll(rememberScrollState())) {
        values.forEach { (name, value) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$name = ${NumberFormat.format(value, 6)}", Modifier.width(96.dp), maxLines = 1)
                Slider(
                    value = value.toFloat().coerceIn(-10f, 10f),
                    onValueChange = { onChange(name, (it * 10).roundToInt() / 10.0) },
                    valueRange = -10f..10f,
                    modifier = Modifier.weight(1f).heightIn(max = 36.dp),
                )
            }
        }
    }
}

/** Asks for the function and limits of an area. θ limits are typed in the tab's angle unit. */
@Composable
internal fun AreaDialog(
    plots: List<Int>,
    polar: Boolean,
    unit: Double,
    current: AreaChoice?,
    onDismiss: () -> Unit,
    onChoose: (AreaChoice?) -> Unit,
) {
    fun text(value: Double) = NumberFormat.format(value, 8)
    var plot by remember { mutableIntStateOf(current?.plot?.takeIf { it in plots } ?: plots.first()) }
    var from by remember { mutableStateOf(text((current?.from ?: 0.0) * unit)) }
    var to by remember { mutableStateOf(current?.let { text(it.to * unit) } ?: if (polar) text(Math.PI / 2 * unit) else "1") }
    val a = runCatching { ExpressionParser.evaluate(from) }.getOrNull()
    val b = runCatching { ExpressionParser.evaluate(to) }.getOrNull()
    val y = if (polar) "r" else "y"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (polar) "Area swept by the curve" else "Area under the curve") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceRow(plots, plot, { "$y${it + 1}" }, { plot = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple(if (polar) "θ from" else "x from", from, a) to { it: String -> from = it },
                        Triple(if (polar) "θ to" else "x to", to, b) to { it: String -> to = it },
                    ).forEach { (field, change) ->
                        OutlinedTextField(
                            value = field.second,
                            onValueChange = change,
                            label = { Text(field.first) },
                            isError = field.third == null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                if (current != null) {
                    TextButton(onClick = { onChoose(null) }, modifier = Modifier.padding(top = 4.dp)) {
                        Text("Remove shading", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = a != null && b != null,
                onClick = { if (a != null && b != null) onChoose(AreaChoice(plot, a / unit, b / unit)) },
            ) { Text("Show") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
