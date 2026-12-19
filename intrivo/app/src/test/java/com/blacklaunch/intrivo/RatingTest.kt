package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.Badge
import com.blacklaunch.intrivo.calc.Drop
import com.blacklaunch.intrivo.calc.Part
import com.blacklaunch.intrivo.calc.Rating
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Delivery
import com.blacklaunch.intrivo.data.Discrepancy
import com.blacklaunch.intrivo.data.Receipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class RatingTest {
    private val utc = ZoneOffset.UTC
    private fun t(day: Int, hour: Int = 10, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute).toInstant(utc).toEpochMilli()

    /** Набір доставок для тестів: кожна — один PA з [skus] рядками, усі прийняті. */
    private class World {
        val deliveries = mutableListOf<Delivery>()
        val advices = mutableListOf<Advice>()
        val lines = mutableListOf<AdviceLine>()
        val receipts = mutableListOf<Receipt>()
        val disc = mutableListOf<Discrepancy>()
        private var id = 1L

        fun delivery(at: Long, skus: Int = 1, container: Boolean = false, newProducts: Int = 0, closed: Boolean = true): Long {
            val d = id++
            deliveries += Delivery(id = d, createdAt = at, closedAt = if (closed) at else null, onPallets = !container)
            val a = id++
            advices += Advice(id = a, deliveryId = d, number = "47000$a", createdAt = at)
            repeat(skus) { i ->
                val l = id++
                lines += AdviceLine(id = l, adviceId = a, sku = "4932$l", qty = 10, received = 10, done = true, newProduct = i < newProducts)
                receipts += Receipt(id = id++, deliveryId = d, lineId = l, at = at, qty = 10, pallets = 1, cart = false)
            }
            return d
        }

        fun rate(now: Long) = Rating.compute(deliveries, advices, lines, receipts, disc, now, ZoneOffset.UTC)
    }

    @Test
    fun oneDelivery() {
        val w = World()
        w.delivery(t(7), skus = 2)
        val r = w.rate(t(7, 18))
        assertEquals(0.1 * 2 / 1000 + 0.1 / 100 + 0.1 / 100, r.score, 1e-9)
        assertEquals(1, r.counts[Part.PA])
        assertEquals(1, r.counts[Part.PALLET])
        assertEquals(0, r.counts[Part.CONTAINER])
    }

    @Test
    fun colleagueNotMine() {
        val w = World()
        val d = w.delivery(t(7), skus = 2)
        val l = w.lines.last()
        w.lines[w.lines.size - 1] = l.copy(received = 0)
        w.disc += Discrepancy(deliveryId = d, adviceId = l.adviceId, lineId = l.id, kind = Discrepancy.COLLEAGUE, pa = "", sku = l.sku, qty = 10, tag = "", dn = "", at = t(7))
        val r = w.rate(t(7, 18))
        assertEquals(1, r.counts[Part.SKU])
        assertEquals(0, r.counts[Part.PA])
        assertEquals(0, r.counts[Part.PALLET])
    }

    @Test
    fun volumeCapsAtNorm() {
        val w = World()
        w.delivery(t(7), skus = 1200, container = true)
        val r = w.rate(t(7, 18))
        assertEquals(1000, r.counts[Part.SKU])
        assertEquals(0.1 + 0.1 / 100 + 0.1 / 300, r.score, 1e-9)
        assertEquals(1200, r.totals[Badge.SKU])
    }

    /** Пн 7.12 — прийом; вт, ср, чт — без зняття; пт — −0,02; сб, нд не рахуються. */
    @Test
    fun idleAfterThreeWorkingDays() {
        val w = World()
        w.delivery(t(7), skus = 250) // 0,025 + 0,001 + 0,001
        val before = w.rate(t(10, 23)).score
        val r = w.rate(t(13, 12))
        assertEquals(before - 0.02, r.score, 1e-9)
        assertEquals(Drop.IDLE, r.drops.single().reason)
        assertEquals(0.02, r.drops.single().points, 1e-9)
        // Новий прийом — рядок причини зникає, зняте не повертається.
        w.delivery(t(14), skus = 1)
        val after = w.rate(t(14, 18))
        assertTrue(after.drops.isEmpty())
        assertEquals(before - 0.02 + 0.0001 + 0.001 + 0.001, after.score, 1e-9)
    }

    @Test
    fun notBelowZero() {
        val w = World()
        w.delivery(t(1))
        val r = w.rate(t(31, 12))
        assertEquals(0.0, r.score, 1e-12)
    }

    @Test
    fun oneShortFreeSecondDrops() {
        val w = World()
        val d = w.delivery(t(7), skus = 300)
        val base = w.rate(t(7, 18)).score
        fun short(m: Int) {
            w.disc += Discrepancy(deliveryId = d, adviceId = 0, lineId = 0, kind = Discrepancy.SHORT, pa = "", sku = "", qty = 1, tag = "ND", dn = "", at = t(7, 12, m))
        }
        short(1)
        assertEquals(base, w.rate(t(7, 18)).score, 1e-9)
        short(2)
        val r = w.rate(t(7, 18))
        assertEquals(base - 0.02, r.score, 1e-9)
        assertEquals(Drop.SHORT, r.drops.single().reason)
    }

    @Test
    fun cleanSeries() {
        val w = World()
        repeat(5) { w.delivery(t(7, 8 + it)) }
        val r = w.rate(t(7, 20))
        assertEquals(0.05, r.quality, 1e-9)
        assertEquals(5, r.cleanRun)
    }

    @Test
    fun daySeriesSkipsWeekend() {
        val w = World()
        // чт 3, пт 4, (сб, нд), пн 7, вт 8, ср 9 — п'ять робочих днів поспіль.
        listOf(3, 4, 7, 8, 9).forEach { w.delivery(t(it)) }
        val r = w.rate(t(10, 12))
        assertEquals(5, r.dayRun)
        assertEquals(5, r.cleanRun)
        assertEquals(0.1, r.quality, 1e-9) // 5 днів + 5 доставок
    }

    @Test
    fun levelClosesAndStartsOver() {
        val w = World()
        var m = 0
        fun at() = t(7, 0, 0) + 60_000L * m++
        repeat(100) { w.delivery(at(), skus = 10, newProducts = 1) }
        repeat(300) { w.delivery(at(), container = true) }
        val r = w.rate(t(7, 23))
        assertEquals(1, r.levelsDone)
        assertEquals(0, r.counts[Part.CONTAINER])
        // Остання доставка закрила рівень і саму серію з п'яти — та йде вже в новий рівень.
        assertEquals(1.05, r.score, 1e-9)
        assertEquals(1, r.level)
        assertEquals(1, Rating.rank(r.level))
    }
}
