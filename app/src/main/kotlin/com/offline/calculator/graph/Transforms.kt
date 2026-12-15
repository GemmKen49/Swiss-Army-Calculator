package com.offline.calculator.graph

import com.offline.calculator.calc.Line
import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** A point the user typed in. An empty [label] means it is named A, B, C … by its place in the list. */
data class GraphPoint(val x: Double, val y: Double, val label: String = "")

/** The names shown for [points]: their own labels, and for the rest the first letters nobody uses. */
fun pointNames(points: List<GraphPoint>): List<String> {
    val taken = points.map { it.label }.filter { it.isNotEmpty() }.toSet()
    var next = 0
    fun automatic(): String {
        while (true) {
            val name = if (next < 26) "${'A' + next}" else "P${next + 1}"
            next++
            if (name !in taken) return name
        }
    }
    return points.map { it.label.ifEmpty { automatic() } }
}

/** The last character typed, as a whole character even when it takes two code units. */
fun lastCharacter(text: String): String =
    if (text.isEmpty()) "" else text.substring(text.offsetByCodePoints(text.length, -1))

enum class TransformKind(val label: String, val fields: List<String>) {
    MOVE_BY("Move by", listOf("Right by", "Up by")),
    MOVE_TO("Move to", listOf("x", "y")),
    SIZE("Resize", listOf("Times as big", "Centre x", "Centre y")),
    ROTATE("Rotate", listOf("Angle (anticlockwise)", "Centre x", "Centre y")),
    FLIP_X("Flip over x-axis", emptyList()),
    FLIP_Y("Flip over y-axis", emptyList()),
    FLIP_DIAGONAL("Flip over y = x", emptyList()),
}

/**
 * What a transformation acts on: a function's position in the list (0 or more), all the points
 * ([TRANSFORM_POINTS]), or one point (see [pointTarget]).
 */
const val TRANSFORM_POINTS = -1

/** The target that means only the point at [index]. */
fun pointTarget(index: Int) = -2 - index

/** The index of the single point a target means, or null if it does not mean one. */
fun pointOfTarget(target: Int): Int? = if (target <= -2) -2 - target else null

/** True when two points are in the same place, ignoring labels and signed zeros. */
fun GraphPoint.sameSpot(other: GraphPoint) = abs(x - other.x) < 1e-12 && abs(y - other.y) < 1e-12

/** [a], [b] and [c] are the kind's fields in order; angles are stored in radians. */
data class Transform(
    val target: Int,
    val kind: TransformKind,
    val a: Double = 0.0,
    val b: Double = 0.0,
    val c: Double = 0.0,
)

object Transforms {
    /**
     * Applies [steps] in order. [anchor] is the spot "Move to" places at the new position:
     * the middle of the points, or the origin of a function.
     */
    fun mapper(steps: List<Transform>, anchor: GraphPoint): (GraphPoint) -> GraphPoint {
        var current = anchor
        val moves = steps.map { step ->
            val from = current
            val move: (GraphPoint) -> GraphPoint = { p -> one(step, p, from) }
            current = move(current)
            move
        }
        return { point -> moves.fold(point) { p, move -> move(p) } }
    }

    private fun one(step: Transform, p: GraphPoint, anchor: GraphPoint): GraphPoint = when (step.kind) {
        TransformKind.MOVE_BY -> GraphPoint(p.x + step.a, p.y + step.b)
        TransformKind.MOVE_TO -> GraphPoint(p.x + step.a - anchor.x, p.y + step.b - anchor.y)
        TransformKind.SIZE -> GraphPoint(step.b + (p.x - step.b) * step.a, step.c + (p.y - step.c) * step.a)
        TransformKind.ROTATE -> {
            val dx = p.x - step.b
            val dy = p.y - step.c
            GraphPoint(step.b + dx * cos(step.a) - dy * sin(step.a), step.c + dx * sin(step.a) + dy * cos(step.a))
        }
        TransformKind.FLIP_X -> GraphPoint(p.x, -p.y)
        TransformKind.FLIP_Y -> GraphPoint(-p.x, p.y)
        TransformKind.FLIP_DIAGONAL -> GraphPoint(p.y, p.x)
    }

    fun middle(points: List<GraphPoint>) =
        if (points.isEmpty()) GraphPoint(0.0, 0.0)
        else GraphPoint(points.sumOf { it.x } / points.size, points.sumOf { it.y } / points.size)

    /**
     * The points after every transformation that acts on points, in the order they were added; empty
     * when there are none. A step for one point moves that point, "Move to" putting it at the spot;
     * a step for all of them moves the middle of the points there.
     */
    fun points(points: List<GraphPoint>, transforms: List<Transform>): List<GraphPoint> {
        val steps = transforms.filter { it.target == TRANSFORM_POINTS || it.target <= -2 }
        if (steps.isEmpty()) return emptyList()
        var current = points
        for (step in steps) {
            val only = pointOfTarget(step.target)
            if (only != null && only !in current.indices) continue
            val move = mapper(listOf(step), if (only == null) middle(current) else current[only])
            current = current.mapIndexed { i, p -> if (only == null || only == i) move(p) else p }
        }
        return current
    }

    /**
     * The box of the untransformed plane that [move] carries onto [area], so a moved curve is
     * sampled wherever it can show up. Gives [area] itself when the move cannot be undone.
     */
    fun preimage(move: (GraphPoint) -> GraphPoint, area: Viewport): Viewport {
        // The moves are all straight-line ones, so three points describe them completely.
        val origin = move(GraphPoint(0.0, 0.0))
        val right = move(GraphPoint(1.0, 0.0))
        val up = move(GraphPoint(0.0, 1.0))
        val a = right.x - origin.x
        val b = up.x - origin.x
        val c = right.y - origin.y
        val d = up.y - origin.y
        val determinant = a * d - b * c
        if (!determinant.isFinite() || abs(determinant) < 1e-12) return area
        val corners = listOf(area.xMin, area.xMax).flatMap { x ->
            listOf(area.yMin, area.yMax).map { y ->
                val dx = x - origin.x
                val dy = y - origin.y
                GraphPoint((d * dx - b * dy) / determinant, (a * dy - c * dx) / determinant)
            }
        }
        return Viewport(corners.minOf { it.x }, corners.maxOf { it.x }, corners.minOf { it.y }, corners.maxOf { it.y })
    }

    /**
     * Keeps transformations attached to their functions when lines are added or removed,
     * whether by the ✕ button, DEL, CLR or undo. Untouched lines are the same objects.
     */
    fun follow(transforms: List<Transform>, before: List<Line>, after: List<Line>): List<Transform> =
        transforms.mapNotNull { transform ->
            val old = before.getOrNull(transform.target) ?: return@mapNotNull transform
            val moved = after.indexOfFirst { it === old }
            when {
                moved >= 0 -> transform.copy(target = moved)
                // Edited where it stands; an emptied line counts as removed.
                after.size == before.size && !after[transform.target].editor.isEmpty -> transform
                else -> null
            }
        }

    /** Keeps transformations on single points attached to the same points after the one at [index] is removed. */
    fun afterRemovingPoint(transforms: List<Transform>, index: Int): List<Transform> = transforms.mapNotNull { t ->
        val point = pointOfTarget(t.target) ?: return@mapNotNull t
        when {
            point == index -> null
            point > index -> t.copy(target = pointTarget(point - 1))
            else -> t
        }
    }
}

/** The multiple of [step] nearest to [value]; tapping the plot lands only on these. */
fun snap(value: Double, step: Double?): Double {
    if (step == null || step <= 0 || !value.isFinite()) return value
    val times = Math.rint(value / step)
    // Rounding removes noise such as 0.30000000000000004.
    return BigDecimal(times * step).round(MathContext(12)).toDouble() + 0.0
}
