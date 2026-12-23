package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.AdviceCheck
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.calc.PageMerge
import com.blacklaunch.intrivo.codes.PalletGroup
import com.blacklaunch.intrivo.codes.TermDate
import com.blacklaunch.intrivo.codes.Terminal
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.DocLine
import com.blacklaunch.intrivo.scan.ScanLine
import com.blacklaunch.intrivo.ui.vshFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Виправлення 0.9.9.7: рядки не губляться, повторне фото оновлює, дата й вузик — лише справжні. */
class PageMergeTest {
    private fun scan(no: Int, sku: String, qty: Long) = ScanLine(no, sku, "", qty, 10, 4, 40)
    private fun line(id: Long, no: Int, sku: String, qty: Long) = AdviceLine(id = id, adviceId = 1, lineNo = no, sku = sku, qty = qty)

    @Test
    fun sameSkuOtherLineIsNotLost() {
        val have = listOf(line(1, 10, "49324808", 40))
        assertNull(PageMerge.twin(scan(120, "49324808", 40), have))
        // Обидві лінії прочитані й різні — справжній другий рядок, без «перевір» (з 0.9.9.8).
        assertFalse(PageMerge.looksTaken(scan(120, "49324808", 40), have))
        assertTrue(PageMerge.looksTaken(scan(0, "49324808", 80), have))
        assertTrue(PageMerge.looksTaken(scan(10, "48227118", 40), have))
        assertNull(PageMerge.twin(scan(10, "48227118", 40), have))
        assertEquals(1L, PageMerge.twin(scan(10, "49324808", 80), have)?.id)
        assertEquals(1L, PageMerge.twin(scan(0, "49324808", 40), have)?.id)
        // Та сама лінія, SKU різниться однією цифрою — той самий рядок, але «перевір».
        val one = scan(10, "49324806", 40)
        assertEquals(1L, PageMerge.twin(one, have)?.id)
        assertTrue(PageMerge.refresh(have[0].copy(flagged = true), one, 7)!!.flagged)
    }

    @Test
    fun retakeUpdatesOnlyUntouched() {
        val bad = line(1, 10, "49324808", 0).copy(flagged = true)
        val r = PageMerge.refresh(bad, scan(10, "49324808", 40), 7)!!
        assertEquals(40L, r.qty)
        assertFalse(r.flagged)
        assertEquals(7L, r.photoId)
        assertNull(PageMerge.refresh(bad.copy(checked = true), scan(10, "49324808", 40), 7))
        assertNull(PageMerge.refresh(bad.copy(received = 5), scan(10, "49324808", 40), 7))
        // Нове фото гірше — добре прочитане лишається.
        assertNull(PageMerge.refresh(line(1, 10, "49324808", 40), scan(10, "49324808", 0), 7))
    }

    @Test
    fun mergingCardsKeepsOtherSkuOnSameLine() {
        val into = listOf(line(1, 10, "49324808", 40))
        assertNull(AdviceCheck.twin(line(2, 10, "48227118", 40), into))
        assertNotNull(AdviceCheck.twin(line(2, 10, "", 40), into))
    }

    @Test
    fun onlyRealDates() {
        assertTrue(TermDate(28, 2, 2027).valid)
        assertFalse(TermDate(31, 2, 2027).valid)
        assertFalse(TermDate(1, 2, 26).valid)
        assertFalse(TermDate(1, 2, 202).valid)
    }

    @Test
    fun cartOnlyFromCartCode() {
        assertEquals("WSH012", vshFrom("12"))
        assertEquals("WSH012", vshFrom("VSH012"))
        assertEquals("", vshFrom("4058546345631"))
        assertEquals("", vshFrom("PA 12"))
        assertEquals("WSH001", vshFrom("WSH001"))
        assertEquals("*WSH012", vshFrom("*WSH012"))
        assertEquals("+WSH012", vshFrom("+vsh 012"))
        assertEquals("*WSH012", vshFrom("*12"))
    }

    /** «*» і «+» дописують навмисно, коли система вузик не пускає, — мають лишатись; повторна обробка нічого не міняє. */
    @Test
    fun cartKeepsSign() {
        mapOf(
            "1" to "WSH001", "012" to "WSH012", "wsh12" to "WSH012", "VSH012" to "WSH012", "*12" to "*WSH012", "+012" to "+WSH012",
            "*WSH012" to "*WSH012", "**12" to "**WSH012", "" to "",
        ).forEach { (typed, want) ->
            assertEquals(want, Terminal.vsh(typed))
            assertEquals(want, Terminal.vsh(Terminal.vsh(typed)))
        }
        assertEquals("*WSH012\r", Terminal.cart(Terminal.vsh("*12")))
    }

    /** Те саме SKU на двох лініях: документи кажуть про обидві разом — сума сходиться, отже «перевір» нема. */
    @Test
    fun sameSkuTwoLinesAgreeWithDocs() {
        val pa = Advice(id = 1, deliveryId = 1, number = "4700410084", createdAt = 1)
        val lines = listOf(line(1, 10, "49324808", 40), line(2, 120, "49324808", 30))
        fun doc(id: Long, kind: Int, qty: Long, pos: Int = 0) =
            DocLine(id = id, deliveryId = 1, photoId = 1, kind = kind, hu = if (kind == Docs.LABEL) "1" else "", dn = if (kind == Docs.NOTE) "9" else "", pos = pos, pa = pa.number, sku = "49324808", qty = qty, at = 1)
        assertTrue(Docs.check(pa, lines, listOf(doc(1, Docs.LABEL, 70))).none { it.needsLook })
        assertTrue(Docs.check(pa, lines, listOf(doc(1, Docs.NOTE, 70))).none { it.needsLook })
        assertTrue(Docs.check(pa, lines, listOf(doc(1, Docs.NOTE, 40, 10), doc(2, Docs.NOTE, 30, 120))).none { it.needsLook })
        // Справді різниться одна лінія — на неї й показуємо.
        val off = Docs.check(pa, lines, listOf(doc(1, Docs.NOTE, 40, 10), doc(2, Docs.NOTE, 25, 120)))
        assertEquals(listOf(2L), off.filter { it.needsLook }.map { it.line.id })
        assertEquals(25L, off.first { it.needsLook }.likely)
        // Сума не сходиться й ліній не видно — глянути, але «Взяти 90» в один рядок не пропонуємо.
        assertTrue(Docs.check(pa, lines, listOf(doc(1, Docs.NOTE, 90))).all { it.needsLook && it.likely == null })
    }

    @Test
    fun splitTags() {
        val g = listOf(PalletGroup(35, 66), PalletGroup(1, 33))
        assertEquals(listOf(PalletGroup(20, 66)) to listOf(PalletGroup(15, 66), PalletGroup(1, 33)), Terminal.split(g, 20))
        assertEquals(listOf(PalletGroup(35, 66)) to listOf(PalletGroup(1, 33)), Terminal.split(g, 35))
        assertEquals(g to emptyList<PalletGroup>(), Terminal.split(g, 36))
    }

    @Test
    fun dismissedDocsAreQuiet() {
        val d = DocLine(id = 1, deliveryId = 1, photoId = 1, kind = Docs.LABEL, hu = "1", pa = "4700410084", sku = "49324808", qty = 5, at = 1)
        val pa = listOf(Advice(id = 1, deliveryId = 1, number = "4700419999", createdAt = 1))
        assertEquals(1, Docs.issues(pa, emptyList(), listOf(d)).size)
        assertEquals(0, Docs.issues(pa, emptyList(), listOf(d.copy(pa = Docs.DISMISSED))).size)
    }
}
