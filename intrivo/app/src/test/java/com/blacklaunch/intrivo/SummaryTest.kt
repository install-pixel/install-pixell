package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Delivery
import com.blacklaunch.intrivo.data.Receipt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SummaryTest {
    private val pa = Advice(id = 1, deliveryId = 1, number = "4700419496", weightKg = 399.0, createdAt = 0)

    @Test fun palletsAndCartsFromReceipts() {
        val d = Delivery(id = 1, createdAt = 0, onPallets = true)
        val lines = listOf(
            AdviceLine(id = 1, adviceId = 1, sku = "A", qty = 10, received = 10, done = true),
            AdviceLine(id = 2, adviceId = 1, sku = "B", qty = 30, received = 10),
        )
        val receipts = listOf(
            Receipt(deliveryId = 1, lineId = 1, at = 1, qty = 10, pallets = 10, cart = false),
            Receipt(deliveryId = 1, lineId = 2, at = 2, qty = 10, pallets = 1, cart = true),
        )
        val s = Deliveries.summary(d, listOf(pa), lines, receipts)
        assertEquals(2, s.skus)
        assertEquals(1, s.skusDone)
        assertEquals(0, s.advicesDone)
        assertEquals(10, s.pallets)
        assertEquals(1, s.carts)
        assertEquals(20L, s.units)
        // «Уже на палетах» — прогнозу палет немає.
        assertNull(s.layoutLeft)
        assertEquals(399.0, s.weightKg!!, 0.01)
    }

    @Test fun layoutForecastOnlyForContainer() {
        val d = Delivery(id = 1, createdAt = 0, onPallets = false)
        val lines = listOf(
            // 1000 шт, 15 у коробці, 32 коробки → 3 палети; уже прийнято 480 → лишилось 520 → 2 палети.
            AdviceLine(id = 1, adviceId = 1, sku = "A", qty = 1000, unitsPerBox = 15, boxesPerPallet = 32, received = 480),
            AdviceLine(id = 2, adviceId = 1, sku = "B", qty = 5, mode = 2),
            AdviceLine(id = 3, adviceId = 1, sku = "C", qty = 5),
        )
        val s = Deliveries.summary(d, listOf(pa), lines, emptyList())
        assertEquals(2L, s.layoutLeft)
        assertEquals(1, s.layoutUnknown)
    }

    @Test fun shiftByFact() {
        val r = listOf(
            Receipt(deliveryId = 1, lineId = 1, at = 100, qty = 5, pallets = 1, cart = false),
            Receipt(deliveryId = 1, lineId = 2, at = 300, qty = 7, pallets = 2, cart = false),
            Receipt(deliveryId = 2, lineId = 3, at = 350, qty = 1, pallets = 1, cart = true),
        )
        val f = Deliveries.shiftFact(2, 200L until 400L, r)
        assertEquals(2, f.deliveries)
        assertEquals(2, f.pallets)
        assertEquals(1, f.carts)
        assertEquals(8L, f.units)
    }

    @Test
    fun cardPalletsAndReadiness() {
        val mix = com.blacklaunch.intrivo.data.Delivery(id = 1, createdAt = 0, onPallets = true)
        val sum = com.blacklaunch.intrivo.calc.DeliverySummary(skus = 2, skusDone = 1, advices = 1, advicesDone = 0, pallets = 45, carts = 3, units = 100, layoutLeft = null, layoutUnknown = 0, weightKg = null)
        val onPallets = listOf(AdviceLine(id = 1, adviceId = 1, qty = 10, received = 10, done = true, mode = 2), AdviceLine(id = 2, adviceId = 1, qty = 10, mode = 2))
        // Мікс — лише «45», без «з ≈» і без відсотків.
        assertEquals(com.blacklaunch.intrivo.calc.DeliveryCard(45, null, null), com.blacklaunch.intrivo.calc.Deliveries.card(mix, sum, onPallets))
        // Контейнер: 45 з ≈52; SKU 1/2, палети 45/52, одиниці 10/20 → ≈ 60 %.
        val box = mix.copy(onPallets = false)
        val layout = onPallets.map { it.copy(mode = 1) }
        val card = com.blacklaunch.intrivo.calc.Deliveries.card(box, sum.copy(layoutLeft = 7), layout)
        assertEquals(52L, card.palletsAbout)
        assertEquals(((0.5 + 45.0 / 52 + 0.5) / 3 * 100).toInt(), card.ready)
    }
}
