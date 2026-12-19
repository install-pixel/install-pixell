package com.blacklaunch.intrivo.calc

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/**
 * Історія на головному (з 0.9.4.1): Сьогодні → незакінчені з минулих днів → цей тиждень → минулі тижні цього місяця
 * (згорнуті) → місяці цього року → роки. Місяць розгортається в тижні, рік — у місяці. Тиждень — з понеділка; тиждень
 * на межі місяців є в обох місяцях, у кожному — лише доставки свого місяця. Кожна доставка — рівно в одному місці.
 */
object HistoryTree {

    /** Доставка для групування: id, коли створена, чи ще відкрита. */
    data class Entry(val id: Long, val time: Long, val open: Boolean)

    enum class Kind { WEEK, MONTH, YEAR }

    /** Згорнута група: [key] — для запам'ятовування розгорнутих; [ids] — усі доставки всередині (найновіші першими). */
    data class Group(
        val key: String,
        val kind: Kind,
        val from: LocalDate,
        val to: LocalDate,
        val ids: List<Long>,
        val children: List<Group> = emptyList(),
    )

    data class Tree(
        val today: List<Long>,
        val unfinished: List<Long>,
        val week: List<Long>,
        val groups: List<Group>,
    ) {
        val isEmpty get() = today.isEmpty() && unfinished.isEmpty() && week.isEmpty() && groups.isEmpty()
    }

    fun build(entries: List<Entry>, now: Long, zone: ZoneId = ZoneId.systemDefault()): Tree {
        val todayDate = date(now, zone)
        val weekStart = monday(todayDate)
        val sorted = entries.sortedByDescending { it.time }
        val today = sorted.filter { !date(it.time, zone).isBefore(todayDate) }
        val older = sorted.filter { date(it.time, zone).isBefore(todayDate) }
        val unfinished = older.filter { it.open }
        val rest = older.filter { !it.open }
        val week = rest.filter { !date(it.time, zone).isBefore(weekStart) }
        val past = rest.filter { date(it.time, zone).isBefore(weekStart) }.map { it to date(it.time, zone) }

        val thisMonth = YearMonth.from(todayDate)
        val groups = mutableListOf<Group>()
        // Минулі тижні цього місяця — одразу тижнями.
        groups += weeks(past.filter { YearMonth.from(it.second) == thisMonth }, thisMonth)
        // Місяці цього року.
        past.filter { YearMonth.from(it.second).let { m -> m != thisMonth && m.year == todayDate.year } }
            .groupBy { YearMonth.from(it.second) }.toSortedMap(reverseOrder())
            .forEach { (m, list) -> groups += month(m, list) }
        // Роки.
        past.filter { it.second.year < todayDate.year }.groupBy { it.second.year }.toSortedMap(reverseOrder())
            .forEach { (y, list) ->
                val months = list.groupBy { YearMonth.from(it.second) }.toSortedMap(reverseOrder()).map { (m, l) -> month(m, l) }
                groups += Group("y$y", Kind.YEAR, LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31), list.map { it.first.id }, months)
            }
        return Tree(today.map { it.id }, unfinished.map { it.id }, week.map { it.id }, groups)
    }

    private fun month(m: YearMonth, list: List<Pair<Entry, LocalDate>>) =
        Group("m$m", Kind.MONTH, m.atDay(1), m.atEndOfMonth(), list.map { it.first.id }, weeks(list, m))

    /** Тижні всередині місяця; ключ містить місяць, бо тиждень на межі є в обох. */
    private fun weeks(list: List<Pair<Entry, LocalDate>>, m: YearMonth): List<Group> =
        list.groupBy { monday(it.second) }.toSortedMap(reverseOrder()).map { (mon, l) ->
            Group("w$m/$mon", Kind.WEEK, mon, mon.plusDays(6), l.map { it.first.id })
        }

    private fun date(time: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()

    private fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}
