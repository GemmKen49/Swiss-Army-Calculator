package com.offline.calculator.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.Question
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat

/** The pop-ups: key menus, CALC values, and picking a memory letter for STO and RCL. */
@Composable
fun QuestionDialog(model: AppViewModel, question: Question) {
    val session = question.session
    when (val prompt = question.prompt) {
        is Prompt.Menu -> {
            val (title, items) = when (prompt.kind) {
                MenuKind.CONSTANTS -> "Constants" to ScientificKeys.constants.map { (name, command) ->
                    name to { model.ask(session.run(command), session) }
                }
                MenuKind.CONVERSIONS -> "Unit conversion" to ScientificKeys.conversions.map { (name, command) ->
                    name to { model.ask(session.run(command), session) }
                }
                MenuKind.ANGLES -> {
                    // DRG switches the angle mode, or marks the unit of a single value.
                    val graph = session !== model.calculator
                    val tab = model.book.tab
                    val current = if (graph) tab.angle else model.settings.value.angleMode
                    val modes: List<Pair<String, () -> Unit>> = AngleMode.entries.map { mode ->
                        val mark = if (mode == current) "  ✓" else ""
                        "Switch to ${mode.name}$mark" to {
                            if (graph) model.updateTab(tab.id) { it.copy(angle = mode) }
                            else model.update { it.copy(angleMode = mode) }
                        }
                    }
                    val values: List<Pair<String, () -> Unit>> = ScientificKeys.angles.map { (name, command) ->
                        name to { model.ask(session.run(command), session) }
                    }
                    "Angle" to modes + values
                }
                MenuKind.CLEAR -> "Clear" to listOf<Pair<String, () -> Unit>>(
                    "All lines" to { session.clearLines() },
                    "Memories and Ans" to { model.calculator.clearMemories() },
                )
            }
            Choices(model, title, items)
        }
        is Prompt.Store -> Choices(
            model,
            "Store ${NumberFormat.format(prompt.value)} in",
            ExpressionParser.VARIABLES.map { name ->
                val current = prompt.variables[name]?.let { "  (now ${NumberFormat.format(it)})" }.orEmpty()
                "$name$current" to { session.store(name, prompt.value) }
            },
        )
        is Prompt.Recall -> Choices(
            model,
            "Recall",
            ExpressionParser.VARIABLES.map { name ->
                // Graphs share the calculator's memories.
                "$name = ${NumberFormat.format(model.notebook.variables[name] ?: 0.0)}" to { session.recall(name) }
            },
        )
        is Prompt.Values -> {
            var texts by remember(prompt) {
                mutableStateOf(prompt.variables.mapValues { NumberFormat.format(it.value, 15) })
            }
            // Each box accepts an expression such as 2÷3 as well as a plain number.
            val values = texts.mapValues { (_, text) -> runCatching { ExpressionParser.evaluate(text) }.getOrNull() }
            AlertDialog(
                onDismissRequest = model::dismissQuestion,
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
                        onClick = {
                            model.dismissQuestion()
                            session.calculateWith(values.mapValues { it.value ?: 0.0 })
                        },
                    ) { Text("Calculate") }
                },
                dismissButton = { TextButton(onClick = model::dismissQuestion) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun Choices(model: AppViewModel, title: String, items: List<Pair<String, () -> Unit>>) {
    AlertDialog(
        onDismissRequest = model::dismissQuestion,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                items.forEach { (name, action) ->
                    Text(
                        name,
                        Modifier.fillMaxWidth().clickable {
                            model.dismissQuestion()
                            action()
                        }.padding(vertical = 12.dp),
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = model::dismissQuestion) { Text("Cancel") } },
    )
}
