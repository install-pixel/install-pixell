package com.blacklaunch.intrivo.calc

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/*
 * Зміни складу: 1-ша — 6:00–14:00 (перерва 10:30–11:00), 2-га — 14:00–22:00 (перерва 18:30–19:00). Звідси —
 * до якої зміни належить доставка, скільки перерви припало на її час і межі поточної зміни (для «за зміну»).
 * Чистий Kotlin, з тестами.
 */
object Shifts {
    data class Shift(val number: Int, val start: LocalTime, val end: LocalTime, val breakStart: LocalTime, val breakEnd: LocalTime)

    val FIRST = Shift(1, LocalTime.of(6, 0), LocalTime.of(14, 0), LocalTime.of(10, 30), LocalTime.of(11, 0))
    val SECOND = Shift(2, LocalTime.of(14, 0), LocalTime.of(22, 0), LocalTime.of(18, 30), LocalTime.of(19, 0))
    private val ALL = listOf(FIRST, SECOND)

    /** Зміна, у яку припадає [time]; null — поза змінами (ніч). */
    fun of(time: Long, zone: ZoneId = ZoneId.systemDefault()): Shift? {
        val t = Instant.ofEpochMilli(time).atZone(zone).toLocalTime()
        return ALL.firstOrNull { !t.isBefore(it.start) && t.isBefore(it.end) }
    }

    /** Межі зміни [shift], у яку припадає [time] (того самого дня), у мілісекундах. */
    fun bounds(shift: Shift, time: Long, zone: ZoneId = ZoneId.systemDefault()): LongRange {
        val day = Instant.ofEpochMilli(time).atZone(zone).toLocalDate()
        return ms(day, shift.start, zone) until ms(day, shift.end, zone)
    }

    /** Скільки мілісекунд перерв (обох змін, кожного дня) припало на проміжок [from]..[to]. */
    fun breakOverlap(from: Long, to: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
        if (to <= from) return 0
        var day = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        val last = Instant.ofEpochMilli(to).atZone(zone).toLocalDate()
        var total = 0L
        while (!day.isAfter(last)) {
            ALL.forEach { s ->
                val bs = ms(day, s.breakStart, zone)
                val be = ms(day, s.breakEnd, zone)
                total += (minOf(to, be) - maxOf(from, bs)).coerceAtLeast(0)
            }
            day = day.plusDays(1)
        }
        return total
    }

    private fun ms(day: LocalDate, t: LocalTime, zone: ZoneId) = day.atTime(t).atZone(zone).toInstant().toEpochMilli()

    /** Тривалість для людей: години й хвилини (округлено до хвилини вниз). */
    fun hoursMinutes(ms: Long): Pair<Long, Long> {
        val m = (ms.coerceAtLeast(0)) / 60_000
        return m / 60 to m % 60
    }
}
