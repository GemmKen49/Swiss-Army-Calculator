package com.offline.calculator.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.sp
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.graph.GraphSlider
import com.offline.calculator.graph.Relation
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Sideways

/** Which part of which curve is shaded. In radial plots [from] and [to] are radians. */
internal data class AreaChoice(val plot: Int, val from: Double, val to: Double)

/** The sliders the user added, under a header that shows or hides them. */
@Composable
internal fun Sliders(sliders: List<GraphSlider>, open: Boolean, onToggle: () -> Unit, onChange: (GraphSlider) -> Unit) {
    Text(
        "${if (open) "▾" else "▸"} Sliders (${sliders.size})",
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 6.dp),
        style = MaterialTheme.typography.labelLarge,
    )
    if (!open) return
    Column(Modifier.fillMaxWidth().heightIn(max = 112.dp).verticalScroll(rememberScrollState())) {
        sliders.forEach { slider ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Sideways(Modifier.width(96.dp)) {
                    Text("${slider.name} = ${NumberFormat.format(slider.value, 8)}", maxLines = 1, softWrap = false)
                }
                Slider(
                    value = slider.value.toFloat().coerceIn(slider.min.toFloat(), slider.max.toFloat()),
                    onValueChange = { onChange(slider.at(it.toDouble())) },
                    valueRange = slider.min.toFloat()..slider.max.toFloat(),
                    modifier = Modifier.weight(1f).heightIn(max = 36.dp),
                )
            }
        }
    }
}

/** What "+ Function" adds: a function with one of the relations, or a slider. */
@Composable
internal fun AddDialog(
    title: String,
    variable: String,
    onDismiss: () -> Unit,
    onRelation: (Relation) -> Unit,
    onSlider: (() -> Unit)?,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                val choices = Relation.entries.map { "$variable ${it.symbol}" to { onRelation(it) } } +
                    listOfNotNull(onSlider?.let { "Slider" to it })
                choices.forEach { (name, action) ->
                    Text(name, Modifier.fillMaxWidth().clickable(onClick = action).padding(vertical = 10.dp), fontSize = 20.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A slider's letter or symbol, range and step. */
@Composable
internal fun SliderDialog(
    current: GraphSlider?,
    taken: List<Char>,
    onDismiss: () -> Unit,
    onSave: (GraphSlider) -> Unit,
) {
    fun text(value: Double) = NumberFormat.format(value, 12)
    var name by remember { mutableStateOf(current?.name?.toString().orEmpty()) }
    var min by remember { mutableStateOf(text(current?.min ?: -10.0)) }
    var max by remember { mutableStateOf(text(current?.max ?: 10.0)) }
    var step by remember { mutableStateOf(text(current?.step ?: 0.1)) }
    fun number(value: String) = runCatching { ExpressionParser.evaluate(value) }.getOrNull()
    val letter = name.singleOrNull()
    val low = number(min)
    val high = number(max)
    val size = number(step)
    val slider = if (letter != null && low != null && high != null && size != null) {
        GraphSlider(letter, low, high, size, current?.value ?: 1.0).takeIf { it.valid }?.let { it.at(it.value) }
    } else {
        null
    }
    val used = letter != null && letter != current?.name && letter in taken
    val problem = when {
        letter != null && !GraphSlider.isName(letter) -> "$letter already means something. Try a, b, k or α."
        used -> "There is already a slider $letter."
        letter != null && low != null && high != null && size != null && slider == null ->
            "Minimum must be below maximum, and the step above 0."
        else -> null
    }

    @Composable
    fun Field(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(label) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            modifier = modifier,
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (current == null) "Add a slider" else "Edit slider") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Letter or symbol", name, Modifier.fillMaxWidth()) { name = it.takeLast(1) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field("Minimum", min, Modifier.weight(1f)) { min = it }
                    Field("Maximum", max, Modifier.weight(1f)) { max = it }
                }
                Field("Step", step, Modifier.fillMaxWidth()) { step = it }
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = slider != null && !used, onClick = { slider?.let(onSave) }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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
