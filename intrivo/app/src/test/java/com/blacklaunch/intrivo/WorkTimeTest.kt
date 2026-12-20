package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.WorkTime
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class WorkTimeTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private fun at(h: Int, m: Int, day: Int = 10) = LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()
    private val min = 60_000L

    @Test
    fun oneShiftMinusBreak() {
        // 9:00–12:00, перерва 10:30–11:00 — 2 год 30 хв.
        val r = WorkTime.of(at(9, 0), at(12, 0), listOf(at(9, 40), at(11, 20)), zone)
        assertEquals(150 * min, r.totalMs)
        assertEquals(1, r.days.size)
    }

    @Test
    fun twoDaysSummed() {
        // 10.12 15:00–18:00 (прийоми до 18:00), 11.12 з 7:00 до 9:00 — 3 год + 2 год, ніч не рахується.
        val r = WorkTime.of(at(15, 0), at(9, 0, 11), listOf(at(16, 0), at(18, 0), at(7, 0, 11), at(8, 0, 11)), zone)
        assertEquals(listOf(LocalDate.of(2026, 12, 10), LocalDate.of(2026, 12, 11)), r.days.map { it.date })
        assertEquals(180 * min, r.days[0].ms)
        assertEquals(120 * min, r.days[1].ms)
        assertEquals(300 * min, r.totalMs)
    }

    @Test
    fun longGapInsideShiftCounts() {
        // Година без прийомів у тій самій зміні — це робота (рахували, шукали), не пауза.
        val r = WorkTime.of(at(7, 0), at(10, 0), listOf(at(7, 10), at(9, 30)), zone)
        assertEquals(180 * min, r.totalMs)
    }

    @Test
    fun pauseBetweenShiftsSameDay() {
        // 1-ша зміна 12:00–13:00, далі лише о 20:00–21:00 — пауза між змінами; перерва 18:30–19:00 поза сеансами.
        val r = WorkTime.of(at(12, 0), at(21, 0), listOf(at(13, 0), at(20, 0)), zone)
        assertEquals(120 * min, r.totalMs)
        assertEquals(1, r.days.size)
    }
}
