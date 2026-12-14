package com.blacklaunch.qrcodes

import com.blacklaunch.qrcodes.qr.EnterKey
import com.blacklaunch.qrcodes.qr.FieldType
import com.blacklaunch.qrcodes.qr.FormField
import com.blacklaunch.qrcodes.qr.MoveKey
import com.blacklaunch.qrcodes.qr.ScanForm
import org.junit.Assert.assertEquals
import org.junit.Test

class ScanFormTest {
    private val day = java.util.GregorianCalendar(2026, 10, 3).time

    private val form = ScanForm(
        id = "f",
        name = "Прийом",
        fields = listOf(
            FormField("SKU", FieldType.SCAN),
            FormField("Рампа", FieldType.CHOICE, options = listOf("R1", "R2")),
            FormField("Дата", FieldType.DATE, datePattern = "ddMM yyyy"),
            FormField("Pack", FieldType.DERIVED, source = 0, suffix = "P"),
            FormField("К-сть", FieldType.NUMBER, suffix = "E"),
        ),
        separator = 2,
        custom = "|",
        endEnter = true,
    )

    @Test
    fun buildsContentWithDerivedSuffixesAndDate() {
        val c = form.content(listOf("12345", "R2", "", "", "24"), List(5) { true }, day)
        assertEquals("12345|R2|0311 2026|12345P|24E\r", c)
    }

    @Test
    fun switchedOffFieldStaysAsSkip() {
        val c = form.content(listOf("12345", "R2", "", "", "24"), listOf(true, true, false, true, true), day)
        assertEquals("12345|R2||12345P|24E\r", c)
    }

    @Test
    fun enterFollowsChosenWay() {
        val f = ScanForm("e", "e", listOf(FormField("a", FieldType.TEXT, "A"), FormField("b", FieldType.TEXT, "B")), separator = 0, endEnter = true)
        val v = listOf("", "")
        val on = listOf(true, true)
        assertEquals("A\rB\r", f.content(v, on, day))
        assertEquals("A\nB\n", f.content(v, on, day, EnterKey.of(EnterKey.LF)))
        assertEquals("A\r\nB\r\n", f.content(v, on, day, EnterKey.of(EnterKey.CRLF)))
        assertEquals("A\u001BOMB\u001BOM", f.content(v, on, day, EnterKey.of(EnterKey.NUM)))
        assertEquals("AB", f.content(v, on, day, EnterKey.of(EnterKey.NONE)))
        // Перехід «Enter» після окремого поля — теж вибраним способом.
        val g = f.copy(separator = 1, fields = listOf(FormField("a", FieldType.TEXT, "A", move = MoveKey.ENTER), FormField("b", FieldType.TEXT, "B")))
        assertEquals("A\nB\n", g.content(v, on, day, EnterKey.of(EnterKey.LF)))
        assertEquals(EnterKey.CR, EnterKey.valid(99))
    }

    @Test
    fun stepsSkipSwitchedOffFields() {
        val form = ScanForm("t", "t", listOf(FormField("a", FieldType.TEXT, "A"), FormField("b", FieldType.TEXT, "B"), FormField("c", FieldType.TEXT, "C")))
        val active = form.activeSteps(listOf("", "", ""), listOf(true, false, true), java.util.Date(0))
        assertEquals(listOf(0, 2), active)
        assertEquals(0, form.skipBefore(active, 0))
        assertEquals(1, form.skipBefore(active, 1))
    }

    @Test
    fun terminalDownArrowSeparator() {
        val form = ScanForm("t", "t", listOf(FormField("a", FieldType.TEXT, "A"), FormField("b", FieldType.TEXT, "B")), separator = 3, endEnter = false)
        assertEquals("A\u001B[BB", form.content(listOf("", ""), listOf(true, true), java.util.Date(0)))
    }

    @Test
    fun receivingScreenWithSkipsAndRightArrows() {
        val f = ScanForm(
            "r", "RcvPreCmp",
            listOf(
                FormField("Qty", FieldType.NUMBER, suffix = "E"),
                FormField("Locn", FieldType.TEXT, "REC154"),
                FormField("Ownr", FieldType.SKIP),
                FormField("Type", FieldType.TEXT, "ONEWAY", move = MoveKey.RIGHT, moveTimes = 2),
                FormField("Date", FieldType.DATE, datePattern = "ddMM yyyy", offKey = MoveKey.RIGHT, offTimes = 9),
                FormField("Pack", FieldType.SCAN, suffix = "P"),
            ),
            separator = 3, endEnter = false,
        )
        val d = "\u001B[B"; val r = "\u001B[C"
        val v = listOf("24", "", "", "", "", "4933492825")
        assertEquals("24E${d}REC154$d$d" + "ONEWAY$r$r" + "0311 2026$d" + "4933492825P", f.content(v, List(6) { true }, day))
        assertEquals("24E${d}REC154$d$d" + "ONEWAY$r$r" + r.repeat(9) + "4933492825P", f.content(v, listOf(true, true, true, true, false, true), day))
        assertEquals("24E${d}REC154$d$d" + "ONEWAY$r$r" + "0311 2026", f.content(v, listOf(true, true, true, true, true, false), day))
    }

    @Test
    fun fieldWithoutSwitchIsAlwaysOn() {
        val f = ScanForm("s", "s", listOf(FormField("a", FieldType.TEXT, "A", switchable = false), FormField("b", FieldType.TEXT, "B")), separator = 1, endEnter = false)
        assertEquals("A\tB", f.content(listOf("", ""), listOf(false, true), day))
        assertEquals("A", f.content(listOf("", ""), listOf(false, false), day))
    }

    @Test
    fun formLinkRoundTrips() {
        assertEquals("abc", ScanForm.idFromLink(ScanForm("abc", "n", emptyList()).link))
        assertEquals(null, ScanForm.idFromLink("https://example.com"))
    }

    @Test
    fun editableDateTakesTypedValueOrToday() {
        val f = ScanForm("d", "d", listOf(FormField("Дата", FieldType.DATE, datePattern = "ddMM yyyy", dateEditable = true)), endEnter = false)
        assertEquals("0311 2026", f.content(listOf(""), listOf(true), day))
        assertEquals("0511 2026", f.content(listOf("0511 2026"), listOf(true), day))
        // Відкривається щоразу з сьогоднішньою (навіть якщо «пам'ятати введене»).
        assertEquals(listOf(""), f.copy(remember = true, lastValues = listOf("0111 2026")).startValues())
    }
}
