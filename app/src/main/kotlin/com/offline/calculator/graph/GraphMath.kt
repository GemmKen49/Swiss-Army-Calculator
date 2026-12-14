package com.offline.calculator.graph

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.max
import kotlin.math.min

/** The visible part of the plane. */
data class Viewport(
    val xMin: Double = -10.0,
    val xMax: Double = 10.0,
    val yMin: Double = -10.0,
    val yMax: Double = 10.0,
) {
    val width get() = xMax - xMin
    val height get() = yMax - yMin

    /** [dx] and [dy] are fractions of the visible size. */
    fun pan(dx: Double, dy: Double) = Viewport(
        xMin + dx * width, xMax + dx * width, yMin + dy * height, yMax + dy * height,
    )

    /** Zooms around a focus point. A factor above 1 zooms in. */
    fun zoom(factor: Double, focusX: Double, focusY: Double): Viewport {
        if (!factor.isFinite() || factor <= 0) return this
        val next = Viewport(
            focusX - (focusX - xMin) / factor, focusX + (xMax - focusX) / factor,
            focusY - (focusY - yMin) / factor, focusY + (yMax - focusY) / factor,
        )
        val usable = next.width in 1e-6..1e7 && next.height in 1e-6..1e7
        return if (usable) next else this
    }
}

data class Point(val x: Double, val y: Double)

object GraphMath {
    private const val SAMPLES = 800

    /** Samples f into continuous polylines, breaking at gaps and vertical asymptotes. */
    fun segments(view: Viewport, samples: Int = SAMPLES, f: (Double) -> Double): List<List<Point>> {
        val result = mutableListOf<List<Point>>()
        var current = mutableListOf<Point>()
        fun flush() {
            if (current.size > 1) result += current
            current = mutableListOf()
        }
        for (i in 0..samples) {
            val x = view.xMin + view.width * i / samples
            val y = f(x)
            if (!y.isFinite()) {
                flush()
                continue
            }
            val previous = current.lastOrNull()
            if (previous != null && abs(y - previous.y) > view.height && isJump(previous, Point(x, y), f)) flush()
            current += Point(x, y)
        }
        flush()
        return result
    }

    /** Samples r = f(θ) into continuous polylines of (x, y) points. */
    fun polar(from: Double, to: Double, samples: Int = 1200, f: (Double) -> Double): List<List<Point>> {
        val result = mutableListOf<List<Point>>()
        var current = mutableListOf<Point>()
        var previous = Double.NaN
        fun flush() {
            if (current.size > 1) result += current
            current = mutableListOf()
        }
        for (i in 0..samples) {
            val angle = from + (to - from) * i / samples
            val r = f(angle)
            if (!r.isFinite()) {
                flush()
                previous = Double.NaN
                continue
            }
            // A sudden huge change in radius is an asymptote, not a line to draw.
            if (abs(r - previous) > 10 * (1 + min(abs(r), abs(previous)))) flush()
            current += Point(r * cos(angle), r * sin(angle))
            previous = r
        }
        flush()
        return result
    }

    /** True when the gap between two samples does not close as we look closer. */
    private fun isJump(a: Point, b: Point, f: (Double) -> Double): Boolean {
        var left = a
        var right = b
        val start = abs(b.y - a.y)
        repeat(30) {
            val x = (left.x + right.x) / 2
            val y = f(x)
            if (!y.isFinite()) return true
            if (abs(y - left.y) > abs(right.y - y)) right = Point(x, y) else left = Point(x, y)
        }
        return abs(right.y - left.y) > start / 2
    }

    /** Points where f crosses or touches zero inside [xMin, xMax]. */
    fun roots(xMin: Double, xMax: Double, samples: Int = SAMPLES, limit: Int = 40, f: (Double) -> Double): List<Double> {
        val step = (xMax - xMin) / samples
        val xs = DoubleArray(samples + 1) { xMin + step * it }
        val ys = DoubleArray(samples + 1) { f(xs[it]) }
        val found = mutableListOf<Double>()
        fun add(x: Double) {
            if (found.none { abs(it - x) < step }) found += if (abs(x) < step * 1e-6) 0.0 else x
        }
        // A function that is zero almost everywhere has no meaningful individual roots.
        if (ys.count { it == 0.0 } > samples / 20) return emptyList()
        for (i in 0..samples) {
            if (found.size >= limit) break
            val y = ys[i]
            if (!y.isFinite()) continue
            if (y == 0.0) {
                add(xs[i])
                continue
            }
            if (i == samples || !ys[i + 1].isFinite()) continue
            if (y * ys[i + 1] < 0) {
                val x = bisect(xs[i], xs[i + 1], f)
                // A sign change across an asymptote is not a root.
                if (abs(f(x)) <= max(1e-7, min(abs(y), abs(ys[i + 1])) * 1e-3)) add(x)
            } else if (i > 0 && ys[i - 1].isFinite() && ys[i - 1] * y > 0 &&
                abs(y) < abs(ys[i - 1]) && abs(y) <= abs(ys[i + 1])
            ) {
                val x = minimiseAbs(xs[i - 1], xs[i + 1], f)
                if (abs(f(x)) < 1e-9) add(x)
            }
        }
        return found.sorted()
    }

    /** Turning points: (x, value) of local minima when [maximum] is false, else maxima. */
    fun extrema(xMin: Double, xMax: Double, maximum: Boolean, samples: Int = SAMPLES, f: (Double) -> Double): List<Point> {
        val step = (xMax - xMin) / samples
        val sign = if (maximum) -1.0 else 1.0
        val found = mutableListOf<Point>()
        var before = sign * f(xMin)
        var here = sign * f(xMin + step)
        for (i in 1 until samples) {
            val next = sign * f(xMin + step * (i + 1))
            if (before.isFinite() && here.isFinite() && next.isFinite() && here <= before && here <= next &&
                (here < before || here < next)
            ) {
                var low = xMin + step * (i - 1)
                var high = xMin + step * (i + 1)
                repeat(100) {
                    val m1 = low + (high - low) / 3
                    val m2 = high - (high - low) / 3
                    if (sign * f(m1) < sign * f(m2)) high = m2 else low = m1
                }
                var x = (low + high) / 2
                if (abs(x) < step * 1e-4) x = 0.0
                val value = f(x)
                // A pole also turns around between samples; there the value runs away instead.
                if (value.isFinite() && abs(sign * value - here) <= 1 + abs(here) && found.none { abs(it.x - x) < step * 2 }) {
                    found += Point(x, value)
                }
                if (found.size >= 40) break
            }
            before = here
            here = next
        }
        return found
    }

    fun intersections(xMin: Double, xMax: Double, f: (Double) -> Double, g: (Double) -> Double): List<Point> =
        roots(xMin, xMax) { f(it) - g(it) }.map { Point(it, f(it)) }.filter { it.y.isFinite() }

    private fun bisect(a: Double, b: Double, f: (Double) -> Double): Double {
        var low = a
        var high = b
        val lowSign = f(a) > 0
        repeat(80) {
            val mid = (low + high) / 2
            val y = f(mid)
            if (y == 0.0) return mid
            if ((y > 0) == lowSign) low = mid else high = mid
        }
        return (low + high) / 2
    }

    /** Ternary search for the smallest |f|, used to find roots that only touch the axis. */
    private fun minimiseAbs(a: Double, b: Double, f: (Double) -> Double): Double {
        var low = a
        var high = b
        repeat(100) {
            val m1 = low + (high - low) / 3
            val m2 = high - (high - low) / 3
            if (abs(f(m1)) < abs(f(m2))) high = m2 else low = m1
        }
        return (low + high) / 2
    }
}
