package com.offline.calculator.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.calc.Tone
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.matrix.MATRIX_LIMIT
import com.offline.calculator.matrix.MATRIX_MAX
import com.offline.calculator.matrix.Matrix
import com.offline.calculator.matrix.MatrixState
import com.offline.calculator.matrix.MatrixValue
import com.offline.calculator.mathedit.Node
import com.offline.calculator.ui.common.KeyAction
import com.offline.calculator.ui.common.KeypadField
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.common.SimpleKeypad
import com.offline.calculator.ui.common.PanelKey
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.applyKey
import com.offline.calculator.ui.common.applyNumberKey
import com.offline.calculator.ui.common.keysAway

/** Where the keys type: a box of the matrix, or this for the calculation line. */
private const val CALCULATION = -1

private fun matrixKey(label: String, code: String = label) = SciKey(label, Cmd.Type(Node.Token(label, code)))

/** Keys on the bar above the number pad; they always type into the calculation line. */
private val matrixBar = listOf(
    matrixKey("det", "det("), matrixKey("x⁻¹", "⁻¹"), matrixKey("xᵀ", "ᵀ"), matrixKey("^"), matrixKey("("), matrixKey(")"),
)

/** Pieces that DEL removes in one go. */
private val pieces = listOf("det(", "Ans", "ans", "⁻¹")

/** Fill in matrices (A, B, C to start with; add more or rename them), then calculate with them. */
@Composable
fun MatrixScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val state = model.matrices
    val grid = state.grid
    var renaming by remember { mutableStateOf(false) }
    var inserting by remember { mutableStateOf(false) }
    val gridScroll = rememberScrollState()
    // Switching matrices puts the keys on the first box of the one now showing.
    var target by remember(state.selected, state.grid.name) { mutableIntStateOf(0) }
    val firstBox = remember { FocusRequester() }
    // With no keys to type on, no box keeps its focus; they come back to the first box when the keys do.
    val away = keysAway(settings)
    UnfocusWhen(away)
    LaunchedEffect(state.selected, state.grid.name, away) {
        if (away) return@LaunchedEffect
        withFrameNanos { }
        runCatching { firstBox.requestFocus() }
    }
    var cursor by remember(state.selected, target) { mutableStateOf(TextRange(Int.MAX_VALUE)) }
    // A box that no longer exists after shrinking falls back to the calculation.
    val focused = if (target != CALCULATION && (target / MATRIX_MAX >= grid.rows || target % MATRIX_MAX >= grid.cols)) {
        CALCULATION
    } else {
        target
    }

    fun text(index: Int) =
        if (index == CALCULATION) model.matrices.expression else model.matrices.grid.cells[index]

    fun value(index: Int): TextFieldValue {
        val text = text(index)
        val at = if (index == focused) cursor else TextRange(text.length)
        return TextFieldValue(text, TextRange(at.start.coerceAtMost(text.length), at.end.coerceAtMost(text.length)))
    }

    fun change(index: Int, next: TextFieldValue) {
        cursor = next.selection
        val current = model.matrices
        model.editMatrices(
            if (index == CALCULATION) {
                current.copy(expression = next.text)
            } else {
                current.withGrid(current.grid.with(index / MATRIX_MAX, index % MATRIX_MAX, next.text))
            },
        )
    }

    /** Types a matrix's name into the calculation, where its cursor is. */
    fun insertName(name: Char) {
        val calculation = text(CALCULATION)
        val field = if (focused == CALCULATION) value(CALCULATION) else TextFieldValue(calculation, TextRange(calculation.length))
        target = CALCULATION
        change(CALCULATION, applyKey(field, KeyAction.Insert(name.toString())))
    }

    fun press(key: SciKey) {
        val command = key.primary
        if (command == Cmd.Equals) {
            model.calculateMatrix()
            return
        }
        // Matrix keys always go to the calculation line.
        val to = if (key in matrixBar || key.label == "Ans") CALCULATION else focused
        val field = if (to == focused) value(to) else TextFieldValue(text(to), TextRange(text(to).length))
        target = to
        val before = field.text.take(field.selection.start)
        val piece = pieces.firstOrNull { before.endsWith(it) }
        val next = if (command == Cmd.Delete && field.selection.collapsed && piece != null) {
            val from = field.selection.start - piece.length
            TextFieldValue(field.text.removeRange(from, field.selection.start), TextRange(from))
        } else {
            applyNumberKey(field, key)
        }
        if (next != null) change(to, next)
    }

    val scroll = rememberScrollState()
    LaunchedEffect(model.matrixResult, model.matrixError) {
        if (model.matrixResult == null && model.matrixError == null) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        scroll.animateScrollTo(scroll.maxValue)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MatrixTabs(
                state,
                onSelect = { model.editMatrices(state.copy(selected = it)) },
                onAdd = { model.editMatrices(state.add()) },
                onRemove = { model.editMatrices(state.remove(it)) },
                onRename = { renaming = true },
                modifier = Modifier.weight(1f),
            )
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Size("Rows", grid.rows) { model.editMatrices(state.withGrid(grid.copy(rows = it))) }
                Size("Columns", grid.cols) { model.editMatrices(state.withGrid(grid.copy(cols = it))) }
                TextButton(onClick = { renaming = true }) { Text("Rename") }
            }
            // Up to four columns share the width; more scroll sideways.
            val wide = grid.cols > 4
            Column(
                if (wide) Modifier.horizontalScroll(gridScroll) else Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(grid.rows) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        repeat(grid.cols) { column ->
                            val index = row * MATRIX_MAX + column
                            val box = if (wide) Modifier.width(84.dp) else Modifier.weight(1f)
                            KeypadField(
                                value(index), { change(index, it) }, "${row + 1},${column + 1}",
                                settings.systemKeyboard, if (index == 0) box.focusRequester(firstBox) else box,
                            ) { target = index }
                        }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            KeypadField(
                value(CALCULATION), { change(CALCULATION, it) }, "Calculate, e.g. A×B or det(A)",
                settings.systemKeyboard, Modifier.fillMaxWidth(),
            ) { target = CALCULATION }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = model::calculateMatrix, modifier = Modifier.weight(1f)) { Text("Calculate") }
                // Pops up the matrices to put into the calculation.
                Box {
                    OutlinedButton(onClick = { inserting = true }) { Text("Insert matrix ▾") }
                    DropdownMenu(expanded = inserting, onDismissRequest = { inserting = false }) {
                        state.grids.forEach { each ->
                            DropdownMenuItem(
                                text = { Text("Matrix ${each.name}  (${each.rows}×${each.cols})") },
                                onClick = {
                                    insertName(each.name)
                                    inserting = false
                                },
                            )
                        }
                    }
                }
            }
            model.matrixError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            when (val result = model.matrixResult) {
                is MatrixValue.Number -> SelectionContainer {
                    Sideways(Modifier.fillMaxWidth(), end = true) {
                        Text(
                            NumberFormat.format(result.value), fontSize = 28.sp,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false,
                        )
                    }
                }
                is MatrixValue.Grid -> {
                    Result(result.matrix)
                    Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                        Text("Store in  ")
                        state.grids.indices.forEach { index ->
                            OutlinedButton(onClick = { model.storeMatrix(index) }, modifier = Modifier.padding(end = 6.dp)) {
                                Text("${state.grids[index].name}")
                            }
                        }
                    }
                }
                null -> Unit
            }
        }
        if (renaming) {
            RenameDialog(state, { renaming = false }) { name ->
                model.editMatrices(state.rename(state.selected, name))
                renaming = false
            }
        }
        if (!settings.systemKeyboard) {
            // The bar takes the place of the SHIFT / ALPHA row, so the keys are as tall as everywhere else.
            SimpleKeypad(model, settings, ScientificKeys.matrix, ::press, panelHeight) {
                matrixBar.forEach { key -> PanelKey(settings, key.label) { press(key) } }
            }
        }
    }
}

/** A label with − and + buttons for the number of rows or columns. */
@Composable
private fun Size(label: String, value: Int, onChange: (Int) -> Unit) {
    Text("$label ")
    TextButton(onClick = { onChange(value - 1) }, enabled = value > 1) { Text("−", fontSize = 22.sp) }
    Text("$value")
    TextButton(onClick = { onChange(value + 1) }, enabled = value < MATRIX_MAX) { Text("+", fontSize = 22.sp) }
}

/** The answer as a grid; wide ones scroll sideways. */
@Composable
private fun Result(matrix: Matrix) {
    SelectionContainer {
        Column(Modifier.horizontalScroll(rememberScrollState())) {
            repeat(matrix.rows) { row ->
                Row {
                    repeat(matrix.cols) { column ->
                        Text(
                            NumberFormat.format(matrix[row, column], 8),
                            Modifier.widthIn(min = 80.dp).padding(horizontal = 8.dp, vertical = 6.dp),
                            fontSize = 22.sp,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

/** Asks for a new one-letter name for the selected matrix. */
@Composable
private fun RenameDialog(state: MatrixState, onDismiss: () -> Unit, onSave: (Char) -> Unit) {
    var text by remember { mutableStateOf(state.grid.name.toString()) }
    val name = text.singleOrNull()
    val problem = when {
        name == null -> "Type one capital letter."
        name == state.grid.name -> null
        else -> state.nameProblem(state.selected, name)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename matrix ${state.grid.name}") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.takeLast(1).uppercase() },
                    label = { Text("Name") },
                    isError = problem != null,
                    singleLine = true,
                )
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name != null && problem == null, onClick = { name?.let(onSave) }) { Text("Rename") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** One tab for each matrix, like the graph's tabs: tap to open, tap the open one to rename, ✕ to remove, + to add. */
@Composable
private fun MatrixTabs(
    state: MatrixState,
    onSelect: (Int) -> Unit,
    onAdd: () -> Unit,
    onRemove: (Int) -> Unit,
    onRename: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.grids.forEachIndexed { index, grid ->
            val active = index == state.selected
            Surface(
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                color = if (active) colors.secondaryContainer else colors.surfaceContainer,
                contentColor = if (active) colors.onSecondaryContainer else colors.onSurfaceVariant,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Matrix ${grid.name}",
                        Modifier.clickable { if (active) onRename() else onSelect(index) }
                            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        maxLines = 1,
                    )
                    if (state.grids.size > 1) {
                        Text("✕", Modifier.clickable { onRemove(index) }.padding(horizontal = 10.dp, vertical = 10.dp))
                    }
                }
            }
        }
        if (state.grids.size < MATRIX_LIMIT) TextButton(onClick = onAdd) { Text("+", fontSize = 24.sp) }
    }
}
