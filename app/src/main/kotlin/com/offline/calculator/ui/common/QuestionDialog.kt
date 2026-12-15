package com.offline.calculator.ui.common

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.Question
import com.offline.calculator.calc.CalcMode
import com.offline.calculator.calc.EditorSession
import com.offline.calculator.calc.MemoryName
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import kotlinx.coroutines.launch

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
                    val graph = session !== model.calculator && session !== model.solver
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
                MenuKind.RELATIONS -> "Compare with" to ScientificKeys.relations.map { (name, command) ->
                    name to { model.ask(session.run(command), session) }
                }
                MenuKind.CLEAR -> "Clear" to listOf<Pair<String, () -> Unit>>(
                    "All lines" to { session.clearLines() },
                    "Memories and Ans" to { model.calculator.clearMemories() },
                )
                MenuKind.MODE -> "Mode" to CalcMode.entries.map { mode ->
                    val mark = if (mode == model.mode) "  ✓" else ""
                    "${mode.label}$mark" to { model.chooseMode(mode) }
                }
            }
            Choices(model, title, items)
        }
        is Prompt.Store -> StoreDialog(model, session, prompt.value)
        Prompt.Recall -> {
            // Graphs and the solver share the calculator's memories.
            val stored = MemoryName.all(model.notebook)
            if (stored.isEmpty()) {
                val context = LocalContext.current
                LaunchedEffect(prompt) {
                    Toast.makeText(
                        context,
                        "Nothing stored yet. Use STO (SHIFT RCL) to save a value under a letter or symbol.",
                        Toast.LENGTH_LONG,
                    ).show()
                    model.dismissQuestion()
                }
            } else {
                Choices(model, "Recall", stored.map { (name, value) ->
                    "$name = ${NumberFormat.format(value)}" to { session.recall(name) }
                })
            }
        }
        is Prompt.Exponent -> ExponentDialog(model, session, prompt.value, prompt.current)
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

/** STO: type a letter or symbol of up to three characters to keep the value under. */
@Composable
private fun StoreDialog(model: AppViewModel, session: EditorSession, value: Double) {
    var name by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val existing = MemoryName.all(model.notebook).toMap()[name]
    fun save() {
        if (name.isEmpty()) return
        model.calculator.store(name, value)
        // The line being edited keeps its own copy of the memories until it next changes.
        if (session !== model.calculator) session.store(name, value)
        model.dismissQuestion()
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = model::dismissQuestion,
        title = { Text("Store ${NumberFormat.format(value)} as") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = MemoryName.clean(it) },
                label = { Text("Letter or symbol") },
                supportingText = {
                    Text(existing?.let { "Replaces ${NumberFormat.format(it)}" } ?: "Up to ${MemoryName.MAX} characters")
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = ::save, enabled = name.isNotEmpty()) { Text("Store") } },
        dismissButton = { TextButton(onClick = model::dismissQuestion) { Text("Cancel") } },
    )
}

private val wheelRow = 44.dp
private const val WHEEL_SHOWN = 5

/** ENG: spin to choose the power of ten; the middle row is the one used. */
@Composable
private fun ExponentDialog(model: AppViewModel, session: EditorSession, value: Double, current: Int) {
    val order = NumberFormat.order(value)
    // Plain notation (power 0) is always within reach.
    val powers = remember(value) { (minOf(order - 9, 0)..maxOf(order + 9, 0)).toList() }
    val list = rememberLazyListState(powers.indexOf(current).coerceAtLeast(0))
    val rowPixels = with(LocalDensity.current) { wheelRow.toPx() }
    val selected by remember {
        derivedStateOf {
            val past = if (list.firstVisibleItemScrollOffset > rowPixels / 2) 1 else 0
            (list.firstVisibleItemIndex + past).coerceIn(0, powers.lastIndex)
        }
    }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = model::dismissQuestion,
        title = { Text("Engineering notation") },
        text = {
            Box(Modifier.fillMaxWidth().height(wheelRow * WHEEL_SHOWN), contentAlignment = Alignment.Center) {
                Surface(
                    Modifier.fillMaxWidth().height(wheelRow),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {}
                LazyColumn(
                    state = list,
                    flingBehavior = rememberSnapFlingBehavior(list),
                    contentPadding = PaddingValues(vertical = wheelRow * (WHEEL_SHOWN / 2)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(powers.size) { index ->
                        Box(
                            Modifier.fillMaxWidth().height(wheelRow).clickable {
                                scope.launch { list.animateScrollToItem(index) }
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                NumberFormat.withExponent(value, powers[index]),
                                maxLines = 1,
                                fontSize = if (index == selected) 24.sp else 18.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                model.dismissQuestion()
                session.setExponent(powers[selected])
            }) { Text("Use") }
        },
        dismissButton = { TextButton(onClick = model::dismissQuestion) { Text("Cancel") } },
    )
}
