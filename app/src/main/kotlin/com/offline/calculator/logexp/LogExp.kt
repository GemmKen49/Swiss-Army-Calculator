package com.offline.calculator.logexp

import com.offline.calculator.engine.CalcException
import com.offline.calculator.trig.Identities
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

/** One law tried at the numbers you chose. */
class LawCheck(val group: String, val name: String, val left: String, val right: String, val leftValue: Double, val rightValue: Double) {
    val verdict get() = Identities.verdict(leftValue, rightValue)
}

/** The answer to an equation, with the working that leads to it. */
class Solved(val value: Double, val steps: List<String>)

object LogExp {
    /** Logarithm of [x] to [base]. Whole-number answers come out exact, such as log₁₀ 1000 = 3. */
    fun log(base: Double, x: Double): Double {
        if (!(base > 0) || abs(base - 1) < 1e-15) throw CalcException("The base must be positive and not 1")
        if (!(x > 0)) throw CalcException("x must be positive")
        val raw = ln(x) / ln(base)
        val whole = Math.rint(raw)
        // 2.9999999999999996 is really 3 when base³ gives back x.
        return if (abs(raw - whole) < 1e-9 && abs(base.pow(whole) - x) <= 1e-12 * max(1.0, abs(x))) whole else raw
    }

    fun power(base: Double, exponent: Double): Double = base.pow(exponent)

    /** Solves A·B^(Cx + D) = K for x. */
    fun solveExponential(a: Double, b: Double, c: Double, d: Double, k: Double): Solved {
        if (a == 0.0) throw CalcException("A cannot be 0")
        if (c == 0.0) throw CalcException("C cannot be 0")
        if (!(b > 0) || abs(b - 1) < 1e-15) throw CalcException("B must be positive and not 1")
        val ratio = k / a
        if (!(ratio > 0)) throw CalcException("No real solution: K ÷ A must be positive")
        val exponent = log(b, ratio)
        val x = (exponent - d) / c
        return Solved(
            x,
            listOf(
                "B^(Cx + D) = K ÷ A = ${format(ratio)}",
                "Cx + D = log_B(K ÷ A) = ${format(exponent)}",
                "x = (${format(exponent)} − ${format(d)}) ÷ ${format(c)} = ${format(x)}",
            ),
        )
    }

    /** Solves log_B(Cx + D) = K for x. */
    fun solveLogarithm(b: Double, c: Double, d: Double, k: Double): Solved {
        if (c == 0.0) throw CalcException("C cannot be 0")
        if (!(b > 0) || abs(b - 1) < 1e-15) throw CalcException("B must be positive and not 1")
        val inside = b.pow(k)
        val x = (inside - d) / c
        return Solved(
            x,
            listOf(
                "Cx + D = B^K = ${format(inside)}",
                "x = (${format(inside)} − ${format(d)}) ÷ ${format(c)} = ${format(x)}",
            ),
        )
    }

    /** P = P0·e^(k·t). Exactly one of the four is left null and is worked out. */
    class Growth(val name: String, val value: Double, val doublingOrHalfLife: String?)

    fun growth(p0: Double?, p: Double?, k: Double?, t: Double?): Growth {
        if (listOf(p0, p, k, t).count { it == null } != 1) throw CalcException("Leave exactly one box empty")
        val name: String
        val value: Double
        val rate: Double
        when {
            p == null -> { rate = k!!; name = "P"; value = p0!! * exp(rate * t!!) }
            p0 == null -> { rate = k!!; name = "P₀"; value = p / exp(rate * t!!) }
            k == null -> {
                val time = t!!
                if (time == 0.0) throw CalcException("t cannot be 0 here")
                if (p0 == 0.0 || p / p0 <= 0) throw CalcException("P ÷ P₀ must be positive")
                rate = ln(p / p0) / time
                name = "k"
                value = rate
            }
            else -> {
                if (k == 0.0) throw CalcException("k cannot be 0 here")
                if (p0 == 0.0 || p / p0 <= 0) throw CalcException("P ÷ P₀ must be positive")
                rate = k
                name = "t"
                value = ln(p / p0) / k
            }
        }
        val extra = when {
            rate > 0 -> "Doubling time ln 2 ÷ k = ${format(ln(2.0) / rate)}"
            rate < 0 -> "Half-life ln 2 ÷ |k| = ${format(ln(2.0) / -rate)}"
            else -> null
        }
        return Growth(name, value, extra)
    }

    private fun format(v: Double) = com.offline.calculator.engine.NumberFormat.format(v, 8)

    private fun law(group: String, name: String, left: String, right: String, l: () -> Double, r: () -> Double): LawCheck {
        fun safe(f: () -> Double) = try { f() } catch (e: CalcException) { Double.NaN }
        return LawCheck(group, name, left, right, safe(l), safe(r))
    }

    /** The laws of logarithms at base [b], with x, y and the power [k]. */
    fun logLaws(b: Double, x: Double, y: Double, k: Double): List<LawCheck> {
        val g = "Logarithm laws"
        return listOf(
            law(g, "Product", "log(x·y)", "log x + log y", { log(b, x * y) }, { log(b, x) + log(b, y) }),
            law(g, "Quotient", "log(x ÷ y)", "log x − log y", { log(b, x / y) }, { log(b, x) - log(b, y) }),
            law(g, "Power", "log(xᵏ)", "k · log x", { log(b, x.pow(k)) }, { k * log(b, x) }),
            law(g, "Change of base", "log_b x", "ln x ÷ ln b", { log(b, x) }, { ln(x) / ln(b) }),
            law(g, "Swapping base and number", "log_b x", "1 ÷ log_x b", { log(b, x) }, { 1 / log(x, b) }),
            law(g, "Base to a logarithm", "b^(log_b x)", "x", { b.pow(log(b, x)) }, { if (x > 0) x else Double.NaN }),
            law(g, "Log of the base", "log_b b", "1", { log(b, b) }, { 1.0 }),
            law(g, "Log of 1", "log_b 1", "0", { log(b, 1.0) }, { 0.0 }),
        )
    }

    /** The laws of exponents for base [b] and exponents [m] and [n]. */
    fun exponentLaws(b: Double, m: Double, n: Double): List<LawCheck> {
        val g = "Exponent laws"
        return listOf(
            law(g, "Product of powers", "bᵐ · bⁿ", "bᵐ⁺ⁿ", { b.pow(m) * b.pow(n) }, { b.pow(m + n) }),
            law(g, "Quotient of powers", "bᵐ ÷ bⁿ", "bᵐ⁻ⁿ", { b.pow(m) / b.pow(n) }, { b.pow(m - n) }),
            law(g, "Power of a power", "(bᵐ)ⁿ", "bᵐⁿ", { b.pow(m).pow(n) }, { b.pow(m * n) }),
            law(g, "Negative exponent", "b⁻ᵐ", "1 ÷ bᵐ", { b.pow(-m) }, { 1 / b.pow(m) }),
            law(g, "Power of a product", "(b·n)ᵐ", "bᵐ · nᵐ", { (b * n).pow(m) }, { b.pow(m) * n.pow(m) }),
            law(g, "Zero exponent", "b⁰", "1", { b.pow(0.0) }, { 1.0 }),
        )
    }
}
