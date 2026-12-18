package com.offline.calculator.trig

import com.offline.calculator.engine.AngleMode
import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.EvalContext
import com.offline.calculator.engine.ExpressionParser
import com.offline.calculator.engine.NumberFormat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToLong
import kotlin.math.sin

/** One trigonometric value: its exact form when the angle has one, and its decimal. */
class TrigValue(val name: String, val exact: String?, val value: Double) {
    val undefined get() = value.isNaN()
}

/** Facts about an angle for the unit circle. Angles are in degrees. */
object UnitCircle {
    /** Whether [degrees] is a multiple of 15°, which has an exact value for every function. */
    fun hasExactValues(degrees: Double): Boolean = abs(degrees / 15 - (degrees / 15).roundToLong()) < 1e-9

    /** The angle brought into 0 until 360. */
    fun normalized(degrees: Double): Double {
        val d = ((degrees % 360) + 360) % 360
        return if (d > 360 - 1e-9) 0.0 else d
    }

    /**
     * The angle moved to the nearest multiple of [stepDegrees] (a step already in degrees, so a radian step
     * such as π/12 must be converted first), or to a tenth of a degree when there is no step.
     */
    fun snapped(degrees: Double, stepDegrees: Double?): Double {
        val angle = normalized(degrees)
        if (stepDegrees == null || stepDegrees <= 0) return normalized(Math.rint(angle * 10) / 10.0)
        // Only multiples of the step inside one turn count. A step that does not divide 360 evenly
        // (0.1 rad, say) would otherwise round past a full turn and wrap to an angle that is no
        // multiple of the step at all, which showed up as a jump near 0.
        val below = Math.floor(angle / stepDegrees) * stepDegrees
        val above = below + stepDegrees
        val moved = when {
            above > 360 + 1e-9 -> if (360 - angle < angle - below) 360.0 else below
            angle - below <= above - angle -> below
            else -> above
        }
        return normalized(moved)
    }

    fun referenceAngle(degrees: Double): Double {
        val d = normalized(degrees)
        return when {
            d <= 90 -> d
            d <= 180 -> 180 - d
            d <= 270 -> d - 180
            else -> 360 - d
        }
    }

    fun quadrant(degrees: Double): String {
        val d = normalized(degrees)
        return when {
            abs(d) < 1e-9 -> "On the +x axis"
            abs(d - 90) < 1e-9 -> "On the +y axis"
            abs(d - 180) < 1e-9 -> "On the −x axis"
            abs(d - 270) < 1e-9 -> "On the −y axis"
            d < 90 -> "Quadrant I"
            d < 180 -> "Quadrant II"
            d < 270 -> "Quadrant III"
            else -> "Quadrant IV"
        }
    }

    /** The angle as a multiple of π (5π/6), or a decimal in radians when it is not a whole number of degrees. */
    fun radiansText(degrees: Double): String {
        val whole = degrees.roundToLong()
        if (abs(degrees - whole) > 1e-9) return NumberFormat.format(degrees * PI / 180, 8)
        if (whole == 0L) return "0"
        val g = gcd(abs(whole), 180L)
        val top = abs(whole) / g
        val bottom = 180L / g
        val sign = if (whole < 0) "−" else ""
        return sign + (if (top == 1L) "π" else "${top}π") + (if (bottom == 1L) "" else "/$bottom")
    }

    fun degreesText(degrees: Double) = NumberFormat.format(degrees, 10) + "°"

    private fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)

    // Values for 0°, 15°, 30° … 90°, as exact text. null means undefined.
    private val sinTable = listOf("0", "(√6−√2)/4", "1/2", "√2/2", "√3/2", "(√6+√2)/4", "1")
    private val tanTable = listOf("0", "2−√3", "√3/3", "1", "√3", "2+√3", null)
    private val cscTable = listOf(null, "√6+√2", "2", "√2", "2√3/3", "√6−√2", "1")

    /** Puts a minus in front of exact text, bracketing sums such as 2−√3. */
    private fun negate(text: String): String {
        if (text == "0") return text
        var depth = 0
        var sum = false
        for (c in text) {
            if (c == '(') depth++ else if (c == ')') depth-- else if ((c == '+' || c == '−') && depth == 0) sum = true
        }
        return if (sum) "−($text)" else "−$text"
    }

    private fun clean(v: Double) = if (abs(v) < 1e-12) 0.0 else v

    /** sin, cos, tan, csc, sec and cot of [degrees]. */
    fun values(degrees: Double): List<TrigValue> {
        val r = Math.toRadians(degrees)
        val s = clean(sin(r))
        val c = clean(cos(r))
        val decimals = listOf(
            s, c,
            if (c == 0.0) Double.NaN else s / c,
            if (s == 0.0) Double.NaN else 1 / s,
            if (c == 0.0) Double.NaN else 1 / c,
            if (s == 0.0) Double.NaN else c / s,
        )
        val names = listOf("sin", "cos", "tan", "csc", "sec", "cot")
        if (!hasExactValues(degrees)) return names.indices.map { TrigValue(names[it], null, decimals[it]) }

        val n = (((normalized(degrees) / 15).roundToLong()) % 24).toInt()
        val deg = 15 * n
        val k = when {
            deg <= 90 -> n
            deg <= 180 -> 12 - n
            deg <= 270 -> n - 12
            else -> 24 - n
        }
        val sinNegative = deg > 180
        val cosNegative = deg in 91..269
        fun signed(text: String?, negative: Boolean) = when {
            text == null -> "undefined"
            negative -> negate(text)
            else -> text
        }
        val exact = listOf(
            signed(sinTable[k], sinNegative),
            signed(sinTable[6 - k], cosNegative),
            signed(tanTable[k], sinNegative != cosNegative),
            signed(cscTable[k], sinNegative),
            signed(cscTable[6 - k], cosNegative),
            signed(tanTable[6 - k], sinNegative != cosNegative),
        )
        return names.indices.map { TrigValue(names[it], exact[it], decimals[it]) }
    }
}

/** One trigonometric identity, with a way to test both sides at chosen angles. */
class Identity(
    val group: String,
    val name: String,
    val left: String,
    val right: String,
    val usesB: Boolean,
    /** Both sides as functions of the angles A and B, in radians. */
    val lhs: (Double, Double) -> Double,
    val rhs: (Double, Double) -> Double,
)

enum class Verdict { HOLDS, FAILS, UNDEFINED }

class Comparison(val left: Double, val right: Double, val verdict: Verdict)

object Identities {
    private fun sin(x: Double) = kotlin.math.sin(x).let { if (abs(it) < 1e-13) 0.0 else it }
    private fun cos(x: Double) = kotlin.math.cos(x).let { if (abs(it) < 1e-13) 0.0 else it }
    private fun tan(x: Double) = if (cos(x) == 0.0) Double.NaN else kotlin.math.tan(x)
    private fun cot(x: Double) = if (sin(x) == 0.0) Double.NaN else cos(x) / sin(x)
    private fun sec(x: Double) = if (cos(x) == 0.0) Double.NaN else 1 / cos(x)
    private fun csc(x: Double) = if (sin(x) == 0.0) Double.NaN else 1 / sin(x)
    private fun sq(x: Double) = x * x
    private val quarter = PI / 2

    private fun one(group: String, name: String, left: String, right: String, l: (Double) -> Double, r: (Double) -> Double) =
        Identity(group, name, left, right, false, { a, _ -> l(a) }, { a, _ -> r(a) })

    private fun two(group: String, name: String, left: String, right: String, l: (Double, Double) -> Double, r: (Double, Double) -> Double) =
        Identity(group, name, left, right, true, l, r)

    val all: List<Identity> = listOf(
        one("Pythagorean", "Main identity", "sin²A + cos²A", "1", { sq(sin(it)) + sq(cos(it)) }, { 1.0 }),
        one("Pythagorean", "Tangent and secant", "1 + tan²A", "sec²A", { 1 + sq(tan(it)) }, { sq(sec(it)) }),
        one("Pythagorean", "Cotangent and cosecant", "1 + cot²A", "csc²A", { 1 + sq(cot(it)) }, { sq(csc(it)) }),

        one("Reciprocal", "Tangent", "tan A", "sin A / cos A", { tan(it) }, { if (cos(it) == 0.0) Double.NaN else sin(it) / cos(it) }),
        one("Reciprocal", "Cotangent", "cot A", "cos A / sin A", { cot(it) }, { if (sin(it) == 0.0) Double.NaN else cos(it) / sin(it) }),
        one("Reciprocal", "Secant", "sec A", "1 / cos A", { sec(it) }, { if (cos(it) == 0.0) Double.NaN else 1 / cos(it) }),
        one("Reciprocal", "Cosecant", "csc A", "1 / sin A", { csc(it) }, { if (sin(it) == 0.0) Double.NaN else 1 / sin(it) }),
        one("Reciprocal", "Cotangent and tangent", "cot A", "1 / tan A", { cot(it) }, { if (tan(it) == 0.0 || tan(it).isNaN()) Double.NaN else 1 / tan(it) }),

        one("Negative angle", "Sine", "sin(−A)", "−sin A", { sin(-it) }, { -sin(it) }),
        one("Negative angle", "Cosine", "cos(−A)", "cos A", { cos(-it) }, { cos(it) }),
        one("Negative angle", "Tangent", "tan(−A)", "−tan A", { tan(-it) }, { -tan(it) }),

        one("Complementary", "Sine", "sin(90° − A)", "cos A", { sin(quarter - it) }, { cos(it) }),
        one("Complementary", "Cosine", "cos(90° − A)", "sin A", { cos(quarter - it) }, { sin(it) }),
        one("Complementary", "Tangent", "tan(90° − A)", "cot A", { tan(quarter - it) }, { cot(it) }),
        one("Supplementary", "Sine", "sin(180° − A)", "sin A", { sin(PI - it) }, { sin(it) }),
        one("Supplementary", "Cosine", "cos(180° − A)", "−cos A", { cos(PI - it) }, { -cos(it) }),
        one("Supplementary", "Half turn on sine", "sin(A + 180°)", "−sin A", { sin(it + PI) }, { -sin(it) }),
        one("Supplementary", "Half turn on cosine", "cos(A + 180°)", "−cos A", { cos(it + PI) }, { -cos(it) }),
        one("Supplementary", "Half turn on tangent", "tan(A + 180°)", "tan A", { tan(it + PI) }, { tan(it) }),

        two("Sum and difference", "Sine of a sum", "sin(A + B)", "sin A cos B + cos A sin B",
            { a, b -> sin(a + b) }, { a, b -> sin(a) * cos(b) + cos(a) * sin(b) }),
        two("Sum and difference", "Sine of a difference", "sin(A − B)", "sin A cos B − cos A sin B",
            { a, b -> sin(a - b) }, { a, b -> sin(a) * cos(b) - cos(a) * sin(b) }),
        two("Sum and difference", "Cosine of a sum", "cos(A + B)", "cos A cos B − sin A sin B",
            { a, b -> cos(a + b) }, { a, b -> cos(a) * cos(b) - sin(a) * sin(b) }),
        two("Sum and difference", "Cosine of a difference", "cos(A − B)", "cos A cos B + sin A sin B",
            { a, b -> cos(a - b) }, { a, b -> cos(a) * cos(b) + sin(a) * sin(b) }),
        two("Sum and difference", "Tangent of a sum", "tan(A + B)", "(tan A + tan B) / (1 − tan A tan B)",
            { a, b -> tan(a + b) }, { a, b -> (tan(a) + tan(b)) / (1 - tan(a) * tan(b)) }),
        two("Sum and difference", "Tangent of a difference", "tan(A − B)", "(tan A − tan B) / (1 + tan A tan B)",
            { a, b -> tan(a - b) }, { a, b -> (tan(a) - tan(b)) / (1 + tan(a) * tan(b)) }),

        one("Double angle", "Sine", "sin 2A", "2 sin A cos A", { sin(2 * it) }, { 2 * sin(it) * cos(it) }),
        one("Double angle", "Cosine", "cos 2A", "cos²A − sin²A", { cos(2 * it) }, { sq(cos(it)) - sq(sin(it)) }),
        one("Double angle", "Cosine, cosine only", "cos 2A", "2cos²A − 1", { cos(2 * it) }, { 2 * sq(cos(it)) - 1 }),
        one("Double angle", "Cosine, sine only", "cos 2A", "1 − 2sin²A", { cos(2 * it) }, { 1 - 2 * sq(sin(it)) }),
        one("Double angle", "Tangent", "tan 2A", "2 tan A / (1 − tan²A)", { tan(2 * it) }, { 2 * tan(it) / (1 - sq(tan(it))) }),

        one("Triple angle", "Sine", "sin 3A", "3 sin A − 4 sin³A", { sin(3 * it) }, { 3 * sin(it) - 4 * sin(it) * sq(sin(it)) }),
        one("Triple angle", "Cosine", "cos 3A", "4 cos³A − 3 cos A", { cos(3 * it) }, { 4 * cos(it) * sq(cos(it)) - 3 * cos(it) }),

        one("Half angle", "Sine squared", "sin²(A/2)", "(1 − cos A) / 2", { sq(sin(it / 2)) }, { (1 - cos(it)) / 2 }),
        one("Half angle", "Cosine squared", "cos²(A/2)", "(1 + cos A) / 2", { sq(cos(it / 2)) }, { (1 + cos(it)) / 2 }),
        one("Half angle", "Tangent", "tan(A/2)", "sin A / (1 + cos A)", { tan(it / 2) }, { if (cos(it) == -1.0) Double.NaN else sin(it) / (1 + cos(it)) }),
        one("Half angle", "Tangent, other form", "tan(A/2)", "(1 − cos A) / sin A", { tan(it / 2) }, { if (sin(it) == 0.0) Double.NaN else (1 - cos(it)) / sin(it) }),

        one("Power reduction", "Sine squared", "sin²A", "(1 − cos 2A) / 2", { sq(sin(it)) }, { (1 - cos(2 * it)) / 2 }),
        one("Power reduction", "Cosine squared", "cos²A", "(1 + cos 2A) / 2", { sq(cos(it)) }, { (1 + cos(2 * it)) / 2 }),
        one("Power reduction", "Tangent squared", "tan²A", "(1 − cos 2A) / (1 + cos 2A)",
            { sq(tan(it)) }, { if (cos(2 * it) == -1.0) Double.NaN else (1 - cos(2 * it)) / (1 + cos(2 * it)) }),

        two("Product to sum", "Sine times cosine", "sin A cos B", "½[sin(A + B) + sin(A − B)]",
            { a, b -> sin(a) * cos(b) }, { a, b -> (sin(a + b) + sin(a - b)) / 2 }),
        two("Product to sum", "Cosine times sine", "cos A sin B", "½[sin(A + B) − sin(A − B)]",
            { a, b -> cos(a) * sin(b) }, { a, b -> (sin(a + b) - sin(a - b)) / 2 }),
        two("Product to sum", "Cosine times cosine", "cos A cos B", "½[cos(A − B) + cos(A + B)]",
            { a, b -> cos(a) * cos(b) }, { a, b -> (cos(a - b) + cos(a + b)) / 2 }),
        two("Product to sum", "Sine times sine", "sin A sin B", "½[cos(A − B) − cos(A + B)]",
            { a, b -> sin(a) * sin(b) }, { a, b -> (cos(a - b) - cos(a + b)) / 2 }),

        two("Sum to product", "Sine plus sine", "sin A + sin B", "2 sin((A + B)/2) cos((A − B)/2)",
            { a, b -> sin(a) + sin(b) }, { a, b -> 2 * sin((a + b) / 2) * cos((a - b) / 2) }),
        two("Sum to product", "Sine minus sine", "sin A − sin B", "2 cos((A + B)/2) sin((A − B)/2)",
            { a, b -> sin(a) - sin(b) }, { a, b -> 2 * cos((a + b) / 2) * sin((a - b) / 2) }),
        two("Sum to product", "Cosine plus cosine", "cos A + cos B", "2 cos((A + B)/2) cos((A − B)/2)",
            { a, b -> cos(a) + cos(b) }, { a, b -> 2 * cos((a + b) / 2) * cos((a - b) / 2) }),
        two("Sum to product", "Cosine minus cosine", "cos A − cos B", "−2 sin((A + B)/2) sin((A − B)/2)",
            { a, b -> cos(a) - cos(b) }, { a, b -> -2 * sin((a + b) / 2) * sin((a - b) / 2) }),
    )

    val groups: List<String> = all.map { it.group }.distinct()

    /** Both sides of [identity] at A and B (in degrees), and whether they agree. */
    fun compare(identity: Identity, aDegrees: Double, bDegrees: Double): Comparison {
        val l = identity.lhs(Math.toRadians(aDegrees), Math.toRadians(bDegrees))
        val r = identity.rhs(Math.toRadians(aDegrees), Math.toRadians(bDegrees))
        return Comparison(l, r, verdict(l, r))
    }

    fun verdict(l: Double, r: Double): Verdict = when {
        !l.isFinite() || !r.isFinite() -> Verdict.UNDEFINED
        abs(l - r) <= 1e-9 * maxOf(1.0, abs(l), abs(r)) -> Verdict.HOLDS
        else -> Verdict.FAILS
    }
}

/** One angle tried when checking an identity you typed. */
class Sample(val x: Double, val left: Double, val right: Double, val verdict: Verdict)

class CheckResult(val samples: List<Sample>) {
    val tested get() = samples.count { it.verdict != Verdict.UNDEFINED }
    val firstFailure get() = samples.firstOrNull { it.verdict == Verdict.FAILS }
    val holds get() = tested > 0 && firstFailure == null
}

/** Tries two expressions in x at many angles, to see whether they are equal. */
object IdentityCheck {
    private val degreePoints = listOf(-20.0, 10.0, 25.0, 37.0, 55.0, 72.0, 100.0, 133.0, 170.0, 205.0, 250.0, 300.0, 340.0)

    fun run(left: String, right: String, degrees: Boolean): CheckResult {
        val letters = setOf('x')
        val l = ExpressionParser.parse(left, letters)
        val r = ExpressionParser.parse(right, letters)
        val angle = if (degrees) AngleMode.DEG else AngleMode.RAD
        val samples = degreePoints.map { d ->
            val x = if (degrees) d else Math.toRadians(d)
            fun at(e: com.offline.calculator.engine.Expression) = try {
                e.eval(EvalContext(angle = angle, named = mapOf("x" to x)))
            } catch (e: CalcException) {
                Double.NaN
            }
            val a = at(l)
            val b = at(r)
            Sample(x, a, b, Identities.verdict(a, b))
        }
        return CheckResult(samples)
    }
}
