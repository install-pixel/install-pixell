package com.blacklaunch.intrivo.calc

import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Delivery

/*
 * Підсумки доставки: палети, коробки, вага — і «цікаве», яке ніхто не рахує. Плюс довідник ваги, що вчиться:
 * з преадвайсу, де вагу можна поділити однозначно, запам'ятовуємо вагу однієї одиниці SKU. Чистий Kotlin, з тестами.
 */

fun AdviceLine.pallets(): PalletResult? = Pallets.calc(PalletInput(qty, unitsPerBox, boxesPerPallet))

/** Що вже опрацьовано (підтверджені рядки): палети, коробки, одиниці, ≈ кг (null — ваги не знаємо). */
data class Progress(val pallets: Long, val boxes: Long, val loose: Long, val units: Long, val kg: Double?) {
    operator fun plus(o: Progress) = Progress(
        pallets + o.pallets, boxes + o.boxes, loose + o.loose, units + o.units,
        if (kg == null && o.kg == null) null else (kg ?: 0.0) + (o.kg ?: 0.0),
    )

    companion object {
        val ZERO = Progress(0, 0, 0, 0, null)
    }
}

/** Підсумок за зміну: скільки доставок і що опрацьовано в усіх разом. */
data class ShiftTotals(val shift: Int, val deliveries: Int, val progress: Progress)

/** Рекорд: значення, назва доставки й коли. */
data class Record(val value: Double, val name: String, val time: Long)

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

    /** Опрацьоване в доставці: лише підтверджені рядки; вага — з шапки PA (усі рядки готові) або ≈ з довідника. */
    fun progress(advices: List<Advice>, lines: List<AdviceLine>, weights: Map<String, Double>): Progress {
        val byAdvice = lines.groupBy { it.adviceId }
        var total = Progress.ZERO
        advices.forEach { a ->
            val ls = byAdvice[a.id].orEmpty()
            val done = ls.filter { it.done }
            if (done.isEmpty()) return@forEach
            val r = done.mapNotNull { it.pallets() }
            val kg = if (a.weightKg != null && a.complete && done.size == ls.size) a.weightKg
            else done.mapNotNull { lineWeight(it, a, ls, weights) }.takeIf { it.isNotEmpty() }?.sum()
            total += Progress(r.sumOf { it.totalPallets }, r.sumOf { it.boxes }, r.sumOf { it.looseUnits }, done.sumOf { it.qty }, kg)
        }
        return total
    }

    /** За зміну: доставки, що почались у межах [range], — опрацьоване в усіх разом. */
    fun shiftTotals(
        shift: Int,
        range: LongRange,
        deliveries: List<Delivery>,
        advices: List<Advice>,
        lines: List<AdviceLine>,
        weights: Map<String, Double>,
    ): ShiftTotals {
        val inShift = deliveries.filter { d -> d.startedAt?.let { it in range } == true }
        val ids = inShift.map { it.id }.toSet()
        val adv = advices.filter { it.deliveryId in ids }
        val advIds = adv.map { it.id }.toSet()
        return ShiftTotals(shift, inShift.size, progress(adv, lines.filter { it.adviceId in advIds }, weights))
    }

    /**
     * Пошук за кінцем номера (так зазвичай вписують — 4 останні цифри), далі — будь-де в номері. 0 — не підходить,
     * 2 — кінець номера, 1 — десь усередині.
     */
    fun match(number: String, query: String): Int = when {
        query.isEmpty() || number.isEmpty() -> 0
        number.endsWith(query) -> 2
        number.contains(query) -> 1
        else -> 0
    }

    /** Чистий час роботи: від початку до кінця, мінус перерви. */
    fun workMs(d: Delivery, now: Long): Long {
        val start = d.startedAt ?: return 0
        val end = d.closedAt ?: now
        return (end - start - Shifts.breakOverlap(start, end) - d.pausedMs).coerceAtLeast(0)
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
