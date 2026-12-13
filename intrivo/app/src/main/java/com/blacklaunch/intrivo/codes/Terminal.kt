package com.blacklaunch.intrivo.codes

import com.blacklaunch.intrivo.calc.PalletInput
import com.blacklaunch.intrivo.calc.Pallets

/*
 * Коди для термінала (Zebra, екран приймання RcvPreCmp). Чистий Kotlin, з тестами.
 *
 * Послідовність на одне SKU: (за потреби «2112») → QR PA + Enter → QR SKU + Enter + Enter (перший Enter показує лінію,
 * другий — підтверджує) → форма на кожну палету:
 *   кількість «240e» ↓ Locn «rec155» ↓ Type «oneway» ↓ (Cond — не чіпаємо) ↓ (SKU-LBL — не чіпаємо) ↓ день ↓ місяць ↓ рік ↓ pack.
 * Owner термінал перескакує сам. Переходи після останнього заповненого поля не додаємо — курсор лишається там.
 */

/** Палети одного розміру: [pallets] штук по [qty] одиниць. */
data class PalletGroup(val pallets: Int, val qty: Long) {
    val total: Long get() = pallets * qty
}

/** Дата для полів Dzien / Mies / Rok. Місяць — дві цифри й пробіл (поле на три знаки). */
data class TermDate(val day: Int, val month: Int, val year: Int) {
    val valid: Boolean get() = day in 1..31 && month in 1..12 && year in 0..9999
    fun dayText(): String = day.toString().padStart(2, '0')
    fun monthText(): String = month.toString().padStart(2, '0') + " "
    fun yearText(): String = year.toString()
}

/**
 * Налаштування термінала. [arrowO] — стрілка «ESC O B» замість «ESC [ B». [endEnter] — Enter після форми.
 * [enter] — яким символом у коді натискати Enter ([Terminal.ENTER_CR] …). У Гліфі був LF («\n») — сканер його не
 * натискав; стрілки ж (ESC [ B) працюють, тобто термінал — VT100, а там клавіша Return дає CR («\r»). Тому типово CR,
 * а що спрацює насправді — видно на «Перевірці сканера».
 */
data class TermSettings(val arrowO: Boolean = false, val endEnter: Boolean = false, val enter: Int = Terminal.ENTER_CR)

object Terminal {
    const val ENTER_LF = 0
    const val ENTER_CR = 1
    const val ENTER_CRLF = 2
    const val ENTER_NUM = 3
    const val ENTER_NONE = 4

    /** Символи Enter у коді; [ENTER_NONE] — нічого (Enter натискаєш на терміналі сам). */
    fun enter(s: TermSettings): String = enterOf(s.enter)

    fun enterOf(mode: Int): String = when (mode) {
        ENTER_LF -> "\n"
        ENTER_CRLF -> "\r\n"
        ENTER_NUM -> "\u001BOM"
        ENTER_NONE -> ""
        else -> "\r"
    }

    const val LOGIN = "2112"
    const val TYPE_PALLET = "oneway"
    const val TYPE_CART = "crtn"

    fun down(s: TermSettings): String = if (s.arrowO) "\u001BOB" else "\u001B[B"

    fun advice(pa: String, s: TermSettings = TermSettings()): String = pa.trim() + enter(s)

    /** SKU + два Enter: перший показує лінію, другий її бере. */
    fun sku(sku: String, s: TermSettings = TermSettings()): String = sku.trim() + enter(s) + enter(s)

    /** «rec155» з номера рампи; 0 — порожньо. */
    fun locn(ramp: Int): String = if (ramp > 0) "rec$ramp" else ""

    /** Pack-config для термінала: SKU + «P». */
    fun pack(sku: String): String = sku.trim() + "P"

    /**
     * Форма однієї палети. [date] і [pack] — лише коли ввімкнено. Порожні поля в кінці відкидаються разом зі
     * стрілками перед ними.
     */
    fun form(qty: Long, locn: String, type: String, date: TermDate?, pack: String?, s: TermSettings): String {
        val fields = mutableListOf("${qty}e", locn.trim(), type, "", "")
        if (date != null || pack != null) {
            fields += date?.dayText().orEmpty()
            fields += date?.monthText().orEmpty()
            fields += date?.yearText().orEmpty()
        }
        if (pack != null) fields += pack
        while (fields.size > 1 && fields.last().isEmpty()) fields.removeAt(fields.lastIndex)
        return fields.joinToString(down(s)) + if (s.endEnter) enter(s) else ""
    }

    /** Типові групи з розрахунку палет: повні палети + неповна (якщо є). Порожньо — порахувати не можна. */
    fun defaultGroups(qty: Long, unitsPerBox: Long, boxesPerPallet: Long): List<PalletGroup> {
        val r = Pallets.calc(PalletInput(qty, unitsPerBox, boxesPerPallet)) ?: return emptyList()
        return buildList {
            if (r.fullPallets > 0) add(PalletGroup(r.fullPallets.toInt(), r.unitsPerFullPallet))
            if (r.hasPartial) add(PalletGroup(1, r.partialUnits))
        }
    }

    /** «51x45;20x30;1x15» → групи. Погане — пропускаємо. */
    fun parseGroups(text: String): List<PalletGroup> = text.split(';').mapNotNull { part ->
        val (p, q) = part.split('x').takeIf { it.size == 2 } ?: return@mapNotNull null
        val pallets = p.trim().toIntOrNull() ?: return@mapNotNull null
        val qty = q.trim().toLongOrNull() ?: return@mapNotNull null
        if (pallets in 1..MAX_PALLETS && qty in 1..MAX_QTY) PalletGroup(pallets, qty) else null
    }

    fun formatGroups(groups: List<PalletGroup>): String = groups.joinToString(";") { "${it.pallets}x${it.qty}" }

    /** Кожна палета окремо: кількість на ній і чи вона «інша» (менша за найбільшу групу — неповна чи нестандартна). */
    fun expand(groups: List<PalletGroup>): List<PalletSlot> {
        val main = groups.maxOfOrNull { it.qty } ?: return emptyList()
        val total = groups.sumOf { it.pallets }
        var n = 0
        return groups.flatMap { g -> List(g.pallets) { PalletSlot(++n, total, g.qty, g.qty < main) } }
    }

    /** Рядки редактора груп («палет», «по скільки») → групи; null — є незаповнений чи поганий рядок. */
    fun groupsOf(rows: List<Pair<String, String>>): List<PalletGroup>? {
        val out = rows.map { (p, q) ->
            val pallets = p.trim().toIntOrNull()?.takeIf { it in 1..MAX_PALLETS } ?: return null
            val qty = q.trim().toLongOrNull()?.takeIf { it in 1..MAX_QTY } ?: return null
            PalletGroup(pallets, qty)
        }
        return out.ifEmpty { null }
    }

    const val MAX_PALLETS = 999
    const val MAX_QTY = 99_999L
}

/** Одна палета в лічильнику: «Палета [number] з [of]», [qty] одиниць; [odd] — неповна, показуємо іншим кольором. */
data class PalletSlot(val number: Int, val of: Int, val qty: Long, val odd: Boolean)
