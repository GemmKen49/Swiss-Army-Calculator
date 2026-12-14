package com.offline.calculator.ui.common

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.awaitCancellation

/** A one-line box filled by the built-in keys; the phone keyboard opens only when it is switched on. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun KeypadField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    label: String,
    useSystemKeyboard: Boolean,
    modifier: Modifier,
    onFocus: () -> Unit,
) {
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            if (useSystemKeyboard) next.startInputMethod(request) else awaitCancellation()
        },
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            singleLine = true,
            modifier = modifier.onFocusChanged { if (it.isFocused) onFocus() },
        )
    }
}
