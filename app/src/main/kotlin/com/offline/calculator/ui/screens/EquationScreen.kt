package com.offline.calculator.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.R
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.data.Settings
import com.offline.calculator.solver.MAX_DEGREE
import com.offline.calculator.solver.MAX_EQUATIONS
import com.offline.calculator.solver.MAX_UNKNOWNS
import com.offline.calculator.solver.SolverKind
import com.offline.calculator.solver.UNKNOWNS
import com.offline.calculator.ui.common.Dropdown
import com.offline.calculator.ui.common.EditorPanel
import com.offline.calculator.ui.common.KeyboardCapture
import com.offline.calculator.ui.common.KeypadField
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.common.SimpleKeypad
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.keypadPanel
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.ToolbarHeight
import com.offline.calculator.ui.common.applyNumberKey
import com.offline.calculator.ui.common.keysAway

private const val COEFFICIENT_LETTERS = "abcdefghijk"

/** Equation mode: a setup page first, then rows of equations to solve. */
@Composable
fun EquationScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val form = model.solverForm
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        if (!form.configured) {
            SetupPage(model)
            return@Column
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val title = when (form.kind) {
                SolverKind.POLYNOMIAL -> "Polynomial, degree ${form.degree}"
                SolverKind.SIMULTANEOUS -> "Simultaneous, ${form.unknowns} unknowns"
                SolverKind.EQUATION -> "Any equation"
            }
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { model.editSolver(form.copy(configured = false)) }) { Text("Setup") }
        }
        if (form.kind == SolverKind.EQUATION) {
            TypedEquation(model, settings, panelHeight, Modifier.weight(1f).fillMaxWidth())
        } else {
            Coefficients(model, settings, panelHeight, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

/** The kind of equation and its size, chosen before the equations are entered. */
@Composable
private fun SetupPage(model: AppViewModel) {
    val form = model.solverForm
    var kind by rememberSaveable { mutableStateOf(form.kind) }
    var degree by rememberSaveable { mutableIntStateOf(form.degree) }
    var unknowns by rememberSaveable { mutableIntStateOf(form.unknowns) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Equation setup", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        }
        Text("Type", style = MaterialTheme.typography.labelLarge)
        Dropdown(SolverKind.entries, kind, { it.label }, Modifier.fillMaxWidth()) { kind = it }
        when (kind) {
            SolverKind.POLYNOMIAL -> {
                Text("Degree n", style = MaterialTheme.typography.labelLarge)
                Dropdown((2..MAX_DEGREE).toList(), degree, { "n = $it" }, Modifier.fillMaxWidth()) { degree = it }
                Text(polynomialShape(degree), style = MaterialTheme.typography.titleMedium)
                Text("Each equation you add is solved on its own.", style = MaterialTheme.typography.labelMedium)
            }
            SolverKind.SIMULTANEOUS -> {
                Text("Unknowns n", style = MaterialTheme.typography.labelLarge)
                Dropdown((2..MAX_UNKNOWNS).toList(), unknowns, { "n = $it" }, Modifier.fillMaxWidth()) { unknowns = it }
                Text(systemShape(unknowns), style = MaterialTheme.typography.titleMedium)
                Text(
                    "Add as many equations as you like, up to $MAX_EQUATIONS: more than the unknowns, or fewer.",
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            SolverKind.EQUATION -> Text(
                "Type any equation such as cos(x) = x, or a calculation, and press =.",
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Button(onClick = { model.editSolver(form.created(kind, degree, unknowns)) }, modifier = Modifier.fillMaxWidth()) {
            Text("Create")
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
            "Type an equation such as cos(x) = x, or a calculation, then press =.",
            style = MaterialTheme.typography.labelMedium,
        )
        Display(model, settings, session, { reopen++ }, Modifier.weight(1f).fillMaxWidth())
        val panel = if (settings.systemKeyboard) Modifier else Modifier.height(settings.keypadPanel(panelHeight))
        EditorPanel(model, settings, session, ScientificKeys.graph, panel.fillMaxWidth())
    }
    if (settings.systemKeyboard) KeyboardCapture(reopen, session::type, session::backspace)
}

@Composable
private fun Coefficients(model: AppViewModel, settings: Settings, panelHeight: Dp, modifier: Modifier) {
    val form = model.solverForm
    var activeRow by remember(form.kind) { mutableIntStateOf(0) }
    var activeColumn by remember(form.kind) { mutableIntStateOf(0) }
    val row = activeRow.coerceAtMost(form.rows.lastIndex)
    val column = activeColumn.coerceAtMost(form.width - 1)
    // With no keys to type on, no box keeps its focus; the active box takes it back when the keys do.
    val away = keysAway(settings)
    UnfocusWhen(away)
    val boxes = remember(form.rows.size, form.width) { List(form.rows.size * form.width) { FocusRequester() } }
    LaunchedEffect(away) {
        if (!away) runCatching { boxes[(row * form.width + column).coerceIn(0, boxes.lastIndex)].requestFocus() }
    }
    // Where the cursor sits in the active box; the text itself lives in the model.
    var cursor by remember(form.kind, row, column) { mutableStateOf(TextRange(Int.MAX_VALUE)) }

    fun value(r: Int, c: Int): TextFieldValue {
        val text = form.text(r, c)
        val at = if (r == row && c == column) cursor else TextRange(text.length)
        return TextFieldValue(text, TextRange(at.start.coerceAtMost(text.length), at.end.coerceAtMost(text.length)))
    }

    fun change(r: Int, c: Int, next: TextFieldValue) {
        cursor = next.selection
        model.editSolver(model.solverForm.with(r, c, next.text))
    }

    fun press(key: SciKey) {
        applyNumberKey(value(row, column), key)?.let { change(row, column, it) }
    }

    fun label(c: Int) = when {
        form.kind == SolverKind.POLYNOMIAL -> COEFFICIENT_LETTERS[c].toString()
        c == form.unknowns -> "= const"
        else -> UNKNOWNS[c].toString()
    }

    Column(modifier) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                if (form.kind == SolverKind.POLYNOMIAL) polynomialShape(form.degree) else systemShape(form.unknowns),
                style = MaterialTheme.typography.titleSmall,
            )
            form.rows.forEachIndexed { r, _ ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Equation ${r + 1}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    IconButton(
                        onClick = { model.editSolver(model.solverForm.removeRow(r)) },
                        enabled = form.rows.size > 1,
                        modifier = Modifier.size(32.dp),
                    ) { Icon(painterResource(R.drawable.ic_delete), "Delete equation ${r + 1}", Modifier.size(18.dp)) }
                }
                // The boxes stay on one line and scroll sideways.
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(form.width) { c ->
                        KeypadField(
                            value(r, c), { change(r, c, it) }, label(c), settings.systemKeyboard,
                            Modifier.width(92.dp).focusRequester(boxes.getOrElse(r * form.width + c) { FocusRequester() }),
                        ) {
                            activeRow = r
                            activeColumn = c
                        }
                    }
                }
            }
            TextButton(
                onClick = { model.editSolver(model.solverForm.addRow()) },
                enabled = form.rows.size < MAX_EQUATIONS,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("+ Equation") }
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
            SimpleKeypad(model, settings, ScientificKeys.converter, ::press, panelHeight)
        }
    }
}

private fun polynomialShape(degree: Int): String {
    fun power(n: Int) = when (n) {
        0 -> ""
        1 -> "x"
        else -> "x" + n.toString().map { "⁰¹²³⁴⁵⁶⁷⁸⁹"[it - '0'] }.joinToString("")
    }
    return (0..degree).joinToString(" + ") { "${COEFFICIENT_LETTERS[it]}${power(degree - it)}" } + " = 0"
}

private fun systemShape(unknowns: Int) =
    (0 until unknowns).joinToString(" + ") { "${COEFFICIENT_LETTERS[it]}${UNKNOWNS[it]}" } + " = ${COEFFICIENT_LETTERS[unknowns]}"
