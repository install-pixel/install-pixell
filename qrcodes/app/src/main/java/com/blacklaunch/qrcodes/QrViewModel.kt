package com.blacklaunch.qrcodes

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.qr.CodeFormat
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Що сталося після «Зберегти». */
enum class SaveResult { Saved, AlreadySaved }

class QrViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = QrDatabase.get(app).codes()

    val all: StateFlow<List<QrCode>?> = dao.all().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val favorites: StateFlow<List<QrCode>?> = dao.favorites().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /** null — ще не прочитано (тоді список чекає, а не показує коди з папок у загальному списку). */
    val folders: StateFlow<List<com.blacklaunch.qrcodes.data.Folder>?> = dao.folders().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        // Ремонт після старого імпорту (до 1.41.2): форми ставали звичайними QR-кодами з посиланням на форму.
        // Запис із посиланням на форму — завжди форма.
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            dao.snapshot().filter { !it.isForm && com.blacklaunch.qrcodes.qr.ScanForm.idFromLink(it.content) != null }
                .forEach { dao.update(it.copy(format = com.blacklaunch.qrcodes.qr.ScanForm.LINK_FORMAT)) }
        }
    }

    /** Новий порядок у списку (ключі «f<id>» / «c<id>» зверху вниз). */
    fun reorder(keys: List<String>) = viewModelScope.launch { dao.reorder(keys) }

    /** Нова папка з кодами [ids] — на місці верхнього з них. */
    fun createFolder(name: String, ids: List<Long>, order: Long, onDone: (Long) -> Unit = {}) = viewModelScope.launch {
        onDone(dao.createFolder(name.trim().ifEmpty { "…" }, ids, order))
    }

    /** Код — у папку ([folderId] null — вийняти в загальний список, нагору). */
    fun moveToFolder(code: QrCode, folderId: Long?) = viewModelScope.launch {
        dao.update(code.copy(folderId = folderId, sortOrder = System.currentTimeMillis()))
    }

    fun renameFolder(id: Long, name: String) = viewModelScope.launch { dao.renameFolder(id, name.trim().ifEmpty { "…" }) }

    /** Розпустити папку — коди лишаються в загальному списку. */
    fun ungroup(id: Long) = viewModelScope.launch { dao.ungroup(id) }
    fun deleteFolder(id: Long) = viewModelScope.launch { dao.deleteFolderWithCodes(id) }

    /** «Повернути» розпущену чи видалену папку з її кодами. */
    fun restoreFolder(folder: com.blacklaunch.qrcodes.data.Folder, codes: List<QrCode>) = viewModelScope.launch { dao.restoreFolder(folder, codes) }

    /** «Повернути» коди туди, де були (папка й місце). */
    fun putBack(codes: List<QrCode>) = viewModelScope.launch {
        codes.forEach { was -> dao.byId(was.id)?.let { dao.update(it.copy(folderId = was.folderId, sortOrder = was.sortOrder)) } }
    }

    /**
     * Зберігає код. Такий самий уже є (той самий зміст і вид) — не дублюємо, а піднімаємо його нагору списку (якщо
     * дали — з новою назвою). QR і штрихкод одного номера — різні коди, живуть поруч. [name] — запропонована назва (з форми Wi‑Fi / контакту / сайту).
     */
    fun save(content: String, kind: com.blacklaunch.qrcodes.qr.CodeKind, name: String?, folderId: Long? = null, onDone: (SaveResult) -> Unit) {
        if (content.isEmpty()) return
        val text = kind.normalize(content)
        viewModelScope.launch {
            val existing = dao.same(text, kind)
            if (existing != null) {
                val now = System.currentTimeMillis()
                dao.update(existing.copy(createdAt = now, sortOrder = now, format = kind.storage, name = name ?: existing.name))
                onDone(SaveResult.AlreadySaved)
            } else {
                dao.insert(QrCode(content = text, name = name ?: com.blacklaunch.qrcodes.qr.Payloads.nameFor(text), format = kind.storage, folderId = folderId, sortOrder = newOrder(folderId)))
                onDone(SaveResult.Saved)
            }
        }
    }

    /** Форма для сканера — рядком у списку збережених (нова — у папку [folderId]; є — лише нова назва). */
    fun linkForm(form: com.blacklaunch.qrcodes.qr.ScanForm, folderId: Long?) = viewModelScope.launch {
        val existing = dao.formEntry(form.link)
        if (existing != null) {
            if (existing.name != form.name) dao.update(existing.copy(name = form.name))
        } else {
            dao.insert(QrCode(content = form.link, name = form.name, format = com.blacklaunch.qrcodes.qr.ScanForm.LINK_FORMAT, folderId = folderId, sortOrder = newOrder(folderId)))
        }
    }

    /** Місце нового коду: у папці — в самому кінці (знизу), у загальному списку — нагорі. */
    private suspend fun newOrder(folderId: Long?): Long {
        val now = System.currentTimeMillis()
        if (folderId == null) return now
        return dao.minOrderIn(folderId)?.minus(1) ?: now
    }

    fun unlinkForm(id: String) = viewModelScope.launch {
        dao.formEntry(com.blacklaunch.qrcodes.qr.ScanForm.LINK_PREFIX + id)?.let { dao.delete(it.id) }
    }

    fun toggleFavorite(code: QrCode) = viewModelScope.launch {
        dao.update(code.copy(favoriteAt = if (code.isFavorite) null else System.currentTimeMillis()))
    }

    /** Вибрані в новому порядку (після перетягування на головному). */
    fun reorderFavorites(ids: List<Long>) = viewModelScope.launch { dao.reorderFavorites(ids) }

    /** Прибрати з вибраного (сам код лишається серед збережених). */
    fun unfavorite(code: QrCode) = viewModelScope.launch { dao.setFavoriteAt(code.id, null) }

    /** «Повернути» — на те саме місце серед вибраних. */
    fun refavorite(code: QrCode) = viewModelScope.launch { dao.setFavoriteAt(code.id, code.favoriteAt ?: System.currentTimeMillis()) }

    /** Своя назва; порожня — знову підписується змістом. */
    fun rename(code: QrCode, name: String) = viewModelScope.launch {
        dao.update(code.copy(name = name.trim().ifEmpty { null }))
    }

    /**
     * Виправити зміст коду (назва, папка, вибране лишаються). [onResult]: true — змінено; false — такий код уже є
     * серед збережених.
     */
    fun editContent(code: QrCode, content: String, onResult: (Boolean) -> Unit) = viewModelScope.launch {
        val kind = com.blacklaunch.qrcodes.qr.CodeKind.of(code.format)
        val text = kind.normalize(content.trim())
        if (text.isEmpty() || text == code.content) {
            onResult(true)
            return@launch
        }
        val other = dao.same(text, kind)
        if (other != null && other.id != code.id) {
            onResult(false)
        } else {
            dao.update(code.copy(content = text))
            onResult(true)
        }
    }

    /**
     * Багато кодів одразу (серія чи список) — усі в одну нову папку [folderName]. Ті, що вже є, не дублюються, а теж
     * переходять у цю папку. [onDone] — коди в тому самому порядку і скільки з них справді нових.
     */
    fun createBatch(
        contents: List<String>,
        kind: com.blacklaunch.qrcodes.qr.CodeKind,
        folderName: String,
        /** Свій вид для кожного (коди з фото бувають різні: QR, штрихкод); null — усі [kind]. */
        kinds: List<com.blacklaunch.qrcodes.qr.CodeKind>? = null,
        onDone: (codes: List<QrCode>, created: Int) -> Unit,
    ) = viewModelScope.launch {
        val base = System.currentTimeMillis()
        var created = 0
        val ids = contents.mapIndexed { i, raw ->
            val own = kinds?.getOrNull(i) ?: kind
            val text = own.normalize(raw)
            val existing = dao.same(text, own)
            // Порядок у папці — як у серії (перший — нагорі).
            val order = base - i
            if (existing != null) {
                dao.update(existing.copy(sortOrder = order))
                existing.id
            } else {
                created++
                dao.insert(QrCode(content = text, name = com.blacklaunch.qrcodes.qr.Payloads.nameFor(text), format = own.storage, createdAt = base, sortOrder = order))
            }
        }.distinct()
        dao.createFolder(folderName.trim().ifEmpty { "…" }, ids, base + 1)
        onDone(ids.mapNotNull { dao.byId(it) }, created)
    }

    fun delete(code: QrCode) = viewModelScope.launch { dao.delete(code.id) }

    /**
     * Експорт: усе одним JSON-файлом (коди з «Enter після коду», папки — і порожні, шаблони, форми, «Мої наклейки»,
     * спосіб Enter) — резервна копія чи перенесення на інший телефон. Пишемо в [out] (файл, який вибрав користувач). Результат — скільки кодів.
     */
    suspend fun exportTo(out: java.io.OutputStream): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val codes = dao.snapshot()
        val allFolders = dao.foldersSnapshot()
        val folderNames = allFolders.associate { it.id to it.name }
        val arr = org.json.JSONArray()
        codes.forEach { c ->
            arr.put(
                org.json.JSONObject()
                    .put("folder", c.folderId?.let { folderNames[it] } ?: org.json.JSONObject.NULL)
                    .put("content", c.content)
                    .put("name", c.name ?: org.json.JSONObject.NULL)
                    .put("format", c.format)
                    .put("favoriteAt", c.favoriteAt ?: org.json.JSONObject.NULL)
                    .put("createdAt", c.createdAt)
                    .put("sortOrder", c.sortOrder)
                    .put("enter", com.blacklaunch.qrcodes.ui.EnterAfter.isOn(c.id)),
            )
        }
        // Свої шаблони наклейок — теж у файл, щоб переїхали на новий телефон разом із кодами.
        val templates = org.json.JSONArray()
        com.blacklaunch.qrcodes.label.TemplateStore(getApplication()).load().forEach { t ->
            // Разом із фото фону (base64) — інакше на новому телефоні шаблон відкрився б без картинки.
            templates.put(org.json.JSONObject().put("name", t.name).put("design", com.blacklaunch.qrcodes.label.BackgroundFiles.embed(com.blacklaunch.qrcodes.label.TemplateStore.designJson(t.design))))
        }
        // Форми для сканера — теж у файл.
        val forms = org.json.JSONArray().apply { com.blacklaunch.qrcodes.data.FormStore(getApplication()).load().forEach { put(it.toJson()) } }
        val root = org.json.JSONObject().put("app", "QRaft").put("version", 1).put("codes", arr).put("templates", templates).put("forms", forms)
            .put("folders", org.json.JSONArray().apply { allFolders.forEach { put(org.json.JSONObject().put("name", it.name).put("sortOrder", it.sortOrder)) } })
            .put("labels", com.blacklaunch.qrcodes.label.CollectionStore.exportJson(getApplication()))
            .put("enterMode", com.blacklaunch.qrcodes.ui.EnterWay.mode)
        out.bufferedWriter(Charsets.UTF_8).use { it.write(root.toString(2)) }
        codes.size
    }

    /**
     * Імпорт із файлу експорту: нові коди додаються; ті, що вже є (той самий зміст), не дублюються — лише отримують
     * назву, якщо своєї не було. Результат — скільки додано; -1 — файл не наш чи пошкоджений.
     */
    suspend fun importFrom(input: java.io.InputStream): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val text = runCatching { input.bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrNull() ?: return@withContext -1
        val root = runCatching { org.json.JSONObject(text) }.getOrNull() ?: return@withContext -1
        val arr = root.optJSONArray("codes") ?: return@withContext -1
        // Шаблони з файлу: додаємо ті, яких ще немає (за назвою).
        root.optJSONArray("templates")?.let { list ->
            val store = com.blacklaunch.qrcodes.label.TemplateStore(getApplication())
            val have = store.load().map { it.name }.toSet()
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val name = o.optString("name")
                val design = o.optJSONObject("design")?.let { com.blacklaunch.qrcodes.label.TemplateStore.designFrom(com.blacklaunch.qrcodes.label.BackgroundFiles.unpack(getApplication(), it)) } ?: continue
                if (name.isNotEmpty() && name !in have) store.save(name, design)
            }
        }
        // Форми для сканера: додаємо ті, яких ще немає (за id).
        root.optJSONArray("forms")?.let { list ->
            val store = com.blacklaunch.qrcodes.data.FormStore(getApplication())
            val have = store.load().map { it.id }.toSet()
            for (i in 0 until list.length()) {
                val f = list.optJSONObject(i)?.let(com.blacklaunch.qrcodes.qr.ScanForm::fromJson) ?: continue
                if (f.id !in have) store.save(f)
            }
        }
        // «Мої наклейки» — ті, яких ще немає.
        root.optJSONArray("labels")?.let { com.blacklaunch.qrcodes.label.CollectionStore.importJson(getApplication(), it) }
        // Спосіб Enter — лише якщо тут його ще не вибирали.
        if (root.has("enterMode") && !com.blacklaunch.qrcodes.ui.EnterWay.chosen(getApplication())) {
            com.blacklaunch.qrcodes.ui.EnterWay.choose(getApplication(), root.optInt("enterMode", com.blacklaunch.qrcodes.qr.EnterKey.CR))
        }
        var added = 0
        val withEnter = ArrayList<Long>()
        // Папки — за назвою: є така — туди, немає — створюємо.
        val folderIds = dao.foldersSnapshot().associate { it.name to it.id }.toMutableMap()
        suspend fun folderFor(name: String?): Long? {
            if (name.isNullOrBlank()) return null
            return folderIds[name] ?: dao.insertFolder(com.blacklaunch.qrcodes.data.Folder(name = name)).also { folderIds[name] = it }
        }
        // Місце кожної папки (і порожні папки) — у новіших файлах.
        root.optJSONArray("folders")?.let { list ->
            for (i in 0 until list.length()) {
                val o = list.optJSONObject(i) ?: continue
                val name = o.optString("name")
                if (name.isBlank() || name in folderIds) continue
                folderIds[name] = dao.insertFolder(com.blacklaunch.qrcodes.data.Folder(name = name, sortOrder = o.optLong("sortOrder", System.currentTimeMillis())))
            }
        }
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val content = o.optString("content")
            if (content.isEmpty()) continue
            val folderName = if (o.isNull("folder")) null else o.optString("folder")
            val name = if (o.isNull("name")) null else o.optString("name").ifEmpty { null }
            val isForm = o.optString("format") == com.blacklaunch.qrcodes.qr.ScanForm.LINK_FORMAT || com.blacklaunch.qrcodes.qr.ScanForm.idFromLink(content) != null
            val kind = com.blacklaunch.qrcodes.qr.CodeKind.of(o.optString("format"))
            val existing = if (isForm) dao.formEntry(content) else dao.same(content, kind)
            if (existing != null) {
                if (existing.name == null && name != null) dao.update(existing.copy(name = name))
            } else {
                val id = dao.insert(
                    QrCode(
                        content = content,
                        name = name,
                        // Форма лишається формою (раніше її формат «перекладався» на вид коду — і вона ставала QR).
                        format = if (isForm) com.blacklaunch.qrcodes.qr.ScanForm.LINK_FORMAT else kind.storage,
                        favoriteAt = if (o.isNull("favoriteAt")) null else o.optLong("favoriteAt"),
                        createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        folderId = folderFor(folderName),
                        // Порядок у списку й у вибраному — як був (старі файли без нього — за датою).
                        sortOrder = o.optLong("sortOrder", o.optLong("createdAt", System.currentTimeMillis())),
                    ),
                )
                if (id > 0 && o.optBoolean("enter")) withEnter += id
                added++
            }
        }
        com.blacklaunch.qrcodes.ui.EnterAfter.addAll(getApplication(), withEnter)
        added
    }

    /** «Повернути» після видалення — той самий запис (з назвою, вибраним і датою). */
    fun restore(code: QrCode) = viewModelScope.launch { dao.insert(code) }
}
