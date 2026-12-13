package com.offline.calculator

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.Notebook
import com.offline.calculator.calc.NotebookCodec
import com.offline.calculator.calc.NotebookLogic
import com.offline.calculator.calc.Outcome
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.SciKey
import com.offline.calculator.data.AppStore
import com.offline.calculator.data.HistoryEntry
import com.offline.calculator.data.Settings
import com.offline.calculator.mathedit.Cursor
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.mathedit.Node
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = AppStore(application)

    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val history = store.history.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var notebook by mutableStateOf(Notebook())
        private set
    var prompt by mutableStateOf<Prompt?>(null)
        private set

    var functions by mutableStateOf(listOf(TextFieldValue("sin(x)")))
        private set

    init {
        viewModelScope.launch {
            functions = store.functions.first().map { TextFieldValue(it, TextRange(it.length)) }
            notebook = NotebookCodec.decode(store.notebook.first())
        }
    }

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch { store.save(change(settings.value)) }
    }

    private fun logic() = NotebookLogic(settings.value.angleMode)

    fun preview(): String? = logic().preview(notebook)

    fun press(key: SciKey) = apply(logic().press(notebook, key))

    fun run(command: Cmd) {
        prompt = null
        apply(logic().run(notebook, command))
    }

    fun type(char: Char) = apply(logic().type(notebook, char))

    fun backspace() = change(logic().delete(notebook))

    fun toggleShift() {
        notebook = notebook.copy(shift = !notebook.shift, alpha = false)
    }

    fun toggleAlpha() {
        notebook = notebook.copy(alpha = !notebook.alpha, shift = false)
    }

    fun left() = change(logic().left(notebook))

    fun right() = change(logic().right(notebook))

    fun vertical(up: Boolean) = change(logic().vertical(notebook, up))

    fun newLine() = change(logic().newLine(notebook))

    fun select(line: Int, cursor: Cursor) = change(logic().select(notebook, line, cursor))

    fun dismissPrompt() {
        prompt = null
    }

    fun calculateWith(values: Map<Char, Double>) {
        prompt = null
        apply(logic().calculateWith(notebook, values))
    }

    fun clearLines() {
        prompt = null
        change(logic().clearLines(notebook))
    }

    fun clearMemories() {
        prompt = null
        change(notebook.copy(variables = emptyMap(), ans = null))
    }

    private fun apply(outcome: Outcome) {
        change(outcome.state)
        outcome.prompt?.let { prompt = it }
        outcome.record?.let { record(it.expression, it.result) }
    }

    private fun change(next: Notebook) {
        val before = notebook
        notebook = next
        val changed = before.lines != next.lines || before.active != next.active ||
            before.variables != next.variables || before.ans != next.ans
        if (changed) viewModelScope.launch { store.saveNotebook(NotebookCodec.encode(next)) }
    }

    fun record(expression: String, value: String) {
        viewModelScope.launch {
            store.updateHistory { listOf(HistoryEntry(expression, value, System.currentTimeMillis())) + it }
        }
    }

    /** Puts a past expression back on a line of its own. */
    fun useExpression(expression: String) {
        val nodes = if (expression.startsWith(MathCodec.PREFIX)) {
            MathCodec.decode(expression)
        } else {
            MathCodec.fromText(expression)
        }
        change(logic().load(notebook, nodes))
    }

    /** Inserts a past result at the cursor. */
    fun useResult(result: String) {
        val number = result.toDoubleOrNull()
        val nodes = MathCodec.fromText(result)
        var next = notebook
        // Brackets keep a negative or E-notation value together, for example under a power.
        val wrapped = if (number != null && (number < 0 || 'E' in result)) {
            listOf(Node.Token("(")) + nodes + Node.Token(")")
        } else {
            nodes
        }
        wrapped.forEach { next = logic().run(next, Cmd.Type(it as Node.Token)).state }
        change(next)
    }

    fun delete(entry: HistoryEntry) {
        viewModelScope.launch { store.updateHistory { it - entry } }
    }

    fun clearHistory() {
        viewModelScope.launch { store.updateHistory { emptyList() } }
    }

    fun updateFunctions(next: List<TextFieldValue>) {
        val changed = next.map { it.text } != functions.map { it.text }
        functions = next
        if (changed) viewModelScope.launch { store.saveFunctions(next.map { it.text }) }
    }
}
