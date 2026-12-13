package com.offline.calculator.ui.common

/** What a key does. */
sealed interface KeyAction {
    data class Insert(val text: String) : KeyAction
    data object Clear : KeyAction
    data object Backspace : KeyAction
    data object Equals : KeyAction
}

enum class KeyStyle { NUMBER, OPERATOR, FUNCTION, ACTION, EQUALS }

data class Key(val label: String, val action: KeyAction, val style: KeyStyle = KeyStyle.NUMBER)

/** EDIT THESE ROWS to move, add or remove keys. Every row is stretched to the full width. */
object KeyLayouts {
    private fun num(text: String) = Key(text, KeyAction.Insert(text))
    private fun op(text: String) = Key(text, KeyAction.Insert(text), KeyStyle.OPERATOR)
    private fun fn(label: String, text: String = label) = Key(label, KeyAction.Insert(text), KeyStyle.FUNCTION)
    private val clear = Key("C", KeyAction.Clear, KeyStyle.ACTION)
    private val back = Key("⌫", KeyAction.Backspace, KeyStyle.ACTION)
    private val equals = Key("=", KeyAction.Equals, KeyStyle.EQUALS)

    val basic = listOf(
        listOf(clear, op("("), op(")"), op("÷")),
        listOf(num("7"), num("8"), num("9"), op("×")),
        listOf(num("4"), num("5"), num("6"), op("−")),
        listOf(num("1"), num("2"), num("3"), op("+")),
        listOf(num("0"), num("."), op("%"), back, equals),
    )

    val scientific = listOf(
        listOf(fn("sin", "sin("), fn("cos", "cos("), fn("tan", "tan("), fn("ln", "ln("), fn("log", "log(")),
        listOf(fn("sin⁻¹", "asin("), fn("cos⁻¹", "acos("), fn("tan⁻¹", "atan("), fn("eˣ", "e^"), fn("10ˣ", "10^")),
        listOf(fn("√", "sqrt("), fn("∛", "cbrt("), fn("x²", "^2"), fn("xʸ", "^"), fn("n!", "!")),
        listOf(fn("π"), fn("e"), fn("ans"), fn("nCr"), fn("nPr")),
        listOf(fn("sinh", "sinh("), fn("cosh", "cosh("), fn("|x|", "abs("), fn("mod"), fn("EE", "E")),
    )

    val graph = listOf(
        listOf(fn("x"), fn("x²", "^2"), fn("xʸ", "^"), fn("√", "sqrt("), fn("π"), fn("e")),
        listOf(fn("sin", "sin("), fn("cos", "cos("), fn("tan", "tan("), fn("ln", "ln("), fn("log", "log("), fn("|x|", "abs(")),
        listOf(num("7"), num("8"), num("9"), op("("), op(")"), back),
        listOf(num("4"), num("5"), num("6"), op("×"), op("÷"), clear),
        listOf(num("1"), num("2"), num("3"), op("+"), op("−")),
        listOf(num("0"), num("."), fn("n!", "!"), fn("mod")),
    )

    val converter = listOf(
        listOf(num("7"), num("8"), num("9"), back),
        listOf(num("4"), num("5"), num("6"), clear),
        listOf(num("1"), num("2"), num("3"), op("×")),
        listOf(num("0"), num("."), op("−"), op("÷")),
    )
}
