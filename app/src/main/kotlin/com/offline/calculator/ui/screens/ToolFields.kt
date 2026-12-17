package com.offline.calculator.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.ui.common.Sideways

/** What a number box holds: the text, and its value when it is a number (3, 1/4, 2^5, π …). */
internal class Entry(val text: String, val value: Double?) {
    val blank get() = text.isBlank()

    /** Text that is there but is not a number. */
    val invalid get() = !blank && value == null
}

/** Reads what is typed in a number box: the text and, if it is a number or a sum such as 1/3, its value. */
@Composable
internal fun readEntry(model: AppViewModel, key: String, default: String): Entry {
    val text = model.statPref(key, default)
    val value = if (text.isBlank()) null else try {
        ExpressionParser.evaluate(text)
    } catch (e: CalcException) {
        null
    }
    return Entry(text, value)
}

/** Draws a number box for [entry]. What is typed is kept between visits. */
@Composable
internal fun ValueBox(model: AppViewModel, key: String, label: String, entry: Entry, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = entry.text,
        onValueChange = { model.setStatPref(key, it.take(40)) },
        modifier = modifier,
        label = { Text(label) },
        singleLine = true,
        isError = entry.invalid,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
    )
}

/** A number box on its own line: reads it and draws it. */
@Composable
internal fun ValueField(
    model: AppViewModel,
    key: String,
    label: String,
    default: String,
    modifier: Modifier = Modifier,
): Entry {
    val entry = readEntry(model, key, default)
    ValueBox(model, key, label, entry, modifier)
    return entry
}

/** A box for text such as a formula. What is typed is kept between visits. */
@Composable
internal fun TextBox(model: AppViewModel, key: String, label: String, default: String, modifier: Modifier = Modifier): String {
    val text = model.statPref(key, default)
    OutlinedTextField(
        value = text,
        onValueChange = { model.setStatPref(key, it.take(200)) },
        modifier = modifier,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
    )
    return text
}

/** A label and its result on one line, scrolling sideways if it is long. */
@Composable
internal fun ResultLine(label: String, value: String, modifier: Modifier = Modifier) {
    Sideways(modifier) {
        Row {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false)
            Spacer(Modifier.width(8.dp))
            Text(value, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun ErrorLine(text: String) {
    Text(text, color = MaterialTheme.colorScheme.error)
}

/** 12 as ₁₂, for a term's position. */
internal fun subscript(n: Long): String = n.toString().map { c ->
    if (c in '0'..'9') '₀' + (c - '0') else c
}.joinToString("")

/** The outcome of a calculation that can refuse with a message. */
internal class Attempt<T>(val value: T?, val error: String?)

internal inline fun <T> attempt(block: () -> T): Attempt<T> = try {
    Attempt(block(), null)
} catch (e: CalcException) {
    Attempt(null, e.message ?: "Check the numbers.")
}

/** Names for the components of a vector: x, y, z, then x₄, x₅ … */
internal fun componentName(i: Int): String = if (i < 3) "xyz"[i].toString() else "x" + subscript(i + 1L)

/**
 * A titled row of boxes, one per component, that scrolls sideways. Gives back the components,
 * or null while any box is empty or not a number.
 */
@Composable
internal fun VectorRow(model: AppViewModel, key: String, title: String, size: Int, defaults: List<String>): List<Double>? {
    val entries = List(size) { readEntry(model, "$key.$it", defaults.getOrElse(it) { "0" }) }
    Text(title, style = MaterialTheme.typography.labelLarge)
    Sideways(Modifier.fillMaxWidth()) {
        entries.forEachIndexed { i, entry ->
            ValueBox(model, "$key.$i", componentName(i), entry, Modifier.width(88.dp).padding(end = 6.dp))
        }
    }
    val values = entries.map { it.value }
    return if (values.any { it == null }) null else values.filterNotNull()
}
