package com.offline.calculator.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.R
import com.offline.calculator.calc.CalcMode
import com.offline.calculator.data.Settings
import com.offline.calculator.solver.SolverKind
import com.offline.calculator.ui.common.IconKey
import com.offline.calculator.ui.common.QuestionDialog
import com.offline.calculator.ui.screens.CalculatorScreen
import com.offline.calculator.ui.screens.ConverterScreen
import com.offline.calculator.ui.screens.GraphScreen
import com.offline.calculator.ui.screens.HistoryScreen
import com.offline.calculator.ui.screens.SettingsScreen

private enum class Tab(val label: String, val symbol: String) {
    CALCULATOR("Calculate", "±"),
    GRAPH("Graph", "ƒ"),
    CONVERT("Convert", "⇄"),
}

/** Screens opened from the top bar, shown over the current tab. */
private enum class Page { NONE, HISTORY, SETTINGS }

@Composable
fun CalculatorApp(model: AppViewModel, settings: Settings) {
    var tab by rememberSaveable { mutableStateOf(Tab.CALCULATOR) }
    var page by rememberSaveable { mutableStateOf(Page.NONE) }
    // Choosing a mode from any screen shows it.
    var seenChoices by rememberSaveable { mutableStateOf(model.modeChoices) }
    LaunchedEffect(model.modeChoices) {
        if (seenChoices != model.modeChoices) {
            seenChoices = model.modeChoices
            tab = Tab.CALCULATOR
            page = Page.NONE
        }
    }
    BackHandler(enabled = page != Page.NONE || tab != Tab.CALCULATOR) {
        if (page != Page.NONE) page = Page.NONE else tab = Tab.CALCULATOR
    }

    Scaffold(
        topBar = {
            TopBar(model, settings, tab, page) { next -> page = if (page == next) Page.NONE else next }
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = page == Page.NONE && tab == it,
                        onClick = {
                            tab = it
                            page = Page.NONE
                        },
                        icon = { Text(it.symbol, fontSize = 20.sp) },
                        label = { Text(it.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize()) {
            // One keypad height for every screen: half of the space, including the SHIFT / ALPHA row.
            val panelHeight = maxHeight * 0.5f
            when (page) {
                Page.HISTORY -> HistoryScreen(model) {
                    tab = Tab.CALCULATOR
                    page = Page.NONE
                }
                Page.SETTINGS -> SettingsScreen(model, settings)
                Page.NONE -> when (tab) {
                    Tab.CALCULATOR -> CalculatorScreen(model, settings, panelHeight)
                    Tab.GRAPH -> GraphScreen(model, settings, panelHeight)
                    Tab.CONVERT -> ConverterScreen(model, settings, panelHeight)
                }
            }
            model.question?.let { QuestionDialog(model, it) }
        }
    }
}

/** Keyboard switch on the left, undo and redo in the middle, History and Settings on the right. */
@Composable
private fun TopBar(model: AppViewModel, settings: Settings, tab: Tab, page: Page, onPage: (Page) -> Unit) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(horizontal = 8.dp)) {
        if (page == Page.NONE) {
            IconKey(
                R.drawable.ic_keyboard, "Phone keyboard", settings,
                Modifier.align(Alignment.CenterStart), selected = settings.systemKeyboard,
            ) { model.update { it.copy(systemKeyboard = !it.systemKeyboard) } }
            Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                UndoButtons(model, settings, tab)
            }
        } else {
            IconKey(R.drawable.ic_back, "Back", settings, Modifier.align(Alignment.CenterStart)) { onPage(page) }
        }
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconKey(R.drawable.ic_history, "History", settings, selected = page == Page.HISTORY) { onPage(Page.HISTORY) }
            IconKey(R.drawable.ic_settings, "Settings", settings, selected = page == Page.SETTINGS) { onPage(Page.SETTINGS) }
        }
    }
}

/** Each screen (and each graph tab) has its own undo history. */
@Composable
private fun UndoButtons(model: AppViewModel, settings: Settings, tab: Tab) {
    val canUndo: Boolean
    val canRedo: Boolean
    val undo: () -> Unit
    val redo: () -> Unit
    if (tab == Tab.CONVERT) {
        canUndo = model.canUndoConverter
        canRedo = model.canRedoConverter
        undo = { model.undoConverter() }
        redo = { model.redoConverter() }
    } else if (tab == Tab.CALCULATOR && model.mode == CalcMode.EQUATION && model.solverForm.kind != SolverKind.EQUATION) {
        canUndo = model.canUndoSolver
        canRedo = model.canRedoSolver
        undo = { model.undoSolver() }
        redo = { model.redoSolver() }
    } else if (tab == Tab.CALCULATOR && model.mode == CalcMode.STATISTICS) {
        canUndo = model.canUndoStatistics
        canRedo = model.canRedoStatistics
        undo = { model.undoStatistics() }
        redo = { model.redoStatistics() }
    } else if (tab == Tab.CALCULATOR && model.mode == CalcMode.MATRIX) {
        canUndo = model.canUndoMatrix
        canRedo = model.canRedoMatrix
        undo = { model.undoMatrix() }
        redo = { model.redoMatrix() }
    } else {
        val session = when {
            tab == Tab.GRAPH -> model.graphSession(model.book.tab.id)
            model.mode == CalcMode.EQUATION -> model.solver
            else -> model.calculator
        }
        val lines = session.state.lines
        canUndo = lines.isNotEmpty() && session.canUndo
        canRedo = session.canRedo
        undo = { session.undo() }
        redo = { session.redo() }
    }
    IconKey(R.drawable.ic_undo, "Undo", settings, enabled = canUndo, onClick = undo)
    IconKey(R.drawable.ic_redo, "Redo", settings, enabled = canRedo, onClick = redo)
}
