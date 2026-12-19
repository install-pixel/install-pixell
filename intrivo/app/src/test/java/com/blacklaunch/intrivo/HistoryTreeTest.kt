package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.HistoryTree
import com.blacklaunch.intrivo.calc.HistoryTree.Entry
import com.blacklaunch.intrivo.calc.HistoryTree.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class HistoryTreeTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private fun at(y: Int, mo: Int, d: Int, h: Int = 10) = LocalDateTime.of(y, mo, d, h, 0).atZone(zone).toInstant().toEpochMilli()

    // Субота 19.12.2026; тиждень — з понеділка 14.12.
    private val now = at(2026, 12, 19, 12)

    @Test
    fun sections() {
        val t = HistoryTree.build(
            listOf(
                Entry(1, at(2026, 12, 19, 7), open = false), // сьогодні, закрита
                Entry(2, at(2026, 12, 19, 9), open = true),  // сьогодні, відкрита
                Entry(3, at(2026, 12, 16), open = true),     // минулий день, не закінчена
                Entry(4, at(2026, 12, 14), open = false),    // цей тиждень
                Entry(5, at(2026, 12, 10), open = false),    // тиждень 7–13.12
                Entry(6, at(2026, 12, 2), open = false),     // тиждень 30.11–6.12, грудень
                Entry(7, at(2026, 11, 30), open = false),    // той самий тиждень, листопад
                Entry(8, at(2026, 11, 3), open = false),     // листопад
                Entry(9, at(2025, 3, 5), open = false),      // 2025
            ),
            now, zone,
        )
        assertEquals(listOf(2L, 1L), t.today)
        assertEquals(listOf(3L), t.unfinished)
        assertEquals(listOf(4L), t.week)
        assertEquals(listOf(Kind.WEEK, Kind.WEEK, Kind.MONTH, Kind.YEAR), t.groups.map { it.kind })
        assertEquals(listOf(5L), t.groups[0].ids)
        assertEquals(LocalDate.of(2026, 12, 7), t.groups[0].from)
        // Тиждень на межі: у грудні — лише грудневе, у листопаді — листопадове.
        assertEquals(listOf(6L), t.groups[1].ids)
        assertEquals(LocalDate.of(2026, 11, 30), t.groups[1].from)
        val nov = t.groups[2]
        assertEquals(listOf(7L, 8L), nov.ids)
        assertEquals(listOf(listOf(7L), listOf(8L)), nov.children.map { it.ids })
        assertEquals(LocalDate.of(2026, 11, 30), nov.children[0].from)
        assertTrue(nov.children[0].key != t.groups[1].key)
        val y = t.groups[3]
        assertEquals("y2025", y.key)
        assertEquals(listOf(9L), y.children.single().children.single().ids)
    }

    @Test
    fun eachDeliveryOnce() {
        val entries = (0 until 400).map { Entry(it.toLong(), now - it * 86_400_000L * 2, open = it % 37 == 5) }
        val t = HistoryTree.build(entries, now, zone)
        fun leaves(g: HistoryTree.Group): List<Long> = if (g.children.isEmpty()) g.ids else g.children.flatMap { leaves(it) }
        val all = t.today + t.unfinished + t.week + t.groups.flatMap { leaves(it) }
        assertEquals(entries.map { it.id }.sorted(), all.sorted())
        t.groups.forEach { g -> assertEquals(g.ids.sorted(), leaves(g).sorted()) }
    }

    @Test
    fun empty() {
        assertTrue(HistoryTree.build(emptyList(), now, zone).isEmpty)
    }

    @Test fun weekEndsAfterSaturdayShiftMatchingFriday() {
        val z = java.time.ZoneId.of("Europe/Warsaw")
        fun t(d: Int, h: Int) = java.time.LocalDateTime.of(2026, 12, d, h, 0).atZone(z).toInstant().toEpochMilli()
        // Пн 14.12 … Пт 18.12, Сб 19.12. У п'ятницю — лише 1-ша зміна.
        val first = listOf(HistoryTree.Entry(1, t(18, 9), false))
        assertEquals(t(12, 14), HistoryTree.weekBoundary(first, t(19, 13), z))
        assertEquals(t(19, 14), HistoryTree.weekBoundary(first, t(19, 15), z))
        // У п'ятницю 2-га зміна — тиждень до 22:00 суботи.
        val second = listOf(HistoryTree.Entry(2, t(18, 16), false))
        assertEquals(t(12, 14), HistoryTree.weekBoundary(second, t(19, 21), z))
        assertEquals(t(19, 22), HistoryTree.weekBoundary(second, t(19, 23), z))
        // Після межі доставки тижня — уже в папці тижня.
        val tree = HistoryTree.build(listOf(HistoryTree.Entry(3, t(16, 9), false)), t(19, 15), z)
        assertTrue(tree.week.isEmpty())
    }
}
