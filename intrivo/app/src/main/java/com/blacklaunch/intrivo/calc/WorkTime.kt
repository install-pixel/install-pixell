package com.blacklaunch.intrivo.calc

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/*
 * Робочий час доставки (з 0.9.9.5) — замість «пауза 20 год». Береться з самих дій: початок, кожен прийом, кінець.
 * Між сусідніми діями більше 30 хв, і це вже інший день чи інша зміна, — там була пауза (як «Продовжити» в
 * [com.blacklaunch.intrivo.DeliveryViewModel.fromLastShift]): сеанс закінчується на останній дії й починається з
 * наступної. З кожного сеансу віднімаються перерви змін ([Shifts.breakOverlap]); сеанс через північ ділиться на дні.
 * Підсумок — по днях і разом.
 */
object WorkTime {
    data class Day(val date: LocalDate, val ms: Long)
    data class Result(val totalMs: Long, val days: List<Day>, val first: Long, val last: Long)

    /** Пауза — від 30 хв і через межу дня чи зміни. */
    private const val PAUSE_MS = 30 * 60_000L

    fun of(start: Long, end: Long, events: List<Long>, zone: ZoneId = ZoneId.systemDefault()): Result {
        val times = (events.filter { it in start..end } + start + end).sorted()
        val byDay = sortedMapOf<LocalDate, Long>()
        var from = times.first()
        var prev = from
        fun close(a: Long, b: Long) {
            var s = a
            while (s < b) {
                val day = Instant.ofEpochMilli(s).atZone(zone).toLocalDate()
                val midnight = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val e = minOf(b, midnight)
                byDay[day] = (byDay[day] ?: 0L) + (e - s) - Shifts.breakOverlap(s, e, zone)
                s = e
            }
        }
        for (t in times.drop(1)) {
            if (paused(prev, t, zone)) { close(from, prev); from = t }
            prev = t
        }
        close(from, prev)
        val days = byDay.map { (d, ms) -> Day(d, ms.coerceAtLeast(0)) }.filter { it.ms >= 60_000L }
        return Result(days.sumOf { it.ms }, days, start, end)
    }

    private fun paused(a: Long, b: Long, zone: ZoneId): Boolean {
        if (b - a < PAUSE_MS) return false
        val sameDay = Instant.ofEpochMilli(a).atZone(zone).toLocalDate() == Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
        val sa = Shifts.of(a, zone)
        val sb = Shifts.of(b, zone)
        return !sameDay || sa == null || sb == null || sa != sb
    }
}
