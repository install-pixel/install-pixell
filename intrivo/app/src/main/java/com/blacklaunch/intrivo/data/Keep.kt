package com.blacklaunch.intrivo.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Черга фото, які ще не прочитані (з 0.9.9.7): до якої доставки знято кожне. Пишеться одразу після «Лишити» — програму
 * закрили чи вбили посеред читання, фото не губиться: дочитається після запуску. [Item.tries] — скільки разів уже
 * починали читати (фото, на якому програма падає, вдруге не читаємо, лише зберігаємо).
 */
class ReadQueue(context: Context) {
    data class Item(val path: String, val delivery: Long, val at: Long, val tries: Int)

    private val prefs = context.getSharedPreferences("read_queue", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val items: StateFlow<List<Item>> = state

    private fun load(): List<Item> = prefs.all.mapNotNull { (path, v) ->
        val p = (v as? String)?.split('|') ?: return@mapNotNull null
        Item(path, p.getOrNull(0)?.toLongOrNull() ?: return@mapNotNull null, p.getOrNull(1)?.toLongOrNull() ?: 0, p.getOrNull(2)?.toIntOrNull() ?: 0)
    }.sortedBy { it.at }

    @Synchronized
    fun put(item: Item) {
        prefs.edit().putString(item.path, "${item.delivery}|${item.at}|${item.tries}").apply()
        state.value = (state.value.filter { it.path != item.path } + item).sortedBy { it.at }
    }

    @Synchronized
    fun remove(path: String) {
        prefs.edit().remove(path).apply()
        state.value = state.value.filter { it.path != path }
    }
}

/**
 * Де зупинилися на екрані кодів (з 0.9.9.7): таг і код — для рядка й тих самих тагів; і Locn, вписаний для доставки.
 * Окремо від бази: пишеться на кожному коді, і перечитувати через це всю доставку не треба.
 */
class CodesPlace(context: Context) {
    private val prefs = context.getSharedPreferences("codes_place", Context.MODE_PRIVATE)

    /** Таг (з 0) і назва коду, на якому зупинились; null — починати спочатку. */
    fun get(line: Long, groups: String): Pair<Int, String>? {
        val p = prefs.getString("l$line", null)?.split('|') ?: return null
        if (p.size != 3 || p[2] != groups) return null
        return (p[0].toIntOrNull() ?: return null) to p[1]
    }

    fun set(line: Long, groups: String, slot: Int, kind: String) = prefs.edit().putString("l$line", "$slot|$kind|$groups").apply()

    fun clear(line: Long) = prefs.edit().remove("l$line").apply()

    /** Locn, змінений людиною для цієї доставки; рампу доставки змінили — знову типовий. */
    fun locn(delivery: Long, ramp: Int): String? =
        prefs.getString("d$delivery", null)?.takeIf { it.substringBefore('|') == ramp.toString() }?.substringAfter('|')

    fun setLocn(delivery: Long, ramp: Int, locn: String) = prefs.edit().putString("d$delivery", "$ramp|$locn").apply()
}
