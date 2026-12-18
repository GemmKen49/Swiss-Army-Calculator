package com.offline.calculator.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.offline.calculator.guide.Guide
import com.offline.calculator.guide.GuideTopic
import com.offline.calculator.AppViewModel
import com.offline.calculator.R
import com.offline.calculator.calc.CalcMode
import com.offline.calculator.data.Settings
import com.offline.calculator.solver.SolverKind
import com.offline.calculator.ui.common.IconKey
import com.offline.calculator.ui.common.QuestionDialog
import com.offline.calculator.ui.screens.CalculatorScreen
import com.offline.calculator.ui.screens.ConverterScreen
import com.offline.calculator.ui.screens.Destination
import com.offline.calculator.ui.screens.GraphScreen
import com.offline.calculator.ui.screens.GuideScreen
import com.offline.calculator.ui.screens.HomeScreen
import com.offline.calculator.ui.screens.HistoryScreen
import com.offline.calculator.ui.screens.SettingsScreen
import com.offline.calculator.ui.screens.mode

private enum class Tab { HOME, CALCULATOR, GRAPH, CONVERT }

/** Screens opened from the top bar, shown over the current tab. */
private enum class Page { NONE, HISTORY, SETTINGS, GUIDE }

@Composable
fun CalculatorApp(model: AppViewModel, settings: Settings) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    var page by rememberSaveable { mutableStateOf(Page.NONE) }
    // The guide opens on the screen you were on (or its list of everything from the home screen), and keeps that start.
    var guideStart by rememberSaveable { mutableStateOf<String?>(null) }
    val guideTopic: GuideTopic? = when {
        page == Page.HISTORY -> GuideTopic.HISTORY
        page == Page.SETTINGS -> GuideTopic.SETTINGS
        tab == Tab.HOME -> null
        tab == Tab.GRAPH -> GuideTopic.GRAPH
        tab == Tab.CONVERT -> GuideTopic.CONVERTER
        else -> Guide.topicFor(model.mode)
    }
    // Choosing a mode from any screen shows it.
    var seenChoices by rememberSaveable { mutableStateOf(model.modeChoices) }
    LaunchedEffect(model.modeChoices) {
        if (seenChoices != model.modeChoices) {
            seenChoices = model.modeChoices
            tab = Tab.CALCULATOR
            page = Page.NONE
        }
    }
    BackHandler(enabled = page != Page.NONE || tab != Tab.HOME) {
        if (page != Page.NONE) page = Page.NONE else tab = Tab.HOME
    }

    Scaffold(
        topBar = {
            TopBar(model, settings, tab, page, onHome = {
                tab = Tab.HOME
                page = Page.NONE
            }, onInfo = {
                if (page == Page.GUIDE) {
                    page = Page.NONE
                } else {
                    guideStart = guideTopic?.name
                    page = Page.GUIDE
                }
            }) { next -> page = if (page == next) Page.NONE else next }
        },
    ) { padding ->
        BoxWithConstraints(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize()) {
            // One keypad height for every screen: half of the space, including the SHIFT / ALPHA row.
            val panelHeight = maxHeight * 0.5f
            when (page) {
                Page.HISTORY -> HistoryScreen(model) {
                    model.chooseMode(CalcMode.DEFAULT)
                    tab = Tab.CALCULATOR
                    page = Page.NONE
                }
                Page.SETTINGS -> SettingsScreen(model, settings)
                Page.GUIDE -> GuideScreen(GuideTopic.entries.firstOrNull { it.name == guideStart }, settings)
                Page.NONE -> when (tab) {
                    Tab.HOME -> HomeScreen(settings) { destination ->
                        val mode = destination.mode()
                        if (mode != null) {
                            // Opening a mode from here also leaves the home screen.
                            model.chooseMode(mode)
                            tab = Tab.CALCULATOR
                        } else {
                            tab = if (destination == Destination.GRAPH) Tab.GRAPH else Tab.CONVERT
                        }
                    }
                    Tab.CALCULATOR -> CalculatorScreen(model, settings, panelHeight)
                    Tab.GRAPH -> GraphScreen(model, settings, panelHeight)
                    Tab.CONVERT -> ConverterScreen(model, settings, panelHeight)
                }
            }
            model.question?.let { QuestionDialog(model, it) }
        }
    }
}

/**
 * Home and the keyboard switch on the left, undo and redo in the middle, Guide, History and Settings on the right.
 * On a narrow screen the three groups share the width instead, so the middle one can never run into the others.
 */
@Composable
private fun TopBar(
    model: AppViewModel, settings: Settings, tab: Tab, page: Page,
    onHome: () -> Unit, onInfo: () -> Unit, onPage: (Page) -> Unit,
) {
    // The home screen has nothing to undo, and the pages opened from the bar have their own controls.
    val showUndo = page == Page.NONE && tab != Tab.HOME
    BoxWithConstraints(Modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(horizontal = 8.dp)) {
        if (maxWidth >= 396.dp) {
            Box(Modifier.align(Alignment.CenterStart)) { TopLeft(model, settings, tab, page, onHome, onPage) }
            if (showUndo) {
                Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    UndoButtons(model, settings, tab)
                }
            }
            Box(Modifier.align(Alignment.CenterEnd)) { TopRight(settings, page, onInfo, onPage) }
        } else {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                TopLeft(model, settings, tab, page, onHome, onPage)
                Spacer(Modifier.weight(1f))
                if (showUndo) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { UndoButtons(model, settings, tab) }
                    Spacer(Modifier.weight(1f))
                }
                TopRight(settings, page, onInfo, onPage)
            }
        }
    }
}

@Composable
private fun TopLeft(model: AppViewModel, settings: Settings, tab: Tab, page: Page, onHome: () -> Unit, onPage: (Page) -> Unit) {
    if (page == Page.NONE) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconKey(R.drawable.ic_home, "Home", settings, selected = tab == Tab.HOME, onClick = onHome)
            IconKey(
                R.drawable.ic_keyboard, "Phone keyboard", settings, selected = settings.systemKeyboard,
            ) { model.update { it.copy(systemKeyboard = !it.systemKeyboard) } }
        }
    } else {
        IconKey(R.drawable.ic_back, "Back", settings) { onPage(page) }
    }
}

@Composable
private fun TopRight(settings: Settings, page: Page, onInfo: () -> Unit, onPage: (Page) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconKey(R.drawable.ic_info, "Guide", settings, selected = page == Page.GUIDE, onClick = onInfo)
        IconKey(R.drawable.ic_history, "History", settings, selected = page == Page.HISTORY) { onPage(Page.HISTORY) }
        IconKey(R.drawable.ic_settings, "Settings", settings, selected = page == Page.SETTINGS) { onPage(Page.SETTINGS) }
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
    } else if (tab == Tab.CALCULATOR && model.mode in setOf(CalcMode.VENN, CalcMode.TRIG, CalcMode.SEQUENCE, CalcMode.LOGEXP, CalcMode.VECTORS, CalcMode.INDEX, CalcMode.FUNCTIONS)) {
        // These screens use text boxes, which undo for themselves.
        canUndo = false
        canRedo = false
        undo = {}
        redo = {}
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
