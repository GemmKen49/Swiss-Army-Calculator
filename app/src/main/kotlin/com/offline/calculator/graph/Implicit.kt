package com.offline.calculator.graph

import kotlin.math.abs

/** A piece of an implicit curve, in graph coordinates. */
class CurvePiece(val x1: Double, val y1: Double, val x2: Double, val y2: Double)

/**
 * Values of F(x, y) on a grid over the view, for equations such as x² + y² = 10 (F = x² + y² − 10).
 * The curve is where F = 0; an inequality shades where F < 0 or F > 0.
 */
class ImplicitGrid(
    val xMin: Double,
    val xMax: Double,
    val yMin: Double,
    val yMax: Double,
    val nx: Int,
    val ny: Int,
    private val values: DoubleArray,
    /** The equation itself, used to place the curve exactly where it crosses a grid line. */
    private val source: ((Double, Double) -> Double)? = null,
) {
    private fun at(i: Int, j: Int) = values[j * (nx + 1) + i]
    private fun x(i: Int) = xMin + (xMax - xMin) * i / nx
    private fun y(j: Int) = yMin + (yMax - yMin) * j / ny

    /** The curve F = 0 as short straight pieces (marching squares). */
    fun pieces(): List<CurvePiece> {
        val out = mutableListOf<CurvePiece>()
        for (j in 0 until ny) for (i in 0 until nx) {
            val v00 = at(i, j)
            val v10 = at(i + 1, j)
            val v11 = at(i + 1, j + 1)
            val v01 = at(i, j + 1)
            if (!(v00.isFinite() && v10.isFinite() && v11.isFinite() && v01.isFinite())) continue
            val x0 = x(i)
            val x1 = x(i + 1)
            val y0 = y(j)
            val y1 = y(j + 1)
            // Where along an edge F changes sign, or null if it does not. Straight-line guessing is
            // inaccurate where F bends sharply (as at the middle of y² = x²), so the guess is refined.
            fun cross(a: Double, b: Double, ax: Double, ay: Double, bx: Double, by: Double): Double? {
                if ((a < 0) == (b < 0) || a == b) return null
                val guess = (a / (a - b)).coerceIn(0.0, 1.0)
                val f = source ?: return guess
                var lo = 0.0
                var hi = 1.0
                val negativeAtLo = a < 0
                repeat(16) {
                    val mid = (lo + hi) / 2
                    val value = f(ax + (bx - ax) * mid, ay + (by - ay) * mid)
                    if (!value.isFinite()) return guess
                    if ((value < 0) == negativeAtLo) lo = mid else hi = mid
                }
                return (lo + hi) / 2
            }
            val bottom = cross(v00, v10, x0, y0, x1, y0)?.let { doubleArrayOf(x0 + (x1 - x0) * it, y0) }
            val right = cross(v10, v11, x1, y0, x1, y1)?.let { doubleArrayOf(x1, y0 + (y1 - y0) * it) }
            val top = cross(v01, v11, x0, y1, x1, y1)?.let { doubleArrayOf(x0 + (x1 - x0) * it, y1) }
            val left = cross(v00, v01, x0, y0, x0, y1)?.let { doubleArrayOf(x0, y0 + (y1 - y0) * it) }
            fun join(a: DoubleArray?, b: DoubleArray?) {
                if (a != null && b != null) out += CurvePiece(a[0], a[1], b[0], b[1])
            }
            val found = listOfNotNull(bottom, right, top, left)
            if (found.size == 2) {
                join(found[0], found[1])
            } else if (found.size == 4) {
                val f = source
                val middle = if (f != null) f((x0 + x1) / 2, (y0 + y1) / 2) else Double.NaN
                val corners = (abs(v00) + abs(v10) + abs(v11) + abs(v01)) / 4
                if (f != null && middle.isFinite() && abs(middle) <= 0.15 * corners) {
                    // Two curves cross inside this cell, like the lines of y² = x²: meet at the crossing.
                    val (sx, sy) = crossing(f, x0, x1, y0, y1)
                    found.forEach { out += CurvePiece(it[0], it[1], sx, sy) }
                    continue
                }
                // Otherwise two corners are cut off; the middle decides which two.
                val centre = if (middle.isFinite()) middle else (v00 + v10 + v11 + v01) / 4
                if ((centre < 0) == (v00 < 0)) {
                    join(bottom, right)
                    join(top, left)
                } else {
                    join(bottom, left)
                    join(right, top)
                }
            }
        }
        return out
    }

    /** The point of a cell where |F| is smallest, found by narrowing a small search around it. */
    private fun crossing(f: (Double, Double) -> Double, xa: Double, xb: Double, ya: Double, yb: Double): Pair<Double, Double> {
        var left = xa
        var right = xb
        var bottom = ya
        var top = yb
        var bestX = (xa + xb) / 2
        var bestY = (ya + yb) / 2
        repeat(4) {
            var best = Double.MAX_VALUE
            for (i in 0..6) for (j in 0..6) {
                val x = left + (right - left) * i / 6
                val y = bottom + (top - bottom) * j / 6
                val v = abs(f(x, y))
                if (v.isFinite() && v < best) { best = v; bestX = x; bestY = y }
            }
            val w = (right - left) / 6
            val h = (top - bottom) / 6
            left = bestX - w; right = bestX + w
            bottom = bestY - h; top = bestY + h
        }
        return bestX to bestY
    }

    /** Cells (row by row, nx wide) where [relation] holds, judged at each cell's middle. */
    fun region(relation: Relation): BooleanArray = BooleanArray(nx * ny) { cell ->
        val i = cell % nx
        val j = cell / nx
        val a = at(i, j)
        val b = at(i + 1, j)
        val c = at(i + 1, j + 1)
        val d = at(i, j + 1)
        if (!(a.isFinite() && b.isFinite() && c.isFinite() && d.isFinite())) {
            false
        } else {
            val middle = (a + b + c + d) / 4
            when (relation) {
                Relation.GREATER -> middle > 0
                Relation.AT_LEAST -> middle >= 0
                Relation.LESS -> middle < 0
                Relation.AT_MOST -> middle <= 0
                Relation.EQUAL -> false
            }
        }
    }

    /** The widest gap between neighbouring grid lines, in graph units. */
    val cell get() = maxOf(abs(xMax - xMin) / nx, abs(yMax - yMin) / ny)

    companion object {
        fun sample(
            f: (Double, Double) -> Double,
            xMin: Double, xMax: Double, yMin: Double, yMax: Double,
            nx: Int, ny: Int,
        ): ImplicitGrid {
            // A hair's shift keeps grid lines off exact crossing points such as the origin of y² = x²,
            // which would otherwise draw as a small knot instead of two clean lines.
            val x0 = xMin + (xMax - xMin) * 1.3e-6
            val x1 = xMax + (xMax - xMin) * 1.3e-6
            val y0 = yMin + (yMax - yMin) * 1.7e-6
            val y1 = yMax + (yMax - yMin) * 1.7e-6
            val values = DoubleArray((nx + 1) * (ny + 1))
            for (j in 0..ny) for (i in 0..nx) {
                values[j * (nx + 1) + i] = f(x0 + (x1 - x0) * i / nx, y0 + (y1 - y0) * j / ny)
            }
            return ImplicitGrid(x0, x1, y0, y1, nx, ny, values) { x, y -> f(x, y) }
        }
    }
}

/** Where a curve F(x, y) = 0 meets the vertical line at [x], for the trace. */
object ImplicitTrace {
    fun along(f: (Double, Double) -> Double, x: Double, yMin: Double, yMax: Double, steps: Int = 600): List<Double> {
        val found = mutableListOf<Double>()
        var lastY = yMin
        var last = f(x, lastY)
        for (k in 1..steps) {
            val y = yMin + (yMax - yMin) * k / steps
            val v = f(x, y)
            if (last.isFinite() && v.isFinite() && (last < 0) != (v < 0)) {
                var lo = lastY
                var hi = y
                var flo = last
                repeat(50) {
                    val mid = (lo + hi) / 2
                    val fm = f(x, mid)
                    if ((fm < 0) == (flo < 0)) { lo = mid; flo = fm } else hi = mid
                }
                found += (lo + hi) / 2
            }
            lastY = y
            last = v
        }
        return found
    }
}
