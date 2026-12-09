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

    fun toggle(context: Context, id: Long) {
        ids = if (id in ids) ids - id else ids + id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY, ids.map { it.toString() }.toSet()).apply()
    }
}
