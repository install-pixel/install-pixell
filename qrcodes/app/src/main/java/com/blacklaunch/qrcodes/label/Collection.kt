package com.blacklaunch.qrcodes.label

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** Наклейка з «Моїх наклейок»: макет (можна відкрити й змінити) і мініатюра. */
data class SavedLabel(val id: Long, val time: Long, val design: LabelDesign, val thumb: File)

/** Назва наклейки: підпис першого коду, а без кодів — перший напис. */
val LabelDesign.title: String?
    get() = (elements.filterIsInstance<Element.Qr>().firstOrNull()?.let { com.blacklaunch.qrcodes.data.displayTitle(it.title, it.content) }
        ?: elements.filterIsInstance<Element.Text>().firstOrNull()?.text?.trim()?.replace(Regex("\\s+"), " "))?.ifEmpty { null }

/**
 * «Мої наклейки» всередині програми: готові наклейки зберігаються як макети (не картинки), тож їх можна відкрити,
 * змінити й надрукувати знову. Нічого не йде ні в галерею, ні в мережу. Файли — у пам'яті програми.
 */
object CollectionStore {
    private fun dir(context: Context): File = File(context.applicationContext.filesDir, "collection").apply { mkdirs() }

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

    /** Наклейка без макета в пам'яті — макет читається, лише коли потрібен. */
    class Ref(val id: Long, val time: Long, private val file: File, val thumb: File) {
        fun design(): LabelDesign? = runCatching { TemplateStore.designFrom(JSONObject(file.readText()).getJSONObject("design")) }.getOrNull()
    }

    fun refs(context: Context): List<Ref> = dir(context).listFiles { f -> f.name.endsWith(".json") }.orEmpty().mapNotNull { f ->
        runCatching {
            val o = JSONObject(f.readText())
            Ref(o.getLong("id"), o.getLong("t"), f, File(dir(context), "${o.getLong("id")}.png"))
        }.getOrNull()
    }.sortedByDescending { it.time }

    /** Наклейка, якої немає в «Моїх наклейках» (ще на екрані редагування), — щоб передати її так само, як збережену. */
    fun loose(context: Context, design: LabelDesign): Ref {
        val dir = File(context.applicationContext.cacheDir, "loose").apply { mkdirs() }
        val now = System.currentTimeMillis()
        val file = File(dir, "label.json").apply { writeText(JSONObject().put("design", TemplateStore.designJson(design)).toString()) }
        val thumb = File(dir, "label.png")
        writeThumb(LabelRenderer.create(context), design, thumb)
        return Ref(now, now, file, thumb)
    }

    /** Скільки місця займають наклейки: макети, мініатюри й фото фону. */
    fun bytes(context: Context): Long =
        dir(context).listFiles().orEmpty().sumOf { it.length() } + backgrounds(context).distinct().sumOf { File(it).length() }

    /** Для копії чи пакета: макет (з фото фону) і мініатюра. */
    fun toJson(context: Context, ref: Ref): JSONObject {
        val o = JSONObject().put("id", ref.id).put("t", ref.time)
        ref.design()?.let { o.put("design", BackgroundFiles.embed(TemplateStore.designJson(it))) }
        if (ref.thumb.exists()) o.put("thumb", android.util.Base64.encodeToString(ref.thumb.readBytes(), android.util.Base64.NO_WRAP))
        return o
    }

    /** Вигляд макета без місця файлу фото — щоб порівняти, чи це та сама наклейка. */
    fun look(design: JSONObject): String? = runCatching {
        val d = TemplateStore.designFrom(JSONObject(design.toString()).apply { optJSONObject("bgi")?.remove("data") }) ?: return null
        TemplateStore.designJson(d).apply { optJSONObject("bgi")?.let { if (!it.optString("src").startsWith("asset:")) it.remove("src") } }.toString()
    }.getOrNull()

    /**
     * Додати з файлу; true — додано чи оновлено. Така сама вже є — ні. Своя копія ([gift] = false): той самий номер —
     * бере новішу. Від іншої людини: номер зайнятий іншою наклейкою — стає поруч новою.
     */
    fun add(context: Context, o: JSONObject, gift: Boolean): Boolean = runCatching {
        var id = o.optLong("id")
        val json = o.getJSONObject("design")
        val look = look(json) ?: return false
        if (id <= 0) return false
        val mine = refs(context)
        val same = mine.firstOrNull { it.id == id }
        val time = o.optLong("t", id)
        fun lookOf(r: Ref) = r.design()?.let { look(TemplateStore.designJson(it)) }
        if (gift) {
            if (mine.any { lookOf(it) == look }) return false
            if (same != null) id = generateSequence(System.currentTimeMillis()) { it + 1 }.first { n -> mine.none { it.id == n } }
        } else if (same != null && (same.time >= time || lookOf(same) == look)) {
            return false
        }
        val design = BackgroundFiles.unpack(context, json)
        File(dir(context), "$id.json").writeText(JSONObject().put("id", id).put("t", time).put("design", design).toString())
        o.optString("thumb").takeIf { it.isNotEmpty() }?.let { File(dir(context), "$id.png").writeBytes(android.util.Base64.decode(it, android.util.Base64.NO_WRAP)) }
        true
    }.getOrDefault(false)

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
