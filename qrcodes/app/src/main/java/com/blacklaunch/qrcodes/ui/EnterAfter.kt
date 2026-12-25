package com.blacklaunch.qrcodes.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Коди, які після тексту ще й «натискають Enter» (див. Symbol.encodeWithEnter): для систем, що чекають підтвердження
 * після сканування. Вмикається один раз у меню коду й запам'ятовується; вимикається там само.
 */
object EnterAfter {
    private const val PREFS = "enter_after"
    private const val KEY = "ids"

    var ids by mutableStateOf<Set<Long>>(emptySet())
        private set

    fun load(context: Context) {
        ids = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()).orEmpty()
            .mapNotNull { it.toLongOrNull() }.toSet()
    }

    fun isOn(id: Long): Boolean = id in ids

    fun toggle(context: Context, id: Long) = write(context, if (id in ids) ids - id else ids + id)

    /** Увімкнути для кодів з резервної копії. */
    fun addAll(context: Context, more: Collection<Long>) {
        if (more.isNotEmpty()) write(context, ids + more)
    }

    private fun write(context: Context, value: Set<Long>) {
        ids = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, ids.map { it.toString() }.toSet()).apply()
    }
}

/**
 * Яким символом коди «натискають Enter» ([com.blacklaunch.qrcodes.qr.EnterKey]) — один вибір на всю програму
 * (Налаштування → «Enter у кодах», перевірка — «Перевірка сканера»). Типово CR.
 */
object EnterWay {
    private const val PREFS = "settings"
    private const val KEY = "enter_mode"

    var mode by androidx.compose.runtime.mutableIntStateOf(com.blacklaunch.qrcodes.qr.EnterKey.CR)
        private set

    /** Символи Enter для кодів зараз. */
    val text: String get() = com.blacklaunch.qrcodes.qr.EnterKey.of(mode)

    fun load(context: Context) {
        mode = com.blacklaunch.qrcodes.qr.EnterKey.valid(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, com.blacklaunch.qrcodes.qr.EnterKey.CR),
        )
    }

    /** Чи людина вже вибирала сама (тоді вибір із резервної копії її не перебиває). */
    fun chosen(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains(KEY)

    fun choose(context: Context, value: Int) {
        mode = com.blacklaunch.qrcodes.qr.EnterKey.valid(value)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, mode).apply()
    }
}
