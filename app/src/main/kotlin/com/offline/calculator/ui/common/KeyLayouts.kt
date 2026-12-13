package com.offline.calculator.ui.common

/** What a key does in the converter's plain text field. All keys are defined in calc/ScientificKeys.kt. */
sealed interface KeyAction {
    data class Insert(val text: String) : KeyAction
    data object Clear : KeyAction
    data object Backspace : KeyAction
}
