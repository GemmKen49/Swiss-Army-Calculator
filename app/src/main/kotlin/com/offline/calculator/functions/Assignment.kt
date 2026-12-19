package com.offline.calculator.functions

import com.offline.calculator.engine.CalcException

/** A line like a=2 typed into a tool, which gives the letter a value. */
object LetterAssignment {
    private val SHAPE = Regex("^([A-Za-z])\\s*=\\s*([^=<>≤≥]+)$")

    /** The letter and the text of its value for a line such as `a=2`, or null if the line is something else. */
    fun read(text: String): Pair<Char, String>? {
        val m = SHAPE.matchEntire(text.trim()) ?: return null
        return m.groupValues[1][0] to m.groupValues[2].trim()
    }

    /** The number [valueText] stands for; letters in it use the stored values. Refuses letters with no value. */
    fun valueOf(valueText: String, stored: Map<String, Double>): Double {
        val expr = bindLetters(ExprParser.parse(valueText), stored)
        freeLetters(expr).firstOrNull()?.let { throw CalcException("$it has no value yet") }
        if (has(expr, "x")) throw CalcException("The value cannot use x")
        return eval(expr)
    }
}
