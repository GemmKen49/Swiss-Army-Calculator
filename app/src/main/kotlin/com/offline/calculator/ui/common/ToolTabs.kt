package com.offline.calculator.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.offline.calculator.AppViewModel
import com.offline.calculator.graph.middleTruncate

/**
 * Browser-style tabs for a tool whose screens keep their values in the statistics preferences.
 *
 * The screens keep reading and writing their usual keys (those starting with any of [live]); a tab that is
 * not open has its values put away, and opening it brings them back. [tool] names this tool's own entries.
 */
class ToolTabs(
    private val model: AppViewModel,
    private val tool: String,
    /** The name tabs start from: "Functions" gives Functions 1, Functions 2 … */
    private val base: String,
    private val live: List<String>,
    private val withStatistics: Boolean = false,
) {
    private fun k(rest: String) = "tabs.$tool.$rest"

    private fun stash(id: Int) = k("$id.data.")

    val ids: List<Int> get() = model.statPref(k("ids")).split(',').mapNotNull { it.toIntOrNull() }

    /** The open tab, or -1 before the first one exists. */
    val active: Int get() = ids.let { all -> model.statPref(k("active")).toIntOrNull()?.takeIf { it in all } ?: all.firstOrNull() ?: -1 }

    fun name(id: Int) = model.statPref(k("$id.name")).ifBlank { "$base $id" }

    /** False until a new tab's setup has been confirmed. */
    fun configured(id: Int) = model.statPref(k("$id.done")) == "1"

    private fun nextId(all: List<Int>) =
        (model.statPref(k("next"), "1").toIntOrNull() ?: 1).coerceAtLeast((all.maxOrNull() ?: 0) + 1)

    private fun freeName(all: List<Int>): String {
        val used = all.map { name(it) }
        var n = 1
        while ("$base $n" in used) n++
        return "$base $n"
    }

    /** Makes the first tab when there is none, so what was kept from before tabs existed is its content. */
    fun ensure() {
        if (ids.isNotEmpty()) return
        val id = nextId(emptyList())
        model.setStatPref(k("next"), (id + 1).toString())
        model.setStatPref(k("$id.name"), freeName(emptyList()))
        model.setStatPref(k("$id.done"), "1")
        model.setStatPref(k("ids"), id.toString())
        model.setStatPref(k("active"), id.toString())
    }

    fun select(id: Int) {
        val current = active
        if (id == current || id !in ids) return
        model.switchTool(live, stash(current), stash(id), withStatistics)
        model.setStatPref(k("active"), id.toString())
    }

    /** A new, empty tab; its setup page comes first. */
    fun add() {
        val all = ids
        val current = active
        val id = nextId(all)
        model.switchTool(live, stash(current), null, withStatistics)
        model.setStatPref(k("next"), (id + 1).toString())
        model.setStatPref(k("$id.name"), freeName(all))
        model.setStatPref(k("$id.done"), "0")
        model.setStatPref(k("ids"), (all + id).joinToString(","))
        model.setStatPref(k("active"), id.toString())
    }

    fun close(id: Int) {
        val all = ids
        val rest = all - id
        if (id == active) {
            val target = rest.getOrNull((all.indexOf(id) - 1).coerceAtLeast(0))
            model.switchTool(live, null, target?.let { stash(it) }, withStatistics)
            if (target != null) model.setStatPref(k("active"), target.toString())
        }
        model.removeStatPrefs(k("$id."))
        model.setStatPref(k("ids"), rest.joinToString(","))
        if (rest.isEmpty()) ensure()
    }

    fun configure(id: Int, name: String) {
        model.setStatPref(k("$id.name"), name)
        model.setStatPref(k("$id.done"), "1")
    }

    /** True when the tab holds something worth a warning before it is closed. */
    fun hasContent(id: Int): Boolean {
        val prefs = model.statsPrefs
        val mine = if (id == active) {
            prefs.filterKeys { key -> live.any { key.startsWith(it) } }.toMutableMap().also {
                if (withStatistics && model.statistics.isNotEmpty()) it["data"] = "1"
            }
        } else {
            prefs.filterKeys { it.startsWith(stash(id)) }
        }
        return mine.any { (key, value) -> value.isNotBlank() && !key.endsWith(".page") && !key.endsWith(".view") }
    }
}

/**
 * The tabs and, below them, the open tab's page. A new tab asks for its name first; tapping the open tab again
 * brings the setup back so it can be renamed. [extra] adds more choices to the setup page.
 */
@Composable
fun TabbedTool(
    tabs: ToolTabs,
    heading: String,
    extra: @Composable ColumnScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    LaunchedEffect(tabs.ids.isEmpty()) { tabs.ensure() }
    val ids = tabs.ids
    if (ids.isEmpty()) return
    val active = tabs.active
    var closing by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<Int?>(null) }

    Column(Modifier.fillMaxSize()) {
        BrowserTabs(
            ids.map { middleTruncate(tabs.name(it)) }, ids.indexOf(active),
            onSelect = { which ->
                if (ids[which] == active) editing = active else tabs.select(ids[which])
            },
            onClose = { which ->
                val id = ids[which]
                if (tabs.hasContent(id)) closing = id else tabs.close(id)
            },
            onAdd = { tabs.add() },
        )
        key(active) {
            val created = tabs.configured(active)
            if (!created || editing == active) {
                ToolSetup(tabs, active, heading, creating = !created, extra = extra, onDone = { editing = null })
            } else {
                Box(Modifier.fillMaxSize()) { content() }
            }
        }
    }
    closing?.let { id ->
        AlertDialog(
            onDismissRequest = { closing = null },
            title = { Text("Close \"${tabs.name(id)}\"?") },
            text = { Text("What is in this tab will be deleted.") },
            confirmButton = { TextButton(onClick = { tabs.close(id); closing = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { closing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun ToolSetup(
    tabs: ToolTabs,
    id: Int,
    heading: String,
    creating: Boolean,
    extra: @Composable ColumnScope.() -> Unit,
    onDone: () -> Unit,
) {
    var name by remember(id) { mutableStateOf(tabs.name(id)) }
    UnfocusWhen(!phoneKeyboardOpen())
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(if (creating) "New $heading" else "$heading setup", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(
            name, { name = it.take(40) }, Modifier.fillMaxWidth(),
            label = { Text("Name") }, singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
        )
        extra()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { tabs.configure(id, name.trim().ifEmpty { tabs.name(id) }); onDone() }) { Text(if (creating) "Create" else "Apply") }
            TextButton(onClick = { if (creating) tabs.close(id) else onDone() }) { Text("Cancel") }
        }
        if (!creating) Text("Tap the open tab again at any time to come back here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
