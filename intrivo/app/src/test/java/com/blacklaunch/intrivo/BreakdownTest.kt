package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.BreakLabels
import com.blacklaunch.intrivo.calc.BreakPart
import com.blacklaunch.intrivo.calc.Breakdown
import com.blacklaunch.intrivo.codes.PalletGroup
import com.blacklaunch.intrivo.data.Receipt
import org.junit.Assert.assertEquals
import org.junit.Test

class BreakdownTest {
    private val l = BreakLabels("пал.", "таг.", "кор.", "од.")

    @Test fun userExample() {
        // 10 тагів по 60, у коробці 10 → по 6 коробок; ще одна палета на 30 → 3 коробки.
        val parts = Breakdown.parts(listOf(PalletGroup(10, 60), PalletGroup(1, 30)), 10)
        assertEquals(listOf(BreakPart(10, 60, 6, 0), BreakPart(1, 30, 3, 0)), parts)
        assertEquals("10 пал. × 6 кор. (60 од.) + 1 пал. × 3 кор. (30 од.)", Breakdown.text(parts, l))
        assertEquals(11, Breakdown.pallets(parts))
        assertEquals(63L, Breakdown.boxes(parts))
        assertEquals(630L, Breakdown.units(parts))
    }

    @Test fun looseAndNoBoxes() {
        assertEquals("1 пал. × 3 кор. + 5 од. (35 од.)", Breakdown.text(Breakdown.parts(listOf(PalletGroup(1, 35)), 10), l))
        assertEquals("1 таг. × 40 од.", Breakdown.text(Breakdown.parts(listOf(PalletGroup(1, 40)), 1), l, cart = true))
    }

    @Test fun fromQty() {
        // 1000 шт, 15 у коробці, 32 коробки → 2 × 480 + 40.
        assertEquals(listOf(BreakPart(2, 480, 32, 0), BreakPart(1, 40, 2, 10)), Breakdown.ofQty(1000, 15, 32))
    }

    @Test fun receiptsMerged() {
        val r = listOf(
            Receipt(deliveryId = 1, lineId = 1, at = 1, qty = 120, pallets = 2, cart = false, groups = "2x60", unitsPerBox = 10),
            Receipt(deliveryId = 1, lineId = 1, at = 2, qty = 90, pallets = 2, cart = false, groups = "1x60;1x30", unitsPerBox = 10),
            // Старий прийом (до 0.6): лише одиниці й палети.
            Receipt(deliveryId = 1, lineId = 1, at = 3, qty = 50, pallets = 1, cart = false),
        )
        val parts = Breakdown.ofReceipts(r, 10)
        assertEquals(listOf(BreakPart(3, 60, 6, 0), BreakPart(1, 50, 5, 0), BreakPart(1, 30, 3, 0)), parts)
        assertEquals(260L, Breakdown.units(parts))
    }
}
