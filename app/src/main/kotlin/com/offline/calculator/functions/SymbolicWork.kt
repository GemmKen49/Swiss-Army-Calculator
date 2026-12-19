package com.offline.calculator.functions

import com.offline.calculator.engine.CalcException

/** Solving when some letters have no value: the answer keeps them, such as x = 6/a. */
object SymbolicWork {
    private fun num(v: Double) = Expr.Num(v)

    /** The text of an answer, tidied: 2a + a is shown as 3a. */
    private fun shownTidy(e: Expr): String = show(tidy(e))

    fun solve(left: Expr, right: Expr): Working {
        val letters = (freeLetters(left) + freeLetters(right)).distinct().sorted()
        val steps = mutableListOf(Step("${show(left)} = ${show(right)}", "the equation"))
        val warnings = mutableListOf<String>()
        val total = count(left, "x") + count(right, "x")
        if (total == 0) throw CalcException("There is no x to solve for")
        val answers: List<Expr>
        if (total == 1) {
            var side = if (has(left, "x")) left else right
            var other = simplify(if (has(left, "x")) right else left)
            while (side != X) {
                val move = FunctionWork.peelOnce(other, side, plusMinus = true, warnings)
                other = simplify(move.left)
                side = move.right
                steps += Step("${show(side)} = ${show(other)}", move.note)
            }
            answers = expandPlusMinus(other).map { tidyAnswer(it) }
        } else {
            val whole = Expr.Sub(left, right)
            val poly = MPoly.of(whole) ?: throw CalcException(
                "With ${letters.joinToString(", ")} left as letters, only equations that are polynomials in x can be solved. Give them values first, such as ${letters.first()}=2.",
            )
            val byPower = poly.coefficientsIn("x")
            val degree = byPower.keys.maxOrNull() ?: 0
            steps += Step("${show(poly.toExpr())} = 0", "move everything to one side")
            when (degree) {
                0 -> throw CalcException("x cancels out, so there is nothing to solve for")
                1 -> {
                    val b = byPower[1]!!.toExpr()
                    val c = (byPower[0] ?: MPoly(emptyMap())).toExpr()
                    steps += Step("x = −(${show(c)}) / (${show(b)})", "a·x + b = 0 gives x = −b/a")
                    answers = listOf(tidyAnswer(Expr.Div(Expr.Neg(c), b)))
                }
                2 -> answers = quadraticRoots(
                    byPower[2]!!.toExpr(), (byPower[1] ?: MPoly(emptyMap())).toExpr(), (byPower[0] ?: MPoly(emptyMap())).toExpr(), steps,
                ).let { listOf(it.first, it.second) }
                else -> throw CalcException("With ${letters.joinToString(", ")} left as letters, only up to x² can be solved. Give them values first, such as ${letters.first()}=2.")
            }
        }
        unknownNote(letters)?.let { warnings += it }
        val answer = answers.joinToString("  or  ") { "x = ${show(it)}" }
        return Working("Solve the equation", steps, answer, warnings)
    }

    /** Tidies an answer and writes a fraction over letters in lowest terms where it can (6a/2 becomes 3a). */
    internal fun tidyAnswer(e: Expr): Expr = simplify(tidyDivision(simplify(e)))

    private fun tidyDivision(e: Expr): Expr {
        if (e !is Expr.Div) return e
        val bottom = MPoly.of(e.b)?.constantValue
        if (bottom != null && bottom != 0.0) return tidy(Expr.Mul(Expr.Num(1.0 / bottom), e.a))
        return Expr.Div(tidy(e.a), tidy(e.b))
    }

    /** The two roots of a·x² + b·x + c = 0 with the working, for any expressions a, b, c. */
    private fun quadraticRoots(a: Expr, b: Expr, c: Expr, steps: MutableList<Step>): Pair<Expr, Expr> {
        steps += Step("a = ${show(a)},  b = ${show(b)},  c = ${show(c)}", "read the coefficients of ax² + bx + c")
        val d = tidy(Expr.Sub(Expr.Pow(b, num(2.0)), Expr.Mul(Expr.Mul(num(4.0), a), c)))
        steps += Step("b² − 4ac = ${show(d)}", "the discriminant")
        steps += Step("x = (−b ± √(b² − 4ac)) / (2a)", "the quadratic formula")
        val root = Expr.Fn("sqrt", d)
        val twoA = tidy(Expr.Mul(num(2.0), a))
        val plus = simplify(Expr.Div(Expr.Add(tidy(Expr.Neg(b)), root), twoA))
        val minus = simplify(Expr.Div(Expr.Sub(tidy(Expr.Neg(b)), root), twoA))
        steps += Step("x = ${show(plus)}  or  x = ${show(minus)}", "put a, b and c in")
        return plus to minus
    }

    /** One line per root of a polynomial whose coefficients (highest power first) hold letters: up to x² only. */
    fun polynomialRoots(coefficients: List<Expr>): List<String> {
        val letters = coefficients.flatMap { freeLetters(it) }.distinct().sorted()
        val trimmed = coefficients.dropWhile { simplify(it) == Expr.Num(0.0) }
        val note = "${letters.joinToString(", ")} has no value. Type ${letters.first()}=2 in a box to get numbers."
        return when (trimmed.size) {
            0, 1 -> throw CalcException("There is no x to solve for")
            2 -> listOf("x = ${show(tidyAnswer(Expr.Div(Expr.Neg(trimmed[1]), trimmed[0])))}", note)
            3 -> {
                val (plus, minus) = quadraticRoots(trimmed[0], trimmed[1], trimmed[2], mutableListOf())
                listOf("x1 = ${show(plus)}", "x2 = ${show(minus)}", note)
            }
            else -> throw CalcException("With a letter that has no value, only equations up to x² can be solved. $note")
        }
    }

    /** Roots and vertex of a·x² + b·x + c with letters left in. */
    fun quadratic(a: Expr, b: Expr, c: Expr): Working {
        val letters = (freeLetters(a) + freeLetters(b) + freeLetters(c)).distinct().sorted()
        val steps = mutableListOf<Step>()
        val (plus, minus) = quadraticRoots(a, b, c, steps)
        val middle = simplify(Expr.Div(tidy(Expr.Neg(b)), tidy(Expr.Mul(num(2.0), a))))
        val height = simplify(Expr.Sub(c, Expr.Div(tidy(Expr.Pow(b, num(2.0))), tidy(Expr.Mul(num(4.0), a)))))
        steps += Step("Vertex: x = −b/(2a) = ${show(middle)},  y = c − b²/(4a) = ${show(height)}")
        val warnings = listOfNotNull(unknownNote(letters), "A letter in a, b or c means the roots are real only when b² − 4ac is not negative.")
        return Working("Quadratic with letters", steps, "x = ${show(plus)}  or  x = ${show(minus)}", warnings)
    }
}
