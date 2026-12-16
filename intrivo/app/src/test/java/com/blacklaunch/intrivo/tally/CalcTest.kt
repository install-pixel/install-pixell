package com.blacklaunch.intrivo.tally

import com.blacklaunch.intrivo.tally.calc.Display
import com.blacklaunch.intrivo.tally.calc.Expr
import com.blacklaunch.intrivo.tally.calc.Input
import com.blacklaunch.intrivo.tally.calc.PalletInput
import com.blacklaunch.intrivo.tally.calc.Pallets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CalcTest {
    private fun v(e: String, lenient: Boolean = false): String = when (val r = Expr.eval(e, lenient)) {
        is Expr.Result.Ok -> Expr.plain(r.value)
        else -> r.toString()
    }

    @Test fun basics() {
        assertEquals("14", v("2+3*4"))
        assertEquals("20", v("(2+3)*4"))
        assertEquals("0.3", v("0.1+0.2"))
        assertEquals("0.3333333333", v("1/3"))
        assertEquals("-6", v("-2*3"))
        assertEquals("DivByZero", v("5/0"))
        assertEquals("TooBig", v("999999999*9999999"))
    }

    @Test fun percent() {
        assertEquals("220", v("200+10%"))
        assertEquals("180", v("200-10%"))
        assertEquals("20", v("200*10%"))
        assertEquals("0.5", v("50%"))
        assertEquals("246", v("200+23%"))
    }

    @Test fun lenient() {
        assertEquals("12", v("12+", lenient = true))
        assertEquals("7", v("(3+4", lenient = true))
        assertEquals("Incomplete", v("12+"))
    }

    @Test fun typing() {
        var i = Input()
        "12".forEach { i = i.digit(it)!! }
        i = i.op('+')!!
        i = i.op('*')!!
        assertEquals("12*", i.expr)
        assertNull(Input().op('*'))
        assertEquals("-", Input().op('-')!!.expr)
        i = Input("5").paren()
        assertEquals("5*(", i.expr)
        i = Input("(5").paren()
        assertEquals("(5)", i.expr)
        assertEquals("7", Input("0").digit('7')!!.expr)
        assertNull(Input("1.5").dot())
    }

    @Test fun freshAndChains() {
        val after = Input("240", fresh = true, chain = 7L)
        assertEquals(Input("3"), after.digit('3'))
        assertEquals(Input("240+", chain = 7L), after.op('+'))
        assertEquals(Input("12+60", chain = null), Input("12+5").insert("60", 9L))
        assertEquals(Input("60", chain = 9L), Input("").insert("60", 9L))
        assertEquals(Input("2*(-4)"), Input("2*").insert("-4", 1L))
    }

    @Test fun display() {
        assertEquals("12 480,5", Display.number("12480.5", comma = true))
        assertEquals("−5 + 1 000 × 2", Display.expr("-5+1000*2", comma = false))
    }

    @Test fun pallets() {
        val r = Pallets.calc(PalletInput(qty = 1000, unitsPerBox = 15, boxesPerPallet = 32))!!
        assertEquals(66, r.boxes)
        assertEquals(10, r.looseUnits)
        assertEquals(2, r.fullPallets)
        assertEquals(2, r.partialBoxes)
        assertEquals(40, r.partialUnits)
        assertEquals(3, r.totalPallets)
        assertEquals(480, r.unitsPerFullPallet)
        val exact = Pallets.calc(PalletInput(960, 15, 32))!!
        assertEquals(2, exact.totalPallets)
        assertTrue(!exact.hasPartial)
        assertNull(Pallets.calc(PalletInput(0, 15, 32)))
    }

    @Test fun packConfig() {
        assertEquals(Pallets.PackConfig(32, 15), Pallets.parseConfig("1P – 32B – 15E"))
        assertEquals(Pallets.PackConfig(32, 15), Pallets.parseConfig("1p-32b-15e"))
        assertEquals(Pallets.PackConfig(30, 4), Pallets.parseConfig("30B-4E"))
        assertEquals(Pallets.PackConfig(32, 10), Pallets.parseConfig("1P-32B-1OE"))
        assertTrue(Pallets.parseConfig("1P-9999B-1E")!!.placeholder)
        assertNull(Pallets.parseConfig("hello"))
    }
}
