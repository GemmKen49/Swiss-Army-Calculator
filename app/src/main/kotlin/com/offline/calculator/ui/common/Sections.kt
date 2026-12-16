package com.offline.calculator.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** A titled block that folds away when its title is tapped. */
@Composable
fun Section(
    title: String,
    color: Color? = null,
    onRemove: (() -> Unit)? = null,
    startOpen: Boolean = true,
    /** When given, the caller keeps the open state (to remember it), and [onToggle] flips it. */
    isOpen: Boolean? = null,
    onToggle: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    var local by rememberSaveable(title) { mutableStateOf(startOpen) }
    val open = isOpen ?: local
    val toggle = { if (onToggle != null) onToggle() else local = !local }
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${if (open) "▾" else "▸"} $title",
                    Modifier.weight(1f).clickable { toggle() }.padding(vertical = 12.dp),
                    color = color ?: MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (onRemove != null) TextButton(onClick = onRemove) { Text("✕") }
            }
            if (open) content()
        }
    }
}

/** One row of a sideways table: a fixed label followed by one cell for each column. */
class TableRow(val label: String, val cells: List<String>, val color: Color? = null)

/** A table lying on its side: labels stay at the left while the columns scroll sideways. */
@Composable
fun SidewaysTable(
    rows: List<TableRow>,
    onColumn: ((Int) -> Unit)? = null,
    onMore: (() -> Unit)? = null,
) {
    @Composable
    fun Cell(text: String, color: Color?, bold: Boolean) {
        Box(Modifier.height(34.dp).widthIn(min = 64.dp).padding(horizontal = 8.dp), Alignment.CenterStart) {
            Text(
                text,
                color = color ?: MaterialTheme.colorScheme.onSurface,
                fontWeight = if (bold) FontWeight.Bold else null,
                maxLines = 1,
                softWrap = false,
            )
        }
    }

    val columns = rows.maxOfOrNull { it.cells.size } ?: 0
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Column { rows.forEach { Cell(it.label, it.color, bold = true) } }
        LazyRow(Modifier.weight(1f)) {
            items(columns) { column ->
                Column(if (onColumn != null) Modifier.clickable { onColumn(column) } else Modifier) {
                    rows.forEachIndexed { index, row -> Cell(row.cells.getOrElse(column) { "" }, null, bold = index == 0) }
                }
            }
            if (onMore != null) item { TextButton(onClick = onMore) { Text("More ▸") } }
        }
    }
}
