package com.offline.calculator.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.MemoryMode
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.ui.common.KeyboardCapture
import com.offline.calculator.ui.common.MathView
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.theme.Style

@Composable
fun CalculatorScreen(model: AppViewModel, settings: Settings) {
    var reopen by remember { mutableIntStateOf(0) }
    val showKeys = !settings.systemKeyboard

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        val landscape = maxWidth > maxHeight && showKeys
        // The keypad, including its control row, never takes more than half of the screen.
        val keypadHeight = maxHeight * 0.5f
        val onTapDisplay = { reopen++; Unit }
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Display(model, settings, onTapDisplay, Modifier.weight(0.45f).fillMaxHeight().padding(end = 8.dp))
                Column(Modifier.weight(0.55f).fillMaxHeight()) {
                    Toolbar(model, settings)
                    Keys(model, settings, Modifier.weight(1f).fillMaxWidth())
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                Display(model, settings, onTapDisplay, Modifier.weight(1f).fillMaxWidth())
                // The phone keyboard replaces the built-in keys while it is in use.
                if (showKeys) {
                    Column(Modifier.fillMaxWidth().height(keypadHeight)) {
                        Toolbar(model, settings)
                        Keys(model, settings, Modifier.weight(1f).fillMaxWidth())
                    }
                } else {
                    Toolbar(model, settings)
                }
            }
        }
        if (settings.systemKeyboard) KeyboardCapture(reopen, model::type, model::backspace)
    }
    model.prompt?.let { PromptDialog(model, it) }
}

@Composable
private fun Keys(model: AppViewModel, settings: Settings, modifier: Modifier) {
    ScientificKeypad(
        rows = if (settings.functionKeys) ScientificKeys.functions else ScientificKeys.numbers,
        settings = settings,
        onKey = model::press,
        modifier = modifier,
        shift = model.notebook.shift,
        alpha = model.notebook.alpha || model.notebook.memoryMode != null,
    )
}

/** SHIFT, ALPHA, cursor arrows, new line and the layout switch: visible with both layouts. */
@Composable
private fun Toolbar(model: AppViewModel, settings: Settings) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(44.dp).padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        @Composable
        fun Tool(label: String, weight: Float = 1f, selected: Boolean = false, onClick: () -> Unit) {
            Surface(
                onClick = onClick,
                modifier = Modifier.weight(weight).fillMaxHeight(),
                shape = Style.keyShape(settings.keyShape),
                color = if (selected) colors.primary else colors.secondaryContainer,
                contentColor = if (selected) colors.onPrimary else colors.onSecondaryContainer,
            ) {
                Box(contentAlignment = Alignment.Center) { Text(label, fontSize = 13.sp, maxLines = 1, softWrap = false) }
            }
        }
        Tool("SHIFT", 1.4f, model.notebook.shift) { model.toggleShift() }
        Tool("ALPHA", 1.4f, model.notebook.alpha) { model.toggleAlpha() }
        Tool("◀") { model.left() }
        Tool("▲") { model.vertical(true) }
        Tool("▼") { model.vertical(false) }
        Tool("▶") { model.right() }
        Tool("⏎") { model.newLine() }
        Tool(if (settings.functionKeys) "123" else "ƒ(x)", 1.4f) { model.update { it.copy(functionKeys = !it.functionKeys) } }
    }
}

@Composable
private fun Display(model: AppViewModel, settings: Settings, onTap: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val state = model.notebook
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val status = when (state.memoryMode) {
                MemoryMode.STORE -> "STO: pick a letter"
                MemoryMode.RECALL -> "RCL: pick a letter"
                null -> listOfNotNull(
                    "S".takeIf { state.shift }, "A".takeIf { state.alpha }, "hyp".takeIf { state.hyp },
                    "M".takeIf { (state.variables['M'] ?: 0.0) != 0.0 },
                ).joinToString("  ")
            }
            Text(status, Modifier.weight(1f), color = colors.primary, style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = {
                model.update { it.copy(angleMode = AngleMode.entries[(it.angleMode.ordinal + 1) % AngleMode.entries.size]) }
            }) { Text(settings.angleMode.name) }
            TextButton(onClick = { model.update { it.copy(systemKeyboard = !it.systemKeyboard) } }) {
                Text(if (settings.systemKeyboard) "Keypad" else "⌨ Keyboard")
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val widthPx = with(LocalDensity.current) { maxWidth.toPx() }
            val minHeight = maxHeight
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onTap,
                ).heightIn(min = minHeight),
            ) {
                state.lines.forEachIndexed { index, line ->
                    val active = index == state.active
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(if (active && state.lines.size > 1) colors.surfaceContainerLow else Color.Transparent)
                            .padding(vertical = 4.dp),
                    ) {
                        MathView(
                            nodes = line.editor.nodes,
                            size = Style.mathSize,
                            color = colors.onSurface,
                            maxWidth = widthPx - 12f,
                            cursor = if (active) line.editor.cursor else null,
                            cursorColor = colors.primary,
                            onTap = { cursor ->
                                model.select(index, cursor)
                                onTap()
                            },
                        )
                        val answer = line.answer
                        val preview = if (active) model.preview() else null
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                            when {
                                line.error != null -> Text(line.error, color = colors.error)
                                answer != null -> MathView(answer.nodes(), Style.answerSize, colors.primary, widthPx - 12f)
                                preview != null -> Text("= $preview", color = colors.onSurfaceVariant, fontSize = 20.sp)
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun PromptDialog(model: AppViewModel, prompt: Prompt) {
    when (prompt) {
        is Prompt.Menu -> {
            val title: String
            val items: List<Pair<String, () -> Unit>>
            when (prompt.kind) {
                MenuKind.CONSTANTS -> {
                    title = "Constants"
                    items = ScientificKeys.constants.map { (name, command) -> name to { model.run(command) } }
                }
                MenuKind.CONVERSIONS -> {
                    title = "Unit conversion"
                    items = ScientificKeys.conversions.map { (name, command) -> name to { model.run(command) } }
                }
                MenuKind.ANGLES -> {
                    title = "Angle unit of a value"
                    items = ScientificKeys.angles.map { (name, command) -> name to { model.run(command) } }
                }
                MenuKind.CLEAR -> {
                    title = "Clear"
                    items = listOf<Pair<String, () -> Unit>>(
                        "All lines" to { model.clearLines() },
                        "Memories and Ans" to { model.clearMemories() },
                    )
                }
            }
            AlertDialog(
                onDismissRequest = model::dismissPrompt,
                title = { Text(title) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        items.forEach { (name, action) ->
                            Text(name, Modifier.fillMaxWidth().clickable(onClick = action).padding(vertical = 12.dp))
                        }
                    }
                },
                confirmButton = { TextButton(onClick = model::dismissPrompt) { Text("Cancel") } },
            )
        }
        is Prompt.Values -> {
            var texts by remember(prompt) {
                mutableStateOf(prompt.variables.mapValues { NumberFormat.format(it.value, 15) })
            }
            // Each box accepts an expression such as 2÷3 as well as a plain number.
            val values = texts.mapValues { (_, text) -> runCatching { ExpressionParser.evaluate(text) }.getOrNull() }
            AlertDialog(
                onDismissRequest = model::dismissPrompt,
                title = { Text("CALC: enter values") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        texts.forEach { (name, text) ->
                            OutlinedTextField(
                                value = text,
                                onValueChange = { texts = texts + (name to it) },
                                label = { Text(name.toString()) },
                                isError = values[name] == null,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = values.values.all { it != null },
                        onClick = { model.calculateWith(values.mapValues { it.value ?: 0.0 }) },
                    ) { Text("Calculate") }
                },
                dismissButton = { TextButton(onClick = model::dismissPrompt) { Text("Cancel") } },
            )
        }
    }
}
