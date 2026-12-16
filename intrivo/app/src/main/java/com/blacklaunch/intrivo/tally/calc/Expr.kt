package com.blacklaunch.intrivo.tally.calc

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/*
 * Обчислення виразу — чистий Kotlin без Android (тести в app/src/test).
 *
 * Вираз зберігається «внутрішнім» рядком: цифри, «.», знаки + - * / %, дужки. Показується він гарно ([Display]):
 * × ÷ −, кома чи крапка за мовою, пробіли між тисячами.
 *
 * Відсотки — як у звичайних калькуляторах: «200 + 10%» = 220, «200 − 10%» = 180, «200 × 10%» = 20, «50%» = 0,5.
 * Рахуємо точно (BigDecimal), без похибок дробів на кшталт 0,1 + 0,2 = 0,30000000000000004.
 */
object Expr {
    const val OPS = "+-*/"
    private val MC = MathContext(34, RoundingMode.HALF_UP)

    /** Найбільше число, яке показуємо (далі — «Забагато»). */
    private val LIMIT = BigDecimal("1e15")

    /** Знаків після коми в результаті. */
    const val SCALE = 10

    sealed interface Result {
        data class Ok(val value: BigDecimal) : Result
        data object DivByZero : Result
        data object TooBig : Result
        data object Incomplete : Result
    }

    /**
     * Обчислити [expr]. [lenient] — для живого попереднього результату: незакритий кінець («12 + », «(3 + 4»)
     * домальовуємо, а не вважаємо помилкою.
     */
    fun eval(expr: String, lenient: Boolean = false): Result {
        var e = expr
        if (lenient) {
            while (e.isNotEmpty() && (e.last() in OPS || e.last() == '(' || e.last() == '.')) e = e.dropLast(1)
        }
        if (e.isEmpty()) return Result.Incomplete
        val open = e.count { it == '(' } - e.count { it == ')' }
        if (open < 0) return Result.Incomplete
        e += ")".repeat(open)
        return try {
            val p = Parser(e)
            val v = p.top()
            if (!p.atEnd()) return Result.Incomplete
            val r = v.setScale(SCALE, RoundingMode.HALF_UP).stripTrailingZeros()
            if (r.abs() >= LIMIT) Result.TooBig else Result.Ok(if (r.signum() == 0) BigDecimal.ZERO else r)
        } catch (_: ArithmeticException) {
            Result.DivByZero
        } catch (_: IllegalStateException) {
            Result.Incomplete
        }
    }

    /** Число без зайвих нулів, «внутрішнім» записом (крапка, без пробілів). */
    fun plain(v: BigDecimal): String = v.stripTrailingZeros().toPlainString().let { if (it == "-0") "0" else it }

    /** Чи це просто одне число (тоді «=» нічого не записує в стрічку). */
    fun isLoneNumber(expr: String): Boolean = expr.isNotEmpty() && expr.trimStart('-').all { it.isDigit() || it == '.' }

    /** Число й чи воно «відсоток» (після нього стоїть %). */
    private class Value(val value: BigDecimal, val percent: Boolean = false)

    private class Parser(private val s: String) {
        private var i = 0

        fun atEnd() = i >= s.length

        /** Увесь вираз: самотній відсоток («50%») — це частка, 0,5. */
        fun top(): BigDecimal = expression().asNumber()

        private fun peek(): Char? = s.getOrNull(i)

        /** Сума: доданок (± доданок)… «a + b%» — це a + a·b/100. */
        fun expression(): Value {
            var left = term()
            while (true) {
                val c = peek() ?: break
                if (c != '+' && c != '-') break
                i++
                val right = term()
                val r = if (right.percent) left.value.multiply(right.value, MC).divide(HUNDRED, MC) else right.value
                left = Value(if (c == '+') left.value.add(r, MC) else left.value.subtract(r, MC))
            }
            return left
        }

        /** Добуток: множник (× ÷ множник)… Відсоток тут — просто частка (b/100). */
        private fun term(): Value {
            var left = factor()
            var single = true
            while (true) {
                val c = peek() ?: break
                if (c != '*' && c != '/') break
                i++
                single = false
                val right = factor()
                val lv = left.asNumber()
                val rv = right.asNumber()
                left = Value(
                    if (c == '*') lv.multiply(rv, MC)
                    else {
                        if (rv.signum() == 0) throw ArithmeticException("div0")
                        lv.divide(rv, MC)
                    },
                )
            }
            // Самотній відсоток лишається «відсотком» — щоб «a + b%» знало, від чого рахувати.
            return if (single) left else Value(left.value)
        }

        /** Множник: (вираз), число, унарний мінус; за ним може бути «%». */
        private fun factor(): Value {
            val c = peek() ?: error("end")
            val base: BigDecimal = when {
                c == '-' -> { i++; return factor().let { Value(it.value.negate(), it.percent) } }
                c == '+' -> { i++; return factor() }
                c == '(' -> {
                    i++
                    val v = expression()
                    if (peek() != ')') error("paren")
                    i++
                    v.asNumber()
                }
                c.isDigit() || c == '.' -> number()
                else -> error("char")
            }
            var percent = false
            if (peek() == '%') {
                i++
                percent = true
            }
            return Value(base, percent)
        }

        private fun number(): BigDecimal {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            val t = s.substring(start, i)
            if (t == ".") error("dot")
            return BigDecimal(if (t.endsWith('.')) t.dropLast(1) else if (t.startsWith('.')) "0$t" else t)
        }

        private fun Value.asNumber(): BigDecimal = if (percent) value.divide(HUNDRED, MC) else value
    }

    private val HUNDRED = BigDecimal(100)
}

/** Гарний показ виразу й чисел: × ÷ −, кома чи крапка, тонкі пробіли між тисячами. */
object Display {
    /** Пробіл між тисячами — нерозривний, щоб число не переносилось. */
    const val GROUP = ' '

    fun number(plain: String, comma: Boolean): String {
        val neg = plain.startsWith('-')
        val body = plain.removePrefix("-")
        val dot = body.indexOf('.')
        val int = if (dot >= 0) body.substring(0, dot) else body
        val frac = if (dot >= 0) body.substring(dot + 1) else null
        val grouped = StringBuilder()
        int.forEachIndexed { k, ch ->
            if (k > 0 && (int.length - k) % 3 == 0) grouped.append(GROUP)
            grouped.append(ch)
        }
        val sb = StringBuilder()
        if (neg) sb.append('−')
        sb.append(grouped)
        if (frac != null) sb.append(if (comma) ',' else '.').append(frac)
        return sb.toString()
    }

    /** Вираз для екрана: числа групуються, знаки — справжні × ÷ −, довкола знаків — тонкі пробіли. */
    fun expr(expr: String, comma: Boolean): String {
        val sb = StringBuilder()
        var k = 0
        while (k < expr.length) {
            val c = expr[k]
            if (c.isDigit() || c == '.') {
                val start = k
                while (k < expr.length && (expr[k].isDigit() || expr[k] == '.')) k++
                sb.append(number(expr.substring(start, k), comma))
                continue
            }
            val unary = c == '-' && (k == 0 || expr[k - 1] in "+-*/(")
            when {
                unary -> sb.append('−')
                c == '+' -> sb.append(" + ")
                c == '-' -> sb.append(" − ")
                c == '*' -> sb.append(" × ")
                c == '/' -> sb.append(" ÷ ")
                else -> sb.append(c)
            }
            k++
        }
        return sb.toString()
    }
}
