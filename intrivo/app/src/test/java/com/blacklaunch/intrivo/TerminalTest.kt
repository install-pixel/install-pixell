package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.codes.PalletGroup
import com.blacklaunch.intrivo.codes.TermDate
import com.blacklaunch.intrivo.codes.TermSettings
import com.blacklaunch.intrivo.codes.Terminal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalTest {
    private val s = TermSettings()
    private val d = "\u001B[B"

    @Test fun adviceAndSku() {
        // Типово Enter — CR (VT100 Return); LF з Гліфа сканер не натискав.
        assertEquals("0180123456\r", Terminal.advice(" 0180123456 "))
        assertEquals("48016184\r", Terminal.sku("48016184"))
        assertEquals("48016184\n", Terminal.sku("48016184", TermSettings(enter = Terminal.ENTER_LF)))
        assertEquals("48016184", Terminal.sku("48016184", TermSettings(enter = Terminal.ENTER_NONE)))
        assertEquals("1\u001BOM", Terminal.advice("1", TermSettings(enter = Terminal.ENTER_NUM)))
        assertEquals("rec155", Terminal.locn(155))
        assertEquals("", Terminal.locn(0))
        assertEquals("48016184P", Terminal.pack("48016184"))
    }

    @Test fun shortForm() {
        // Без дати й pack — курсор лишається на Type.
        assertEquals("240e${d}rec155${d}oneway", Terminal.form(240, "rec155", Terminal.TYPE_PALLET, null, null, s))
    }

    @Test fun packWithoutDate() {
        // Cond і SKU-LBL пропускаємо, день/місяць/рік порожні — лише стрілки.
        val f = Terminal.form(240, "rec155", "oneway", null, "48016184P", s)
        assertEquals("240e${d}rec155${d}oneway$d$d$d$d$d${d}48016184P", f)
    }

    @Test fun dateWithoutPack() {
        val f = Terminal.form(30, "rec150", "oneway", TermDate(5, 3, 2027), null, s)
        // День і місяць термінал перескакує сам — між датою стрілок немає.
        assertEquals("30e${d}rec150${d}oneway$d$d${d}0503 2027", f)
    }

    @Test fun arrowAndEnter() {
        val f = Terminal.form(1, "rec150", "oneway", null, null, TermSettings(arrowO = true, endEnter = true))
        assertEquals("1e\u001BOBrec150\u001BOBoneway\r", f)
    }

    @Test fun emptyLocnKeepsArrows() {
        assertEquals("5e$d${d}oneway", Terminal.form(5, "", "oneway", null, null, s))
    }

    @Test fun groups() {
        // 1000 шт, 15 в коробці, 32 коробки на палеті → 2 × 480 + 40.
        assertEquals(listOf(PalletGroup(2, 480), PalletGroup(1, 40)), Terminal.defaultGroups(1000, 15, 32))
        assertEquals(listOf(PalletGroup(2, 480)), Terminal.defaultGroups(960, 15, 32))
        assertTrue(Terminal.defaultGroups(0, 15, 32).isEmpty())
        val mixed = Terminal.parseGroups("51x45;20x30; 1x15 ;bad;0x5")
        assertEquals(listOf(PalletGroup(51, 45), PalletGroup(20, 30), PalletGroup(1, 15)), mixed)
        assertEquals(2910, mixed.sumOf { it.total })
        assertEquals("51x45;20x30;1x15", Terminal.formatGroups(mixed))
    }

    @Test fun expand() {
        val slots = Terminal.expand(listOf(PalletGroup(2, 480), PalletGroup(1, 40)))
        assertEquals(3, slots.size)
        assertEquals(listOf(1, 2, 3), slots.map { it.number })
        assertEquals(listOf(false, false, true), slots.map { it.odd })
        assertTrue(slots.all { it.of == 3 })
    }

    @Test fun editorRows() {
        assertEquals(listOf(PalletGroup(10, 2)), Terminal.groupsOf(listOf("10" to "2")))
        // Палета без кількості — пропускаємо (третя наклейка, яку переклали на іншу палету); без числа палет — одна.
        assertEquals(listOf(PalletGroup(10, 2)), Terminal.groupsOf(listOf("10" to "2", "1" to "")))
        assertEquals(listOf(PalletGroup(1, 100), PalletGroup(1, 20)), Terminal.groupsOf(listOf("" to "100", "1" to "20")))
        assertEquals(null, Terminal.groupsOf(listOf("1" to "")))
        assertEquals(null, Terminal.groupsOf(listOf("0" to "5")))
        assertEquals(null, Terminal.groupsOf(emptyList()))
    }

    @Test fun dateAndPack() {
        // Як на терміналі: 01 → сам на місяць, «10 » → сам на рік, 2026, ↓ на Pack.
        val f = Terminal.form(120, "rec157", "oneway", TermDate(1, 10, 2026), "4932498089P", s)
        assertEquals("120e${d}rec157${d}oneway$d$d${d}0110 2026${d}4932498089P", f)
    }

    @Test fun loginCartVsh() {
        assertEquals("2112\r", Terminal.login())
        assertEquals("WSH012\r", Terminal.cart("WSH012"))
        assertEquals("WSH012", Terminal.vsh(" 12 "))
        assertEquals("WSH001", Terminal.vsh("1"))
        assertEquals("*WSH001", Terminal.vsh("*wsh001"))
        assertEquals("WSH007", Terminal.vsh("vsh007"))
        assertEquals("", Terminal.vsh(" "))
    }

    @Test fun steps() {
        val k = com.blacklaunch.intrivo.codes.CodeStep.Kind.values()
        val a = com.blacklaunch.intrivo.codes.CodeSteps.of(login = true, pallets = 2, cart = false).map { it.kind.name + it.slot }
        assertEquals(listOf("Login-1", "Advice-1", "Sku0", "Form0", "Sku1", "Form1"), a)
        val b = com.blacklaunch.intrivo.codes.CodeSteps.of(login = false, pallets = 1, cart = true).map { it.kind.name + it.slot }
        assertEquals(listOf("Advice-1", "Sku0", "Form0", "Cart0"), b)
        assertEquals(5, k.size)
    }

    @Test
    fun crtnFillsWholeOnewayField() {
        // CRTN — 6 знаків, як ONEWAY: затирає ONEWAY, що лишився в полі терміналу (з 0.8).
        assertEquals(Terminal.TYPE_PALLET.length, Terminal.TYPE_CART.length)
        assertEquals("crtn  ", Terminal.TYPE_CART)
    }

    @Test fun adviceStepSkippedInSamePa() {
        val a = com.blacklaunch.intrivo.codes.AdviceStep
        assertEquals(true, a.needed(1, null, false))
        assertEquals(false, a.needed(1, 1, false))
        assertEquals(true, a.needed(1, 2, false))
        assertEquals(true, a.needed(1, 1, true))
        val steps = com.blacklaunch.intrivo.codes.CodeSteps.of(login = false, pallets = 1, cart = false, advice = false)
        assertEquals(listOf(com.blacklaunch.intrivo.codes.CodeStep.Kind.Sku, com.blacklaunch.intrivo.codes.CodeStep.Kind.Form), steps.map { it.kind })
    }
}
