package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.AdviceCheck
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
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
}
