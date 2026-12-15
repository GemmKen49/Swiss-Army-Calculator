package com.offline.calculator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.data.Settings
import com.offline.calculator.solver.MAX_DEGREE
import com.offline.calculator.solver.MAX_UNKNOWNS
import com.offline.calculator.solver.SolverForm
import com.offline.calculator.solver.SolverKind
import com.offline.calculator.solver.UNKNOWNS
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.EditorPanel
import com.offline.calculator.ui.common.KeyboardCapture
import com.offline.calculator.ui.common.KeypadField
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.ToolbarHeight
import com.offline.calculator.ui.common.applyNumberKey

/** Equation mode: polynomials, simultaneous equations, or any one equation typed out. */
@Composable
fun EquationScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val form = model.solverForm
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ChoiceRow(SolverKind.entries, form.kind, { it.label }, { model.editSolver(form.copy(kind = it)) }, Modifier.weight(1f))
            TextButton(onClick = { model.ask(Prompt.Menu(MenuKind.MODE), model.solver) }) { Text("Mode") }
        }
        if (form.kind == SolverKind.EQUATION) {
            TypedEquation(model, settings, panelHeight, Modifier.weight(1f).fillMaxWidth())
        } else {
            Coefficients(model, settings, panelHeight, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** The calculator's editor, where = solves for x. */
@Composable
private fun TypedEquation(model: AppViewModel, settings: Settings, panelHeight: Dp, modifier: Modifier) {
    var reopen by remember { mutableIntStateOf(0) }
    val session = model.solver
    Column(modifier) {
        Text(
            "Type an equation such as cos(x) = x, then press =.",
            style = MaterialTheme.typography.labelMedium,
        )
        Display(model, settings, session, { reopen++ }, Modifier.weight(1f).fillMaxWidth())
        val panel = if (settings.systemKeyboard) Modifier else Modifier.height(panelHeight)
        EditorPanel(model, settings, session, ScientificKeys.graph, panel.fillMaxWidth())
    }
    if (settings.systemKeyboard) KeyboardCapture(reopen, session::type, session::backspace)
}

@Composable
private fun Coefficients(model: AppViewModel, settings: Settings, panelHeight: Dp, modifier: Modifier) {
    val form = model.solverForm
    var active by remember(form.kind) { mutableIntStateOf(0) }
    // Where the cursor sits in the active box; the text itself lives in the model.
    var cursor by remember(form.kind, active) { mutableStateOf(TextRange(Int.MAX_VALUE)) }
    val focused = active.coerceAtMost(form.boxes - 1)

    fun value(index: Int): TextFieldValue {
        val text = form.text(index)
        val at = if (index == focused) cursor else TextRange(text.length)
        return TextFieldValue(text, TextRange(at.start.coerceAtMost(text.length), at.end.coerceAtMost(text.length)))
    }

    fun change(index: Int, next: TextFieldValue) {
        cursor = next.selection
        model.editSolver(model.solverForm.with(index, next.text))
    }

    fun press(key: SciKey) {
        applyNumberKey(value(focused), key)?.let { change(focused, it) }
    }

    @Composable
    fun Box(index: Int, label: String, width: Modifier) {
        KeypadField(value(index), { change(index, it) }, label, settings.systemKeyboard, width) { active = index }
    }

    Column(modifier) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val letters = "abcdefghijk"
            if (form.kind == SolverKind.POLYNOMIAL) {
                ChoiceRow((2..MAX_DEGREE).toList(), form.degree, { "Degree $it" }, { model.editSolver(form.copy(degree = it)) })
                Text(polynomialShape(form), style = MaterialTheme.typography.titleMedium)
                (0..form.degree).chunked(3).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { Box(it, letters[it].toString(), Modifier.weight(1f)) }
                    }
                }
            } else {
                ChoiceRow((2..MAX_UNKNOWNS).toList(), form.unknowns, { "$it unknowns" }, { model.editSolver(form.copy(unknowns = it)) })
                Text(
                    (0 until form.unknowns).joinToString(" + ") { "${letters[it]}${UNKNOWNS[it]}" } + " = ${letters[form.unknowns]}",
                    style = MaterialTheme.typography.titleMedium,
                )
                repeat(form.unknowns) { equation ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(form.unknowns + 1) { column ->
                            Box(
                                equation * (form.unknowns + 1) + column,
                                "${letters[column]}${equation + 1}",
                                Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            Button(onClick = model::solveForm, modifier = Modifier.fillMaxWidth()) { Text("Solve") }
            SelectionContainer {
                Column {
                    model.solutions.forEach {
                        Sideways(Modifier.fillMaxWidth()) {
                            Text(
                                it, style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false,
                            )
                        }
                    }
                }
            }
        }
        if (!settings.systemKeyboard) {
            ScientificKeypad(
                ScientificKeys.converter, settings, ::press,
                Modifier.fillMaxWidth().height(panelHeight - ToolbarHeight),
            )
        }
    }
}

private fun polynomialShape(form: SolverForm): String {
    fun power(n: Int) = when (n) {
        0 -> ""
        1 -> "x"
        else -> "x" + n.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")
    }
    return (0..form.degree).joinToString(" + ") { "${"abcdefghijk"[it]}${power(form.degree - it)}" } + " = 0"
}
