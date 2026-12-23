package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Discrepancy
import org.junit.Assert.assertEquals
import org.junit.Test

class MineTest {
    private val pa = Advice(id = 1, deliveryId = 1, number = "4700000001", weightKg = 400.0, pages = 1, createdAt = 0)
    private fun line(id: Long, done: Boolean, received: Long = if (done) 10 else 0, skipped: Boolean = false) =
        AdviceLine(id = id, adviceId = 1, sku = "SKU$id", qty = 10, received = received, done = done, skipped = skipped)

    @Test
    fun onlyAcceptedCount() {
        // 4 SKU, прийнято 1: SKU — 1, PA не закритий, вага — чверть.
        val m = Deliveries.mine(listOf(pa), listOf(line(1, true), line(2, false), line(3, false), line(4, false)), emptyList(), emptyMap())
        assertEquals(1, m.skus)
        assertEquals(0, m.closedAdvices)
        assertEquals(100.0, m.kg!!, 0.001)
    }

    @Test
    fun closedAdviceGivesFullWeight() {
        val m = Deliveries.mine(listOf(pa), listOf(line(1, true), line(2, true)), emptyList(), emptyMap())
        assertEquals(2, m.skus)
        assertEquals(1, m.closedAdvices)
        assertEquals(400.0, m.kg!!, 0.001)
        // Одне з двох SKU не приїхало (з 0.9.9.8): PA закритий, але вага — лише половина.
        val half = Deliveries.mine(listOf(pa), listOf(line(1, true), line(2, true, skipped = true, received = 0)), emptyList(), emptyMap())
        assertEquals(1, half.skus)
        assertEquals(1, half.closedAdvices)
        assertEquals(200.0, half.kg!!, 0.001)
    }

    @Test
    fun colleagueAndKnownWeight() {
        val colleague = Discrepancy(deliveryId = 1, adviceId = 1, lineId = 2, kind = Discrepancy.COLLEAGUE, pa = "", sku = "SKU2", qty = 10, tag = "", dn = "", at = 0)
        val m = Deliveries.mine(listOf(pa), listOf(line(1, true), line(2, true)), listOf(colleague), mapOf("SKU1" to 3.0))
        assertEquals(1, m.skus)
        assertEquals(0, m.closedAdvices)
        assertEquals(30.0, m.kg!!, 0.001)
    }

    /** «Не приїхало»: PA закритий, але вага й палети — лише за прийняте (з 0.9.9.8). */
    @Test
    fun skippedHasNoWeight() {
        val a = Advice(id = 1, deliveryId = 1, number = "4700410084", weightKg = 100.0, createdAt = 1)
        val lines = listOf(line(1, true), line(2, true, skipped = true, received = 0))
        val weights = mapOf("SKU1" to 2.0, "SKU2" to 8.0)
        val m = Deliveries.mine(listOf(a), lines, emptyList(), weights)
        assertEquals(1, m.skus)
        assertEquals(1, m.closedAdvices)
        assertEquals(20.0, m.kg!!, 0.001)
        assertEquals(20.0, Deliveries.progress(listOf(a), lines, weights).kg!!, 0.001)
    }
}
