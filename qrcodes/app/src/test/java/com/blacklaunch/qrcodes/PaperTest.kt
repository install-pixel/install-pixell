package com.blacklaunch.qrcodes

import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.label.PaperSheet
import com.blacklaunch.qrcodes.qr.QrMatrix
import com.blacklaunch.qrcodes.share.Paper
import com.blacklaunch.qrcodes.share.PaperCode
import com.blacklaunch.qrcodes.share.PaperPack
import com.blacklaunch.qrcodes.share.PaperStack
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** «QR для друку»: формат туди й назад, частини, пошкоджене й чуже, межі розміру. */
class PaperTest {
    private val pack = PaperPack(
        listOf(
            PaperCode("Склад", "Паля А", "PALETA-001", "QR", true),
            PaperCode("Склад", null, "4820000000017", "BARCODE:EAN13", false),
            PaperCode(null, "Żółć ґанок 😀", "рядок 1\r\nрядок 2\t\u001B[B", "QR", false),
        ),
        listOf("""{"id":"x","fields":[]}"""),
    )

    private fun noise(size: Int, seed: Long = 1) = ByteArray(size).also { Random(seed).nextBytes(it) }

    @Test
    fun thereAndBack() {
        assertEquals(pack, Paper.unpack(Paper.pack(pack)))
        val empty = PaperPack(emptyList(), emptyList())
        assertEquals(empty, Paper.unpack(Paper.pack(empty)))
    }

    @Test
    fun partsFitTheirQrAndComeBackInAnyOrder() {
        for (modules in 25..PaperSheet.MAX_MODULES step 4) for (size in listOf(1, 2, 25, 300, 531, 532, 533, 1500)) {
            val data = noise(size)
            val room = Paper.room(modules)
            val parts = Paper.split(data, room)
            if (parts == null) {
                assertTrue("$modules/$size", room < 24 || size > room * Paper.MAX_PARTS)
                continue
            }
            parts.forEach { assertTrue("$modules/$size: ${QrMatrix.encode(it)!!.size}", QrMatrix.encode(it)!!.size <= modules) }
            val stack = PaperStack()
            parts.shuffled(Random(3)).forEachIndexed { i, p ->
                when (val step = stack.add(p)) {
                    is PaperStack.Step.More -> {
                        assertEquals(PaperStack.Step.More(i + 1, parts.size, true), step)
                        assertEquals("повтор нічого не міняє", PaperStack.Step.More(i + 1, parts.size, false), stack.add(p))
                    }
                    is PaperStack.Step.Whole -> { assertEquals(parts.size, i + 1); assertArrayEquals(data, step.data) }
                    PaperStack.Step.Broken -> throw AssertionError("$modules/$size")
                }
            }
        }
        assertEquals(532, Paper.room(PaperSheet.MAX_MODULES))
    }

    @Test
    fun setsDoNotMix() {
        val a = Paper.split(noise(900, 1), 500)!!
        val b = Paper.split(noise(900, 2), 500)!!
        val stack = PaperStack()
        assertEquals(PaperStack.Step.More(1, 2, true), stack.add(a[0]))
        assertEquals(PaperStack.Step.More(1, 2, true), stack.add(b[1]))
        assertArrayEquals(noise(900, 1), (stack.add(a[1]) as PaperStack.Step.Whole).data)
        assertArrayEquals(noise(900, 2), (stack.add(b[0]) as PaperStack.Step.Whole).data)
    }

    @Test
    fun damagedAndForeign() {
        val text = Paper.split(Paper.pack(pack), 500)!!.single()
        assertNull(Paper.parse("GLYPH1:abc"))
        assertFalse(Paper.isPaper("GLYPH1:abc"))
        assertFalse(Paper.isPaper("https://example.com"))
        assertTrue(Paper.isNewer("GLYPH-P2:ABC"))
        assertFalse(Paper.isNewer(text))
        for (i in Paper.PREFIX.length until text.length) {
            val bad = StringBuilder(text).also { it[i] = if (it[i] == '7') '8' else '7' }.toString()
            assertTrue("знак $i", PaperStack().add(bad) !is PaperStack.Step.Whole)
        }
        for (cut in Paper.PREFIX.length until text.length) assertTrue(PaperStack().add(text.take(cut)) !is PaperStack.Step.Whole)
        assertEquals(PaperStack.Step.Broken, PaperStack().add(Paper.PREFIX + "малі"))
        // Цілий набір, але всередині — сміття: не вилітає.
        for (s in 1L..300L) Paper.unpack(noise(60, s))
        assertNull(Paper.unpack(ByteArray(0)))
        // «Бомба»: малий QR, що розпаковується в сотні мегабайт.
        val bomb = java.io.ByteArrayOutputStream().also { o ->
            java.util.zip.DeflaterOutputStream(o, java.util.zip.Deflater(9, true)).use { z -> repeat(8) { z.write(ByteArray(1024 * 1024)) } }
        }.toByteArray()
        assertNull(Paper.unpack(bomb))
    }

    @Test
    fun howManyCodesInOneQr() {
        fun count(make: (Int) -> PaperCode): Int = (1..400).last { n -> Paper.pack(PaperPack(List(n, make), emptyList())).size <= Paper.room(PaperSheet.MAX_MODULES) }
        val r = Random(5)
        val names = listOf("Паля", "Рампа", "Стелаж", "Прийомка", "Повернення", "Контейнер", "Логін", "Комірка")
        val mixed = List(400) { i -> PaperCode("Склад", "${names[r.nextInt(8)]} ${r.nextInt(900) + 100}", "PL-" + (1..8).map { "0123456789ABCDEF"[r.nextInt(16)] }.joinToString(""), "QR", i % 3 == 0) }
        val a = count { mixed[it] }
        val b = count { PaperCode("Склад", null, "A-%03d".format(it), "BARCODE", true) }
        println("codes per QR: named=$a series=$b")
        assertTrue("$a", a >= 20)
        assertTrue("$b", b >= 60)
    }

    @Test
    fun everyLabelSizeStaysReadable() {
        val width = { t: String, l: Float -> t.length * l * 0.55f }
        for (bytes in listOf(40, 700, 3000)) for (p in LabelSize.PRESETS.flatMap { listOf(it, it.rotated()) } + LabelSize(300f, 200f) + LabelSize(30f, 25f)) {
            val sheet = PaperSheet(p)
            val room = Paper.room(sheet.modules)
            println("${p.widthMm}x${p.heightMm}: side=${sheet.side} modules=${sheet.modules} room=$room perPage=${sheet.perPage}")
            val parts = Paper.split(noise(bytes), room) ?: continue
            val pages = sheet.pages(parts, "Дуже довга назва папки, яка нізащо не вміститься в один рядок", { "Скануй у Glyph · ${it + 1} з ${parts.size}" }, width)
            assertEquals(parts, pages.flatMap { d -> d.elements.filterIsInstance<com.blacklaunch.qrcodes.label.Element.Qr>().map { it.content } })
            pages.forEach { d ->
                assertEquals(d.elements.size, d.elements.map { it.id }.distinct().size)
                val qrs = d.elements.filterIsInstance<com.blacklaunch.qrcodes.label.Element.Qr>()
                qrs.forEach { q ->
                    val cell = q.side / QrMatrix.encode(q.content)!!.size
                    assertTrue("$p клітинка $cell", cell >= PaperSheet.MIN_MODULE_MM - 0.001f)
                    // Тиха зона: щонайменше 4 клітинки до краю.
                    val edge = minOf(q.cx - q.side / 2, q.cy - q.side / 2, p.widthMm - q.cx - q.side / 2)
                    assertTrue("$p край $edge, клітинка $cell", edge >= 4 * cell - 0.001f)
                }
                d.elements.filterIsInstance<com.blacklaunch.qrcodes.label.Element.Text>().forEach { t ->
                    val half = width(t.text, t.letters) / 2
                    assertTrue("$p «${t.text}»", t.cx - half >= 0 && t.cx + half <= p.widthMm && t.cy + t.letters / 2 <= p.heightMm)
                }
            }
        }
    }

    @Test
    fun tooMuchIsRefused() {
        assertNull(Paper.split(noise(532 * Paper.MAX_PARTS + 1), 532))
        assertNotNull(Paper.split(noise(532 * Paper.MAX_PARTS), 532))
        assertNull(Paper.split(noise(10), 5))
    }
}
