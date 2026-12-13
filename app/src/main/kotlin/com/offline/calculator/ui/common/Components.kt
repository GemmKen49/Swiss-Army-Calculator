package com.offline.calculator.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.InputEditor
import com.offline.calculator.ui.theme.Style
import kotlinx.coroutines.awaitCancellation

fun applyKey(value: TextFieldValue, action: KeyAction): TextFieldValue {
    val current = InputEditor.Edit(value.text, value.selection.start, value.selection.end)
    val next = when (action) {
        is KeyAction.Insert -> InputEditor.insert(current, action.text)
        KeyAction.Backspace -> InputEditor.backspace(current)
        KeyAction.Clear -> InputEditor.Edit("", 0)
        KeyAction.Equals -> current
    }
    return TextFieldValue(next.text, TextRange(next.start, next.end))
}

/**
 * A text field with a movable cursor that only opens the phone keyboard when asked,
 * so the built-in keys can be used without it popping up.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun ExpressionField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    useSystemKeyboard: Boolean,
    textStyle: TextStyle,
    modifier: Modifier = Modifier,
    onDone: () -> Unit = {},
    autoFocus: Boolean = true,
    textAlign: TextAlign = TextAlign.End,
) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(useSystemKeyboard) {
        if (autoFocus) {
            focus.requestFocus()
            if (useSystemKeyboard) keyboard?.show() else keyboard?.hide()
        }
    }
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            if (useSystemKeyboard) next.startInputMethod(request) else awaitCancellation()
        },
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier.focusRequester(focus),
            textStyle = textStyle.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = textAlign),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )
    }
}

/** A grid of keys that fills whatever space it is given. */
@Composable
fun Keypad(rows: List<List<Key>>, settings: Settings, onKey: (KeyAction) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val gap = settings.keySpacing.dp
    Column(modifier, verticalArrangement = Arrangement.spacedBy(gap)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { key ->
                    val colors = MaterialTheme.colorScheme
                    val (background, foreground) = when (key.style) {
                        KeyStyle.NUMBER -> colors.surfaceContainerHigh to colors.onSurface
                        KeyStyle.OPERATOR -> colors.secondaryContainer to colors.onSecondaryContainer
                        KeyStyle.FUNCTION -> colors.surfaceContainerLow to colors.primary
                        KeyStyle.ACTION -> colors.tertiaryContainer to colors.onTertiaryContainer
                        KeyStyle.EQUALS -> colors.primary to colors.onPrimary
                    }
                    Surface(
                        onClick = {
                            if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onKey(key.action)
                        },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        shape = Style.keyShape(settings.keyShape),
                        color = background,
                        contentColor = foreground,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            val small = key.style == KeyStyle.FUNCTION
                            val size = if (small) Style.scientificKeyTextSize else Style.keyTextSize
                            Text(key.label, fontSize = size * settings.keyTextScale, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}

/** A horizontally scrolling row of single-choice chips. */
@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}
