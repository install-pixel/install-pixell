package com.blacklaunch.calories.domain

/** Людські одиниці порції. Підписи й підказки — у ресурсах (unit_*, hint_*). */
enum class PortionUnit(val key: String, val sized: Boolean) {
    PIECE("piece", true),
    SLICE("slice", false),
    PLATE("plate", true),
    BOWL("bowl", true),
    HANDFUL("handful", false),
    GLASS("glass", true),
    CUP("cup", true),
    SPOON("spoon", false),
    PORTION("portion", true),
    PACKAGE("package", false),
    GRAMS("grams", false);

    companion object {
        fun of(key: String?): PortionUnit = entries.firstOrNull { it.key == key } ?: PORTION
    }
}

/** Розмір S/M/L — множник до граматури одиниці. */
enum class Size(val k: Double) { S(0.7), M(1.0), L(1.4) }

/** Обрана порція: одиниця × кількість × розмір = грами. */
data class Portion(
    val unit: PortionUnit,
    val qty: Double,
    val size: Size,
    val grams: Double,
) {
    fun encode(): String = "unit=${unit.key};q=$qty;s=${size.name}"

    companion object {
        fun decode(s: String, grams: Double): Portion {
            val m = s.split(';').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
            return Portion(
                PortionUnit.of(m["unit"]),
                m["q"]?.toDoubleOrNull() ?: 1.0,
                runCatching { Size.valueOf(m["s"] ?: "M") }.getOrDefault(Size.M),
                grams,
            )
        }
    }
}

/** Варіанти кількості в панелі порції. */
val QTY_CHOICES = listOf(0.5, 1.0, 1.5, 2.0, 3.0)
