package com.blacklaunch.intrivo.tally

import com.blacklaunch.intrivo.tally.calc.Paste
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PasteTest {
    private fun e(text: String) = Paste.expression(Paste.numbers(text))

    @Test fun column() {
        assertEquals("114+59+6", e("114\n59\n6"))
        assertEquals("114+59+6", e("114\r\n59\r\n\r\n6\n"))
    }

    @Test fun decimalsAndGroups() {
        assertEquals("1200+3.5", e("1 200\n3,5"))
        assertEquals("1200.5", e("1 200,5"))
        // Пробіл перед двома цифрами — це два числа.
        assertEquals("12+15", e("12 15"))
    }

    @Test fun negativeAndWords() {
        assertEquals("100-20", e("100\n-20"))
        assertEquals("12", e("A-12"))
        assertEquals("4+6", e("SKU 4 · 6 шт."))
    }

    @Test fun nothing() {
        assertNull(e("немає чисел"))
        assertNull(e(""))
    }
}
