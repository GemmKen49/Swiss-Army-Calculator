package com.offline.calculator.ui.common

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

private const val FILLER = "  "

/**
 * An invisible text field that opens the phone keyboard and reports what is typed.
 * The textbook display is drawn separately, so this only collects key strokes.
 * Changing [reopen] shows the keyboard again after it was dismissed.
 */
@Composable
fun KeyboardCapture(reopen: Int, onChar: (Char) -> Unit, onBackspace: () -> Unit) {
    val reset = TextFieldValue(FILLER, TextRange(FILLER.length))
    var value by remember { mutableStateOf(reset) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(reopen) {
        focus.requestFocus()
        keyboard?.show()
    }
    BasicTextField(
        value = value,
        onValueChange = { next ->
            val text = next.text
            if (text.length < FILLER.length) {
                repeat(FILLER.length - text.length) { onBackspace() }
            } else {
                text.removePrefix(FILLER).forEach(onChar)
            }
            value = reset
        },
        modifier = Modifier.size(1.dp).alpha(0f).focusRequester(focus),
        // The password type switches off suggestions, so each key arrives as it is pressed.
        keyboardOptions = KeyboardOptions(
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onChar('\n') }),
    )
}
