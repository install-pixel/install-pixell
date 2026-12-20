package com.blacklaunch.calories.domain

import com.blacklaunch.calories.data.FoodItem
import kotlin.math.abs
import kotlin.math.roundToInt

/** Уся арифметика порцій: одиниця → грами, перемикання одиниць, штуки з грамів. Покрито тестами. */
object PortionMath {
    /** Вага однієї одиниці продукту. */
    fun gramsFor(item: FoodItem, unit: PortionUnit): Double = when (unit) {
        PortionUnit.GRAMS -> 100.0
        PortionUnit.PACKAGE -> item.packageGrams ?: item.unitGrams
        PortionUnit.PIECE -> if (item.unit == PortionUnit.PIECE) item.unitGrams else item.pieceGrams ?: item.unitGrams
        else -> item.unitGrams
    }

    fun portionOf(item: FoodItem, unit: PortionUnit, qty: Double, size: Size): Portion {
        val s = if (unit.sized) size else Size.M
        return Portion(unit, qty, s, gramsFor(item, unit) * qty * s.k)
    }

    /** Найближча кількість кроком ½ (не менше ½, не більше [Limits.MAX_QTY]). */
    fun roundQty(q: Double): Double = (Math.round(q * 2) / 2.0).coerceIn(0.5, Limits.MAX_QTY)

    /**
     * Перемикання одиниці в панелі. Грами → штуки (та інші «людські» одиниці): вага перераховується в кількість
     * (200 г при штуці 50 г = 4 шт). Упаковка й інші переходи — 1 одиниця.
     */
    fun switchUnit(item: FoodItem, p: Portion, u: PortionUnit): Portion {
        if (u == PortionUnit.GRAMS) return Portion(PortionUnit.GRAMS, p.grams / 100.0, Size.M, p.grams.roundToInt().toDouble())
        if (p.unit == PortionUnit.GRAMS && u != PortionUnit.PACKAGE) return portionOf(item, u, roundQty(p.grams / gramsFor(item, u)), Size.M)
        return portionOf(item, u, 1.0, Size.M)
    }

    /** Старий складник страви (лише грами): якщо вага рівно (±2 %) ділиться на штуки кроком ½ — показуємо штуками. */
    fun guessPortion(item: FoodItem, g: Double): Portion {
        val piece = if (item.unit == PortionUnit.PIECE) item.unitGrams else item.pieceGrams
        if (piece != null && piece > 0) {
            val q = Math.round(g / piece * 2) / 2.0
            if (q >= 0.5 && abs(q * piece - g) <= g * 0.02) return Portion(PortionUnit.PIECE, q, Size.M, g)
        }
        return Portion(PortionUnit.GRAMS, g / 100.0, Size.M, g)
    }

    /** З чого панель відкривається: якщо користувач задав вагу штуки, а «людської» одиниці нема — штуками. */
    fun defaultPortion(item: FoodItem): Portion {
        val pg = item.pieceGrams
        if (pg != null && item.unit in setOf(PortionUnit.GRAMS, PortionUnit.PACKAGE, PortionUnit.PORTION)) return Portion(PortionUnit.PIECE, 1.0, Size.M, pg)
        return Portion(item.unit, 1.0, Size.M, item.unitGrams)
    }

    /** «У пачці N шт» → вага однієї штуки. */
    fun pieceFromPack(packageGrams: Double, pieces: Int): Double = packageGrams / pieces.coerceAtLeast(1)

    /** Вага однієї одиниці із запису (знімок): грами / (кількість × розмір). */
    fun unitGramsOf(p: Portion, grams: Double): Double =
        if (p.unit == PortionUnit.GRAMS) 100.0 else (grams / (p.qty * p.size.k)).takeIf { it.isFinite() && it > 0 } ?: grams
}
