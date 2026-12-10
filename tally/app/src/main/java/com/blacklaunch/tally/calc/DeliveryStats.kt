package com.blacklaunch.tally.calc

import com.blacklaunch.tally.data.Advice
import com.blacklaunch.tally.data.AdviceLine

/*
 * Підсумки доставки: палети, коробки, вага — і «цікаве», яке ніхто не рахує. Плюс довідник ваги, що вчиться:
 * з преадвайсу, де вагу можна поділити однозначно, запам'ятовуємо вагу однієї одиниці SKU. Чистий Kotlin, з тестами.
 */

fun AdviceLine.pallets(): PalletResult? = Pallets.calc(PalletInput(qty, unitsPerBox, boxesPerPallet))

data class DeliveryStats(
    val advices: Int,
    val lines: Int,
    val linesDone: Int,
    val pallets: Long,
    val fullPallets: Long,
    val partialPallets: Long,
    val boxes: Long,
    val loose: Long,
    val units: Long,
    /** Вага всіх преадвайсів (з шапки); null — жодної не знаємо. */
    val weightKg: Double?,
    /** Вага преадвайсів, у яких усі рядки готові. */
    val weightDoneKg: Double,
    /** Скільки преадвайсів повністю готові. */
    val advicesDone: Int,
    /** Середня вага палети (за преадвайсами, у яких відома вага). */
    val avgPalletKg: Double?,
    /** Середнє заповнення неповних палет, 0..1. */
    val avgPartialFill: Double?,
    /** Найважчий преадвайс: номер і вага. */
    val heaviest: Pair<String, Double>?,
    /** Рядки без упаковки (заглушка 9999 чи не прочиталось) — їхні палети не пораховані. */
    val unknownLines: Int,
)

object Deliveries {
    fun stats(advices: List<Advice>, lines: List<AdviceLine>): DeliveryStats {
        val byAdvice = lines.groupBy { it.adviceId }
        val results = lines.associateWith { it.pallets() }
        val ok = results.values.filterNotNull()
        val partials = ok.filter { it.hasPartial }
        val doneAdvices = advices.filter { a -> byAdvice[a.id].orEmpty().let { it.isNotEmpty() && it.all { l -> l.done } } }
        val weighed = advices.filter { it.weightKg != null }
        val weighedPallets = weighed.sumOf { a -> byAdvice[a.id].orEmpty().sumOf { results[it]?.totalPallets ?: 0L } }
        return DeliveryStats(
            advices = advices.size,
            lines = lines.size,
            linesDone = lines.count { it.done },
            pallets = ok.sumOf { it.totalPallets },
            fullPallets = ok.sumOf { it.fullPallets },
            partialPallets = partials.size.toLong(),
            boxes = ok.sumOf { it.boxes },
            loose = ok.sumOf { it.looseUnits },
            units = lines.sumOf { it.qty },
            weightKg = weighed.takeIf { it.isNotEmpty() }?.sumOf { it.weightKg!! },
            weightDoneKg = doneAdvices.sumOf { it.weightKg ?: 0.0 },
            advicesDone = doneAdvices.size,
            avgPalletKg = if (weighedPallets > 0) weighed.sumOf { it.weightKg!! } / weighedPallets else null,
            avgPartialFill = partials.takeIf { it.isNotEmpty() }?.map { it.partialUnits.toDouble() / it.unitsPerFullPallet }?.average(),
            heaviest = weighed.maxByOrNull { it.weightKg!! }?.let { it.number to it.weightKg!! },
            unknownLines = results.count { (l, r) -> r == null || l.unitsPerBox == Pallets.PLACEHOLDER || l.boxesPerPallet == Pallets.PLACEHOLDER },
        )
    }

    /**
     * Вага рядка (≈): преадвайс з одним SKU — уся його вага; відома вага одиниці — × кількість; усі інші рядки
     * відомі — решта ваги преадвайсу. null — не знаємо.
     */
    fun lineWeight(line: AdviceLine, advice: Advice, siblings: List<AdviceLine>, weights: Map<String, Double>): Double? {
        val w = advice.weightKg
        if (w != null && advice.complete && siblings.size == 1) return w
        weights[line.sku]?.let { return it * line.qty }
        if (w == null || !advice.complete) return null
        val others = siblings.filter { it.id != line.id }
        val known = others.map { o -> weights[o.sku]?.times(o.qty) ?: return null }.sum()
        return (w - known).takeIf { it > 0 }
    }

    /**
     * Чого навчитись із преадвайсу: вага одиниці SKU, якщо її можна вивести однозначно — преадвайс з одним SKU або
     * всі SKU, крім одного, уже відомі. Лише коли всі сторінки преадвайсу на місці (інакше рядків може бракувати).
     */
    fun learn(advice: Advice, lines: List<AdviceLine>, weights: Map<String, Double>): Map<String, Double> {
        val w = advice.weightKg ?: return emptyMap()
        if (!advice.complete || lines.isEmpty() || lines.any { it.sku.isBlank() || it.qty <= 0 }) return emptyMap()
        if (lines.map { it.sku }.toSet().size != lines.size) return emptyMap()
        val unknown = lines.filter { it.sku !in weights }
        if (unknown.size != 1) return emptyMap()
        val u = unknown.single()
        val rest = w - lines.filter { it !== u }.sumOf { weights.getValue(it.sku) * it.qty }
        if (rest <= 0) return emptyMap()
        return mapOf(u.sku to rest / u.qty)
    }
}
