package com.blacklaunch.intrivo.calc

import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.DocLine
import com.blacklaunch.intrivo.codes.PalletGroup

/** Що кажуть наклейки й деліверка про один SKU. */
data class SkuDocs(
    /** Номери палет (за порядком фото), де є це SKU, і скільки на кожній. */
    val onLabels: List<Pair<Int, Long>>,
    /** Скільки в деліверці (сума позицій); null — деліверки з цим SKU немає. */
    val inNote: Long?,
) {
    val labelTotal: Long get() = onLabels.sumOf { it.second }
    val hasLabels: Boolean get() = onLabels.isNotEmpty()

    /** «Приймаю зараз» з наклейок: однакові кількості — однією групою (2 × 5 замість 5 + 5). */
    fun groups(): List<PalletGroup> = onLabels.filter { it.second > 0 }.groupBy { it.second }
        .map { (qty, list) -> PalletGroup(list.size, qty) }.sortedByDescending { it.qty }
}

/** Рядок PA з документів: SKU, опис, кількість і звідки (фото й рамка — щоб звірити). */
data class FromDoc(val sku: String, val description: String, val qty: Long, val source: DocLine)

/**
 * Єдине SKU з [candidates], що відрізняється від [sku] рівно однією цифрою (та сама довжина); кілька таких чи жодного — null.
 */
fun oneDigitOff(sku: String, candidates: Collection<String>): String? =
    candidates.distinct().filter { c -> c.length == sku.length && c != sku && c.indices.count { c[it] != sku[it] } == 1 }.singleOrNull()

/** Розбіжність між документами доставки. */
sealed interface DocIssue {
    /** PA є на наклейках чи в деліверці, а преадвайсу в доставці нема. */
    data class NoAdvice(val pa: String, val pallets: List<Int>, val notes: List<String>, val skus: Int) : DocIssue

    /**
     * SKU є в деліверці / на наклейках, а в преадвайсі цього PA — нема. [like] — SKU преадвайсу, що відрізняється
     * однією цифрою (скоріш за все, помилка читання): лише підказка «на перевірку», саме не виправляється (рішення 19.12).
     */
    data class NotInAdvice(val pa: String, val sku: String, val qty: Long, val like: String? = null) : DocIssue

    /** Деліверка каже інакше, ніж преадвайс. */
    data class NoteDiffers(val pa: String, val sku: String, val note: Long, val advice: Long) : DocIssue
}

/** Як сходиться рядок преадвайсу з наклейками й деліверкою (з 0.5). */
enum class CheckStatus {
    /** Усі джерела, що є, кажуть те саме. */
    OK,
    /** Ніде, крім преадвайсу, цього SKU не видно — звіряти нема з чим. */
    NO_DOCS,
    /** Десь прочитано 0 — так не буває, це помилка читання. */
    ZERO,
    /** Джерела кажуть різне. */
    DIFF,
    /** Деліверка цього PA є (усі сторінки), а цього SKU в ній нема — мабуть, не приїхало. */
    NOT_IN_NOTE,
    /** Позначено «Не приїхало». */
    SKIPPED,
}

/**
 * Рядок преадвайсу й що про нього кажуть документи. [labels] — сума з наклейок ([pallets] — номери палет), [note] — з
 * деліверки (вона головна: новіша за преадвайс). [likely] — «скоріш за все»: що збігається у двох джерелах, а як ні —
 * деліверка. [notePosSku] — у деліверці на позиції цього рядка інший SKU (тоді цей, мабуть, пропустили).
 */
data class LineCheck(
    val line: AdviceLine,
    val labels: Long?,
    val pallets: List<Int>,
    val note: Long?,
    val status: CheckStatus,
    val likely: Long? = null,
    val notePosSku: String? = null,
) {
    // Кількість не прочитана, а документи іншої не підказують — не червоне, просто «впиши» (з 0.7).
    // Людина виправила / підтвердила чи прийняла рядок — більше не червоне (з 0.8).
    val needsLook: Boolean get() = !line.checked && !line.done && raw
    private val raw: Boolean get() = (status == CheckStatus.ZERO && likely != null) || status == CheckStatus.DIFF || status == CheckStatus.NOT_IN_NOTE
}

/** Номер PA на наклейці / в деліверці прочитано як [read], а за SKU це [to]. */
data class PaFix(val read: String, val to: String)

object Docs {
    const val LABEL = 1
    const val NOTE = 2
    const val TAG = 3

    /** Замість номера PA в рядках документа, які людина прибрала з «На перевірку» (з 0.9.9.7): фото лишається. */
    const val DISMISSED = "-"

    /** Номер палети — за порядком першого фото її наклейки (HU ID); те саме HU ще раз — той самий номер. */
    fun pallets(lines: List<DocLine>): Map<String, Int> =
        lines.filter { it.kind == LABEL && it.hu.isNotEmpty() }.sortedWith(compareBy({ it.at }, { it.id }))
            .map { it.hu }.distinct().withIndex().associate { (i, hu) -> hu to i + 1 }

    /**
     * Номер деліверки для сторінки без нього (з 0.8): «Page 2 of 3» без номера — це продовження деліверки, яку знімали
     * перед нею (номер 900… є лише на першій сторінці). Нова деліверка з номером — нова група.
     */
    fun noteNumber(page: Int, pages: Int, earlier: List<DocLine>): String? {
        if (page <= 1) return null
        val last = earlier.filter { it.kind == NOTE }.maxWithOrNull(compareBy({ it.at }, { it.id })) ?: return null
        return last.dn.takeIf { it.isNotEmpty() && last.page in 1 until page && (pages == 0 || last.pages == 0 || last.pages == pages) }
    }

    /**
     * Скільки цього SKU на наклейці палети, яку зараз розбирають (0.9.3), — без вгадування: палета та, з якої приймали
     * попереднє SKU ([previous]: PA і SKU), і там є це SKU; або це SKU лише на одній наклейці. Інакше — null (поле
     * лишається порожнім). Непрочитана кількість (0) — теж null.
     */
    fun onCurrentPallet(pa: String, sku: String, previous: Pair<String, String>?, lines: List<DocLine>): Long? {
        if (sku.isEmpty()) return null
        val labels = unique(lines).filter { it.kind == LABEL && it.hu.isNotEmpty() }
        fun huOf(p: String, s: String) = labels.filter { it.sku == s && (p.isEmpty() || it.pa.isEmpty() || it.pa == p) }
        val mine = huOf(pa, sku).groupBy { it.hu }.mapValues { (_, l) -> l.sumOf { it.qty } }
        if (mine.isEmpty()) return null
        val prevHu = previous?.let { (p, s) -> huOf(p, s).map { it.hu }.toSet() }.orEmpty()
        val here = mine.filterKeys { it in prevHu }
        val qty = when {
            here.size == 1 -> here.values.first()
            here.isEmpty() && mine.size == 1 -> mine.values.first()
            else -> return null
        }
        return qty.takeIf { it > 0 }
    }

    /** Рядки без повторів: та сама наклейка чи сторінка деліверки, знята двічі, рахується раз (більша кількість). */
    fun unique(lines: List<DocLine>): List<DocLine> =
        lines.groupBy { listOf(it.kind, if (it.kind == NOTE) it.dn else it.hu, it.pos, it.pa, it.sku) }
            .values.map { g -> g.maxBy { it.qty } }

    fun forSku(pa: String, sku: String, lines: List<DocLine>): SkuDocs {
        if (sku.isEmpty()) return SkuDocs(emptyList(), null)
        val u = unique(lines).filter { it.sku == sku && (pa.isEmpty() || it.pa.isEmpty() || it.pa == pa) }
        val numbers = pallets(lines)
        val onLabels = u.filter { it.kind == LABEL }.groupBy { it.hu }
            .map { (hu, l) -> (numbers[hu] ?: 0) to l.sumOf { it.qty } }.sortedBy { it.first }
        val note = u.filter { it.kind == NOTE }
        return SkuDocs(onLabels, if (note.isEmpty()) null else note.sumOf { it.qty })
    }

    /** Що не сходиться (для картки «Інші фото»). Деліверка — головна: з нею звіряємо преадвайс. */
    fun issues(advices: List<Advice>, adviceLines: List<AdviceLine>, lines: List<DocLine>): List<DocIssue> {
        val u = unique(lines).filter { it.kind != TAG && it.pa.isNotEmpty() && it.pa != DISMISSED && it.sku.isNotEmpty() }
        val numbers = pallets(lines)
        val byNumber = advices.filter { it.kind == 0 && it.number.isNotEmpty() }.associateBy { it.number }
        val out = mutableListOf<DocIssue>()
        for ((pa, rows) in u.groupBy { it.pa }) {
            val advice = byNumber[pa]
            if (advice == null) {
                out += DocIssue.NoAdvice(
                    pa,
                    rows.filter { it.kind == LABEL }.mapNotNull { numbers[it.hu] }.distinct().sorted(),
                    rows.filter { it.kind == NOTE }.map { it.dn }.filter { it.isNotEmpty() }.distinct(),
                    rows.map { it.sku }.distinct().size,
                )
                continue
            }
            val mine = adviceLines.filter { it.adviceId == advice.id }
            for ((sku, r) in rows.groupBy { it.sku }) {
                val line = mine.filter { it.sku == sku }
                val note = r.filter { it.kind == NOTE }
                if (line.isEmpty()) {
                    out += DocIssue.NotInAdvice(
                        pa, sku, if (note.isNotEmpty()) note.sumOf { it.qty } else r.sumOf { it.qty },
                        oneDigitOff(sku, mine.map { it.sku }.filter { s -> s.isNotEmpty() && rows.none { it.sku == s } }),
                    )
                } else if (note.isNotEmpty() && note.all { it.qty > 0 }) {
                    val n = note.sumOf { it.qty }
                    val a = line.sumOf { it.qty }
                    if (n != a) out += DocIssue.NoteDiffers(pa, sku, n, a)
                }
            }
        }
        return out
    }

    /**
     * Преадвайс з деліверки (чи з наклейок, якщо деліверки нема): SKU, опис, кількість. Деліверка — головна; наклейки
     * сумуються по палетах.
     */
    fun adviceFrom(pa: String, lines: List<DocLine>): List<FromDoc> {
        val u = unique(lines).filter { it.pa == pa && it.sku.isNotEmpty() }
        val src = u.filter { it.kind == NOTE }.ifEmpty { u.filter { it.kind == LABEL } }
        return src.groupBy { it.sku }.map { (sku, r) ->
            FromDoc(sku, r.firstOrNull { it.description.isNotEmpty() }?.description.orEmpty(), r.sumOf { it.qty }, r.first())
        }
    }

    /**
     * PA з документа, якого нема серед преадвайсів, але схожий на один з них (до 2 цифр різниці): це той самий, лише
     * якщо збігаються й SKU (щонайменше половина SKU документа є в тому преадвайсі, і такий преадвайс один). Інакше —
     * окремий PA: номери преадвайсів часто різняться однією цифрою.
     */
    fun resolve(lines: List<DocLine>, advices: List<Advice>, adviceLines: List<AdviceLine>): Pair<List<DocLine>, List<PaFix>> {
        val real = advices.filter { it.kind == 0 && it.number.isNotEmpty() }
        val numbers = real.map { it.number }.toSet()
        val fixes = mutableMapOf<String, String>()
        for ((pa, rows) in lines.filter { it.pa.isNotEmpty() && it.pa !in numbers }.groupBy { it.pa }) {
            val skus = rows.map { it.sku }.filter { it.isNotEmpty() }.toSet()
            if (skus.isEmpty()) continue
            val fits = real.filter { distance(it.number, pa) <= 2 }.mapNotNull { a ->
                val mine = adviceLines.filter { it.adviceId == a.id }.map { it.sku }.toSet()
                val share = skus.count { it in mine }.toDouble() / skus.size
                if (share >= 0.5) a.number to share else null
            }
            val best = fits.maxByOrNull { it.second } ?: continue
            if (fits.count { it.second == best.second } == 1) fixes[pa] = best.first
        }
        if (fixes.isEmpty()) return lines to emptyList()
        return lines.map { l -> fixes[l.pa]?.let { l.copy(pa = it) } ?: l } to fixes.map { PaFix(it.key, it.value) }
    }

    /** Деліверки цього PA зняті повністю (усі сторінки, якщо видно «з N»). */
    fun noteComplete(pa: String, lines: List<DocLine>): Boolean {
        val notes = lines.filter { it.kind == NOTE && it.pa == pa }
        if (notes.isEmpty()) return false
        return notes.groupBy { it.dn }.values.all { g ->
            val pages = g.maxOf { it.pages }
            pages <= 1 || g.map { it.page }.filter { it > 0 }.distinct().size >= pages
        }
    }

    /** Звірка рядків одного преадвайсу з наклейками й деліверкою ([lines] — уже після [resolve]). */
    fun check(advice: Advice, adviceLines: List<AdviceLine>, lines: List<DocLine>): List<LineCheck> {
        val u = unique(lines).filter { it.pa == advice.number && it.sku.isNotEmpty() && it.kind != TAG }
        val numbers = pallets(lines)
        val noteRows = u.filter { it.kind == NOTE }
        val complete = noteComplete(advice.number, lines)
        return adviceLines.filter { it.adviceId == advice.id }.map { line ->
            // Непрочитана кількість на наклейці / в деліверці (0) — не помилка: просто не рахуємо її (з 0.7).
            val mine = u.filter { it.sku == line.sku && it.qty > 0 }
            val lab = mine.filter { it.kind == LABEL }
            // Те саме SKU на кількох лініях (з 0.9.9.8): документи кажуть про всі разом — звіряємо суму, а не кожен рядок.
            val same = adviceLines.filter { it.adviceId == advice.id && it.sku == line.sku && !it.skipped }
            val split = same.size > 1 && line.sku.isNotEmpty()
            val total = same.sumOf { it.qty }
            val labels = when {
                lab.isEmpty() -> null
                !split -> lab.sumOf { it.qty }
                else -> lab.sumOf { it.qty }.let { sum -> if (sum == total) line.qty else if (sum < total) null else sum }
            }
            val pallets = lab.mapNotNull { numbers[it.hu] }.distinct().sorted()
            val noteHere = mine.filter { it.kind == NOTE }
            val atPos = if (split && line.lineNo > 0) noteHere.filter { it.pos == line.lineNo }.takeIf { it.isNotEmpty() }?.sumOf { it.qty } else null
            val note = atPos ?: if (noteHere.isEmpty()) null else noteHere.sumOf { it.qty }.let { if (split && it == total) line.qty else it }
            val a = line.qty
            // «Взяти N» із суми кількох ліній — не для одного рядка.
            fun of(status: CheckStatus, likely: Long? = null, pos: String? = null) =
                LineCheck(line, labels, pallets, note, status, if (split && likely != atPos) null else likely, pos)
            when {
                line.skipped -> of(CheckStatus.SKIPPED)
                line.sku.isEmpty() -> of(CheckStatus.NO_DOCS)
                note == null && complete && u.none { it.sku == line.sku && it.kind == NOTE } -> of(
                    CheckStatus.NOT_IN_NOTE,
                    pos = noteRows.firstOrNull { line.lineNo > 0 && it.pos == line.lineNo && it.sku != line.sku }?.sku,
                )
                a <= 0 -> of(CheckStatus.ZERO, likely(a, note, labels))
                note != null && note != a -> of(CheckStatus.DIFF, likely(a, note, labels))
                // Наклейок більше, ніж чекаємо, — щось прочитано не так (менше — не всі палети зняті, це нормально).
                note == null && labels != null && labels > a -> of(CheckStatus.DIFF, labels)
                note == null && labels == null -> of(CheckStatus.NO_DOCS)
                else -> of(CheckStatus.OK)
            }
        }
    }

    /** «Скоріш за все»: число, що є у двох джерелах; інакше — деліверка; інакше — наклейки. Нулі не беремо. */
    fun likely(advice: Long, note: Long?, labels: Long?): Long? {
        val vals = listOfNotNull(advice.takeIf { it > 0 }, note?.takeIf { it > 0 }, labels?.takeIf { it > 0 })
        vals.groupBy { it }.filter { it.value.size >= 2 }.keys.firstOrNull()?.let { return it }
        return note?.takeIf { it > 0 } ?: labels?.takeIf { it > 0 && advice <= 0 }
    }

    private fun distance(a: String, b: String): Int {
        if (a.length != b.length) return maxOf(a.length, b.length)
        return a.indices.count { a[it] != b[it] }
    }
}
