package com.offline.calculator.graph

import com.offline.calculator.engine.CalcException

/**
 * What a graph line keeps besides its expression: its own name and colour.
 * Older versions kept the relation (>, ≤ …) here; [legacy] still reads it.
 */
data class LineStyle(val name: String = "", val color: Int? = null, val legacy: Relation = Relation.EQUAL) {
    fun encode(): String =
        if (name.isEmpty() && color == null && legacy == Relation.EQUAL) ""
        else listOf(name, color?.toString().orEmpty(), legacy.name).joinToString("$SEPARATOR")

    companion object {
        const val SEPARATOR = '\u0015'
        const val MAX_NAME = 10

        fun cleanName(text: String) = text.filter { !it.isISOControl() }.trim().take(MAX_NAME)

        fun of(tag: String): LineStyle {
            if (SEPARATOR !in tag) return LineStyle(legacy = Relation.of(tag))
            val part = tag.split(SEPARATOR)
            return LineStyle(
                name = cleanName(part[0]),
                color = part.getOrNull(1)?.toIntOrNull(),
                legacy = Relation.of(part.getOrNull(2).orEmpty()),
            )
        }
    }
}

/** The name shown for line number [index]: the chosen one, or y1, y2 … (r1, r2 … for radial plots). */
fun lineName(style: LineStyle, index: Int, polar: Boolean) =
    style.name.ifEmpty { (if (polar) "r" else "y") + (index + 1) }

/** A line split at its relation symbol; the right side is what follows it. */
class RelationParts(val relation: Relation, val left: String, val right: String)

/** A typed function can carry its own relation: "y ≥ x²", "≥ x²" or just "x²". */
object RelationText {
    private const val MARKS = "=<>≤≥"

    /** True if [code] uses y as a variable, as in x²+y²=10. */
    fun usesY(code: String) = Regex("(?<![A-Za-z])y(?![A-Za-z])").containsMatchIn(code)

    /** The text on each side of its one relation symbol, or null if there is none. */
    fun parts(code: String): RelationParts? {
        val text = code.replace("<=", "≤").replace(">=", "≥")
        val marks = text.indices.filter { text[it] in MARKS }
        if (marks.isEmpty()) return null
        if (marks.size > 1) throw CalcException("Use only one of = < > ≤ ≥ in a function")
        val relation = Relation.entries.first { it.symbol == text[marks[0]].toString() }
        return RelationParts(relation, text.substring(0, marks[0]).trim(), text.substring(marks[0] + 1).trim())
    }

    /** Whether [left] is just y, r or the function's own name, so the line is a plain function. */
    fun isPlainLeft(left: String, names: Collection<String>): Boolean {
        val key = left.filter { !it.isWhitespace() }.lowercase()
        return key.isEmpty() || key in names.map { it.lowercase() }.flatMap { listOf(it, "$it(x)", "$it(θ)") }
    }

    /**
     * Splits [code] at its one relation symbol. The left side may be empty, y (r for radial plots)
     * or one of [names]. Without a symbol the relation is null and the whole text is the function.
     */
    fun split(code: String, names: Collection<String>): Pair<Relation?, String> {
        val text = code.replace("<=", "≤").replace(">=", "≥")
        val marks = text.indices.filter { text[it] in MARKS }
        if (marks.isEmpty()) return null to text
        if (marks.size > 1) throw CalcException("Use only one of = < > ≤ ≥ in a function")
        val at = marks[0]
        val left = text.substring(0, at).filter { !it.isWhitespace() }.lowercase()
        val allowed = names.map { it.lowercase() }.flatMap { listOf(it, "$it(x)", "$it(θ)") }
        if (left.isNotEmpty() && left !in allowed) {
            throw CalcException("Write y, r or the function's name before ${text[at]}")
        }
        val relation = Relation.entries.first { it.symbol == text[at].toString() }
        return relation to text.substring(at + 1).trim()
    }
}
