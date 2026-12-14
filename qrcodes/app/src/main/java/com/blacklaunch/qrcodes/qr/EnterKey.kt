package com.blacklaunch.qrcodes.qr

/**
 * Яким символом код «натискає Enter» (форми, «Enter після коду»). Раніше форми слали LF («\n»), і термінал складу
 * (VT100: стрілки ESC [ B працюють) його не натискав — там клавіша Return дає CR («\r»). Тому типово CR, а що
 * спрацює на іншому сканері — видно на «Перевірці сканера» в Налаштуваннях. Номери — як в Intrivo.
 */
object EnterKey {
    const val LF = 0
    const val CR = 1
    const val CRLF = 2
    const val NUM = 3
    const val NONE = 4

    /** Символи Enter у коді; [NONE] — нічого (Enter натискаєш сам). Невідоме — CR. */
    fun of(mode: Int): String = when (mode) {
        LF -> "\n"
        CRLF -> "\r\n"
        NUM -> "\u001BOM"
        NONE -> ""
        else -> "\r"
    }

    fun valid(mode: Int): Int = if (mode in LF..NONE) mode else CR
}
