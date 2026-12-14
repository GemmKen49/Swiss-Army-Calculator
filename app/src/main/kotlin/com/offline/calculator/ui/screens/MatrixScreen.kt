package com.offline.calculator.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.calc.Tone
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.matrix.MATRIX_MAX
import com.offline.calculator.matrix.Matrix
import com.offline.calculator.matrix.MatrixValue
import com.offline.calculator.mathedit.Node
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.KeypadField
import com.offline.calculator.ui.common.ScientificKeypad
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.applyNumberKey

private const val NAMES = "ABC"

/** Where the keys type: a box of the matrix, or this for the calculation line. */
private const val CALCULATION = -1

private fun matrixKey(label: String, code: String = label) = SciKey(label, Cmd.Type(Node.Token(label, code)))

/** The extra row above the number pad. */
private val matrixRow = listOf(
    matrixKey("A"), matrixKey("B"), matrixKey("C"), matrixKey("Ans"), matrixKey("det", "det("),
    matrixKey("x⁻¹", "⁻¹"), matrixKey("xᵀ", "ᵀ"), matrixKey("^"),
    SciKey("=", Cmd.Equals, tone = Tone.EQUALS),
)

/** Pieces that DEL removes in one go. */
private val pieces = listOf("det(", "Ans", "⁻¹")

/** Fill in matrices A, B and C, then calculate with them. */
@Composable
fun MatrixScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    val state = model.matrices
    val grid = state.grid
    var target by remember(state.selected) { mutableIntStateOf(CALCULATION) }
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

    fun press(key: SciKey) {
        val command = key.primary
        if (command == Cmd.Equals) {
            model.calculateMatrix()
            return
        }
        // Matrix keys always go to the calculation line.
        val to = if (key in matrixRow) CALCULATION else focused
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
            ChoiceRow(
                listOf(0, 1, 2), state.selected, { "Matrix ${NAMES[it]}" },
                { model.editMatrices(state.copy(selected = it)) }, Modifier.weight(1f),
            )
            TextButton(onClick = { model.ask(Prompt.Menu(MenuKind.MODE), model.calculator) }) { Text("Mode") }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                Size("Rows", grid.rows) { model.editMatrices(state.withGrid(grid.copy(rows = it))) }
                Size("Columns", grid.cols) { model.editMatrices(state.withGrid(grid.copy(cols = it))) }
            }
            repeat(grid.rows) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(grid.cols) { column ->
                        val index = row * MATRIX_MAX + column
                        KeypadField(
                            value(index), { change(index, it) }, "${row + 1},${column + 1}",
                            settings.systemKeyboard, Modifier.weight(1f),
                        ) { target = index }
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            KeypadField(
                value(CALCULATION), { change(CALCULATION, it) }, "Calculate, e.g. A×B or det(A)",
                settings.systemKeyboard, Modifier.fillMaxWidth(),
            ) { target = CALCULATION }
            Button(onClick = model::calculateMatrix, modifier = Modifier.fillMaxWidth()) { Text("Calculate") }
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Store in  ")
                        repeat(3) { index ->
                            OutlinedButton(onClick = { model.storeMatrix(index) }, modifier = Modifier.padding(end = 6.dp)) {
                                Text("${NAMES[index]}")
                            }
                        }
                    }
                }
                null -> Unit
            }
        }
        if (!settings.systemKeyboard) {
            // The matrix keys use the space of the SHIFT / ALPHA row on other screens.
            ScientificKeypad(
                listOf(matrixRow) + ScientificKeys.converter, settings, ::press,
                Modifier.fillMaxWidth().height(panelHeight),
            )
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
