package com.offline.calculator.convert

import com.offline.calculator.engine.CalcException
import java.math.BigInteger

/**
 * Whole numbers in bases 2 to 36, with arithmetic and bit operations.
 * Lowest to highest: OR |, XOR ⊕, AND &, shifts ≪ ≫, + −, × ÷ and remainder %, then − and NOT ~.
 */
object Bases {
    val range = 2..36
    private const val MAX_BITS = 4000
    private const val MAX_LENGTH = 500

    fun name(base: Int): String = when (base) {
        2 -> "Binary"
        8 -> "Octal"
        10 -> "Decimal"
        16 -> "Hex"
        else -> "Base $base"
    }

    fun format(value: BigInteger, base: Int): String =
        (if (value.signum() < 0) "−" else "") + value.abs().toString(base).uppercase()

    fun evaluate(text: String, base: Int): BigInteger {
        if (text.isBlank()) throw CalcException("Enter a number")
        if (text.length > MAX_LENGTH) throw CalcException("Too long")
        // Accept what a phone keyboard would type for the same operations.
        val source = text.replace("<<", "≪").replace(">>", "≫").replace('^', '⊕').replace('-', '−')
            .replace('*', '×').replace('/', '÷').filterNot { it.isWhitespace() }
        return Parser(source, base).run()
    }

    private class Parser(private val source: String, private val base: Int) {
        private var at = 0
        private var depth = 0

        fun run(): BigInteger {
            val value = or()
            if (at < source.length) throw unexpected()
            return value
        }

        private fun unexpected(): CalcException {
            val c = source[at]
            return CalcException(if (c.isLetterOrDigit()) "$c is not a digit in base $base" else "Check the expression")
        }

        private fun take(c: Char): Boolean = (source.getOrNull(at) == c).also { if (it) at++ }

        private fun checked(value: BigInteger): BigInteger {
            if (value.bitLength() > MAX_BITS) throw CalcException("Result is too large")
            return value
        }

        private fun or(): BigInteger {
            var value = xor()
            while (take('|')) value = value.or(xor())
            return value
        }

        private fun xor(): BigInteger {
            var value = and()
            while (take('⊕')) value = value.xor(and())
            return value
        }

        private fun and(): BigInteger {
            var value = shift()
            while (take('&')) value = value.and(shift())
            return value
        }

        private fun shift(): BigInteger {
            var value = sum()
            while (true) {
                val left = when {
                    take('≪') -> true
                    take('≫') -> false
                    else -> return value
                }
                val by = sum()
                if (by.signum() < 0 || by > BigInteger.valueOf(MAX_BITS.toLong())) {
                    throw CalcException("Shift by 0 to $MAX_BITS")
                }
                value = checked(if (left) value.shiftLeft(by.toInt()) else value.shiftRight(by.toInt()))
            }
        }

        private fun sum(): BigInteger {
            var value = product()
            while (true) {
                value = checked(
                    when {
                        take('+') -> value.add(product())
                        take('−') -> value.subtract(product())
                        else -> return value
                    },
                )
            }
        }

        private fun product(): BigInteger {
            var value = unary()
            while (true) {
                value = checked(
                    when {
                        take('×') -> value.multiply(unary())
                        take('÷') -> value.divide(nonZero(unary()))
                        take('%') -> value.remainder(nonZero(unary()))
                        else -> return value
                    },
                )
            }
        }

        private fun nonZero(value: BigInteger): BigInteger {
            if (value.signum() == 0) throw CalcException("Cannot divide by zero")
            return value
        }

        private fun unary(): BigInteger {
            if (++depth > 60) throw CalcException("Too deeply nested")
            val value = when {
                take('−') -> unary().negate()
                take('~') -> unary().not()
                take('(') -> or().also { if (!take(')') && at < source.length) throw unexpected() }
                else -> number()
            }
            depth--
            return value
        }

        private fun number(): BigInteger {
            val start = at
            while (at < source.length && Character.digit(source[at], base) >= 0 && source[at].code < 128) at++
            if (at == start) {
                if (at >= source.length) throw CalcException("Expression is incomplete")
                throw unexpected()
            }
            return checked(BigInteger(source.substring(start, at), base))
        }
    }
}
