package com.offline.calculator.mathedit

import com.offline.calculator.engine.CalcException

/** Turns the textbook structure into the text the calculator engine reads. */
object Linearizer {
    fun code(nodes: List<Node>): String = buildString {
        nodes.forEach { node ->
            when (node) {
                is Node.Token -> append(node.code)
                is Node.Box -> {
                    val s = node.slots.map { slot ->
                        if (slot.isEmpty()) throw CalcException("Fill in the empty box")
                        code(slot)
                    }
                    append(
                        when (node.kind) {
                            BoxKind.FRACTION -> "((${s[0]})÷(${s[1]}))"
                            BoxKind.MIXED -> "((${s[0]})+(${s[1]})÷(${s[2]}))"
                            BoxKind.SQRT -> "sqrt(${s[0]})"
                            BoxKind.ROOT -> "root(${s[0]},${s[1]})"
                            BoxKind.POWER -> "^(${s[0]})"
                            BoxKind.LOGBASE -> "logb(${s[0]},${s[1]})"
                            BoxKind.ABS -> "abs(${s[0]})"
                            BoxKind.INTEGRAL -> "integ(${s[2]},${s[0]},${s[1]})"
                            BoxKind.DERIVATIVE -> "deriv(${s[0]},${s[1]})"
                            BoxKind.SUM -> "sigma(${s[2]},${s[0]},${s[1]})"
                        },
                    )
                }
            }
        }
    }
}

/** Compact storage form that keeps the structure, using control characters as markers. */
object MathCodec {
    private const val TOKEN = '\u0002'
    private const val CODE = '\u0003'
    private const val TOKEN_END = '\u0004'
    private const val BOX = '\u0005'
    private const val SLOT_END = '\u0006'
    /** Marks a history entry as textbook form rather than plain text. */
    const val PREFIX = "\u0001"

    fun encode(nodes: List<Node>): String = buildString { write(nodes, this) }

    private fun write(nodes: List<Node>, out: StringBuilder) {
        nodes.forEach { node ->
            when (node) {
                is Node.Token -> out.append(TOKEN).append(node.show).append(CODE).append(node.code).append(TOKEN_END)
                is Node.Box -> {
                    out.append(BOX).append('A' + node.kind.ordinal)
                    node.slots.forEach { write(it, out); out.append(SLOT_END) }
                }
            }
        }
    }

    /** Damaged text yields as much as could be read. */
    fun decode(text: String): List<Node> {
        var i = 0
        fun row(depth: Int): List<Node> {
            val nodes = mutableListOf<Node>()
            while (i < text.length) {
                when (text[i++]) {
                    TOKEN -> {
                        val middle = text.indexOf(CODE, i)
                        val end = text.indexOf(TOKEN_END, i)
                        if (middle < 0 || end < middle) {
                            i = text.length
                        } else {
                            nodes += Node.Token(text.substring(i, middle), text.substring(middle + 1, end))
                            i = end + 1
                        }
                    }
                    BOX -> {
                        val kind = text.getOrNull(i++)?.let { BoxKind.entries.getOrNull(it - 'A') }
                        if (kind == null || depth > 30) i = text.length
                        else nodes += Node.Box(kind, List(kind.slots) { row(depth + 1) })
                    }
                    SLOT_END -> return nodes
                }
            }
            return nodes
        }
        return row(0)
    }

    /** Plain text (older history, results) as one token per character. */
    fun fromText(text: String): List<Node> = text.map { c ->
        if (c == '-') Node.Token("−") else Node.Token(c.toString())
    }
}

/** Readable one-line text, used where an expression has to be selectable. */
object MathText {
    fun plain(nodes: List<Node>): String = buildString {
        nodes.forEach { node ->
            when (node) {
                is Node.Token -> append(node.show)
                is Node.Box -> {
                    val s = node.slots.map { plain(it) }
                    fun part(i: Int) = if (node.slots[i].size > 1 && !isNumber(s[i])) "(${s[i]})" else s[i]
                    append(
                        when (node.kind) {
                            BoxKind.FRACTION -> "${part(0)}/${part(1)}"
                            BoxKind.MIXED -> "${s[0]} ${part(1)}/${part(2)}"
                            BoxKind.SQRT -> "√(${s[0]})"
                            BoxKind.ROOT -> "root(${s[0]}, ${s[1]})"
                            BoxKind.POWER -> "^${part(0)}"
                            BoxKind.LOGBASE -> "log_${part(0)}(${s[1]})"
                            BoxKind.ABS -> "|${s[0]}|"
                            BoxKind.INTEGRAL -> "∫(${s[2]}, ${s[0]}, ${s[1]})"
                            BoxKind.DERIVATIVE -> "d/dx(${s[0]}) at x=${s[1]}"
                            BoxKind.SUM -> "Σ(${s[2]}, x=${s[0]}..${s[1]})"
                        },
                    )
                }
            }
        }
    }

    private fun isNumber(text: String) = text.all { it.isDigit() || it == '.' }
}
