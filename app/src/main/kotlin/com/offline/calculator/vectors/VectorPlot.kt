package com.offline.calculator.vectors

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** Where vectors land on the screen: for the flat plot and for the 3D view you can turn around. */
object VectorPlot {
    /** A point as seen on screen: how far right, how far up, and how far toward the viewer. */
    data class Seen(val right: Double, val up: Double, val toward: Double)

    /** The first [dims] components of [v], with 0 for any that are missing. */
    fun firstComponents(v: List<Double>, dims: Int): List<Double> = List(dims) { v.getOrElse(it) { 0.0 } }

    /**
     * (x, y, z) turned by [yaw] about the vertical z axis and then tipped by [pitch] (0 looks from the side,
     * π/2 looks straight down). The z axis points up on screen and x points right when yaw is 0.
     */
    fun rotate(x: Double, y: Double, z: Double, yaw: Double, pitch: Double): Seen {
        val x1 = x * cos(yaw) - y * sin(yaw)
        val y1 = x * sin(yaw) + y * cos(yaw)
        return Seen(
            right = x1,
            up = z * cos(pitch) + y1 * sin(pitch),
            toward = -y1 * cos(pitch) + z * sin(pitch),
        )
    }

    /** The next number of the form 1, 2 or 5 times a power of ten that is at least [x]. */
    fun niceNumber(x: Double): Double {
        if (x <= 0 || !x.isFinite()) return 1.0
        val power = floor(log10(x))
        val unit = 10.0.pow(power)
        val m = x / unit
        val nice = when {
            m <= 1.0 + 1e-9 -> 1.0
            m <= 2.0 + 1e-9 -> 2.0
            m <= 5.0 + 1e-9 -> 5.0
            else -> 10.0
        }
        return nice * unit
    }

    /** How far each axis reaches so that every vector fits: a nice number, never below 1. */
    fun reach(vectors: List<List<Double>>): Double {
        val biggest = vectors.maxOfOrNull { v -> v.maxOfOrNull { abs(it) } ?: 0.0 } ?: 0.0
        return max(1.0, niceNumber(biggest))
    }

    /** The spacing of tick marks for an axis that reaches [reach]: about four on each side. */
    fun tickStep(reach: Double): Double = niceNumber(reach / 4.0).let { if (it > reach) reach else it }
}
