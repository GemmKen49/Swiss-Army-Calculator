package com.offline.calculator

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offline.calculator.calc.EditorSession
import com.offline.calculator.calc.Line
import com.offline.calculator.calc.Notebook
import com.offline.calculator.calc.NotebookCodec
import com.offline.calculator.calc.NotebookLogic
import com.offline.calculator.calc.Prompt
import com.offline.calculator.data.AppStore
import com.offline.calculator.data.HistoryEntry
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.graph.GraphBook
import com.offline.calculator.graph.GraphCodec
import com.offline.calculator.graph.GraphTab
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.mathedit.Node
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A question waiting for the user, and who asked it. */
class Question(val prompt: Prompt, val session: EditorSession)

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = AppStore(application)

    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val history = store.history.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var notebook by mutableStateOf(Notebook())
        private set
    var book by mutableStateOf(GraphBook())
        private set
    var question by mutableStateOf<Question?>(null)
        private set

    val calculator = EditorSession(
        read = { notebook },
        write = { keepNotebook(it) },
        angle = { settings.value.angleMode },
        onRecord = { record(it.expression, it.result) },
    )

    /** One per tab, so each keeps its own undo history. */
    private val graphSessions = mutableMapOf<Int, EditorSession>()
    private var graphSave: Job? = null

    init {
        viewModelScope.launch {
            notebook = NotebookCodec.decode(store.notebook.first())
            book = GraphCodec.decode(store.graphs.first()) ?: firstBook(store.functions.first())
        }
    }

    /** Functions saved by the version without tabs become the first tab. */
    private fun firstBook(functions: List<String>): GraphBook {
        val lines = functions.map { Line(Editor(MathCodec.fromText(it)).toEnd()) }.ifEmpty { listOf(Line()) }
        return GraphBook(listOf(GraphTab(1, "Graph 1", functions = Notebook(lines), configured = true)))
    }

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch { store.save(change(settings.value)) }
    }

    fun preview(): String? = NotebookLogic(settings.value.angleMode).preview(notebook)

    fun graphSession(id: Int): EditorSession = graphSessions.getOrPut(id) {
        EditorSession(
            read = { book.tabs.firstOrNull { it.id == id }?.functions ?: Notebook() },
            write = { next -> updateTab(id) { it.copy(functions = next) } },
            // Graphs always use radians.
            angle = { AngleMode.RAD },
            graph = true,
        )
    }

    fun ask(prompt: Prompt?, session: EditorSession) {
        if (prompt != null) question = Question(prompt, session)
    }

    fun dismissQuestion() {
        question = null
    }

    private fun keepNotebook(next: Notebook) {
        val before = notebook
        notebook = next
        val changed = before.lines != next.lines || before.active != next.active ||
            before.variables != next.variables || before.ans != next.ans
        if (changed) viewModelScope.launch { store.saveNotebook(NotebookCodec.encode(next)) }
    }

    private fun keepBook(next: GraphBook) {
        if (next == book) return
        book = next
        // Dragging a graph changes it many times a second, so wait for a pause before writing.
        graphSave?.cancel()
        graphSave = viewModelScope.launch {
            delay(400)
            store.saveGraphs(GraphCodec.encode(next))
        }
    }

    fun updateTab(id: Int, change: (GraphTab) -> GraphTab) = keepBook(book.update(id, change))

    fun addTab() = keepBook(book.add())

    fun selectTab(index: Int) = keepBook(book.copy(active = index))

    fun closeTab(id: Int) {
        graphSessions.remove(id)
        keepBook(book.close(id))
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
        calculator.load(nodes)
    }

    /** Inserts a past result at the cursor. */
    fun useResult(result: String) {
        val number = result.toDoubleOrNull()
        var tokens = MathCodec.fromText(result).filterIsInstance<Node.Token>()
        // Brackets keep a negative or E-notation value together, for example under a power.
        if (number != null && (number < 0 || 'E' in result)) {
            tokens = listOf(Node.Token("(")) + tokens + Node.Token(")")
        }
        calculator.insert(tokens)
    }

    fun delete(entry: HistoryEntry) {
        viewModelScope.launch { store.updateHistory { it - entry } }
    }

    fun clearHistory() {
        viewModelScope.launch { store.updateHistory { emptyList() } }
    }
}
