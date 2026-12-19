package com.blacklaunch.intrivo.calc

import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Delivery
import com.blacklaunch.intrivo.data.Receipt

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

/**
 * Рекорди з історії (з 0.9.6.1): щоразу рахуються з усіх закритих доставок, а не записуються раз при закритті —
 * тож старі числа (до «лише прийнятого») і видалені доставки в рекорди більше не потрапляють.
 */
object Records {
    /** Закрита доставка: [pallets] — прийоми ONEWAY; [mine] — лише прийняте ([Deliveries.mine]). */
    class Closed(val name: String, val startedAt: Long, val closedAt: Long, val pallets: Long, val mine: Deliveries.Mine)

    data class Best(val pallets: Record?, val weight: Record?, val skus: Record?, val shift: Record?)

    /**
     * [shiftOf] — для початку доставки: номер зміни й початок саме цієї зміни (того дня); null — поза змінами.
     * Рівні значення — рекорд лишається за першою доставкою.
     */
    fun best(list: List<Closed>, shiftOf: (Long) -> Pair<Int, Long>?): Best {
        val sorted = list.sortedBy { it.closedAt }
        fun top(value: (Closed) -> Double): Record? {
            var best: Closed? = null
            var bestV = 0.0
            sorted.forEach { c -> val v = value(c); if (v > bestV) { best = c; bestV = v } }
            return best?.let { Record(bestV, it.name, it.closedAt) }
        }
        val shift = sorted.mapNotNull { c -> shiftOf(c.startedAt)?.let { it to c } }
            .groupBy({ it.first }, { it.second })
            .map { (key, cs) -> Record(cs.sumOf { it.pallets }.toDouble(), key.first.toString(), cs.maxOf { it.closedAt }) }
            .filter { it.value > 0 }
            .sortedBy { it.time }
            .fold(null as Record?) { acc, r -> if (acc == null || r.value > acc.value) r else acc }
        return Best(
            pallets = top { it.pallets.toDouble() },
            weight = top { it.mine.kg ?: 0.0 },
            skus = top { it.mine.skus.toDouble() },
            shift = shift,
        )
    }
}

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

/**
 * Підсумок доставки, як його бачить людина: SKU й PA готові, палети ONEWAY і вузики CRTN (з прийомів), одиниць
 * прийнято, і — лише для SKU, які розкладаємо з контейнера, — скільки палет ще вийде.
 */
/** Що показати на картці доставки: палети, з ≈ скількох (лише контейнер), готовність % (лише контейнер). */
data class DeliveryCard(val pallets: Int, val palletsAbout: Long?, val ready: Int?)

data class DeliverySummary(
    val skus: Int,
    val skusDone: Int,
    val advices: Int,
    val advicesDone: Int,
    val pallets: Int,
    val carts: Int,
    val units: Long,
    /** Скільки палет ще вийде з SKU «Розкласти» (не готових); null — таких SKU немає. */
    val layoutLeft: Long?,
    /** SKU «Розкласти» без упаковки — їхні палети не пораховані. */
    val layoutUnknown: Int,
    val weightKg: Double?,
)

/** За зміну — за фактом: прийоми, що потрапили в межі зміни (з усіх доставок). */
data class ShiftFact(val shift: Int, val deliveries: Int, val pallets: Int, val carts: Int, val units: Long)

object Deliveries {
    /** Цей рядок розкладаємо з контейнера (а не приймаємо готові палети). */
    fun layout(l: AdviceLine, d: Delivery): Boolean = l.mode == 1 || (l.mode == 0 && !d.onPallets)

    fun summary(d: Delivery, advices: List<Advice>, lines: List<AdviceLine>, receipts: List<Receipt>): DeliverySummary {
        val byAdvice = lines.groupBy { it.adviceId }
        val lay = lines.filter { layout(it, d) && !it.done }
        val calc = lay.map { l -> Pallets.calc(PalletInput((l.qty - l.received).coerceAtLeast(0), l.unitsPerBox, l.boxesPerPallet)) }
        val unknown = lay.zip(calc).count { (l, r) -> r == null || l.unitsPerBox == Pallets.PLACEHOLDER || l.boxesPerPallet == Pallets.PLACEHOLDER }
        val weighed = advices.mapNotNull { it.weightKg }
        return DeliverySummary(
            skus = lines.size,
            skusDone = lines.count { it.done },
            advices = advices.size,
            advicesDone = advices.count { a -> byAdvice[a.id].orEmpty().let { it.isNotEmpty() && it.all { l -> l.done } } },
            pallets = receipts.filter { !it.cart }.sumOf { it.pallets },
            carts = receipts.filter { it.cart }.sumOf { it.pallets },
            units = receipts.sumOf { it.qty },
            layoutLeft = if (lay.isEmpty()) null else calc.sumOf { it?.totalPallets ?: 0L },
            layoutUnknown = unknown,
            weightKg = weighed.takeIf { it.isNotEmpty() }?.sum(),
        )
    }

    /**
     * Картка доставки на головному (0.9.4). Палета — прийом ONEWAY (CRTN палетою не рахуємо). Контейнер (є SKU «Розкласти»)
     * — ще й скільки палет орієнтовно всього ([palletsAbout]) і готовність у відсотках, зважено: SKU, палети, одиниці.
     */
    fun card(d: Delivery, summary: DeliverySummary, lines: List<AdviceLine>): DeliveryCard {
        val container = lines.any { layout(it, d) }
        if (!container) return DeliveryCard(summary.pallets, null, null)
        val about = summary.layoutLeft?.let { summary.pallets + it }
        val parts = buildList {
            if (summary.skus > 0) add(summary.skusDone.toDouble() / summary.skus)
            if (about != null && about > 0) add((summary.pallets.toDouble() / about).coerceAtMost(1.0))
            val expected = lines.filter { it.qty > 0 }
            val total = expected.sumOf { it.qty }
            if (total > 0) add(expected.sumOf { minOf(it.received, it.qty) }.toDouble() / total)
        }
        val ready = if (parts.isEmpty()) null else (parts.average() * 100).toInt().coerceIn(0, 100)
        return DeliveryCard(summary.pallets, about, ready)
    }

    fun shiftFact(shift: Int, range: LongRange, receipts: List<Receipt>): ShiftFact {
        val inShift = receipts.filter { it.at in range }
        return ShiftFact(
            shift, inShift.map { it.deliveryId }.toSet().size,
            inShift.filter { !it.cart }.sumOf { it.pallets }, inShift.filter { it.cart }.sumOf { it.pallets }, inShift.sumOf { it.qty },
        )
    }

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

    /** Що зробив сам (рекорди, рейтинг): прийняті SKU, повністю закриті PA, вага. */
    data class Mine(val skus: Int, val closedAdvices: Int, val kg: Double?)

    /**
     * Лише прийняте (з 0.9.4.3): SKU — рядок закритий і щось прийнято (не «Не приїхало», не «Прийнято колегою», не
     * лише брак); PA — закриті всі його рядки, жодного колеги, і хоч одне SKU прийняте. Вага PA — уся, якщо PA закритий
     * і всі сторінки на місці; інакше за прийнятими SKU: відома вага одиниці × прийнято, а як ні — частка ваги PA
     * (1 SKU з 4 → чверть).
     */
    fun mine(advices: List<Advice>, lines: List<AdviceLine>, discrepancies: List<com.blacklaunch.intrivo.data.Discrepancy>, weights: Map<String, Double>): Mine {
        val colleague = discrepancies.filter { it.kind == com.blacklaunch.intrivo.data.Discrepancy.COLLEAGUE }.map { it.lineId }.toSet()
        fun mineLine(l: AdviceLine) = l.done && !l.skipped && l.received > 0 && l.id !in colleague
        val byAdvice = lines.groupBy { it.adviceId }
        var skus = 0
        var closed = 0
        var kg: Double? = null
        advices.forEach { a ->
            val ls = byAdvice[a.id].orEmpty()
            val my = ls.filter(::mineLine)
            if (my.isEmpty()) return@forEach
            skus += my.size
            val full = ls.all { it.done } && ls.none { it.id in colleague }
            if (full) closed++
            val w = a.weightKg
            val part = if (w != null && a.complete && full) w
            else my.mapNotNull { l -> weights[l.sku]?.times(l.received) ?: w?.takeIf { a.complete }?.div(ls.size) }.takeIf { it.isNotEmpty() }?.sum()
            if (part != null) kg = (kg ?: 0.0) + part
        }
        return Mine(skus, closed, kg)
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
