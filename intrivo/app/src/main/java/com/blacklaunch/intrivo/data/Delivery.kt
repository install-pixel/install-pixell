package com.blacklaunch.intrivo.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Доставка: преадвайси, які рахуються разом. Відкрита — одна; «Завершити доставку» ставить [closedAt], доставка йде
 * в історію. [name] — «10.12 · REC 154» або своя назва; [ramp] —
 * номер рампи (0 — не вибрано). [startedAt] — коли пішов час (після фото преадвайсів); null — ще не почалась.
 */
@Entity(tableName = "delivery")
data class Delivery(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val closedAt: Long? = null,
    @ColumnInfo(defaultValue = "") val name: String = "",
    @ColumnInfo(defaultValue = "0") val ramp: Int = 0,
    val startedAt: Long? = null,
    /** Скільки часу не рахувати (ніч між змінами, коли доставка лишилась відкритою). */
    @ColumnInfo(defaultValue = "0") val pausedMs: Long = 0,
    /** Остання дія в доставці — щоб знати, що зміна скінчилась, а доставку не закрили. */
    val lastActiveAt: Long? = null,
    /** Як приймали останнє SKU: true — «Уже на палетах», false — «Розкласти». Нове SKU бере те саме. */
    @ColumnInfo(defaultValue = "0") val onPallets: Boolean = false,
    /** Вузик, на який зараз кладемо CRTN (з 0.6); міняєш — коли повний. */
    @ColumnInfo(defaultValue = "") val vsh: String = "",
)

/** Преадвайс у доставці: номер, вага з шапки, скільки сторінок має й які вже сфотографовані («1,2»). */
@Entity(tableName = "advice", indices = [Index("deliveryId")])
data class Advice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deliveryId: Long,
    val number: String,
    val weightKg: Double? = null,
    /** Сторінок разом (з «page 1 / 3»); 0 — невідомо. */
    val pages: Int = 0,
    val pagesSeen: String = "",
    val createdAt: Long,
    /** 0 — преадвайс; 1 — фото, що не преадвайс (наклейка палети, деліверка): поки лише зберігаємо, читання — з 0.4. */
    @ColumnInfo(defaultValue = "0") val kind: Int = 0,
    /** PA створено з деліверки / наклейок (з 0.4.1): справжній преадвайс того самого номера оновить його рядки. */
    @ColumnInfo(defaultValue = "0") val fromDocs: Boolean = false,
) {
    val seen: Set<Int> get() = pagesSeen.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()

    /** Усі сторінки на місці (або сторінка одна / невідомо скільки). */
    val complete: Boolean get() = pages <= 1 || seen.size >= pages
}

/** Рядок преадвайсу (одне SKU): що прийшло, упаковка, скільки вже прийнято, чи готово. */
@Entity(tableName = "advice_line", indices = [Index("adviceId")])
data class AdviceLine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val adviceId: Long,
    val lineNo: Int = 0,
    val sku: String = "",
    val description: String = "",
    val qty: Long = 0,
    val unitsPerBox: Long = 0,
    val boxesPerPallet: Long = 0,
    /** «Eaches per Pallet» з преадвайсу (перевірка); 0 — немає. */
    val eachesPerPallet: Long = 0,
    /** Скільки вже прийнято (за всі рази); лишилось — [qty] мінус це. */
    val received: Long = 0,
    val done: Boolean = false,
    /** Камера могла прочитати не так — показуємо позначку, поки рядок не виправлять. */
    val flagged: Boolean = false,
    /** Коробки на палеті вписані «у ряду × рядів» (0 — одним числом). */
    @ColumnInfo(defaultValue = "0") val perRow: Long = 0,
    @ColumnInfo(defaultValue = "0") val rows: Long = 0,
    /** Фото сторінки, де цей рядок, і де він на ній (частки ширини й висоти, 0..1); 0 — невідомо. */
    @ColumnInfo(defaultValue = "0") val photoId: Long = 0,
    @ColumnInfo(defaultValue = "0") val boxLeft: Float = 0f,
    @ColumnInfo(defaultValue = "0") val boxTop: Float = 0f,
    @ColumnInfo(defaultValue = "0") val boxRight: Float = 0f,
    @ColumnInfo(defaultValue = "0") val boxBottom: Float = 0f,
    /** Коли розрахунок підтвердили. */
    val confirmedAt: Long? = null,
    /** Коли взялися за це SKU (перша дія) — час SKU триває до першої дії над наступним. */
    val startedAt: Long? = null,
    /** Палети різного розміру: «51x45;20x30;1x15» (палет × одиниць). Порожньо — як рахує калькулятор. */
    @ColumnInfo(defaultValue = "") val groups: String = "",
    /** Як приймаємо: 0 — ще не вибрано (як остання в доставці), 1 — «Розкласти», 2 — «Уже на палетах». */
    @ColumnInfo(defaultValue = "0") val mode: Int = 0,
    /** Куди йде те, що приймаємо зараз: true — на вузик (CRTN), false — палета (ONEWAY). */
    @ColumnInfo(defaultValue = "0") val cart: Boolean = false,
    /** «Не приїхало» (з 0.5): SKU немає в деліверці — рядок не чекаємо ([done] = true); можна повернути. */
    @ColumnInfo(defaultValue = "0") val skipped: Boolean = false,
    /** Усі pack-config рядка (з 0.6): «40,30,1200;99999,1,99999» (коробок, одиниць, на палеті); порожньо — один. */
    @ColumnInfo(defaultValue = "") val configs: String = "",
    /** Людина подивилась і виправила / підтвердила (з 0.8): звірка з документами більше не червона. */
    @ColumnInfo(defaultValue = "0") val checked: Boolean = false,
    /** Дата партії «ДДММРРРР» (з 0.8): вписана раз — та сама для наступних прийомів цього рядка. */
    @ColumnInfo(defaultValue = "") val date: String = "",
    /** «NEW PRODUCT» у преадвайсі (з 0.9): картку товару заповнюють в INTAKE. */
    @ColumnInfo(defaultValue = "0") val newProduct: Boolean = false,
) {
    val hasBox: Boolean get() = photoId > 0 && boxRight > boxLeft && boxBottom > boxTop
}

/**
 * Один прийом SKU («SKU прийнято» на екрані кодів): скільки одиниць, на скількох палетах чи вузиках і коли. Звідси —
 * зміни за фактом (що прийнято в межах зміни), палети ONEWAY і вузики CRTN окремо.
 */
@Entity(tableName = "receipt", indices = [Index("deliveryId"), Index("lineId")])
data class Receipt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deliveryId: Long,
    val lineId: Long,
    val at: Long,
    val qty: Long,
    val pallets: Int,
    val cart: Boolean,
    /** Як прийнято (з 0.6): групи «палет × по скільки» («2x60;1x30»), одиниць у коробці, вузик (WSH…) для CRTN. */
    @ColumnInfo(defaultValue = "") val groups: String = "",
    @ColumnInfo(defaultValue = "0") val unitsPerBox: Long = 0,
    @ColumnInfo(defaultValue = "") val vsh: String = "",
)

/** SKU, яке приймали з датою (з 0.8): наступного разу дата ввімкнена сама (саму дату не пам'ятаємо). */
@Entity(tableName = "sku_date")
data class SkuDate(
    @PrimaryKey val sku: String,
    val at: Long,
)

/** Вузик, який уже використовували (з 0.6): так збирається список справжніх номерів. */
@Entity(tableName = "cart")
data class Cart(
    @PrimaryKey val vsh: String,
    val usedAt: Long,
)

/**
 * Брак (kind 1) чи надлишок (2) — лише для паперового бланка «Protokół niezgodności» й історії; у систему термінала
 * не йде. [tag] — для браку «ND», для надлишку — номер палети, який людина вписала сама. [dn] — номер деліверки, якщо
 * вона була серед фото.
 */
@Entity(tableName = "discrepancy", indices = [Index("deliveryId"), Index("lineId")])
data class Discrepancy(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deliveryId: Long,
    val adviceId: Long,
    val lineId: Long,
    val kind: Int,
    val pa: String,
    val sku: String,
    val qty: Long,
    val tag: String,
    val dn: String,
    val at: Long,
) {
    companion object {
        const val SHORT = 1
        const val OVER = 2

        /** «Прийнято колегою» (з 0.7): закриває рядок, як брак, але не в бланк і не в термінал. */
        const val COLLEAGUE = 3

        /** Чи запис закриває решту рядка (брак, колега). */
        fun closes(kind: Int) = kind == SHORT || kind == COLLEAGUE

        /** Для бланка — лише брак і надлишок. */
        fun onProtocol(kind: Int) = kind == SHORT || kind == OVER
    }
}

/**
 * Рядок іншого документа доставки (з 0.4): наклейка палети (kind 1), деліверка (2) чи TAG термінала (3). Одне фото —
 * кілька рядків; [hu] — HU ID наклейки (одна палета) чи TAG ID. Фото лежить у «Інших фото» ([photoId]).
 */
@Entity(tableName = "doc_line", indices = [Index("deliveryId"), Index("photoId")])
data class DocLine(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deliveryId: Long,
    val photoId: Long,
    val kind: Int,
    val dn: String = "",
    val hu: String = "",
    val page: Int = 0,
    val pos: Int = 0,
    val pa: String = "",
    val sku: String = "",
    val description: String = "",
    val qty: Long = 0,
    val cart: Boolean = false,
    val at: Long,
    /** Де рядок на фото (частки 0..1; з 0.4.1): щоб підсвітити його на наклейці / деліверці. */
    @ColumnInfo(defaultValue = "0") val boxLeft: Float = 0f,
    @ColumnInfo(defaultValue = "0") val boxTop: Float = 0f,
    @ColumnInfo(defaultValue = "0") val boxRight: Float = 0f,
    @ColumnInfo(defaultValue = "0") val boxBottom: Float = 0f,
    /** Скільки сторінок у деліверці («Page 1 of 2»); 0 — не видно (з 0.5). */
    @ColumnInfo(defaultValue = "0") val pages: Int = 0,
)

/** Фото сторінки преадвайсу (файл у пам'яті програми). */
@Entity(tableName = "advice_photo", indices = [Index("adviceId")])
data class AdvicePhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val adviceId: Long,
    val page: Int = 0,
    val path: String,
)

/** Довідник, що вчиться: вага однієї одиниці SKU (з преадвайсів, де її можна вивести). */
@Entity(tableName = "sku_weight")
data class SkuWeight(
    @PrimaryKey val sku: String,
    val kgPerUnit: Double,
    val updatedAt: Long,
)

@Dao
interface DeliveryDao {
    @Query("SELECT * FROM delivery WHERE closedAt IS NULL ORDER BY id DESC LIMIT 1")
    fun open(): Flow<Delivery?>

    @Query("SELECT * FROM delivery WHERE closedAt IS NULL ORDER BY id DESC LIMIT 1")
    suspend fun openNow(): Delivery?

    @Insert
    suspend fun insert(d: Delivery): Long

    @Query("SELECT * FROM delivery WHERE id = :id")
    fun byId(id: Long): Flow<Delivery?>

    @Query("SELECT * FROM delivery WHERE closedAt IS NOT NULL ORDER BY closedAt DESC")
    fun closed(): Flow<List<Delivery>>

    @Query("SELECT * FROM delivery WHERE closedAt IS NOT NULL")
    suspend fun closedNow(): List<Delivery>

    @Query("SELECT * FROM receipt WHERE deliveryId IN (:deliveries)")
    suspend fun receiptsOfDeliveries(deliveries: List<Long>): List<Receipt>

    @Query("SELECT * FROM discrepancy WHERE deliveryId IN (:deliveries)")
    suspend fun discrepanciesOfDeliveries(deliveries: List<Long>): List<Discrepancy>

    @Query("SELECT * FROM delivery")
    fun allDeliveries(): Flow<List<Delivery>>

    @Query("SELECT * FROM delivery WHERE closedAt IS NOT NULL AND closedAt < :before")
    suspend fun closedBefore(before: Long): List<Delivery>

    @Query("SELECT * FROM delivery WHERE startedAt IS NOT NULL AND startedAt >= :from AND startedAt < :to")
    suspend fun startedBetween(from: Long, to: Long): List<Delivery>

    @Query("DELETE FROM delivery WHERE id = :id")
    suspend fun deleteDelivery(id: Long)

    @Query("SELECT * FROM advice WHERE id = :id")
    suspend fun adviceNow(id: Long): Advice?

    @Query("SELECT * FROM advice")
    fun allAdvices(): Flow<List<Advice>>

    @Query("SELECT * FROM advice_line")
    fun allLines(): Flow<List<AdviceLine>>

    @Query("SELECT advice_line.* FROM advice_line JOIN advice ON advice.id = advice_line.adviceId WHERE advice.deliveryId IN (:deliveries)")
    suspend fun linesOfDeliveries(deliveries: List<Long>): List<AdviceLine>

    @Query("SELECT * FROM advice WHERE deliveryId IN (:deliveries)")
    suspend fun advicesOfDeliveries(deliveries: List<Long>): List<Advice>

    @Query("SELECT path FROM advice_photo")
    suspend fun allPhotoPaths(): List<String>

    /** Фото закритих доставок, старших за [before], — лише файли (числа лишаються). */
    @Query("SELECT advice_photo.path FROM advice_photo JOIN advice ON advice.id = advice_photo.adviceId JOIN delivery ON delivery.id = advice.deliveryId WHERE delivery.closedAt IS NOT NULL AND delivery.closedAt < :before AND advice_photo.path != ''")
    suspend fun photoPathsClosedBefore(before: Long): List<String>

    @Query("UPDATE advice_photo SET path = '' WHERE adviceId IN (SELECT advice.id FROM advice JOIN delivery ON delivery.id = advice.deliveryId WHERE delivery.closedAt IS NOT NULL AND delivery.closedAt < :before)")
    suspend fun forgetPhotosClosedBefore(before: Long)

    @Update
    suspend fun update(d: Delivery)

    @Query("SELECT * FROM advice WHERE deliveryId = :delivery ORDER BY createdAt ASC, id ASC")
    fun advices(delivery: Long): Flow<List<Advice>>

    @Query("SELECT * FROM advice WHERE deliveryId = :delivery ORDER BY createdAt ASC, id ASC")
    suspend fun advicesNow(delivery: Long): List<Advice>

    @Query("SELECT advice_line.* FROM advice_line JOIN advice ON advice.id = advice_line.adviceId WHERE advice.deliveryId = :delivery ORDER BY advice_line.lineNo ASC, advice_line.id ASC")
    fun lines(delivery: Long): Flow<List<AdviceLine>>

    @Query("SELECT * FROM advice_line WHERE adviceId = :advice ORDER BY lineNo ASC, id ASC")
    suspend fun linesOf(advice: Long): List<AdviceLine>

    @Query("SELECT advice_photo.* FROM advice_photo JOIN advice ON advice.id = advice_photo.adviceId WHERE advice.deliveryId = :delivery ORDER BY advice_photo.page ASC, advice_photo.id ASC")
    fun photos(delivery: Long): Flow<List<AdvicePhoto>>

    @Insert
    suspend fun insert(a: Advice): Long

    @Update
    suspend fun update(a: Advice)

    @Insert
    suspend fun insert(l: AdviceLine): Long

    @Update
    suspend fun update(l: AdviceLine)

    @Delete
    suspend fun delete(l: AdviceLine)

    @Insert
    suspend fun insert(p: AdvicePhoto): Long

    @Query("SELECT * FROM advice_photo WHERE adviceId = :advice")
    suspend fun photosOf(advice: Long): List<AdvicePhoto>

    @Query("DELETE FROM advice_photo WHERE id = :photo")
    suspend fun deletePhoto(photo: Long)

    @Query("SELECT COUNT(*) FROM advice_line WHERE photoId = :photo")
    suspend fun linesOnPhoto(photo: Long): Int

    @Query("SELECT * FROM doc_line WHERE photoId = :photo")
    suspend fun docLinesOf(photo: Long): List<DocLine>

    @Query("DELETE FROM doc_line WHERE photoId = :photo")
    suspend fun deleteDocLinesOf(photo: Long)

    /** Номер PA в рядках документів (виправити; `Docs.DISMISSED` — прибрати з «На перевірку»). */
    @Query("UPDATE doc_line SET pa = :pa WHERE id IN (:ids)")
    suspend fun setDocPa(ids: List<Long>, pa: String)

    @Query("DELETE FROM advice_photo WHERE adviceId = :advice")
    suspend fun deletePhotos(advice: Long)

    @Query("DELETE FROM advice_line WHERE adviceId = :advice")
    suspend fun deleteLines(advice: Long)

    @Query("DELETE FROM advice WHERE id = :advice")
    suspend fun deleteAdviceRow(advice: Long)

    @Query("DELETE FROM doc_line WHERE photoId IN (SELECT id FROM advice_photo WHERE adviceId = :advice)")
    suspend fun deleteDocLinesOfAdvice(advice: Long)

    @Insert
    suspend fun insert(lines: List<DocLine>)

    @Query("SELECT * FROM doc_line WHERE deliveryId = :delivery ORDER BY at ASC, id ASC")
    fun docLines(delivery: Long): Flow<List<DocLine>>

    @Query("SELECT * FROM doc_line WHERE deliveryId = :delivery ORDER BY at ASC, id ASC")
    suspend fun docLinesNow(delivery: Long): List<DocLine>

    @Query("DELETE FROM doc_line WHERE deliveryId IN (SELECT id FROM delivery WHERE closedAt IS NOT NULL AND closedAt < :before)")
    suspend fun deleteOldDocLines(before: Long)

    @Query("DELETE FROM receipt WHERE lineId IN (SELECT id FROM advice_line WHERE adviceId = :advice)")
    suspend fun deleteReceiptsOfAdvice(advice: Long)

    @Transaction
    suspend fun deleteAdvice(advice: Long) {
        deleteReceiptsOfAdvice(advice)
        deleteDiscrepanciesOfAdvice(advice)
        deleteDocLinesOfAdvice(advice)
        deletePhotos(advice)
        deleteLines(advice)
        deleteAdviceRow(advice)
    }

    // ——— Злиття двох карток PA (з 0.9.1) ———

    @Query("UPDATE advice_photo SET adviceId = :to WHERE adviceId = :from")
    suspend fun movePhotos(from: Long, to: Long)

    @Query("UPDATE advice_line SET adviceId = :to WHERE id = :line")
    suspend fun moveLine(line: Long, to: Long)

    @Query("UPDATE receipt SET lineId = :to WHERE lineId = :from")
    suspend fun moveReceipts(from: Long, to: Long)

    @Query("UPDATE discrepancy SET lineId = :toLine WHERE lineId = :from")
    suspend fun moveLineDiscrepancies(from: Long, toLine: Long)

    @Query("UPDATE discrepancy SET adviceId = :to, pa = :pa WHERE adviceId = :from")
    suspend fun moveDiscrepancies(from: Long, to: Long, pa: String)

    /**
     * Картку [from] — у [into]: фото й рядки переходять; рядок, що вже є в [into] ([twins]: рядок [from] → рядок
     * [into]), не дублюється — його прийоми й брак переходять на той рядок. Порожня картка [from] зникає.
     */
    @Transaction
    suspend fun mergeAdvice(from: Long, into: Advice, twins: Map<Long, Long>, move: List<Long>) {
        movePhotos(from, into.id)
        twins.forEach { (line, target) ->
            moveReceipts(line, target)
            moveLineDiscrepancies(line, target)
        }
        move.forEach { moveLine(it, into.id) }
        moveDiscrepancies(from, into.id, into.number)
        twins.keys.forEach { deleteLineRow(it) }
        deleteAdviceRow(from)
        update(into)
    }

    @Query("DELETE FROM advice_line WHERE id = :line")
    suspend fun deleteLineRow(line: Long)

    @Insert
    suspend fun insert(r: Receipt): Long

    @Query("DELETE FROM receipt WHERE id = :id")
    suspend fun deleteReceipt(id: Long)

    @Query("DELETE FROM receipt WHERE lineId = :line")
    suspend fun deleteReceiptsOf(line: Long)

    @Query("SELECT * FROM receipt")
    fun allReceipts(): Flow<List<Receipt>>

    @Query("SELECT * FROM discrepancy")
    fun allDiscrepancies(): Flow<List<Discrepancy>>

    @Query("SELECT * FROM receipt WHERE deliveryId = :delivery ORDER BY at ASC")
    fun receipts(delivery: Long): Flow<List<Receipt>>

    @Query("SELECT * FROM delivery WHERE id = :id")
    suspend fun deliveryNow(id: Long): Delivery?

    @Query("SELECT * FROM receipt WHERE lineId = :line ORDER BY at ASC")
    suspend fun receiptsOf(line: Long): List<Receipt>

    @Query("SELECT * FROM cart ORDER BY usedAt DESC")
    fun carts(): Flow<List<Cart>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCart(c: Cart)

    @Query("DELETE FROM cart WHERE vsh = :vsh")
    suspend fun deleteCart(vsh: String)

    @Insert
    suspend fun insert(d: Discrepancy): Long

    @Query("DELETE FROM discrepancy WHERE id = :id")
    suspend fun deleteDiscrepancy(id: Long)

    @Query("SELECT * FROM discrepancy WHERE deliveryId = :delivery ORDER BY at ASC, id ASC")
    fun discrepancies(delivery: Long): Flow<List<Discrepancy>>

    @Query("SELECT * FROM discrepancy WHERE lineId = :line")
    suspend fun discrepanciesOf(line: Long): List<Discrepancy>

    @Query("DELETE FROM discrepancy WHERE lineId = :line")
    suspend fun deleteDiscrepanciesOf(line: Long)

    @Query("DELETE FROM discrepancy WHERE adviceId = :advice")
    suspend fun deleteDiscrepanciesOfAdvice(advice: Long)

    @Query("DELETE FROM discrepancy WHERE deliveryId IN (SELECT id FROM delivery WHERE closedAt IS NOT NULL AND closedAt < :before)")
    suspend fun deleteOldDiscrepancies(before: Long)

    @Query("DELETE FROM receipt WHERE deliveryId = :delivery")
    suspend fun deleteReceiptsOfDelivery(delivery: Long)

    @Query("DELETE FROM doc_line WHERE deliveryId = :delivery")
    suspend fun deleteDocLinesOfDelivery(delivery: Long)

    @Query("DELETE FROM discrepancy WHERE deliveryId = :delivery")
    suspend fun deleteDiscrepanciesOfDelivery(delivery: Long)

    /** Видалити доставку цілком (з PA, рядками, прийомами, фото-рядками); файли фото видаляє той, хто кличе. */
    @Transaction
    suspend fun deleteDeliveryAll(delivery: Long) {
        deleteReceiptsOfDelivery(delivery)
        deleteDocLinesOfDelivery(delivery)
        deleteDiscrepanciesOfDelivery(delivery)
        for (a in advicesNow(delivery)) {
            deletePhotos(a.id)
            deleteLines(a.id)
            deleteAdviceRow(a.id)
        }
        deleteDelivery(delivery)
    }

    @Query("SELECT advice_photo.path FROM advice_photo JOIN advice ON advice.id = advice_photo.adviceId WHERE advice.deliveryId = :delivery")
    suspend fun photoPathsOf(delivery: Long): List<String>

    @Query("SELECT * FROM advice_line WHERE id = :id")
    suspend fun lineNow(id: Long): AdviceLine?

    @Query("SELECT sku FROM sku_date")
    fun skuDates(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSkuDate(d: SkuDate)

    @Query("SELECT * FROM sku_weight")
    fun weights(): Flow<List<SkuWeight>>

    @Query("SELECT * FROM sku_weight")
    suspend fun weightsNow(): List<SkuWeight>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putWeight(w: SkuWeight)

    /** Закриті доставки, старші за [before], — разом із PA, рядками й фото (файли видаляє той, хто кличе). */
    @Query("SELECT advice_photo.path FROM advice_photo JOIN advice ON advice.id = advice_photo.adviceId JOIN delivery ON delivery.id = advice.deliveryId WHERE delivery.closedAt IS NOT NULL AND delivery.closedAt < :before")
    suspend fun oldPhotoPaths(before: Long): List<String>

    @Query("DELETE FROM advice_photo WHERE adviceId IN (SELECT advice.id FROM advice JOIN delivery ON delivery.id = advice.deliveryId WHERE delivery.closedAt IS NOT NULL AND delivery.closedAt < :before)")
    suspend fun deleteOldPhotos(before: Long)

    @Query("DELETE FROM advice_line WHERE adviceId IN (SELECT advice.id FROM advice JOIN delivery ON delivery.id = advice.deliveryId WHERE delivery.closedAt IS NOT NULL AND delivery.closedAt < :before)")
    suspend fun deleteOldLines(before: Long)

    @Query("DELETE FROM receipt WHERE deliveryId IN (SELECT id FROM delivery WHERE closedAt IS NOT NULL AND closedAt < :before)")
    suspend fun deleteOldReceipts(before: Long)

    @Query("DELETE FROM advice WHERE deliveryId IN (SELECT id FROM delivery WHERE closedAt IS NOT NULL AND closedAt < :before)")
    suspend fun deleteOldAdvices(before: Long)

    @Query("DELETE FROM delivery WHERE closedAt IS NOT NULL AND closedAt < :before")
    suspend fun deleteOldDeliveries(before: Long)

    @Transaction
    suspend fun deleteOlderThan(before: Long) {
        deleteOldPhotos(before)
        deleteOldLines(before)
        deleteOldReceipts(before)
        deleteOldDiscrepancies(before)
        deleteOldDocLines(before)
        deleteOldAdvices(before)
        deleteOldDeliveries(before)
    }
}
