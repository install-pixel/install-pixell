package com.blacklaunch.qrcodes

import com.blacklaunch.qrcodes.ui.Melody
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MelodyTest {
    @Test
    fun onlyExactCode() {
        assertTrue(Melody.matches("210393"))
        assertTrue(Melody.matches(" 210393\n"))
        assertFalse(Melody.matches("2103930"))
        assertFalse(Melody.matches("1210393"))
        assertFalse(Melody.matches("21039"))
        assertFalse(Melody.matches(""))
    }
}
