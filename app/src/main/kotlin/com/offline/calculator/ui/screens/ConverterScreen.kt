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
import androidx.compose.ui.text.TextRange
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
import com.offline.calculator.calc.Tone
import com.offline.calculator.convert.Bases
import com.offline.calculator.convert.ConverterUnits
import com.offline.calculator.convert.Units
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.mathedit.Node
import com.offline.calculator.ui.common.ExpressionField
import com.offline.calculator.ui.common.IconKey
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.common.SimpleKeypad
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.ToolbarHeight
import com.offline.calculator.ui.common.applyNumberKey
import java.math.BigInteger

private val unitColumn = 140.dp

@Composable
fun ConverterScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val units = model.converterUnits
    val input = model.converterField
    val bases = units.isOperations
    val categories = Units.categories.map { it.name } + "Operations"
    // In Operations the "units" are number bases.
    val category = if (bases) null else Units.categories[units.category]
    val unitNames = category?.units?.map { "${it.name} (${it.symbol})" }
        ?: Bases.range.map { "${Bases.name(it)} ($it)" }
    fun shortName(index: Int) = category?.units?.get(index)?.name ?: Bases.name(Bases.range.first + index)
    fun symbol(index: Int) = category?.units?.get(index)?.symbol ?: "₍${subscript(Bases.range.first + index)}₎"
    val fromBase = Bases.range.first + units.from

    var problem: String? = null
    val whole: BigInteger? = if (!bases) null else try {
        Bases.evaluate(input.text, fromBase)
    } catch (e: CalcException) {
        problem = e.message
        null
    }
    val value: Double? = if (bases) null else try {
        ExpressionParser.evaluate(input.text)
    } catch (_: CalcException) {
        null
    }
    val ready = value != null || whole != null
    fun converted(index: Int): String = when {
        category == null -> whole?.let { Bases.format(it, Bases.range.first + index) } ?: "—"
        else -> value?.let {
            NumberFormat.format(Units.convert(it, category.units[units.from], category.units[index]), 10)
        } ?: "—"
    }

    fun change(next: TextFieldValue) = model.convert(field = next)

    fun press(key: SciKey) {
        applyNumberKey(model.converterField, key)?.let(::change)
    }

    // Base keys insert symbols, so backspace removes exactly one character.
    fun pressBase(key: SciKey) {
        val field = model.converterField
        val start = field.selection.min
        val end = field.selection.max
        when (val command = key.primary) {
            is Cmd.Type -> {
                val text = field.text.replaceRange(start, end, command.token.code)
                change(TextFieldValue(text, TextRange(start + command.token.code.length)))
            }
            Cmd.Delete -> {
                val from = if (start == end) (start - 1).coerceAtLeast(0) else start
                change(TextFieldValue(field.text.removeRange(from, end), TextRange(from)))
            }
            Cmd.Clear -> change(TextFieldValue(""))
            else -> Unit
        }
    }

    fun selectCategory(index: Int) {
        val next = if (index == Units.categories.size) ConverterUnits.operations() else ConverterUnits(category = index)
        // Numbers in another base mean nothing to the unit categories, and the other way round.
        val keep = next.isOperations == bases
        model.convert(next, if (keep) input else TextFieldValue("1", TextRange(1)))
    }

    fun swap() {
        val result = whole?.let { Bases.format(it, Bases.range.first + units.to) }
        // Swapping bases carries the result across, so it keeps the same value.
        if (result != null) model.convert(units.swapped(), TextFieldValue(result, TextRange(result.length)))
        else model.convert(units.swapped())
    }

    @Composable
    fun Fields(modifier: Modifier) {
        Column(modifier) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    enabled = ready,
                    onClick = {
                        model.record(
                            "${input.text} ${symbol(units.from)} → ${symbol(units.to)}", converted(units.to),
                        )
                    },
                ) { Text("Save to history") }
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    Picker(categories[units.category], categories, Modifier.width(180.dp), ::selectCategory)
                }
            }

            // Source and target stay put; only the unit list below scrolls.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker(shortName(units.from), unitNames, Modifier.width(unitColumn)) { model.convert(units.copy(from = it)) }
                Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    ExpressionField(
                        input, ::change, settings.systemKeyboard, TextStyle(fontSize = 32.sp), Modifier.fillMaxWidth(),
                    )
                }
                Text(symbol(units.from))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(unitColumn), contentAlignment = Alignment.Center) {
                    IconKey(R.drawable.ic_swap, "Swap", settings) { swap() }
                }
                HorizontalDivider(Modifier.weight(1f), thickness = 2.dp, color = MaterialTheme.colorScheme.outline)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker(shortName(units.to), unitNames, Modifier.width(unitColumn)) { model.convert(units.copy(to = it)) }
                Answer(converted(units.to), Modifier.weight(1f).padding(horizontal = 8.dp))
                Text(symbol(units.to))
            }
            if (bases) {
                Text(
                    problem ?: "& AND · | OR · ⊕ XOR · ~ NOT · ≪ ≫ shift · % remainder. Whole numbers only.",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (problem != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            HorizontalDivider(Modifier.padding(top = 4.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                unitNames.indices.forEach { index ->
                    Row(Modifier.fillMaxWidth().clickable { model.convert(units.copy(to = index)) }.padding(vertical = 8.dp)) {
                        Text(shortName(index), Modifier.padding(end = 12.dp))
                        Sideways(Modifier.weight(1f), end = true) {
                            Text("${converted(index)} ${symbol(index)}", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun Keys(modifier: Modifier) {
        if (bases) ScientificKeypad(baseKeys(fromBase), settings, ::pressBase, modifier)
        else ScientificKeypad(ScientificKeys.converter, settings, ::press, modifier)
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
                if (showKeys) {
                    SimpleKeypad(
                        model, settings, if (bases) baseKeys(fromBase) else ScientificKeys.converter,
                        if (bases) ::pressBase else ::press, panelHeight,
                    )
                }
            }
        }
    }
}

private fun subscript(number: Int) = number.toString().map { "₀₁₂₃₄₅₆₇₈₉"[it - '0'] }.joinToString("")

/** Operations on top, then exactly the digits the source base has. */
private fun baseKeys(base: Int): List<List<SciKey>> {
    fun key(label: String, code: String = label, tone: Tone = Tone.FUNCTION) =
        SciKey(label, Cmd.Type(Node.Token(label, code)), tone = tone)
    val operations = listOf(
        listOf(
            key("AND", "&"), key("OR", "|"), key("XOR", "⊕"), key("NOT", "~"), key("mod", "%"),
            SciKey("DEL", Cmd.Delete, tone = Tone.ACTION), SciKey("AC", Cmd.Clear, tone = Tone.ACTION),
        ),
        listOf(key("<<", "≪"), key(">>", "≫"), key("("), key(")"), key("+"), key("−"), key("×"), key("÷")),
    )
    val digits = (0 until base).map { it.toString(base).uppercase() }
    val columns = if (base <= 10) 5 else 6
    return operations + digits.chunked(columns).map { row -> row.map { key(it, tone = Tone.NUMBER) } }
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
