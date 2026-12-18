package com.offline.calculator.engine

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.*
import kotlin.random.Random

enum class AngleMode(
    /** How many of this unit make one radian. */
    val perRadian: Double,
) { DEG(180.0 / Math.PI), RAD(1.0), GRA(200.0 / Math.PI) }

class CalcException(message: String) : Exception(message)

/** Values available while an expression is evaluated. */
data class EvalContext(
    val angle: AngleMode = AngleMode.RAD,
    val x: Double? = null,
    val ans: Double? = null,
    /** Stored memories A–F, X, Y and M. An unset memory reads as 0. */
    val variables: Map<Char, Double> = emptyMap(),
    /** Memories stored under a name the user typed. */
    val named: Map<String, Double> = emptyMap(),
    /** Values a function wants stored afterwards (Pol and Rec write X and Y). */
    val outputs: MutableMap<Char, Double> = mutableMapOf(),
    val random: Random = Random.Default,
    /** Shared limit on repeated evaluations, so ∫ and Σ can never freeze the app. */
    val budget: Budget = Budget(),
)

class Budget(private var left: Int = 2_000_000) {
    fun spend() {
        if (--left < 0) throw CalcException("Calculation is too complex")
    }
}

/** A parsed expression. Parse once, evaluate many times (used by the graph). */
class Expression(
    /** Memories the text refers to, used by CALC to ask for values. */
    val variables: Set<Char>,
    private val body: (EvalContext) -> Double,
    /** Letters from the set given to [ExpressionParser.parse] that the text uses, such as a or b. */
    val letters: Set<Char> = emptySet(),
) {
    fun eval(context: EvalContext): Double = body(context)
}

/** Recursive descent parser. Precedence, low to high: + −, × ÷ mod, nCr nPr, unary −, ^, ! % */
object ExpressionParser {
    private const val MAX_LENGTH = 1000
    const val VARIABLES = "ABCDEFXYM"

    private val functions: Map<String, (Double, AngleMode) -> Double> = mapOf(
        "sin" to { v, m -> snap(sin(toRadians(v, m))) },
        "cos" to { v, m -> snap(cos(toRadians(v, m))) },
        "tan" to { v, m -> tangent(toRadians(v, m)) },
        "asin" to { v, m -> fromRadians(asin(v), m) },
        "acos" to { v, m -> fromRadians(acos(v), m) },
        "atan" to { v, m -> fromRadians(atan(v), m) },
        "sinh" to { v, _ -> sinh(v) },
        "cosh" to { v, _ -> cosh(v) },
        "tanh" to { v, _ -> tanh(v) },
        "asinh" to { v, _ -> asinh(v) },
        "acosh" to { v, _ -> acosh(v) },
        "atanh" to { v, _ -> atanh(v) },
        "ln" to { v, _ -> ln(v) },
        "log" to { v, _ -> log10(v) },
        "sqrt" to { v, _ -> sqrt(v) },
        "cbrt" to { v, _ -> Math.cbrt(v) },
        "abs" to { v, _ -> abs(v) },
        "exp" to { v, _ -> exp(v) },
        "rnd" to { v, _ -> BigDecimal(v).round(MathContext(10)).toDouble() },
        // "This value is in degrees / radians / gradians": convert to the current unit.
        "deg" to { v, m -> fromRadians(v * PI / 180.0, m) },
        "rad" to { v, m -> fromRadians(v, m) },
        "gra" to { v, m -> fromRadians(v * PI / 200.0, m) },
    )

    /** Functions taking several comma separated values. */
    private val multi = mapOf(
        "root" to 2, "logb" to 2, "integ" to 3, "sigma" to 3, "deriv" to 2,
        "pol" to 2, "rec" to 2, "ranint" to 2,
    )

    private val words = (functions.keys + multi.keys + listOf("mod", "ncr", "npr", "ans", "ran#", "pi", "e", "x"))
        .sortedByDescending { it.length }

    private sealed interface Token {
        data class Number(val value: Double) : Token
        data class Word(val name: String) : Token
        data class Symbol(val char: Char) : Token
        data class Variable(val name: Char) : Token
        data class Named(val name: String, val letter: Boolean = false) : Token
    }

    private class Node(val isPercent: Boolean = false, val eval: (EvalContext) -> Double) {
        fun isolated() = if (isPercent) Node(false, eval) else this
    }

    /** [letters] are single characters that stand for named values, such as graph sliders. */
    fun parse(source: String, letters: Set<Char> = emptySet()): Expression {
        if (source.isBlank()) throw CalcException("Enter an expression")
        if (source.length > MAX_LENGTH) throw CalcException("Expression is too long")
        val parser = Parser(tokenize(source, letters))
        val root = parser.expression()
        parser.expectEnd()
        return Expression(parser.used, { context -> root.eval(context) }, parser.usedLetters)
    }

    /** Parses and evaluates, rejecting results that are not finite numbers. */
    fun evaluate(source: String, context: EvalContext = EvalContext()): Double {
        val value = parse(source).eval(context)
        if (value.isNaN()) throw CalcException("Undefined")
        if (value.isInfinite()) throw CalcException("Result is too large or divides by zero")
        return value
    }

    private fun tokenize(source: String, letters: Set<Char>): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < source.length) {
            val c = source[i]
            when {
                c.isWhitespace() -> i++
                c.isAsciiDigit() || c == '.' -> {
                    val start = i
                    while (i < source.length && (source[i].isAsciiDigit() || source[i] == '.')) i++
                    // Upper-case E followed by digits is scientific notation; lower-case e is the constant.
                    if (i < source.length && source[i] == 'E') {
                        var j = i + 1
                        if (j < source.length && source[j] in "+-−") j++
                        if (j < source.length && source[j].isAsciiDigit()) {
                            i = j
                            while (i < source.length && source[i].isAsciiDigit()) i++
                        }
                    }
                    val text = source.substring(start, i).replace('−', '-')
                    var value = text.toDoubleOrNull() ?: throw CalcException("Invalid number: $text")
                    // 12°30°15° is degrees, minutes and seconds.
                    if (i < source.length && source[i] == '°') {
                        i++
                        var divisor = 60.0
                        while (divisor <= 3600.0) {
                            var j = i
                            while (j < source.length && (source[j].isAsciiDigit() || source[j] == '.')) j++
                            if (j == i || j >= source.length || source[j] != '°') break
                            value += (source.substring(i, j).toDoubleOrNull()
                                ?: throw CalcException("Invalid number")) / divisor
                            divisor *= 60.0
                            i = j + 1
                        }
                    }
                    tokens += Token.Number(value)
                }
                // A slider letter, unless it begins a function name such as "sin".
                c in letters && words.none { it.length > 1 && source.startsWith(it, i, ignoreCase = true) } -> {
                    tokens += Token.Named(c.toString(), letter = true)
                    i++
                }
                // «name» is a memory the user named; RCL writes it this way so it never clashes with a function.
                c == '«' -> {
                    val end = source.indexOf('»', i)
                    if (end < 0) throw CalcException("Unexpected \"$c\"")
                    tokens += Token.Named(source.substring(i + 1, end))
                    i = end + 1
                }
                c == 'π' -> { tokens += Token.Word("pi"); i++ }
                c.isLetter() -> {
                    // A capital A–F, X, Y or M is a memory unless it starts a longer name such as "Cos".
                    val variable = c in VARIABLES
                    val word = words.firstOrNull {
                        (!variable || it.length > 1) && source.startsWith(it, i, ignoreCase = true)
                    }
                    if (word != null) {
                        tokens += Token.Word(word)
                        i += word.length
                    } else if (variable) {
                        tokens += Token.Variable(c)
                        i++
                    } else {
                        throw CalcException("Unknown name at \"${source.substring(i).take(8)}\"")
                    }
                }
                else -> {
                    val symbol = when (c) {
                        '*', '·' -> '×'
                        '/' -> '÷'
                        '-', '–' -> '−'
                        '+', '−', '×', '÷', '^', '!', '%', '(', ')', '√', ',' -> c
                        else -> throw CalcException("Unexpected \"$c\"")
                    }
                    tokens += Token.Symbol(symbol)
                    i++
                }
            }
        }
        return tokens
    }

    private fun Char.isAsciiDigit() = this in '0'..'9'

    private class Parser(private val tokens: List<Token>) {
        private var position = 0
        private var depth = 0
        val used = mutableSetOf<Char>()
        val usedLetters = mutableSetOf<Char>()
        /** Greater than 0 while inside ∫, Σ or d/dx, where X is the running value. */
        private var bound = 0

        private fun peek(): Token? = tokens.getOrNull(position)
        private fun isSymbol(char: Char) = (peek() as? Token.Symbol)?.char == char
        private fun isWord(name: String) = (peek() as? Token.Word)?.name == name
        private fun take(char: Char): Boolean = isSymbol(char).also { if (it) position++ }

        fun expectEnd() {
            if (position < tokens.size) throw CalcException("Check the expression")
        }

        fun expression(): Node {
            var left = term()
            while (true) {
                val sign = when {
                    take('+') -> 1.0
                    take('−') -> -1.0
                    else -> return left
                }
                val right = term()
                val a = left
                // "200 + 10%" adds ten percent of 200, like a pocket calculator.
                left = if (right.isPercent) {
                    Node { val v = a.eval(it); v + sign * v * right.eval(it) }
                } else {
                    Node { a.eval(it) + sign * right.eval(it) }
                }
            }
        }

        private fun term(): Node {
            var left = choose()
            while (true) {
                val a = left
                left = when {
                    take('×') -> choose().let { b -> Node { a.eval(it) * b.eval(it) } }
                    take('÷') -> choose().let { b -> Node { a.eval(it) / b.eval(it) } }
                    isWord("mod") -> {
                        position++
                        val b = choose()
                        Node { a.eval(it).mod(b.eval(it)) }
                    }
                    startsImplicitFactor() -> choose().let { b -> Node { a.eval(it) * b.eval(it) } }
                    else -> return left
                }
            }
        }

        private fun startsImplicitFactor(): Boolean = when (val token = peek()) {
            is Token.Number -> false
            is Token.Word -> token.name !in setOf("mod", "ncr", "npr")
            is Token.Variable, is Token.Named -> true
            is Token.Symbol -> token.char == '(' || token.char == '√'
            null -> false
        }

        private fun choose(): Node {
            var left = unary()
            while (isWord("ncr") || isWord("npr")) {
                val permutations = isWord("npr")
                position++
                val a = left
                val b = unary()
                left = Node { combinatorics(a.eval(it), b.eval(it), permutations) }
            }
            return left
        }

        private fun unary(): Node {
            if (++depth > 100) throw CalcException("Expression is too deeply nested")
            val node = when {
                take('−') -> unary().let { a -> Node(a.isPercent) { -a.eval(it) } }
                take('+') -> unary()
                else -> power()
            }
            depth--
            return node
        }

        private fun power(): Node {
            val base = postfix()
            if (!take('^')) return base
            val exponent = unary() // right associative, allows 2^−1
            return Node { base.eval(it).pow(exponent.eval(it)) }
        }

        private fun postfix(): Node {
            var node = primary()
            while (true) {
                val a = node
                node = when {
                    take('!') -> Node { factorial(a.eval(it)) }
                    take('%') -> Node(isPercent = true) { a.eval(it) / 100.0 }
                    else -> return node
                }
            }
        }

        private fun primary(): Node {
            val token = peek() ?: throw CalcException("Expression is incomplete")
            position++
            return when (token) {
                is Token.Number -> Node { token.value }
                is Token.Symbol -> when (token.char) {
                    '(' -> group()
                    '√' -> unary().let { a -> Node { sqrt(a.eval(it)) } }
                    else -> throw CalcException("Check the expression")
                }
                is Token.Word -> word(token.name)
                is Token.Variable -> variable(token.name)
                is Token.Named -> {
                    if (token.letter) usedLetters += token.name[0]
                    Node { context ->
                        context.named[token.name] ?: throw CalcException("Nothing is stored as ${token.name}")
                    }
                }
            }
        }

        private fun variable(name: Char): Node {
            if (name != 'X' || bound == 0) used += name
            return Node { context ->
                // In a graph, integral or sum, X follows the running value.
                (if (name == 'X') context.x else null) ?: context.variables[name] ?: 0.0
            }
        }

        private fun arguments(name: String, count: Int): Node {
            if (!take('(')) throw CalcException("Put ( after $name")
            if (++depth > 100) throw CalcException("Expression is too deeply nested")
            val binds = name == "integ" || name == "sigma" || name == "deriv"
            val args = List(count) { index ->
                if (index > 0 && !take(',')) throw CalcException("$name needs $count values")
                if (binds && index == 0) bound++
                val argument = expression()
                if (binds && index == 0) bound--
                argument
            }
            if (!take(')') && position < tokens.size) throw CalcException("Missing )")
            depth--
            val a = args[0]
            val b = args[1]
            fun at(context: EvalContext): (Double) -> Double = { t ->
                context.budget.spend()
                a.eval(context.copy(x = t))
            }
            return when (name) {
                "integ" -> Node { Numerics.integrate(b.eval(it), args[2].eval(it), at(it)) }
                "sigma" -> Node { Numerics.sum(b.eval(it), args[2].eval(it), at(it)) }
                "deriv" -> Node { Numerics.derivative(b.eval(it), at(it)) }
                "root" -> Node { nthRoot(a.eval(it), b.eval(it)) }
                "logb" -> Node {
                    val base = a.eval(it)
                    if (base <= 0 || base == 1.0) Double.NaN else ln(b.eval(it)) / ln(base)
                }
                "pol" -> Node {
                    val x = a.eval(it)
                    val y = b.eval(it)
                    val r = hypot(x, y)
                    it.outputs['X'] = r
                    it.outputs['Y'] = fromRadians(atan2(y, x), it.angle)
                    r
                }
                "rec" -> Node {
                    val r = a.eval(it)
                    val angle = toRadians(b.eval(it), it.angle)
                    val x = snap(r * cos(angle))
                    it.outputs['X'] = x
                    it.outputs['Y'] = snap(r * sin(angle))
                    x
                }
                else -> Node {
                    val low = a.eval(it)
                    val high = b.eval(it)
                    if (low != floor(low) || high != floor(high) || low > high || high - low > 1e9) {
                        throw CalcException("RanInt needs two whole numbers, low then high")
                    }
                    low + it.random.nextInt((high - low).toInt() + 1)
                }
            }
        }

        /** Reads the inside of a bracket. A missing ")" at the very end is allowed. */
        private fun group(): Node {
            if (++depth > 100) throw CalcException("Expression is too deeply nested")
            val inner = expression()
            if (!take(')') && position < tokens.size) throw CalcException("Missing )")
            depth--
            return inner.isolated()
        }

        private fun word(name: String): Node {
            val function = functions[name]
            if (function != null) {
                if (!take('(')) throw CalcException("Put ( after $name")
                val argument = group()
                return Node { function(argument.eval(it), it.angle) }
            }
            multi[name]?.let { return arguments(name, it) }
            return when (name) {
                "ran#" -> Node { it.random.nextInt(1000) / 1000.0 }
                "pi" -> Node { PI }
                "e" -> Node { E }
                "x" -> Node { it.x ?: throw CalcException("x is for graphs, ∫ and Σ. Use × to multiply") }
                "ans" -> Node { it.ans ?: throw CalcException("No previous answer yet") }
                else -> throw CalcException("Check the expression")
            }
        }
    }

    private fun toRadians(value: Double, mode: AngleMode) = when (mode) {
        AngleMode.DEG -> value * PI / 180.0
        AngleMode.GRA -> value * PI / 200.0
        AngleMode.RAD -> value
    }

    private fun fromRadians(value: Double, mode: AngleMode) = when (mode) {
        AngleMode.DEG -> value * 180.0 / PI
        AngleMode.GRA -> value * 200.0 / PI
        AngleMode.RAD -> value
    }

    private fun nthRoot(n: Double, value: Double): Double {
        if (n == 0.0) return Double.NaN
        // Odd roots of negative numbers are real.
        return if (value < 0 && n == floor(n) && n.mod(2.0) == 1.0) -(-value).pow(1 / n) else value.pow(1 / n)
    }

    /** Removes floating point noise such as sin(π) = 1.2e-16. */
    private fun snap(value: Double) = if (abs(value) < 1e-15) 0.0 else value

    private fun tangent(radians: Double): Double =
        if (abs(cos(radians)) < 1e-15) Double.NaN else snap(tan(radians))

    private fun factorial(value: Double): Double {
        if (value < 0 || value != floor(value)) throw CalcException("! needs a whole number of 0 or more")
        if (value > 170) throw CalcException("Result is too large")
        var result = 1.0
        for (i in 2..value.toInt()) result *= i
        return result
    }

    private fun combinatorics(n: Double, r: Double, permutations: Boolean): Double {
        if (n < 0 || r < 0 || n != floor(n) || r != floor(r) || r > n) {
            throw CalcException("nCr and nPr need whole numbers with r ≤ n")
        }
        val count = if (permutations) r else min(r, n - r)
        if (count > 10_000) throw CalcException("Result is too large")
        var result = 1.0
        for (i in 1..count.toInt()) {
            result *= if (permutations) n - count + i else (n - count + i) / i
            if (result.isInfinite()) break
        }
        return if (result < 1e15) round(result) else result
    }
}
