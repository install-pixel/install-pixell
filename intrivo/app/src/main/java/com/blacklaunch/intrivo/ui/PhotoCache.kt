package com.blacklaunch.intrivo.ui

import android.graphics.Bitmap
import android.util.LruCache
import com.blacklaunch.intrivo.scan.decodeUpright
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Фото для екрана (з 0.9.1). Файл на диску вже стиснутий (≈ 400 КБ), але щоб показати, телефон розгортає JPEG у
 * пікселі — це вже ≈ 15 МБ на сторінку. Раніше кожна мініатюра, стрічка й переглядач робили це заново й усі разом —
 * пам'ять кінчалась, фото ставали чорними. Тепер: розгорнуте фото пам'ятається (до 1/8 пам'яті програми, найдавніші
 * забуваються самі), розгортається не більше двох одночасно й одразу до потрібного розміру; не вистачило пам'яті —
 * забуваємо всі розгорнуті й пробуємо вдвічі менше.
 */
object PhotoCache {
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).coerceIn(8L shl 20, Int.MAX_VALUE.toLong()).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val gate = Semaphore(2)

    private fun key(path: String, maxSide: Int) = "$maxSide|$path"

    /** Уже розгорнуте — одразу, без очікування (щоб мініатюра не блимала при прокручуванні). */
    fun cached(path: String, maxSide: Int): Bitmap? = cache.get(key(path, maxSide))

    suspend fun load(path: String, maxSide: Int): Bitmap? {
        val k = key(path, maxSide)
        cache.get(k)?.let { return it }
        return gate.withPermit {
            cache.get(k) ?: withContext(Dispatchers.IO) { decode(path, maxSide) }?.also { cache.put(k, it) }
        }
    }

    private fun decode(path: String, maxSide: Int): Bitmap? = try {
        decodeUpright(path, maxSide)
    } catch (_: OutOfMemoryError) {
        clear()
        try { decodeUpright(path, maxSide / 2) } catch (_: OutOfMemoryError) { null }
    } catch (_: Exception) {
        null
    }

    /** Забути всі розгорнуті фото (пам'яті мало чи фото видалили). */
    fun clear() = cache.evictAll()
}
