package com.blacklaunch.intrivo.tally.calc

import java.math.BigDecimal

/**
 * Числа з вставленого тексту — чистий Kotlin. Скопійований стовпчик кількостей (з повідомлення, таблиці, пошти)
 * стає сумою «a + b + c», яку видно на табло, перш ніж натиснути «=».
 *
 * Правила: числа розділяють нові рядки, табуляція, «;» і пробіли; «1 200» (пробіл перед рівно трьома цифрами) —
 * одне число; кома й крапка — десятковий знак; мінус — лише перед числом, не посеред слова («A-12» — це 12).
 */
object Paste {
    const val MAX_NUMBERS = 100

    private val GROUP = Regex("(?<=\\d)[ \\u00A0\\u202F](?=\\d{3}(?!\\d))")
    private val NUMBER = Regex("(?<![\\p{L}\\d.,])(-)?(\\d+(?:[.,]\\d+)?)")

    fun numbers(text: String): List<BigDecimal> =
        text.split('\n', '\r', '\t', ';')
            .flatMap { piece ->
                val joined = GROUP.replace(piece, "")
                NUMBER.findAll(joined).mapNotNull { m ->
                    val digits = m.groupValues[2].replace(',', '.')
                    val v = digits.toBigDecimalOrNull() ?: return@mapNotNull null
                    if (m.groupValues[1].isNotEmpty()) v.negate() else v
                }.toList()
            }
            .take(MAX_NUMBERS)

    /** Вираз внутрішнім записом: «12+15-3». null — чисел немає. */
    fun expression(numbers: List<BigDecimal>): String? {
        if (numbers.isEmpty()) return null
        return buildString {
            numbers.forEachIndexed { i, n ->
                val p = Expr.plain(n.abs())
                when {
                    i == 0 -> append(if (n.signum() < 0) "-$p" else p)
                    n.signum() < 0 -> append("-").append(p)
                    else -> append("+").append(p)
                }
            }
        }
    }
}
