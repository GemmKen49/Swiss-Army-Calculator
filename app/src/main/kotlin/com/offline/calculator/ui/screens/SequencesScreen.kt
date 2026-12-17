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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.engine.CalcException
import com.offline.calculator.sequences.Arithmetic
import com.offline.calculator.sequences.GeneralSequence
import com.offline.calculator.sequences.Geometric
import com.offline.calculator.sequences.Run
import com.offline.calculator.sequences.Show
import com.offline.calculator.sequences.wholeNumber
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.Section
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.phoneKeyboardOpen

private enum class SequencePage(val label: String) {
    ARITHMETIC("Arithmetic"), GEOMETRIC("Geometric"), FORMULA("Formula"), RULE("Rule")
}

/** Arithmetic and geometric sequences and series, and sequences from a formula or a rule. */
@Composable
fun SequencesScreen(model: AppViewModel) {
    val page = SequencePage.entries.firstOrNull { it.name == model.statPref("seq.page") } ?: SequencePage.ARITHMETIC
    UnfocusWhen(!phoneKeyboardOpen())
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        ChoiceRow(SequencePage.entries, page, { it.label }, { model.setStatPref("seq.page", it.name) }, Modifier.fillMaxWidth())
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (page) {
                SequencePage.ARITHMETIC -> ArithmeticPage(model)
                SequencePage.GEOMETRIC -> GeometricPage(model)
                SequencePage.FORMULA -> FormulaPage(model)
                SequencePage.RULE -> RulePage(model)
            }
        }
    }
}

private fun termsText(terms: List<Double>, more: Boolean) =
    terms.joinToString(", ") { Show.short(it) } + if (more) ", …" else ""

@Composable
private fun ArithmeticPage(model: AppViewModel) {
    Text("aₙ = a + (n − 1)d, adding the same difference each time.", style = MaterialTheme.typography.bodySmall)
    val a = readEntry(model, "seq.a.a", "3")
    val d = readEntry(model, "seq.a.d", "4")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "seq.a.a", "First term a", a, Modifier.weight(1f))
        ValueBox(model, "seq.a.d", "Difference d", d, Modifier.weight(1f))
    }
    val nEntry = ValueField(model, "seq.a.n", "Term number n", "10", Modifier.fillMaxWidth())
    val n = wholeNumber(nEntry.value)
    if (a.value == null || d.value == null) {
        ErrorLine("Enter a number in each box.")
    } else if (n == null) {
        ErrorLine("n must be a whole number from 1.")
    } else {
        ResultLine("a${subscript(n)} =", Show.value(Arithmetic.term(a.value, d.value, n)))
        ResultLine("Sum of the first $n terms =", Show.value(Arithmetic.sum(a.value, d.value, n)))
        val shown = minOf(n, 12L).toInt()
        ResultLine("First terms", termsText(Arithmetic.terms(a.value, d.value, shown), n > shown))
        Section("Is a number a term?", startOpen = false) {
            val v = ValueField(model, "seq.a.v", "Number", "39", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            if (v.invalid) {
                ErrorLine("Check the number.")
            } else if (v.value != null) {
                val at = Arithmetic.positionOf(a.value, d.value, v.value)
                ResultLine(Show.short(v.value), if (at != null) "is term number $at" else "is not a term")
            }
        }
        Section("Find a and d from two terms", startOpen = false) {
            val p = ValueField(model, "seq.a.p", "Position p", "2", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            val ap = ValueField(model, "seq.a.ap", "Term at p", "7", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            val q = ValueField(model, "seq.a.q", "Position q", "5", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            val aq = ValueField(model, "seq.a.aq", "Term at q", "19", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            val pn = wholeNumber(p.value)
            val qn = wholeNumber(q.value)
            if (pn == null || qn == null || ap.value == null || aq.value == null) {
                ErrorLine("Positions must be whole numbers from 1, and both terms must be numbers.")
            } else {
                val fit = Arithmetic.fromTwoTerms(pn, ap.value, qn, aq.value)
                if (fit == null) ErrorLine("The two positions must be different.") else {
                    ResultLine("a =", Show.value(fit.first))
                    ResultLine("d =", Show.value(fit.second))
                }
            }
        }
    }
}

@Composable
private fun GeometricPage(model: AppViewModel) {
    Text("aₙ = a·rⁿ⁻¹, multiplying by the same ratio each time.", style = MaterialTheme.typography.bodySmall)
    val a = readEntry(model, "seq.g.a", "2")
    val r = readEntry(model, "seq.g.r", "3")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "seq.g.a", "First term a", a, Modifier.weight(1f))
        ValueBox(model, "seq.g.r", "Ratio r", r, Modifier.weight(1f))
    }
    val nEntry = ValueField(model, "seq.g.n", "Term number n", "5", Modifier.fillMaxWidth())
    val n = wholeNumber(nEntry.value)
    if (a.value == null || r.value == null) {
        ErrorLine("Enter a number in each box.")
    } else if (n == null) {
        ErrorLine("n must be a whole number from 1.")
    } else {
        ResultLine("a${subscript(n)} =", Show.value(Geometric.term(a.value, r.value, n)))
        ResultLine("Sum of the first $n terms =", Show.value(Geometric.sum(a.value, r.value, n)))
        val infinite = Geometric.infiniteSum(a.value, r.value)
        ResultLine("Sum to infinity", infinite?.let { Show.value(it) } ?: "none, it needs −1 < r < 1")
        val shown = minOf(n, 10L).toInt()
        ResultLine("First terms", termsText(Geometric.terms(a.value, r.value, shown), n > shown))
        Section("Is a number a term?", startOpen = false) {
            val v = ValueField(model, "seq.g.v", "Number", "162", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            if (v.invalid) {
                ErrorLine("Check the number.")
            } else if (v.value != null) {
                val at = Geometric.positionOf(a.value, r.value, v.value)
                ResultLine(Show.short(v.value), if (at != null) "is term number $at" else "is not a term")
            }
        }
        Section("Find a and r from two terms", startOpen = false) {
            val p = ValueField(model, "seq.g.p", "Position p", "2", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            val ap = ValueField(model, "seq.g.ap", "Term at p", "6", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            val q = ValueField(model, "seq.g.q", "Position q", "4", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            val aq = ValueField(model, "seq.g.aq", "Term at q", "54", Modifier.fillMaxWidth().padding(vertical = 4.dp))
            val pn = wholeNumber(p.value)
            val qn = wholeNumber(q.value)
            if (pn == null || qn == null || ap.value == null || aq.value == null) {
                ErrorLine("Positions must be whole numbers from 1, and both terms must be numbers.")
            } else {
                val fits = Geometric.fromTwoTerms(pn, ap.value, qn, aq.value)
                if (fits.isEmpty()) {
                    ErrorLine("No real sequence fits: the positions must differ, the term at p cannot be 0, and the terms must have signs that allow it.")
                } else {
                    fits.forEachIndexed { i, (first, ratio) ->
                        ResultLine(if (fits.size > 1) "Option ${i + 1}:  a = ${Show.value(first)},  r =" else "a = ${Show.value(first)},  r =", Show.value(ratio))
                    }
                }
            }
        }
    }
}

/** The numbers in a run of terms: the first few, how many there are, and the totals. */
@Composable
private fun RunResults(run: Run, firstLabel: String) {
    val more = run.count > run.shown.size
    ResultLine("$firstLabel terms", termsText(run.shown, more))
    ResultLine("Number of terms", run.count.toString())
    ResultLine("Last term", Show.value(run.last))
    ResultLine("Sum of all the terms", Show.value(run.sum))
    if (run.settles) {
        Text(
            "The terms die away and the sums have nearly stopped growing, so this series looks like it adds up to about ${Show.short(run.sum)}.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun FormulaPage(model: AppViewModel) {
    Text("Type a formula using n for the position, such as n^2+1, 1/2^n or 3*n-2.", style = MaterialTheme.typography.bodySmall)
    val formula = TextBox(model, "seq.f.formula", "Formula for aₙ", "n^2+1", Modifier.fillMaxWidth())
    val from = readEntry(model, "seq.f.from", "1")
    val to = readEntry(model, "seq.f.to", "10")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "seq.f.from", "From n =", from, Modifier.weight(1f))
        ValueBox(model, "seq.f.to", "To n =", to, Modifier.weight(1f))
    }
    val start = wholeNumber(from.value, -1_000_000, 1_000_000)
    val end = wholeNumber(to.value, -1_000_000, 1_000_000)
    if (start == null || end == null) {
        ErrorLine("From and to must be whole numbers.")
        return
    }
    val outcome = remember(formula, start, end) {
        try {
            GeneralSequence.byFormula(formula, start.toInt(), end.toInt()) to null
        } catch (e: CalcException) {
            null to e.message
        }
    }
    val run = outcome.first
    if (run == null) ErrorLine(outcome.second ?: "Check the formula.") else RunResults(run, "First")
}

@Composable
private fun RulePage(model: AppViewModel) {
    Text(
        "Each term comes from the one before. Use a for the previous term and n for the position, such as 2*a+1 or a+n.",
        style = MaterialTheme.typography.bodySmall,
    )
    val rule = TextBox(model, "seq.r.rule", "Next term =", "2*a+1", Modifier.fillMaxWidth())
    val first = readEntry(model, "seq.r.first", "1")
    val count = readEntry(model, "seq.r.count", "10")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "seq.r.first", "First term a₁", first, Modifier.weight(1f))
        ValueBox(model, "seq.r.count", "Number of terms", count, Modifier.weight(1f))
    }
    val total = wholeNumber(count.value, 1, GeneralSequence.MAX_TERMS.toLong())
    if (first.value == null || total == null) {
        ErrorLine("The first term must be a number, and the count a whole number from 1 to ${GeneralSequence.MAX_TERMS}.")
        return
    }
    val firstTerm: Double = first.value
    val outcome = remember(rule, firstTerm, total) {
        try {
            GeneralSequence.byRecurrence(rule, firstTerm, total.toInt()) to null
        } catch (e: CalcException) {
            null to e.message
        }
    }
    val run = outcome.first
    if (run == null) ErrorLine(outcome.second ?: "Check the rule.") else RunResults(run, "First")
}
