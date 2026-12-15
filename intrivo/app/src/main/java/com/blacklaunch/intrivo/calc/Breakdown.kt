package com.blacklaunch.intrivo.calc

import com.blacklaunch.intrivo.codes.PalletGroup
import com.blacklaunch.intrivo.codes.Terminal
import com.blacklaunch.intrivo.data.Receipt

/*
 * «Скільки палет · скільки коробок на кожній · скільки одиниць» (з 0.6): людині зручніше бачити палети й коробки, ніж
 * лише одиниці. Чистий Kotlin, з тестами.
 */

/** Одна група: [pallets] палет (чи тагів), на кожній [units] одиниць = [boxes] коробок і [loose] одиниць зверху. */
data class BreakPart(val pallets: Int, val units: Long, val boxes: Long, val loose: Long)

/** Підписи: «пал.» / «таг.», «кор.», «од.». */
data class BreakLabels(val pallet: String, val tag: String, val box: String, val unit: String)

object Breakdown {
    /** Групи палет → частини з коробками ([unitsPerBox] ≤ 1 — коробок не рахуємо). */
    fun parts(groups: List<PalletGroup>, unitsPerBox: Long): List<BreakPart> = groups.map { g ->
        if (unitsPerBox > 1) BreakPart(g.pallets, g.qty, g.qty / unitsPerBox, g.qty % unitsPerBox)
        else BreakPart(g.pallets, g.qty, 0, 0)
    }

    /** Скільки буде палет, якщо розкласти [qty] за упаковкою (для «Очікується» / «Лишилось»). */
    fun ofQty(qty: Long, unitsPerBox: Long, boxesPerPallet: Long): List<BreakPart> =
        parts(Terminal.defaultGroups(qty, unitsPerBox, boxesPerPallet), unitsPerBox)

    /** Усі прийоми рядка разом: однакові палети (та сама кількість) — в одну групу. */
    fun ofReceipts(receipts: List<Receipt>, unitsPerBoxFallback: Long): List<BreakPart> {
        val byQty = linkedMapOf<Pair<Long, Long>, Int>()
        for (r in receipts) {
            // −1 — прийнято «Уже на палетах» (мікси, одиниці з наклейок): коробок не показуємо (з 0.7).
            val upb = when {
                r.unitsPerBox < 0 -> 0
                r.unitsPerBox > 0 -> r.unitsPerBox
                else -> unitsPerBoxFallback
            }
            val groups = Terminal.parseGroups(r.groups).ifEmpty {
                // Прийоми до 0.6 — лише одиниці й палети: ділимо порівну.
                if (r.pallets > 0 && r.qty % r.pallets == 0L) listOf(PalletGroup(r.pallets, r.qty / r.pallets)) else listOf(PalletGroup(1, r.qty))
            }
            for (g in groups) byQty[g.qty to upb] = (byQty[g.qty to upb] ?: 0) + g.pallets
        }
        return byQty.entries.sortedByDescending { it.key.first }.flatMap { (k, p) -> parts(listOf(PalletGroup(p, k.first)), k.second) }
    }

    /** Одна група текстом: «2 пал. × 6 кор. (60 од.)», «1 пал. × 3 кор. + 5 од. (35 од.)», «1 таг. × 40 од.». */
    fun text(p: BreakPart, l: BreakLabels, cart: Boolean = false, num: (Long) -> String = { it.toString() }): String {
        val head = "${num(p.pallets.toLong())} ${if (cart) l.tag else l.pallet}"
        if (p.boxes <= 0) return "$head × ${num(p.units)} ${l.unit}"
        val boxes = "${num(p.boxes)} ${l.box}" + if (p.loose > 0) " + ${num(p.loose)} ${l.unit}" else ""
        return "$head × $boxes (${num(p.units)} ${l.unit})"
    }

    /** Усе разом: групи через « + ». */
    fun text(parts: List<BreakPart>, l: BreakLabels, cart: Boolean = false, num: (Long) -> String = { it.toString() }): String =
        parts.joinToString(" + ") { text(it, l, cart, num) }

    fun pallets(parts: List<BreakPart>): Int = parts.sumOf { it.pallets }
    fun units(parts: List<BreakPart>): Long = parts.sumOf { it.pallets * it.units }
    fun boxes(parts: List<BreakPart>): Long = parts.sumOf { it.pallets * it.boxes }
}
