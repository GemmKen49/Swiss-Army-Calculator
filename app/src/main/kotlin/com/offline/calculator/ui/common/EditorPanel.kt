package com.offline.calculator.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.offline.calculator.AppViewModel
import com.offline.calculator.calc.EditorSession
import com.offline.calculator.calc.SciKey
import com.offline.calculator.calc.ScientificKeys
import com.offline.calculator.data.Settings
import com.offline.calculator.ui.theme.Style

/** Height of the SHIFT / ALPHA row. Screens without it use keys of the same size by leaving it out. */
val ToolbarHeight = 44.dp

/** The control row and, unless the phone keyboard is in use, the keys or the ALPHA keyboard. */
@Composable
fun EditorPanel(
    model: AppViewModel,
    settings: Settings,
    session: EditorSession,
    numberKeys: List<List<SciKey>>,
    modifier: Modifier = Modifier,
) {
    val state = session.state
    Column(modifier) {
        Toolbar(model, settings, session)
        if (!settings.systemKeyboard && !settings.keypadCollapsed) {
            val keys = Modifier.weight(1f).fillMaxWidth()
            if (state.alpha) {
                LetterKeyboard(settings, session, keys)
            } else {
                ScientificKeypad(
                    rows = if (settings.functionKeys) ScientificKeys.functions else numberKeys,
                    settings = settings,
                    onKey = { model.ask(session.press(it), session) },
                    modifier = keys,
                    shift = state.shift,
                )
            }
        }
    }
}

@Composable
internal fun RowScope.PanelKey(
    settings: Settings,
    label: String,
    weight: Float = 1f,
    selected: Boolean = false,
    size: Float = 13f,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    Surface(
        onClick = {
            if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        modifier = Modifier.weight(weight).fillMaxHeight(),
        shape = Style.keyShape(settings.keyShape),
        color = if (selected) colors.primary else colors.secondaryContainer,
        contentColor = if (selected) colors.onPrimary else colors.onSecondaryContainer,
    ) {
        Box(contentAlignment = Alignment.Center) { Text(label, fontSize = size.sp, maxLines = 1, softWrap = false) }
    }
}

/** The height a keypad takes: all of [height], or just its top row when folded away. */
fun Settings.keypadPanel(height: Dp) = if (keypadCollapsed) ToolbarHeight else height

/** A keypad's top row: what the screen needs there, and at the far right the key that folds the keypad away. */
@Composable
fun KeypadBar(model: AppViewModel, settings: Settings, content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(ToolbarHeight).padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        content()
        PanelKey(settings, if (settings.keypadCollapsed) "▴" else "▾", 0.8f, size = 16f) {
            model.update { it.copy(keypadCollapsed = !it.keypadCollapsed) }
        }
    }
}

/** Keys under a [KeypadBar] that is empty (or holds [bar]), as tall as [panelHeight] in all. */
@Composable
fun SimpleKeypad(
    model: AppViewModel,
    settings: Settings,
    rows: List<List<SciKey>>,
    onKey: (SciKey) -> Unit,
    panelHeight: Dp,
    bar: @Composable RowScope.() -> Unit = { Spacer(Modifier.weight(8f)) },
) {
    Column(Modifier.fillMaxWidth().height(settings.keypadPanel(panelHeight))) {
        KeypadBar(model, settings, bar)
        if (!settings.keypadCollapsed) ScientificKeypad(rows, settings, onKey, Modifier.weight(1f).fillMaxWidth())
    }
}

/** SHIFT, ALPHA, cursor arrows, new line, the layout switch and the fold-away key. */
@Composable
private fun Toolbar(model: AppViewModel, settings: Settings, session: EditorSession) {
    val state = session.state
    KeypadBar(model, settings) {
        PanelKey(settings, "SHIFT", 1.4f, state.shift) { session.toggleShift() }
        PanelKey(settings, "ALPHA", 1.4f, state.alpha) { session.toggleAlpha() }
        PanelKey(settings, "◀") { session.left() }
        PanelKey(settings, "▲") { session.vertical(true) }
        PanelKey(settings, "▼") { session.vertical(false) }
        PanelKey(settings, "▶") { session.right() }
        PanelKey(settings, "⏎") { session.newLine() }
        PanelKey(settings, if (settings.functionKeys) "123" else "ƒ(x)", 1.4f) {
            if (session.state.alpha) session.toggleAlpha()
            model.update { it.copy(functionKeys = !it.functionKeys) }
        }
    }
}

/** A QWERTY layout for memories and typed names. */
@Composable
private fun LetterKeyboard(settings: Settings, session: EditorSession, modifier: Modifier) {
    val shift = session.state.shift
    val gap = 4.dp
    fun shown(c: Char) = (if (shift) c.uppercaseChar() else c).toString()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        ScientificKeys.letters.forEachIndexed { index, letters ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                if (index == 1) Spacer(Modifier.weight(0.5f))
                if (index == 2) PanelKey(settings, "⇧", 1.5f, shift, 22f) { session.toggleShift() }
                letters.forEach { c -> PanelKey(settings, shown(c), size = 20f) { session.letter(c) } }
                if (index == 2) PanelKey(settings, "⌫", 1.5f, size = 20f) { session.backspace() }
                if (index == 1) Spacer(Modifier.weight(0.5f))
            }
        }
        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            ScientificKeys.SYMBOLS.forEach { c -> PanelKey(settings, c.toString(), size = 20f) { session.type(c) } }
        }
    }
}
