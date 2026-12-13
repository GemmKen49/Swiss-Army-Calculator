package com.offline.calculator.engine

/** Pure text editing rules for the keypad, kept free of Android types so they can be tested. */
object InputEditor {
    data class Edit(val text: String, val start: Int, val end: Int = start)

    private val chunks = listOf(
        "asinh(", "acosh(", "atanh(", "asin(", "acos(", "atan(", "sinh(", "cosh(", "tanh(",
        "sqrt(", "cbrt(", "sin(", "cos(", "tan(", "log(", "abs(", "exp(", "ln(",
        "mod", "nCr", "nPr", "ans",
    )

    fun insert(current: Edit, value: String): Edit {
        val (from, to) = bounds(current)
        // "2" followed by the 10ˣ key must mean 2×10^, not 210^.
        val before = current.text.getOrNull(from - 1)
        val joins = value == "10^" && before != null && (before.isDigit() || before in ".)!%πe")
        val inserted = if (joins) "×$value" else value
        val text = current.text.substring(0, from) + inserted + current.text.substring(to)
        return Edit(text, from + inserted.length)
    }

    /** Deletes the selection, a whole function name such as "sin(", or one character. */
    fun backspace(current: Edit): Edit {
        val (from, to) = bounds(current)
        if (from != to) return Edit(current.text.removeRange(from, to), from)
        if (from == 0) return current
        val before = current.text.substring(0, from)
        val length = chunks.firstOrNull { before.endsWith(it) }?.length ?: 1
        return Edit(current.text.removeRange(from - length, from), from - length)
    }

    /**
     * What a key press does right after "=": operators continue from the result,
     * anything else starts a new expression.
     */
    fun afterResult(result: String, value: String): Edit {
        val continues = value in setOf("+", "−", "×", "÷", "^", "^2", "!", "%", "mod", "nCr", "nPr")
        if (!continues) return insert(Edit("", 0), value)
        val needsBrackets = (result.startsWith("-") || 'E' in result) && value.first() in "^!%"
        val base = if (needsBrackets) "($result)" else result
        return insert(Edit(base, base.length), value)
    }

    private fun bounds(edit: Edit): Pair<Int, Int> {
        val a = edit.start.coerceIn(0, edit.text.length)
        val b = edit.end.coerceIn(0, edit.text.length)
        return minOf(a, b) to maxOf(a, b)
    }
}
