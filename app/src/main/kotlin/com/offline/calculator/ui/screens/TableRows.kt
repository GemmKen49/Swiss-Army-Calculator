package com.offline.calculator.ui.screens


import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.R
import com.offline.calculator.ui.common.Sideways

internal const val MAX_ROWS = 30

/** A number column of a table: the saved name of its box and the label on it. */
internal class Col(val field: String, val label: String)

/** The rows of one table, kept with the other saved settings so they survive closing the app. */
internal class RowBook(private val model: AppViewModel, private val prefix: String) {
    val ids: List<Int> get() = model.statPref("$prefix.rows").split(',').mapNotNull { it.toIntOrNull() }

    fun key(id: Int, field: String) = "$prefix.$id.$field"

    /** The first time only: fills the table with an example, so there is something to see and change. */
    fun seedOnce(fields: List<String>, rows: List<List<String>>) {
        if (model.statPref("$prefix.seeded") == "1") return
        rows.forEachIndexed { r, cells ->
            cells.forEachIndexed { c, text -> model.setStatPref(key(r + 1, fields[c]), text) }
        }
        model.setStatPref("$prefix.rows", rows.indices.joinToString(",") { "${it + 1}" })
        model.setStatPref("$prefix.next", "${rows.size + 1}")
        model.setStatPref("$prefix.seeded", "1")
    }

    fun add() {
        val all = ids
        if (all.size >= MAX_ROWS) return
        val id = (model.statPref("$prefix.next").toIntOrNull() ?: 1).coerceAtLeast((all.maxOrNull() ?: 0) + 1)
        model.setStatPref("$prefix.next", "${id + 1}")
        model.setStatPref("$prefix.rows", (all + id).joinToString(","))
    }

    fun remove(id: Int) {
        model.removeStatPrefs("$prefix.$id.")
        model.setStatPref("$prefix.rows", (ids - id).joinToString(","))
    }
}

/** What was typed in one row: its name (if the table has names) and each number box. */
internal class RowData(val id: Int, val name: String, val cells: List<Entry>) {
    /** Every number box holds a number. */
    val complete get() = cells.all { it.value != null }
    val values get() = cells.map { it.value ?: 0.0 }
}

/** Reads every row of a table. */
@Composable
internal fun readRows(model: AppViewModel, book: RowBook, columns: List<Col>): List<RowData> =
    book.ids.map { id ->
        RowData(
            id, model.statPref(book.key(id, "name")).trim(),
            columns.map { readEntry(model, book.key(id, it.field), "") },
        )
    }

/** One removable row: a title with a small delete button, the boxes in a sideways scroller, then a note. */
@Composable
internal fun TableRow(
    model: AppViewModel,
    book: RowBook,
    row: RowData,
    number: Int,
    columns: List<Col>,
    named: Boolean,
    note: String? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(row.name.ifBlank { "Row $number" }, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1)
        IconButton(onClick = { book.remove(row.id) }, modifier = Modifier.size(32.dp)) {
            Icon(painterResource(R.drawable.ic_delete), "Delete row $number", Modifier.size(18.dp))
        }
    }
    Sideways(Modifier.fillMaxWidth()) {
        if (named) TextBox(model, book.key(row.id, "name"), "Name", "", Modifier.width(120.dp).padding(end = 6.dp))
        columns.forEachIndexed { i, col ->
            ValueBox(model, book.key(row.id, col.field), col.label, row.cells[i], Modifier.width(96.dp).padding(end = 6.dp))
        }
    }
    if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
