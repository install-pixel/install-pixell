package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.calc.DocIssue
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.codes.PalletGroup
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.DocLine
import org.junit.Assert.assertEquals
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
}
