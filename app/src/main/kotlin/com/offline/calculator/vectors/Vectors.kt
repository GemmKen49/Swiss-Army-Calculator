package com.offline.calculator.vectors

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.NumberFormat
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Vectors of any size from 2 to [MAX_DIMENSION] components, kept as plain lists of numbers. */
object Vectors {
    const val MAX_DIMENSION = 10

    private fun same(a: List<Double>, b: List<Double>) {
        if (a.size != b.size) throw CalcException("The vectors must have the same number of components")
    }

    fun add(a: List<Double>, b: List<Double>): List<Double> { same(a, b); return a.indices.map { a[it] + b[it] } }

    fun subtract(a: List<Double>, b: List<Double>): List<Double> { same(a, b); return a.indices.map { a[it] - b[it] } }

    fun scale(k: Double, a: List<Double>): List<Double> = a.map { k * it }

    fun dot(a: List<Double>, b: List<Double>): Double { same(a, b); return a.indices.sumOf { a[it] * b[it] } }

    fun magnitude(a: List<Double>): Double = sqrt(a.sumOf { it * it })

    fun unit(a: List<Double>): List<Double> {
        val m = magnitude(a)
        if (m == 0.0) throw CalcException("The zero vector has no direction")
        return a.map { it / m }
    }

    /** The angle between two vectors, in degrees from 0 to 180. */
    fun angleBetween(a: List<Double>, b: List<Double>): Double {
        val m = magnitude(a) * magnitude(b)
        if (m == 0.0) throw CalcException("The zero vector has no direction")
        return Math.toDegrees(acos((dot(a, b) / m).coerceIn(-1.0, 1.0)))
    }

    /** The cross product, which exists for three components only. */
    fun cross(a: List<Double>, b: List<Double>): List<Double> {
        if (a.size != 3 || b.size != 3) throw CalcException("The cross product needs 3 components")
        return listOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    }

    /** The one number a two-component cross product gives: its z part. */
    fun crossZ(a: List<Double>, b: List<Double>): Double {
        if (a.size != 2 || b.size != 2) throw CalcException("This needs 2 components")
        return a[0] * b[1] - a[1] * b[0]
    }

    /** How far a reaches along b (a signed length) and the vector that gives. */
    class Projection(val length: Double, val vector: List<Double>)

    fun projection(a: List<Double>, onto: List<Double>): Projection {
        val bb = dot(onto, onto)
        if (bb == 0.0) throw CalcException("Cannot project onto the zero vector")
        val ab = dot(a, onto)
        return Projection(ab / sqrt(bb), onto.map { it * ab / bb })
    }

    fun parallel(a: List<Double>, b: List<Double>): Boolean {
        same(a, b)
        val tolerance = 1e-9 * max(1.0, magnitude(a) * magnitude(b))
        for (i in a.indices) for (j in i + 1 until a.size) {
            if (abs(a[i] * b[j] - a[j] * b[i]) > tolerance) return false
        }
        return true
    }

    fun perpendicular(a: List<Double>, b: List<Double>): Boolean =
        abs(dot(a, b)) <= 1e-9 * max(1.0, magnitude(a) * magnitude(b))

    /** a · (b × c): the signed volume of the box the three vectors make. */
    fun triple(a: List<Double>, b: List<Double>, c: List<Double>): Double = dot(a, cross(b, c))

    /** a × (b × c), worked out as b(a·c) − c(a·b). */
    fun vectorTriple(a: List<Double>, b: List<Double>, c: List<Double>): List<Double> {
        if (a.size != 3 || b.size != 3 || c.size != 3) throw CalcException("This needs 3 components")
        val ac = dot(a, c)
        val ab = dot(a, b)
        return b.indices.map { b[it] * ac - c[it] * ab }
    }

    /** The angle the vector makes with each axis, in degrees. */
    fun directionAngles(a: List<Double>): List<Double> {
        val m = magnitude(a)
        if (m == 0.0) throw CalcException("The zero vector has no direction")
        return a.map { Math.toDegrees(acos((it / m).coerceIn(-1.0, 1.0))) }
    }

    fun distance(p: List<Double>, q: List<Double>): Double = magnitude(subtract(q, p))

    fun midpoint(p: List<Double>, q: List<Double>): List<Double> { same(p, q); return p.indices.map { (p[it] + q[it]) / 2 } }

    /** The point that splits P to Q in the ratio m : n. A negative ratio gives a point outside the segment. */
    fun divide(p: List<Double>, q: List<Double>, m: Double, n: Double): List<Double> {
        same(p, q)
        if (m + n == 0.0) throw CalcException("m + n cannot be 0")
        return p.indices.map { (n * p[it] + m * q[it]) / (m + n) }
    }

    /** The closest point of the line a + t·d to a point, how far away it is, and its t. */
    class LineDistance(val distance: Double, val t: Double, val foot: List<Double>)

    fun lineDistance(a: List<Double>, d: List<Double>, p: List<Double>): LineDistance {
        same(a, d); same(a, p)
        val dd = dot(d, d)
        if (dd == 0.0) throw CalcException("The direction cannot be the zero vector")
        val t = dot(subtract(p, a), d) / dd
        val foot = a.indices.map { a[it] + t * d[it] }
        return LineDistance(distance(p, foot), t, foot)
    }

    /** The point a + t·d on a line. */
    fun pointOnLine(a: List<Double>, d: List<Double>, t: Double): List<Double> { same(a, d); return a.indices.map { a[it] + t * d[it] } }

    /** Length and direction (degrees from the positive x axis, 0 up to 360) of two components. */
    class Polar(val length: Double, val degrees: Double)

    fun toPolar(x: Double, y: Double): Polar {
        val angle = Math.toDegrees(atan2(y, x))
        return Polar(sqrt(x * x + y * y), if (angle < 0) angle + 360 else angle)
    }

    fun fromPolar(length: Double, degrees: Double): Pair<Double, Double> {
        val r = Math.toRadians(degrees)
        // Tiny leftovers such as 6e-17 for cos 90° are not real.
        fun clean(v: Double) = if (abs(v) < 1e-12 * max(1.0, abs(length))) 0.0 else v
        return clean(length * cos(r)) to clean(length * sin(r))
    }

    /** A bearing is measured clockwise from north, in degrees from 0 up to 360. */
    fun bearing(degreesFromX: Double): Double = ((90 - degreesFromX) % 360 + 360) % 360

    private fun format(v: Double) = NumberFormat.format(v, 8)

    fun format(v: List<Double>): String = v.joinToString(", ", "(", ")") { format(it) }

    /** √n as a simplified surd for a whole number n, such as 2√5, or null when n is too big or not whole. */
    fun surd(n: Double): String? {
        if (n < 0 || n != Math.rint(n) || n > 1e12) return null
        var rest = n.toLong()
        if (rest == 0L) return "0"
        var outside = 1L
        var f = 2L
        while (f * f <= rest) {
            while (rest % (f * f) == 0L) { rest /= f * f; outside *= f }
            f++
        }
        return when {
            rest == 1L -> "$outside"
            outside == 1L -> "√$rest"
            else -> "$outside√$rest"
        }
    }

    /** The length of a vector as an exact surd when its components are whole numbers, then as a decimal. */
    fun lengthText(a: List<Double>): String {
        val decimal = format(magnitude(a))
        val squares = a.sumOf { it * it }
        val exact = if (a.all { it == Math.rint(it) }) surd(squares) else null
        return if (exact != null && exact != decimal) "$exact  ≈ $decimal" else decimal
    }
}
