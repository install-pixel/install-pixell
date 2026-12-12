package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.calc.Shifts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ShiftsTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private fun at(h: Int, m: Int, day: Int = 10) = LocalDateTime.of(2026, 12, day, h, m).atZone(zone).toInstant().toEpochMilli()
    private val min = 60_000L

    @Test
    fun whichShift() {
        assertEquals(1, Shifts.of(at(6, 0), zone)?.number)
        assertEquals(1, Shifts.of(at(13, 59), zone)?.number)
        assertEquals(2, Shifts.of(at(14, 0), zone)?.number)
        assertEquals(2, Shifts.of(at(21, 59), zone)?.number)
        assertNull(Shifts.of(at(22, 30), zone))
        assertNull(Shifts.of(at(5, 0), zone))
    }

    @Test
    fun breakOverlap() {
        // Уся перерва другої зміни всередині.
        assertEquals(30 * min, Shifts.breakOverlap(at(17, 0), at(20, 0), zone))
        // Почали посеред перерви.
        assertEquals(15 * min, Shifts.breakOverlap(at(10, 45), at(12, 0), zone))
        // Без перерви.
        assertEquals(0L, Shifts.breakOverlap(at(14, 0), at(18, 0), zone))
        // Через обидві перерви.
        assertEquals(60 * min, Shifts.breakOverlap(at(9, 0), at(20, 0), zone))
        // Через ніч — перерви наступного дня теж.
        assertEquals(30 * min, Shifts.breakOverlap(at(21, 0), at(11, 0, day = 11), zone))
    }

    @Test
    fun bounds() {
        val r = Shifts.bounds(Shifts.SECOND, at(16, 0), zone)
        assertEquals(at(14, 0), r.first)
        assertEquals(at(22, 0) - 1, r.last)
    }

    @Test
    fun searchByEnd() {
        assertEquals(2, Deliveries.match("4932501844", "1844"))
        assertEquals(1, Deliveries.match("4932501844", "2501"))
        assertEquals(0, Deliveries.match("4932501844", "9999"))
        assertEquals(0, Deliveries.match("", "1844"))
    }

    @Test
    fun hoursMinutes() {
        assertEquals(1L to 35L, Shifts.hoursMinutes(95 * min + 30_000))
    }
}
