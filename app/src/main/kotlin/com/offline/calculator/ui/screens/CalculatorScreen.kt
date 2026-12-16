package com.offline.calculator.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.CalcMode
import com.offline.calculator.calc.EditorSession
import com.offline.calculator.calc.MenuKind
import com.offline.calculator.calc.Prompt
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.data.Settings
import com.offline.calculator.mathedit.Cursor
import com.offline.calculator.ui.common.EditorPanel
import com.offline.calculator.ui.common.KeyboardCapture
import com.offline.calculator.ui.common.MathView
import com.offline.calculator.ui.common.keypadPanel
import com.offline.calculator.ui.common.Sideways
import com.offline.calculator.ui.theme.Style

@Composable
fun CalculatorScreen(model: AppViewModel, settings: Settings, panelHeight: Dp) {
    if (model.mode == CalcMode.EQUATION) {
        EquationScreen(model, settings, panelHeight)
        return
    }
    if (model.mode == CalcMode.MATRIX) {
        MatrixScreen(model, settings, panelHeight)
        return
    }
    if (model.mode == CalcMode.STATISTICS) {
        StatisticsScreen(model, settings, panelHeight)
        return
    }
    if (model.mode == CalcMode.VENN) {
        VennScreen(model, settings)
        return
    }
    var reopen by remember { mutableIntStateOf(0) }
    val showKeys = !settings.systemKeyboard
    val session = model.calculator

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 4.dp)) {
        val landscape = maxWidth > maxHeight && showKeys
        val onTapDisplay = { reopen++; Unit }
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(0.45f).fillMaxHeight().padding(end = 8.dp)) {
                    ModeBar(model)
                    Display(model, settings, session, onTapDisplay, Modifier.weight(1f).fillMaxWidth())
                }
                EditorPanel(model, settings, session, ScientificKeys.numbers, Modifier.weight(0.55f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                ModeBar(model)
                Display(model, settings, session, onTapDisplay, Modifier.weight(1f).fillMaxWidth())
                // The phone keyboard replaces the built-in keys while it is in use.
                val panel = if (showKeys) Modifier.height(settings.keypadPanel(panelHeight)) else Modifier
                EditorPanel(model, settings, session, ScientificKeys.numbers, panel.fillMaxWidth())
            }
        }
        if (settings.systemKeyboard) KeyboardCapture(reopen, session::type, session::backspace)
    }
}

/** The Mode button, at the top right like on the other modes' screens. */
@Composable
private fun ModeBar(model: AppViewModel) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = { model.ask(Prompt.Menu(MenuKind.MODE), model.calculator) }) { Text("Mode") }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Display(
    model: AppViewModel,
    settings: Settings,
    session: EditorSession,
    onTap: () -> Unit,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val state = session.state
    val scroll = rememberScrollState()
    val answerPosition = remember { BringIntoViewRequester() }
    val shown = state.line

    // Scrolls to a new answer (or error) once it has been laid out.
    LaunchedEffect(state.active, shown.answer?.value, shown.error) {
        if (shown.answer == null && shown.error == null) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        if (state.active == state.lines.lastIndex) scroll.animateScrollTo(scroll.maxValue)
        else answerPosition.bringIntoView()
    }

    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val status = listOfNotNull(
                "S".takeIf { state.shift }, "hyp".takeIf { state.hyp },
                "M".takeIf { (state.variables['M'] ?: 0.0) != 0.0 },
            ).joinToString("  ")
            Text(status, Modifier.weight(1f), color = colors.primary, style = MaterialTheme.typography.labelLarge)
            // Just an indicator; SHIFT Ans (DRG) changes it.
            Text(settings.angleMode.name, color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val minHeight = maxHeight
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).clickable(
                    interactionSource = null,
                    indication = null,
                    onClick = onTap,
                ).heightIn(min = minHeight),
            ) {
                state.lines.forEachIndexed { index, line ->
                    val active = index == state.active
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(if (active && state.lines.size > 1) colors.surfaceContainerLow else Color.Transparent)
                            .clickable(interactionSource = null, indication = null) {
                                session.select(index, Cursor(emptyList(), line.editor.nodes.size))
                                onTap()
                            }
                            .padding(vertical = 4.dp),
                    ) {
                        Sideways(Modifier.fillMaxWidth()) {
                            MathView(
                                nodes = line.editor.nodes,
                                size = Style.mathSize,
                                color = colors.onSurface,
                                maxWidth = Float.POSITIVE_INFINITY,
                                cursor = if (active) line.editor.cursor else null,
                                cursorColor = colors.primary,
                                onTap = { cursor ->
                                    session.select(index, cursor)
                                    onTap()
                                },
                            )
                        }
                        val answer = line.answer
                        val preview = if (active && session === model.calculator) model.preview() else null
                        var result = Modifier.fillMaxWidth()
                        if (active) result = result.bringIntoViewRequester(answerPosition)
                        // Tapping an answer cycles fraction, mixed number and decimal.
                        if (answer != null) result = result.clickable { session.cycleFormat(index) }
                        Sideways(result, end = true) {
                            when {
                                line.error != null -> Text(line.error, color = colors.error, maxLines = 1, softWrap = false)
                                answer != null -> MathView(
                                    answer.nodes(), Style.answerSize, colors.primary, Float.POSITIVE_INFINITY,
                                )
                                preview != null -> Text(
                                    "= $preview", color = colors.onSurfaceVariant, fontSize = 20.sp,
                                    maxLines = 1, softWrap = false,
                                )
                            }
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
