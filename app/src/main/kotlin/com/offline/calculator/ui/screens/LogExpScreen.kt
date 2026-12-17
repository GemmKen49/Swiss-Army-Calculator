package com.offline.calculator.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.logexp.LogExp
import com.offline.calculator.sequences.Show
import com.offline.calculator.trig.Verdict
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.phoneKeyboardOpen
import kotlin.math.E

private enum class LogPage(val label: String) {
    LOG("Logarithm"), LAWS("Laws"), SOLVE("Solve"), GROWTH("Growth")
}

/** Logarithms, their laws and the laws of exponents, equations with logs and powers, and growth and decay. */
@Composable
fun LogExpScreen(model: AppViewModel) {
    val page = LogPage.entries.firstOrNull { it.name == model.statPref("logexp.page") } ?: LogPage.LOG
    UnfocusWhen(!phoneKeyboardOpen())
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        ChoiceRow(LogPage.entries, page, { it.label }, { model.setStatPref("logexp.page", it.name) }, Modifier.fillMaxWidth())
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (page) {
                LogPage.LOG -> LogarithmPage(model)
                LogPage.LAWS -> LawsPage(model)
                LogPage.SOLVE -> SolvePage(model)
                LogPage.GROWTH -> GrowthPage(model)
            }
        }
    }
}

@Composable
private fun LogarithmPage(model: AppViewModel) {
    Text("log_b x is the power you raise b to in order to get x.", style = MaterialTheme.typography.bodySmall)
    val b = readEntry(model, "logexp.log.b", "2")
    val x = readEntry(model, "logexp.log.x", "8")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "logexp.log.b", "Base b", b, Modifier.weight(1f))
        ValueBox(model, "logexp.log.x", "Number x", x, Modifier.weight(1f))
    }
    if (b.value == null || x.value == null) {
        ErrorLine("Enter a number in each box.")
    } else {
        val answer = attempt { LogExp.log(b.value, x.value) }
        if (answer.value == null) {
            ErrorLine(answer.error ?: "Check the numbers.")
        } else {
            ResultLine("log_b x =", Show.value(answer.value))
            val natural = attempt { LogExp.log(E, x.value) }
            val common = attempt { LogExp.log(10.0, x.value) }
            ResultLine("ln x =", natural.value?.let { Show.value(it) } ?: (natural.error ?: ""))
            ResultLine("log₁₀ x =", common.value?.let { Show.value(it) } ?: (common.error ?: ""))
            if (natural.value != null) {
                val base = attempt { LogExp.log(E, b.value) }
                if (base.value != null) {
                    ResultLine(
                        "Change of base",
                        "ln x ÷ ln b = ${Show.short(natural.value)} ÷ ${Show.short(base.value)} = ${Show.short(answer.value)}",
                    )
                }
            }
        }
    }
    Section("Antilog: b to a power", startOpen = false) {
        val y = ValueField(model, "logexp.log.y", "Power y", "3", Modifier.fillMaxWidth().padding(vertical = 4.dp))
        if (b.value == null || y.value == null) {
            ErrorLine("Enter a base above and a power here.")
        } else {
            ResultLine("b^y =", Show.value(LogExp.power(b.value, y.value)))
        }
    }
}

@Composable
private fun LawsPage(model: AppViewModel) {
    val onLogs = model.statPref("logexp.laws", "LOGS") == "LOGS"
    ChoiceRow(listOf(true, false), onLogs, { if (it) "Logarithm laws" else "Exponent laws" }, { model.setStatPref("logexp.laws", if (it) "LOGS" else "EXPS") })
    Text(
        "Pick numbers and see each law tried on them. ✓ means both sides came out equal.",
        style = MaterialTheme.typography.bodySmall,
    )
    val b = readEntry(model, "logexp.laws.b", "2")
    val first = readEntry(model, if (onLogs) "logexp.laws.x" else "logexp.laws.m", if (onLogs) "8" else "5")
    val second = readEntry(model, if (onLogs) "logexp.laws.y" else "logexp.laws.n", if (onLogs) "4" else "3")
    val third = readEntry(model, "logexp.laws.k", "3")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "logexp.laws.b", "Base b", b, Modifier.weight(1f))
        ValueBox(model, if (onLogs) "logexp.laws.x" else "logexp.laws.m", if (onLogs) "x" else "m", first, Modifier.weight(1f))
        ValueBox(model, if (onLogs) "logexp.laws.y" else "logexp.laws.n", if (onLogs) "y" else "n", second, Modifier.weight(1f))
        if (onLogs) ValueBox(model, "logexp.laws.k", "Power k", third, Modifier.weight(1f))
    }
    val k = third.value
    if (b.value == null || first.value == null || second.value == null || (onLogs && k == null)) {
        ErrorLine("Enter a number in each box.")
        return
    }
    val laws = if (onLogs) LogExp.logLaws(b.value, first.value, second.value, k ?: 0.0) else LogExp.exponentLaws(b.value, first.value, second.value)
    laws.forEach { law ->
        val (mark, color) = when (law.verdict) {
            Verdict.HOLDS -> "✓" to MaterialTheme.colorScheme.primary
            Verdict.FAILS -> "✗" to MaterialTheme.colorScheme.error
            Verdict.UNDEFINED -> "—" to MaterialTheme.colorScheme.onSurfaceVariant
        }
        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text("$mark  ${law.name}", color = color, fontWeight = FontWeight.Bold)
            ResultLine("${law.left} =", Show.short(law.leftValue))
            ResultLine("${law.right} =", Show.short(law.rightValue))
        }
    }
}

@Composable
private fun SolvePage(model: AppViewModel) {
    val exponential = model.statPref("logexp.solve", "EXP") == "EXP"
    ChoiceRow(
        listOf(true, false), exponential,
        { if (it) "A·B^(Cx+D) = K" else "log_B(Cx+D) = K" },
        { model.setStatPref("logexp.solve", if (it) "EXP" else "LOG") },
    )
    val prefix = if (exponential) "logexp.sx." else "logexp.sl."
    Text(
        if (exponential) "Solves for x when a number times a power of B equals K, such as 3·2^(x+1) = 24."
        else "Solves for x when a logarithm to base B equals K, such as log₂(x + 1) = 3.",
        style = MaterialTheme.typography.bodySmall,
    )
    val a = readEntry(model, prefix + "a", "1")
    val b = readEntry(model, prefix + "b", "2")
    val c = readEntry(model, prefix + "c", "1")
    val d = readEntry(model, prefix + "d", "0")
    val k = readEntry(model, prefix + "k", "8")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (exponential) ValueBox(model, prefix + "a", "A", a, Modifier.weight(1f))
        ValueBox(model, prefix + "b", "B", b, Modifier.weight(1f))
        ValueBox(model, prefix + "c", "C", c, Modifier.weight(1f))
        ValueBox(model, prefix + "d", "D", d, Modifier.weight(1f))
        ValueBox(model, prefix + "k", "K", k, Modifier.weight(1f))
    }
    if ((exponential && a.value == null) || b.value == null || c.value == null || d.value == null || k.value == null) {
        ErrorLine("Enter a number in each box.")
        return
    }
    val solved = attempt {
        if (exponential) LogExp.solveExponential(a.value ?: 1.0, b.value, c.value, d.value, k.value)
        else LogExp.solveLogarithm(b.value, c.value, d.value, k.value)
    }
    if (solved.value == null) {
        ErrorLine(solved.error ?: "Check the numbers.")
        return
    }
    ResultLine("x =", Show.value(solved.value.value))
    Section("Working", startOpen = true) {
        solved.value.steps.forEach { step ->
            Text(step, modifier = Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun GrowthPage(model: AppViewModel) {
    Text(
        "P = P₀·e^(k·t). Leave exactly one box empty and it is worked out. A negative k is decay.",
        style = MaterialTheme.typography.bodySmall,
    )
    val p0 = readEntry(model, "logexp.g.p0", "100")
    val p = readEntry(model, "logexp.g.p", "")
    val k = readEntry(model, "logexp.g.k", "0.05")
    val t = readEntry(model, "logexp.g.t", "10")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "logexp.g.p0", "P₀ (start)", p0, Modifier.weight(1f))
        ValueBox(model, "logexp.g.p", "P (end)", p, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "logexp.g.k", "k (rate)", k, Modifier.weight(1f))
        ValueBox(model, "logexp.g.t", "t (time)", t, Modifier.weight(1f))
    }
    val boxes = listOf(p0, p, k, t)
    when {
        boxes.any { it.invalid } -> ErrorLine("Check the numbers.")
        boxes.count { it.blank } != 1 -> Text("Leave exactly one box empty.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else -> {
            val grown = attempt { LogExp.growth(p0.value, p.value, k.value, t.value) }
            if (grown.value == null) {
                ErrorLine(grown.error ?: "Check the numbers.")
            } else {
                ResultLine("${grown.value.name} =", Show.value(grown.value.value))
                grown.value.doublingOrHalfLife?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}
