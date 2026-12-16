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
            // Where along an edge F changes sign, or null if it does not.
            fun cross(a: Double, b: Double): Double? =
                if ((a < 0) == (b < 0) || a == b) null else (a / (a - b)).coerceIn(0.0, 1.0)
            val bottom = cross(v00, v10)?.let { doubleArrayOf(x0 + (x1 - x0) * it, y0) }
            val right = cross(v10, v11)?.let { doubleArrayOf(x1, y0 + (y1 - y0) * it) }
            val top = cross(v01, v11)?.let { doubleArrayOf(x0 + (x1 - x0) * it, y1) }
            val left = cross(v00, v01)?.let { doubleArrayOf(x0, y0 + (y1 - y0) * it) }
            fun join(a: DoubleArray?, b: DoubleArray?) {
                if (a != null && b != null) out += CurvePiece(a[0], a[1], b[0], b[1])
            }
            val found = listOfNotNull(bottom, right, top, left)
            if (found.size == 2) {
                join(found[0], found[1])
            } else if (found.size == 4) {
                // Two corners are cut off; the middle decides which two.
                val centre = (v00 + v10 + v11 + v01) / 4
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
            val values = DoubleArray((nx + 1) * (ny + 1))
            for (j in 0..ny) for (i in 0..nx) {
                values[j * (nx + 1) + i] = f(xMin + (xMax - xMin) * i / nx, yMin + (yMax - yMin) * j / ny)
            }
            return ImplicitGrid(xMin, xMax, yMin, yMax, nx, ny, values)
        }
    }
}
