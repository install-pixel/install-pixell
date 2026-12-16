package com.blacklaunch.intrivo.tally.calc

/*
 * Набір виразу з клавіш — чистий Kotlin. Кожна дія повертає новий стан або null («так не можна» — клавіша
 * відповідає вібрацією «ні», нічого не міняється).
 */

/**
 * [expr] — вираз внутрішнім записом. [fresh] — щойно натиснули «=»: на екрані результат; цифра почне новий
 * розрахунок, знак дії — продовжить цей ланцюжок. [chain] — до якого ланцюжка стрічки належить те, від чого
 * рахуємо зараз (null — новий ланцюжок).
 */
data class Input(val expr: String = "", val fresh: Boolean = false, val chain: Long? = null) {

    private val last: Char? get() = expr.lastOrNull()

    /** Поточне (останнє) число виразу, якщо вираз ним закінчується. */
    private val tailNumber: String
        get() = expr.takeLastWhile { it.isDigit() || it == '.' }

    private val openParens: Int get() = expr.count { it == '(' } - expr.count { it == ')' }

    fun digit(d: Char): Input? {
        if (fresh) return Input(d.toString())
        if (last == ')' || last == '%') return Input(expr + "*" + d, chain = chain)
        val tail = tailNumber
        if (tail.count { it.isDigit() } >= MAX_DIGITS) return null
        // «0» на початку числа міняється на цифру (не «007»).
        if (tail == "0") return copy(expr = expr.dropLast(1) + d)
        return copy(expr = expr + d)
    }

    fun dot(): Input? {
        if (fresh) return Input("0.")
        if (last == ')' || last == '%') return Input(expr + "*0.", chain = chain)
        val tail = tailNumber
        if ('.' in tail) return null
        return copy(expr = expr + if (tail.isEmpty()) "0." else ".")
    }

    /** Знак дії: + - * /. Після «=» — продовжує ланцюжок від результату. */
    fun op(o: Char): Input? {
        require(o in Expr.OPS)
        if (fresh) return Input(expr + o, chain = chain)
        val l = last
        return when {
            l == null -> if (o == '-') copy(expr = "-") else null
            l == '(' -> if (o == '-') copy(expr = expr + o) else null
            l in Expr.OPS -> {
                // Знак замість знака; якщо перед ним дужка чи початок — лише мінус.
                val before = expr.dropLast(1)
                if (before.isEmpty() || before.last() == '(') {
                    if (o == '-') copy(expr = before + o) else null
                } else copy(expr = before + o)
            }
            l == '.' -> copy(expr = expr.dropLast(1) + o)
            else -> copy(expr = expr + o)
        }
    }

    fun percent(): Input? {
        val l = last ?: return null
        if (fresh) return Input(expr + "%", chain = chain)
        if (l.isDigit() || l == ')') return copy(expr = expr + "%")
        if (l == '.') return copy(expr = expr.dropLast(1) + "%")
        return null
    }

    /** Одна клавіша для дужок: відкриває, а якщо є що закрити після числа — закриває. */
    fun paren(): Input {
        if (fresh) return Input(expr + "*(", chain = chain)
        val l = last
        val afterValue = l != null && (l.isDigit() || l == ')' || l == '%' || l == '.')
        return when {
            afterValue && openParens > 0 -> copy(expr = expr.trimEnd('.') + ")")
            afterValue -> copy(expr = expr.trimEnd('.') + "*(")
            else -> copy(expr = expr + "(")
        }
    }

    fun backspace(): Input = if (expr.isEmpty()) this else Input(expr.dropLast(1), chain = if (expr.length > 1) chain else null)

    fun clear(): Input = Input()

    /**
     * Вставити число зі стрічки. Після знака чи дужки — дописує; якщо вираз закінчується числом — замінює його;
     * у порожній вираз (чи після «=») — починає з нього й продовжує ланцюжок того рядка ([fromChain]).
     */
    fun insert(plain: String, fromChain: Long?): Input {
        val value = if (plain.startsWith('-')) "($plain)" else plain
        if (fresh || expr.isEmpty()) return Input(value, chain = fromChain)
        val l = last!!
        return when {
            l.isDigit() || l == '.' -> {
                val head = expr.dropLast(tailNumber.length)
                if (head.isEmpty()) Input(value, chain = fromChain) else copy(expr = head + value)
            }
            l == ')' || l == '%' -> copy(expr = "$expr*$value")
            else -> copy(expr = expr + value)
        }
    }

    companion object {
        /** Найбільше цифр в одному числі. */
        const val MAX_DIGITS = 15

        /** Найдовший вираз (захист від дурака). */
        const val MAX_LENGTH = 200
    }
}
