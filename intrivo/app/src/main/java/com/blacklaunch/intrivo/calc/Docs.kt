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

/** Розбіжність між документами доставки. */
sealed interface DocIssue {
    /** PA є на наклейках чи в деліверці, а преадвайсу в доставці нема. */
    data class NoAdvice(val pa: String, val pallets: List<Int>, val notes: List<String>, val skus: Int) : DocIssue

    /** SKU є в деліверці / на наклейках, а в преадвайсі цього PA — нема. */
    data class NotInAdvice(val pa: String, val sku: String, val qty: Long) : DocIssue

    /** Деліверка каже інакше, ніж преадвайс. */
    data class NoteDiffers(val pa: String, val sku: String, val note: Long, val advice: Long) : DocIssue
}

object Docs {
    const val LABEL = 1
    const val NOTE = 2
    const val TAG = 3

    /** Номер палети — за порядком першого фото її наклейки (HU ID); те саме HU ще раз — той самий номер. */
    fun pallets(lines: List<DocLine>): Map<String, Int> =
        lines.filter { it.kind == LABEL && it.hu.isNotEmpty() }.sortedWith(compareBy({ it.at }, { it.id }))
            .map { it.hu }.distinct().withIndex().associate { (i, hu) -> hu to i + 1 }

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
        val u = unique(lines).filter { it.kind != TAG && it.pa.isNotEmpty() && it.sku.isNotEmpty() }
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
                    out += DocIssue.NotInAdvice(pa, sku, if (note.isNotEmpty()) note.sumOf { it.qty } else r.sumOf { it.qty })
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
}
