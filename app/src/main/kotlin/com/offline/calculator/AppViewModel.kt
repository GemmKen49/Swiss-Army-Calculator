package com.offline.calculator

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.offline.calculator.data.AppStore
import com.offline.calculator.data.HistoryEntry
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.InputEditor
import com.offline.calculator.engine.NumberFormat
import com.offline.calculator.ui.common.KeyAction
import com.offline.calculator.ui.common.applyKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = AppStore(application)

    val settings = store.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())
    val history = store.history.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    var input by mutableStateOf(TextFieldValue(""))
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Set after "=", so the next key starts fresh or continues from the answer. */
    var result by mutableStateOf<String?>(null)
        private set
    private var answer: Double? = null

    var functions by mutableStateOf(listOf(TextFieldValue("sin(x)")))
        private set

    init {
        viewModelScope.launch {
            functions = store.functions.first().map { TextFieldValue(it, TextRange(it.length)) }
            answer = store.history.first().firstOrNull()?.result?.toDoubleOrNull()
        }
    }

    fun update(change: (Settings) -> Settings) {
        viewModelScope.launch { store.save(change(settings.value)) }
    }

    private fun context() = EvalContext(angle = settings.value.angleMode, ans = answer)

    /** Live result shown while typing; null when the input is incomplete. */
    fun preview(): String? {
        val text = input.text
        if (result != null || text.isBlank() || text.toDoubleOrNull() != null) return null
        return try {
            NumberFormat.format(ExpressionParser.evaluate(text, context()))
        } catch (_: CalcException) {
            null
        }
    }

    fun onTextChange(value: TextFieldValue) {
        if (value.text != input.text) {
            result = null
            error = null
        }
        input = value
    }

    fun onKey(action: KeyAction) {
        error = null
        if (action == KeyAction.Equals) {
            evaluate()
            return
        }
        val previous = result
        result = null
        input = if (previous != null && action is KeyAction.Insert) {
            val edit = InputEditor.afterResult(previous, action.text)
            TextFieldValue(edit.text, TextRange(edit.start))
        } else {
            applyKey(input, action)
        }
    }

    private fun evaluate() {
        val expression = input.text
        if (expression.isBlank() || result != null) return
        try {
            val value = ExpressionParser.evaluate(expression, context())
            val text = NumberFormat.format(value)
            answer = value
            result = text
            input = TextFieldValue(text, TextRange(text.length))
            record(expression, text)
        } catch (e: CalcException) {
            error = e.message
        }
    }

    fun record(expression: String, value: String) {
        viewModelScope.launch {
            store.updateHistory { listOf(HistoryEntry(expression, value, System.currentTimeMillis())) + it }
        }
    }

    fun use(text: String) {
        input = TextFieldValue(text, TextRange(text.length))
        result = null
        error = null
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
