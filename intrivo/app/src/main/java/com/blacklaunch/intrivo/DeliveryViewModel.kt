package com.blacklaunch.intrivo

import com.blacklaunch.intrivo.ui.title

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.calc.PageMerge
import com.blacklaunch.intrivo.calc.Record
import com.blacklaunch.intrivo.calc.Records
import com.blacklaunch.intrivo.calc.Shifts
import com.blacklaunch.intrivo.calc.pallets
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.data.Delivery
import com.blacklaunch.intrivo.data.DocLine
import com.blacklaunch.intrivo.data.ReadQueue
import com.blacklaunch.intrivo.data.SkuWeight
import com.blacklaunch.intrivo.data.AppDatabase
import com.blacklaunch.intrivo.scan.AdviceReader
import com.blacklaunch.intrivo.scan.AdviceScan
import com.blacklaunch.intrivo.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import com.blacklaunch.intrivo.calc.AdviceCheck
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Доставка з усім, що в ній є (відкрита — або закрита, з історії). */
data class DeliveryState(
    val delivery: Delivery,
    val advices: List<Advice>,
    val lines: List<AdviceLine>,
    val photos: List<AdvicePhoto>,
    val weights: Map<String, Double>,
    /** Прийоми цієї доставки (палети ONEWAY, вузики CRTN, коли). */
    val receipts: List<com.blacklaunch.intrivo.data.Receipt> = emptyList(),
    /** Фото, що не преадвайси (наклейки, деліверки, TAG). */
    val others: List<AdvicePhoto> = emptyList(),
    /** Що прочитано з цих фото (з 0.4). */
    val docs: List<com.blacklaunch.intrivo.data.DocLine> = emptyList(),
    /** PA з документів, прочитані з помилкою й упізнані за SKU (з 0.5); [docs] — уже з виправленими. */
    val paFixes: List<com.blacklaunch.intrivo.calc.PaFix> = emptyList(),
    /** Брак і надлишок для бланка (з 0.6). */
    val discrepancies: List<com.blacklaunch.intrivo.data.Discrepancy> = emptyList(),
)

/** Усі доставки (відкрита й закриті) — для історії, «за зміну» й рекордів. */
data class Overview(
    val deliveries: List<Delivery>,
    val advices: List<Advice>,
    val lines: List<AdviceLine>,
    val weights: Map<String, Double>,
    val receipts: List<com.blacklaunch.intrivo.data.Receipt> = emptyList(),
)

/** Що вписали на екрані SKU: SKU, кількість, упаковка (коробки на палеті — числом або «ряд × рядів»). */
/** Що вписано на екрані SKU. [mode] — 1 «Розкласти», 2 «Уже на палетах»; [groups] — що приймаємо зараз («2x10;1x5»). */
data class LineDraft(
    val sku: String,
    val qty: Long,
    val unitsPerBox: Long,
    val boxesPerPallet: Long,
    val perRow: Long,
    val rows: Long,
    val mode: Int = 1,
    val groups: String = "",
    val cart: Boolean = false,
)

sealed interface DeliveryEvent {
    /** Сторінку прочитано: який PA, скільки нових рядків, яка сторінка з яких, скільки рядків варто перевірити. */
    data class Read(val number: String, val added: Int, val page: Int?, val pages: Int?, val suspicious: Int) : DeliveryEvent
    data object ReadFailed : DeliveryEvent
    data object NotAdvice : DeliveryEvent
    /** Брак / надлишок записано в бланк (з 0.8): банер «Відкрити бланк». */
    data class ProtocolAdded(val kind: Int, val sku: String, val qty: Long) : DeliveryEvent

    /** Прочитано наклейку палети / деліверку / TAG: що саме і скільки рядків. */
    data class DocRead(val kind: Int, val rows: Int, val pallet: Int) : DeliveryEvent

    /** PA створено з деліверки / наклейок. */
    data class FromDocs(val pa: String, val skus: Int) : DeliveryEvent

    /** Картку PA злито з PA [pa] ([into] — його id; [moved] — скільки нових рядків додалось; з 0.9.1). */
    data class Merged(val pa: String, val into: Long, val moved: Int) : DeliveryEvent
    data class LineDeleted(val line: AdviceLine) : DeliveryEvent
    data class AdviceDeleted(val advice: Advice) : DeliveryEvent
    data class CartForgot(val vsh: String) : DeliveryEvent
    /** [paDone] — цим прийомом закрито весь PA (його номер); [allDone] — прийнято всю доставку (з 1.0). */
    data class Confirmed(val line: AdviceLine, val receipt: Long = 0, val qty: Long = 0, val paDone: String? = null, val allDone: Boolean = false) : DeliveryEvent
    /** Доставку [id] завершено («Повернути» — відкрити знову, з 0.9.9.7). */
    data class Closed(val id: Long, val pallets: Long, val records: List<String>) : DeliveryEvent
    data class Reopened(val name: String) : DeliveryEvent

    /** Фото видалено ([docs] — що з нього було прочитано); «Повернути» — усе назад (з 0.9.9.7). */
    data class PhotosDeleted(val items: List<PhotoDeleted>) : DeliveryEvent
    data class PhotoDeleted(val photo: AdvicePhoto, val docs: List<DocLine>) : DeliveryEvent

    /** PA без преадвайсу прибрано з «На перевірку»: рядки документів [ids] були з номером [pa]. */
    data class DocsDismissed(val ids: List<Long>, val pa: String) : DeliveryEvent

    /** «Переприйняти SKU»: прийоми й брак стерто; «Повернути» — усе як було. */
    data class LineReset(
        val line: AdviceLine, val receipts: List<com.blacklaunch.intrivo.data.Receipt>, val discrepancies: List<com.blacklaunch.intrivo.data.Discrepancy>,
    ) : DeliveryEvent

    /** «Не приїхало» позначено ([on]) чи знято; [line] — як було (для «Скасувати»). */
    data class Skipped(val line: AdviceLine, val on: Boolean, val paDone: String? = null, val allDone: Boolean = false) : DeliveryEvent

    /** «Очікується» взято з документів; [line] — як було. */
    data class QtyTaken(val line: AdviceLine, val qty: Long) : DeliveryEvent

    /** Доставку сховано й за кілька секунд буде видалено («Повернути» — скасувати). */
    data class DeliveryDeleted(val id: Long, val name: String) : DeliveryEvent
}

/**
 * Доставка: назва (дата · рампа) → фото преадвайсів → картки з рядками → екран SKU (фото з підсвіткою, поля, результат)
 * → «Підтвердити». Сторінки одного преадвайсу (той самий номер) збираються в одну картку, навіть якщо сфотографовані
 * не підряд. «Завершити» — підсумок у стрічку, доставка — в історію (з пошуком і фото).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeliveryViewModel(app: Application) : AndroidViewModel(app) {
    private val db = AppDatabase.get(app)
    private val dao = db.delivery()
    private val settings = AppSettings(app)
    private val records = app.getSharedPreferences("records", android.content.Context.MODE_PRIVATE)
    private val photosDir = File(app.filesDir, "advice").apply { mkdirs() }
    private val write = Mutex()

    /** Фото, які ще читаються (з 0.9.9.7) — на диску, з доставкою, до якої їх знято. */
    private val queue = ReadQueue(app)

    /** Скільки фото ще читається — по доставках. */
    val reading: StateFlow<Map<Long, Int>> = queue.items.map { l -> l.groupingBy { it.delivery }.eachCount() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Черга читання фото: одне за раз. */
    private val ocr = Mutex()

    /** Яка доставка відкрита на екрані; null — головний екран (список доставок). */
    private val selected = kotlinx.coroutines.flow.MutableStateFlow<Long?>(null)
    val selectedId: StateFlow<Long?> = selected

    fun select(id: Long?) { selected.value = id }

    /** Закрита доставка — лише перегляд (0.9.3): числа, прийоми й бланки не міняються. */
    private fun locked(): Boolean = state.value?.delivery?.closedAt != null

    /** PA й рядки, щойно видалені свайпом (з 0.9.9.4): поки банер «Повернути» на екрані, їх просто не видно. */
    private val hiddenAdvices = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())
    private val hiddenLines = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())
    private val pendingItems = mutableMapOf<String, kotlinx.coroutines.Job>()

    val state: StateFlow<DeliveryState?> = selected.flatMapLatest { id -> if (id == null) flowOf(null) else stateOf(id) }
        .combine(combine(hiddenAdvices, hiddenLines) { a, l -> a to l }) { st, (ha, hl) ->
            if (st == null || (ha.isEmpty() && hl.isEmpty())) st
            else {
                val gone = st.lines.filter { it.id in hl || it.adviceId in ha }.map { it.id }.toSet()
                st.copy(
                    advices = st.advices.filter { it.id !in ha },
                    lines = st.lines.filter { it.id !in gone },
                    photos = st.photos.filter { it.adviceId !in ha },
                    receipts = st.receipts.filter { it.lineId !in gone },
                    discrepancies = st.discrepancies.filter { it.lineId !in gone && it.adviceId !in ha },
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Доставки, які щойно видалили (ще можна «Повернути») — у списках їх уже не видно. */
    private val hidden = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())
    private val pendingDeletes = mutableMapOf<Long, kotlinx.coroutines.Job>()

    val overview: StateFlow<Overview?> = combine(dao.allDeliveries(), dao.allAdvices(), dao.allLines(), dao.weights(), dao.allReceipts()) { d, a, l, w, r ->
        val adv = a.filter { it.kind == 0 }
        val ids = adv.map { it.id }.toSet()
        Overview(d, adv, l.filter { it.adviceId in ids }, w.associate { it.sku to it.kgPerUnit }, r)
    }.flowOn(Dispatchers.Default).combine(hidden) { o, h -> if (h.isEmpty()) o else o.copy(deliveries = o.deliveries.filter { it.id !in h }) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Рейтинг (з 0.9.5): з усіх доставок, прийомів і браку / надлишку / колеги — див. [com.blacklaunch.intrivo.calc.Rating]. */
    val rating: StateFlow<com.blacklaunch.intrivo.calc.RatingState> =
        combine(dao.allDeliveries(), dao.allAdvices(), dao.allLines(), dao.allReceipts(), dao.allDiscrepancies()) { d, a, l, r, x ->
            com.blacklaunch.intrivo.calc.Rating.compute(d, a, l, r, x, System.currentTimeMillis())
        }.flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, com.blacklaunch.intrivo.calc.RatingState.EMPTY)

    /** Будь-яка доставка (для історії): вона, преадвайси, рядки, фото. */
    fun detail(id: Long): Flow<DeliveryState?> = dao.byId(id).flatMapLatest { d -> if (d == null) flowOf(null) else stateOf(d.id) }

    private fun stateOf(id: Long): Flow<DeliveryState?> =
        combine(
            combine(dao.byId(id), dao.advices(id), dao.lines(id), dao.photos(id)) { d, a, l, p -> Quad(d, a, l, p) },
            dao.weights(),
            dao.receipts(id),
            dao.docLines(id),
            dao.discrepancies(id),
        ) { (d, a, l, p), w, r, docs, disc ->
            d?.let {
                val other = a.filter { x -> x.kind == 1 }.map { x -> x.id }.toSet()
                val real = a.filter { x -> x.kind == 0 }
                val (fixed, fixes) = com.blacklaunch.intrivo.calc.Docs.resolve(docs, real, l)
                DeliveryState(
                    it, real, l, p.filter { x -> x.adviceId !in other }, w.associate { s -> s.sku to s.kgPerUnit },
                    receipts = r, others = p.filter { x -> x.adviceId in other }, docs = fixed, paFixes = fixes,
                    discrepancies = disc,
                )
            }
        }.flowOn(Dispatchers.Default)

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    /** Вузики, які вже використовували (останні — першими). */
    val carts: StateFlow<List<String>> = dao.carts().map { list -> list.map { com.blacklaunch.intrivo.codes.Terminal.vsh(it.vsh) }.distinct() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** SKU, які приймали з датою (з 0.8): дата ввімкнена сама. */
    val skuDates: StateFlow<Set<String>> = dao.skuDates().map { it.toSet() }.stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Дата рядка (з 0.8): вписана на екрані кодів — лишається для наступних прийомів цього рядка. */
    fun setDate(lineId: Long, date: String) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                val l = dao.lineNow(lineId) ?: return@withLock
                if (l.date != date) dao.update(l.copy(date = date))
                if (date.isNotEmpty() && l.sku.isNotEmpty()) dao.putSkuDate(com.blacklaunch.intrivo.data.SkuDate(l.sku, System.currentTimeMillis()))
            }
        }
    }

    private val _events = MutableSharedFlow<DeliveryEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<DeliveryEvent> = _events

    init {
        // Не дочитане минулого разу (програму закрили посеред читання) — дочитуємо в ту саму доставку.
        val left = queue.items.value
        viewModelScope.launch {
            if (left.isEmpty()) return@launch
            val known = dao.allPhotoPaths().toSet()
            left.forEach { if (it.path in known || !File(it.path).exists()) queue.remove(it.path) else process(it) }
        }
        viewModelScope.launch(Dispatchers.IO) { cleanup() }
        viewModelScope.launch(Dispatchers.IO) { refreshRecords() }
    }

    /** Історія (доставки, числа, прийоми, бланки) не видаляється сама ніколи (0.9.3); фото закритих доставок —
     *  через стільки днів, скільки в Налаштуваннях (числа лишаються). */
    fun cleanup() {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val day = DAY_MS
            val photos = now - settings.photoDays * day
            dao.photoPathsClosedBefore(photos).forEach { File(it).delete() }
            dao.forgetPhotosClosedBefore(photos)
            // Файли, яких уже немає в базі (обірвалось посеред запису), — прибираємо.
            val known = dao.allPhotoPaths().toSet() + queue.items.value.map { it.path }
            photosDir.listFiles()?.filter { it.path !in known && now - it.lastModified() > day }?.forEach { it.delete() }
        }
    }

    /** Скільки місця займають фото преадвайсів (байти). */
    fun photosBytes(): Long = photosDir.listFiles()?.sumOf { it.length() } ?: 0L

    /** Новий файл для фото сторінки. */
    fun newPhotoFile(): File = File(photosDir, "pa_${System.currentTimeMillis()}_${(0..999).random()}.jpg")

    // ——— Початок і кінець ———

    /** Нова доставка: назва (дата · рампа чи своя). Час піде, коли сфотографуєш преадвайси й натиснеш «Готово». */
    fun create(name: String, ramp: Int, onPallets: Boolean = true) {
        viewModelScope.launch {
            write.withLock {
                // «Контейнер» / «Мікс» — один раз на всю доставку, у вікні «Нова доставка» (з 0.9.9.3; раніше — на кожному SKU).
                val id = dao.insert(Delivery(createdAt = System.currentTimeMillis(), name = name.trim().take(MAX_NAME), ramp = ramp, onPallets = onPallets))
                selected.value = id
            }
        }
    }

    /** Поточна доставка на екрані. */
    private suspend fun current(): Delivery? = selected.value?.let { dao.deliveryNow(it) }

    /** Перейменувати [id] (з меню довгого утримання на головному, з 0.9.6.1) чи вибрану доставку. */
    fun rename(name: String, ramp: Int, id: Long? = null) {
        viewModelScope.launch {
            val d = (id ?: selected.value)?.let { dao.deliveryNow(it) } ?: return@launch
            dao.update(d.copy(name = name.trim().take(MAX_NAME), ramp = ramp))
            if (d.closedAt != null) refreshRecords()
        }
    }

    /** «Контейнер» ↔ «Мікс» для всієї доставки (меню доставки, з 0.9.9.3): SKU, на які вже приймали, лишаються як були. */
    fun setMode(id: Long, onPallets: Boolean) {
        viewModelScope.launch {
            write.withLock {
                val d = dao.deliveryNow(id) ?: return@withLock
                if (d.closedAt == null && d.onPallets != onPallets) dao.update(d.copy(onPallets = onPallets))
            }
        }
    }

    /** Камеру закрили: є преадвайси — пішов час (якщо ще не йшов); нічого немає — порожня доставка не потрібна. */
    fun cameraClosed(shots: Int) {
        val id = selected.value ?: return
        viewModelScope.launch {
            write.withLock {
                val d = dao.deliveryNow(id) ?: return@withLock
                if (shots > 0 || dao.advicesNow(d.id).isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    dao.update(d.copy(startedAt = d.startedAt ?: now, lastActiveAt = now))
                } else if (d.startedAt == null) {
                    dao.deleteDelivery(d.id)
                    if (selected.value == d.id) selected.value = null
                }
            }
        }
    }

    /** Завершити доставку [id] (типово — вибрану): доставка — в історію; нові рекорди — повідомлення. */
    fun close(closeAt: Long? = null, id: Long? = null) {
        viewModelScope.launch {
            val d0 = (id ?: selected.value)?.let { dao.deliveryNow(it) } ?: return@launch
            if (d0.closedAt != null) return@launch
            val d = d0.copy(closedAt = closeAt ?: System.currentTimeMillis(), startedAt = d0.startedAt ?: d0.createdAt)
            write.withLock {
                settle(d)
                dao.update(d)
            }
            if (selected.value == d.id) selected.value = null
            val pallets = dao.receiptsOfDeliveries(listOf(d.id)).filter { !it.cart }.sumOf { it.pallets }.toLong()
            _events.emit(DeliveryEvent.Closed(d.id, pallets, refreshRecords()))
        }
    }

    /**
     * Закрита доставка — закрита вся (з 0.9.9.4): що не прийняв я, приймав колега — залишок кожного SKU без галочки йде в
     * «Прийнято колегою» (не в бланк і не в термінал). Час запису — час закриття: за ним [reopen] знає, що повернути.
     */
    private suspend fun settle(d: Delivery) {
        val at = d.closedAt ?: return
        for (a in dao.advicesNow(d.id)) for (l in dao.linesOf(a.id)) {
            if (l.done || l.skipped) continue
            val received = dao.receiptsOf(l.id).sumOf { it.qty }
            val closed = dao.discrepanciesOf(l.id).filter { com.blacklaunch.intrivo.data.Discrepancy.closes(it.kind) }.sumOf { it.qty }
            val rest = l.qty - received - closed
            if (l.qty > 0 && rest > 0) {
                dao.insert(
                    com.blacklaunch.intrivo.data.Discrepancy(
                        deliveryId = d.id, adviceId = a.id, lineId = l.id, kind = com.blacklaunch.intrivo.data.Discrepancy.COLLEAGUE,
                        pa = a.number, sku = l.sku, qty = rest, tag = "", dn = "", at = at,
                    ),
                )
                recount(l.id, a.id)
            } else if (l.qty <= 0 && received == 0L) {
                // Кількість не прочитана й нічого не прийнято — просто закриваємо рядок.
                dao.update(l.copy(done = true, confirmedAt = l.confirmedAt ?: at))
            } else recount(l.id, a.id)
        }
    }

    /** Відкрити завершену доставку знову (з 0.9.9.7): залишки, які закриття записало колезі, знову чекають прийому. */
    fun reopen(id: Long) {
        viewModelScope.launch {
            write.withLock {
                val d = dao.deliveryNow(id) ?: return@withLock
                val at = d.closedAt ?: return@withLock
                for (a in dao.advicesNow(id)) for (l in dao.linesOf(a.id)) {
                    val disc = dao.discrepanciesOf(l.id)
                    // До 0.9.9.7 запис колезі робився на мить пізніше за час закриття.
                    val auto = disc.filter { it.kind == com.blacklaunch.intrivo.data.Discrepancy.COLLEAGUE && it.at in at..(at + CLOSE_SLACK_MS) }
                    auto.forEach { dao.deleteDiscrepancy(it.id) }
                    val blank = l.done && !l.skipped && l.qty <= 0 && l.received == 0L
                    if (auto.isNotEmpty() || blank) recount(l.id, a.id)
                }
                dao.update(d.copy(closedAt = null, lastActiveAt = System.currentTimeMillis()))
                selected.value = id
                _events.emit(DeliveryEvent.Reopened(d.title()))
            }
            refreshRecords()
        }
    }

    // ——— Рекорди ———

    enum class RecordKind { Pallets, Weight, Skus, Shift }

    fun record(kind: RecordKind): Record? {
        val p = records.getString(kind.name, null)?.split('|') ?: return null
        if (p.size < 3) return null
        return Record(p[0].toDoubleOrNull() ?: return null, p[1], p[2].toLongOrNull() ?: 0)
    }

    /**
     * Рекорди з усієї історії закритих доставок (з 0.9.6.1; рахуються лише прийняте — `Deliveries.mine`).
     * Зберігаються в `records` як готові числа для екрана; повертає, які побиті (зросли).
     */
    private suspend fun refreshRecords(): List<String> {
        val closed = dao.closedNow()
        val ids = closed.map { it.id }
        val advices = if (ids.isEmpty()) emptyList() else dao.advicesOfDeliveries(ids)
        val lines = if (ids.isEmpty()) emptyList() else dao.linesOfDeliveries(ids)
        val receipts = if (ids.isEmpty()) emptyList() else dao.receiptsOfDeliveries(ids)
        val discrepancies = if (ids.isEmpty()) emptyList() else dao.discrepanciesOfDeliveries(ids)
        val weights = dao.weightsNow().associate { it.sku to it.kgPerUnit }
        val advByDelivery = advices.groupBy { it.deliveryId }
        val lineByAdvice = lines.groupBy { it.adviceId }
        val list = closed.map { d ->
            val adv = advByDelivery[d.id].orEmpty()
            val ls = adv.flatMap { lineByAdvice[it.id].orEmpty() }
            Records.Closed(
                name = d.title(),
                startedAt = d.startedAt ?: d.createdAt,
                closedAt = d.closedAt ?: d.createdAt,
                pallets = receipts.filter { it.deliveryId == d.id && !it.cart }.sumOf { it.pallets }.toLong(),
                mine = Deliveries.mine(adv, ls, discrepancies.filter { it.deliveryId == d.id }, weights),
            )
        }
        val best = Records.best(list) { t -> Shifts.of(t)?.let { sh -> sh.number to Shifts.bounds(sh, t).first } }
        val beaten = mutableListOf<String>()
        val edit = records.edit()
        listOf(RecordKind.Pallets to best.pallets, RecordKind.Weight to best.weight, RecordKind.Skus to best.skus, RecordKind.Shift to best.shift).forEach { (kind, r) ->
            val old = record(kind)
            if (r == null) edit.remove(kind.name)
            else {
                edit.putString(kind.name, "${r.value}|${r.name.replace('|', ' ')}|${r.time}")
                if (old != null && r.value > old.value) beaten += kind.name
            }
        }
        edit.apply()
        return beaten
    }

    // ——— Фото ———

    /**
     * Сфотографували сторінку — читаємо й кладемо в доставку [deliveryId]: ту, що була відкрита, КОЛИ ЗНЯТО (з 0.9.9.7).
     * Поки фото читається, можна вийти чи відкрити іншу доставку.
     */
    fun read(file: File, deliveryId: Long? = selected.value) {
        if (deliveryId != null) enqueue(file, deliveryId)
        else viewModelScope.launch { enqueue(file, write.withLock { openDelivery().id }) }
    }

    private fun enqueue(file: File, deliveryId: Long) {
        val item = ReadQueue.Item(file.path, deliveryId, System.currentTimeMillis(), 0)
        queue.put(item)
        viewModelScope.launch { process(item) }
    }

    private suspend fun process(item: ReadQueue.Item) {
        val file = File(item.path)
        // По одному фото (з 0.9.1): кожне читання тримає в пам'яті ≈ 100 МБ (фото в 4 поворотах); кілька
        // разом — пам'ять кінчалась, фото не читались і чорніли, поки не перезапустиш програму.
        ocr.withLock {
            // Доставку вже видалили разом із чергою — читати нічого.
            if (queue.items.value.none { it.path == item.path }) return
            queue.put(item.copy(tries = item.tries + 1))
            val r = if (item.tries >= MAX_TRIES) null else try {
                AdviceReader.readAny(file)
            } catch (_: OutOfMemoryError) {
                // Забуваємо розгорнуті для екрана фото й пробуємо ще раз.
                com.blacklaunch.intrivo.ui.PhotoCache.clear()
                runCatching { AdviceReader.readAny(file) }.getOrNull()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
            if (r == null) AdviceReader.shrink(file)
            add(r?.advice, file, r?.docs.orEmpty(), item.delivery)
            queue.remove(item.path)
        }
    }

    /** Фото з галереї — копія в пам'ять програми, далі як зі своєї камери. */
    fun import(uris: List<Uri>) {
        val resolver = getApplication<Application>().contentResolver
        val id = selected.value
        viewModelScope.launch {
            uris.forEach { uri ->
                val file = newPhotoFile()
                val ok = withContext(Dispatchers.IO) {
                    runCatching { resolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } } }.isSuccess
                }
                if (ok) read(file, id ?: selected.value) else _events.emit(DeliveryEvent.ReadFailed)
            }
        }
    }

    /** «Прочитати ще раз» (перегляд фото): те саме фото — знову в чергу, наче щойно знято. */
    fun reread(photo: AdvicePhoto) {
        if (locked() || photo.path.isEmpty()) return
        val id = selected.value ?: return
        viewModelScope.launch {
            write.withLock {
                dao.deleteDocLinesOf(photo.id)
                dao.deletePhoto(photo.id)
            }
            enqueue(File(photo.path), id)
        }
    }

    /** Видалити одне фото (перегляд фото); файл стирається за [UNDO_MS], поки банер «Повернути». Рядки PA лишаються. */
    fun deletePhoto(photo: AdvicePhoto) {
        if (locked()) return
        val key = "p${photo.id}"
        if (key in pendingItems) return
        pendingItems[key] = viewModelScope.launch {
            val docs = write.withLock {
                dao.docLinesOf(photo.id).also {
                    dao.deleteDocLinesOf(photo.id)
                    dao.deletePhoto(photo.id)
                }
            }
            _events.emit(DeliveryEvent.PhotoDeleted(photo, docs))
            kotlinx.coroutines.delay(UNDO_MS)
            pendingItems.remove(key)
            if (photo.path.isNotEmpty()) withContext(Dispatchers.IO) { File(photo.path).delete() }
        }
    }

    /** Непрочитані фото з «На перевірку» — свайпом, усі разом, з одним «Повернути» (з 0.9.9.8). */
    fun deletePhotos(photos: List<AdvicePhoto>) {
        if (locked()) return
        val list = photos.filter { "p${it.id}" !in pendingItems }
        if (list.isEmpty()) return
        val job = viewModelScope.launch {
            val gone = write.withLock {
                list.map { p ->
                    val docs = dao.docLinesOf(p.id)
                    dao.deleteDocLinesOf(p.id)
                    dao.deletePhoto(p.id)
                    DeliveryEvent.PhotoDeleted(p, docs)
                }
            }
            _events.emit(DeliveryEvent.PhotosDeleted(gone))
            kotlinx.coroutines.delay(UNDO_MS)
            list.forEach { pendingItems.remove("p${it.id}") }
            withContext(Dispatchers.IO) { list.forEach { if (it.path.isNotEmpty()) File(it.path).delete() } }
        }
        list.forEach { pendingItems["p${it.id}"] = job }
    }

    fun undoDeletePhoto(e: DeliveryEvent.PhotoDeleted) {
        pendingItems.remove("p${e.photo.id}")?.cancel() ?: return
        viewModelScope.launch {
            write.withLock {
                if (dao.adviceNow(e.photo.adviceId) == null) return@withLock
                dao.insert(e.photo)
                if (e.docs.isNotEmpty()) dao.insert(e.docs)
            }
        }
    }

    /** Номер PA в документах прочитано не так: рядки [ids] — до PA [pa]. */
    fun fixDocPa(ids: List<Long>, pa: String) {
        if (locked() || pa.isBlank()) return
        viewModelScope.launch { write.withLock { dao.setDocPa(ids, pa.trim()) } }
    }

    /** «Прибрати» PA без преадвайсу з «На перевірку»: фото лишається, PA з документів більше не чекаємо. */
    fun dismissDocs(ids: List<Long>, pa: String) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock { dao.setDocPa(ids, Docs.DISMISSED) }
            _events.emit(DeliveryEvent.DocsDismissed(ids, pa))
        }
    }

    fun undoDismissDocs(e: DeliveryEvent.DocsDismissed) {
        viewModelScope.launch { write.withLock { dao.setDocPa(e.ids, e.pa) } }
    }

    private suspend fun openDelivery(): Delivery =
        current() ?: Delivery(createdAt = System.currentTimeMillis(), onPallets = true).let { it.copy(id = dao.insert(it)) }.also { selected.value = it.id }

    /**
     * Прочитане фото — у доставку. Не прочиталось — фото однаково лишається (окремою карткою без номера), щоб його
     * можна було переглянути й вписати SKU вручну, а не знімати знову.
     */
    private suspend fun add(scan: AdviceScan?, file: File, docs: List<com.blacklaunch.intrivo.scan.DocScan>, deliveryId: Long) = write.withLock {
        if (!file.exists()) return@withLock
        // Доставку, поки фото читалось, видалили — нової не створюємо (з 0.9.9.7).
        val delivery = dao.deliveryNow(deliveryId) ?: run { file.delete(); return@withLock }
        place(scan, file, docs, delivery)
        // Поки читалось, доставку завершили — нові рядки закриваємо так само, як решту.
        dao.deliveryNow(deliveryId)?.takeIf { it.closedAt != null }?.let { settle(it) }
    }

    private suspend fun place(scan: AdviceScan?, file: File, docs: List<com.blacklaunch.intrivo.scan.DocScan>, delivery: Delivery) {
        val now = System.currentTimeMillis()
        val number = scan?.number.orEmpty()
        // Ні номера, ні рядків — це не преадвайс (наклейка палети чи деліверка): фото зберігаємо окремо, не робимо
        // порожньої картки преадвайсу. Читання наклейок і деліверок — з 0.4.
        if (number.isEmpty() && scan?.lines.isNullOrEmpty()) {
            val holder = dao.advicesNow(delivery.id).firstOrNull { it.kind == 1 && it.id !in hiddenAdvices.value }
                ?: Advice(deliveryId = delivery.id, number = "", createdAt = now, kind = 1).let { it.copy(id = dao.insert(it)) }
            val photoId = dao.insert(AdvicePhoto(adviceId = holder.id, path = file.path))
            val earlier = dao.docLinesNow(delivery.id)
            val rows = docs.map { d ->
                // Сторінка деліверки без номера — продовження попередньої (з 0.8).
                if (d.kind == com.blacklaunch.intrivo.scan.DocKind.DELIVERY_NOTE && d.deliveryNote.isNullOrEmpty())
                    com.blacklaunch.intrivo.calc.Docs.noteNumber(d.page ?: 0, d.pages ?: 0, earlier)?.let { d.copy(deliveryNote = it) } ?: d
                else d
            }.flatMap { d ->
                d.rows.map { r ->
                    DocLine(
                        deliveryId = delivery.id, photoId = photoId, kind = d.kind.ordinal + 1, dn = d.deliveryNote.orEmpty(),
                        hu = d.hu.orEmpty(), page = d.page ?: 0, pages = d.pages ?: 0, pos = r.pos, pa = r.pa, sku = r.sku, description = r.description,
                        qty = r.qty, cart = d.cart, at = now,
                        boxLeft = r.left, boxTop = r.top, boxRight = r.right, boxBottom = r.bottom,
                    )
                }
            }
            if (rows.isEmpty()) {
                _events.emit(DeliveryEvent.NotAdvice)
            } else {
                dao.insert(rows)
                val hu = rows.firstOrNull { it.kind == Docs.LABEL }?.hu
                val pallet = if (hu == null) 0 else Docs.pallets(dao.docLinesNow(delivery.id))[hu] ?: 0
                _events.emit(DeliveryEvent.DocRead(rows.first().kind, rows.size, pallet))
            }
            return
        }
        val existing = if (number.isEmpty()) null else dao.advicesNow(delivery.id).firstOrNull { it.number == number && it.kind == 0 && it.id !in hiddenAdvices.value }
        var advice = existing ?: Advice(deliveryId = delivery.id, number = number, createdAt = now).let { it.copy(id = dao.insert(it)) }
        if (scan != null) {
            advice = advice.copy(
                weightKg = advice.weightKg ?: scan.weightKg,
                pages = maxOf(advice.pages, scan.pages ?: 0),
                pagesSeen = (advice.seen + listOfNotNull(scan.page)).sorted().joinToString(","),
            )
            dao.update(advice)
        }
        val photoId = dao.insert(AdvicePhoto(adviceId = advice.id, page = scan?.page ?: 0, path = file.path))
        if (scan == null) {
            _events.emit(DeliveryEvent.ReadFailed)
            return
        }
        // Щойно видалене (ще «Повернути») — уже не наше: інакше рядок з нового фото вважався б дублем.
        val have = dao.linesOf(advice.id).filter { it.id !in hiddenLines.value }
        var added = 0
        // PA був створений з деліверки / наклейок, а тепер прийшов справжній преадвайс: його рядки оновлюють ті самі SKU
        // (кількість, упаковка, фото), а прийняте й вибране на екрані SKU лишається.
        if (advice.fromDocs) {
            val left = scan.lines.toMutableList()
            for (h in have) {
                val s = left.firstOrNull { it.sku.isNotEmpty() && it.sku == h.sku } ?: continue
                left.remove(s)
                dao.update(
                    h.copy(
                        lineNo = s.lineNo.takeIf { it > 0 } ?: h.lineNo, description = s.description.ifEmpty { h.description }, qty = s.qty,
                        unitsPerBox = s.unitsPerBox, boxesPerPallet = s.boxesPerPallet, eachesPerPallet = s.eachesPerPallet ?: 0,
                        flagged = s.suspicious || s.placeholder, newProduct = s.newProduct, configs = if (s.alts.isEmpty()) "" else com.blacklaunch.intrivo.scan.PackAlt.format(s.configs), photoId = photoId,
                        boxLeft = s.left, boxTop = s.top, boxRight = s.right, boxBottom = s.bottom,
                    ),
                )
                added++
            }
            advice = advice.copy(fromDocs = false)
            dao.update(advice)
            left.forEach { s ->
                dao.insert(PageMerge.line(s, advice.id, photoId))
                added++
            }
            learn(advice)
            _events.emit(DeliveryEvent.Read(number, added, scan.page, scan.pages, scan.lines.count { it.suspicious || it.placeholder }))
            return
        }
        // Повторне фото сторінки (з 0.9.9.7): рядки, яких людина ще не торкалась, оновлюємо; виправлене й прийняте — ні.
        val free = have.toMutableList()
        scan.lines.forEach { s ->
            val h = PageMerge.twin(s, free)
            if (h == null) {
                dao.insert(PageMerge.line(s, advice.id, photoId, look = PageMerge.looksTaken(s, have)))
                added++
                return@forEach
            }
            free.remove(h)
            if (dao.discrepanciesOf(h.id).isEmpty()) PageMerge.refresh(h, s, photoId)?.let {
                if (it.copy(photoId = h.photoId, boxLeft = h.boxLeft, boxTop = h.boxTop, boxRight = h.boxRight, boxBottom = h.boxBottom) != h) added++
                dao.update(it)
            }
        }
        // Старе фото тієї самої сторінки, на яке вже не дивиться жоден рядок, — зайве.
        if ((scan.page ?: 0) > 0) dao.photosOf(advice.id).filter { it.id != photoId && it.page == scan.page && dao.linesOnPhoto(it.id) == 0 }.forEach {
            dao.deletePhoto(it.id)
            if (it.path.isNotEmpty()) File(it.path).delete()
        }
        learn(advice)
        _events.emit(DeliveryEvent.Read(number, added, scan.page, scan.pages, scan.lines.count { it.suspicious || it.placeholder }))
    }

    /** Довідник ваги: якщо з цього преадвайсу можна вивести вагу одиниці якогось SKU — запам'ятовуємо. */
    private suspend fun learn(advice: Advice) {
        val weights = dao.weightsNow().associate { it.sku to it.kgPerUnit }
        val now = System.currentTimeMillis()
        Deliveries.learn(advice, dao.linesOf(advice.id), weights).forEach { (sku, kg) -> dao.putWeight(SkuWeight(sku, kg, now)) }
    }

    // ——— Рядки ———

    private fun AdviceLine.with(d: LineDraft) = copy(
        sku = d.sku.trim(), qty = d.qty, unitsPerBox = d.unitsPerBox, boxesPerPallet = d.boxesPerPallet, perRow = d.perRow, rows = d.rows,
    )

    /** «Підтвердити»: розрахунок SKU зафіксовано — рядок готовий (галочка в списку). */
    fun confirm(line: AdviceLine, draft: LineDraft) {
        viewModelScope.launch {
            write.withLock {
                val l = line.with(draft).copy(done = true, flagged = false, confirmedAt = System.currentTimeMillis())
                dao.update(l)
                dao.adviceNow(l.adviceId)?.let { learn(it) }
                val (pa, all) = finished(line)
                _events.emit(DeliveryEvent.Confirmed(line, paDone = pa, allDone = all))
            }
        }
    }

    /** «Далі» на екрані SKU: числа зберегли (ще не прийнято) — далі коди для термінала. */
    fun save(line: AdviceLine, draft: LineDraft) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                val l = line.with(draft)
                dao.update(l.copy(mode = draft.mode, groups = draft.groups, cart = draft.cart))
                dao.adviceNow(l.adviceId)?.let { learn(it) }
                touch()
            }
        }
    }

    /** Перша дія над SKU — пішов його час (якщо ще не йшов). */
    fun started(lineId: Long) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                // Рядок — з бази, не з екрана (з 0.9.1): екран міг ще не оновитись після попереднього запису, і стара копія
                // затирала щойно збережене (палети з «Далі» губились — прийом не записувався).
                val l = dao.lineNow(lineId) ?: return@withLock
                if (l.startedAt == null) dao.update(l.copy(startedAt = System.currentTimeMillis()))
                touch()
            }
        }
    }

    /**
     * «SKU прийнято» на екрані кодів: до прийнятого додаємо те, що приймали зараз (групи). Прийнято все (чи більше) —
     * рядок готовий (галочка); менше — лишається відкритим із залишком. [tags] — лише перші стільки тагів (з 0.9.9.7):
     * решта лишається «Приймаю зараз».
     */
    fun received(lineId: Long, date: String = "", tags: Int? = null) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                // Рядок — з бази, не з екрана (з 0.9.1): екран міг ще не оновитись після попереднього запису, і стара копія
                // затирала щойно збережене (палети з «Далі» губились — прийом не записувався).
                val l = dao.lineNow(lineId) ?: return@withLock
                val whole = com.blacklaunch.intrivo.codes.Terminal.parseGroups(l.groups)
                val (groups, rest) = if (tags == null) whole to emptyList() else com.blacklaunch.intrivo.codes.Terminal.split(whole, tags)
                val now = groups.sumOf { it.total }
                val total = l.received + now
                // Записаний брак і прийняте колегою теж закривають рядок (решту не шукаємо).
                val short = dao.discrepanciesOf(l.id).filter { com.blacklaunch.intrivo.data.Discrepancy.closes(it.kind) }.sumOf { it.qty }
                // Кількість у преадвайсі не прочитана (0) — скільки прийняли, стільки й чекали: рядок закривається (з 0.7).
                val qty = if (l.qty > 0) l.qty else total + short
                val done = qty in 1..(total + short)
                val at = System.currentTimeMillis()
                val d = current() ?: return@withLock
                val vsh = if (l.cart) d.vsh else ""
                val receipt = if (now > 0) dao.insert(
                    com.blacklaunch.intrivo.data.Receipt(
                        deliveryId = d.id, lineId = l.id, at = at, qty = now, pallets = groups.sumOf { it.pallets }, cart = l.cart,
                        groups = com.blacklaunch.intrivo.codes.Terminal.formatGroups(groups), unitsPerBox = if (l.mode == 2) -1 else l.unitsPerBox, vsh = vsh,
                    ),
                ) else 0L
                if (vsh.isNotEmpty()) dao.putCart(com.blacklaunch.intrivo.data.Cart(vsh, at))
                dao.update(l.copy(qty = qty, received = total, groups = com.blacklaunch.intrivo.codes.Terminal.formatGroups(rest), done = done, flagged = false, checked = l.checked || now > 0, date = date.ifEmpty { l.date }, confirmedAt = if (done) at else l.confirmedAt))
                if (date.isNotEmpty() && l.sku.isNotEmpty()) dao.putSkuDate(com.blacklaunch.intrivo.data.SkuDate(l.sku, at))
                touch()
                val (pa, all) = if (done) finished(l) else null to false
                _events.emit(DeliveryEvent.Confirmed(l, receipt, now, pa, all))
            }
        }
    }

    /**
     * Рядок [line] щойно став готовим: чи закрився цим увесь його PA (номер — для повідомлення) і чи прийнято всю доставку.
     * Лише якщо PA до цього був не весь — щоб не повідомляти вдруге.
     */
    private suspend fun finished(line: AdviceLine): Pair<String?, Boolean> {
        val advice = dao.adviceNow(line.adviceId) ?: return null to false
        val mine = dao.linesOf(advice.id)
        if (mine.isEmpty() || mine.any { !it.done }) return null to false
        val d = current() ?: return null to false
        val advices = dao.advicesOfDeliveries(listOf(d.id)).filter { it.kind == 0 }
        val lines = dao.linesOfDeliveries(listOf(d.id))
        return advice.number.ifEmpty { "—" } to com.blacklaunch.intrivo.calc.AdviceCheck.allReceived(advices, lines)
    }

    /** Остання дія в доставці (щоб розпізнати доставку, яку лишили відкритою на ніч). */
    private suspend fun touch() {
        val d = current() ?: return
        dao.update(d.copy(lastActiveAt = System.currentTimeMillis()))
    }

    /** Відкрита доставка з минулої зміни: остання дія — в іншій зміні (чи вночі), і минуло понад пів години. */
    fun fromLastShift(d: com.blacklaunch.intrivo.data.Delivery, now: Long = System.currentTimeMillis()): Boolean {
        val last = d.lastActiveAt ?: d.startedAt ?: return false
        if (now - last < 30 * 60_000L) return false
        val a = Shifts.of(last)
        val b = Shifts.of(now)
        val sameDay = java.time.Instant.ofEpochMilli(last).atZone(java.time.ZoneId.systemDefault()).toLocalDate() ==
            java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return a == null || b == null || a != b || !sameDay
    }

    /** «Продовжити»: час між змінами (від останньої дії до зараз) не рахуємо. */
    fun resume() {
        viewModelScope.launch {
            write.withLock {
                val d = current() ?: return@withLock
                val now = System.currentTimeMillis()
                val last = d.lastActiveAt ?: d.startedAt ?: now
                dao.update(d.copy(pausedMs = d.pausedMs + (now - last).coerceAtLeast(0), lastActiveAt = now))
            }
        }
    }

    /** Зняти підтвердження (помилково підтвердили). */
    fun unconfirm(line: AdviceLine) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                val l = dao.lineNow(line.id) ?: return@withLock
                val receipts = dao.receiptsOf(l.id)
                val disc = dao.discrepanciesOf(l.id)
                dao.deleteReceiptsOf(l.id)
                dao.deleteDiscrepanciesOf(l.id)
                dao.update(l.copy(done = l.skipped, received = 0, confirmedAt = null))
                _events.emit(DeliveryEvent.LineReset(l, receipts, disc))
            }
        }
    }

    /** «Повернути» після «Переприйняти»: прийоми й брак — на місце; що встигли прийняти після — лишається. */
    fun undoReset(e: DeliveryEvent.LineReset) {
        viewModelScope.launch {
            write.withLock {
                if (dao.lineNow(e.line.id) == null) return@withLock
                e.receipts.forEach { dao.insert(it) }
                e.discrepancies.forEach { dao.insert(it) }
                dao.update(e.line)
                recount(e.line.id, e.line.adviceId)
            }
        }
    }

    /** Чи рядок закритий: не приїхало, прийнято все, або решта записана в брак. */
    private suspend fun recount(lineId: Long, adviceId: Long) {
        val l = dao.linesOf(adviceId).firstOrNull { it.id == lineId } ?: return
        val received = dao.receiptsOf(l.id).sumOf { it.qty }
        val short = dao.discrepanciesOf(l.id).filter { com.blacklaunch.intrivo.data.Discrepancy.closes(it.kind) }.sumOf { it.qty }
        // Кількість не прочитана (0), а колега чи брак уже записані — їх і вважаємо очікуваним.
        val qty = if (l.qty > 0) l.qty else received + short
        val done = l.skipped || (qty > 0 && received + short >= qty)
        dao.update(l.copy(qty = qty, received = received, done = done, confirmedAt = if (done) l.confirmedAt ?: System.currentTimeMillis() else null))
    }

    /** Скасувати один прийом (з історії рядка): одиниці віднімаються, рядок знову відкритий, якщо бракує. */
    fun deleteReceipt(line: AdviceLine, receipt: Long) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                dao.deleteReceipt(receipt)
                recount(line.id, line.adviceId)
                touch()
            }
        }
    }

    /** Вузик для CRTN у цій доставці (новий — у список). */
    fun setVsh(vsh: String) {
        val v = com.blacklaunch.intrivo.codes.Terminal.vsh(vsh)
        viewModelScope.launch {
            write.withLock {
                val d = current() ?: return@withLock
                dao.update(d.copy(vsh = v))
                if (v.isNotEmpty()) dao.putCart(com.blacklaunch.intrivo.data.Cart(v, System.currentTimeMillis()))
            }
        }
    }

    /** Прибрати вузик зі списку (вписали помилково). */
    fun forgetCart(vsh: String) {
        viewModelScope.launch { dao.deleteCart(vsh); _events.emit(DeliveryEvent.CartForgot(vsh)) }
    }

    /** «Повернути» вузик, прибраний свайпом. */
    fun restoreCart(vsh: String) {
        viewModelScope.launch { dao.putCart(com.blacklaunch.intrivo.data.Cart(vsh, System.currentTimeMillis())) }
    }

    /** Брак ([kind] SHORT, тег «ND») чи надлишок (OVER, [tag] — номер палети) — для бланка й історії. */
    fun discrepancy(line: AdviceLine, kind: Int, qty: Long, tag: String) {
        if (locked()) return
        if (qty <= 0) return
        viewModelScope.launch {
            write.withLock {
                val d = current() ?: return@withLock
                val pa = dao.adviceNow(line.adviceId)?.number.orEmpty()
                val docs = state.value?.docs.orEmpty()
                val dn = docs.filter { it.kind == com.blacklaunch.intrivo.calc.Docs.NOTE && it.dn.isNotEmpty() && (it.pa == pa || (line.sku.isNotEmpty() && it.sku == line.sku)) }
                    .map { it.dn }.distinct().joinToString(", ")
                dao.insert(
                    com.blacklaunch.intrivo.data.Discrepancy(
                        deliveryId = d.id, adviceId = line.adviceId, lineId = line.id, kind = kind, pa = pa, sku = line.sku,
                        qty = qty, tag = when (kind) { com.blacklaunch.intrivo.data.Discrepancy.SHORT -> "ND"; com.blacklaunch.intrivo.data.Discrepancy.COLLEAGUE -> ""; else -> tag.trim().take(30) }, dn = dn,
                        at = System.currentTimeMillis(),
                    ),
                )
                recount(line.id, line.adviceId)
                touch()
                if (com.blacklaunch.intrivo.data.Discrepancy.onProtocol(kind)) _events.emit(DeliveryEvent.ProtocolAdded(kind, line.sku, qty))
            }
        }
    }

    fun deleteDiscrepancy(item: com.blacklaunch.intrivo.data.Discrepancy) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                dao.deleteDiscrepancy(item.id)
                recount(item.lineId, item.adviceId)
            }
        }
    }

    /**
     * Видалити доставку: одразу ховаємо (і закриваємо, якщо відкрита), а стираємо за [UNDO_MS] — поки банер
     * «Повернути» на екрані. Програму закрили раніше — доставка лишається (краще так, ніж загубити).
     */
    fun deleteDelivery(id: Long, name: String) {
        if (id in pendingDeletes) return
        hidden.value = hidden.value + id
        if (selected.value == id) selected.value = null
        pendingDeletes[id] = viewModelScope.launch {
            kotlinx.coroutines.delay(UNDO_MS)
            pendingDeletes.remove(id)
            deleteNow(id)
            hidden.value = hidden.value - id
        }
        viewModelScope.launch { _events.emit(DeliveryEvent.DeliveryDeleted(id, name)) }
    }

    /** «Повернути»: доставка не видаляється й знову в списку. */
    fun undoDelete(id: Long) {
        pendingDeletes.remove(id)?.cancel()
        hidden.value = hidden.value - id
    }

    /** Видалити доставку цілком (з фото) — уже без «Повернути». */
    private suspend fun deleteNow(id: Long) {
        withContext(Dispatchers.IO) {
            write.withLock {
                dao.photoPathsOf(id).forEach { if (it.isNotEmpty()) File(it).delete() }
                queue.items.value.filter { it.delivery == id }.forEach { queue.remove(it.path); File(it.path).delete() }
                dao.deleteDeliveryAll(id)
                if (selected.value == id) selected.value = null
            }
            refreshRecords()
        }
    }

    /**
     * Виправлення на екрані SKU без приймання («Назад»): SKU, кількість, упаковка — у рядок; позначка «перевір»
     * знімається (людина подивилась і виправила).
     */
    fun saveEdits(line: AdviceLine, draft: LineDraft, configs: String) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                val l = dao.linesOf(line.adviceId).firstOrNull { it.id == line.id } ?: return@withLock
                val changed = draft.sku.trim() != l.sku || draft.qty != l.qty || draft.unitsPerBox != l.unitsPerBox || draft.boxesPerPallet != l.boxesPerPallet
                if (!changed) return@withLock
                val e = l.copy(
                    sku = draft.sku.trim(), qty = draft.qty, unitsPerBox = draft.unitsPerBox, boxesPerPallet = draft.boxesPerPallet,
                    perRow = draft.perRow, rows = draft.rows, configs = configs,
                )
                dao.update(e.copy(flagged = false, checked = true, done = e.skipped || (e.qty > 0 && e.received >= e.qty)))
                recount(e.id, e.adviceId)
                dao.adviceNow(e.adviceId)?.let { learn(it) }
                touch()
            }
        }
    }

    /** «Перевірено»: людина звірила рядок із фото — позначка «камера могла прочитати не так» зникає. */
    fun checked(lineId: Long) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                // Рядок — з бази, не з екрана (з 0.9.1): екран міг ще не оновитись після попереднього запису, і стара копія
                // затирала щойно збережене (палети з «Далі» губились — прийом не записувався).
                val l = dao.lineNow(lineId) ?: return@withLock
                dao.update(l.copy(flagged = false, checked = true))
            }
        }
    }

    /** «Не приїхало» / «Повернути»: SKU немає в деліверці — рядок не чекаємо; повернути — знову чекаємо. */
    fun skip(lineId: Long, on: Boolean) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                // Рядок — з бази, не з екрана (з 0.9.1): екран міг ще не оновитись після попереднього запису, і стара копія
                // затирала щойно збережене (палети з «Далі» губились — прийом не записувався).
                val l = dao.lineNow(lineId) ?: return@withLock
                // Щось уже прийнято чи записано — це не «Не приїхало», а брак (з 0.9.9.8).
                if (on && (l.received > 0 || dao.discrepanciesOf(l.id).isNotEmpty())) return@withLock
                dao.update(if (on) l.copy(skipped = true, done = true) else l.copy(skipped = false))
                if (!on) recount(l.id, l.adviceId)
                touch()
                // «Не приїхало» на останньому рядку теж закриває PA (з 0.9.9.3).
                val (pa, all) = if (on && !l.done) finished(l) else null to false
                _events.emit(DeliveryEvent.Skipped(l, on, pa, all))
            }
        }
    }

    /** «Взяти N»: кількість, у якій сходяться документи, — в «Очікується»; позначка «перевір» зникає. */
    fun takeQty(lineId: Long, qty: Long) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                // Рядок — з бази, не з екрана (з 0.9.1): екран міг ще не оновитись після попереднього запису, і стара копія
                // затирала щойно збережене (палети з «Далі» губились — прийом не записувався).
                val l = dao.lineNow(lineId) ?: return@withLock
                dao.update(l.copy(qty = qty, flagged = false, checked = true, done = l.skipped || (l.received > 0 && l.received >= qty)))
                _events.emit(DeliveryEvent.QtyTaken(l, qty))
            }
        }
    }

    /** Скасувати прийом: рядок — як був, сам прийом геть. */
    fun undoReceipt(line: AdviceLine, receipt: Long) {
        viewModelScope.launch {
            write.withLock {
                if (receipt > 0) dao.deleteReceipt(receipt)
                // Рядок — як до прийому, але те, що вже записали після (інший прийом, брак), рахуємо заново (з 0.9.1).
                dao.update(line)
                recount(line.id, line.adviceId)
            }
        }
    }

    /** Повернути рядок, як був (скасувати видалення чи підтвердження). */
    fun restore(line: AdviceLine) {
        viewModelScope.launch {
            write.withLock {
                if (dao.linesOf(line.adviceId).any { it.id == line.id }) dao.update(line) else dao.insert(line)
            }
        }
    }

    /**
     * Видалити SKU (свайп уліво чи меню рядка): одразу ховаємо, стираємо за [UNDO_MS] — поки банер «Повернути»
     * (з 0.9.9.4: разом із прийомами, тож «Повернути» вертає все як було).
     */
    fun deleteLine(line: AdviceLine) {
        if (locked()) return
        val key = "l${line.id}"
        if (key in pendingItems) return
        hiddenLines.value = hiddenLines.value + line.id
        pendingItems[key] = viewModelScope.launch {
            kotlinx.coroutines.delay(UNDO_MS)
            pendingItems.remove(key)
            write.withLock {
                dao.deleteReceiptsOf(line.id)
                dao.discrepanciesOf(line.id).forEach { dao.deleteDiscrepancy(it.id) }
                dao.delete(line)
            }
            hiddenLines.value = hiddenLines.value - line.id
        }
        viewModelScope.launch { _events.emit(DeliveryEvent.LineDeleted(line)) }
    }

    /** «Повернути» видалене SKU. */
    fun undoDeleteLine(line: AdviceLine) {
        pendingItems.remove("l${line.id}")?.cancel()
        hiddenLines.value = hiddenLines.value - line.id
    }

    /** Видалити PA свайпом (з 0.9.9.4) — як SKU: ховаємо, стираємо (з фото) за [UNDO_MS]. */
    fun deleteAdviceLater(advice: Advice) {
        if (locked()) return
        val key = "a${advice.id}"
        if (key in pendingItems) return
        hiddenAdvices.value = hiddenAdvices.value + advice.id
        pendingItems[key] = viewModelScope.launch {
            kotlinx.coroutines.delay(UNDO_MS)
            pendingItems.remove(key)
            withContext(Dispatchers.IO) {
                write.withLock {
                    dao.photosOf(advice.id).forEach { if (it.path.isNotEmpty()) File(it.path).delete() }
                    dao.deleteAdvice(advice.id)
                }
            }
            hiddenAdvices.value = hiddenAdvices.value - advice.id
        }
        viewModelScope.launch { _events.emit(DeliveryEvent.AdviceDeleted(advice)) }
    }

    fun undoDeleteAdvice(advice: Advice) {
        pendingItems.remove("a${advice.id}")?.cancel()
        hiddenAdvices.value = hiddenAdvices.value - advice.id
    }

    fun deleteAdvice(advice: Advice) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.photosOf(advice.id).forEach { if (it.path.isNotEmpty()) File(it.path).delete() }
            dao.deleteAdvice(advice.id)
        }
    }

    /**
     * Номер і вага PA. Вписав номер PA, який у доставці вже є (з 0.9.1), — це та сама PA, лише сторінку прочитано не
     * так: фото й рядки зливаються в той PA, порожня картка зникає.
     */
    fun editAdvice(advice: Advice, number: String, weightKg: Double?) {
        viewModelScope.launch {
            write.withLock {
                val n = number.trim().take(20)
                val now = dao.adviceNow(advice.id) ?: advice
                val into = if (n.isEmpty() || advice.kind != 0) null
                    else dao.advicesNow(advice.deliveryId).firstOrNull { it.kind == 0 && it.id != advice.id && it.number == n }
                if (into == null) {
                    val a = now.copy(number = n, weightKg = weightKg)
                    dao.update(a)
                    learn(a)
                    return@withLock
                }
                val intoLines = dao.linesOf(into.id)
                val fromLines = dao.linesOf(advice.id)
                val twins = mutableMapOf<Long, Long>()
                val move = mutableListOf<Long>()
                fromLines.forEach { l -> AdviceCheck.twin(l, intoLines)?.let { twins[l.id] = it.id } ?: move.add(l.id) }
                val merged = into.copy(
                    weightKg = into.weightKg ?: weightKg ?: now.weightKg,
                    pages = maxOf(into.pages, now.pages),
                    pagesSeen = (into.seen + now.seen).sorted().joinToString(","),
                    fromDocs = into.fromDocs && now.fromDocs,
                )
                dao.mergeAdvice(advice.id, merged, twins, move)
                twins.values.distinct().forEach { recount(it, into.id) }
                learn(merged)
                touch()
                _events.emit(DeliveryEvent.Merged(n, into.id, move.size))
            }
        }
    }

    /** Новий рядок у преадвайсі (вручну); повертає його, щоб одразу відкрити. */
    suspend fun addLine(advice: Advice, sku: String = ""): AdviceLine {
        val next = (dao.linesOf(advice.id).maxOfOrNull { it.lineNo } ?: 0) + 10
        val l = AdviceLine(adviceId = advice.id, sku = sku, lineNo = next, photoId = dao.photosOf(advice.id).firstOrNull()?.id ?: 0)
        return l.copy(id = dao.insert(l))
    }

    /** Рядок додали вручну й вийшли, нічого не вписавши ([sku] — що було від початку), — порожнього не лишаємо (з 0.9.9.7). */
    fun dropIfEmpty(lineId: Long, sku: String) {
        if (locked()) return
        viewModelScope.launch {
            write.withLock {
                val l = dao.lineNow(lineId) ?: return@withLock
                val blank = l.sku == sku && l.qty <= 0 && l.unitsPerBox <= 0 && l.groups.isEmpty() && !l.skipped
                if (blank && dao.receiptsOf(l.id).isEmpty() && dao.discrepanciesOf(l.id).isEmpty()) dao.delete(l)
            }
        }
    }

    /**
     * Преадвайсу нема, а деліверка (чи наклейки) є: PA з неї — номер, SKU, опис, кількість (упаковку впишеш на екрані SKU).
     * Деліверка — головна; рядки, позначені «перевір», — бо їх не звіряли з преадвайсом.
     */
    fun adviceFromDocs(pa: String) {
        viewModelScope.launch {
            write.withLock {
                val d = current() ?: return@withLock
                if (dao.advicesNow(d.id).any { it.kind == 0 && it.number == pa }) return@withLock
                val rows = Docs.adviceFrom(pa, dao.docLinesNow(d.id))
                if (rows.isEmpty()) return@withLock
                val a = Advice(deliveryId = d.id, number = pa, createdAt = System.currentTimeMillis(), fromDocs = true).let { it.copy(id = dao.insert(it)) }
                rows.forEachIndexed { i, r ->
                    // Фото й рамка — з наклейки / деліверки, з якої взято рядок: на екрані SKU видно, звідки цифра.
                    val s = r.source
                    // Рамка рядка з документа — уже вся клітинка; mark() для преадвайсу додає запас (кількість там нижче),
                    // тож наперед стискаємо, щоб підсвітка не залазила на сусідній рядок.
                    val cell = (s.boxBottom - s.boxTop) / 1.75f
                    dao.insert(
                        AdviceLine(
                            adviceId = a.id, lineNo = s.pos.takeIf { it > 0 } ?: ((i + 1) * 10), sku = r.sku, description = r.description,
                            qty = r.qty, flagged = r.qty <= 0, photoId = s.photoId,
                            boxLeft = s.boxLeft, boxTop = s.boxTop + cell * 0.15f, boxRight = s.boxRight, boxBottom = s.boxBottom - cell * 0.6f,
                        ),
                    )
                }
                _events.emit(DeliveryEvent.FromDocs(pa, rows.size))
            }
        }
    }

    /** PA вручну: створюється, лише коли номер вписано (з 0.9.9.7); такий уже є — повертаємо його, а не другий. */
    suspend fun addAdvice(number: String, weightKg: Double?): Advice = write.withLock {
        val d = openDelivery()
        val n = number.trim().take(20)
        dao.advicesNow(d.id).firstOrNull { it.kind == 0 && it.number == n && it.id !in hiddenAdvices.value }?.let { return@withLock it }
        if (d.startedAt == null) dao.update(d.copy(startedAt = System.currentTimeMillis()))
        Advice(deliveryId = d.id, number = n, weightKg = weightKg, createdAt = System.currentTimeMillis()).let { it.copy(id = dao.insert(it)) }
    }

    companion object {
        const val MAX_NAME = 40

        /** Скільки разів починати читати фото, на якому програма закривалась. */
        private const val MAX_TRIES = 2

        /** До 0.9.9.7 «Прийнято колегою» при закритті писалось трохи пізніше за сам час закриття. */
        private const val CLOSE_SLACK_MS = 5_000L
    }
}

/** Палет у рядку (для списку й пошуку). */
fun AdviceLine.totalPallets(): Long = pallets()?.totalPallets ?: 0

/** Доба в мілісекундах. */
const val DAY_MS = 24L * 60 * 60 * 1000

/** Скільки банер «… видалено · Повернути» на екрані. */
const val DELETE_UNDO_MS = 8_000L

/** Скільки чекати «Повернути», перш ніж справді видалити доставку (трохи довше, ніж банер). */
private const val UNDO_MS = DELETE_UNDO_MS + 500L
