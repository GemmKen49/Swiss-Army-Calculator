package com.offline.calculator.graph

import com.offline.calculator.calc.Notebook
import com.offline.calculator.calc.Line
import com.offline.calculator.mathedit.Editor
import com.offline.calculator.mathedit.Node
import com.offline.calculator.calc.NotebookCodec
import com.offline.calculator.engine.AngleMode
import java.math.BigDecimal
import java.math.MathContext

enum class GraphType(val label: String) { CARTESIAN("Standard  y = f(x)"), POLAR("Radial  r = f(θ)"), ARROW("Arrow diagram") }

/** One browser-style tab: its plot settings, functions and what is currently in view. */
/** How y (or r) compares with the function; anything but EQUAL shades one side. */
enum class Relation(val symbol: String) {
    EQUAL("="), GREATER(">"), LESS("<"), AT_MOST("≤"), AT_LEAST("≥");

    val above get() = this == GREATER || this == AT_LEAST
    val strict get() = this == GREATER || this == LESS

    companion object {
        fun of(tag: String) = entries.firstOrNull { it.name == tag } ?: EQUAL
    }
}

data class GraphSlider(
    val name: Char,
    val min: Double = -10.0,
    val max: Double = 10.0,
    val step: Double = 0.1,
    val value: Double = 1.0,
) {
    val valid get() = isName(name) && min.isFinite() && max.isFinite() && min < max && step > 0 &&
        (max - min) / step <= 1_000_000

    /** The nearest allowed value to [target]. */
    fun at(target: Double): GraphSlider {
        val steps = Math.rint((target.coerceIn(min, max) - min) / step)
        // Rounding removes the noise of adding many small steps.
        val exact = BigDecimal(min + steps * step).round(MathContext(12)).toDouble()
        return copy(value = exact.coerceIn(min, max))
    }

    companion object {
        /** Letters and symbols that already mean something in a function. */
        private const val TAKEN = "xyXYθeπ.+-−–*×·/÷^!%(),=<>≤≥√°«»"

        fun isName(c: Char) = !c.isDigit() && !c.isWhitespace() && !c.isISOControl() && !c.isSurrogate() && c !in TAKEN
    }
}

enum class TableKind(val label: String) {
    ALL_FUNCTIONS("All functions together"),
    POINTS("Points"),
    CHANGES("Changes between steps"),
    CHECK("Inequality check"),
}

data class GraphTab(
    val id: Int,
    val name: String,
    val type: GraphType = GraphType.CARTESIAN,
    /** The range chosen in the settings; "Reset" returns here. */
    val bounds: Viewport = Viewport(),
    /** Grid spacing; null means automatic. */
    val xStep: Double? = null,
    val yStep: Double? = null,
    /** Range of θ for radial plots, in radians. */
    val thetaFrom: Double = 0.0,
    val thetaTo: Double = 2 * Math.PI,
    val view: Viewport = bounds,
    /** Each line is one function. */
    val functions: Notebook = Notebook(),
    /** Unit used by trig functions, and by θ in radial plots. New tabs start in the angle unit chosen in Settings. */
    val angle: AngleMode = AngleMode.DEG,
    /** Screen length of an x unit divided by that of a y unit; 1 is even, null stretches to fill. */
    val ratio: Double? = 1.0,
    /** Sliders the user added; each gives a letter or symbol an adjustable value. */
    val sliders: List<GraphSlider> = emptyList(),
    val points: List<GraphPoint> = emptyList(),
    val transforms: List<Transform> = emptyList(),
    /** Tables added below the basic one. */
    val tables: List<TableKind> = emptyList(),
    /** Taps on the plot land on multiples of this; null follows the finger. */
    val traceStep: Double? = null,
    val lockX: Boolean = false,
    val lockY: Boolean = false,
    val lockZoom: Boolean = false,
    /** False until the settings page of a new tab has been confirmed. */
    val configured: Boolean = false,
)

/**
 * The area actually drawn: at least the whole of [view], widened in one direction so that
 * x and y units keep the chosen [ratio] on a screen of this size.
 */
fun visibleArea(view: Viewport, ratio: Double?, width: Double, height: Double): Viewport {
    if (ratio == null || width <= 0 || height <= 0) return view
    val perY = minOf(width / view.width / ratio, height / view.height)
    val halfWidth = width / (perY * ratio) / 2
    val halfHeight = height / perY / 2
    val x = (view.xMin + view.xMax) / 2
    val y = (view.yMin + view.yMax) / 2
    return Viewport(x - halfWidth, x + halfWidth, y - halfHeight, y + halfHeight)
}

/** "Graph 1", "Graph 2" … whichever is the first not used by a tab. */
private fun freeName(tabs: List<GraphTab>): String {
    val used = tabs.map { it.name }.toSet()
    return generateSequence(1) { it + 1 }.map { "Graph $it" }.first { it !in used }
}

data class GraphBook(val tabs: List<GraphTab> = listOf(GraphTab(1, "Graph 1")), val active: Int = 0) {
    val tab get() = tabs[active.coerceIn(0, tabs.lastIndex)]

    fun add(angle: AngleMode = AngleMode.DEG): GraphBook {
        val id = (tabs.maxOfOrNull { it.id } ?: 0) + 1
        return GraphBook(tabs + GraphTab(id, freeName(tabs), angle = angle), tabs.size)
    }

    /** Closing the last tab leaves a new, empty one. */
    fun close(id: Int, angle: AngleMode = AngleMode.DEG): GraphBook {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return this
        val rest = tabs.filterNot { it.id == id }
        if (rest.isEmpty()) return GraphBook(listOf(GraphTab(id + 1, freeName(rest), angle = angle)))
        val next = if (index < active) active - 1 else active
        return GraphBook(rest, next.coerceIn(0, rest.lastIndex))
    }

    fun update(id: Int, change: (GraphTab) -> GraphTab) =
        copy(tabs = tabs.map { if (it.id == id) change(it) else it })
}

/** Names longer than [max] characters lose their middle: "Temperature" becomes "Tempe…ture". */
fun middleTruncate(text: String, max: Int = 10): String {
    if (text.length <= max) return text
    val keep = max - 1
    val head = (keep + 1) / 2
    return text.take(head) + "…" + text.takeLast(keep - head)
}

object GraphCodec {
    private const val TAB = '\u0011'
    private const val FIELD = '\u0012'
    private const val STRETCH = "stretch"
    private const val SLIDER = '\u0013'
    private const val PART = '\u0014'

    fun encode(book: GraphBook): String = listOf(book.active.toString())
        .plus(book.tabs.map { t ->
            listOf(
                t.id, t.name.filter { it >= ' ' }, t.type.name,
                t.bounds.xMin, t.bounds.xMax, t.bounds.yMin, t.bounds.yMax,
                t.view.xMin, t.view.xMax, t.view.yMin, t.view.yMax,
                t.xStep ?: "", t.yStep ?: "", t.thetaFrom, t.thetaTo, t.configured,
                NotebookCodec.encode(t.functions), t.angle.name, t.ratio ?: STRETCH,
                t.sliders.joinToString("$SLIDER") {
                    listOf(it.name, it.min, it.max, it.step, it.value).joinToString("$PART")
                },
                t.points.joinToString("$SLIDER") { "${it.x}$PART${it.y}$PART${it.label}" },
                t.transforms.joinToString("$SLIDER") {
                    listOf(it.target, it.kind.name, it.a, it.b, it.c).joinToString("$PART")
                },
                t.tables.joinToString("$SLIDER") { it.name },
                t.traceStep ?: "",
                listOf(t.lockX, t.lockY, t.lockZoom).joinToString("") { if (it) "1" else "0" },
            ).joinToString("$FIELD")
        })
        .joinToString("$TAB")

    /** Returns null if there is nothing usable, so the caller can start fresh. */
    fun decode(text: String): GraphBook? {
        val parts = text.split(TAB)
        val tabs = parts.drop(1).mapNotNull { row ->
            val f = row.split(FIELD)
            // Older versions saved 17, 19 or 20 fields; points, tables and locks make 25.
            if (f.size !in listOf(17, 19, 20, 25)) return@mapNotNull null
            fun number(i: Int) = f[i].toDoubleOrNull()?.takeIf { it.isFinite() }
            fun range(i: Int): Viewport? {
                val v = Viewport(number(i) ?: return null, number(i + 1) ?: return null,
                    number(i + 2) ?: return null, number(i + 3) ?: return null)
                return v.takeIf { it.width > 0 && it.height > 0 }
            }
            val bounds = range(3) ?: Viewport()
            GraphTab(
                id = f[0].toIntOrNull() ?: return@mapNotNull null,
                name = f[1],
                type = GraphType.entries.firstOrNull { it.name == f[2] } ?: GraphType.CARTESIAN,
                bounds = bounds,
                view = range(7) ?: bounds,
                xStep = number(11),
                yStep = number(12),
                thetaFrom = number(13) ?: 0.0,
                thetaTo = number(14) ?: (2 * Math.PI),
                configured = f[15] == "true",
                functions = withoutLegacyRelations(NotebookCodec.decode(f[16])),
                sliders = f.getOrNull(19).orEmpty().split(SLIDER).mapNotNull { text ->
                    val part = text.split(PART)
                    if (part.size != 5) return@mapNotNull null
                    val name = part[0].singleOrNull() ?: return@mapNotNull null
                    val numbers = part.drop(1).map { it.toDoubleOrNull() ?: return@mapNotNull null }
                    GraphSlider(name, numbers[0], numbers[1], numbers[2], numbers[3])
                },
                points = f.getOrNull(20).orEmpty().split(SLIDER).mapNotNull { text ->
                    val part = text.split(PART)
                    if (part.size != 2 && part.size != 3) return@mapNotNull null
                    GraphPoint(
                        part[0].toDoubleOrNull() ?: return@mapNotNull null,
                        part[1].toDoubleOrNull() ?: return@mapNotNull null,
                        part.getOrElse(2) { "" },
                    )
                },
                transforms = f.getOrNull(21).orEmpty().split(SLIDER).mapNotNull { text ->
                    val part = text.split(PART)
                    if (part.size != 5) return@mapNotNull null
                    Transform(
                        part[0].toIntOrNull() ?: return@mapNotNull null,
                        TransformKind.entries.firstOrNull { it.name == part[1] } ?: return@mapNotNull null,
                        part[2].toDoubleOrNull() ?: return@mapNotNull null,
                        part[3].toDoubleOrNull() ?: return@mapNotNull null,
                        part[4].toDoubleOrNull() ?: return@mapNotNull null,
                    )
                },
                tables = f.getOrNull(22).orEmpty().split(SLIDER).mapNotNull { name ->
                    TableKind.entries.firstOrNull { it.name == name }
                },
                traceStep = f.getOrNull(23)?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() },
                lockX = f.getOrNull(24)?.getOrNull(0) == '1',
                lockY = f.getOrNull(24)?.getOrNull(1) == '1',
                lockZoom = f.getOrNull(24)?.getOrNull(2) == '1',
                angle = AngleMode.entries.firstOrNull { it.name == f.getOrNull(17) } ?: AngleMode.RAD,
                ratio = if (f.getOrNull(18) == STRETCH) null else f.getOrNull(18)?.toDoubleOrNull()?.takeIf { it > 0 } ?: 1.0,
            )
        }
        if (tabs.isEmpty()) return null
        return GraphBook(tabs, (parts[0].toIntOrNull() ?: 0).coerceIn(0, tabs.lastIndex))
    }
}

/** Functions saved with a relation of their own get its symbol in front of the text instead. */
internal fun withoutLegacyRelations(book: Notebook) = book.copy(
    lines = book.lines.map { line ->
        val style = LineStyle.of(line.tag)
        if (style.legacy == Relation.EQUAL) {
            line
        } else {
            val nodes = if (line.editor.isEmpty) emptyList() else listOf<Node>(Node.Token(style.legacy.symbol)) + line.editor.nodes
            Line(Editor(nodes).toEnd(), line.answer, line.error, style.copy(legacy = Relation.EQUAL).encode())
        }
    },
)
