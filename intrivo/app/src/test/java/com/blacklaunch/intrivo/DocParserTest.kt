package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.scan.DocKind
import com.blacklaunch.intrivo.scan.DocParser
import com.blacklaunch.intrivo.scan.OcrCodeAt
import com.blacklaunch.intrivo.scan.OcrWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Розбір наклейки палети, деліверки й TAG — на словах, які ML Kit прочитав з фото користувача на OnePlus 6 (крок 0,
 * 12.12). Лишено тільки числа й заголовки (без адрес і назв), координати — як на фото.
 */
class DocParserTest {
    private fun w(t: String, x: Float, y: Float, w: Float, h: Float) = OcrWord(t, x, y, w, h)

    private val labelAngle = -3.7f
    private val labelCodes = listOf<OcrCodeAt>(OcrCodeAt("900105886-001", 871f, 966f))
    private val label = listOf(
        w("Consignee", 171f, 897f, 112f, 32f),
        w("1", 321f, 1016f, 5f, 29f),
        w("Delivery", 184f, 1143f, 85f, 31f),
        w("Note", 260f, 1139f, 47f, 28f),
        w("900105886", 210f, 1172f, 131f, 43f),
        w("50", 181f, 1271f, 19f, 17f),
        w("130", 198f, 1346f, 30f, 15f),
        w("80", 201f, 1421f, 17f, 15f),
        w("40", 212f, 1495f, 21f, 17f),
        w("110", 226f, 1563f, 28f, 15f),
        w("60", 227f, 1630f, 22f, 21f),
        w("4700413372", 297f, 1276f, 111f, 26f),
        w("4700413372", 307f, 1351f, 108f, 25f),
        w("100", 244f, 1694f, 29f, 12f),
        w("4700413372", 313f, 1426f, 107f, 28f),
        w("4700413372", 318f, 1499f, 110f, 31f),
        w("4700413372", 329f, 1568f, 106f, 30f),
        w("47004133", 330f, 1635f, 88f, 20f),
        w("4206413372", 339f, 1695f, 107f, 33f),
        w("49560244", 597f, 1258f, 90f, 20f),
        w("48001083", 598f, 1334f, 89f, 30f),
        w("4932363705", 612f, 1409f, 108f, 31f),
        w("49323733", 602f, 1478f, 87f, 30f),
        w("79", 658f, 1474f, 20f, 24f),
        w("48475501", 605f, 1548f, 79f, 21f),
        w("4932498263", 619f, 1615f, 103f, 24f),
        w("48475272", 612f, 1681f, 80f, 18f),
        w("900105886-001", 864f, 1063f, 198f, 39f),
        w("HU", 799f, 856f, 43f, 38f),
        w("ID", 837f, 856f, 27f, 38f),
        w("Box", 978f, 1088f, 37f, 24f),
        w("cOunt", 1033f, 1088f, 54f, 24f),
        w("1o1", 993f, 1121f, 67f, 29f),
        w("104", 1020f, 1213f, 29f, 15f),
        w("80", 1009f, 1292f, 18f, 19f),
        w("180", 1010f, 1367f, 29f, 19f),
        w("114", 1001f, 1509f, 27f, 14f),
        w("50", 986f, 1640f, 25f, 19f),
        w("160", 998f, 1575f, 27f, 13f),
        w("70", 1211f, 1627f, 17f, 13f),
        w("20", 1234f, 1353f, 18f, 17f),
        w("20", 1232f, 1494f, 16f, 14f),
        w("Delivery", 1277f, 1092f, 84f, 33f),
        w("900105886", 1294f, 1120f, 125f, 42f),
        w("|140", 1242f, 1279f, 35f, 19f),
        w("Pos.", 1253f, 1213f, 38f, 21f),
        w("470041", 1326f, 1283f, 61f, 19f),
        w("47004133", 1319f, 1428f, 80f, 32f),
        w("10", 1215f, 1563f, 17f, 14f),
        w("470041337", 1312f, 1564f, 91f, 20f),
        w("470041", 1321f, 1357f, 58f, 26f),
        w("47004133", 1314f, 1497f, 82f, 24f),
        w("4700413372", 1310f, 1628f, 93f, 21f),
        w("4700413372", 1299f, 1688f, 103f, 30f),
    )

    private val noteAngle = 0.0f
    private val noteCodes = listOf<OcrCodeAt>()
    private val note = listOf(
        w("60", 132f, 1978f, 19f, 15f),
        w("50", 157f, 1856f, 17f, 13f),
        w("Consignee", 244f, 809f, 99f, 22f),
        w("20", 182f, 1530f, 15f, 13f),
        w("Pos.", 185f, 1298f, 31f, 14f),
        w("30", 186f, 1640f, 16f, 12f),
        w("40", 184f, 1747f, 18f, 12f),
        w("Item", 247f, 1299f, 35f, 14f),
        w("No.", 282f, 1299f, 25f, 14f),
        w("Item", 249f, 1333f, 34f, 14f),
        w("No.", 284f, 1333f, 26f, 14f),
        w("No.", 335f, 1367f, 25f, 18f),
        w("No.", 473f, 1370f, 24f, 18f),
        w("49560734", 270f, 1423f, 77f, 14f),
        w("4700413370", 282f, 1478f, 102f, 17f),
        w("4932480022", 278f, 1534f, 94f, 14f),
        w("4700413370", 283f, 1591f, 102f, 15f),
        w("48475551", 267f, 1644f, 69f, 14f),
        w("4700413370", 285f, 1700f, 98f, 15f),
        w("4932499328", 278f, 1752f, 92f, 14f),
        w("4700413370", 271f, 1806f, 105f, 15f),
        w("4932492208", 256f, 1861f, 98f, 14f),
        w("4700413370", 248f, 1921f, 108f, 19f),
        w("49325001", 224f, 1984f, 78f, 16f),
        w("18", 277f, 1984f, 17f, 16f),
        w("4700413370", 229f, 2051f, 111f, 20f),
        w("10", 198f, 2237f, 11f, 14f),
        w("Delivery", 756f, 659f, 107f, 34f),
        w("Note", 851f, 653f, 60f, 30f),
        w("Delivery", 733f, 693f, 61f, 24f),
        w("Quantity", 908f, 1374f, 64f, 15f),
        w("46", 886f, 1462f, 19f, 13f),
        w("PC", 910f, 1462f, 19f, 13f),
        w("100", 891f, 1570f, 26f, 15f),
        w("PC", 919f, 1571f, 19f, 15f),
        w("45", 886f, 1683f, 18f, 13f),
        w("PC", 910f, 1683f, 20f, 13f),
        w("37", 889f, 1791f, 17f, 13f),
        w("PC", 913f, 1791f, 19f, 13f),
        w("900105884", 1011f, 674f, 94f, 29f),
        w("20", 897f, 1906f, 19f, 14f),
        w("PC", 922f, 1906f, 20f, 14f),
        w("72", 904f, 2033f, 21f, 17f),
        w("PC", 932f, 2033f, 22f, 17f),
        w("Page", 1159f, 608f, 48f, 28f),
        w("1", 1194f, 602f, 9f, 22f),
        w("of2", 1220f, 598f, 35f, 26f),
        w("045242504220", 1137f, 1476f, 120f, 15f),
        w("4058546378165", 1135f, 1588f, 126f, 17f),
        w("045242368846", 1131f, 1700f, 113f, 13f),
        w("4058546564926", 1143f, 1807f, 131f, 17f),
        w("4058546415754", 1163f, 1924f, 136f, 15f),
        w("405854657", 1163f, 2054f, 98f, 21f),
        w("2822", 1234f, 2056f, 42f, 20f),
    )

    private val tagAngle = 0.0f
    private val tagCodes = listOf<OcrCodeAt>(OcrCodeAt("857084645764493792", 915f, 1890f), OcrCodeAt("4932493844", 1921f, 716f))
    private val tag = listOf(
        w("1", 786f, 894f, 23f, 80f),
        w("Receipt", 284f, 1392f, 146f, 57f),
        w("id:", 400f, 1394f, 54f, 56f),
        w("018049D033", 617f, 1397f, 255f, 59f),
        w("TAG", 258f, 1576f, 100f, 94f),
        w("SKU:", 1639f, 578f, 121f, 51f),
        w("4932493844", 1956f, 570f, 301f, 68f),
        w("QTY:", 1638f, 967f, 114f, 50f),
        w("Pack", 1642f, 1061f, 113f, 62f),
        w("config:", 1799f, 1061f, 165f, 62f),
        w("Packed", 1666f, 1149f, 165f, 54f),
        w("on:", 1810f, 1146f, 72f, 53f),
        w("SKU:", 1858f, 1517f, 124f, 64f),
        w("45", 1992f, 964f, 58f, 47f),
        w("4932493844", 2119f, 1061f, 278f, 62f),
        w("ONEWA", 2073f, 1149f, 183f, 63f),
        w("Y", 2172f, 1147f, 17f, 58f),
        w("016196002003", 2214f, 1522f, 346f, 53f),
        w("0", 2669f, 316f, 11f, 42f),
        w("Supplier", 1700f, 1517f, 200f, 64f),
    )

    @Test
    fun labelTiltedWithSecondCutLabel() {
        val docs = DocParser.parse(label, labelCodes, labelAngle)
        // Друга, обрізана наклейка праворуч — не береться.
        assertEquals(1, docs.size)
        val d = docs[0]
        assertEquals(DocKind.LABEL, d.kind)
        assertEquals("900105886-001", d.hu)
        assertEquals("900105886", d.deliveryNote)
        val rows = d.rows.map { Triple(it.pos, it.sku, it.qty) }
        // Як на фото; «135» на 4-му рядку ML Kit не прочитав — 0, а не чуже число.
        assertEquals(
            listOf(
                Triple(50, "49560244", 104L), Triple(130, "48001083", 80L), Triple(80, "4932363705", 180L),
                Triple(40, "4932373379", 0L), Triple(110, "48475501", 114L), Triple(60, "4932498263", 160L),
                Triple(100, "48475272", 50L),
            ),
            rows,
        )
        assert(d.rows.all { it.pa == "4700413372" })
        // Рамка рядка на фото — щоб підсвітити його на наклейці.
        assert(d.rows.all { it.right > it.left && it.bottom > it.top })
    }

    @Test
    fun deliveryNotePage() {
        val d = DocParser.parse(note, noteCodes, noteAngle).single()
        assertEquals(DocKind.DELIVERY_NOTE, d.kind)
        assertEquals("900105884", d.deliveryNote)
        assertEquals(1, d.page)
        assertEquals(2, d.pages)
        assertEquals(
            listOf("49560734" to 46L, "4932480022" to 100L, "48475551" to 45L, "4932499328" to 37L, "4932492208" to 20L, "4932500118" to 72L),
            d.rows.map { it.sku to it.qty },
        )
        assert(d.rows.all { it.pa == "4700413370" })
    }

    @Test
    fun terminalTag() {
        val d = DocParser.parse(tag, tagCodes, tagAngle).single()
        assertEquals(DocKind.TAG, d.kind)
        assertEquals("857084645764493792", d.hu)
        val r = d.rows.single()
        assertEquals("4932493844", r.sku)
        assertEquals(45L, r.qty)
        // «018049D033» — D прочитано замість 0.
        assertEquals("0180490033", r.pa)
    }

    @Test
    fun nothingKnown() {
        assertNull(DocParser.kind(listOf(w("Hello", 1f, 1f, 1f, 1f))))
        assertEquals(0, DocParser.parse(listOf(w("Hello", 1f, 1f, 1f, 1f))).size)
    }

    // ——— 0.9.4.5: фото користувача 19.12 (лише числа й заголовки) ———

    /** Наклейка: «Consignment» унизу — не друга наклейка; «|20» — це 20; рядок без PA — за SKU; QTY похила. */
    private fun label19(first: List<OcrWord>) = listOf(
            w("Consignee", 137f, 417f, 166f, 45f), w("HU", 1094f, 404f, 70f, 68f), w("ID", 1153f, 403f, 44f, 67f),
            w("Box", 1353f, 760f, 55f, 31f), w("count", 1439f, 760f, 85f, 31f), w("900105282", 208f, 817f, 198f, 41f),
            w("Pos.", 178f, 936f, 68f, 27f), w("aTY", 1414f, 935f, 60f, 29f),
            w("70", 189f, 1025f, 30f, 22f), w("4700412447", 351f, 1042f, 156f, 22f), w("4932459073", 791f, 1045f, 158f, 28f),
            w("60", 207f, 1125f, 26f, 22f), w("4700412447", 365f, 1142f, 148f, 26f), w("4932498357", 794f, 1149f, 159f, 24f), w("36", 1378f, 1134f, 30f, 23f),
            w("54", 964f, 1137f, 25f, 28f),
            w("120", 226f, 1227f, 41f, 22f), w("4700412447", 372f, 1245f, 150f, 27f), w("4932459087", 795f, 1253f, 157f, 25f), w("32", 1367f, 1238f, 29f, 23f),
            w("80", 228f, 1327f, 28f, 22f), w("4700412447", 378f, 1346f, 148f, 26f), w("4932480032", 795f, 1354f, 153f, 23f), w("100", 1365f, 1336f, 43f, 21f),
            w("140", 245f, 1423f, 42f, 20f), w("4700412447", 386f, 1440f, 145f, 25f), w("4932312479", 795f, 1447f, 149f, 24f), w("35", 1345f, 1428f, 29f, 20f),
            w("30", 250f, 1511f, 25f, 18f), w("4700412447", 398f, 1526f, 144f, 23f), w("4932480018", 798f, 1533f, 147f, 19f), w("100", 1341f, 1515f, 41f, 19f),
            w("50", 264f, 1588f, 21f, 13f), w("4932471528", 799f, 1610f, 142f, 19f), w("24", 1321f, 1596f, 25f, 17f),
            w("Consignent", 376f, 1993f, 134f, 32f), w("ID:", 470f, 1993f, 40f, 32f),
        ) + first

    private fun qtyOfFirst(first: List<OcrWord>) =
        DocParser.parse(label19(first), listOf(OcrCodeAt("900105282-001", 1198f, 577f))).single().rows.first().qty

    /** «|» на краю: слово завширшки у дві цифри — лінія клітинки (20), у три — одиниця (120). */
    @Test
    fun barByWidth() {
        assertEquals(20L, qtyOfFirst(listOf(w("|20", 1388f, 1028f, 31f, 24f))))
        assertEquals(120L, qtyOfFirst(listOf(w("|20", 1383f, 1028f, 43f, 24f))))
        assertEquals(120L, qtyOfFirst(listOf(w("120|", 1383f, 1028f, 43f, 24f))))
    }

    /** Число, розірване пробілом: «1 20» — 120; далекі сусіди (інша клітинка) не склеюються. */
    @Test
    fun splitQuantity() {
        assertEquals(120L, qtyOfFirst(listOf(w("1", 1371f, 1028f, 12f, 24f), w("20", 1396f, 1028f, 28f, 24f))))
    }

    @Test
    fun labelWithoutPaInLastRow() {
        val scan = DocParser.parse(label19(listOf(w("|20", 1388f, 1028f, 31f, 24f))), listOf(OcrCodeAt("900105282-001", 1198f, 577f))).single()
        assertEquals("900105282-001", scan.hu)
        assertEquals(listOf(70, 60, 120, 80, 140, 30, 50), scan.rows.map { it.pos })
        assertEquals(listOf(20L, 36, 32, 100, 35, 100, 24), scan.rows.map { it.qty })
        assertEquals("4932471528", scan.rows.last().sku)
        assertEquals("4700412447", scan.rows.last().pa)
    }

    /** Деліверка: «-1 pc» у кінці опису — не «PC» кількості («D7490» не стає кількістю). */
    @Test
    fun deliveryNotePcInDescription() {
        val ws = listOf(
            w("Delivery", 500f, 300f, 90f, 22f), w("Note", 560f, 300f, 50f, 22f), w("Quantity", 1041f, 1224f, 78f, 22f),
            w("10", 180f, 1237f, 22f, 16f), w("4932363667", 291f, 1245f, 111f, 22f), w("4700419422", 294f, 1313f, 122f, 24f),
            w("D7490", 673f, 1265f, 60f, 22f), w("8x40Omm-1", 761f, 1270f, 108f, 24f), w("pc", 826f, 1273f, 21f, 19f),
            w("120", 1019f, 1326f, 31f, 18f), w("PC", 1052f, 1326f, 23f, 18f),
            w("20", 174f, 1366f, 18f, 15f), w("4932352469", 286f, 1375f, 111f, 21f), w("4700419422", 289f, 1442f, 118f, 25f),
            w("510", 1013f, 1455f, 33f, 19f), w("PC", 1048f, 1455f, 24f, 19f),
            w("30", 176f, 1493f, 19f, 15f), w("4932363662", 286f, 1502f, 111f, 28f), w("4700419422", 294f, 1563f, 117f, 23f),
            w("182", 1005f, 1583f, 30f, 18f), w("PC", 1038f, 1583f, 23f, 18f),
            w("40", 178f, 1615f, 25f, 16f), w("4932363695", 286f, 1624f, 108f, 28f), w("4700419422", 278f, 1691f, 119f, 25f),
            w("22x460mm-1", 746f, 1653f, 116f, 27f), w("pc", 818f, 1658f, 20f, 20f),
            w("180", 998f, 1709f, 31f, 18f), w("PC", 1031f, 1710f, 23f, 18f),
        )
        val scan = DocParser.parse(ws, angle = 2.6f).single()
        assertEquals(DocKind.DELIVERY_NOTE, scan.kind)
        assertEquals(listOf(120L, 510, 182, 180), scan.rows.map { it.qty })
    }

    /** TAG: SKU з літерами, кількість без підпису «Qty», «TAG IL» — теж TAG ID. */
    @Test
    fun tagAlnumSku() {
        val ws = listOf(
            w("DSV", 256f, 796f, 146f, 80f), w("Site:", 238f, 965f, 69f, 28f), w("PLMANO1", 496f, 939f, 190f, 50f),
            w("TAG", 257f, 1354f, 80f, 67f), w("IL", 336f, 1351f, 39f, 64f), w("657084645745426876", 670f, 1337f, 572f, 87f),
            w("SKU:", 1008f, 708f, 66f, 32f), w("BEUTEL2", 1165f, 701f, 126f, 54f),
            w("IScription:", 1098f, 877f, 138f, 54f), w("96000", 1259f, 913f, 80f, 41f),
            w("k", 1074f, 990f, 21f, 34f), w("config:", 1140f, 983f, 97f, 41f), w("9999P", 1271f, 966f, 82f, 40f),
            w("Icked", 1096f, 1042f, 73f, 38f), w("on:", 1166f, 1033f, 47f, 34f), w("ONEWAY", 1309f, 1013f, 124f, 46f),
            w("Suoplier", 1117f, 1247f, 122f, 52f), w("SKU:", 1225f, 1229f, 79f, 45f),
        )
        val scan = DocParser.parse(ws, angle = -5.1f).single()
        assertEquals(DocKind.TAG, scan.kind)
        assertEquals("BEUTEL2", scan.rows.single().sku)
        assertEquals(96000L, scan.rows.single().qty)
        assertEquals("657084645745426876", scan.hu)
    }

    /** Обрізаний TAG («BEUTEL» без цифри): SKU не вигадуємо. */
    @Test
    fun tagCutSku() {
        val ws = listOf(
            w("TAG", 257f, 1354f, 80f, 67f), w("IC", 336f, 1351f, 39f, 64f), w("657084645745426876", 670f, 1337f, 572f, 87f),
            w("SKU:", 1008f, 708f, 66f, 32f), w("BEUTEL", 1165f, 701f, 126f, 54f),
        )
        assertEquals(DocKind.TAG, DocParser.kind(ws))
        assertEquals(emptyList<Any>(), DocParser.parse(ws))
    }

    @Test
    fun singleRowNoteQtyAtPaLevel() {
        // 0.9.6.1: накладна з одним рядком — «1191 PC» на рівні PA (нижче SKU) теж кількість цього рядка.
        val words = listOf(
            w("Delivery", 500f, 100f, 80f, 14f), w("Note", 560f, 100f, 40f, 14f), w("900105423", 700f, 130f, 80f, 14f),
            w("10", 170f, 1323f, 15f, 11f), w("4931467616", 254f, 1328f, 80f, 12f), w("CARTON", 450f, 1332f, 60f, 16f),
            w("4700412628", 255f, 1376f, 83f, 14f), w("1191", 780f, 1371f, 30f, 12f), w("PC", 805f, 1371f, 18f, 12f),
        )
        val d = DocParser.parse(words).single()
        assertEquals(1191L, d.rows.single().qty)
    }

    /** Номер накладної й дата з шапки — не SKU (з 0.9.9.3: PA з документів брав «900105425» і «16102026» за рядки). */
    @Test
    fun headerNumbersAreNotSku() {
        assertEquals(true, DocParser.headerNumber("900105425", "900105425"))
        assertEquals(true, DocParser.headerNumber("900105999"))
        assertEquals(true, DocParser.headerNumber("16102026"))
        assertEquals(true, DocParser.headerNumber("20261016"))
        assertEquals(false, DocParser.headerNumber("49324808"))
        assertEquals(false, DocParser.headerNumber("48227118"))
        assertEquals(false, DocParser.headerNumber("4932501963"))
    }
}
