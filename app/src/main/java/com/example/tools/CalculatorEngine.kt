package com.example.tools

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object CalculatorEngine {

    fun evaluate(expression: String): Result<Double> {
        val cleaned = expression
            .replace("×", "*")
            .replace("÷", "/")
            .replace("−", "-")
            .replace("π", "pi")
            .trim()
        if (cleaned.isEmpty()) return Result.failure(IllegalArgumentException("Enter a mathematical expression."))
        return runCatching {
            val parser = Parser(cleaned)
            val value = parser.parseExpression()
            if (parser.hasMore()) {
                throw IllegalArgumentException("Unexpected token near '${parser.peekChar()}'")
            }
            if (value.isNaN() || value.isInfinite()) {
                throw ArithmeticException("Math error (undefined or division by zero).")
            }
            value
        }
    }

    fun formatResult(value: Double): String {
        val longVal = value.toLong()
        return if (abs(value - longVal.toDouble()) < 1e-10) {
            longVal.toString()
        } else {
            String.format("%.6f", value).trimEnd('0').trimEnd('.')
        }
    }

    private class Parser(private val str: String) {
        private var pos = -1
        private var ch = 0

        init {
            nextChar()
        }

        fun hasMore(): Boolean {
            skipWhitespace()
            return pos < str.length
        }

        fun peekChar(): Char = if (pos < str.length) str[pos] else '\u0000'

        private fun nextChar() {
            ch = if (++pos < str.length) str[pos].code else -1
        }

        private fun skipWhitespace() {
            while (ch == ' '.code || ch == '\t'.code) nextChar()
        }

        private fun eat(charToEat: Int): Boolean {
            skipWhitespace()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                when {
                    eat('+'.code) -> x += parseTerm()
                    eat('-'.code) -> x -= parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                when {
                    eat('*'.code) -> x *= parsePower()
                    eat('/'.code) -> x /= parsePower()
                    eat('%'.code) -> x %= parsePower()
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (eat('^'.code)) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            if (eat('+'.code)) return parseUnary()
            if (eat('-'.code)) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            val startPos = pos
            return when {
                eat('('.code) -> {
                    val x = parseExpression()
                    if (!eat(')'.code)) throw IllegalArgumentException("Missing closing parenthesis ')'")
                    x
                }
                ch in '0'.code..'9'.code || ch == '.'.code -> {
                    while (ch in '0'.code..'9'.code || ch == '.'.code) nextChar()
                    str.substring(startPos, pos).toDouble()
                }
                ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code -> {
                    while (ch in 'a'.code..'z'.code || ch in 'A'.code..'Z'.code) nextChar()
                    val ident = str.substring(startPos, pos).lowercase()
                    when (ident) {
                        "pi" -> Math.PI
                        "e" -> Math.E
                        else -> {
                            val arg = parsePrimary()
                            when (ident) {
                                "sqrt" -> sqrt(arg)
                                "sin" -> sin(Math.toRadians(arg))
                                "cos" -> cos(Math.toRadians(arg))
                                "tan" -> tan(Math.toRadians(arg))
                                "log" -> log10(arg)
                                "ln" -> ln(arg)
                                "abs" -> abs(arg)
                                else -> throw IllegalArgumentException("Unknown function: $ident")
                            }
                        }
                    }
                }
                else -> throw IllegalArgumentException("Unexpected character: '${ch.toChar()}'")
            }
        }
    }
}
