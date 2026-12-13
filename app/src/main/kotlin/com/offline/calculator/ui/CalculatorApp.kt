package com.offline.calculator.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.data.Settings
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
    HISTORY("History", "↺"),
    SETTINGS("Settings", "⚙"),
}

@Composable
fun CalculatorApp(model: AppViewModel, settings: Settings) {
    var tab by rememberSaveable { mutableStateOf(Tab.CALCULATOR) }
    BackHandler(enabled = tab != Tab.CALCULATOR) { tab = Tab.CALCULATOR }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { Text(it.symbol, fontSize = 20.sp) },
                        label = { Text(it.label, maxLines = 1) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).imePadding().fillMaxSize()) {
            when (tab) {
                Tab.CALCULATOR -> CalculatorScreen(model, settings)
                Tab.GRAPH -> GraphScreen(model, settings)
                Tab.CONVERT -> ConverterScreen(model, settings)
                Tab.HISTORY -> HistoryScreen(model) { tab = Tab.CALCULATOR }
                Tab.SETTINGS -> SettingsScreen(model, settings)
            }
            model.question?.let { QuestionDialog(model, it) }
        }
    }
}
