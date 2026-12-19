package com.offline.calculator.functions

import com.offline.calculator.engine.CalcException
import kotlin.math.abs

private val RESERVED = setOf("x", "π", "e")

/** The letters in [e] other than x, π and e: numbers that are not known (yet). In alphabetical order. */
fun freeLetters(e: Expr): List<String> {
    val found = sortedSetOf<String>()
    fun walk(n: Expr) {
        when (n) {
            is Expr.Num -> Unit
            is Expr.Sym -> if (n.name !in RESERVED) found += n.name
            is Expr.Neg -> walk(n.a)
            is Expr.Fn -> walk(n.a)
            is Expr.Add -> { walk(n.a); walk(n.b) }
            is Expr.Sub -> { walk(n.a); walk(n.b) }
            is Expr.Mul -> { walk(n.a); walk(n.b) }
            is Expr.Div -> { walk(n.a); walk(n.b) }
            is Expr.Pow -> { walk(n.a); walk(n.b) }
        }
    }
    walk(e)
    return found.toList()
}

/** [e] with every letter that has a stored value in [values] replaced by that number. */
fun bindLetters(e: Expr, values: Map<String, Double>): Expr = when (e) {
    is Expr.Num -> e
    is Expr.Sym -> if (e.name in RESERVED) e else values[e.name]?.let { Expr.Num(it) } ?: e
    is Expr.Neg -> Expr.Neg(bindLetters(e.a, values))
    is Expr.Fn -> Expr.Fn(e.name, bindLetters(e.a, values))
    is Expr.Add -> Expr.Add(bindLetters(e.a, values), bindLetters(e.b, values))
    is Expr.Sub -> Expr.Sub(bindLetters(e.a, values), bindLetters(e.b, values))
    is Expr.Mul -> Expr.Mul(bindLetters(e.a, values), bindLetters(e.b, values))
    is Expr.Div -> Expr.Div(bindLetters(e.a, values), bindLetters(e.b, values))
    is Expr.Pow -> Expr.Pow(bindLetters(e.a, values), bindLetters(e.b, values))
}

/** A product of letters with their powers, such as a²b, kept in alphabetical order. */
internal class Mono private constructor(val powers: List<Pair<String, Int>>) : Comparable<Mono> {
    val degree get() = powers.sumOf { it.second }

    fun power(name: String) = powers.firstOrNull { it.first == name }?.second ?: 0

    operator fun times(o: Mono): Mono {
        val merged = sortedMapOf<String, Int>()
        (powers + o.powers).forEach { (n, p) -> merged[n] = (merged[n] ?: 0) + p }
        return Mono(merged.map { it.key to it.value })
    }

    fun without(name: String) = Mono(powers.filter { it.first != name })

    override fun compareTo(other: Mono) = key().compareTo(other.key())
    private fun key() = powers.joinToString(",") { "${it.first}${it.second}" }
    override fun equals(other: Any?) = other is Mono && other.powers == powers
    override fun hashCode() = powers.hashCode()

    companion object {
        val ONE = Mono(emptyList())
        fun of(name: String, power: Int = 1) = Mono(listOf(name to power))
    }
}

/** A polynomial in any number of letters, such as a² + 2ab + b² − 3x. Used to tidy up answers that keep letters. */
internal class MPoly(terms: Map<Mono, Double>) {
    val terms: Map<Mono, Double> = terms.filterValues { abs(it) > 1e-12 }

    operator fun plus(o: MPoly): MPoly {
        val out = terms.toMutableMap()
        o.terms.forEach { (m, c) -> out[m] = (out[m] ?: 0.0) + c }
        return MPoly(out)
    }

    fun scale(k: Double) = MPoly(terms.mapValues { it.value * k })
    operator fun minus(o: MPoly) = this + o.scale(-1.0)

    operator fun times(o: MPoly): MPoly {
        val out = mutableMapOf<Mono, Double>()
        terms.forEach { (m, c) -> o.terms.forEach { (n, d) -> (m * n).let { k -> out[k] = (out[k] ?: 0.0) + c * d } } }
        return MPoly(out)
    }

    fun pow(n: Int): MPoly {
        var result = constant(1.0)
        repeat(n) { result = result * this }
        return result
    }

    val constantValue: Double? get() = if (terms.isEmpty()) 0.0 else terms[Mono.ONE]?.takeIf { terms.size == 1 }

    /** The parts that go with each power of [v]: a·x² + b·x + c gives {2: a, 1: b, 0: c}. */
    fun coefficientsIn(v: String): Map<Int, MPoly> {
        val out = mutableMapOf<Int, MPoly>()
        terms.forEach { (m, c) ->
            val power = m.power(v)
            out[power] = (out[power] ?: MPoly(emptyMap())) + MPoly(mapOf(m.without(v) to c))
        }
        return out.filterValues { it.terms.isNotEmpty() }
    }

    /** As an expression with the highest power of [main] first, then the most letters, such as 3ax² − b. */
    fun toExpr(main: String = "x"): Expr {
        if (terms.isEmpty()) return Expr.Num(0.0)
        val order = terms.entries.sortedWith(
            compareByDescending<Map.Entry<Mono, Double>> { it.key.power(main) }.thenByDescending { it.key.degree }.thenBy { it.key },
        )
        var result: Expr? = null
        for ((mono, c) in order) {
            val size = abs(c)
            val factors = mono.powers.map { (n, p) -> if (p == 1) Expr.Sym(n) else Expr.Pow(Expr.Sym(n), Expr.Num(p.toDouble())) }
            val letters = factors.reduceOrNull { a, b -> Expr.Mul(a, b) }
            val body: Expr = when {
                letters == null -> Expr.Num(size)
                size == 1.0 -> letters
                else -> Expr.Mul(Expr.Num(size), letters)
            }
            result = when {
                result == null -> if (c < 0) Expr.Neg(body) else body
                c < 0 -> Expr.Sub(result, body)
                else -> Expr.Add(result, body)
            }
        }
        return result!!
    }

    companion object {
        fun constant(v: Double) = MPoly(mapOf(Mono.ONE to v))
        fun letter(name: String) = MPoly(mapOf(Mono.of(name) to 1.0))

        /** [e] as a polynomial in its letters, or null for roots, logs, π, e, division by letters and the like. */
        fun of(e: Expr): MPoly? = when (e) {
            is Expr.Num -> constant(e.v)
            is Expr.Sym -> if (e.name == "π" || e.name == "e") null else letter(e.name)
            is Expr.Neg -> of(e.a)?.scale(-1.0)
            is Expr.Add -> of(e.a)?.let { a -> of(e.b)?.let { b -> a + b } }
            is Expr.Sub -> of(e.a)?.let { a -> of(e.b)?.let { b -> a - b } }
            is Expr.Mul -> of(e.a)?.let { a -> of(e.b)?.let { b -> a * b } }
            is Expr.Div -> of(e.a)?.let { a ->
                of(e.b)?.constantValue?.takeIf { it != 0.0 }?.let { d -> a.scale(1.0 / d) }
            }
            is Expr.Pow -> {
                val n = (e.b as? Expr.Num)?.v
                val base = of(e.a)
                if (n == null || base == null || n != Math.rint(n) || n < 0 || n > 12) null else base.pow(n.toInt())
            }
            is Expr.Fn -> null
        }
    }
}

/** [e] expanded and collected when it is a polynomial in its letters (2a + a becomes 3a), otherwise just simplified. */
fun tidy(e: Expr, main: String = "x"): Expr = MPoly.of(e)?.toExpr(main) ?: simplify(e)

/** Says plainly which letters are still unknown. */
fun unknownNote(letters: List<String>): String? =
    if (letters.isEmpty()) null
    else "${letters.joinToString(", ")} ${if (letters.size == 1) "has" else "have"} no value, so ${if (letters.size == 1) "it stays" else "they stay"} in the answer. Type ${letters.first()}=2 (any number) to give ${if (letters.size == 1) "it" else "them"} one."

internal fun requireNoLetters(e: Expr, what: String) {
    val letters = freeLetters(e)
    if (letters.isNotEmpty()) throw CalcException("$what has ${letters.joinToString(", ")} with no value. Type ${letters.first()}=2 to give it one.")
}

/** a, b and c of an expression that is a·x² + b·x + c with letters allowed in a, b and c; null if it is not that. */
fun quadraticParts(e: Expr): Triple<Expr, Expr, Expr>? {
    val byPower = MPoly.of(e)?.coefficientsIn("x") ?: return null
    if (byPower.keys.any { it !in 0..2 } || 2 !in byPower) return null
    fun part(power: Int) = (byPower[power] ?: MPoly(emptyMap())).toExpr()
    return Triple(part(2), part(1), part(0))
}
