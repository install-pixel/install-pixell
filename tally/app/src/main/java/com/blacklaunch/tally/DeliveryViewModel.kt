package com.blacklaunch.tally

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blacklaunch.tally.calc.Deliveries
import com.blacklaunch.tally.data.Advice
import com.blacklaunch.tally.data.AdviceLine
import com.blacklaunch.tally.data.AdvicePhoto
import com.blacklaunch.tally.data.Delivery
import com.blacklaunch.tally.data.SkuWeight
import com.blacklaunch.tally.data.TapeDatabase
import com.blacklaunch.tally.data.TapeEntry
import com.blacklaunch.tally.scan.AdviceReader
import com.blacklaunch.tally.scan.AdviceScan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Відкрита доставка з усім, що в ній є. */
data class DeliveryState(
    val delivery: Delivery,
    val advices: List<Advice>,
    val lines: List<AdviceLine>,
    val photos: List<AdvicePhoto>,
    val weights: Map<String, Double>,
)

sealed interface DeliveryEvent {
    /** Сторінку прочитано: який PA, скільки нових рядків, яка сторінка з яких, скільки рядків варто перевірити. */
    data class Read(val number: String, val added: Int, val page: Int?, val pages: Int?, val suspicious: Int) : DeliveryEvent
    data object ReadFailed : DeliveryEvent
    data class Received(val before: AdviceLine, val amount: Long) : DeliveryEvent
    data class LineDeleted(val line: AdviceLine) : DeliveryEvent
    data class Closed(val pallets: Long) : DeliveryEvent
}

/**
 * Доставка: фото преадвайсів → картки з рядками, галочки «готово», прийняте для міксів, підсумки. Сторінки одного
 * преадвайсу (той самий номер) збираються в одну картку, навіть якщо сфотографовані не підряд.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class DeliveryViewModel(app: Application) : AndroidViewModel(app) {
    private val db = TapeDatabase.get(app)
    private val dao = db.delivery()
    private val tape = db.tape()
    private val photosDir = File(app.filesDir, "advice").apply { mkdirs() }
    private val write = Mutex()

    val state: StateFlow<DeliveryState?> = dao.open().flatMapLatest { d ->
        if (d == null) flowOf(null) else combine(dao.advices(d.id), dao.lines(d.id), dao.photos(d.id), dao.weights()) { a, l, p, w ->
            DeliveryState(d, a, l, p, w.associate { it.sku to it.kgPerUnit })
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Скільки фото зараз читається (показуємо «Читаю…»). */
    var reading by mutableIntStateOf(0); private set

    private val _events = MutableSharedFlow<DeliveryEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<DeliveryEvent> = _events

    init {
        // Закриті доставки (і фото) — 30 днів, як стрічка.
        viewModelScope.launch(Dispatchers.IO) {
            val before = System.currentTimeMillis() - TallyViewModel.KEEP_DAYS * TallyViewModel.DAY_MS
            dao.oldPhotoPaths(before).forEach { File(it).delete() }
            dao.deleteOlderThan(before)
        }
    }

    /** Новий файл для фото сторінки. */
    fun newPhotoFile(): File = File(photosDir, "pa_${System.currentTimeMillis()}_${(0..999).random()}.jpg")

    /** Сфотографували сторінку — читаємо й кладемо в доставку. */
    fun read(file: File) {
        reading++
        viewModelScope.launch {
            try {
                val scan = runCatching { AdviceReader.read(file) }.getOrNull()
                if (scan == null) {
                    file.delete()
                    _events.emit(DeliveryEvent.ReadFailed)
                } else add(scan, file)
            } finally {
                reading--
            }
        }
    }

    /** Фото з галереї — копія в пам'ять програми, далі як зі своєї камери. */
    fun import(uris: List<Uri>) {
        val resolver = getApplication<Application>().contentResolver
        viewModelScope.launch {
            uris.forEach { uri ->
                val file = newPhotoFile()
                val ok = withContext(Dispatchers.IO) {
                    runCatching { resolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } } }.isSuccess
                }
                if (ok) read(file) else _events.emit(DeliveryEvent.ReadFailed)
            }
        }
    }

    private suspend fun openDelivery(): Delivery =
        dao.openNow() ?: Delivery(createdAt = System.currentTimeMillis()).let { it.copy(id = dao.insert(it)) }

    private suspend fun add(scan: AdviceScan, file: File) = write.withLock {
        val delivery = openDelivery()
        val now = System.currentTimeMillis()
        val number = scan.number.orEmpty()
        // Та сама сторінка того самого PA вже є — нова картка не потрібна, лише доповнюємо.
        val existing = if (number.isEmpty()) null else dao.advicesNow(delivery.id).firstOrNull { it.number == number }
        var advice = existing ?: Advice(deliveryId = delivery.id, number = number, createdAt = now).let { it.copy(id = dao.insert(it)) }
        val seen = advice.seen + listOfNotNull(scan.page)
        advice = advice.copy(
            weightKg = advice.weightKg ?: scan.weightKg,
            pages = maxOf(advice.pages, scan.pages ?: 0),
            pagesSeen = seen.sorted().joinToString(","),
        )
        dao.update(advice)
        dao.insert(AdvicePhoto(adviceId = advice.id, page = scan.page ?: 0, path = file.path))

        // Рядки, які вже є (той самий номер рядка чи SKU з кількістю), не чіпаємо — там можуть бути виправлення.
        val have = dao.linesOf(advice.id)
        var added = 0
        scan.lines.forEach { s ->
            val dup = have.any { h -> (s.lineNo > 0 && h.lineNo == s.lineNo) || (s.sku.isNotEmpty() && h.sku == s.sku && h.qty == s.qty) }
            if (!dup) {
                dao.insert(
                    AdviceLine(
                        adviceId = advice.id, lineNo = s.lineNo, sku = s.sku, description = s.description, qty = s.qty,
                        unitsPerBox = s.unitsPerBox, boxesPerPallet = s.boxesPerPallet, eachesPerPallet = s.eachesPerPallet ?: 0,
                        flagged = s.suspicious || s.placeholder,
                    ),
                )
                added++
            }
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

    fun toggleDone(line: AdviceLine) {
        viewModelScope.launch { dao.update(line.copy(done = !line.done)) }
    }

    /** Рядок виправили вручну — позначка «перевір» знімається. */
    fun saveLine(line: AdviceLine) {
        viewModelScope.launch {
            write.withLock {
                dao.update(line.copy(flagged = false))
                state.value?.advices?.firstOrNull { it.id == line.adviceId }?.let { learn(it) }
            }
        }
    }

    /** Прийняли ще [amount] (мікс): додаємо; набралось рівно скільки треба — рядок готовий сам. */
    fun addReceived(line: AdviceLine, amount: Long) {
        if (amount == 0L) return
        val total = (line.received + amount).coerceIn(0, 99_999_999)
        viewModelScope.launch {
            dao.update(line.copy(received = total, done = line.done || (line.qty > 0 && total == line.qty)))
            _events.emit(DeliveryEvent.Received(line, amount))
        }
    }

    /** Повернути рядок, як був (скасувати прийняте чи видалення). */
    fun restore(line: AdviceLine) {
        viewModelScope.launch {
            if (dao.linesOf(line.adviceId).any { it.id == line.id }) dao.update(line) else dao.insert(line)
        }
    }

    fun deleteLine(line: AdviceLine) {
        viewModelScope.launch {
            dao.delete(line)
            _events.emit(DeliveryEvent.LineDeleted(line))
        }
    }

    fun deleteAdvice(advice: Advice) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.photosOf(advice.id).forEach { File(it.path).delete() }
            dao.deleteAdvice(advice.id)
        }
    }

    fun editAdvice(advice: Advice, number: String, weightKg: Double?) {
        viewModelScope.launch {
            write.withLock {
                val a = advice.copy(number = number.trim().take(20), weightKg = weightKg)
                dao.update(a)
                learn(a)
            }
        }
    }

    /** Новий рядок у преадвайсі (вручну); повертає його, щоб одразу відкрити. */
    suspend fun addLine(advice: Advice): AdviceLine {
        val next = (dao.linesOf(advice.id).maxOfOrNull { it.lineNo } ?: 0) + 10
        val l = AdviceLine(adviceId = advice.id, lineNo = next)
        return l.copy(id = dao.insert(l))
    }

    /** Преадвайс без фото — вручну (камера не впоралась чи паперу немає). */
    suspend fun addManual(): AdviceLine = write.withLock {
        val d = openDelivery()
        val a = Advice(deliveryId = d.id, number = "", createdAt = System.currentTimeMillis()).let { it.copy(id = dao.insert(it)) }
        addLine(a)
    }

    /** Закрити доставку: підсумок — рядком у стрічку, наступне фото почне нову. */
    fun close() {
        val s = state.value ?: return
        viewModelScope.launch {
            val st = Deliveries.stats(s.advices, s.lines)
            val now = System.currentTimeMillis()
            val kg = st.weightKg?.let { "%.1f".format(java.util.Locale.ROOT, it) }.orEmpty()
            tape.insert(
                TapeEntry(
                    createdAt = now, chain = now, kind = TapeEntry.KIND_DELIVERY, expr = "", result = st.pallets.toString(),
                    data = listOf(st.advices, st.lines, st.pallets, st.boxes, kg).joinToString(";"),
                ),
            )
            dao.update(s.delivery.copy(closedAt = now))
            _events.emit(DeliveryEvent.Closed(st.pallets))
        }
    }
}

/** Поля підсумку доставки в стрічці. */
data class DeliveryData(val advices: Int, val lines: Int, val pallets: Long, val boxes: Long, val kg: Double?)

fun TapeEntry.delivery(): DeliveryData? {
    if (kind != TapeEntry.KIND_DELIVERY) return null
    val p = data.split(';')
    if (p.size < 5) return null
    return DeliveryData(p[0].toIntOrNull() ?: 0, p[1].toIntOrNull() ?: 0, p[2].toLongOrNull() ?: 0, p[3].toLongOrNull() ?: 0, p[4].toDoubleOrNull())
}
