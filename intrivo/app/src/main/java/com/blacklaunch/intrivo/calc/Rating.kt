package com.blacklaunch.intrivo.calc

import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Delivery
import com.blacklaunch.intrivo.data.Discrepancy
import com.blacklaunch.intrivo.data.Receipt
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Частина обсягу на рівні: що рахуємо і скільки треба на рівень (0,1 бала за повну). */
enum class Part(val norm: Int) { PA(100), SKU(1000), NEW(100), PALLET(100), CONTAINER(300) }

/** Причина зниження. */
enum class Drop { IDLE, SHORT, OVER }

/** Рядок причини під рейтингом: «−0,1 · за неактивність». */
data class DropLine(val reason: Drop, val points: Double)

/** Досягнення (без балів): категорія, сходинки й скільки вже є. */
enum class Badge(val steps: List<Int>) {
    NEW(listOf(1, 10, 50, 100, 500, 1000)),
    SKU(listOf(1, 100, 500, 1000, 5000, 10000)),
    PA(listOf(1, 10, 50, 100, 500, 1000)),
    CONTAINER(listOf(1, 10, 50, 100, 300, 1000)),
    PALLET(listOf(1, 10, 50, 100, 500, 1000)),
    DAYS(listOf(5, 10, 20, 40, 60, 100)),
    CLEAN(listOf(5, 10, 25, 50, 100, 200)),
}

data class RatingState(
    /** Бали 0…13 (після 10 — зірки). */
    val score: Double,
    /** Скільки рівнів закрито (обидві частини повні); від цього — норми поточного рівня. */
    val levelsDone: Int,
    /** Обсяг на поточному рівні: скільки набрано за кожною частиною (до норми). */
    val counts: Map<Part, Int>,
    /** Регулярність і якість на поточному рівні: 0…0,5. */
    val quality: Double,
    /** Брак / надлишок на поточному рівні (1 + 1 без зняття). */
    val shorts: Int,
    val overs: Int,
    /** Зниження після останнього набору — рядки причини (порожньо — нічого не знято). */
    val drops: List<DropLine>,
    /** Усього за весь час — для досягнень. */
    val totals: Map<Badge, Int>,
    /** Поточні серії: робочі дні з закритими доставками, доставки без браку й надлишку. */
    val dayRun: Int,
    val cleanRun: Int,
) {
    /** Рівень за балами: 0…10 (після 10 — зірки). */
    val level: Int get() = min(10, floor(score + EPS).toInt())
    val stars: Int get() = min(Rating.MAX_STARS, max(0, floor(score + EPS).toInt() - 10))

    companion object {
        const val EPS = 1e-9
        val EMPTY = RatingState(0.0, 0, Part.entries.associateWith { 0 }, 0.0, 0, 0, emptyList(), Badge.entries.associateWith { 0 }, 0, 0)
    }
}

/**
 * Рейтинг (C · 0.9.5, схема погоджена 19.12): рахунок «набрано − знято».
 *
 * Кожен рівень = 1,0: обсяг 0,5 (5 частин × 0,1, лінійно до норми [Part.norm], надлишок не переходить) + регулярність і
 * якість 0,5 (+0,05 за 5 робочих днів поспіль із закритими доставками, +0,05 за 5 доставок поспіль без браку й
 * надлишку). Рівень закрито, коли повні обидві частини, — далі ті самі норми з нуля.
 *
 * Зниження (видно, саме не повертається — лише новими балами): після 3 робочих днів без прийому −0,02 за кожен
 * наступний робочий день; брак і надлишок — 1 + 1 на рівень без зняття, кожен понад −0,02.
 *
 * Рахується лише своє: SKU прийняте (не «Не приїхало», не «Прийнято колегою», не лише брак); PA — закриті всі рядки,
 * жодного колеги; доставка — закрита, і всі її PA закриті так само. Контейнер — є SKU «Розкласти».
 * Робочий день — пн–пт. Події впорядковано за часом, тож рейтинг однаковий, хоч коли його рахувати.
 */
object Rating {
    const val GAIN = 0.1
    const val SERIES = 0.05
    const val QUALITY_MAX = 0.5
    const val IDLE_FREE_DAYS = 3
    const val IDLE_DROP = 0.02
    const val ERROR_DROP = 0.02
    const val SERIES_LEN = 5
    const val MAX_STARS = 3
    private const val MAX_LEVELS = 10 + MAX_STARS

    private sealed class Ev(val at: Long, val order: Int) {
        class Count(at: Long, val part: Part) : Ev(at, 0)
        class Quality(at: Long) : Ev(at, 1)
        class Error(at: Long, val kind: Drop) : Ev(at, 2)
        class Idle(at: Long) : Ev(at, 3)
    }

    fun compute(
        deliveries: List<Delivery>,
        advices: List<Advice>,
        lines: List<AdviceLine>,
        receipts: List<Receipt>,
        discrepancies: List<Discrepancy>,
        now: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): RatingState {
        val real = advices.filter { it.kind == 0 }
        val colleague = discrepancies.filter { it.kind == Discrepancy.COLLEAGUE }.map { it.lineId }.toSet()
        val lastReceipt = receipts.groupBy { it.lineId }.mapValues { (_, r) -> r.maxOf { it.at } }
        val lastDisc = discrepancies.groupBy { it.lineId }.mapValues { (_, r) -> r.maxOf { it.at } }
        val byAdvice = lines.groupBy { it.adviceId }
        val byDelivery = real.groupBy { it.deliveryId }
        val delivery = deliveries.associateBy { it.id }
        fun mine(l: AdviceLine) = l.done && !l.skipped && l.received > 0 && l.id !in colleague
        fun lineAt(l: AdviceLine, d: Delivery?): Long = max(lastReceipt[l.id] ?: 0L, lastDisc[l.id] ?: 0L).takeIf { it > 0 } ?: d?.closedAt ?: d?.createdAt ?: 0L
        fun full(ls: List<AdviceLine>) = ls.isNotEmpty() && ls.all { it.done } && ls.none { it.id in colleague } && ls.any(::mine)

        val events = mutableListOf<Ev>()
        val totals = Badge.entries.associateWith { 0 }.toMutableMap()
        for (a in real) {
            val d = delivery[a.deliveryId] ?: continue
            val ls = byAdvice[a.id].orEmpty()
            ls.filter(::mine).forEach { l ->
                events += Ev.Count(lineAt(l, d), Part.SKU)
                if (l.newProduct) events += Ev.Count(lineAt(l, d), Part.NEW)
            }
            if (full(ls)) events += Ev.Count(ls.maxOf { lineAt(it, d) }, Part.PA)
        }
        // Закриті доставки за часом: палетна / контейнер, серія без браку й надлишку.
        val closed = deliveries.filter { d ->
            d.closedAt != null && byDelivery[d.id].orEmpty().let { adv -> adv.isNotEmpty() && adv.all { full(byAdvice[it.id].orEmpty()) } }
        }.sortedBy { it.closedAt }
        val protocol = discrepancies.filter { Discrepancy.onProtocol(it.kind) }.map { it.deliveryId }.toSet()
        var cleanRun = 0
        var bestClean = 0
        for (d in closed) {
            val ls = byDelivery[d.id].orEmpty().flatMap { byAdvice[it.id].orEmpty() }
            events += Ev.Count(d.closedAt!!, if (ls.any { Deliveries.layout(it, d) }) Part.CONTAINER else Part.PALLET)
            if (d.id in protocol) cleanRun = 0 else {
                cleanRun++
                bestClean = max(bestClean, cleanRun)
                if (cleanRun % SERIES_LEN == 0) events += Ev.Quality(d.closedAt)
            }
        }
        discrepancies.forEach { x ->
            when (x.kind) {
                Discrepancy.SHORT -> events += Ev.Error(x.at, Drop.SHORT)
                Discrepancy.OVER -> events += Ev.Error(x.at, Drop.OVER)
            }
        }

        // Дні: серія робочих днів із закритими доставками і неактивність (робочі дні без жодного прийому).
        fun day(t: Long): LocalDate = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        fun endOf(d: LocalDate): Long = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        fun working(d: LocalDate) = d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY
        val closedDays = closed.map { day(it.closedAt!!) }.toSet()
        val activeDays = receipts.map { day(it.at) }.toSet()
        val today = day(now)
        var dayRun = 0
        var bestDays = 0
        val first = (closedDays + activeDays).minOrNull()
        if (first != null) {
            var idle = 0
            var dd: LocalDate = first
            while (dd <= today) {
                val finished = dd < today
                if (working(dd)) {
                    if (dd in closedDays) {
                        dayRun++
                        bestDays = max(bestDays, dayRun)
                        if (dayRun % SERIES_LEN == 0) events += Ev.Quality(endOf(dd))
                    } else if (finished) dayRun = 0
                    if (dd in activeDays) idle = 0 else if (finished) {
                        idle++
                        if (idle > IDLE_FREE_DAYS) events += Ev.Idle(endOf(dd))
                    }
                } else if (dd in activeDays) idle = 0
                dd = dd.plusDays(1)
            }
        }

        // Події по черзі: набір — у межах поточного рівня, зниження — з рахунку.
        var score = 0.0
        var levels = 0
        val counts = Part.entries.associateWith { 0 }.toMutableMap()
        var quality = 0.0
        var shorts = 0
        var overs = 0
        var drops = mutableListOf<Pair<Drop, Double>>()
        fun volume(c: Map<Part, Int>) = c.entries.sumOf { (p, n) -> GAIN * min(n, p.norm) / p.norm }
        fun gain(g: Double) {
            if (g <= 0) return
            score = min(MAX_LEVELS.toDouble(), score + g)
            drops = mutableListOf()
        }
        // Рядок причини — скільки знімається за правилом (−0,02 за день), навіть коли балів було менше (з нуля не знімаємо).
        fun drop(kind: Drop, p: Double) {
            score = max(0.0, score - p)
            drops += kind to p
        }
        fun maybeClose() {
            if (levels >= MAX_LEVELS) return
            if (Part.entries.all { counts.getValue(it) >= it.norm } && quality >= QUALITY_MAX - RatingState.EPS) {
                levels++
                Part.entries.forEach { counts[it] = 0 }
                quality = 0.0; shorts = 0; overs = 0
            }
        }
        for (e in events.sortedWith(compareBy({ it.at }, { it.order }))) {
            when (e) {
                is Ev.Count -> {
                    totals[e.part.badge()] = totals.getValue(e.part.badge()) + 1
                    if (levels >= MAX_LEVELS) continue
                    val before = volume(counts)
                    counts[e.part] = min(e.part.norm, counts.getValue(e.part) + 1)
                    gain(volume(counts) - before)
                    maybeClose()
                }
                is Ev.Quality -> {
                    if (levels >= MAX_LEVELS) continue
                    val g = min(SERIES, QUALITY_MAX - quality)
                    quality += g
                    gain(g)
                    maybeClose()
                }
                is Ev.Error -> if (e.kind == Drop.SHORT) { if (++shorts > 1) drop(Drop.SHORT, ERROR_DROP) } else { if (++overs > 1) drop(Drop.OVER, ERROR_DROP) }
                is Ev.Idle -> drop(Drop.IDLE, IDLE_DROP)
            }
        }
        totals[Badge.DAYS] = bestDays
        totals[Badge.CLEAN] = bestClean
        return RatingState(
            score, levels, counts.toMap(), quality, shorts, overs,
            drops.groupBy { it.first }.map { (k, v) -> DropLine(k, v.sumOf { it.second }) },
            totals.toMap(), dayRun, cleanRun,
        )
    }

    private fun Part.badge(): Badge = when (this) {
        Part.PA -> Badge.PA
        Part.SKU -> Badge.SKU
        Part.NEW -> Badge.NEW
        Part.PALLET -> Badge.PALLET
        Part.CONTAINER -> Badge.CONTAINER
    }

    /** Назва рівня за номером: 0 Стажер, 1–2 Новачок, 3–4 Вмілий, 5–6 Профі, 7–8 Майстер, 9–10 Супермайстер. */
    fun rank(level: Int): Int = when {
        level <= 0 -> 0
        level <= 2 -> 1
        level <= 4 -> 2
        level <= 6 -> 3
        level <= 8 -> 4
        else -> 5
    }

    /** Скільки сходинок досягнення відкрито. */
    fun stepsOpen(b: Badge, value: Int): Int = b.steps.count { value >= it }
}
