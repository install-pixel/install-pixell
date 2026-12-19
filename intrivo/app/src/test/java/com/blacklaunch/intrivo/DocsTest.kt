package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.CheckStatus
import com.blacklaunch.intrivo.calc.DocIssue
import com.blacklaunch.intrivo.calc.PaFix
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.codes.PalletGroup
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.DocLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocsTest {
    private var id = 0L
    private fun label(hu: String, sku: String, qty: Long, at: Long, pa: String = "4700000001", pos: Int = 10) =
        DocLine(id = ++id, deliveryId = 1, photoId = id, kind = Docs.LABEL, dn = "900000001", hu = hu, pos = pos, pa = pa, sku = sku, qty = qty, at = at)

    private fun note(sku: String, qty: Long, pa: String = "4700000001", pos: Int = 10) =
        DocLine(id = ++id, deliveryId = 1, photoId = 99, kind = Docs.NOTE, dn = "900000001", pos = pos, pa = pa, sku = sku, qty = qty, at = 0)

    @Test
    fun palletNumbersByPhotoOrderAndDuplicates() {
        val lines = listOf(
            label("900000001-002", "111", 5, at = 10),
            label("900000001-001", "111", 5, at = 20),
            // Ту саму наклейку зняли ще раз — та сама палета, не рахується двічі.
            label("900000001-002", "111", 5, at = 30),
        )
        assertEquals(mapOf("900000001-002" to 1, "900000001-001" to 2), Docs.pallets(lines))
        val s = Docs.forSku("4700000001", "111", lines)
        assertEquals(listOf(1 to 5L, 2 to 5L), s.onLabels)
        assertEquals(10L, s.labelTotal)
        assertEquals(listOf(PalletGroup(2, 5)), s.groups())
    }

    @Test
    fun issues() {
        val adv = Advice(id = 1, deliveryId = 1, number = "4700000001", createdAt = 0)
        val lines = listOf(AdviceLine(id = 1, adviceId = 1, sku = "111", qty = 40), AdviceLine(id = 2, adviceId = 1, sku = "222", qty = 10))
        val docs = listOf(
            note("111", 46), note("222", 10, pos = 20), note("333", 7, pos = 30),
            label("900000002-001", "999", 3, at = 1, pa = "4700000009"),
        )
        val out = Docs.issues(listOf(adv), lines, docs)
        assert(DocIssue.NoteDiffers("4700000001", "111", 46, 40) in out)
        assert(DocIssue.NotInAdvice("4700000001", "333", 7) in out)
        assert(DocIssue.NoAdvice("4700000009", listOf(1), emptyList(), 1) in out)
        assertEquals(3, out.size)
        assertEquals(listOf(Triple("999", "", 3L)), Docs.adviceFrom("4700000009", docs).map { Triple(it.sku, it.description, it.qty) })
    }

    private val adv = Advice(id = 1, deliveryId = 1, number = "4700000001", createdAt = 0)
    private fun line(id: Long, sku: String, qty: Long, no: Int = 0, skipped: Boolean = false) =
        AdviceLine(id = id, adviceId = 1, sku = sku, qty = qty, lineNo = no, skipped = skipped)

    @Test
    fun unreadDocsAreNotErrors() {
        // Наклейка є, але кількість на ній не прочитана (0), у деліверці — 20: рядок сходиться, а не «прочитала 0».
        val lines = listOf(line(1, "111", 20, 10), line(2, "222", 7, 20))
        val docs = listOf(label("900000001-001", "111", 0, at = 1), note("111", 20, pos = 10), note("222", 0, pos = 20))
        val c = Docs.check(adv, lines, docs).associateBy { it.line.sku }
        assertEquals(CheckStatus.OK, c.getValue("111").status)
        assertEquals(null, c.getValue("111").labels)
        // У деліверці 222 є, кількість не прочитана — не «нема в деліверці» і не помилка.
        assertEquals(false, c.getValue("222").needsLook)
    }

    @Test
    fun checkStatuses() {
        val lines = listOf(
            line(1, "111", 80, 10), line(2, "222", 30, 20), line(3, "333", 0, 30), line(4, "444", 12, 40), line(5, "555", 5, 50, skipped = true),
        )
        val docs = listOf(
            label("900000001-001", "111", 40, at = 1), label("900000001-002", "111", 40, at = 2),
            note("111", 80, pos = 10),
            // Деліверка й наклейка — 80, у преадвайсі прочитано 30: скоріш за все 80.
            note("222", 80, pos = 20), label("900000001-003", "222", 80, at = 3, pos = 20),
            note("333", 15, pos = 30),
            // На позиції 40 у деліверці інший SKU — 444 мабуть пропустили.
            note("999", 3, pos = 40),
        )
        val c = Docs.check(adv, lines, docs).associateBy { it.line.sku }
        assertEquals(CheckStatus.OK, c.getValue("111").status)
        assertEquals(listOf(1, 2), c.getValue("111").pallets)
        assertEquals(CheckStatus.DIFF, c.getValue("222").status)
        assertEquals(80L, c.getValue("222").likely)
        assertEquals(CheckStatus.ZERO, c.getValue("333").status)
        assertEquals(15L, c.getValue("333").likely)
        assertEquals(CheckStatus.NOT_IN_NOTE, c.getValue("444").status)
        assertEquals("999", c.getValue("444").notePosSku)
        assertEquals(CheckStatus.SKIPPED, c.getValue("555").status)
    }

    @Test
    fun notInNoteOnlyWhenAllPagesSeen() {
        val lines = listOf(line(1, "111", 10), line(2, "222", 10))
        val page1 = listOf(note("111", 10).copy(page = 1, pages = 2))
        assertEquals(CheckStatus.NO_DOCS, Docs.check(adv, lines, page1).first { it.line.sku == "222" }.status)
        val both = page1 + note("777", 1).copy(page = 2, pages = 2)
        assertEquals(CheckStatus.NOT_IN_NOTE, Docs.check(adv, lines, both).first { it.line.sku == "222" }.status)
    }

    @Test
    fun noteBeatsAdviceAndLabelsMoreThanExpected() {
        assertEquals(46L, Docs.likely(40, 46, null))
        // Наклейки й преадвайс — 40, у деліверці 46: двоє проти одного.
        assertEquals(40L, Docs.likely(40, 46, 40))
        val c = Docs.check(adv, listOf(line(1, "111", 30)), listOf(label("900000001-001", "111", 80, at = 1)))
        assertEquals(CheckStatus.DIFF, c.single().status)
        assertEquals(80L, c.single().likely)
        // Менше на наклейках — не всі палети зняті, це нормально.
        assertEquals(CheckStatus.OK, Docs.check(adv, listOf(line(1, "111", 90)), listOf(label("900000001-001", "111", 80, at = 1))).single().status)
    }

    @Test
    fun similarPaOnlyWithSameSkus() {
        val a2 = Advice(id = 2, deliveryId = 1, number = "4700000009", createdAt = 0)
        val lines = listOf(line(1, "111", 10), line(2, "222", 10), AdviceLine(id = 3, adviceId = 2, sku = "555", qty = 1))
        // «4700000007»: схожий на обидва, але SKU — з першого.
        val (fixed, fixes) = Docs.resolve(listOf(label("1-001", "111", 5, at = 1, pa = "4700000007"), label("1-001", "222", 5, at = 1, pa = "4700000007")), listOf(adv, a2), lines)
        assertEquals(listOf(PaFix("4700000007", "4700000001")), fixes)
        assertEquals(setOf("4700000001"), fixed.map { it.pa }.toSet())
        // Схожий номер, але SKU чужі — це окремий PA, не чіпаємо.
        val (_, none) = Docs.resolve(listOf(label("1-001", "888", 5, at = 1, pa = "4700000007")), listOf(adv, a2), lines)
        assertEquals(emptyList<PaFix>(), none)
    }

    @Test
    fun notePagesWithoutNumberJoinPreviousNote() {
        val first = DocLine(id = 1, deliveryId = 1, photoId = 1, kind = Docs.NOTE, dn = "900109245", page = 1, pages = 3, at = 10)
        assertEquals("900109245", Docs.noteNumber(2, 3, listOf(first)))
        // Сторінка 1 без номера — нова деліверка, не продовження.
        assertEquals(null, Docs.noteNumber(1, 3, listOf(first)))
        // Інша кількість сторінок — інша деліверка.
        assertEquals(null, Docs.noteNumber(2, 2, listOf(first)))
        // Останньою знімали наклейку, не деліверку — береться остання деліверка.
        val label = DocLine(id = 2, deliveryId = 1, photoId = 2, kind = Docs.LABEL, hu = "900109245-001", at = 20)
        assertEquals("900109245", Docs.noteNumber(3, 3, listOf(first, label)))
    }

    @Test
    fun checkedOrDoneLineIsNotRed() {
        val advice = Advice(id = 1, deliveryId = 1, number = "4700000001", createdAt = 0)
        val line = AdviceLine(id = 1, adviceId = 1, sku = "4932000001", qty = 20)
        val note = DocLine(id = 5, deliveryId = 1, photoId = 9, kind = Docs.NOTE, dn = "900000001", pos = 10, pa = "4700000001", sku = "4932000001", qty = 30, at = 0)
        assertEquals(true, Docs.check(advice, listOf(line), listOf(note)).single().needsLook)
        assertEquals(false, Docs.check(advice, listOf(line.copy(checked = true)), listOf(note)).single().needsLook)
        assertEquals(false, Docs.check(advice, listOf(line.copy(done = true)), listOf(note)).single().needsLook)
    }

    @Test
    fun suggestionOnlyFromCurrentPallet() {
        val docs = listOf(
            label("HU1", "111", 40, 1), label("HU1", "222", 25, 1, pos = 20),
            label("HU2", "222", 30, 2), label("HU2", "333", 10, 2, pos = 20),
            label("HU3", "444", 0, 3),
        )
        val pa = "4700000001"
        // Попереднє SKU 111 було з HU1 → 222 з HU1.
        assertEquals(25L, Docs.onCurrentPallet(pa, "222", pa to "111", docs))
        // Попереднє 333 (HU2) → 222 з HU2.
        assertEquals(30L, Docs.onCurrentPallet(pa, "222", pa to "333", docs))
        // Невідомо, з якої палети, а 222 на двох — не вгадуємо.
        assertNull(Docs.onCurrentPallet(pa, "222", null, docs))
        // 111 лише на одній наклейці.
        assertEquals(40L, Docs.onCurrentPallet(pa, "111", pa to "333", docs))
        // Непрочитана кількість і SKU без наклейки — порожньо.
        assertNull(Docs.onCurrentPallet(pa, "444", null, docs))
        assertNull(Docs.onCurrentPallet(pa, "555", pa to "111", docs))
    }
}
