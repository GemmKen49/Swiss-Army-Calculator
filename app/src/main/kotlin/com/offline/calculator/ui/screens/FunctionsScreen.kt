package com.offline.calculator.ui.screens

import com.offline.calculator.functions.numText
import com.offline.calculator.calc.MemoryName
import com.offline.calculator.functions.SymbolicWork
import com.offline.calculator.functions.quadraticParts
import com.offline.calculator.functions.freeLetters
import com.offline.calculator.functions.bindLetters
import com.offline.calculator.functions.LetterAssignment
import com.offline.calculator.ui.common.TabbedTool
import com.offline.calculator.ui.common.ToolTabs
import com.offline.calculator.ui.common.Dropdown
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.material3.TextButton
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.engine.CalcException
import com.offline.calculator.functions.Expr
import com.offline.calculator.functions.ExprParser
import com.offline.calculator.functions.FunctionWork
import com.offline.calculator.functions.Working
import com.offline.calculator.functions.toPoly
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.phoneKeyboardOpen

private enum class FunctionPage(val label: String) {
    EVALUATE("Evaluate"), SOLVE("Solve"), COMPOSITE("Composite"), INVERSE("Inverse"), QUADRATIC("Quadratic")
}

/** A function typed by the user, and why it could not be read if it could not. */
private class Parsed(val expr: Expr?, val error: String?)

private fun parseText(text: String, defs: Map<String, Expr>, stored: Map<String, Double>): Parsed =
    if (text.isBlank()) {
        Parsed(null, null)
    } else {
        try {
            Parsed(bindLetters(ExprParser.parse(text, defs), stored), null)
        } catch (e: CalcException) {
            Parsed(null, e.message)
        }
    }

/** One function of the list: its name, what was typed, and what that makes. */
private class Defined(val label: String, val text: String, val parsed: Parsed, val assignment: Pair<Char, String>?) {
    val expr get() = parsed.expr
}

private val LABEL = Regex("[A-Za-z][0-9]{0,2}")
private val FORBIDDEN_LABELS = setOf("x", "X", "e", "E", "y")

private fun defaultText(label: String) = when (label) {
    "f" -> "2x + 3"
    "g" -> "x^2 - 1"
    else -> ""
}

/** The names of the functions on this tab, in the order they were made; a new tab starts with f and g. */
private fun labelsOf(model: AppViewModel): List<String> =
    model.statPref("fn.list").ifBlank { "f,g" }.split(',').filter { it.isNotBlank() }

private fun saveLabels(model: AppViewModel, labels: List<String>) = model.setStatPref("fn.list", labels.joinToString(","))

/** Why [value], typed as an assignment such as a=2, cannot be stored, or the note that it was. */
private fun assignmentNote(model: AppViewModel, letter: Char, rhs: String): Pair<Boolean, String> {
    if (letter == 'x') return false to "x is the variable of the function, so it cannot be given a value"
    MemoryName.refusal(letter)?.let { return false to it }
    return try {
        val value = LetterAssignment.valueOf(rhs, model.storedLetters)
        true to "$letter = ${numText(value)} is stored"
    } catch (e: CalcException) {
        false to (e.message ?: "Check the value")
    }
}

/** Stores the value of a line such as a=2, if it is one and the value can be worked out. */
private fun storeIfAssignment(model: AppViewModel, text: String) {
    val (letter, rhs) = LetterAssignment.read(text) ?: return
    if (letter == 'x') return
    runCatching { LetterAssignment.valueOf(rhs, model.storedLetters) }.getOrNull()?.let { model.storeLetter(letter, it) }
}

@Composable
private fun FunctionField(model: AppViewModel, label: String, error: String?, note: String?, onRemove: (() -> Unit)?) {
    val key = "fn.$label"
    val message = error ?: note
    OutlinedTextField(
        value = model.statPref(key, defaultText(label)),
        onValueChange = {
            model.setStatPref(key, it.take(200))
            storeIfAssignment(model, it)
        },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("$label(x) =") },
        singleLine = true,
        isError = error != null,
        supportingText = message?.let { { Text(it) } },
        trailingIcon = onRemove?.let { remove -> { TextButton(onClick = remove) { Text("✕") } } },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
    )
}

/** Worked steps, each with what was done in small print, then the answer and any warnings. */
@Composable
private fun WorkingCard(w: Working) {
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        SelectionContainer {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(w.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                w.steps.forEach { step ->
                    Column {
                        Sideways(Modifier.fillMaxWidth()) { Text(step.text, maxLines = 1, softWrap = false) }
                        if (step.note != null) {
                            Text(step.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (w.answer != null) {
                    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
                        Sideways(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(w.answer, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1, softWrap = false)
                        }
                    }
                }
                w.warnings.forEach { Text("Note: $it", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

/** Shows the working, or why it could not be done. */
@Composable
private fun ShowWork(result: Attempt<Working>) {
    val w = result.value
    if (w != null) WorkingCard(w) else ErrorLine(result.error ?: "Check the function.")
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Functions with names of your own, and worked steps for evaluating, solving, composing and inverting them. */
@Composable
fun FunctionsScreen(model: AppViewModel) {
    val tabs = remember(model) { ToolTabs(model, "fn", "Functions", listOf("fn.")) }
    TabbedTool(tabs, "functions tab") { FunctionsBody(model) }
}

@Composable
private fun FunctionsBody(model: AppViewModel) {
    val page = FunctionPage.entries.firstOrNull { it.name == model.statPref("fn.page") } ?: FunctionPage.EVALUATE
    UnfocusWhen(!phoneKeyboardOpen())
    val stored = model.storedLetters
    val labels = labelsOf(model)
    // Each function may call the ones above it, and a letter with a stored value counts as that number.
    val defs = linkedMapOf<String, Expr>()
    val list = labels.map { label ->
        val text = model.statPref("fn.$label", defaultText(label))
        val assignment = LetterAssignment.read(text)
        val parsed = if (assignment != null) Parsed(null, null) else parseText(text, defs.toMap(), stored)
        parsed.expr?.let { defs[label] = it }
        Defined(label, text, parsed, assignment)
    }
    val usable = list.filter { it.expr != null }
    var adding by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        list.forEach { d ->
            val note = d.assignment?.let { (letter, rhs) -> assignmentNote(model, letter, rhs).second }
            val error = d.parsed.error ?: d.assignment?.let { (letter, rhs) -> assignmentNote(model, letter, rhs).takeIf { !it.first }?.second }
            FunctionField(
                model, d.label, error, note.takeIf { error == null },
                onRemove = if (list.size > 1) {
                    {
                        model.setStatPref("fn.${d.label}", "")
                        saveLabels(model, labels - d.label)
                    }
                } else null,
            )
        }
        TextButton(onClick = { adding = true }) { Text("+ Function") }
        ChoiceRow(FunctionPage.entries, page, { it.label }, { model.setStatPref("fn.page", it.name) }, Modifier.fillMaxWidth())
        when (page) {
            FunctionPage.EVALUATE -> EvaluatePage(model, usable)
            FunctionPage.SOLVE -> SolvePage(model, defs.toMap(), stored)
            FunctionPage.COMPOSITE -> CompositePage(model, usable)
            FunctionPage.INVERSE -> InversePage(model, usable)
            FunctionPage.QUADRATIC -> QuadraticPage(model, usable)
        }
    }
    if (adding) AddFunctionDialog(labels, onAdd = { label ->
        saveLabels(model, labels + label)
        adding = false
    }, onDismiss = { adding = false })
}

/** Asks for the name of a new function: a letter, and optionally digits, such as h or f2. */
@Composable
private fun AddFunctionDialog(existing: List<String>, onAdd: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    val problem = when {
        name.isEmpty() -> null
        !LABEL.matches(name) -> "A letter, then up to two digits, such as h or f2"
        name in FORBIDDEN_LABELS -> "$name is already used for something else (x, y, e)"
        name in existing -> "There is a function $name already"
        else -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New function") },
        text = {
            OutlinedTextField(
                name, { name = it.take(3) }, singleLine = true,
                label = { Text("Name") }, isError = problem != null,
                supportingText = { Text(problem ?: "Call it with its name, such as h(3), inside any function below it") },
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            )
        },
        confirmButton = { TextButton(enabled = name.isNotEmpty() && problem == null, onClick = { onAdd(name) }) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EvaluatePage(model: AppViewModel, functions: List<Defined>) {
    Hint("Angles are in radians. Powers: x^2 or x². Roots: sqrt(x) or √x. A letter such as a stays a letter in the answer until you type a=2 (in a function or the calculator).")
    val at = ValueField(model, "fn.e.at", "x =", "2", Modifier.fillMaxWidth())
    if (at.value == null) {
        ErrorLine("Enter the value of x.")
        return
    }
    val a: Double = at.value
    if (functions.isEmpty()) Hint("Type a function above.")
    functions.forEach { d -> d.expr?.let { ShowWork(attempt { FunctionWork.evaluate(it, d.label, a) }) } }
}

@Composable
private fun SolvePage(model: AppViewModel, defs: Map<String, Expr>, stored: Map<String, Double>) {
    Hint("Type an equation in x. It can call your functions, such as f(x) = 11, f(x) = g(x) or f(g(x)) = 5, and use letters such as a·x + 1 = 7. Without an = it is set equal to 0. A line like a=2 gives a its value.")
    val text = TextBox(model, "fn.s.eq", "Equation", "f(x) = 11", Modifier.fillMaxWidth())
    if (text.isBlank()) return
    LetterAssignment.read(text)?.takeIf { it.first != 'x' }?.let { (letter, rhs) ->
        // Typing an assignment here stores the letter, like the function boxes.
        val (ok, message) = assignmentNote(model, letter, rhs)
        if (ok) Hint(message) else ErrorLine(message)
        storeIfAssignment(model, text)
        return
    }
    val sides = text.split('=')
    if (sides.size > 2) {
        ErrorLine("Use only one = sign.")
        return
    }
    val result = attempt {
        val left = bindLetters(ExprParser.parse(sides[0], defs), stored)
        val right = if (sides.size == 2) bindLetters(ExprParser.parse(sides[1], defs), stored) else ExprParser.parse("0")
        FunctionWork.solve(left, right)
    }
    ShowWork(result)
}

/** A chooser for one of the functions, by name. Returns the chosen one, or null if there are none. */
@Composable
private fun PickFunction(model: AppViewModel, key: String, title: String, functions: List<Defined>, fallback: Int): Defined? {
    if (functions.isEmpty()) return null
    val chosen = functions.firstOrNull { it.label == model.statPref(key) } ?: functions[fallback.coerceIn(0, functions.lastIndex)]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title)
        Dropdown(functions, chosen, { "${it.label}(x)" }, Modifier.width(110.dp)) { model.setStatPref(key, it.label) }
    }
    return chosen
}

@Composable
private fun CompositePage(model: AppViewModel, functions: List<Defined>) {
    if (functions.size < 2) {
        Hint("Type at least two functions above.")
        return
    }
    val outer = PickFunction(model, "fn.c.outer", "Outer", functions, 0) ?: return
    val inner = PickFunction(model, "fn.c.inner", "Inner", functions, 1) ?: return
    val oe = outer.expr ?: return
    val ie = inner.expr ?: return
    ShowWork(attempt { FunctionWork.composite(oe, outer.label, ie, inner.label) })
    ShowWork(attempt { FunctionWork.composite(ie, inner.label, oe, outer.label) })
    val open = model.statPref("fn.c.more", "0") == "1"
    Section("${outer.label}(${outer.label}(x)) and ${inner.label}(${inner.label}(x))", isOpen = open, onToggle = { model.setStatPref("fn.c.more", if (open) "0" else "1") }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            ShowWork(attempt { FunctionWork.composite(oe, outer.label, oe, outer.label) })
            ShowWork(attempt { FunctionWork.composite(ie, inner.label, ie, inner.label) })
        }
    }
}

@Composable
private fun InversePage(model: AppViewModel, functions: List<Defined>) {
    val chosen = PickFunction(model, "fn.i.which", "Function", functions, 0)
    val expr = chosen?.expr
    if (chosen == null || expr == null) {
        Hint("Type a function above.")
        return
    }
    ShowWork(attempt { FunctionWork.inverse(expr, chosen.label) })
}

@Composable
private fun QuadraticPage(model: AppViewModel, functions: List<Defined>) {
    val source = model.statPref("fn.q.source", "own")
    val options = listOf("own") + functions.map { it.label }
    val picked = if (source in options) source else "own"
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("From")
        Dropdown(options, picked, { if (it == "own") "Own a, b, c" else "$it(x)" }, Modifier.width(170.dp)) { model.setStatPref("fn.q.source", it) }
    }
    val a: Double
    val b: Double
    val c: Double
    if (picked == "own") {
        val ea = readEntry(model, "fn.q.a", "1")
        val eb = readEntry(model, "fn.q.b", "-3")
        val ec = readEntry(model, "fn.q.c", "2")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ValueBox(model, "fn.q.a", "a", ea, Modifier.weight(1f))
            ValueBox(model, "fn.q.b", "b", eb, Modifier.weight(1f))
            ValueBox(model, "fn.q.c", "c", ec, Modifier.weight(1f))
        }
        a = ea.value ?: run { ErrorLine("Enter a number in each box."); return }
        b = eb.value ?: run { ErrorLine("Enter a number in each box."); return }
        c = ec.value ?: run { ErrorLine("Enter a number in each box."); return }
    } else {
        val chosen = functions.first { it.label == picked }.expr ?: return
        val poly = toPoly(chosen)
        if (poly == null || poly.degree != 2) {
            // A letter with no value can still be carried through the quadratic formula.
            val parts = quadraticParts(chosen)
            if (parts != null && freeLetters(chosen).isNotEmpty()) {
                ShowWork(attempt { SymbolicWork.quadratic(parts.first, parts.second, parts.third) })
                return
            }
            ErrorLine("$picked(x) is not a quadratic (it needs an x² term and nothing worse than x²).")
            return
        }
        a = poly.c[2]
        b = poly.c[1]
        c = poly.c[0]
    }
    ShowWork(attempt { FunctionWork.quadratic(a, b, c) })
    ShowWork(attempt { FunctionWork.parabola(a, b, c) })
}
