package com.blacklaunch.intrivo.glyph.label

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** Наклейка з «Моїх наклейок»: макет (можна відкрити й змінити) і мініатюра. */
data class SavedLabel(val id: Long, val time: Long, val design: LabelDesign, val thumb: File)

/**
 * «Мої наклейки» всередині програми: готові наклейки зберігаються як макети (не картинки), тож їх можна відкрити,
 * змінити й надрукувати знову. Нічого не йде ні в галерею, ні в мережу. Файли — у пам'яті програми.
 */
object CollectionStore {
    private fun dir(context: Context): File = File(context.applicationContext.filesDir, "gl_collection").apply { mkdirs() }

    fun load(context: Context): List<SavedLabel> = runCatching {
        dir(context).listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
            runCatching {
                val o = JSONObject(f.readText())
                val id = o.getLong("id")
                SavedLabel(id, o.getLong("t"), TemplateStore.designFrom(o.getJSONObject("design")) ?: return@runCatching null, File(dir(context), "$id.png"))
            }.getOrNull()
        }.sortedByDescending { it.time }
    }.getOrDefault(emptyList())

    /** Зберегти нову ([id] = null) або оновити наявну; повертає id. */
    fun save(context: Context, renderer: LabelRenderer, design: LabelDesign, id: Long? = null): Long {
        val key = id ?: System.currentTimeMillis()
        val o = JSONObject().put("id", key).put("t", System.currentTimeMillis()).put("design", TemplateStore.designJson(design))
        File(dir(context), "$key.json").writeText(o.toString())
        writeThumb(renderer, design, File(dir(context), "$key.png"))
        return key
    }

    fun delete(context: Context, id: Long) {
        File(dir(context), "$id.json").delete()
        File(dir(context), "$id.png").delete()
    }

    /** Фото фонів, якими користуються збережені наклейки (щоб прибирання їх не стерло). */
    fun backgrounds(context: Context): List<String> = load(context).mapNotNull { it.design.background?.source }

    private fun writeThumb(renderer: LabelRenderer, design: LabelDesign, file: File) {
        val longest = maxOf(design.size.widthMm, design.size.heightMm).coerceAtLeast(1f)
        val pxPerMm = THUMB_PX / longest
        val w = (design.size.widthMm * pxPerMm).toInt().coerceAtLeast(1)
        val h = (design.size.heightMm * pxPerMm).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(bitmap), pxPerMm, design, if (design.size.screen) LabelPalette.Phone else LabelPalette.Print)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private const val THUMB_PX = 900f
}
