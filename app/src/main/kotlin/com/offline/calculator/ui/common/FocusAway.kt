package com.offline.calculator.ui.common

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalFocusManager
import com.offline.calculator.data.Settings

/** Whether the phone keyboard is showing. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun phoneKeyboardOpen(): Boolean = WindowInsets.isImeVisible

/**
 * True when nothing can type into a box right now: the built-in keys are folded away, or the phone keyboard
 * is switched on in Settings but closed.
 */
@Composable
fun keysAway(settings: Settings): Boolean {
    val open = phoneKeyboardOpen()
    return if (settings.systemKeyboard) !open else settings.keypadCollapsed
}

/** Lets go of the focused box when [away] becomes true, so no box looks ready for typing. */
@Composable
fun UnfocusWhen(away: Boolean) {
    val focus = LocalFocusManager.current
    LaunchedEffect(away) { if (away) focus.clearFocus() }
}
