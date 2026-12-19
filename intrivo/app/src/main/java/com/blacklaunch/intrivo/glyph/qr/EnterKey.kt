package com.blacklaunch.intrivo.glyph.qr

import com.blacklaunch.intrivo.codes.Terminal

/**
 * Яким символом код «натискає Enter». У Glyph усередині Intrivo — без свого вибору: беремо Enter Intrivo
 * ([Terminal], типово CR), щоб коди з Glyph і коди для термінала натискали Enter однаково (з 0.9.9).
 */
object EnterKey {
    const val LF = Terminal.ENTER_LF
    const val CR = Terminal.ENTER_CR
    const val CRLF = Terminal.ENTER_CRLF
    const val NUM = Terminal.ENTER_NUM
    const val NONE = Terminal.ENTER_NONE

    fun of(mode: Int): String = Terminal.enterOf(mode)

    fun valid(mode: Int): Int = if (mode in LF..NONE) mode else CR
}
