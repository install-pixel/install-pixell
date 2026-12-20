package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.AdviceCheck
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.data.DocLine
import com.blacklaunch.intrivo.calc.Docs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdviceCheckTest {
    private fun pa(id: Long, number: String, pages: Int = 0, seen: String = "") = Advice(id = id, deliveryId = 1, number = number, pages = pages, pagesSeen = seen, createdAt = 0)
    private fun line(id: Long, advice: Long, no: Int, sku: String = "") = AdviceLine(id = id, adviceId = advice, lineNo = no, sku = sku)

    @Test
    fun oddNumber() {
        val all = listOf(pa(1, "4700410084"), pa(2, "4700410085"), pa(3, "045242368303"), pa(4, ""))
        assertFalse(AdviceCheck.oddNumber(all[0], all))
        assertTrue(AdviceCheck.oddNumber(all[2], all))
        assertTrue(AdviceCheck.needsLook(all[3], all))
        // Інший початок, та сама довжина — не підозріло.
        assertFalse(AdviceCheck.oddNumber(pa(5, "4800000001"), all))
    }

    @Test
    fun missingPage() {
        val into = pa(1, "4700410084", pages = 4, seen = "1,2,4")
        assertEquals(listOf(3), AdviceCheck.missingPages(into))
        assertTrue(AdviceCheck.needsLook(into, listOf(into)))
    }

    @Test
    fun mergeFillsMissingPage() {
        val into = pa(1, "4700410084", pages = 4, seen = "1,2,4")
        val intoLines = listOf(line(1, 1, 10), line(2, 1, 20), line(3, 1, 30), line(4, 1, 70))
        val from = pa(2, "4700410034", pages = 4, seen = "3")
        val fromLines = listOf(line(5, 2, 40), line(6, 2, 50), line(7, 2, 60))
        val m = AdviceCheck.merge(into, intoLines, from, fromLines, listOf(AdvicePhoto(id = 9, adviceId = 2, page = 3, path = "x")))
        assertTrue(m.fills)
        assertFalse(m.pageTaken)
        assertEquals(0, m.sameLines)
        assertEquals(true, m.linesFit)
        assertEquals(40..60, m.lineRange)
    }

    @Test
    fun mergeClashes() {
        val into = pa(1, "4700410084", pages = 2, seen = "1,2")
        val m = AdviceCheck.merge(into, listOf(line(1, 1, 10), line(2, 1, 20)), pa(2, "47004100", seen = "2"), listOf(line(3, 2, 20), line(4, 2, 30)), emptyList())
        assertFalse(m.fills)
        assertTrue(m.pageTaken)
        assertEquals(1, m.sameLines)
        assertEquals(false, m.linesFit)
        assertNull(AdviceCheck.twin(line(9, 2, 0, ""), listOf(line(1, 1, 10))))
    }

    /** Прийняли на PA з дивним номером — термінал його взяв, отже номер справжній: не червоний. */
    @Test
    fun acceptedClearsOddNumber() {
        val odd = pa(3, "555")
        val all = listOf(pa(1, "4700410084"), pa(2, "4700410085"), odd)
        val waiting = listOf(line(1, 3, 10, "8886"))
        assertTrue(AdviceCheck.badNumber(odd, all, waiting))
        val got = listOf(line(1, 3, 10, "8886").copy(received = 568))
        assertFalse(AdviceCheck.badNumber(odd, all, got))
        assertFalse(AdviceCheck.needsLook(odd, all, got))
        // Порожній номер прийом не лікує.
        assertTrue(AdviceCheck.badNumber(pa(4, ""), all, listOf(line(2, 4, 10).copy(received = 5))))
    }

    /** Бракує сторінок: червоне, доки повна деліверка не покаже, що всі її SKU вже є в PA. */
    @Test
    fun noteCoversMissingPages() {
        val a = pa(1, "4700419307", pages = 5, seen = "2")
        val lines = listOf(line(1, 1, 10, "49324808"), line(2, 1, 20, "48227118"))
        fun note(sku: String, page: Int = 1, pages: Int = 1) =
            DocLine(deliveryId = 1, photoId = 7, kind = Docs.NOTE, dn = "DN1", pa = "4700419307", sku = sku, qty = 1, page = page, pages = pages, at = 0)
        assertEquals(listOf(1, 3, 4, 5), AdviceCheck.pagesMissing(a, lines, emptyList()))
        // Деліверка з SKU, якого в PA нема, — сторінки справді потрібні.
        assertTrue(AdviceCheck.pagesMissing(a, lines, listOf(note("49324808"), note("11111111"))).isNotEmpty())
        // Деліверка неповна (1 з 2 сторінок) — ще ні.
        assertTrue(AdviceCheck.pagesMissing(a, lines, listOf(note("49324808", 1, 2))).isNotEmpty())
        // Повна, і все з неї є в PA — сторінок не бракує.
        val full = listOf(note("49324808"), note("48227118"))
        assertTrue(AdviceCheck.pagesCovered(a, lines, full))
        assertFalse(AdviceCheck.needsLook(a, listOf(a), lines, full))
    }

    /** «Усю доставку прийнято» — лише коли готові всі рядки всіх PA і нема PA без рядків. */
    @Test
    fun allReceived() {
        val a = pa(1, "4700410084"); val b = pa(2, "4700410085")
        val done = listOf(line(1, 1, 10).copy(done = true), line(2, 2, 10).copy(done = true))
        assertTrue(AdviceCheck.allReceived(listOf(a, b), done))
        assertFalse(AdviceCheck.allReceived(listOf(a, b), done.take(1)))
        assertFalse(AdviceCheck.allReceived(listOf(a, b), listOf(done[0], line(2, 2, 10))))
        // «Інші фото» (kind = 1) не рахуються.
        assertTrue(AdviceCheck.allReceived(listOf(a, Advice(id = 3, deliveryId = 1, number = "", kind = 1, createdAt = 0)), done.take(1)))
        assertFalse(AdviceCheck.allReceived(emptyList(), emptyList()))
    }

    /** «Не приїхало» на останньому рядку — PA теж прийнятий весь (з 0.9.9.3). */
    @Test
    fun skippedLineCountsAsDone() {
        val a = pa(1, "4700412547")
        val lines = listOf(line(1, 1, 10).copy(done = true, received = 5), line(2, 1, 20).copy(done = true, skipped = true))
        assertTrue(AdviceCheck.allReceived(listOf(a), lines))
    }
}
