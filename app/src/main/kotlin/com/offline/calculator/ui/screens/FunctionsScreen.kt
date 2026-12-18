package com.offline.calculator.ui.screens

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

private fun parseText(text: String, defs: Map<String, Expr>): Parsed =
    if (text.isBlank()) {
        Parsed(null, null)
    } else {
        try {
            Parsed(ExprParser.parse(text, defs), null)
        } catch (e: CalcException) {
            Parsed(null, e.message)
        }
    }

@Composable
private fun FunctionField(model: AppViewModel, key: String, label: String, default: String, error: String?) {
    OutlinedTextField(
        value = model.statPref(key, default),
        onValueChange = { model.setStatPref(key, it.take(200)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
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

/** Functions f(x) and g(x) typed in, and worked steps for evaluating, solving, composing and inverting them. */
@Composable
fun FunctionsScreen(model: AppViewModel) {
    val page = FunctionPage.entries.firstOrNull { it.name == model.statPref("fn.page") } ?: FunctionPage.EVALUATE
    UnfocusWhen(!phoneKeyboardOpen())
    val fText = model.statPref("fn.f", "2x + 3")
    val gText = model.statPref("fn.g", "x^2 - 1")
    val f = parseText(fText, emptyMap())
    val g = parseText(gText, f.expr?.let { mapOf("f" to it) } ?: emptyMap())
    val defs = buildMap {
        f.expr?.let { put("f", it) }
        g.expr?.let { put("g", it) }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FunctionField(model, "fn.f", "f(x) =", "2x + 3", f.error)
        FunctionField(model, "fn.g", "g(x) =  (optional, may use f)", "x^2 - 1", g.error)
        ChoiceRow(FunctionPage.entries, page, { it.label }, { model.setStatPref("fn.page", it.name) }, Modifier.fillMaxWidth())
        when (page) {
            FunctionPage.EVALUATE -> EvaluatePage(model, f, g)
            FunctionPage.SOLVE -> SolvePage(model, defs)
            FunctionPage.COMPOSITE -> CompositePage(model, f, g)
            FunctionPage.INVERSE -> InversePage(model, f, g)
            FunctionPage.QUADRATIC -> QuadraticPage(model, f, g)
        }
    }
}

@Composable
private fun EvaluatePage(model: AppViewModel, f: Parsed, g: Parsed) {
    Hint("Angles are in radians. Powers: x^2 or x². Roots: sqrt(x) or √x. Letters other than x are not allowed.")
    val at = ValueField(model, "fn.e.at", "x =", "2", Modifier.fillMaxWidth())
    if (at.value == null) {
        ErrorLine("Enter the value of x.")
        return
    }
    val a: Double = at.value
    if (f.expr == null && g.expr == null) Hint("Type f(x) above.")
    f.expr?.let { ShowWork(attempt { FunctionWork.evaluate(it, "f", a) }) }
    g.expr?.let { ShowWork(attempt { FunctionWork.evaluate(it, "g", a) }) }
}

@Composable
private fun SolvePage(model: AppViewModel, defs: Map<String, Expr>) {
    Hint("Type an equation in x. It can call f and g, such as f(x) = 11, f(x) = g(x) or f(g(x)) = 5. Without an = it is set equal to 0.")
    val text = TextBox(model, "fn.s.eq", "Equation", "f(x) = 11", Modifier.fillMaxWidth())
    if (text.isBlank()) return
    val sides = text.split('=')
    if (sides.size > 2) {
        ErrorLine("Use only one = sign.")
        return
    }
    val result = attempt {
        val left = ExprParser.parse(sides[0], defs)
        val right = if (sides.size == 2) ExprParser.parse(sides[1], defs) else ExprParser.parse("0")
        FunctionWork.solve(left, right)
    }
    ShowWork(result)
}

@Composable
private fun CompositePage(model: AppViewModel, f: Parsed, g: Parsed) {
    val fe = f.expr
    val ge = g.expr
    if (fe == null || ge == null) {
        Hint("Type both f(x) and g(x) above.")
        return
    }
    ShowWork(attempt { FunctionWork.composite(fe, "f", ge, "g") })
    ShowWork(attempt { FunctionWork.composite(ge, "g", fe, "f") })
    val open = model.statPref("fn.c.more", "0") == "1"
    Section("f(f(x)) and g(g(x))", isOpen = open, onToggle = { model.setStatPref("fn.c.more", if (open) "0" else "1") }) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
            ShowWork(attempt { FunctionWork.composite(fe, "f", fe, "f") })
            ShowWork(attempt { FunctionWork.composite(ge, "g", ge, "g") })
        }
    }
}

@Composable
private fun InversePage(model: AppViewModel, f: Parsed, g: Parsed) {
    val useG = model.statPref("fn.i.which", "f") == "g"
    ChoiceRow(listOf(false, true), useG, { if (it) "g(x)" else "f(x)" }, { model.setStatPref("fn.i.which", if (it) "g" else "f") })
    val chosen = if (useG) g.expr else f.expr
    if (chosen == null) {
        Hint("Type ${if (useG) "g" else "f"}(x) above.")
        return
    }
    ShowWork(attempt { FunctionWork.inverse(chosen, if (useG) "g" else "f") })
}

@Composable
private fun QuadraticPage(model: AppViewModel, f: Parsed, g: Parsed) {
    val source = model.statPref("fn.q.source", "own")
    ChoiceRow(listOf("own", "f", "g"), source, { if (it == "own") "Own a, b, c" else "From $it(x)" }, { model.setStatPref("fn.q.source", it) })
    var a: Double? = null
    var b: Double? = null
    var c: Double? = null
    if (source == "own") {
        val ea = readEntry(model, "fn.q.a", "1")
        val eb = readEntry(model, "fn.q.b", "-3")
        val ec = readEntry(model, "fn.q.c", "2")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ValueBox(model, "fn.q.a", "a", ea, Modifier.weight(1f))
            ValueBox(model, "fn.q.b", "b", eb, Modifier.weight(1f))
            ValueBox(model, "fn.q.c", "c", ec, Modifier.weight(1f))
        }
        a = ea.value
        b = eb.value
        c = ec.value
        if (a == null || b == null || c == null) {
            ErrorLine("Enter a number in each box.")
            return
        }
    } else {
        val chosen = if (source == "g") g.expr else f.expr
        if (chosen == null) {
            Hint("Type $source(x) above.")
            return
        }
        val poly = toPoly(chosen)
        if (poly == null || poly.degree != 2) {
            ErrorLine("$source(x) is not a quadratic (it needs an x² term and nothing worse than x²).")
            return
        }
        a = poly.c[2]
        b = poly.c[1]
        c = poly.c[0]
    }
    val (qa, qb, qc) = Triple(a ?: 0.0, b ?: 0.0, c ?: 0.0)
    ShowWork(attempt { FunctionWork.quadratic(qa, qb, qc) })
    ShowWork(attempt { FunctionWork.parabola(qa, qb, qc) })
}
