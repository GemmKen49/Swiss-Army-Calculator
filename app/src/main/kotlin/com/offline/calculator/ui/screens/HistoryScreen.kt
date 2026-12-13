package com.offline.calculator.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.offline.calculator.AppViewModel
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.ui.common.MathView
import com.offline.calculator.ui.theme.Style
import java.text.DateFormat
import java.util.Date

@Composable
fun HistoryScreen(model: AppViewModel, onUsed: () -> Unit) {
    val history by model.history.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }

    Column(Modifier.fillMaxSize().padding(Style.screenPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("History", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = { confirmClear = true }, enabled = history.isNotEmpty()) { Text("Clear all") }
        }
        if (history.isEmpty()) Text("Your calculations will appear here.")
        LazyColumn {
            items(history) { entry ->
                // Conversions are a record only; calculations can be tapped back into the calculator.
                val reusable = "→" !in entry.expression
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val use = {
                        model.useExpression(entry.expression)
                        onUsed()
                    }
                    Column(
                        Modifier.weight(1f).clickable(enabled = reusable, onClick = use).padding(vertical = 8.dp),
                    ) {
                        Text(dates.format(Date(entry.time)), style = MaterialTheme.typography.labelSmall)
                        if (entry.expression.startsWith(MathCodec.PREFIX)) {
                            val nodes = remember(entry.expression) { MathCodec.decode(entry.expression) }
                            MathView(
                                nodes, 20.sp, MaterialTheme.colorScheme.onSurface, maxWidth = 650f,
                                // Tapping the drawing does the same as tapping the rest of the entry.
                                onTap = { use() },
                            )
                        } else {
                            Text(entry.expression)
                        }
                        Text("= ${entry.result}", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
                    }
                    // Only plain numbers can be inserted; "X = 2" and the like are records.
                    TextButton(
                        onClick = { model.useResult(entry.result); onUsed() },
                        enabled = entry.result.toDoubleOrNull() != null,
                    ) { Text("Use") }
                    TextButton(onClick = { model.delete(entry) }) { Text("✕") }
                }
                HorizontalDivider(Modifier.fillMaxWidth())
            }
        }
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all history?") },
            text = { Text("This cannot be undone.") },
            confirmButton = {
                TextButton(onClick = { model.clearHistory(); confirmClear = false }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}
