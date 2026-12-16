package com.offline.calculator.venn

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * The sets of a Venn diagram, each with a name and a list of distinct elements in the order typed.
 * [outsideTyped] are elements that belong to none of the sets; any that are also in a set are dropped.
 */
class VennSets(val names: List<String>, val elements: List<List<String>>, outsideTyped: List<String> = emptyList()) {
    val count get() = names.size

    /** The elements typed as belonging to no set. */
    val outside: List<String> = outsideTyped.filter { it !in elements.flatten().toSet() }

    /** The elements found in exactly the sets of [mask] (bit 0 is the first set, bit 1 the second …) and in no other. */
    fun region(mask: Int): List<String> {
        if (mask == 0) return outside
        val all = elements.flatten().distinct()
        return all.filter { element -> mask == elements.indices.sumOf { i -> if (element in elements[i]) 1 shl i else 0 } }
    }

    /** Words for a region: "A only", "A and B only", "A, B and C only". */
    fun describe(mask: Int): String {
        val members = names.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
        return when (members.size) {
            0 -> "Outside all the sets"
            1 -> "${members[0]} only"
            else -> members.dropLast(1).joinToString(", ") + " and ${members.last()} only"
        }
    }

    private fun set(i: Int) = elements[i].toSet()

    private fun all() = elements.flatten().distinct()

    /** Union, intersection and the differences between each pair, each with the elements that result. */
    fun results(): List<Pair<String, List<String>>> {
        val out = mutableListOf<Pair<String, List<String>>>()
        out += names.joinToString(" ∪ ") to all()
        out += names.joinToString(" ∩ ") to all().filter { e -> elements.all { e in it } }
        for (i in 0 until count) for (j in i + 1 until count) {
            val a = names[i]
            val b = names[j]
            out += "$a ∩ $b" to elements[i].filter { it in set(j) }
            out += "$a ∪ $b" to (elements[i] + elements[j]).distinct()
            out += "$a − $b" to elements[i].filter { it !in set(j) }
            out += "$b − $a" to elements[j].filter { it !in set(i) }
            out += "$a △ $b" to (elements[i].filter { it !in set(j) } + elements[j].filter { it !in set(i) })
        }
        if (outside.isNotEmpty()) out += "Outside all sets" to outside
        return out
    }

    companion object {
        const val MAX_SETS = 4
        const val MAX_ELEMENTS = 500

        /**
         * Elements typed as "1, 2, 3", "{a, b}", or one per line. Numbers are compared by value, so
         * 1 and 1.0 are the same element. Spaces separate elements only when there is no comma.
         */
        fun parse(text: String): List<String> {
            val cleaned = text.replace("{", " ").replace("}", " ")
            var parts = cleaned.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            val separated = cleaned.any { it == ',' || it == ';' || it == '\n' }
            if (!separated && parts.size == 1 && parts[0].any { it.isWhitespace() }) parts = parts[0].split(Regex("\\s+"))
            return parts.map(::canonical).distinct().take(MAX_ELEMENTS)
        }

        private fun canonical(text: String): String {
            val number = text.toDoubleOrNull() ?: return text
            return if (number.isFinite() && number == Math.rint(number) && kotlin.math.abs(number) < 1e15) number.toLong().toString() else text
        }
    }
}

/** An outline of the diagram in a unit square: a circle (a == b) or a tilted ellipse. */
class VennShape(val x: Double, val y: Double, val a: Double, val b: Double, val degrees: Double = 0.0) {
    private val sin = sin(Math.toRadians(degrees))
    private val cos = cos(Math.toRadians(degrees))

    fun contains(px: Double, py: Double): Boolean {
        val dx = px - x
        val dy = py - y
        val u = dx * cos + dy * sin
        val v = -dx * sin + dy * cos
        return (u / a) * (u / a) + (v / b) * (v / b) <= 1.0
    }

    /** A point on the outline at angle [t] (radians). */
    fun at(t: Double): Pair<Double, Double> {
        val u = a * cos(t)
        val v = b * sin(t)
        return (x + u * cos - v * sin) to (y + u * sin + v * cos)
    }
}

/** Where the outlines sit, and where each region's label goes. */
object VennLayout {
    /** Two and three circles, or four tilted ellipses, so that every combination has a region. */
    fun shapes(count: Int): List<VennShape> = when (count) {
        2 -> listOf(VennShape(0.36, 0.5, 0.27, 0.27), VennShape(0.64, 0.5, 0.27, 0.27))
        3 -> listOf(
            VennShape(0.38, 0.40, 0.27, 0.27), VennShape(0.62, 0.40, 0.27, 0.27), VennShape(0.50, 0.62, 0.27, 0.27),
        )
        else -> listOf(
            VennShape(0.35, 0.47, 0.35, 0.20, -45.0), VennShape(0.50, 0.57, 0.35, 0.20, -45.0),
            VennShape(0.50, 0.57, 0.35, 0.20, -135.0), VennShape(0.65, 0.47, 0.35, 0.20, -135.0),
        )
    }

    /** The sets a point is inside, as a mask (bit 0 is the first shape). */
    fun maskAt(shapes: List<VennShape>, x: Double, y: Double) =
        shapes.indices.sumOf { if (shapes[it].contains(x, y)) 1 shl it else 0 }

    class Anchor(val x: Double, val y: Double, /** Roughly how far the region reaches around it. */ val room: Double)

    /** A label position for each region that exists: the spot deepest inside it. */
    fun anchors(shapes: List<VennShape>): Map<Int, Anchor> {
        val n = 160
        val masks = IntArray(n * n) { maskAt(shapes, ((it % n) + 0.5) / n, ((it / n) + 0.5) / n) }
        // Distance (in cells) from each cell to the nearest cell of another region: two sweeps.
        val far = 1e9
        val d = DoubleArray(n * n) { far }
        fun relax(i: Int, j: Int, ni: Int, nj: Int, step: Double) {
            if (ni !in 0 until n || nj !in 0 until n) {
                d[j * n + i] = min(d[j * n + i], 1.0)
                return
            }
            d[j * n + i] = if (masks[nj * n + ni] != masks[j * n + i]) min(d[j * n + i], step)
            else min(d[j * n + i], d[nj * n + ni] + step)
        }
        for (j in 0 until n) for (i in 0 until n) {
            relax(i, j, i - 1, j, 1.0); relax(i, j, i, j - 1, 1.0); relax(i, j, i - 1, j - 1, 1.4); relax(i, j, i + 1, j - 1, 1.4)
        }
        for (j in n - 1 downTo 0) for (i in n - 1 downTo 0) {
            relax(i, j, i + 1, j, 1.0); relax(i, j, i, j + 1, 1.0); relax(i, j, i + 1, j + 1, 1.4); relax(i, j, i - 1, j + 1, 1.4)
        }
        val best = HashMap<Int, Int>()
        for (cell in masks.indices) {
            val mask = masks[cell]
            if (mask == 0) continue
            val current = best[mask]
            if (current == null || d[cell] > d[current]) best[mask] = cell
        }
        return best.mapValues { (_, cell) ->
            Anchor(((cell % n) + 0.5) / n, ((cell / n) + 0.5) / n, max(d[cell], 1.0) / n)
        }
    }

    /** The outline point farthest from the middle, for putting the set's name beside it. */
    fun nameSpot(shape: VennShape): Pair<Double, Double> =
        (0 until 72).map { shape.at(2 * PI * it / 72) }.maxBy { (px, py) -> (px - 0.5) * (px - 0.5) + (py - 0.5) * (py - 0.5) }
}

/** Fits a region's elements into a few lines of at most [width] characters. */
object VennText {
    fun pack(elements: List<String>, width: Int, lines: Int): List<String> {
        if (elements.isEmpty() || width < 3 || lines < 1) return emptyList()
        val rows = mutableListOf<String>()
        var row = ""
        for (element in elements) {
            val joined = if (row.isEmpty()) element else "$row, $element"
            if (joined.length <= width || row.isEmpty()) {
                row = joined
            } else {
                rows += "$row,"
                row = element
            }
        }
        rows += row
        val shown = if (rows.size <= lines) rows else rows.take(lines).toMutableList().also {
            it[it.lastIndex] = it.last().trimEnd(',') + " …"
        }
        return shown.map { if (it.length > width) it.take(width - 1) + "…" else it }
    }
}
