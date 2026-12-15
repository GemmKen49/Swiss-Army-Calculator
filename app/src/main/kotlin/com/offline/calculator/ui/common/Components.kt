package com.offline.calculator.ui.common

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.offline.calculator.calc.Cmd
import com.offline.calculator.calc.SciKey
import com.offline.calculator.data.Settings
import com.offline.calculator.engine.InputEditor
import com.offline.calculator.ui.theme.Style
import kotlinx.coroutines.awaitCancellation

/** What a number pad key does in a plain text box, or null if it does nothing there. */
fun applyNumberKey(value: TextFieldValue, key: SciKey): TextFieldValue? {
    val action = when (val command = key.primary) {
        is Cmd.Type -> KeyAction.Insert(command.token.code)
        Cmd.TenPower -> {
            val before = value.text.getOrNull(value.selection.start - 1)
            val joins = before != null && (before.isDigit() || before == '.' || before == ')')
            KeyAction.Insert(if (joins) "×10^" else "10^")
        }
        Cmd.Delete -> KeyAction.Backspace
        Cmd.Clear -> KeyAction.Clear
        else -> return null
    }
    return applyKey(value, action)
}

fun applyKey(value: TextFieldValue, action: KeyAction): TextFieldValue {
    val current = InputEditor.Edit(value.text, value.selection.start, value.selection.end)
    val next = when (action) {
        is KeyAction.Insert -> InputEditor.insert(current, action.text)
        KeyAction.Backspace -> InputEditor.backspace(current)
        KeyAction.Clear -> InputEditor.Edit("", 0)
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
            // One line that scrolls sideways and follows the cursor.
            singleLine = true,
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

/** A horizontally scrolling row of single-choice chips. */
@Composable
fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

/** A button showing the current choice that opens a menu of the others. */
@Composable
fun <T> Dropdown(options: List<T>, selected: T, label: (T) -> String, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(
            onClick = { open = true },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
        ) {
            Text("${label(selected)} ▾", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        onSelect(option)
                        open = false
                    },
                )
            }
        }
    }
}
