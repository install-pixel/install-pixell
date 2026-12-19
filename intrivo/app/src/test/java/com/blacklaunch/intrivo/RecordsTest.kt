package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.AdviceCheck
import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.calc.Records
import com.blacklaunch.intrivo.calc.oneDigitOff
import com.blacklaunch.intrivo.data.Advice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 0.9.6.1: рекорди з історії, схоже SKU на 1 цифру, червоний номер PA лише за проблем номера. */
class RecordsTest {
    private fun closed(name: String, at: Long, pallets: Long, skus: Int, kg: Double?, start: Long = at - 1000) =
        Records.Closed(name, start, at, pallets, Deliveries.Mine(skus, 0, kg))

    @Test
    fun bestFromAcceptedOnly() {
        // 80 SKU у доставці, прийнято 20 — рекорд 20, не 80 (саме число береться з Mine).
        val b = Records.best(listOf(closed("A", 10, 31, 20, 735.0), closed("B", 20, 12, 4, null))) { null }
        assertEquals(20.0, b.skus!!.value, 0.0)
        assertEquals("A", b.skus!!.name)
        assertEquals(31.0, b.pallets!!.value, 0.0)
        assertEquals(735.0, b.weight!!.value, 0.0)
        assertNull(b.shift)
    }

    @Test
    fun tieKeepsFirstAndEmptyIsNull() {
        val b = Records.best(listOf(closed("A", 10, 5, 3, null), closed("B", 20, 5, 3, null))) { null }
        assertEquals("A", b.pallets!!.name)
        assertNull(b.weight)
        assertNull(Records.best(emptyList()) { null }.pallets)
    }

    @Test
    fun shiftSumsDeliveriesOfSameShift() {
        // Дві доставки в зміні 1 того самого дня (початок 100) і одна в зміні 2.
        val list = listOf(closed("A", 10, 10, 1, null, start = 101), closed("B", 20, 15, 1, null, start = 102), closed("C", 30, 20, 1, null, start = 200))
        val b = Records.best(list) { t -> if (t < 200) 1 to 100L else 2 to 200L }
        assertEquals(25.0, b.shift!!.value, 0.0)
        assertEquals("1", b.shift!!.name)
        assertEquals(20L, b.shift!!.time)
    }

    @Test
    fun oneDigit() {
        assertEquals("4932493203", oneDigitOff("4982493203", listOf("4932493203", "4933459105")))
        assertNull(oneDigitOff("4982493203", listOf("4932493203", "4982493204")))   // дві схожі — не вгадуємо
        assertNull(oneDigitOff("4982493203", listOf("4932493213")))                 // дві цифри — не схоже
        assertNull(oneDigitOff("498249320", listOf("4932493203")))                  // інша довжина
    }

    @Test
    fun redNumberOnlyForNumberProblems() {
        val ok = Advice(id = 1, deliveryId = 1, number = "4700419345", pages = 3, pagesSeen = "2", createdAt = 0)
        val all = listOf(ok)
        assertTrue(AdviceCheck.needsLook(ok, all))
        assertFalse(AdviceCheck.badNumber(ok, all))
        assertTrue(AdviceCheck.badNumber(ok.copy(number = ""), all))
    }
}
