package com.blacklaunch.intrivo.calc

import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.data.DocLine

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

    /**
     * На цей PA вже приймали (з 1.0): термінал узяв номер, отже він справжній — підозра «не схожий на інші» гасне.
     * [lines] — рядки доставки (усі чи лише цього PA).
     */
    fun confirmed(a: Advice, lines: List<AdviceLine>): Boolean = lines.any { it.adviceId == a.id && it.received > 0 }

    /** Номер не схожий на інші, і на нього ще не приймали. */
    fun suspicious(a: Advice, all: List<Advice>, lines: List<AdviceLine>): Boolean = oddNumber(a, all) && !confirmed(a, lines)

    /**
     * Сторінок бракує, але їх заміняє деліверка (з 1.0): деліверки цього PA зняті повністю, і кожне SKU з них є серед
     * рядків PA. Тоді список повний — нема чого шукати.
     */
    fun pagesCovered(a: Advice, lines: List<AdviceLine>, docs: List<DocLine>): Boolean {
        if (a.number.isEmpty() || !Docs.noteComplete(a.number, docs)) return false
        val mine = lines.filter { it.adviceId == a.id }.map { it.sku }.toSet()
        val skus = docs.filter { it.kind == Docs.NOTE && it.pa == a.number && it.sku.isNotEmpty() }.map { it.sku }.toSet()
        return skus.isNotEmpty() && skus.all { it in mine }
    }

    /** Сторінок бракує, і деліверка їх не заміняє. */
    fun pagesMissing(a: Advice, lines: List<AdviceLine>, docs: List<DocLine>): List<Int> =
        missingPages(a).takeIf { it.isNotEmpty() && !pagesCovered(a, lines, docs) }.orEmpty()

    /** Проблема саме в номері (не прочитано чи не схожий на інші й не підтверджений прийомом) — лише тоді номер червоний. */
    fun badNumber(a: Advice, all: List<Advice>, lines: List<AdviceLine> = emptyList()): Boolean =
        a.kind == 0 && (a.number.isEmpty() || suspicious(a, all, lines))

    /** PA треба глянути: номер не прочитано, не схожий на інші (і не прийнятий) чи бракує сторінок (і їх не заміняє деліверка). */
    fun needsLook(a: Advice, all: List<Advice>, lines: List<AdviceLine> = emptyList(), docs: List<DocLine> = emptyList()): Boolean =
        a.kind == 0 && (badNumber(a, all, lines) || pagesMissing(a, lines, docs).isNotEmpty())

    /** Прийнято всю доставку: у кожному PA є рядки, і всі вони готові («Не приїхало» теж закриває рядок). */
    fun allReceived(advices: List<Advice>, lines: List<AdviceLine>): Boolean {
        val pas = advices.filter { it.kind == 0 }
        if (pas.isEmpty()) return false
        return pas.all { a -> lines.filter { it.adviceId == a.id }.let { mine -> mine.isNotEmpty() && mine.all { it.done } } }
    }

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

    /**
     * Той самий рядок у PA: збігаються лінія й SKU (SKU не прочитане чи різниться однією цифрою — теж), або (без номера
     * лінії) те саме SKU. Інше SKU на тій самій лінії — окремий рядок: мовчки не губимо (з 0.9.9.7).
     */
    fun twin(l: AdviceLine, lines: List<AdviceLine>): AdviceLine? {
        val same = lines.filter { l.lineNo > 0 && it.lineNo == l.lineNo }
        return same.firstOrNull { it.sku == l.sku }
            ?: same.firstOrNull { it.sku.isEmpty() || l.sku.isEmpty() || oneDigitOff(l.sku, listOf(it.sku)) != null }
            ?: lines.firstOrNull { l.lineNo == 0 && l.sku.isNotEmpty() && it.sku == l.sku }
    }
}
