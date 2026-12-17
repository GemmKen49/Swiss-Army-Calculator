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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.indexes.IndexNumbers
import com.offline.calculator.sequences.Show
import com.offline.calculator.sequences.wholeNumber
import com.offline.calculator.ui.common.ChoiceRow
import com.offline.calculator.ui.common.UnfocusWhen
import com.offline.calculator.ui.common.phoneKeyboardOpen
import kotlin.math.abs

private enum class IndexPage(val label: String) {
    SINGLE("Single"), TABLE("Table"), MISSING("Missing"), CHAIN("Chain"), AGGREGATE("Aggregate"), REAL("Real value")
}

/** "up 25%", "down 10%" or "no change" for an index number, where 100 is no change. */
private fun changeText(index: Double): String {
    val change = IndexNumbers.percentChange(index)
    return when {
        abs(change) < 1e-9 -> "no change"
        change > 0 -> "up ${Show.short(change)}%"
        else -> "down ${Show.short(-change)}%"
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall)

/** Price index numbers: one item, a weighted table, missing values, chains of years, aggregate indices and real values. */
@Composable
fun IndexScreen(model: AppViewModel) {
    val page = IndexPage.entries.firstOrNull { it.name == model.statPref("idx.page") } ?: IndexPage.SINGLE
    UnfocusWhen(!phoneKeyboardOpen())
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        ChoiceRow(IndexPage.entries, page, { it.label }, { model.setStatPref("idx.page", it.name) }, Modifier.fillMaxWidth())
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (page) {
                IndexPage.SINGLE -> SinglePage(model)
                IndexPage.TABLE -> TablePage(model)
                IndexPage.MISSING -> MissingPage(model)
                IndexPage.CHAIN -> ChainPage(model)
                IndexPage.AGGREGATE -> AggregatePage(model)
                IndexPage.REAL -> RealPage(model)
            }
        }
    }
}

@Composable
private fun SinglePage(model: AppViewModel) {
    Hint("I = Q₁ ÷ Q₀ × 100. Leave exactly one box empty and it is worked out.")
    val q0 = readEntry(model, "idx.s.q0", "40")
    val q1 = readEntry(model, "idx.s.q1", "50")
    val i = readEntry(model, "idx.s.i", "")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "idx.s.q0", "Base price Q₀", q0, Modifier.weight(1f))
        ValueBox(model, "idx.s.q1", "Price now Q₁", q1, Modifier.weight(1f))
    }
    ValueBox(model, "idx.s.i", "Index I", i, Modifier.fillMaxWidth())
    val boxes = listOf(q0, q1, i)
    when {
        boxes.any { it.invalid } -> ErrorLine("Check the numbers.")
        boxes.count { it.blank } != 1 -> Hint("Leave exactly one box empty.")
        else -> {
            val answer = attempt {
                when {
                    i.blank -> Triple("Index I", IndexNumbers.index(q0.value ?: 0.0, q1.value ?: 0.0), null)
                    q1.blank -> Triple("Price now Q₁", IndexNumbers.price(q0.value ?: 0.0, i.value ?: 0.0), i.value)
                    else -> Triple("Base price Q₀", IndexNumbers.basePrice(q1.value ?: 0.0, i.value ?: 0.0), i.value)
                }
            }
            val result = answer.value
            if (result == null) {
                ErrorLine(answer.error ?: "Check the numbers.")
            } else {
                ResultLine("${result.first} =", Show.value(result.second))
                val index = result.third ?: result.second
                ResultLine("Change", changeText(index))
            }
        }
    }
}

private val TABLE_COLUMNS = listOf(Col("q0", "Base price Q₀"), Col("q1", "Price now Q₁"), Col("w", "Weight w"))

@Composable
private fun TablePage(model: AppViewModel) {
    Hint("One row for each item. Weights can be any proportions: counts, percentages or pie-chart angles. Ī = ΣIw ÷ Σw.")
    val book = remember(model) { RowBook(model, "idx.t") }
    LaunchedEffect(Unit) {
        book.seedOnce(
            listOf("name", "q0", "q1", "w"),
            listOf(listOf("Rice", "10", "12", "3"), listOf("Oil", "20", "25", "2"), listOf("Sugar", "5", "6", "1")),
        )
    }
    val rows = readRows(model, book, TABLE_COLUMNS)
    rows.forEachIndexed { r, row ->
        val note = if (row.complete) {
            val index = attempt { IndexNumbers.index(row.values[0], row.values[1]) }
            index.value?.let { "Index ${Show.short(it)},  I × w = ${Show.short(it * row.values[2])}" } ?: index.error
        } else {
            null
        }
        TableRow(model, book, row, r + 1, TABLE_COLUMNS, named = true, note = note)
    }
    TextButton(onClick = { book.add() }, enabled = rows.size < MAX_ROWS, modifier = Modifier.fillMaxWidth()) { Text("+ Item") }
    when {
        rows.isEmpty() -> Hint("Add at least one item.")
        rows.any { !it.complete } -> ErrorLine("Fill in every price and weight.")
        else -> {
            val result = attempt { IndexNumbers.composite(rows.map { IndexNumbers.Item(it.values[0], it.values[1], it.values[2]) }) }
            val composite = result.value
            if (composite == null) {
                ErrorLine(result.error ?: "Check the numbers.")
            } else {
                ResultLine("Σw =", Show.value(composite.sumWeights))
                ResultLine("ΣIw =", Show.value(composite.sumWeighted))
                ResultLine("Composite index Ī =", Show.value(composite.value))
                ResultLine("Change", changeText(composite.value))
            }
        }
    }
}

private val MISSING_COLUMNS = listOf(Col("i", "Index I"), Col("w", "Weight w"))

@Composable
private fun MissingPage(model: AppViewModel) {
    Hint("Rows of index and weight, and the composite index they must give. Leave exactly one box empty in the rows and it is worked out.")
    val book = remember(model) { RowBook(model, "idx.m") }
    LaunchedEffect(Unit) {
        book.seedOnce(listOf("i", "w"), listOf(listOf("120", "2"), listOf("130", "3"), listOf("", "5")))
    }
    val target = ValueField(model, "idx.m.target", "Composite index Ī", "127", Modifier.fillMaxWidth())
    val rows = readRows(model, book, MISSING_COLUMNS)
    rows.forEachIndexed { r, row -> TableRow(model, book, row, r + 1, MISSING_COLUMNS, named = false) }
    TextButton(onClick = { book.add() }, enabled = rows.size < MAX_ROWS, modifier = Modifier.fillMaxWidth()) { Text("+ Row") }
    when {
        target.value == null -> ErrorLine("Enter the composite index.")
        rows.any { row -> row.cells.any { it.invalid } } -> ErrorLine("Check the numbers.")
        else -> {
            val found = attempt { IndexNumbers.missing(rows.map { it.cells[0].value to it.cells[1].value }, target.value ?: 0.0) }
            val missing = found.value
            if (missing == null) ErrorLine(found.error ?: "Check the numbers.") else ResultLine("${missing.name} =", Show.value(missing.value))
        }
    }
}

private val SERIES_COLUMNS = listOf(Col("i", "Index"))

@Composable
private fun ChainPage(model: AppViewModel) {
    Hint("Chain: I(2 on 0) = I(1 on 0) × I(2 on 1) ÷ 100, for year 1 between the base year 0 and year 2.")
    val first = readEntry(model, "idx.c.first", "120")
    val second = readEntry(model, "idx.c.second", "110")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "idx.c.first", "Year 1 on year 0", first, Modifier.weight(1f))
        ValueBox(model, "idx.c.second", "Year 2 on year 1", second, Modifier.weight(1f))
    }
    if (first.value != null && second.value != null) {
        ResultLine("Year 2 on year 0 =", Show.value(IndexNumbers.chain(first.value, second.value)))
    } else {
        ErrorLine("Enter both indices.")
    }

    Text("Move a series to a new base year", style = MaterialTheme.typography.labelLarge)
    val book = remember(model) { RowBook(model, "idx.r") }
    LaunchedEffect(Unit) {
        book.seedOnce(listOf("name", "i"), listOf(listOf("2022", "100"), listOf("2023", "110"), listOf("2024", "132")))
    }
    val baseRow = ValueField(model, "idx.r.base", "New base: row number", "2", Modifier.fillMaxWidth())
    val rows = readRows(model, book, SERIES_COLUMNS)
    val base = wholeNumber(baseRow.value, 1, rows.size.toLong())
    val rebased = if (base != null && rows.all { it.complete }) {
        attempt { IndexNumbers.rebase(rows.map { it.values[0] }, (base - 1).toInt()) }
    } else {
        null
    }
    rows.forEachIndexed { r, row ->
        val parts = mutableListOf<String>()
        rebased?.value?.let { parts += "On the new base ${Show.short(it[r])}" }
        if (r > 0 && rows[r - 1].complete && row.complete && rows[r - 1].values[0] != 0.0) {
            parts += "on the year before ${Show.short(row.values[0] / rows[r - 1].values[0] * 100)}"
        }
        TableRow(model, book, row, r + 1, SERIES_COLUMNS, named = true, note = parts.joinToString(",  ").ifEmpty { null })
    }
    TextButton(onClick = { book.add() }, enabled = rows.size < MAX_ROWS, modifier = Modifier.fillMaxWidth()) { Text("+ Year") }
    when {
        baseRow.invalid || (baseRow.value != null && base == null) -> ErrorLine("The base row must be a row number from 1 to ${rows.size}.")
        rebased?.error != null -> ErrorLine(rebased?.error ?: "")
        else -> {}
    }
}

private val AGGREGATE_COLUMNS = listOf(Col("p0", "Price p₀"), Col("p1", "Price p₁"), Col("q0", "Quantity q₀"), Col("q1", "Quantity q₁"))

@Composable
private fun AggregatePage(model: AppViewModel) {
    Hint("Prices p and quantities q in the base year (0) and the year in question (1), for each item.")
    val book = remember(model) { RowBook(model, "idx.a") }
    LaunchedEffect(Unit) {
        book.seedOnce(
            listOf("name", "p0", "p1", "q0", "q1"),
            listOf(listOf("Rice", "2", "3", "10", "8"), listOf("Oil", "4", "5", "5", "6")),
        )
    }
    val rows = readRows(model, book, AGGREGATE_COLUMNS)
    rows.forEachIndexed { r, row -> TableRow(model, book, row, r + 1, AGGREGATE_COLUMNS, named = true) }
    TextButton(onClick = { book.add() }, enabled = rows.size < MAX_ROWS, modifier = Modifier.fillMaxWidth()) { Text("+ Item") }
    when {
        rows.isEmpty() -> Hint("Add at least one item.")
        rows.any { !it.complete } -> ErrorLine("Fill in every price and quantity.")
        else -> {
            val found = attempt {
                IndexNumbers.aggregates(rows.map { IndexNumbers.Price(it.values[0], it.values[1], it.values[2], it.values[3]) })
            }
            val result = found.value
            if (result == null) {
                ErrorLine(found.error ?: "Check the numbers.")
            } else {
                ResultLine("Laspeyres (base quantities) =", Show.value(result.laspeyres))
                ResultLine("Paasche (current quantities) =", Show.value(result.paasche))
                ResultLine("Fisher (their geometric mean) =", Show.value(result.fisher))
                ResultLine("Marshall–Edgeworth =", Show.value(result.marshallEdgeworth))
                ResultLine("Dutot (total prices) =", Show.value(result.dutot))
                ResultLine("Carli (mean of price relatives) =", Show.value(result.carli))
                ResultLine("Jevons (geometric mean of relatives) =", Show.value(result.jevons))
            }
        }
    }
}

@Composable
private fun RealPage(model: AppViewModel) {
    Hint("Money loses value when prices rise. With an index I where the base year is 100, an amount of this year's money is worth amount × 100 ÷ I in base-year money.")
    val amount = readEntry(model, "idx.v.amount", "1200")
    val index = readEntry(model, "idx.v.index", "120")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ValueBox(model, "idx.v.amount", "Amount", amount, Modifier.weight(1f))
        ValueBox(model, "idx.v.index", "Index I", index, Modifier.weight(1f))
    }
    if (amount.value == null || index.value == null) {
        ErrorLine("Enter an amount and an index.")
        return
    }
    val real = attempt { IndexNumbers.deflate(amount.value, index.value) }
    if (real.value == null) {
        ErrorLine(real.error ?: "Check the numbers.")
        return
    }
    ResultLine("Worth in base-year money =", Show.value(real.value))
    ResultLine("A base-year amount of this size becomes =", Show.value(IndexNumbers.price(amount.value, index.value)))
    ResultLine("Prices are", changeText(index.value))
}
