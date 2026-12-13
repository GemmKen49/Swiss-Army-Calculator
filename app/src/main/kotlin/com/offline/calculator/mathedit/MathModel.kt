package com.offline.calculator.mathedit

/** Textbook structures. Each has slots the cursor can enter. */
enum class BoxKind(val slots: Int) {
    FRACTION(2),   // numerator, denominator
    MIXED(3),      // whole, numerator, denominator
    SQRT(1),
    ROOT(2),       // index, radicand
    POWER(1),      // exponent
    LOGBASE(2),    // base, argument
    ABS(1),
    INTEGRAL(3),   // lower, upper, body
    DERIVATIVE(2), // body, point
    SUM(3),        // lower, upper, body
}

sealed interface Node {
    /** A single key press: [show] is drawn, [code] is what the calculator reads. */
    data class Token(val show: String, val code: String = show) : Node
    data class Box(val kind: BoxKind, val slots: List<List<Node>>) : Node
}

/** Which box in a row, and which of its slots. */
data class Step(val index: Int, val slot: Int)

data class Cursor(val path: List<Step> = emptyList(), val pos: Int = 0)
