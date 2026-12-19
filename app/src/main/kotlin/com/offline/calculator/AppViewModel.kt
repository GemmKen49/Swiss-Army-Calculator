package com.offline.calculator

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offline.calculator.calc.CalcMode
import com.offline.calculator.calc.EditorSession
import com.offline.calculator.calc.Line
import com.offline.calculator.calc.MemoryName
import com.offline.calculator.calc.Notebook
import com.offline.calculator.calc.NotebookCodec
import com.offline.calculator.calc.NotebookLogic
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.UndoStack
import com.offline.calculator.convert.ConverterUnits
import com.offline.calculator.data.AppStore
import com.offline.calculator.data.HistoryEntry
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.stats.StatsPrefs
import com.offline.calculator.tabs.TabSwap
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.graph.Transforms
import com.offline.calculator.graph.GraphBook
import com.offline.calculator.graph.GraphCodec
import com.offline.calculator.graph.GraphTab
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.MathCodec
import com.offline.calculator.mathedit.Node
import com.offline.calculator.matrix.Matrix
import com.offline.calculator.matrix.MatrixGrid
import com.offline.calculator.matrix.MatrixState
import com.offline.calculator.matrix.MatrixValue
import com.offline.calculator.solver.SolverForm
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

    /** What the Calculate tab shows; SHIFT AC changes it. */
    var mode by mutableStateOf(CalcMode.DEFAULT)
        private set
    /** Counts choices, so picking a mode from another screen opens it even if it was already set. */
    var modeChoices by mutableStateOf(0)
        private set

    fun chooseMode(next: CalcMode) {
        mode = next
        modeChoices++
    }

    /** Lines of the "Any equation" solver. */
    var equations by mutableStateOf(Notebook())
        private set
    var solverForm by mutableStateOf(SolverForm())
        private set
    /** Lines of the last solution of [solverForm]; empty once a box changes. */
    var solutions by mutableStateOf(emptyList<String>())
        private set
    private var solverUndo = UndoStack<SolverForm>()
    val canUndoSolver get() = solverForm.let { solverUndo.canUndo }
    val canRedoSolver get() = solverForm.let { solverUndo.canRedo }

    fun editSolver(next: SolverForm) {
        if (next == solverForm) return
        // Typing and adding or deleting equations can be undone; choosing another type or size cannot.
        val sameShape = next.kind == solverForm.kind && next.width == solverForm.width
        if (!sameShape) solverUndo = UndoStack()
        else if (next.rows != solverForm.rows) solverUndo.remember(solverForm)
        solverForm = next
        solutions = emptyList()
    }

    fun undoSolver() = restoreSolver(solverUndo.undo(solverForm))

    fun redoSolver() = restoreSolver(solverUndo.redo(solverForm))

    private fun restoreSolver(saved: SolverForm?) {
        if (saved == null) return
        solverForm = saved
        solutions = emptyList()
    }

    fun solveForm() {
        // A box that holds a=2 gives that letter its value, as in the calculator.
        solverForm.assignments().forEach { (letter, text) ->
            val value = runCatching {
                ExpressionParser.parse(text, MemoryName.BY_NAME).eval(EvalContext(variables = notebook.variables, named = notebook.named))
            }.getOrNull()
            if (value != null) storeLetter(letter, value)
        }
        val memory = SolverForm.Memory(notebook.variables, notebook.named)
        solutions = solverForm.solve(memory)
        if (solverForm.valid(memory) && solutions.any { '=' in it }) record(solverForm.summary(), solutions.joinToString("; "))
    }

    val solver = EditorSession(
        read = { equations },
        write = { equations = it },
        // Memories are shared with the calculator.
        angle = { settings.value.angleMode },
        onRecord = { record(it.expression, it.result) },
        solver = true,
    )

    var matrices by mutableStateOf(MatrixState())
        private set
    var matrixResult by mutableStateOf<MatrixValue?>(null)
        private set
    var matrixError by mutableStateOf<String?>(null)
        private set
    /** The last matrix answer, available as Ans. */
    private var lastMatrix: Matrix? = null
    private val matrixUndo = UndoStack<MatrixState>()
    private var matrixSave: Job? = null
    val canUndoMatrix get() = matrices.let { matrixUndo.canUndo }
    val canRedoMatrix get() = matrices.let { matrixUndo.canRedo }

    fun editMatrices(next: MatrixState) {
        if (next == matrices) return
        // Looking at another matrix is not something to undo.
        if (next.grids != matrices.grids || next.expression != matrices.expression) {
            matrixUndo.remember(matrices)
            matrixResult = null
            matrixError = null
        }
        keepMatrices(next)
    }

    fun undoMatrix() = matrixUndo.undo(matrices)?.let(::restoreMatrices)

    fun redoMatrix() = matrixUndo.redo(matrices)?.let(::restoreMatrices)

    private fun restoreMatrices(saved: MatrixState) {
        matrixResult = null
        matrixError = null
        keepMatrices(saved)
    }

    private fun keepMatrices(next: MatrixState) {
        matrices = next
        matrixSave?.cancel()
        matrixSave = viewModelScope.launch {
            delay(400)
            store.saveMatrices(MatrixState.encode(next))
        }
    }

    fun calculateMatrix() {
        try {
            val result = matrices.evaluate(lastMatrix)
            val text = when (result) {
                is MatrixValue.Number -> NumberFormat.format(result.value)
                is MatrixValue.Grid -> result.matrix.text()
            }
            if (result is MatrixValue.Grid) lastMatrix = result.matrix
            matrixResult = result
            matrixError = null
            record("Matrix ${matrices.expression.replace("M", "Ans")}", text)
        } catch (e: CalcException) {
            matrixResult = null
            matrixError = e.message
        }
    }

    /** Copies the matrix answer into A, B or C. */
    fun storeMatrix(index: Int) {
        val result = matrixResult as? MatrixValue.Grid ?: return
        val grid = MatrixGrid.of(result.matrix, matrices.grids[index].name) { NumberFormat.format(it, 12) }
        editMatrices(matrices.withGrid(grid, index).copy(selected = index))
    }

    var statistics by mutableStateOf<List<Double>>(emptyList())
        private set
    /** The numbers being typed, not yet added to the list. */
    var statisticsInput by mutableStateOf(TextFieldValue(""))
    var statisticsError by mutableStateOf<String?>(null)
        private set
    private val statisticsUndo = UndoStack<List<Double>>()
    private var statisticsSave: Job? = null
    val canUndoStatistics get() = statistics.let { statisticsUndo.canUndo }
    val canRedoStatistics get() = statistics.let { statisticsUndo.canRedo }

    /** Adds what has been typed: numbers or calculations separated by commas or spaces. */
    fun addStatistics() {
        val parts = statisticsInput.text.split(',', ';', ' ', '\n').filter { it.isNotBlank() }
        if (parts.isEmpty()) return
        val values = parts.map { part -> runCatching { ExpressionParser.evaluate(part) }.getOrNull()?.takeIf { it.isFinite() } }
        val bad = values.indexOf(null)
        statisticsError = when {
            bad >= 0 -> "${parts[bad]} is not a number"
            statistics.size + values.size > 5000 -> "A list holds up to 5000 values"
            else -> null
        }
        if (statisticsError != null) return
        editStatistics(statistics + values.filterNotNull())
        statisticsInput = TextFieldValue("")
    }

    fun editStatistics(next: List<Double>) {
        if (next == statistics) return
        statisticsUndo.remember(statistics)
        keepStatistics(next)
    }

    fun undoStatistics() = statisticsUndo.undo(statistics)?.let(::keepStatistics)

    fun redoStatistics() = statisticsUndo.redo(statistics)?.let(::keepStatistics)

    private fun keepStatistics(next: List<Double>) {
        statistics = next
        statisticsSave?.cancel()
        statisticsSave = viewModelScope.launch {
            delay(400)
            store.saveStatistics(next.joinToString(","))
        }
    }

    /** Chart set-ups and probability boxes, kept between sessions. */
    var statsPrefs by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    private var statsPrefsSave: Job? = null

    fun statPref(key: String, default: String = "") = statsPrefs[key] ?: default

    fun setStatPref(key: String, value: String) {
        if (statsPrefs[key] == value) return
        statsPrefs = statsPrefs + (key to value)
        saveStatPrefs()
    }

    /** Forgets every saved value whose key starts with [prefix], such as a closed tab's. */
    fun removeStatPrefs(prefix: String) {
        val kept = statsPrefs.filterKeys { !it.startsWith(prefix) }
        if (kept.size == statsPrefs.size) return
        statsPrefs = kept
        saveStatPrefs()
    }

    /**
     * Gives a tool's tabs their own values: what the tool shows now (keys starting with any of [live]) is put away under
     * [stash], and what was put away under [bring] is shown instead. A null [stash] throws the current values away, a
     * null [bring] starts empty. With [withStatistics] the statistics list travels along.
     */
    fun switchTool(live: List<String>, stash: String?, bring: String?, withStatistics: Boolean = false) {
        var map = statsPrefs
        if (withStatistics) map = map + (STATISTICS_KEY to statistics.joinToString(","))
        val next = TabSwap.switch(map, live + (if (withStatistics) listOf(STATISTICS_KEY) else emptyList()), stash, bring)
        if (withStatistics) {
            keepStatistics(next[STATISTICS_KEY]?.split(',')?.mapNotNull { it.toDoubleOrNull() } ?: emptyList())
            statisticsUndo.clear()
            statisticsInput = TextFieldValue("")
            statisticsError = null
        }
        statsPrefs = next - STATISTICS_KEY
        saveStatPrefs()
    }

    private fun saveStatPrefs() {
        val snapshot = statsPrefs
        statsPrefsSave?.cancel()
        statsPrefsSave = viewModelScope.launch {
            delay(400)
            store.saveStatsPrefs(StatsPrefs.encode(snapshot))
        }
    }

    var converterUnits by mutableStateOf(ConverterUnits())
        private set
    var converterField by mutableStateOf(TextFieldValue("1", TextRange(1)))
        private set
    private val converterUndo = UndoStack<Pair<ConverterUnits, String>>()
    // Reading the converter values first makes the top bar redraw after every change.
    val canUndoConverter get() = (converterUnits to converterField).let { converterUndo.canUndo }
    val canRedoConverter get() = (converterUnits to converterField).let { converterUndo.canRedo }

    fun convert(units: ConverterUnits = converterUnits, field: TextFieldValue = converterField) {
        val before = converterUnits to converterField.text
        if (before != units to field.text) converterUndo.remember(before)
        converterUnits = units
        converterField = field
    }

    fun undoConverter() = restore(converterUndo.undo(converterUnits to converterField.text))

    fun redoConverter() = restore(converterUndo.redo(converterUnits to converterField.text))

    private fun restore(saved: Pair<ConverterUnits, String>?) {
        if (saved == null) return
        converterUnits = saved.first
        converterField = TextFieldValue(saved.second, TextRange(saved.second.length))
    }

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
            equations = equations.copy(variables = notebook.variables, named = notebook.named)
            matrices = MatrixState.decode(store.matrices.first())
            statistics = store.statistics.first().split(',').mapNotNull { it.toDoubleOrNull() }
            statsPrefs = StatsPrefs.decode(store.statsPrefs.first())
        }
    }

    /** Functions saved by the version without tabs become the first tab. */
    private fun firstBook(functions: List<String>): GraphBook {
        val lines = functions.map { Line(Editor(MathCodec.fromText(it)).toEnd()) }.ifEmpty { listOf(Line()) }
        // These were drawn in radians before tabs existed, so they stay in radians.
        return GraphBook(listOf(GraphTab(1, "Graph 1", functions = Notebook(lines), angle = AngleMode.RAD, configured = true)))
    }

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch { store.save(change(settings.value)) }
    }

    fun preview(): String? = NotebookLogic(settings.value.angleMode).preview(notebook)

    fun graphSession(id: Int): EditorSession = graphSessions.getOrPut(id) {
        EditorSession(
            read = { book.tabs.firstOrNull { it.id == id }?.functions ?: Notebook() },
            write = { next ->
                updateTab(id) {
                    it.copy(functions = next, transforms = Transforms.follow(it.transforms, it.functions.lines, next.lines))
                }
            },
            angle = { book.tabs.firstOrNull { it.id == id }?.angle ?: AngleMode.RAD },
            graph = true,
        )
    }

    fun ask(prompt: Prompt?, session: EditorSession) {
        if (prompt != null) question = Question(prompt, session)
    }

    fun dismissQuestion() {
        question = null
    }

    /** Every letter with a stored value, by name: the named memories and the built-in ones such as A and Y. */
    val storedLetters: Map<String, Double>
        get() = notebook.named + notebook.variables.filterKeys { it != 'X' }.mapKeys { it.key.toString() }

    /**
     * Gives [letter] the value [value] from a tool screen, as a=2 does in the calculator. Returns why that is not
     * allowed, or null when it is stored. Storing the same value again changes nothing.
     */
    fun storeLetter(letter: Char, value: Double): String? {
        MemoryName.refusal(letter)?.let { return it }
        if (letter !in MemoryName.ASSIGNABLE) return "Only a single letter can be given a value"
        if (!value.isFinite()) return "That is not a number"
        val state = notebook
        if (letter in ExpressionParser.VARIABLES) {
            if (state.variables[letter] != value) keepNotebook(state.copy(variables = state.variables + (letter to value)))
        } else if (state.named[letter.toString()] != value) {
            keepNotebook(state.copy(named = state.named + (letter.toString() to value)))
        }
        return null
    }

    private val appliedRows = mutableMapOf<String, String>()

    /** A graph row such as a=2 applies once per change of that row, so a later a=6 in the calculator is not overwritten. */
    fun applyRowAssignment(row: String, letter: Char, value: Double) {
        val signature = "$letter=$value"
        if (appliedRows[row] == signature) return
        appliedRows[row] = signature
        storeLetter(letter, value)
    }

    private fun keepNotebook(next: Notebook) {
        val before = notebook
        notebook = next
        val changed = before.lines != next.lines || before.active != next.active ||
            before.variables != next.variables || before.named != next.named || before.ans != next.ans
        if (changed) viewModelScope.launch { store.saveNotebook(NotebookCodec.encode(next)) }
        // The equation solver reads the same memories.
        if (equations.variables != next.variables || equations.named != next.named) {
            equations = equations.copy(variables = next.variables, named = next.named)
        }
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

    fun addTab() = keepBook(book.add(settings.value.angleMode))

    fun selectTab(index: Int) = keepBook(book.copy(active = index))

    fun closeTab(id: Int) {
        graphSessions.remove(id)
        keepBook(book.close(id, settings.value.angleMode))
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
        mode = CalcMode.DEFAULT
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
        mode = CalcMode.DEFAULT
        calculator.insert(tokens)
    }

    fun delete(entry: HistoryEntry) {
        viewModelScope.launch { store.updateHistory { it - entry } }
    }

    fun clearHistory() {
        viewModelScope.launch { store.updateHistory { emptyList() } }
    }
}

/** Where the statistics list is kept while a tab is being put away. */
private const val STATISTICS_KEY = "stats.@data"
