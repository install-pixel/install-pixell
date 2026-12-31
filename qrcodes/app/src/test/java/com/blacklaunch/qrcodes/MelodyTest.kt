package com.blacklaunch.qrcodes

import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.ui.Melody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MelodyTest {
    private fun answers(content: String, private: Boolean = true, locked: Boolean = true, format: String = "QR") =
        Melody.answers(QrCode(id = 1, content = content, format = format, isPrivate = private), locked)

    @Test
    fun onlyExactCode() {
        assertTrue(answers("210393"))
        assertTrue(answers(" 210393\n"))
        assertTrue(answers("210393", format = "BARCODE:CODE128"))
        assertFalse(answers("2103930"))
        assertFalse(answers("1210393"))
        assertFalse(answers("21039"))
        assertFalse(answers(""))
    }

    /** Хтось випадково створив такий код — тиша: треба ще позначити його приватним і відкрити відбитком чи PIN. */
    @Test
    fun onlyPrivateBehindTheLock() {
        assertFalse(answers("210393", private = false))
        assertFalse(answers("210393", locked = false))
    }
}
