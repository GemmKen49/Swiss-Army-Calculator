package com.offline.calculator.mathedit

import kotlin.math.abs
import kotlin.math.max

/** Width of a piece of text at a size in pixels. The screen supplies the real font. */
fun interface TextWidth {
    fun of(text: String, size: Float): Float
}

sealed interface Draw {
    data class Text(val text: String, val x: Float, val baseline: Float, val size: Float) : Draw
    data class Line(val x1: Float, val y1: Float, val x2: Float, val y2: Float) : Draw
    /** An empty slot waiting for input. */
    data class Empty(val x: Float, val top: Float, val width: Float, val height: Float) : Draw
}

/** A place the cursor can be, so taps and the blinking caret know where to go. */
data class Caret(val cursor: Cursor, val x: Float, val top: Float, val bottom: Float)

class Picture(val width: Float, val height: Float, val draws: List<Draw>, val carets: List<Caret>) {
    fun caret(cursor: Cursor): Caret? = carets.firstOrNull { it.cursor == cursor }

    fun nearest(x: Float, y: Float): Cursor? = carets.minByOrNull {
        val dx = abs(it.x - x)
        val dy = max(0f, max(it.top - y, y - it.bottom))
        dx * dx + 4 * dy * dy
    }?.cursor
}

/** Arranges an expression like a textbook. Coordinates inside a part are relative to its baseline. */
class MathLayout(private val text: TextWidth, private val baseSize: Float) {
    private class Part(
        val width: Float,
        val ascent: Float,
        val descent: Float,
        val draws: List<Draw>,
        val carets: List<Caret>,
    )

    private class Builder {
        val draws = mutableListOf<Draw>()
        val carets = mutableListOf<Caret>()
        var ascent = 0f
        var descent = 0f
        var width = 0f

        fun put(part: Part, x: Float, y: Float = 0f) {
            part.draws.forEach { draws += move(it, x, y) }
            part.carets.forEach { carets += Caret(it.cursor, it.x + x, it.top + y, it.bottom + y) }
            ascent = max(ascent, part.ascent - y)
            descent = max(descent, part.descent + y)
            width = max(width, x + part.width)
        }

        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            draws += Draw.Line(x1, y1, x2, y2)
            ascent = max(ascent, -minOf(y1, y2))
            descent = max(descent, max(y1, y2))
            width = max(width, max(x1, x2))
        }

        fun part() = Part(width, ascent, descent, draws, carets)
    }

    private companion object {
        fun move(draw: Draw, x: Float, y: Float): Draw = when (draw) {
            is Draw.Text -> draw.copy(x = draw.x + x, baseline = draw.baseline + y)
            is Draw.Line -> Draw.Line(draw.x1 + x, draw.y1 + y, draw.x2 + x, draw.y2 + y)
            is Draw.Empty -> draw.copy(x = draw.x + x, top = draw.top + y)
        }

        val spaced = setOf("+", "−", "×", "÷", "=", "nCr", "nPr", "mod")
    }

    /** [wrapAt] breaks the outermost row onto further lines; pass infinity for a single line. */
    fun layout(nodes: List<Node>, wrapAt: Float = Float.POSITIVE_INFINITY): Picture {
        val size = baseSize
        val lines = mutableListOf<Builder>()
        var line = Builder()
        var x = 0f
        var previousAscent = size * 0.75f
        fun caret(pos: Int) {
            line.carets += Caret(Cursor(emptyList(), pos), x, -size * 0.8f, size * 0.22f)
        }
        if (nodes.isEmpty()) line.put(emptyRow(emptyList(), size, visible = false), 0f)
        nodes.forEachIndexed { index, node ->
            val part = node(node, emptyList(), index, size, previousAscent)
            val attached = node is Node.Box && node.kind == BoxKind.POWER
            if (x > 0f && x + part.width > wrapAt && !attached) {
                lines += line
                line = Builder()
                x = 0f
            }
            if (index == 0) caret(0)
            line.put(part, x)
            x += part.width
            previousAscent = part.ascent
            caret(index + 1)
        }
        lines += line

        val draws = mutableListOf<Draw>()
        val carets = mutableListOf<Caret>()
        var top = 0f
        var width = 0f
        lines.forEach {
            val ascent = max(it.ascent, size * 0.85f)
            val descent = max(it.descent, size * 0.28f)
            val baseline = top + ascent
            it.draws.forEach { d -> draws += move(d, 0f, baseline) }
            it.carets.forEach { c -> carets += Caret(c.cursor, c.x, c.top + baseline, c.bottom + baseline) }
            width = max(width, it.width)
            top = baseline + descent + size * 0.1f
        }
        return Picture(width, top, draws, carets)
    }

    private fun emptyRow(path: List<Step>, size: Float, visible: Boolean = true): Part {
        val width = if (visible) size * 0.55f else 0f
        val draws = if (visible) listOf(Draw.Empty(size * 0.05f, -size * 0.68f, size * 0.45f, size * 0.68f)) else emptyList()
        val carets = listOf(Caret(Cursor(path, 0), width / 2, -size * 0.75f, size * 0.15f))
        return Part(width, size * 0.75f, size * 0.15f, draws, carets)
    }

    private fun row(nodes: List<Node>, path: List<Step>, size: Float): Part {
        if (nodes.isEmpty()) return emptyRow(path, size)
        val out = Builder()
        var x = 0f
        var previousAscent = size * 0.75f
        fun caret(pos: Int) {
            out.carets += Caret(Cursor(path, pos), x, -size * 0.8f, size * 0.22f)
        }
        caret(0)
        nodes.forEachIndexed { index, node ->
            val part = node(node, path, index, size, previousAscent)
            out.put(part, x)
            x += part.width
            previousAscent = part.ascent
            caret(index + 1)
        }
        return out.part()
    }

    private fun word(value: String, size: Float): Part {
        val width = text.of(value, size)
        return Part(width, size * 0.75f, size * 0.22f, listOf(Draw.Text(value, 0f, 0f, size)), emptyList())
    }

    private fun node(node: Node, path: List<Step>, index: Int, size: Float, previousAscent: Float): Part {
        if (node is Node.Token) {
            val plain = word(node.show, size)
            if (node.show !in spaced) return plain
            val gap = size * 0.12f
            return Builder().apply { put(plain, gap); width += gap }.part()
        }
        val box = node as Node.Box
        val small = max(size * 0.72f, baseSize * 0.5f)
        val inner = max(size * 0.88f, baseSize * 0.55f)
        fun slot(number: Int, at: Float) = row(box.slots[number], path + Step(index, number), at)
        val axis = size * 0.3f
        val gap = size * 0.12f
        val out = Builder()

        /** Draws "(" slot ")" from [x] and returns the right edge. */
        fun bracketed(content: Part, x: Float): Float {
            val open = word("(", size)
            out.put(open, x)
            out.put(content, x + open.width)
            val close = word(")", size)
            out.put(close, x + open.width + content.width)
            return x + open.width + content.width + close.width
        }

        fun fraction(top: Part, bottom: Part, x: Float): Float {
            val width = max(top.width, bottom.width) + gap * 2
            out.put(top, x + (width - top.width) / 2, -axis - gap - top.descent)
            out.put(bottom, x + (width - bottom.width) / 2, -axis + gap + bottom.ascent)
            out.line(x + gap / 2, -axis, x + width - gap / 2, -axis)
            return x + width
        }

        fun radical(content: Part, x: Float) {
            val hook = size * 0.5f
            val top = -content.ascent - gap
            val bottom = max(content.descent, size * 0.1f)
            out.line(x, -axis, x + hook * 0.25f, -axis - gap / 2)
            out.line(x + hook * 0.25f, -axis - gap / 2, x + hook * 0.55f, bottom)
            out.line(x + hook * 0.55f, bottom, x + hook, top)
            out.line(x + hook, top, x + hook + content.width + gap, top)
            out.put(content, x + hook + gap / 2)
        }

        when (box.kind) {
            BoxKind.FRACTION -> fraction(slot(0, inner), slot(1, inner), 0f)
            BoxKind.MIXED -> {
                val whole = slot(0, size)
                out.put(whole, 0f)
                fraction(slot(1, inner), slot(2, inner), whole.width + gap)
            }
            BoxKind.SQRT -> radical(slot(0, size), 0f)
            BoxKind.ROOT -> {
                val degree = slot(0, small)
                val shift = max(0f, degree.width - size * 0.2f)
                out.put(degree, 0f, -axis - gap - degree.descent)
                radical(slot(1, size), shift)
            }
            BoxKind.POWER -> {
                val exponent = slot(0, small)
                val raise = max(size * 0.42f, previousAscent - small * 0.35f)
                out.put(exponent, size * 0.04f, -raise - max(0f, exponent.descent - small * 0.22f))
            }
            BoxKind.LOGBASE -> {
                val log = word("log", size)
                out.put(log, 0f)
                val base = slot(0, small)
                out.put(base, log.width, max(0f, base.ascent - size * 0.45f))
                bracketed(slot(1, size), log.width + base.width)
            }
            BoxKind.ABS -> {
                val content = slot(0, size)
                out.put(content, gap * 1.5f)
                val right = content.width + gap * 2.5f
                out.line(gap / 2, -content.ascent, gap / 2, content.descent)
                out.line(right, -content.ascent, right, content.descent)
                out.width = right + gap / 2
            }
            BoxKind.INTEGRAL -> {
                val lower = slot(0, small)
                val upper = slot(1, small)
                val body = slot(2, size)
                var top = -max(body.ascent + gap, size * 1.15f)
                var bottom = max(body.descent + gap, size * 0.55f)
                // Tall limits (a fraction, say) need a taller sign so they never overlap.
                val needed = upper.ascent + upper.descent + lower.ascent + lower.descent + gap
                val missing = needed - (bottom - top)
                if (missing > 0f) {
                    top -= missing * 0.7f
                    bottom += missing * 0.3f
                }
                val w = size * 0.55f
                // The integral sign: a tall S.
                out.line(w * 0.95f, top + gap, w * 0.75f, top)
                out.line(w * 0.75f, top, w * 0.55f, top + gap * 1.5f)
                out.line(w * 0.55f, top + gap * 1.5f, w * 0.45f, bottom - gap * 1.5f)
                out.line(w * 0.45f, bottom - gap * 1.5f, w * 0.25f, bottom)
                out.line(w * 0.25f, bottom, w * 0.05f, bottom - gap)
                out.put(upper, w + gap, top + upper.ascent)
                out.put(lower, w, bottom - lower.descent)
                val x = w + max(upper.width, lower.width) + gap * 2
                out.put(body, x)
                out.put(word("dx", size), x + body.width + gap)
            }
            BoxKind.DERIVATIVE -> {
                var x = fraction(word("d", inner), word("dx", inner), 0f)
                val body = slot(0, size)
                x = bracketed(body, x) + gap
                val point = slot(1, small)
                val label = word("x=", small)
                val drop = size * 0.45f
                out.line(x, -body.ascent, x, drop)
                out.put(label, x + gap, drop)
                out.put(point, x + gap + label.width, drop)
            }
            BoxKind.SUM -> {
                val lower = slot(0, small)
                val upper = slot(1, small)
                val sigma = word("Σ", size * 1.5f)
                val label = word("x=", small)
                val below = label.width + lower.width
                val column = maxOf(sigma.width, upper.width, below)
                out.put(sigma, (column - sigma.width) / 2, size * 0.15f)
                out.put(upper, (column - upper.width) / 2, -size * 1.05f - upper.descent)
                val y = size * 0.45f + lower.ascent
                out.put(label, (column - below) / 2, y)
                out.put(lower, (column - below) / 2 + label.width, y)
                bracketed(slot(2, size), column + gap)
            }
        }
        out.width += size * 0.06f
        return out.part()
    }
}
