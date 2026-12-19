package com.blacklaunch.intrivo.calc

import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto

/**
 * Чи PA такий, як очікуємо (з 0.9.1), і чи можна злити дві картки PA, коли людина вписала номер, який уже є.
 * Алгоритм лише підказує: рішення — за людиною.
 */
object AdviceCheck {
    /** Номер PA без підпису — 10 цифр (так на всіх фото досі); початок («470…») не перевіряємо — може змінитись. */
    const val PA_LENGTH = 10

    /** Довжина номера, якої чекаємо: як у більшості інших PA доставки; інших нема — [PA_LENGTH]. */
    fun expectedLength(all: List<Advice>, except: Advice? = null): Int =
        all.filter { it.kind == 0 && it.id != except?.id && it.number.isNotEmpty() }
            .groupingBy { it.number.length }.eachCount().maxByOrNull { it.value }?.key ?: PA_LENGTH

    /** Номер не схожий на інші PA (не лише цифри чи інша довжина). */
    fun oddNumber(a: Advice, all: List<Advice>): Boolean =
        a.kind == 0 && a.number.isNotEmpty() && (!a.number.all { it.isDigit() } || a.number.length != expectedLength(all, a))

    fun missingPages(a: Advice): List<Int> = if (a.pages <= 1) emptyList() else (1..a.pages).filter { it !in a.seen }

    /** Проблема саме в номері (не прочитано чи не схожий на інші) — лише тоді номер червоний (з 0.9.6.1). */
    fun badNumber(a: Advice, all: List<Advice>): Boolean = a.kind == 0 && (a.number.isEmpty() || oddNumber(a, all))

    /** PA треба глянути: номер не прочитано, не схожий на інші чи бракує сторінок. */
    fun needsLook(a: Advice, all: List<Advice>): Boolean =
        a.kind == 0 && (a.number.isEmpty() || oddNumber(a, all) || missingPages(a).isNotEmpty())

    /**
     * Що видно перед злиттям картки [from] у [into]:
     * [fills] — сторінки [from] якраз ті, яких бракує в [into]; [pageTaken] — така сторінка в [into] уже є;
     * [sameLines] — скільки рядків з тими самими номерами вже є в [into]; [linesFit] — номери рядків [from] стають між
     * рядками [into] (null — нема з чим порівняти); [lineRange] — перший і останній рядок [from].
     */
    data class Merge(
        val pages: List<Int>,
        val total: Int,
        val fills: Boolean,
        val pageTaken: Boolean,
        val sameLines: Int,
        val linesFit: Boolean?,
        val lineRange: IntRange?,
    )

    fun merge(into: Advice, intoLines: List<AdviceLine>, from: Advice, fromLines: List<AdviceLine>, fromPhotos: List<AdvicePhoto>): Merge {
        val pages = (from.seen + fromPhotos.map { it.page }.filter { it > 0 }).sorted().distinct()
        val missing = missingPages(into)
        val fills = pages.isNotEmpty() && missing.isNotEmpty() && pages.all { it in missing }
        val taken = pages.any { it in into.seen }
        val nos = fromLines.map { it.lineNo }.filter { it > 0 }
        val have = intoLines.map { it.lineNo }.filter { it > 0 }.toSet()
        val same = fromLines.count { l -> twin(l, intoLines) != null }
        val range = if (nos.isEmpty()) null else nos.min()..nos.max()
        val fit = if (range == null || have.isEmpty()) null else have.none { it in range }
        return Merge(pages, maxOf(into.pages, from.pages), fills, taken, same, fit, range)
    }

    /** Той самий рядок у PA: номер рядка той самий, або (без номера) те саме SKU. */
    fun twin(l: AdviceLine, lines: List<AdviceLine>): AdviceLine? =
        lines.firstOrNull { (l.lineNo > 0 && it.lineNo == l.lineNo) || (l.lineNo == 0 && l.sku.isNotEmpty() && it.sku == l.sku) }
}
