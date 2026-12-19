package com.offline.calculator.functions

import com.offline.calculator.engine.CalcException
import com.offline.calculator.engine.NumberFormat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max

/** An expression kept as a tree, so it can be rearranged and shown step by step. */
sealed interface Expr {
    data class Num(val v: Double) : Expr
    data class Sym(val name: String) : Expr
    data class Neg(val a: Expr) : Expr
    data class Add(val a: Expr, val b: Expr) : Expr
    data class Sub(val a: Expr, val b: Expr) : Expr
    data class Mul(val a: Expr, val b: Expr) : Expr
    data class Div(val a: Expr, val b: Expr) : Expr
    data class Pow(val a: Expr, val b: Expr) : Expr
    /** A function such as sqrt or sin; the name "±" stands for "plus or minus". */
    data class Fn(val name: String, val a: Expr) : Expr
}

internal val X = Expr.Sym("x")
internal val Y = Expr.Sym("y")
internal val E_CONST = Expr.Sym("e")

private fun num(v: Double) = Expr.Num(v)

fun has(e: Expr, name: String): Boolean = count(e, name) > 0

fun count(e: Expr, name: String): Int = when (e) {
    is Expr.Num -> 0
    is Expr.Sym -> if (e.name == name) 1 else 0
    is Expr.Neg -> count(e.a, name)
    is Expr.Fn -> count(e.a, name)
    is Expr.Add -> count(e.a, name) + count(e.b, name)
    is Expr.Sub -> count(e.a, name) + count(e.b, name)
    is Expr.Mul -> count(e.a, name) + count(e.b, name)
    is Expr.Div -> count(e.a, name) + count(e.b, name)
    is Expr.Pow -> count(e.a, name) + count(e.b, name)
}

/** [e] with every [name] replaced by [with]. */
fun subst(e: Expr, name: String, with: Expr): Expr = when (e) {
    is Expr.Num -> e
    is Expr.Sym -> if (e.name == name) with else e
    is Expr.Neg -> Expr.Neg(subst(e.a, name, with))
    is Expr.Fn -> Expr.Fn(e.name, subst(e.a, name, with))
    is Expr.Add -> Expr.Add(subst(e.a, name, with), subst(e.b, name, with))
    is Expr.Sub -> Expr.Sub(subst(e.a, name, with), subst(e.b, name, with))
    is Expr.Mul -> Expr.Mul(subst(e.a, name, with), subst(e.b, name, with))
    is Expr.Div -> Expr.Div(subst(e.a, name, with), subst(e.b, name, with))
    is Expr.Pow -> Expr.Pow(subst(e.a, name, with), subst(e.b, name, with))
}

// ---------------------------------------------------------------- reading text

/** Reads expressions such as 2x+3, x^2-1, 3(x+1)^2, sqrt(x), √x, x², e^(2x) or f(g(x)). Angles are in radians. */
object ExprParser {
    private val functionNames = listOf(
        "asin", "acos", "atan", "sinh", "cosh", "tanh", "sqrt", "cbrt", "sin", "cos", "tan", "ln", "log", "exp", "abs",
    )
    private const val SUPER = "⁰¹²³⁴⁵⁶⁷⁸⁹⁻"

    private sealed interface T {
        data class Number(val v: Double) : T
        data class Id(val name: String) : T
        data class Fun(val name: String) : T
        data class Op(val c: Char) : T
    }

    /** [defs] are named functions in x, such as f and g, that may be called as f(…) inside the text. */
    fun parse(text: String, defs: Map<String, Expr> = emptyMap()): Expr {
        if (text.isBlank()) throw CalcException("Enter a function")
        if (text.length > 300) throw CalcException("That is too long")
        val parser = Parser(tokenize(text, defs.keys.sortedByDescending { it.length }), defs)
        val result = parser.expression()
        if (parser.peek() != null) throw CalcException("Unexpected ${parser.describe(parser.peek())}")
        return result
    }

    /** True when the next thing after [from], ignoring spaces, is an opening bracket. */
    private fun callFollows(src: String, from: Int): Boolean {
        var j = from
        while (j < src.length && src[j].isWhitespace()) j++
        return j < src.length && src[j] == '('
    }

    private fun tokenize(src: String, labels: List<String>): List<T> {
        val out = mutableListOf<T>()
        var i = 0
        while (i < src.length) {
            val c = src[i]
            when {
                c.isWhitespace() -> i++
                c.isDigit() || c == '.' -> {
                    val start = i
                    while (i < src.length && (src[i].isDigit() || src[i] == '.')) i++
                    val text = src.substring(start, i)
                    out += T.Number(text.toDoubleOrNull() ?: throw CalcException("\"$text\" is not a number"))
                }
                c == 'π' -> { out += T.Id("π"); i++ }
                c == '√' -> { out += T.Fun("sqrt"); i++ }
                c == '∛' -> { out += T.Fun("cbrt"); i++ }
                c.isLetter() -> {
                    val label = labels.firstOrNull { src.startsWith(it, i) && callFollows(src, i + it.length) }
                    val word = (functionNames + "pi").firstOrNull { src.startsWith(it, i, ignoreCase = true) }
                    when {
                        label != null -> { out += T.Id(label); i += label.length }
                        word == null -> { out += T.Id(if (c == 'X') "x" else c.toString()); i++ }
                        word == "pi" -> { out += T.Id("π"); i += 2 }
                        else -> { out += T.Fun(word.lowercase()); i += word.length }
                    }
                }
                c in SUPER -> {
                    var negative = false
                    var value = 0.0
                    while (i < src.length && src[i] in SUPER) {
                        if (src[i] == '⁻') negative = true else value = value * 10 + SUPER.indexOf(src[i])
                        i++
                    }
                    out += T.Op('^')
                    out += T.Op('(')
                    if (negative) out += T.Op('-')
                    out += T.Number(value)
                    out += T.Op(')')
                }
                else -> {
                    out += T.Op(
                        when (c) {
                            '*', '×', '·' -> '*'
                            '/', '÷' -> '/'
                            '−', '–', '-' -> '-'
                            '+', '^', '(', ')' -> c
                            '[' -> '('
                            ']' -> ')'
                            else -> throw CalcException("Unexpected \"$c\"")
                        },
                    )
                    i++
                }
            }
        }
        return out
    }

    private class Parser(val t: List<T>, val defs: Map<String, Expr>) {
        var i = 0

        fun peek(): T? = t.getOrNull(i)

        fun describe(token: T?): String = when (token) {
            null -> "end"
            is T.Number -> NumberFormat.format(token.v)
            is T.Id -> token.name
            is T.Fun -> token.name
            is T.Op -> "\"${token.c}\""
        }

        private fun isOp(c: Char) = (peek() as? T.Op)?.c == c

        private fun expect(c: Char) {
            if (!isOp(c)) throw CalcException("Expected \"$c\" but found ${describe(peek())}")
            i++
        }

        private fun startsAtom(token: T?) = token is T.Number || token is T.Id || token is T.Fun || (token is T.Op && token.c == '(')

        fun expression(): Expr {
            var left = term()
            while (true) {
                left = when {
                    isOp('+') -> { i++; Expr.Add(left, term()) }
                    isOp('-') -> { i++; Expr.Sub(left, term()) }
                    else -> return left
                }
            }
        }

        private fun term(): Expr {
            var left = unary()
            while (true) {
                left = when {
                    isOp('*') -> { i++; Expr.Mul(left, unary()) }
                    isOp('/') -> { i++; Expr.Div(left, unary()) }
                    startsAtom(peek()) -> Expr.Mul(left, power())
                    else -> return left
                }
            }
        }

        private fun unary(): Expr = when {
            isOp('-') -> { i++; Expr.Neg(unary()) }
            isOp('+') -> { i++; unary() }
            else -> power()
        }

        private fun power(): Expr {
            val base = atom()
            if (isOp('^')) {
                i++
                return Expr.Pow(base, unary())
            }
            return base
        }

        private fun atom(): Expr {
            val token = peek() ?: throw CalcException("The expression ends too soon")
            i++
            return when (token) {
                is T.Number -> Expr.Num(token.v)
                is T.Id -> {
                    val definition = defs[token.name]
                    if (definition != null && isOp('(')) {
                        i++
                        val argument = expression()
                        expect(')')
                        subst(definition, "x", argument)
                    } else {
                        Expr.Sym(token.name)
                    }
                }
                is T.Fun -> {
                    if (isOp('(')) {
                        i++
                        val argument = expression()
                        expect(')')
                        Expr.Fn(token.name, argument)
                    } else {
                        Expr.Fn(token.name, power())
                    }
                }
                is T.Op -> {
                    if (token.c != '(') throw CalcException("Unexpected ${describe(token)}")
                    val inner = expression()
                    expect(')')
                    inner
                }
            }
        }
    }
}

// ---------------------------------------------------------------- numbers

/** A number as text: whole numbers, exact small fractions such as 3/4, otherwise decimals. Minus is −. */
fun numText(v: Double): String {
    if (v.isNaN() || v.isInfinite()) return "undefined"
    val sign = if (v < 0) "−" else ""
    val size = abs(v)
    val rounded = Math.rint(size)
    val body = if (abs(size - rounded) < 1e-9 * max(1.0, size) && size < 1e12) {
        rounded.toLong().toString()
    } else {
        val f = NumberFormat.fraction(size)
        if (f != null && f.denominator in 2..1000 &&
            abs(size - f.numerator.toDouble() / f.denominator) <= 1e-12 * max(1.0, size)
        ) {
            "${f.numerator}/${f.denominator}"
        } else {
            NumberFormat.format(size, 10)
        }
    }
    return if (body == "0") "0" else sign + body
}

/** Is [v] a whole number or a small exact fraction, so folding it loses nothing? */
internal fun isNice(v: Double): Boolean {
    if (!v.isFinite()) return false
    val size = abs(v)
    if (abs(size - Math.rint(size)) < 1e-12 * max(1.0, size)) return true
    val f = NumberFormat.fraction(size) ?: return false
    return f.denominator <= 100 && abs(size - f.numerator.toDouble() / f.denominator) <= 1e-12 * max(1.0, size)
}

// ---------------------------------------------------------------- evaluating

private fun apply(name: String, v: Double): Double = when (name) {
    "sin" -> kotlin.math.sin(v)
    "cos" -> kotlin.math.cos(v)
    "tan" -> kotlin.math.tan(v)
    "asin" -> kotlin.math.asin(v)
    "acos" -> kotlin.math.acos(v)
    "atan" -> kotlin.math.atan(v)
    "sinh" -> kotlin.math.sinh(v)
    "cosh" -> kotlin.math.cosh(v)
    "tanh" -> kotlin.math.tanh(v)
    "ln" -> kotlin.math.ln(v)
    "log" -> kotlin.math.log10(v)
    "sqrt" -> kotlin.math.sqrt(v)
    "cbrt" -> Math.cbrt(v)
    "abs" -> abs(v)
    "exp" -> kotlin.math.exp(v)
    "±" -> v
    else -> throw CalcException("Unknown function $name")
}

/** The value of [e] with the given letters; throws if the result is not a real number. */
fun eval(e: Expr, vars: Map<String, Double> = emptyMap()): Double {
    val v = when (e) {
        is Expr.Num -> e.v
        is Expr.Sym -> when (e.name) {
            "π" -> PI
            "e" -> Math.E
            else -> vars[e.name] ?: throw CalcException("Unknown letter ${e.name}")
        }
        is Expr.Neg -> -eval(e.a, vars)
        is Expr.Add -> eval(e.a, vars) + eval(e.b, vars)
        is Expr.Sub -> eval(e.a, vars) - eval(e.b, vars)
        is Expr.Mul -> eval(e.a, vars) * eval(e.b, vars)
        is Expr.Div -> {
            val d = eval(e.b, vars)
            if (d == 0.0) throw CalcException("Undefined: division by zero")
            eval(e.a, vars) / d
        }
        is Expr.Pow -> Math.pow(eval(e.a, vars), eval(e.b, vars))
        is Expr.Fn -> apply(e.name, eval(e.a, vars))
    }
    if (v.isNaN()) throw CalcException("Undefined: not a real number")
    if (v.isInfinite()) throw CalcException("Undefined: too large")
    return v
}

/** Every reading of an expression that holds ± (each ± becomes + or −). */
fun expandPlusMinus(e: Expr): List<Expr> = when (e) {
    is Expr.Num, is Expr.Sym -> listOf(e)
    is Expr.Neg -> expandPlusMinus(e.a).map { Expr.Neg(it) }
    is Expr.Fn -> if (e.name == "±") {
        expandPlusMinus(e.a).flatMap { listOf(it, Expr.Neg(it)) }
    } else {
        expandPlusMinus(e.a).map { Expr.Fn(e.name, it) }
    }
    is Expr.Add -> pairs(e.a, e.b) { a, b -> Expr.Add(a, b) }
    is Expr.Sub -> pairs(e.a, e.b) { a, b -> Expr.Sub(a, b) }
    is Expr.Mul -> pairs(e.a, e.b) { a, b -> Expr.Mul(a, b) }
    is Expr.Div -> pairs(e.a, e.b) { a, b -> Expr.Div(a, b) }
    is Expr.Pow -> pairs(e.a, e.b) { a, b -> Expr.Pow(a, b) }
}

private fun pairs(a: Expr, b: Expr, make: (Expr, Expr) -> Expr): List<Expr> =
    expandPlusMinus(a).flatMap { x -> expandPlusMinus(b).map { y -> make(x, y) } }

// ---------------------------------------------------------------- tidying

private fun isNum(e: Expr, v: Double) = e is Expr.Num && e.v == v

/** Folds numbers and drops needless 0, 1 and double signs. Irrational results such as √2 stay as they are. */
fun simplify(e: Expr): Expr = when (e) {
    is Expr.Num, is Expr.Sym -> e
    is Expr.Neg -> simplify(e.a).let { a ->
        when {
            a is Expr.Num -> num(-a.v)
            a is Expr.Neg -> a.a
            else -> Expr.Neg(a)
        }
    }
    is Expr.Add -> {
        val a = simplify(e.a)
        val b = simplify(e.b)
        when {
            a is Expr.Num && b is Expr.Num -> num(a.v + b.v)
            isNum(a, 0.0) -> b
            isNum(b, 0.0) -> a
            b is Expr.Neg -> Expr.Sub(a, b.a)
            b is Expr.Num && b.v < 0 -> Expr.Sub(a, num(-b.v))
            else -> Expr.Add(a, b)
        }
    }
    is Expr.Sub -> {
        val a = simplify(e.a)
        val b = simplify(e.b)
        when {
            a is Expr.Num && b is Expr.Num -> num(a.v - b.v)
            isNum(b, 0.0) -> a
            isNum(a, 0.0) -> simplify(Expr.Neg(b))
            b is Expr.Neg -> Expr.Add(a, b.a)
            b is Expr.Num && b.v < 0 -> Expr.Add(a, num(-b.v))
            else -> Expr.Sub(a, b)
        }
    }
    is Expr.Mul -> {
        val a = simplify(e.a)
        val b = simplify(e.b)
        when {
            a is Expr.Num && b is Expr.Num -> num(a.v * b.v)
            isNum(a, 0.0) || isNum(b, 0.0) -> num(0.0)
            isNum(a, 1.0) -> b
            isNum(b, 1.0) -> a
            isNum(a, -1.0) -> simplify(Expr.Neg(b))
            isNum(b, -1.0) -> simplify(Expr.Neg(a))
            else -> Expr.Mul(a, b)
        }
    }
    is Expr.Div -> {
        val a = simplify(e.a)
        val b = simplify(e.b)
        when {
            a is Expr.Num && b is Expr.Num && b.v != 0.0 -> num(a.v / b.v)
            isNum(b, 1.0) -> a
            isNum(a, 0.0) && !isNum(b, 0.0) -> num(0.0)
            else -> Expr.Div(a, b)
        }
    }
    is Expr.Pow -> {
        val a = simplify(e.a)
        val b = simplify(e.b)
        val folded = if (a is Expr.Num && b is Expr.Num) Math.pow(a.v, b.v) else Double.NaN
        when {
            isNice(folded) -> num(folded)
            isNum(b, 1.0) -> a
            isNum(b, 0.0) -> num(1.0)
            else -> Expr.Pow(a, b)
        }
    }
    is Expr.Fn -> {
        val a = simplify(e.a)
        val folded = if (a is Expr.Num && e.name != "±") try { apply(e.name, a.v) } catch (_: CalcException) { Double.NaN } else Double.NaN
        if (isNice(folded)) num(folded) else Expr.Fn(e.name, a)
    }
}

/** One round of working out: every operation whose parts are already numbers becomes a number. */
fun foldOnce(e: Expr): Expr = when (e) {
    is Expr.Num, is Expr.Sym -> e
    is Expr.Neg -> if (e.a is Expr.Num) num(-e.a.v) else Expr.Neg(foldOnce(e.a))
    is Expr.Fn -> if (e.a is Expr.Num) num(eval(e)) else Expr.Fn(e.name, foldOnce(e.a))
    is Expr.Add -> binary(e, e.a, e.b) { a, b -> Expr.Add(a, b) }
    is Expr.Sub -> binary(e, e.a, e.b) { a, b -> Expr.Sub(a, b) }
    is Expr.Mul -> binary(e, e.a, e.b) { a, b -> Expr.Mul(a, b) }
    is Expr.Div -> binary(e, e.a, e.b) { a, b -> Expr.Div(a, b) }
    is Expr.Pow -> binary(e, e.a, e.b) { a, b -> Expr.Pow(a, b) }
}

private fun binary(whole: Expr, a: Expr, b: Expr, make: (Expr, Expr) -> Expr): Expr =
    if (a is Expr.Num && b is Expr.Num) num(eval(whole)) else make(foldOnce(a), foldOnce(b))

// ---------------------------------------------------------------- showing

private const val SUPERSCRIPT = "⁰¹²³⁴⁵⁶⁷⁸⁹"

private fun isNegative(e: Expr) = e is Expr.Neg || (e is Expr.Num && e.v < 0)

private fun precedence(e: Expr): Int = when (e) {
    is Expr.Add, is Expr.Sub -> 1
    is Expr.Mul, is Expr.Div -> 2
    is Expr.Neg -> 3
    is Expr.Num -> if (e.v < 0) 3 else if (numText(e.v).contains('/')) 2 else 6
    is Expr.Pow -> 4
    is Expr.Sym, is Expr.Fn -> 6
}

private fun shown(e: Expr, min: Int): String {
    val s = raw(e)
    return if (precedence(e) < min) "($s)" else s
}

private fun superscript(n: Long): String =
    (if (n < 0) "⁻" else "") + abs(n).toString().map { SUPERSCRIPT[it - '0'] }.joinToString("")

private fun raw(e: Expr): String = when (e) {
    is Expr.Num -> numText(e.v)
    is Expr.Sym -> e.name
    is Expr.Neg -> "−" + if (isNegative(e.a)) "(${raw(e.a)})" else shown(e.a, 2)
    is Expr.Add -> {
        val right = when {
            e.b is Expr.Neg -> " − " + shown(e.b.a, 2)
            e.b is Expr.Num && e.b.v < 0 -> " − " + numText(-e.b.v)
            else -> " + " + shown(e.b, 1)
        }
        shown(e.a, 1) + right
    }
    is Expr.Sub -> shown(e.a, 1) + " − " + (if (isNegative(e.b)) "(${raw(e.b)})" else shown(e.b, 2))
    is Expr.Mul -> product(e)
    is Expr.Div -> {
        val bottom = if (isNegative(e.b)) "(${raw(e.b)})" else shown(e.b, 4)
        shown(e.a, 2) + " / " + bottom
    }
    is Expr.Pow -> power(e)
    is Expr.Fn -> function(e)
}

private fun product(e: Expr.Mul): String {
    if (isNum(e.a, -1.0)) return "−" + shown(e.b, 2).let { if (isNegative(e.b)) "($it)" else it }
    val left = shown(e.a, 2).let { if (e.a is Expr.Num && it.contains('/')) "($it)" else it }
    val right = if (isNegative(e.b) || e.b is Expr.Div) "(${raw(e.b)})" else shown(e.b, 2)
    val c = right.first()
    val implicit = c.isLetter() || c == '(' || c == '√' || c == '∛' || c == '|' || c == 'π'
    return if (implicit) left + right else "$left × $right"
}

private fun power(e: Expr.Pow): String {
    if (e.b is Expr.Num && e.b.v == 0.5) return function(Expr.Fn("sqrt", e.a))
    val base = shown(e.a, 5)
    val b = e.b
    if (b is Expr.Num && b.v == Math.rint(b.v) && abs(b.v) <= 99) return base + superscript(b.v.toLong())
    val exponent = shown(b, 6).let { if (precedence(b) >= 6 && !it.contains(' ')) it else "(${raw(b)})" }
    return "$base^$exponent"
}

private fun function(e: Expr.Fn): String {
    val inner = raw(e.a)
    val simple = precedence(e.a) >= 6 && !inner.contains(' ') && (e.a is Expr.Sym || e.a is Expr.Num)
    return when (e.name) {
        "sqrt" -> if (simple) "√$inner" else "√($inner)"
        "cbrt" -> if (simple) "∛$inner" else "∛($inner)"
        "abs" -> "|$inner|"
        "exp" -> if (simple) "e^$inner" else "e^($inner)"
        "±" -> "±" + shown(e.a, 2)
        "asin" -> "sin⁻¹($inner)"
        "acos" -> "cos⁻¹($inner)"
        "atan" -> "tan⁻¹($inner)"
        else -> "${e.name}($inner)"
    }
}

/** The expression as readable text, such as 3x² − 2x + 1 or (x − 2) / 3. */
fun show(e: Expr): String = raw(e)

// ---------------------------------------------------------------- polynomials

/** A polynomial in x, kept as its coefficients from the constant term up. */
class Poly(coefficients: List<Double>) {
    val c: List<Double> = coefficients.dropLastWhile { abs(it) < 1e-12 }.ifEmpty { listOf(0.0) }
    val degree get() = c.lastIndex
    val isZero get() = c.size == 1 && c[0] == 0.0

    operator fun plus(o: Poly) = Poly(List(max(c.size, o.c.size)) { c.getOrElse(it) { 0.0 } + o.c.getOrElse(it) { 0.0 } })
    operator fun minus(o: Poly) = Poly(List(max(c.size, o.c.size)) { c.getOrElse(it) { 0.0 } - o.c.getOrElse(it) { 0.0 } })
    operator fun times(o: Poly): Poly {
        val out = MutableList(c.size + o.c.size - 1) { 0.0 }
        c.forEachIndexed { i, a -> o.c.forEachIndexed { j, b -> out[i + j] += a * b } }
        return Poly(out)
    }
    fun scale(k: Double) = Poly(c.map { it * k })

    fun at(x: Double): Double = c.foldRight(0.0) { a, acc -> acc * x + a }

    /** The coefficients from the highest power down, as the polynomial solvers want them. */
    fun descending(): List<Double> = c.reversed()

    /** Divides by (x − root) and gives the quotient, using synthetic division. */
    fun dividedByRoot(root: Double): Poly {
        val high = descending()
        val out = mutableListOf(high[0])
        for (k in 1 until high.size - 1) out += high[k] + out.last() * root
        return Poly(out.reversed())
    }

    /** As an expression with the highest power first, such as 2x² − 3x + 1, in the letter [v]. */
    fun toExpr(v: String = "x"): Expr {
        val letter = Expr.Sym(v)
        var result: Expr? = null
        for (i in c.indices.reversed()) {
            val a = c[i]
            if (abs(a) < 1e-12) continue
            val size = abs(a)
            val power: Expr = if (i == 1) letter else Expr.Pow(letter, num(i.toDouble()))
            val body: Expr = when {
                i == 0 -> num(size)
                size == 1.0 -> power
                else -> Expr.Mul(num(size), power)
            }
            result = when {
                result == null -> if (a < 0) Expr.Neg(body) else body
                a < 0 -> Expr.Sub(result, body)
                else -> Expr.Add(result, body)
            }
        }
        return result ?: num(0.0)
    }
}

/** [e] as a polynomial in [v], or null if it is not one (letters other than [v], division by x, roots, π …). */
fun toPoly(e: Expr, v: String = "x"): Poly? = when (e) {
    is Expr.Num -> Poly(listOf(e.v))
    is Expr.Sym -> if (e.name == v) Poly(listOf(0.0, 1.0)) else null
    is Expr.Neg -> toPoly(e.a, v)?.scale(-1.0)
    is Expr.Add -> toPoly(e.a, v)?.let { a -> toPoly(e.b, v)?.let { b -> a + b } }
    is Expr.Sub -> toPoly(e.a, v)?.let { a -> toPoly(e.b, v)?.let { b -> a - b } }
    is Expr.Mul -> toPoly(e.a, v)?.let { a -> toPoly(e.b, v)?.let { b -> a * b } }
    is Expr.Div -> toPoly(e.a, v)?.let { a ->
        toPoly(e.b, v)?.takeIf { it.degree == 0 && !it.isZero }?.let { b -> a.scale(1.0 / b.c[0]) }
    }
    is Expr.Pow -> {
        val n = (e.b as? Expr.Num)?.v
        val base = toPoly(e.a, v)
        if (n == null || base == null || n != Math.rint(n) || n < 0 || n > 20) {
            null
        } else {
            var result = Poly(listOf(1.0))
            repeat(n.toInt()) { result = result * base }
            result
        }
    }
    is Expr.Fn -> null
}
