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
        dao.updateSealed(fresh(code).copy(folderId = folderId, sortOrder = System.currentTimeMillis()))
    }

    fun renameFolder(id: Long, name: String) = viewModelScope.launch { dao.renameFolder(id, name.trim().ifEmpty { "…" }) }

    /** Розпустити папку — коди лишаються в загальному списку. */
    fun ungroup(id: Long) = viewModelScope.launch { dao.ungroup(id) }
    fun deleteFolder(id: Long) = viewModelScope.launch { dao.deleteFolderWithCodes(id) }

    /** «Повернути» розпущену чи видалену папку з її кодами. */
    fun restoreFolder(folder: com.blacklaunch.qrcodes.data.Folder, codes: List<QrCode>) = viewModelScope.launch { dao.restoreFolder(folder, codes) }

    /** «Повернути» коди туди, де були (папка й місце). */
    fun putBack(codes: List<QrCode>) = viewModelScope.launch {
        codes.forEach { was -> dao.byId(was.id)?.let { dao.update(it.copy(folderId = was.folderId, sortOrder = was.sortOrder, isPrivate = was.isPrivate)) } }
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
                dao.insertSealed(QrCode(content = text, name = name ?: com.blacklaunch.qrcodes.qr.Payloads.nameFor(text), format = kind.storage, folderId = folderId, sortOrder = newOrder(folderId)))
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
            dao.insertSealed(QrCode(content = form.link, name = form.name, format = com.blacklaunch.qrcodes.qr.ScanForm.LINK_FORMAT, folderId = folderId, sortOrder = newOrder(folderId)))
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

    /** Запис, як він є зараз: меню могло відкритись до того, як код позначили приватним чи перенесли. */
    private suspend fun fresh(code: QrCode): QrCode = dao.byId(code.id) ?: code

    fun toggleFavorite(code: QrCode) = viewModelScope.launch {
        dao.update(fresh(code).copy(favoriteAt = if (code.isFavorite) null else System.currentTimeMillis()))
    }

    /** Вибрані в новому порядку (після перетягування на головному). */
    fun reorderFavorites(ids: List<Long>) = viewModelScope.launch { dao.reorderFavorites(ids) }

    /** Прибрати з вибраного (сам код лишається серед збережених). */
    fun unfavorite(code: QrCode) = viewModelScope.launch { dao.setFavoriteAt(code.id, null) }

    /** «Повернути» — на те саме місце серед вибраних. */
    fun refavorite(code: QrCode) = viewModelScope.launch { dao.setFavoriteAt(code.id, code.favoriteAt ?: System.currentTimeMillis()) }

    /** Своя назва; порожня — знову підписується змістом. */
    fun rename(code: QrCode, name: String) = viewModelScope.launch {
        dao.update(fresh(code).copy(name = name.trim().ifEmpty { null }))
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
            dao.update(fresh(code).copy(content = text))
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
                dao.insertSealed(QrCode(content = text, name = com.blacklaunch.qrcodes.qr.Payloads.nameFor(text), format = own.storage, createdAt = base, sortOrder = order))
            }
        }.distinct()
        dao.createFolder(folderName.trim().ifEmpty { "…" }, ids, base + 1)
        onDone(ids.mapNotNull { dao.byId(it) }, created)
    }

    fun delete(code: QrCode) = viewModelScope.launch { dao.delete(code.id) }

    private val exchange get() = com.blacklaunch.qrcodes.data.Exchange(getApplication(), dao)

    /** Позначка «Приватний» на коди чи на папку (з усім вмістом). */
    fun setPrivate(ids: List<Long>, on: Boolean) = viewModelScope.launch { dao.setPrivate(ids, on) }
    fun setFolderPrivate(id: Long, on: Boolean) = viewModelScope.launch { dao.setFolderPrivate(id, on) }

    /** Резервна копія в [out]; приватні — лише коли [withPrivate]. Результат — скільки кодів. */
    suspend fun exportTo(out: java.io.OutputStream, withPrivate: Boolean): Int = exchange.backup(out, withPrivate)

    /** Що саме піде іншій людині (без приватного) — щоб показати до передавання. */
    suspend fun plan(what: com.blacklaunch.qrcodes.data.Selection): com.blacklaunch.qrcodes.data.Plan = exchange.plan(what)

    /** Пакет для іншого Glyph — у тимчасовий файл. */
    suspend fun pack(what: com.blacklaunch.qrcodes.data.Selection, out: java.io.OutputStream) = exchange.pack(what, out)

    /** Зміст для «QR для друку» й зворотно — зібране з паперу у файл (null — пошкоджено). */
    suspend fun paper(what: com.blacklaunch.qrcodes.data.Selection): com.blacklaunch.qrcodes.data.PaperContents = exchange.paper(what)
    /** Для месенджера: картинки (макетами) й текст. */
    suspend fun pictures(what: com.blacklaunch.qrcodes.data.Selection, each: Boolean = false): List<com.blacklaunch.qrcodes.label.LabelDesign> = exchange.pictures(what, each)
    suspend fun text(what: com.blacklaunch.qrcodes.data.Selection): String = exchange.text(what)
    suspend fun fromPaper(data: ByteArray): java.io.File? = exchange.fromPaper(data)

    /** Чужий потік — у тимчасовий файл (null — не вийшло чи завеликий). */
    suspend fun receive(input: java.io.InputStream): java.io.File? = exchange.receive(input)

    /** Що у файлі (null — не наш чи пошкоджений). */
    suspend fun peek(file: java.io.File): com.blacklaunch.qrcodes.data.Contents? = exchange.peek(file)

    /** Додати з файлу резервної копії або з пакета (null — не наш чи пошкоджений). */
    suspend fun importFrom(file: java.io.File, looseFolder: String): com.blacklaunch.qrcodes.data.Added? = exchange.import(file, looseFolder)

    /** «Повернути» після видалення — той самий запис (з назвою, вибраним і датою). */
    fun restore(code: QrCode) = viewModelScope.launch { dao.insertSealed(code) }
}
