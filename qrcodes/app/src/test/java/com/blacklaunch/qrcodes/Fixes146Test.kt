package com.blacklaunch.qrcodes

import com.blacklaunch.qrcodes.label.Arrange
import com.blacklaunch.qrcodes.label.Element
import com.blacklaunch.qrcodes.label.LabelDesign
import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.label.bounds
import com.blacklaunch.qrcodes.label.overlaps
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.qr.ContentAction
import com.blacklaunch.qrcodes.qr.EnterKey
import com.blacklaunch.qrcodes.qr.Payloads
import com.blacklaunch.qrcodes.qr.Symbol
import com.blacklaunch.qrcodes.ui.fitsSystem
import com.blacklaunch.qrcodes.ui.newsIndex
import com.google.zxing.common.BitArray
import com.google.zxing.oned.Code39Reader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Баги з перевірки 1.45.0 (AUDIT-1.45.0.md) — по тесту на кожен, щоб не повернулись. */
class Fixes146Test {
    private val tw = { text: String, letters: Float -> text.length * letters * 0.5f }

    @Test
    fun code39ReadsAsTypedInCapitals() {
        val bars = (Symbol.encode("abc-123", CodeKind.CODE39) as Symbol.Bars).modules
        val row = BitArray(bars.size + 40).apply { bars.forEachIndexed { i, b -> if (b) set(i + 20) } }
        assertEquals("ABC-123", Code39Reader().decodeRow(0, row, null).text)
        assertEquals("ABC-123", CodeKind.CODE39.normalize("abc-123"))
        assertEquals("abc-123", CodeKind.CODE128.normalize("abc-123"))
        // Знаки, яких Code 39 не має, — не «перекладаємо» мовчки.
        assertNull(Symbol.encode("abc!", CodeKind.CODE39))
    }

    @Test
    fun wifiWithCyrillicPasswordGoesToSettings() {
        fun wifi(p: String, t: String = "WPA") = ContentAction.Wifi("Склад", p, t, false).fitsSystem()
        assertFalse(wifi("пароль123"))
        assertFalse(wifi("short"))
        assertFalse(wifi("12345678", "WEP"))
        assertTrue(wifi("12345678"))
        assertTrue(wifi("", "NOPASS"))
    }

    @Test
    fun checkDigitIsTold() {
        assertEquals('7', Symbol.expectedCheckDigit("5901234123450", CodeKind.EAN13))
        assertNull(Symbol.expectedCheckDigit("590123412345", CodeKind.EAN13))
        assertNull(Symbol.expectedCheckDigit("5901234123450", CodeKind.AUTO))
    }

    @Test
    fun autoIsTheKindItPicks() {
        assertEquals(CodeKind.EAN13, CodeKind.AUTO.resolved("5901234123457"))
        assertEquals(CodeKind.CODE128, CodeKind.AUTO.resolved("5901234123450"))
        assertEquals(CodeKind.EAN8, CodeKind.AUTO.resolved("96385074"))
        assertEquals(CodeKind.UPCA, CodeKind.AUTO.resolved("036000291452"))
        assertEquals(CodeKind.QR, CodeKind.QR.resolved("5901234123457"))
    }

    @Test
    fun serviceCodesGetNames() {
        assertEquals("Wi‑Fi: Склад;2", Payloads.nameFor(Payloads.wifi("Склад;2", "таємно", Payloads.WifiSecurity.WPA, false)))
        assertEquals("Іван, склад", Payloads.nameFor(Payloads.contact("Іван, склад", "+48 1", "", "")))
        assertNull(Payloads.nameFor("звичайний текст"))
    }

    @Test
    fun enterMyselfAddsNothing() {
        assertNull(Symbol.encodeWithEnter("A1", CodeKind.QR, EnterKey.of(EnterKey.NONE)))
        assertNotNull(Symbol.encodeWithEnter("A1", CodeKind.QR, EnterKey.of(EnterKey.CR)))
    }

    @Test
    fun resizedLabelStaysReadable() {
        val big = LabelDesign(
            LabelSize(150f, 100f),
            listOf(
                Element.Qr(1, 40f, 45f, "PAL-1", "PAL-1", 60f),
                Element.Text(2, 112f, 25f, "A-01-02", 14f),
                Element.Text(3, 112f, 50f, "Полиця", 8f),
                Element.Icon(4, 112f, 78f, com.blacklaunch.qrcodes.label.Sticker.Smile, 20f),
            ),
        )
        assertTrue(Arrange.clean(big, tw))
        for (s in listOf(LabelSize(58f, 40f), LabelSize(100f, 50f), LabelSize(40f, 58f), LabelSize(210f, 297f))) {
            val d = Arrange.resize(big, s, tw)
            assertTrue("$s чисто", Arrange.clean(d, tw))
            d.elements.forEach { e ->
                val b = e.bounds(tw)
                assertTrue("$s у межах", b.left >= 0 && b.top >= 0 && b.right <= s.widthMm && b.bottom <= s.heightMm)
                d.elements.filter { it.id > e.id }.forEach { o -> assertFalse("$s не налазить", b.overlaps(o.bounds(tw))) }
            }
        }
    }

    @Test
    fun impossibleSizeIsNotClean() {
        val many = LabelDesign(LabelSize(150f, 100f), (0 until 12).map { Element.Qr(it + 1, 15f + (it % 6) * 24f, 25f + (it / 6) * 45f, "c$it", "c$it", 18f) })
        assertTrue(Arrange.clean(many, tw))
        assertFalse(Arrange.clean(Arrange.resize(many, LabelSize(20f, 15f), tw), tw))
    }

    @Test
    fun listGoesToNews() {
        val was = mapOf("c1" to 30L, "c2" to 20L, "c3" to 10L)
        assertEquals(0, newsIndex(was, listOf("c4" to 40L, "c1" to 30L, "c2" to 20L, "c3" to 10L)))
        // Повернене після видалення — на своє місце.
        assertEquals(2, newsIndex(was, listOf("c1" to 30L, "c2" to 20L, "c9" to 15L, "c3" to 10L)))
        // Підняли наявний нагору.
        assertEquals(0, newsIndex(was, listOf("c3" to 50L, "c1" to 30L, "c2" to 20L)))
        // Видалили, нічого не змінилось чи перетягнули (порядок новий у всіх) — стоїмо.
        assertNull(newsIndex(was, listOf("c1" to 30L, "c3" to 10L)))
        assertNull(newsIndex(was, was.toList()))
        assertNull(newsIndex(was, listOf("c2" to 100L, "c1" to 99L, "c3" to 98L)))
    }
}
