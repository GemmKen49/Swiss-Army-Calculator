package com.offline.calculator.functions

import com.offline.calculator.engine.CalcException
import com.offline.calculator.graph.GraphMath
import com.offline.calculator.solver.Polynomial
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/** One line of working: the maths, and a few words on what was done to get there. */
class Step(val text: String, val note: String? = null)

/** Worked steps, the answer they lead to, and anything the reader should be warned about. */
class Working(
    val title: String,
    val steps: List<Step>,
    val answer: String? = null,
    val warnings: List<String> = emptyList(),
)

/** Evaluating, composing, inverting and solving functions, always with the working shown. */
object FunctionWork {
    // ------------------------------------------------------------ evaluate

    fun evaluate(f: Expr, name: String, at: Double): Working {
        val steps = mutableListOf(Step("$name(x) = ${show(f)}"))
        val label = "$name(${numText(at)})"
        var current: Expr = subst(f, "x", Expr.Num(at))
        steps += Step("$label = ${show(current)}", "put ${numText(at)} in place of x")
        var guard = 0
        while (current !is Expr.Num && guard++ < 30) {
            val next = foldOnce(current)
            if (next == current) break
            current = next
            steps += Step("= ${show(current)}")
        }
        val letters = freeLetters(current)
        if (letters.isNotEmpty()) {
            val tidied = tidy(current)
            if (show(tidied) != show(current)) steps += Step("= ${show(tidied)}", "collect like terms")
            return Working("Evaluate $label", steps, "$label = ${show(tidied)}", listOfNotNull(unknownNote(letters)))
        }
        val value = eval(current)
        if (current !is Expr.Num) steps += Step("= ${numText(value)}")
        return Working("Evaluate $label", steps, "$label = ${numText(value)}")
    }

    // ------------------------------------------------------------ composite

    fun composite(outer: Expr, outerName: String, inner: Expr, innerName: String): Working {
        val title = "$outerName($innerName(x))"
        val steps = mutableListOf(Step("$outerName(x) = ${show(outer)}"), Step("$innerName(x) = ${show(inner)}"))
        val replaced = subst(outer, "x", inner)
        steps += Step("$title = ${show(replaced)}", "replace every x in $outerName with $innerName(x)")
        var result = replaced
        val poly = toPoly(replaced)
        val tidied = if (poly != null) poly.toExpr() else tidy(replaced)
        if (show(tidied) != show(replaced)) {
            steps += Step("= ${show(tidied)}", if (poly != null || MPoly.of(replaced) != null) "expand the brackets and collect like terms" else "simplify")
            result = tidied
        }
        val composeLetters = freeLetters(result)
        val sample = listOf(2.0, 3.0, 0.5, 1.0, 4.0, -1.0).firstOrNull { x ->
            try {
                eval(result, mapOf("x" to x))
                eval(outer, mapOf("x" to eval(inner, mapOf("x" to x))))
                true
            } catch (_: CalcException) {
                false
            }
        }
        if (sample != null) {
            val middle = eval(inner, mapOf("x" to sample))
            val direct = eval(outer, mapOf("x" to middle))
            val formula = eval(result, mapOf("x" to sample))
            val agrees = abs(direct - formula) <= 1e-9 * max(1.0, abs(direct))
            steps += Step(
                "Check with x = ${numText(sample)}: $innerName = ${numText(middle)}, then $outerName = ${numText(direct)}" +
                    if (agrees) "  ✓ the formula gives ${numText(formula)} too" else "  ✗ the formula gives ${numText(formula)}",
            )
        }
        return Working("Composite function $title", steps, "$title = ${show(result)}", listOfNotNull(unknownNote(composeLetters)))
    }

    // ------------------------------------------------------------ one step of isolating x

    internal class Move(val left: Expr, val right: Expr, val note: String)

    /**
     * One step of getting x alone from "left = right", where x is in [right]. With [plusMinus] an even
     * power gives ±; without it the positive root is taken and a warning is added.
     */
    internal fun peelOnce(left: Expr, right: Expr, plusMinus: Boolean, warnings: MutableList<String>): Move = when (right) {
        is Expr.Add ->
            if (has(right.a, "x")) Move(Expr.Sub(left, right.b), right.a, "subtract ${show(right.b)} from both sides")
            else Move(Expr.Sub(left, right.a), right.b, "subtract ${show(right.a)} from both sides")
        is Expr.Sub ->
            if (has(right.a, "x")) Move(Expr.Add(left, right.b), right.a, "add ${show(right.b)} to both sides")
            else Move(Expr.Sub(right.a, left), right.b, "the part with x equals ${show(right.a)} minus the other side")
        is Expr.Mul -> {
            val (constant, rest) = if (has(right.a, "x")) right.b to right.a else right.a to right.b
            if (constant is Expr.Num && constant.v == 0.0) throw CalcException("Multiplying by 0 hides x")
            Move(Expr.Div(left, constant), rest, "divide both sides by ${show(constant)}")
        }
        is Expr.Div ->
            if (has(right.a, "x")) Move(Expr.Mul(left, right.b), right.a, "multiply both sides by ${show(right.b)}")
            else Move(Expr.Div(right.a, left), right.b, "the bottom equals the top divided by the other side")
        is Expr.Neg -> Move(Expr.Neg(left), right.a, "multiply both sides by −1")
        is Expr.Pow -> peelPower(left, right, plusMinus, warnings)
        is Expr.Fn -> peelFunction(left, right, plusMinus, warnings)
        else -> throw CalcException("Cannot get x on its own here")
    }

    private fun peelPower(left: Expr, right: Expr.Pow, plusMinus: Boolean, warnings: MutableList<String>): Move {
        if (!has(right.a, "x")) {
            // a number to the power of something with x: use a logarithm
            val ln = Expr.Fn("ln", left)
            return if (right.a == E_CONST) {
                Move(ln, right.b, "take ln of both sides")
            } else {
                Move(Expr.Div(ln, Expr.Fn("ln", right.a)), right.b, "take ln of both sides, then divide by ln(${show(right.a)})")
            }
        }
        val n = eval(right.b)
        if (n == 0.0) throw CalcException("x to the power 0 hides x")
        val whole = n == Math.rint(n)
        return when {
            n == 1.0 -> Move(left, right.a, "x to the power 1 is just x")
            n == -1.0 -> Move(Expr.Div(Expr.Num(1.0), left), right.a, "take the reciprocal of both sides")
            whole && n.toLong() % 2 == 0L -> {
                val root = if (n == 2.0) Expr.Fn("sqrt", left) else Expr.Pow(left, Expr.Num(1 / n))
                val word = if (n == 2.0) "square root" else "${numText(n)}th root"
                if (plusMinus) {
                    Move(Expr.Fn("±", root), right.a, "take the $word of both sides (± because an even power loses the sign)")
                } else {
                    warnings += "The function is not one-to-one over all x (an even power), so only one branch is shown: the one where ${show(right.a)} ≥ 0. The other branch has a minus in front of the root."
                    Move(root, right.a, "take the $word of both sides (the positive root)")
                }
            }
            whole && n == 3.0 -> Move(Expr.Fn("cbrt", left), right.a, "take the cube root of both sides")
            else -> Move(Expr.Pow(left, Expr.Num(1 / n)), right.a, "raise both sides to the power ${numText(1 / n)}")
        }
    }

    private fun peelFunction(left: Expr, right: Expr.Fn, plusMinus: Boolean, warnings: MutableList<String>): Move {
        val a = right.a
        return when (right.name) {
            "sqrt" -> Move(Expr.Pow(left, Expr.Num(2.0)), a, "square both sides")
            "cbrt" -> Move(Expr.Pow(left, Expr.Num(3.0)), a, "cube both sides")
            "ln" -> Move(Expr.Pow(E_CONST, left), a, "raise e to both sides")
            "log" -> Move(Expr.Pow(Expr.Num(10.0), left), a, "raise 10 to both sides")
            "exp" -> Move(Expr.Fn("ln", left), a, "take ln of both sides")
            "sin", "cos", "tan" -> {
                warnings += "${right.name} repeats, so only the principal value is found (radians); other solutions differ by whole turns."
                val inverse = "a" + right.name
                Move(Expr.Fn(inverse, left), a, "take ${right.name}⁻¹ of both sides")
            }
            "asin", "acos", "atan" -> Move(Expr.Fn(right.name.drop(1), left), a, "take ${right.name.drop(1)} of both sides")
            "abs" ->
                if (plusMinus) {
                    Move(Expr.Fn("±", left), a, "remove the bars (± because both signs have the same size)")
                } else {
                    warnings += "|x| is not one-to-one, so only the positive part is shown."
                    Move(left, a, "remove the bars (the positive part)")
                }
            else -> throw CalcException("Cannot get x on its own from ${right.name}")
        }
    }

    // ------------------------------------------------------------ inverse

    fun inverse(f: Expr, name: String): Working {
        val inverseName = "$name⁻¹"
        val steps = mutableListOf(Step("$name(x) = ${show(f)}"))
        val warnings = mutableListOf<String>()
        val times = count(f, "x")
        if (times == 0) throw CalcException("$name does not depend on x, so it has no inverse")
        if (has(f, "y")) throw CalcException("The working uses y for the output, so $name cannot also hold the letter y. Use another letter.")
        steps += Step("y = ${show(f)}", "write y for $name(x)")
        val isolated: Expr
        if (times == 1) {
            var left: Expr = Y
            var right: Expr = f
            while (right != X) {
                val move = peelOnce(left, right, plusMinus = false, warnings)
                left = simplify(move.left)
                right = move.right
                steps += Step("${show(left)} = ${show(right)}", move.note)
            }
            isolated = left
            steps += Step("x = ${show(isolated)}", "x is on its own")
        } else {
            isolated = inverseOfSeveral(f, steps, warnings)
                ?: throw CalcException("No simple inverse for this form. Try one where x appears once, a quadratic, or (ax + b)/(cx + d).")
        }
        val result = subst(isolated, "y", X)
        steps += Step("$inverseName(x) = ${show(result)}", "swap x and y: the inverse is this formula with x in place of y")
        val inverseLetters = freeLetters(result)
        val sample = if (inverseLetters.isNotEmpty()) null else listOf(2.0, 3.0, 0.5, 1.0, 4.0, 5.0).firstOrNull { x ->
            try {
                abs(eval(result, mapOf("x" to eval(f, mapOf("x" to x)))) - x) < 1e-8 * max(1.0, abs(x))
            } catch (_: CalcException) {
                false
            }
        }
        if (sample != null) {
            val out = eval(f, mapOf("x" to sample))
            steps += Step("Check: $name(${numText(sample)}) = ${numText(out)}, and $inverseName(${numText(out)}) = ${numText(sample)}  ✓")
        } else if (inverseLetters.isNotEmpty()) {
            unknownNote(inverseLetters)?.let { warnings += it }
        } else {
            warnings += "The check $inverseName($name(x)) = x did not work for the usual test values, so it may only hold on part of the domain."
        }
        return Working("Inverse function $inverseName", steps, "$inverseName(x) = ${show(result)}", warnings)
    }

    /** The inverse when x appears more than once: a quadratic (completing the square) or (ax+b)/(cx+d). */
    private fun inverseOfSeveral(f: Expr, steps: MutableList<Step>, warnings: MutableList<String>): Expr? {
        val poly = toPoly(f)
        if (poly != null && poly.degree == 2) return inverseOfQuadratic(poly, steps, warnings)
        if (f is Expr.Div) {
            val top = toPoly(f.a)
            val bottom = toPoly(f.b)
            if (top != null && bottom != null && top.degree <= 1 && bottom.degree == 1) return inverseOfMobius(top, bottom, steps, warnings)
        }
        return null
    }

    private fun inverseOfQuadratic(p: Poly, steps: MutableList<Step>, warnings: MutableList<String>): Expr {
        val a = p.c[2]
        val b = p.c[1]
        val h = -b / (2 * a)
        val k = p.at(h)
        val square = Expr.Pow(Expr.Sub(X, Expr.Num(h)), Expr.Num(2.0))
        val times = Expr.Mul(Expr.Num(a), square)
        steps += Step("y = ${show(simplify(Expr.Add(times, Expr.Num(k))))}", "complete the square")
        steps += Step("${show(simplify(Expr.Sub(Y, Expr.Num(k))))} = ${show(simplify(times))}", "subtract ${numText(k)} from both sides")
        var left: Expr = simplify(Expr.Sub(Y, Expr.Num(k)))
        if (a != 1.0) {
            left = Expr.Div(left, Expr.Num(a))
            steps += Step("${show(left)} = ${show(square)}", "divide both sides by ${numText(a)}")
        }
        val root = Expr.Fn("±", Expr.Fn("sqrt", left))
        steps += Step("${show(root)} = ${show(simplify(Expr.Sub(X, Expr.Num(h))))}", "take the square root of both sides")
        steps += Step("x = ${show(simplify(Expr.Add(Expr.Num(h), root)))}", "add ${numText(h)} to both sides")
        val plus = simplify(Expr.Add(Expr.Num(h), Expr.Fn("sqrt", left)))
        val minus = simplify(Expr.Sub(Expr.Num(h), Expr.Fn("sqrt", left)))
        warnings += "A quadratic is not one-to-one, so it has an inverse only on half of its domain. " +
            "For x ≥ ${numText(h)} the inverse is ${show(subst(plus, "y", X))}; " +
            "for x ≤ ${numText(h)} it is ${show(subst(minus, "y", X))}. " +
            "Either way the inverse is defined for x ${if (a > 0) "≥" else "≤"} ${numText(k)}. The first is shown."
        return plus
    }

    private fun inverseOfMobius(top: Poly, bottom: Poly, steps: MutableList<Step>, warnings: MutableList<String>): Expr {
        val a = top.c.getOrElse(1) { 0.0 }
        val b = top.c[0]
        val c = bottom.c[1]
        val d = bottom.c[0]
        if (abs(a * d - b * c) < 1e-12) throw CalcException("This function is constant (the top is a multiple of the bottom), so it has no inverse")
        val bottomExpr = bottom.toExpr()
        val topExpr = top.toExpr()
        steps += Step("y(${show(bottomExpr)}) = ${show(topExpr)}", "multiply both sides by the bottom")
        val xy = simplify(Expr.Mul(Expr.Mul(Expr.Num(c), X), Y))
        val dy = simplify(Expr.Mul(Expr.Num(d), Y))
        val ax = simplify(Expr.Mul(Expr.Num(a), X))
        steps += Step("${show(simplify(Expr.Add(xy, dy)))} = ${show(topExpr)}", "multiply out the left side")
        steps += Step(
            "${show(simplify(Expr.Sub(xy, ax)))} = ${show(simplify(Expr.Sub(Expr.Num(b), dy)))}",
            "collect the terms with x on the left, the others on the right",
        )
        val topY = Poly(listOf(b, -d)).toExpr("y")
        val bottomY = Poly(listOf(-a, c)).toExpr("y")
        steps += Step("x(${show(bottomY)}) = ${show(topY)}", "factor x out of the left side")
        steps += Step("x = (${show(topY)}) / (${show(bottomY)})", "divide both sides by ${show(bottomY)}")
        warnings += "The inverse is not defined at x = ${numText(a / c)}."
        return Expr.Div(topY, bottomY)
    }

    // ------------------------------------------------------------ solving

    /** Solves left = right for x, showing each step. */
    fun solve(left: Expr, right: Expr): Working {
        if (freeLetters(left).isNotEmpty() || freeLetters(right).isNotEmpty()) return SymbolicWork.solve(left, right)
        val steps = mutableListOf(Step("${show(left)} = ${show(right)}", "the equation"))
        val warnings = mutableListOf<String>()
        val total = count(left, "x") + count(right, "x")
        if (total == 0) throw CalcException("There is no x to solve for")
        var candidates: List<Double>
        if (total == 1) {
            var side = if (has(left, "x")) left else right
            var other = simplify(if (has(left, "x")) right else left)
            while (side != X) {
                val move = peelOnce(other, side, plusMinus = true, warnings)
                other = simplify(move.left)
                side = move.right
                steps += Step("${show(side)} = ${show(other)}", move.note)
            }
            candidates = expandPlusMinus(other).mapNotNull {
                try { eval(it) } catch (_: CalcException) { null }
            }
            if (candidates.isEmpty()) warnings += "That needs a root or logarithm of a number that is not allowed, so there is no real solution."
            val plain = expandPlusMinus(other).all { it is Expr.Num || (it is Expr.Neg && it.a is Expr.Num) }
            if (!plain) {
                steps += Step("x ≈ ${candidates.sorted().distinctRound().joinToString(" or ") { numText(it) }}", "as decimals")
            }
        } else {
            val poly = toPoly(Expr.Sub(left, right))
            if (poly != null) {
                candidates = solvePolynomial(poly, steps, warnings)
            } else {
                candidates = solveNumerically(left, right, steps, warnings)
            }
        }
        // Put each answer back in the equation: squaring and logs can add answers that do not belong.
        val valid = mutableListOf<Double>()
        candidates.sorted().distinctRound().forEachIndexed { index, x ->
            val l = tryEval(left, x)
            val r = tryEval(right, x)
            val holds = l != null && r != null && abs(l - r) <= 1e-7 * (1 + abs(l) + abs(r))
            if (index < 8) {
                steps += Step(
                    "Check x = ${numText(x)}: left = ${l?.let { numText(it) } ?: "undefined"}, right = ${r?.let { numText(it) } ?: "undefined"}  " +
                        if (holds) "✓" else "✗",
                )
            }
            if (holds) valid += x else warnings += "x = ${numText(x)} does not satisfy the original equation (an extra answer from the working), so it is dropped."
        }
        val answer = if (valid.isEmpty()) "No real solution" else valid.joinToString("  or  ") { "x = ${numText(it)}" }
        return Working("Solve the equation", steps, answer, warnings)
    }

    private fun tryEval(e: Expr, x: Double): Double? = try {
        eval(e, mapOf("x" to x))
    } catch (_: CalcException) {
        null
    }

    private fun List<Double>.distinctRound(): List<Double> {
        val out = mutableListOf<Double>()
        forEach { v -> if (out.none { abs(it - v) <= 1e-9 * max(1.0, abs(v)) }) out += v }
        return out
    }

    private fun solveNumerically(left: Expr, right: Expr, steps: MutableList<Step>, warnings: MutableList<String>): List<Double> {
        steps += Step("x appears more than once and cannot be got alone by simple steps.", "so look for where ${show(Expr.Sub(left, right))} changes sign")
        val f = { x: Double -> tryEval(Expr.Sub(left, right), x) ?: Double.NaN }
        val roots = GraphMath.roots(-100.0, 100.0, samples = 4000, limit = 30, f = f)
            .map { r -> (Math.rint(r * 1e9) / 1e9).takeIf { abs(f(it)) <= abs(f(r)) } ?: r }
        warnings += "These answers are found numerically, only between x = −100 and x = 100, so they are approximate."
        steps += Step(
            if (roots.isEmpty()) "No sign change found between x = −100 and x = 100"
            else "Sign changes found at x ≈ ${roots.joinToString(", ") { numText(it) }}",
        )
        return roots
    }

    // ------------------------------------------------------------ polynomials

    private fun solvePolynomial(p0: Poly, steps: MutableList<Step>, warnings: MutableList<String>): List<Double> {
        steps += Step("${show(p0.toExpr())} = 0", "move everything to the left and collect like terms")
        var p = p0
        val roots = mutableListOf<Double>()
        if (p.degree == 0) {
            if (p.isZero) throw CalcException("Every x is a solution") else throw CalcException("No solution")
        }
        while (p.degree >= 3) {
            val r = rationalRoot(p) ?: break
            val q = p.dividedByRoot(r)
            val factor = if (r == 0.0) "x" else show(Expr.Sub(X, Expr.Num(r)))
            steps += Step("Try x = ${numText(r)}: ${show(p.toExpr())} = 0, so ($factor) is a factor", "test the possible rational roots: ±(a factor of the constant) / (a factor of the leading coefficient)")
            steps += Step("${show(p.toExpr())} = ($factor)(${show(q.toExpr())})", "divide out the factor")
            roots += r
            p = q
        }
        when (p.degree) {
            1 -> {
                val b = p.c[0]
                val a = p.c[1]
                if (b != 0.0) steps += Step("${show(simplify(Expr.Mul(Expr.Num(a), X)))} = ${numText(-b)}", "subtract ${numText(b)} from both sides")
                steps += Step("x = ${numText(-b / a)}", if (a != 1.0) "divide both sides by ${numText(a)}" else null)
                roots += -b / a
            }
            2 -> {
                steps += Step("Solve ${show(p.toExpr())} = 0 with the quadratic formula")
                roots += quadraticSteps(p.c[2], p.c[1], p.c[0], steps).roots
            }
            else -> {
                steps += Step("${show(p.toExpr())} = 0 has no simple formula or easy rational root, so its roots are found numerically")
                warnings += "Numerical roots are approximate. Complex roots are not listed."
                roots += Polynomial.roots(p.descending()).filter { abs(it.im) < 1e-9 }.map { it.re }
            }
        }
        return roots
    }

    private fun divisors(n: Long): List<Long> {
        val out = mutableListOf<Long>()
        var d = 1L
        while (d * d <= n && out.size < 400) {
            if (n % d == 0L) { out += d; if (d != n / d) out += n / d }
            d++
        }
        return out
    }

    private fun gcd(a: Long, b: Long): Long = if (b == 0L) abs(a) else gcd(b, a % b)

    /** A rational root of p, if it has one, found from the possible ±(factor of the constant)/(factor of the leading coefficient). */
    private fun rationalRoot(p: Poly): Double? {
        if (p.c[0] == 0.0) return 0.0
        // scale to whole-number coefficients
        var scale = 1L
        for (v in p.c) {
            val f = com.offline.calculator.engine.NumberFormat.fraction(abs(v)) ?: return null
            if (f.denominator > 1000) return null
            scale = scale / gcd(scale, f.denominator) * f.denominator
            if (scale > 1_000_000) return null
        }
        val whole = p.c.map { Math.rint(it * scale).toLong() }
        val constant = abs(whole.first())
        val lead = abs(whole.last())
        if (constant == 0L || lead == 0L || constant > 1_000_000_000L || lead > 1_000_000_000L) return null
        val tops = divisors(constant)
        val bottoms = divisors(lead)
        val tolerance = 1e-9 * p.c.maxOf { abs(it) }.coerceAtLeast(1.0)
        val candidates = tops.flatMap { t -> bottoms.flatMap { b -> listOf(t.toDouble() / b, -t.toDouble() / b) } }
            .distinct().sortedBy { abs(it) }.take(4000)
        return candidates.firstOrNull { abs(p.at(it)) <= tolerance * max(1.0, abs(it).let { r -> Math.pow(r, p.degree.toDouble()) }) }
    }

    // ------------------------------------------------------------ quadratics

    class Quadratic(val roots: List<Double>, val answer: String)

    private fun paren(v: Double) = if (v < 0) "(${numText(v)})" else numText(v)

    private fun isWhole(v: Double) = abs(v - Math.rint(v)) < 1e-9 && abs(v) < 1e9

    /** n = s²·r with r having no square factor. */
    private fun squareFree(n: Long): Pair<Long, Long> {
        var rest = n
        var outside = 1L
        var f = 2L
        while (f * f <= rest) {
            while (rest % (f * f) == 0L) { rest /= f * f; outside *= f }
            f++
        }
        return outside to rest
    }

    /** The quadratic formula, worked in full, added to [steps]. */
    internal fun quadraticSteps(a: Double, b: Double, c: Double, steps: MutableList<Step>): Quadratic {
        if (a == 0.0) throw CalcException("a cannot be 0 for a quadratic")
        steps += Step("a = ${numText(a)},  b = ${numText(b)},  c = ${numText(c)}", "compare with ax² + bx + c = 0")
        val d = b * b - 4 * a * c
        val zero = abs(d) <= 1e-12 * max(1.0, b * b)
        steps += Step("Δ = b² − 4ac = ${paren(b)}² − 4(${numText(a)})(${numText(c)})", "the discriminant")
        steps += Step("Δ = ${numText(b * b)} − ${paren(4 * a * c)} = ${numText(if (zero) 0.0 else d)}")
        steps += Step(
            when {
                zero -> "Δ = 0: one repeated real root"
                d > 0 -> "Δ > 0: two different real roots"
                else -> "Δ < 0: no real roots, two complex roots"
            },
        )
        steps += Step("x = (−b ± √Δ) / 2a", "the quadratic formula")
        steps += Step("x = (−${paren(b)} ± √${if (d < 0) "(${numText(d)})" else numText(if (zero) 0.0 else d)}) / (2 × ${paren(a)})", "put in the numbers")
        val integers = isWhole(a) && isWhole(b) && isWhole(c)
        val twoA = 2 * a
        if (zero) {
            val r = -b / twoA
            steps += Step("x = −b / 2a = ${numText(-b)} / ${numText(twoA)} = ${numText(r)}", "√0 = 0, so both roots are the same")
            return Quadratic(listOf(r), "x = ${numText(r)}  (repeated)")
        }
        if (d > 0) {
            val s = sqrt(d)
            if (isNice(s)) {
                val r1 = (-b + s) / twoA
                val r2 = (-b - s) / twoA
                steps += Step("√${numText(d)} = ${numText(s)}")
                steps += Step("x = (${numText(-b)} + ${numText(s)}) / ${numText(twoA)} = ${numText(r1)}")
                steps += Step("x = (${numText(-b)} − ${numText(s)}) / ${numText(twoA)} = ${numText(r2)}")
                val sorted = listOf(r1, r2).sorted()
                return Quadratic(sorted, "x = ${numText(sorted[0])}  or  x = ${numText(sorted[1])}")
            }
            val r1 = (-b + s) / twoA
            val r2 = (-b - s) / twoA
            val sorted = listOf(r1, r2).sorted()
            val decimals = "x ≈ ${numText(sorted[0])}  or  x ≈ ${numText(sorted[1])}"
            if (integers) {
                val exact = surdForm(-b.toLong(), twoA.toLong(), d.toLong(), complex = false, steps = steps)
                steps += Step(decimals, "as decimals")
                return Quadratic(sorted, "x = $exact  ($decimals)")
            }
            steps += Step("x = (${numText(-b)} ± ${numText(s)}) / ${numText(twoA)}")
            steps += Step(decimals)
            return Quadratic(sorted, decimals)
        }
        // complex roots
        val re = -b / twoA
        val im = sqrt(-d) / abs(twoA)
        val decimals = "x ≈ ${numText(re)} ± ${numText(im)}i"
        if (integers) {
            val exact = surdForm(-b.toLong(), twoA.toLong(), d.toLong(), complex = true, steps = steps)
            steps += Step(decimals, "as decimals")
            return Quadratic(emptyList(), "x = $exact  ($decimals)")
        }
        steps += Step("x = ${numText(re)} ± ${numText(im)}i")
        return Quadratic(emptyList(), decimals)
    }

    /** (−b ± s√r) / 2a, reduced, for whole-number a, b, c. Adds the steps that lead to it. */
    private fun surdForm(minusB: Long, twoA: Long, d: Long, complex: Boolean, steps: MutableList<Step>): String {
        val (s0, r) = squareFree(abs(d))
        val i = if (complex) "i" else ""
        fun radical(s: Long) = (if (s > 1) "$s" else "") + (if (r > 1) "${i}√$r" else if (complex) "i" else "")
        steps += Step(
            "√${numText(d.toDouble())} = ${if (complex) "i" else ""}√${abs(d)}" + if (s0 > 1 || r == 1L) " = ${radical(s0)}" else "",
            if (complex) "the square root of a negative number is imaginary" else "take out square factors",
        )
        var top = minusB
        var bottom = twoA
        var s = s0
        if (bottom < 0) { bottom = -bottom; top = -top }
        steps += Step("x = (${numText(minusB.toDouble())} ± ${radical(s0)}) / ${numText(twoA.toDouble())}")
        val g = gcd(gcd(abs(top), s), bottom)
        if (g > 1) {
            top /= g; s /= g; bottom /= g
            steps += Step("x = (${numText(top.toDouble())} ± ${radical(s)}) / ${bottom}", "divide the top and bottom by $g")
        }
        val inner = if (top == 0L) "±${radical(s)}" else "${numText(top.toDouble())} ± ${radical(s)}"
        return if (bottom == 1L) inner else "($inner) / $bottom"
    }

    fun quadratic(a: Double, b: Double, c: Double): Working {
        if (a == 0.0) throw CalcException("a cannot be 0 for a quadratic")
        val steps = mutableListOf(Step("${show(Poly(listOf(c, b, a)).toExpr())} = 0", "the equation"))
        val result = quadraticSteps(a, b, c, steps)
        return Working("Solve by the quadratic formula", steps, result.answer)
    }

    /** What the three numbers say about the parabola y = ax² + bx + c. */
    fun parabola(a: Double, b: Double, c: Double): Working {
        if (a == 0.0) throw CalcException("a cannot be 0 for a quadratic")
        val h = -b / (2 * a)
        val k = c - b * b / (4 * a)
        val steps = mutableListOf<Step>()
        steps += Step("y = ${show(Poly(listOf(c, b, a)).toExpr())}")
        steps += Step(
            if (a > 0) "Opens upward (a > 0): the vertex is the lowest point, a minimum of ${numText(k)}"
            else "Opens downward (a < 0): the vertex is the highest point, a maximum of ${numText(k)}",
        )
        steps += Step("Vertex = (−b / 2a, y there) = (${numText(h)}, ${numText(k)})")
        steps += Step("Axis of symmetry: x = ${numText(h)}")
        steps += Step("y-intercept: (0, ${numText(c)})")
        val square = Expr.Pow(Expr.Sub(X, Expr.Num(h)), Expr.Num(2.0))
        steps += Step("Completed square: y = ${show(simplify(Expr.Add(Expr.Mul(Expr.Num(a), square), Expr.Num(k))))}", "a(x − h)² + k with (h, k) the vertex")
        val d = b * b - 4 * a * c
        if (d >= -1e-12 * max(1.0, b * b)) {
            val s = sqrt(max(d, 0.0))
            val r1 = (-b + s) / (2 * a)
            val r2 = (-b - s) / (2 * a)
            val factor = if (s == 0.0) {
                Expr.Mul(Expr.Num(a), Expr.Pow(Expr.Sub(X, Expr.Num(r1)), Expr.Num(2.0)))
            } else {
                Expr.Mul(Expr.Num(a), Expr.Mul(Expr.Sub(X, Expr.Num(r1)), Expr.Sub(X, Expr.Num(r2))))
            }
            steps += Step("x-intercepts: ${listOf(r1, r2).sorted().distinctRound().joinToString(" and ") { "(${numText(it)}, 0)" }}")
            steps += Step("Factorised: y = ${show(simplify(factor))}")
        } else {
            steps += Step("No x-intercepts: the parabola never meets the x axis (Δ < 0)")
        }
        steps += Step("Sum of the roots = −b / a = ${numText(-b / a)},  product of the roots = c / a = ${numText(c / a)}")
        return Working("About the parabola", steps)
    }
}
