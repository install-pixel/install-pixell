package com.blacklaunch.qrcodes.data

import android.content.Context
import android.util.JsonReader
import android.util.JsonToken
import com.blacklaunch.qrcodes.label.BackgroundFiles
import com.blacklaunch.qrcodes.label.CollectionStore
import com.blacklaunch.qrcodes.label.Element
import com.blacklaunch.qrcodes.label.LabelDesign
import com.blacklaunch.qrcodes.label.PictureCard
import com.blacklaunch.qrcodes.label.SavedTemplate
import com.blacklaunch.qrcodes.label.TemplateStore
import com.blacklaunch.qrcodes.label.title
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.qr.EnterKey
import com.blacklaunch.qrcodes.qr.ScanForm
import com.blacklaunch.qrcodes.share.Paper
import com.blacklaunch.qrcodes.share.PaperCode
import com.blacklaunch.qrcodes.share.PaperPack
import com.blacklaunch.qrcodes.ui.EnterAfter
import com.blacklaunch.qrcodes.ui.EnterWay
import com.blacklaunch.qrcodes.ui.Limits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Що передаємо: іншому Glyph чи будь-кому картинкою й текстом. */
sealed interface Selection {
    /** [filled] — форма, відкрита на екрані: її код із тим, що введено зараз (картинка саме з ним). */
    data class Codes(val ids: List<Long>, val filled: String? = null) : Selection
    data class InFolder(val id: Long) : Selection
    /** Наклейки з «Моїх наклейок»; null — усі. */
    data class Labels(val ids: List<Long>?) : Selection
    /** Наклейка з екрана редагування, ще не збережена; [each] — той самий макет окремо для кожного коду серії. */
    data class Design(val design: LabelDesign, val each: List<LabelDesign> = emptyList()) : Selection
    data object Everything : Selection
    /** На свій новий телефон: те саме, що в резервній копії. */
    data class Move(val withPrivate: Boolean) : Selection
}

/** Що піде назовні. [hidden] — скільки приватного лишається тут. */
data class Plan(
    val codes: Int,
    val forms: Int,
    val labels: Int,
    val hidden: Int,
    val names: List<String>,
    /** Назва того, що передаємо: папка, єдиний код чи наклейка (null — різне). */
    val heading: String? = null,
    /** Скільки вийде картинок для месенджера (0 — картинкою не передаємо). */
    val pictures: Int = 0,
    /** Скільки кодів можна віддати окремими наклейками за одним макетом. */
    val each: Int = 0,
    val hasText: Boolean = false,
    /** Форма, у якій уже щось введено: картинка — з цим, в інший Glyph — сама форма. */
    val filled: Boolean = false,
) {
    val isEmpty: Boolean get() = codes + forms + labels == 0
}

/** Що лежить у файлі: [gift] — пакет від іншої людини (а не своя резервна копія). */
data class Contents(val gift: Boolean, val codes: Int, val forms: Int, val labels: Int, val names: List<String>)

/** Що додалось; [already] — уже були, не дублюємо. */
data class Added(val codes: Int, val forms: Int, val labels: Int, val already: Int) {
    val total: Int get() = codes + forms + labels
}

/** Готове для «QR для друку»: [data] — стиснений зміст, [heading] — спільна папка чи назва єдиного коду, [labels] — скільки наклейок лишається. */
class PaperContents(val data: ByteArray, val heading: String?, val codes: Int, val forms: Int, val labels: Int)

/** Охорона приватного: чи є воно у формі, на наклейці чи в шаблоні. [codes] — самі приватні коди. */
class PrivateGuard(codes: List<QrCode>) {
    private val contents = codes.filter { !it.isForm }.map { it.content }.filter { it.isNotBlank() }
    private val names = codes.mapNotNull { it.name?.trim()?.ifEmpty { null } }.toSet()
    private val none = codes.isEmpty()

    /** Короткий зміст (одна-дві літери) шукаємо лише цілим — інакше збігалося б усе. */
    fun inText(text: String): Boolean = !none && contents.any { it == text.trim() || (it.length >= MIN_PART && it in text) }

    fun inDesign(d: LabelDesign): Boolean = !none && d.elements.any { e ->
        when (e) {
            is Element.Qr -> inText(e.content) || e.title.trim() in names
            is Element.Text -> inText(e.text)
            else -> false
        }
    }

    fun inForm(f: ScanForm): Boolean = !none && f.fields.any { x ->
        inText(x.value) || inText(x.prefix) || inText(x.suffix) || x.options.any(::inText)
    }

    private companion object {
        const val MIN_PART = 4
    }
}

/**
 * Резервна копія (усе своє, .json) і пакет для іншого Glyph (вибране, .glyph — той самий JSON, стиснений). Пишеться й
 * читається потоком: наклейки з фото — по одній, тож велика база вміщається в пам'ять.
 *
 * Приватне в пакет не потрапляє ніколи — ні сам код, ні форма чи наклейка, у яких він є.
 */
class Exchange(private val context: Context, private val dao: QrDao) {

    private class Bag(
        val codes: List<QrCode>,
        val folders: List<Folder>,
        val forms: List<ScanForm>,
        val labels: List<CollectionStore.Ref>,
        val templates: List<SavedTemplate>,
        val hidden: Int,
    )

    private suspend fun gather(what: Selection?, withPrivate: Boolean): Bag {
        val all = dao.snapshot()
        val folders = dao.foldersSnapshot()
        val closed = folders.filter { it.isPrivate }.mapTo(HashSet()) { it.id }
        // Подвійна перевірка: позначка на самому коді або на його папці.
        val private = if (withPrivate) emptyList() else all.filter { it.isPrivate || (it.folderId != null && it.folderId in closed) }
        val privateIds = private.mapTo(HashSet()) { it.id }
        val secrets = PrivateGuard(private)

        // Своя копія (файлом чи на новий телефон): із шаблонами, вибраним і порожніми папками.
        val own = what == null || what is Selection.Move
        val asked = when (what) {
            null, Selection.Everything, is Selection.Move -> all
            is Selection.Codes -> what.ids.toHashSet().let { ids -> all.filter { it.id in ids } }
            is Selection.InFolder -> all.filter { it.folderId == what.id }
            is Selection.Labels, is Selection.Design -> emptyList()
        }
        val known = FormStore(context).load().associateBy { it.link }
        val open = asked.filter { it.id !in privateIds && !(it.isForm && known[it.content]?.let(secrets::inForm) == true) }
        val forms = open.filter { it.isForm }.mapNotNull { known[it.content] }

        val wantLabels = own || what == Selection.Everything || what is Selection.Labels || what is Selection.Design
        val ids = (what as? Selection.Labels)?.ids?.toHashSet()
        var hiddenLabels = 0
        val labels = if (!wantLabels) emptyList() else (if (what is Selection.Design) listOf(CollectionStore.loose(context, what.design)) else CollectionStore.refs(context)).filter { ids == null || it.id in ids }.filter { ref ->
            val d = ref.design()
            when {
                d == null -> false
                secrets.inDesign(d) -> { hiddenLabels++; false }
                else -> true
            }
        }
        val templates = if (!own) emptyList() else TemplateStore(context).load().filter { !secrets.inDesign(it.design) }
        val used = open.mapNotNullTo(HashSet()) { it.folderId }
        val kept = if (own) folders.filter { withPrivate || !it.isPrivate } else folders.filter { it.id in used }
        return Bag(open, kept, forms, labels, templates, asked.size - open.size + hiddenLabels)
    }

    suspend fun plan(what: Selection): Plan = withContext(Dispatchers.IO) {
        val b = gather(what, withPrivate = (what as? Selection.Move)?.withPrivate == true)
        val designs = b.labels.mapNotNull { it.design() }
        val names = (b.codes.sortedByDescending { it.sortOrder }.map { it.title } + designs.mapNotNull { it.title }).filter { it.isNotBlank() }
        val folder = (what as? Selection.InFolder)?.let { w -> b.folders.firstOrNull { it.id == w.id }?.name }
        val whole = what == Selection.Everything || what is Selection.Move
        val text = if (whole) 0 else plainText(b.codes, designs).length
        Plan(
            b.codes.count { !it.isForm }, b.codes.count { it.isForm }, b.labels.size, b.hidden, names.take(NAMES),
            heading = folder ?: names.singleOrNull()?.takeIf { b.codes.size + b.labels.size == 1 },
            pictures = if (whole) 0 else b.codes.size + b.labels.size,
            each = if (b.labels.isEmpty()) 0 else (what as? Selection.Design)?.each?.size ?: 0,
            hasText = text in 1..MAX_TEXT,
            filled = (what as? Selection.Codes)?.filled != null,
        )
    }

    /** Картинки для будь-кого: код — із назвою під ним, форма — її спільний QR, наклейка — як надрукується. [each] — серія окремими наклейками. */
    suspend fun pictures(what: Selection, each: Boolean = false): List<LabelDesign> = withContext(Dispatchers.IO) {
        val b = gather(what, withPrivate = false)
        if (each && b.labels.isNotEmpty() && what is Selection.Design) return@withContext what.each
        val forms = b.forms.associateBy { it.link }
        b.codes.sortedByDescending { it.sortOrder }.mapNotNull { c ->
            if (!c.isForm) return@mapNotNull PictureCard.of(c.content, c.title, c.format)
            val f = forms[c.content] ?: return@mapNotNull null
            val now = (what as? Selection.Codes)?.filled ?: f.content(f.startValues(), f.startEnabled(), java.util.Date(), EnterWay.text)
            PictureCard.of(now, f.name, CodeKind.QR.storage)
        } + b.labels.mapNotNull { it.design() }
    }

    /** Те, що закодовано, — текстом. Форм тут немає: у них самі клавіші для сканера. */
    suspend fun text(what: Selection): String = withContext(Dispatchers.IO) {
        val b = gather(what, withPrivate = false)
        plainText(b.codes, b.labels.mapNotNull { it.design() })
    }

    /** Один код — лише зміст; кілька — із назвами, щоб було зрозуміло, де що. */
    private fun plainText(codes: List<QrCode>, designs: List<LabelDesign>): String {
        val all = codes.filter { !it.isForm }.sortedByDescending { it.sortOrder }.map { it.name?.trim().orEmpty() to it.content } +
            designs.flatMap { d -> d.elements.filterIsInstance<Element.Qr>().map { (if (it.title == displayTitle(null, it.content)) "" else it.title.trim()) to it.content } }.distinct()
        return all.singleOrNull()?.second ?: all.joinToString("\n") { (name, text) -> if (name.isEmpty()) text else "$name: $text" }
    }

    /** Своя резервна копія: коди, папки, форми, шаблони, «Мої наклейки», спосіб Enter. Результат — скільки кодів. */
    suspend fun backup(out: OutputStream, withPrivate: Boolean): Int = withContext(Dispatchers.IO) {
        val b = gather(null, withPrivate)
        out.use { write(it, b, gift = false) }
        b.codes.size
    }

    /** Пакет іншій людині: без вибраного, способу Enter, шаблонів і запам'ятованих значень форм. [Selection.Move] — уся своя копія. */
    suspend fun pack(what: Selection, out: OutputStream) = withContext(Dispatchers.IO) {
        val move = what as? Selection.Move
        val b = gather(what, withPrivate = move?.withPrivate == true)
        GZIPOutputStream(out).use { write(it, b, gift = move == null) }
    }

    /** Для «QR для друку»: коди й форми без приватного, наклейок, вибраного й запам'ятованого у формах. */
    suspend fun paper(what: Selection): PaperContents = withContext(Dispatchers.IO) {
        val b = gather(what, withPrivate = false)
        val folders = b.folders.associate { it.id to it.name }
        val codes = b.codes.sortedByDescending { it.sortOrder }.map { c ->
            PaperCode(c.folderId?.let { folders[it] }, c.name?.trim()?.ifEmpty { null }, c.content, c.format, EnterAfter.isOn(c.id))
        }
        val name = codes.map { it.folder }.distinct().singleOrNull() ?: codes.singleOrNull()?.name
        PaperContents(
            Paper.pack(PaperPack(codes, b.forms.map { ScanForm.slim(clean(it).toJson()).toString() })),
            name, b.codes.count { !it.isForm }, b.codes.count { it.isForm }, b.labels.size,
        )
    }

    /** Зібране з паперу — файлом того ж пакета, що й «Файлом Glyph»: далі звичайні [peek] та [import]. null — пошкоджено. */
    suspend fun fromPaper(data: ByteArray): File? = withContext(Dispatchers.IO) {
        runCatching {
            val p = Paper.unpack(data) ?: return@runCatching null
            val now = now()
            val json = JSONObject().put("app", "QRaft").put("version", 2).put("kind", GIFT)
                .put("folders", JSONArray(p.codes.mapNotNull { it.folder }.distinct().map { JSONObject().put("name", it) }))
                .put("forms", JSONArray(p.forms.map { JSONObject(it) }))
                .put(
                    "codes",
                    JSONArray(
                        p.codes.mapIndexed { i, c ->
                            JSONObject().put("folder", c.folder ?: JSONObject.NULL).put("content", c.content).put("name", c.name ?: JSONObject.NULL)
                                .put("format", c.format).put("createdAt", now).put("sortOrder", now - i).put("enter", c.enter)
                        },
                    ),
                )
            tempFile(context, "paper").apply { writeText(json.toString()) }
        }.getOrNull()
    }

    /** Форма для іншої людини: без запам'ятованих значень. */
    private fun clean(f: ScanForm) = f.copy(lastValues = emptyList(), lastEnabled = emptyList(), cover = false)

    private fun write(out: OutputStream, b: Bag, gift: Boolean) {
        val folderNames = b.folders.associate { it.id to it.name }
        val w = out.bufferedWriter(Charsets.UTF_8)
        fun <T> list(name: String, items: List<T>, one: (T) -> JSONObject) {
            w.write(",\n\"$name\":[")
            items.forEachIndexed { i, x ->
                if (i > 0) w.write(",")
                w.write("\n")
                w.write(one(x).toString())
            }
            w.write("]")
        }
        w.write("{\"app\":\"QRaft\",\"version\":2,\"kind\":\"${if (gift) GIFT else "backup"}\"")
        if (!gift) w.write(",\"enterMode\":${EnterWay.mode}")
        list("folders", b.folders) { f ->
            JSONObject().put("name", f.name).put("sortOrder", f.sortOrder).apply { if (f.isPrivate) put("private", true) }
        }
        list("forms", b.forms) { f -> (if (gift) clean(f) else f).toJson() }
        list("codes", b.codes) { c ->
            JSONObject()
                .put("folder", c.folderId?.let { folderNames[it] } ?: JSONObject.NULL)
                .put("content", c.content)
                .put("name", c.name ?: JSONObject.NULL)
                .put("format", c.format)
                .put("createdAt", c.createdAt)
                .put("sortOrder", c.sortOrder)
                .put("enter", EnterAfter.isOn(c.id))
                .apply {
                    if (!gift) put("favoriteAt", c.favoriteAt ?: JSONObject.NULL)
                    if (c.isPrivate) put("private", true)
                }
        }
        // Разом із фото фону (base64) — інакше на іншому телефоні шаблон відкрився б без картинки.
        if (!gift) list("templates", b.templates) { t -> JSONObject().put("name", t.name).put("design", BackgroundFiles.embed(TemplateStore.designJson(t.design))) }
        list("labels", b.labels) { CollectionStore.toJson(context, it) }
        w.write("\n}\n")
        w.flush()
    }

    /** Чужий потік (вибраний файл, «Поділитися») — у тимчасовий файл; null — не вийшло чи завеликий. */
    suspend fun receive(input: InputStream): File? = withContext(Dispatchers.IO) {
        runCatching {
            val file = tempFile(context, "in")
            var total = 0L
            input.use { from ->
                file.outputStream().use { to ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = from.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) return@runCatching null
                        to.write(buffer, 0, n)
                    }
                }
            }
            file
        }.getOrNull()
    }

    suspend fun peek(file: File): Contents? = withContext(Dispatchers.IO) { look(file) }

    private fun look(file: File): Contents? = runCatching {
        var gift = false
        var codes = 0
        var forms = 0
        var labels = 0
        var seen = false
        val names = ArrayList<String>()
        read(file) { name, r ->
            when (name) {
                "kind" -> gift = r.nextString() == GIFT
                "codes" -> {
                    seen = true
                    r.items { o ->
                        if (tooLong(o)) return@items
                        if (ScanForm.idFromLink(o.optString("content")) != null) forms++ else codes++
                        val title = if (o.isNull("name")) "" else o.optString("name")
                        if (names.size < NAMES) names += if (o.optBoolean("private") && title.isBlank()) HIDDEN_TITLE else displayTitle(title, o.optString("content")).take(Limits.NAME)
                    }
                }
                "labels" -> { r.beginArray(); while (r.hasNext()) { r.skipValue(); labels++ }; r.endArray() }
                else -> r.skipValue()
            }
        }
        if (seen) Contents(gift, codes, forms, labels, names) else null
    }.getOrNull()

    /**
     * Додати з файлу. Наявне не видаляється й не дублюється (той самий зміст і вид; код без назви бере її з файлу).
     * Своя копія лягає в папки за назвами; пакет від іншої людини — в окремі нові папки, а коди без папки — у
     * [looseFolder], щоб не змішатися з власними. null — файл не наш чи пошкоджений (тоді нічого не змінено).
     */
    suspend fun import(file: File, looseFolder: String): Added? = withContext(Dispatchers.IO) {
        // Скінчилось місце чи запис зіпсований посередині — кажемо «не вийшло», а не закриваємось.
        runCatching { importAll(file, looseFolder) }.getOrElse { if (it is kotlinx.coroutines.CancellationException) throw it else null }
    }

    /** Код, якого не покаже жоден QR (файл зіпсований чи підроблений): такий лише підвісив би програму. */
    private fun tooLong(o: JSONObject): Boolean = o.optString("content").length > Limits.CONTENT

    private suspend fun importAll(file: File, looseFolder: String): Added? {
        val about = look(file) ?: return null
        val gift = about.gift
        val codes = ArrayList<JSONObject>()
        val forms = ArrayList<JSONObject>()
        val folders = ArrayList<JSONObject>()
        var labels = 0
        var already = 0
        read(file) { name, r ->
            when (name) {
                "codes" -> r.items { if (!tooLong(it)) codes += it }
                "forms" -> r.items { if (it.toString().length <= Limits.FORM) forms += it }
                "folders" -> r.items { folders += it }
                "templates" -> if (gift) r.skipValue() else r.items(::addTemplate)
                "labels" -> r.items { if (CollectionStore.add(context, it, gift)) labels++ else already++ }
                // Спосіб Enter — лише зі своєї копії й лише якщо тут його ще не вибирали.
                "enterMode" -> {
                    val mode = r.nextInt()
                    if (!gift && !EnterWay.chosen(context)) EnterWay.choose(context, mode)
                }
                else -> r.skipValue()
            }
        }

        val links = addForms(forms, gift)
        val before = dao.foldersSnapshot()
        val known = before.associate { it.name to it.id }.toMutableMap()
        val taken = before.mapTo(HashSet()) { it.name.trim() }
        val made = HashMap<String, Long>()
        val about1 = folders.associateBy { it.optString("name") }

        suspend fun folderFor(name: String?): Long? {
            if (gift) {
                val from = name?.trim()?.take(Limits.NAME)?.ifEmpty { null } ?: looseFolder
                return made.getOrPut(from) {
                    val free = if (from !in taken) from else generateSequence(2) { it + 1 }.map { "$from $it" }.first { it !in taken }
                    taken += free
                    dao.insertFolder(Folder(name = free))
                }
            }
            if (name.isNullOrBlank()) return null
            return known.getOrPut(name) {
                val o = about1[name]
                dao.insertFolder(Folder(name = name, sortOrder = o?.optLong("sortOrder", now()) ?: now(), isPrivate = o?.optBoolean("private") == true))
            }
        }
        // У своїй копії — і порожні папки.
        if (!gift) folders.forEach { folderFor(it.optString("name")) }

        var added = 0
        var addedForms = 0
        val withEnter = ArrayList<Long>()
        codes.forEach { o ->
            val raw = o.optString("content")
            if (raw.isEmpty()) return@forEach
            val isForm = o.optString("format") == ScanForm.LINK_FORMAT || ScanForm.idFromLink(raw) != null
            val content = if (isForm) links[raw] ?: raw else raw
            val name = if (o.isNull("name")) null else o.optString("name").take(Limits.NAME).ifEmpty { null }
            val kind = CodeKind.of(o.optString("format"))
            val private = !gift && o.optBoolean("private")
            val existing = if (isForm) dao.formEntry(content) else dao.same(content, kind)
            if (existing != null) {
                already++
                val next = existing.copy(name = existing.name ?: name, isPrivate = existing.isPrivate || private)
                if (next != existing) dao.update(next)
                return@forEach
            }
            val created = o.optLong("createdAt", now())
            val id = dao.insert(
                QrCode(
                    content = content,
                    name = name,
                    format = if (isForm) ScanForm.LINK_FORMAT else kind.storage,
                    favoriteAt = if (gift || o.isNull("favoriteAt")) null else o.optLong("favoriteAt"),
                    createdAt = created,
                    folderId = folderFor(if (o.isNull("folder")) null else o.optString("folder")),
                    // Порядок у списку — як був (старі файли без нього — за датою).
                    sortOrder = o.optLong("sortOrder", created),
                    isPrivate = private,
                ),
            )
            if (id <= 0) return@forEach
            if (isForm) addedForms++ else added++
            if (o.optBoolean("enter")) withEnter += id
        }
        dao.seal()
        EnterAfter.addAll(context, withEnter)
        return Added(added, addedForms, labels, already)
    }

    /** Форми з файлу. Та сама форма вже є — не чіпаємо; чужа з тим самим номером, але інша, — новою. Повертає заміни посилань. */
    private fun addForms(list: List<JSONObject>, gift: Boolean): Map<String, String> {
        val store = FormStore(context)
        val links = HashMap<String, String>()
        list.forEach { o ->
            val f = ScanForm.fromJson(o) ?: return@forEach
            val have = store.load()
            val same = have.firstOrNull { it.id == f.id }
            when {
                same == null -> store.save(f)
                !gift || plain(same) == plain(f) -> Unit
                else -> {
                    val twin = have.firstOrNull { plain(it) == plain(f) }
                    val copy = twin ?: f.copy(id = java.util.UUID.randomUUID().toString()).also { store.save(it) }
                    links[f.link] = copy.link
                }
            }
        }
        return links
    }

    /** Форма без номера й запам'ятованого — щоб порівняти, чи це та сама. */
    private fun plain(f: ScanForm): String = clean(f).copy(id = "").toJson().toString()

    /** Шаблон із копії: такий самий — пропускаємо; та сама назва, але інший макет — поруч, з номером. Свої не витісняємо. */
    private fun addTemplate(o: JSONObject) {
        val name = o.optString("name")
        val store = TemplateStore(context)
        val have = store.load()
        if (name.isEmpty() || have.size >= TemplateStore.MAX) return
        val json = o.optJSONObject("design") ?: return
        val look = CollectionStore.look(json) ?: return
        if (have.any { (it.name == name || it.name.startsWith("$name ")) && CollectionStore.look(TemplateStore.designJson(it.design)) == look }) return
        val design = TemplateStore.designFrom(BackgroundFiles.unpack(context, json)) ?: return
        val names = have.mapTo(HashSet()) { it.name }
        store.save(if (name !in names) name else generateSequence(2) { it + 1 }.map { "$name $it" }.first { it !in names }, design)
    }

    private fun now() = System.currentTimeMillis()

    private inline fun read(file: File, field: (String, JsonReader) -> Unit) {
        val input = BufferedInputStream(file.inputStream())
        input.use {
            input.mark(2)
            val zipped = input.read() == 0x1f && input.read() == 0x8b
            input.reset()
            val r = JsonReader((if (zipped) GZIPInputStream(input) else input).reader(Charsets.UTF_8).buffered())
            r.beginObject()
            while (r.hasNext()) field(r.nextName(), r)
            r.endObject()
        }
    }

    companion object {
        private const val GIFT = "gift"
        private const val NAMES = 6

        /** Довший текст система не передає іншій програмі. */
        private const val MAX_TEXT = 100_000
        const val MAX_BYTES = 300L * 1024 * 1024

        /** Тимчасовий файл обміну; попередній з тією ж назвою зникає. */
        fun tempFile(context: Context, name: String): File =
            File(File(context.cacheDir, "exchange").apply { mkdirs() }, name).apply { delete() }

        private inline fun JsonReader.items(one: (JSONObject) -> Unit) {
            beginArray()
            while (hasNext()) (value() as? JSONObject)?.let(one)
            endArray()
        }

        private fun JsonReader.value(): Any = when (peek()) {
            JsonToken.BEGIN_OBJECT -> JSONObject().also { o ->
                beginObject()
                while (hasNext()) o.put(nextName(), value())
                endObject()
            }
            JsonToken.BEGIN_ARRAY -> JSONArray().also { a ->
                beginArray()
                while (hasNext()) a.put(value())
                endArray()
            }
            JsonToken.BOOLEAN -> nextBoolean()
            JsonToken.NULL -> { nextNull(); JSONObject.NULL }
            JsonToken.NUMBER -> nextString().let { it.toLongOrNull() ?: it.toDouble() }
            else -> nextString()
        }
    }
}
