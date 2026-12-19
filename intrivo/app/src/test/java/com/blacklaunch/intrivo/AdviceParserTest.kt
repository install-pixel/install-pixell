package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.scan.AdviceParser
import com.blacklaunch.intrivo.scan.OcrCode
import com.blacklaunch.intrivo.scan.OcrWord
import com.blacklaunch.intrivo.scan.ScanLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class AdviceParserTest {
    /** Ряд слів: кожне — (текст, x лівого краю); ширина — за кількістю літер. */
    private fun row(y: Float, vararg words: Pair<String, Float>): List<OcrWord> =
        words.map { (t, x) -> val w = t.length * 14f; OcrWord(t, x + w / 2, y, w, 26f) }

    /** Той самий преадвайс, що на фото користувача (PA 4700410084, три SKU). */
    private fun sample(): List<OcrWord> = buildList {
        addAll(row(100f, "Pre" to 40f, "Advice" to 100f, "4700410084" to 210f, "Client" to 700f, "PLTTI" to 820f, "Printed" to 1200f, "15-10-2026" to 1330f, "17:48" to 1490f, "Freight" to 1800f, "Con." to 1920f))
        addAll(row(140f, "Owner:" to 700f, "PLTTI1000" to 820f, "PA" to 1200f, "Type" to 1250f, "PO" to 1330f, "Weight" to 1800f, "1089.686kg" to 1930f))
        addAll(row(180f, "Supplier" to 700f, "UPLOAD" to 820f, "Due" to 1800f, "Date" to 1860f, "22-09-2026" to 1930f))
        addAll(row(300f, "SKU" to 40f, "Line" to 250f, "Description" to 330f, "Qty" to 900f, "Due" to 960f, "Pack" to 1080f, "Config" to 1150f, "–" to 1250f, "Tracking" to 1280f, "Levels" to 1400f, "Eaches" to 1600f, "per" to 1700f))
        addAll(row(420f, "48227224" to 40f, "10" to 250f, "24INCH" to 330f, "Al" to 440f, "Pipe" to 480f, "Wrench-1pc" to 550f, "6E" to 900f, "48227224P" to 1080f, "1P" to 1260f, "–" to 1300f, "30B" to 1330f, "–" to 1390f, "4E" to 1420f, "120E" to 1600f, "006040306" to 1800f))
        addAll(row(560f, "4932501844" to 40f, "20" to 250f, "87pc" to 330f, "1/4in" to 400f, "1/2in" to 480f, "Drive" to 560f, "Mechanics" to 640f, "Set" to 780f, "114E" to 900f, "4932501844P" to 1080f, "1P" to 1260f, "–" to 1300f, "36B" to 1330f, "–" to 1390f, "1E" to 1420f, "36E" to 1600f, "006242104" to 1800f))
        addAll(row(700f, "4932480455" to 40f, "30" to 250f, "Hex" to 330f, "socket" to 390f, "ShW" to 490f, "3/8" to 550f, "deep" to 600f, "set-9pc" to 670f, "59E" to 900f, "4932480455P" to 1080f, "1P" to 1260f, "–" to 1300f, "32B" to 1330f, "–" to 1390f, "15E" to 1420f, "480E" to 1600f, "008064016" to 1800f))
        addAll(row(900f, "Receiver" to 300f, "page" to 1700f, "1" to 1780f, "/" to 1800f, "1" to 1820f))
    }

    @Test
    fun newProductMarksItsRow() {
        // «NEW PRODUCT» у крайньому стовпчику третього рядка (як на преадвайсі з новим товаром).
        val words = sample() + row(712f, "NEW" to 1950f, "PRODUCT" to 2010f)
        val s = AdviceParser.parse(words)
        assertEquals(listOf(false, false, true), s.lines.map { it.newProduct })
    }

    @Test
    fun newProductInHeaderOrBetweenRowsIsNotDoubled() {
        // Назва стовпчика «New product» у заголовку таблиці — жодного рядка не позначає.
        val header = sample().map { if (it.text == "per") it.copy(text = "per New Product") else it }
        assertEquals(listOf(false, false, false), AdviceParser.parse(header).lines.map { it.newProduct })
        // Позначка ближче до третього рядка, ніж до другого, — лише третій.
        val between = sample() + row(680f, "NEW" to 1950f, "PRODUCT" to 2010f)
        assertEquals(1, AdviceParser.parse(between).lines.count { it.newProduct })
    }

    @Test
    fun cutHeaderStillGivesNumber() {
        // Підпис «Pre Advice» обрізаний краєм фото — лишилось «e 4700410084».
        val words = sample().map { if (it.text == "Pre") it.copy(text = "") else if (it.text == "Advice") it.copy(text = "e") else it }
        assertEquals("4700410084", AdviceParser.parse(words).number)
    }

    @Test
    fun sameSkuOnRowsWithOtherDescriptionsIsFlagged() {
        val a = ScanLine(60, "4932493754", "Level A", 10, 1, 1, null)
        val b = ScanLine(70, "4932493754", "Hammer B", 10, 1, 1, null)
        val c = ScanLine(80, "4932493729", "Socket C", 10, 1, 1, null)
        val out = AdviceParser.twins(listOf(a, b, c))
        assertEquals(listOf(true, true, false), out.map { it.suspicious })
        // Той самий товар двома рядками (однаковий опис) — нормально.
        assertEquals(listOf(false, false), AdviceParser.twins(listOf(a, a.copy(lineNo = 70))).map { it.twin })
    }

    @Test
    fun readsSample() {
        val s = AdviceParser.parse(sample())
        assertEquals("4700410084", s.number)
        assertEquals(1089.686, s.weightKg!!, 1e-6)
        assertEquals(1, s.page)
        assertEquals(1, s.pages)
        assertEquals(3, s.lines.size)
        val (a, b, c) = s.lines
        assertEquals(10, a.lineNo); assertEquals("48227224", a.sku); assertEquals(6L, a.qty)
        assertEquals(4L, a.unitsPerBox); assertEquals(30L, a.boxesPerPallet); assertEquals(120L, a.eachesPerPallet)
        assertEquals("24INCH Al Pipe Wrench-1pc", a.description)
        assertEquals(114L, b.qty); assertEquals(1L, b.unitsPerBox); assertEquals(36L, b.boxesPerPallet)
        assertEquals("4932480455", c.sku); assertEquals(59L, c.qty); assertEquals(15L, c.unitsPerBox); assertEquals(480L, c.eachesPerPallet)
        assertTrue(s.lines.none { it.suspicious })
    }

    @Test
    fun tiltedPhoto() {
        // Фото повернуте на 3°: без вирівнювання сусідні рядки таблиці змішались би.
        val a = Math.toRadians(3.0)
        val tilted = sample().map { w -> w.copy(cx = (w.cx * cos(a) - w.cy * sin(a)).toFloat(), cy = (w.cx * sin(a) + w.cy * cos(a)).toFloat()) }
        val s = AdviceParser.parse(tilted, angle = 3f)
        assertEquals(3, s.lines.size)
        assertEquals(listOf(6L, 114L, 59L), s.lines.map { it.qty })
    }

    @Test
    fun ocrMistakes() {
        val words = row(400f, "4932480455" to 40f, "30" to 250f, "Hex" to 330f, "59E" to 900f, "1P-32B-15E" to 1260f, "48OE" to 1600f) +
            row(500f, "4932501B44" to 40f, "20" to 250f, "Set" to 330f, "114E" to 900f, "1P" to 1260f, "36B" to 1330f, "1E" to 1420f, "38E" to 1600f)
        val s = AdviceParser.parse(words, codes = listOf(OcrCode("4932501844", 520f)))
        assertEquals(480L, s.lines[0].eachesPerPallet)
        assertFalse(s.lines[0].suspicious)
        // «B» замість «8» у SKU — виправив штрихкод; 38E замість 36E — рядок позначений.
        assertEquals("4932501844", s.lines[1].sku)
        assertTrue(s.lines[1].suspicious)
        assertNull(s.number)
    }

    @Test
    fun qtyPrintedLower() {
        // Як на справжньому фото: «6E» надруковане нижче за решту рядка, «E» прочиталось як «F»; SKU+P не йде в опис.
        val words = row(400f, "48227224" to 40f, "10" to 250f, "Pipe" to 330f, "Wrench" to 400f, "48227224P" to 1080f, "1P-" to 1260f, "30B" to 1330f, "-4E" to 1390f, "120E" to 1600f) +
            row(432f, "6E" to 900f) + row(440f, "OK1" to 1800f) +
            row(560f, "4932480455" to 40f, "30" to 250f, "Hex" to 330f, "4932480455P" to 1080f, "1P-" to 1260f, "32B" to 1330f, "15E" to 1420f, "480E" to 1600f) +
            row(590f, "59F" to 900f, "404" to 1800f)
        val s = AdviceParser.parse(words)
        assertEquals(listOf(6L, 59L), s.lines.map { it.qty })
        assertEquals("Pipe Wrench", s.lines[0].description)
        assertEquals(4L, s.lines[0].unitsPerBox)
        assertTrue(s.lines.none { it.suspicious })
    }

    @Test
    fun placeholderAndNumberFromBarcode() {
        val words = row(400f, "12345678" to 40f, "10" to 250f, "New" to 330f, "20E" to 900f, "1P-9999B-1E" to 1260f, "9999E" to 1600f)
        val s = AdviceParser.parse(words, codes = listOf(OcrCode("12345678", 410f), OcrCode("4700410084", 50f)))
        assertEquals("4700410084", s.number)
        assertTrue(s.lines.single().placeholder)
        assertFalse(s.lines.single().suspicious)
    }

    @Test
    fun productBarcodeIsNotPa() {
        // Фото товару чи наклейки: штрихкод EAN / UPC і жодної таблиці — це не PA (з 0.9.1).
        val words = row(100f, "Hex" to 40f, "Key" to 120f, "Set" to 200f) + row(300f, "045242368303" to 60f)
        assertNull(AdviceParser.parse(words, codes = listOf(OcrCode("045242368303", 300f))).number)
        // Таблиця є, а зверху штрихкод з 12 цифр — теж не номер PA.
        val table = row(400f, "4932480455" to 40f, "30" to 250f, "Hex" to 330f, "59E" to 900f, "1P-32B-15E" to 1260f, "480E" to 1600f)
        assertNull(AdviceParser.parse(table, codes = listOf(OcrCode("045242368303", 50f))).number)
        // Номер з іншим початком (не «470…») — однаково номер.
        assertEquals("4800000123", AdviceParser.parse(table, codes = listOf(OcrCode("4800000123", 50f))).number)
    }

    @Test
    fun secondPackConfigIsSameLine() {
        // Як на фото з роботи: під основним форматом рядка — запасний «1P-99999B-1E», а кількість «2550E» надрукована
        // в ряду запасного. Це один рядок (SKU один), а не два.
        val words = row(400f, "4932430065" to 40f, "10" to 250f, "Some" to 330f, "Tool" to 400f, "4932430065P" to 1080f, "1P" to 1260f, "–" to 1300f, "40B" to 1330f, "–" to 1390f, "30E" to 1420f, "1200E" to 1600f) +
            row(436f, "2550E" to 900f, "99999P" to 1080f, "1P" to 1260f, "–" to 1300f, "99999B" to 1330f, "–" to 1420f, "1E" to 1450f, "99999E" to 1600f, "001997480,001998" to 1800f) +
            row(470f, "OK1" to 1800f) +
            row(600f, "4932480176" to 40f, "20" to 250f, "Saw" to 330f, "384E" to 900f, "4932480176P" to 1080f, "1P-40B-72E" to 1260f, "2880E" to 1600f)
        val s = AdviceParser.parse(words)
        assertEquals(2, s.lines.size)
        val a = s.lines[0]
        assertEquals("4932430065", a.sku)
        assertEquals(2550L, a.qty)
        assertEquals(30L, a.unitsPerBox); assertEquals(40L, a.boxesPerPallet); assertEquals(1200L, a.eachesPerPallet)
        assertEquals(1, a.alts.size)
        assertTrue(a.alts.single().placeholder)
        assertFalse(a.suspicious)
        assertEquals(384L, s.lines[1].qty)
        assertEquals(a.configs, com.blacklaunch.intrivo.scan.PackAlt.parse(com.blacklaunch.intrivo.scan.PackAlt.format(a.configs)))
    }

    @Test
    fun shadedRowLostEAndSplitSku() {
        // 0.9.6.1: сіра заливка з'їла «E» («59E» → «59»); SKU розірване пробілом і шматки переставлені («501844 4932»).
        val words = sample().map { w ->
            when (w.text) {
                "59E" -> w.copy(text = "59")
                else -> w
            }
        }.filterNot { it.text == "4932501844" } +
            row(560f, "501844" to 40f, "4932" to 150f)
        val lines = AdviceParser.parse(words).lines
        assertEquals(59L, lines.single { it.lineNo == 30 }.qty)
        assertEquals("4932501844", lines.single { it.lineNo == 20 }.sku)
        assertEquals(114L, lines.single { it.lineNo == 20 }.qty)
    }
}
