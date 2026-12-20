package com.blacklaunch.intrivo.intake

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blacklaunch.intrivo.intake.data.CardDatabase
import com.blacklaunch.intrivo.intake.data.ProductCard
import com.blacklaunch.intrivo.intake.pack.ADR_HEIGHT_MM
import com.blacklaunch.intrivo.intake.pack.BoxSize
import com.blacklaunch.intrivo.intake.pack.Fit
import com.blacklaunch.intrivo.intake.pack.Layout
import com.blacklaunch.intrivo.intake.pack.LayoutCheck
import com.blacklaunch.intrivo.intake.pack.Limit
import com.blacklaunch.intrivo.intake.pack.Num
import com.blacklaunch.intrivo.intake.pack.Orient
import com.blacklaunch.intrivo.intake.pack.Packer
import com.blacklaunch.intrivo.intake.pack.PALLET_L
import com.blacklaunch.intrivo.intake.pack.PALLET_W
import com.blacklaunch.intrivo.intake.pack.Placed
import com.blacklaunch.intrivo.intake.pack.Stack
import com.blacklaunch.intrivo.intake.pack.Stacking
import com.blacklaunch.intrivo.intake.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Що сказати користувачу сповіщенням угорі. */
sealed interface UiEvent {
    /** Збережено (нова картка чи [updated] — оновлено наявну); поля вже чисті. */
    data class Saved(val card: ProductCard, val updated: Boolean) : UiEvent
    /** Точно така сама картка вже є — нічого не дописано. */
    data class AlreadySaved(val card: ProductCard) : UiEvent
    /** Цей SKU вже є з іншими даними — спитати: оновити ту картку? */
    data class SkuExists(val card: ProductCard) : UiEvent
    /** Картку відкрито для редагування / як зразок нової. */
    data class Editing(val card: ProductCard) : UiEvent
    data class Template(val card: ProductCard) : UiEvent
    /** Коробку відпустили там, де їй не можна стояти, — повернули на місце. [overlap] — накладалась, інакше виступала. */
    /** Коробку повернуто на місце: [why] — 0 накладалась, 1 виступала, 2 без опори (шар нижче). */
    data class DropBack(val why: Int) : UiEvent
    /** Дотик по блідій кнопці шару: чому шари не правляться окремо (0 — так вибрано, 1 — перевʼязка не виходить, 2 — один шар). */
    data class LayersOff(val why: Int) : UiEvent
    data object LayoutReset : UiEvent
    data object NoRoom : UiEvent
    /** Повернути коробку нема куди: на місці накладеться, а поруч вільного місця немає. */
    data object NoRotateRoom : UiEvent
    data class Variant(val index: Int, val total: Int, val layer2: Boolean = false) : UiEvent
    /** Повернули найкращу авторозкладку замість своєї; [total] — скільки найкращих варіантів є. */
    data class BestRestored(val total: Int) : UiEvent
    data object OnlyVariant : UiEvent
    data object OrientationNoFit : UiEvent
    data class Deleted(val card: ProductCard) : UiEvent
}

/** Позначки з бланку, що рахуються самі. */
data class Flags(
    /** Штука більша за 50 × 30 см. */
    val oversize: Boolean,
    /** Якийсь розмір понад 1,2 м. */
    val awkward: Boolean,
    /** Картон понад 35 кг — піднімати вдвох. */
    val twoMen: Boolean,
    /** Картон понад 25 кг — міряти рулеткою, важити на картонній вазі. */
    val heavy: Boolean,
)

/** Усе, що треба показати картку-бланк (і для нового розрахунку, і для збереженого). */
data class CardView(
    val dateMs: Long,
    val sku: String,
    val box: Triple<Int, Int, Int>,
    val boxG: Long,
    val unitsPerBox: Int,
    val unit: Triple<Int, Int, Int>?,
    val unitG: Long?,
    val stack: Stack?,
    val palletG: Long,
    val adr: Boolean,
    val flags: Flags,
    /** У коробці — менші коробочки (inner box). */
    val inner: Boolean = false,
    /** EAN — номер виробника (порожньо — не відомий). */
    val ean: String = "",
)

fun flagsOf(box: Triple<Int, Int, Int>, boxG: Long, unit: Triple<Int, Int, Int>?): Flags {
    // Габарит і «незручний» — за штукою, якщо її заповнили, інакше за коробкою.
    val item = unit ?: box
    val sides = listOf(item.first, item.second, item.third).sortedDescending()
    return Flags(
        // Габарит — коли штука більша за 50 × 30 см за обома сторонами (довша > 50 і друга > 30).
        oversize = sides[0] > 500 && sides[1] > 300,
        awkward = sides[0] > 1200,
        // Вдвох піднімають коробку понад 35 і до 50 кг; важчу вдвох не піднімають — позначки немає.
        twoMen = boxG in 35_001..50_000,
        heavy = boxG > 25_000,
    )
}

fun ProductCard.view(): CardView {
    // Як у бланку: довжина — найдовший бік основи.
    val box = Triple(maxOf(boxL, boxW), minOf(boxL, boxW), boxH)
    val unit = if (unitL != null && unitW != null && unitH != null) Triple(unitL, unitW, unitH) else null
    return CardView(
        dateMs = createdAt,
        sku = sku,
        box = box,
        boxG = boxG,
        unitsPerBox = unitsPerBox,
        unit = unit,
        unitG = unitG,
        stack = Stack(perLayer, layers, boxes, partial, heightMm, weightG, if (limitedByWeight) Limit.Weight else Limit.Height, layersByHeight, if (perLayer2 > 0) perLayer2 else perLayer),
        palletG = palletG,
        adr = adr,
        flags = flagsOf(box, boxG, unit),
        inner = inner,
        ean = ean.orEmpty(),
    )
}

/**
 * «Така сама коробка»: кожен розмір (від найбільшого до найменшого) — різниця до 1 см, вага — до 5 %
 * (вагу не порівнюємо, якщо її ще не вписали).
 */
fun ProductCard.sameBoxAs(dims: List<Int>, g: Long?): Boolean {
    val mine = listOf(boxL, boxW, boxH).sortedDescending()
    val other = dims.sortedDescending()
    if (other.size != 3 || mine.zip(other).any { (a, b) -> kotlin.math.abs(a - b) > SAME_BOX_MM }) return false
    if (g == null || g <= 0 || boxG <= 0) return true
    return kotlin.math.abs(boxG - g) * 100 <= maxOf(boxG, g) * SAME_BOX_WEIGHT_PCT
}

fun ProductCard.sameBoxAs(other: ProductCard): Boolean = sameBoxAs(listOf(other.boxL, other.boxW, other.boxH), other.boxG)

/** Види палет (обидві 1,20 × 0,80): OneWay — ваша звична (700 кг товару), Євро (EPAL) — вантажопідйомніша. */
enum class PalletType(val key: String, val weightG: Long) {
    OneWay("oneway", 700_000L),
    Euro("euro", 1_500_000L);

    companion object {
        fun of(key: String): PalletType = entries.firstOrNull { it.key == key } ?: OneWay
    }
}

/** Який виступ пропонувати (мм на бік), коли без нього влазить помітно менше, — і наскільки більше має влізти (%). */
private val OVERHANG_TIPS = listOf(10, 20)
private const val OVERHANG_TIP_PCT = 15

private const val SAME_BOX_MM = 10
private const val SAME_BOX_WEIGHT_PCT = 5

/** Розмір коробки в плані для розкладки. */
val ProductCard.plan: BoxSize get() = BoxSize(boxL, boxW)

/** «Довгий товар»: на скільки кінці виступають по довжині (мм з кожного боку); 0 — звичайний товар. */
val ProductCard.longReach: Int get() = if (longItem) Packer.longReach(plan, overhang) else 0

@OptIn(FlowPreview::class)
class PaletaViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = CardDatabase.get(app).cards()
    private val settings = AppSettings(app)

    /**
     * Пробна розкладка (з 0.9.9.4, з екрана SKU Intrivo): картку з бази лише беремо, щоб покрутити й переставити;
     * нічого не зберігаємо — ні в історію, ні в налаштування (ліміти, звис, палета лишаються, як були).
     */
    var trial = false

    /** Історія (null — ще завантажується). */
    val cards: StateFlow<List<ProductCard>?> = dao.all().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events

    // --- Поля вводу (текст як вписали) ---
    var sku by mutableStateOf("")
    var boxL by mutableStateOf("")
    var boxW by mutableStateOf("")
    var boxH by mutableStateOf("")
    var boxKg by mutableStateOf("")
    var units by mutableStateOf("")
    var unitL by mutableStateOf("")
    var unitW by mutableStateOf("")
    var unitH by mutableStateOf("")
    var unitKg by mutableStateOf("")
    var adr by mutableStateOf(false)
    /** Inner box: у коробці — менші коробочки (у бланку — ТАК / НІ). */
    var inner by mutableStateOf(false)
    /** EAN — номер виробника (відскановано чи вибрано з фото); порожньо — не відомий. */
    var ean by mutableStateOf("")
    /** Стрілки ↑↑ на коробці — не перевертати (висота лише як вписали). */
    var arrows by mutableStateOf(false)
    /**
     * «Довгий товар»: коробка, довша за палету, лягає вздовж — кінці виступають по довжині, скільки треба (до
     * [com.blacklaunch.intrivo.intake.pack.LONG_MAX_MM]). Упоперек, висота й вага — як завжди. Для кожного товару окремо
     * (зберігається в картці, новий товар — вимкнено).
     */
    var longItem by mutableStateOf(false)

    /**
     * «Коробка на всю палету» (1,20 × 0,80): штук у коробці й вага коробки рахуються самі — зі штуки (розміри й вага),
     * скільки її влізе в коробку.
     */
    var palletBox by mutableStateOf(false)
        private set
    fun choosePalletBox(on: Boolean) {
        palletBox = on
        if (on) {
            val comma = boxL.contains(',') || boxW.contains(',') || java.text.DecimalFormatSymbols.getInstance().decimalSeparator == ','
            boxL = Num.metres(PALLET_L, comma)
            boxW = Num.metres(PALLET_W, comma)
        }
    }

    /** Скільки штук влазить у коробку на всю палету (null — не все вписано). */
    val fitUnits: Int? get() = palletBoxFit?.units

    /**
     * Коробка на всю палету без відомої висоти: скільки штук влізе і якої висоти буде коробка — від ліміту висоти
     * (мінус палета) і ваги (ліміт мінус палета, якщо вона у вазі).
     */
    val palletBoxFit: com.blacklaunch.intrivo.intake.pack.PalletBoxFit?
        get() {
            if (!palletBox) return null
            val u = unitTriple ?: return null
            val g = Num.grams(unitKg)
            val max = g?.let { ((weightLimitG - (if (palletOn) palletG else 0)) / it).coerceAtLeast(0) }
            return com.blacklaunch.intrivo.intake.pack.PalletBox.fit(u, effectiveHeight, max)
        }

    /** Висота коробки: у режимі «на всю палету» — рахується сама, інакше — з поля. */
    private val boxHeightMm: Int? get() = if (palletBox) palletBoxFit?.heightMm else len(boxH)

    // --- Обмеження: запам'ятовуються ---
    var heightLimit by mutableIntStateOf(settings.heightLimit)
        private set
    var weightLimitG by mutableLongStateOf(settings.weightLimitG)
        private set
    var palletOn by mutableStateOf(settings.palletOn)
        private set
    var palletG by mutableLongStateOf(settings.palletG)
        private set
    var overhang by mutableIntStateOf(settings.overhang)
        private set

    fun setHeight(mm: Int) { heightLimit = mm; if (!trial) settings.heightLimit = mm }
    fun setWeight(g: Long) { weightLimitG = g; if (!trial) settings.weightLimitG = g }

    /** Вид палети (OneWay — типово, Євро) — запамʼятовується; вибір ставить її звичну вантажопідйомність. */
    var palletType by mutableStateOf(PalletType.of(settings.palletType))
        private set
    fun choosePallet(t: PalletType) {
        palletType = t
        if (!trial) settings.palletType = t.key
        setWeight(t.weightG)
    }

    /**
     * Порада про виступ: коли виступу немає, а з виступом 1–2 см на бік влізе помітно більше коробок (як коробка
     * 61 × 40: без виступу — 2, з 1 см — 4). null — порада не потрібна. Перше — виступ (мм), друге — скільки влізе.
     */
    var overhangTip by mutableStateOf<Pair<Int, Int>?>(null)
        private set
    fun setPallet(on: Boolean, g: Long) { palletOn = on; palletG = g; if (!trial) { settings.palletOn = on; settings.palletG = g } }
    fun setOverhangMm(mm: Int) { overhang = mm; if (!trial) settings.overhang = mm }

    // --- Розкладка шару ---
    var layout by mutableStateOf<List<Placed>>(emptyList())
        private set
    /** Своя розкладка (рухали коробки) чи авто. */
    var custom by mutableStateOf(false)
        private set
    var variants by mutableStateOf<List<List<Placed>>>(emptyList())
        private set
    var variantIndex by mutableIntStateOf(0)
        private set
    /**
     * Найбільше коробок на всій палеті, яке знаходить «Авто» для цих розмірів, положень і лімітів (орієнтир для
     * табло над палетою); null — ще не порахували (немає висоти чи ваги).
     */
    var best by mutableStateOf<Int?>(null)
        private set
    var selected by mutableStateOf<Int?>(null)
    /** Другий шар (парні шари) — своя розкладка; null — усі шари однакові. */
    var layout2 by mutableStateOf<List<Placed>?>(null)
        private set
    /** Який шар зараз редагуємо: 0 — перший (непарні), 1 — другий (парні). */
    var editLayer by mutableIntStateOf(0)
        private set
    /** «Однакові ряди»: усі коробки шару в один бік (запам'ятовується). */
    var uniform by mutableStateOf(settings.uniform)
        private set
    fun setUniformRows(on: Boolean) { uniform = on; if (!trial) settings.uniform = on }

    /** Відкладені в кошик коробки — окремо для кожного шару. */
    private var parked1 by mutableIntStateOf(0)
    private var parked2 by mutableIntStateOf(0)
    val parked: Int get() = if (editLayer == 1) parked2 else parked1

    /** Коробку перетягнули в кошик: прибрати з шару, щоб не заважала; потім можна повернути. */
    fun park(index: Int) {
        val list = current
        if (index !in list.indices) return
        edit(list.toMutableList().also { it.removeAt(index) })
        selected = null
        if (editLayer == 1) parked2++ else parked1++
    }

    /** Повернути одну коробку з кошика — на перше вільне місце (немає — лишається в кошику, кажу, що місця немає). */
    fun unpark() {
        val b = box ?: return
        if (parked == 0) return
        val spot = Layout.freeSpot(current, b, overhang, current.lastOrNull()?.rotated ?: false, overX = overX)
        if (spot == null) { _events.tryEmit(UiEvent.NoRoom); return }
        edit(current + spot)
        selected = current.size - 1
        if (editLayer == 1) parked2-- else parked1--
    }

    /** Розкладка шару, який зараз редагуємо. */
    val current: List<Placed> get() = if (editLayer == 1) layout2 ?: layout else layout

    /** Для якої коробки зроблено поточну розкладку. */
    private var layoutBox: BoxSize? = null
    /** І для якого звису (щоб після «Дублювати» розкладка лишилась точно та сама). */
    private var layoutOverhang: Int = -1

    /** Як стоїть коробка (0 — як вписали, 1 — на боці, 2 — стоячи); вибирається автоматично. */
    var orientation by mutableIntStateOf(0)
        private set
    /** Положення, у яких поміщається хоч одна, — найкраще першим (для «Інше положення»). */
    var orientations by mutableStateOf<List<Int>>(emptyList())
        private set
    /** Положення, вибране вручну, — для яких розмірів (змінили розміри — знову авто). */
    private var manualOrientation by mutableStateOf<Pair<Triple<Int, Int, Int>, Int>?>(null)

    /** Розміри, як вписали (довжина, ширина, висота), мм. */
    val dims: Triple<Int, Int, Int>?
        get() {
            val l = len(boxL) ?: return null
            val w = len(boxW) ?: return null
            val h = boxHeightMm ?: return null
            return Triple(l, w, h)
        }

    /** Основа коробки на палеті (з урахуванням положення). */
    val box: BoxSize?
        get() {
            val d = dims ?: run {
                val l = len(boxL) ?: return null
                val w = len(boxW) ?: return null
                return BoxSize(l, w)
            }
            return Orient.of(d.first, d.second, d.third, orientation).plan
        }

    /**
     * Дозволений виступ по довжині палети (мм з кожного боку): «Довгий товар», довший за палету, — скільки треба самій
     * коробці; інакше — як звичайний виступ [overhang] (тоді все рахується точно як без перемикача).
     */
    val overX: Int get() = maxOf(overhang, longReach)

    /** «Довгий товар», довший за палету: на скільки кінці виступають по довжині (мм з кожного боку); 0 — ні. */
    val longReach: Int get() = if (longItem) box?.let { Packer.longReach(it, overhang) } ?: 0 else 0

    /**
     * Коробка не лягає ніяк, бо задовга: 0 — довша за палету, а «Довгий товар» вимкнено; 1 — довша за
     * [com.blacklaunch.intrivo.intake.pack.LONG_MAX_MM] навіть з ним. null — не про це (або ще не все вписано).
     */
    val tooLong: Int?
        get() {
            if (palletBox || layout.isNotEmpty() || variants.isNotEmpty()) return null
            val d = dims ?: return null
            val longest = maxOf(d.first, d.second, d.third)
            return when {
                !longItem && longest > PALLET_L + 2 * overhang -> 0
                longItem && longest > com.blacklaunch.intrivo.intake.pack.LONG_MAX_MM -> 1
                else -> null
            }
        }

    /** Висота коробки так, як вона стоїть на палеті. */
    /** Довжина з поля, лише в розумних межах (інакше — як не вписано). */
    private fun len(t: String): Int? = Num.lengthMm(t)?.takeIf { it in 10..3000 }

    /** Числа поза розумними межами (захист від помилок): довжина 1 см…3 м, вага до 1000 кг, штук до 100 000. */
    fun badLength(t: String) = t.isNotBlank() && (Num.lengthMm(t)?.let { it !in 10..3000 } ?: true)
    fun badWeight(t: String) = t.isNotBlank() && (Num.grams(t)?.let { it !in 1..1_000_000 } ?: true)
    fun badCount(t: String) = t.isNotBlank() && (Num.count(t)?.let { it !in 1..100_000 } ?: true)

    /**
     * Штука не сходиться з коробкою (захист від помилок у полях): 0 — штука більша за коробку, 1 — штуки разом
     * важчі за коробку, 2 — стільки штук не влізе за обʼємом. null — усе гаразд або не вписано.
     */
    val unitProblem: Int?
        get() {
            if (palletBox) return null
            val u = unitTriple ?: return null
            val l = len(boxL) ?: return null
            val w = len(boxW) ?: return null
            val h = len(boxH) ?: return null
            val us = listOf(u.first, u.second, u.third).sortedDescending()
            val bs = listOf(l, w, h).sortedDescending()
            if (us.zip(bs).any { (a, b) -> a > b }) return 0
            val n = Num.count(units) ?: 1
            val ug = Num.grams(unitKg)
            val bg = Num.grams(boxKg)
            if (ug != null && bg != null && n * ug * 100 > bg * 102) return 1
            if (n.toLong() * u.first * u.second * u.third * 100 > l.toLong() * w * h * 102) return 2
            return null
        }

    val boxHmm: Int? get() = dims?.let { Orient.of(it.first, it.second, it.third, orientation).height }
    val boxG: Long?
        get() = if (palletBox) {
            val n = fitUnits ?: return null
            val g = Num.grams(unitKg) ?: return null
            (n * g).takeIf { it in 1..1_000_000 }
        } else {
            Num.grams(boxKg)?.takeIf { it in 1..1_000_000 }
        }
    val unitsPerBox: Int get() = if (palletBox) fitUnits ?: 1 else Num.count(units) ?: 1
    val unitTriple: Triple<Int, Int, Int>?
        get() {
            val l = Num.lengthMm(unitL) ?: return null
            val w = Num.lengthMm(unitW) ?: return null
            val h = Num.lengthMm(unitH) ?: return null
            return Triple(l, w, h)
        }

    /** Ліміт висоти з урахуванням ADR (лише 1,20 м). */
    val effectiveHeight: Int get() = if (adr) minOf(heightLimit, ADR_HEIGHT_MM) else heightLimit

    val check: LayoutCheck? get() = box?.let { Layout.check(current, it, overhang, below = belowOf(editLayer), overX = overX) }

    /**
     * На що спирається шар: другий — на перший; перший (третій, п'ятий…) — на другий, якщо шари різні й їх щонайменше
     * три. Однакові шари стоять один на одному точно — перевіряти нічого.
     */
    private fun belowOf(layer: Int): List<Placed>? {
        // Перший шар стоїть на палеті; на інший шар спирається лише другий (коли шари різні).
        if (layout2 == null) return null
        return if (layer == 1) layout else null
    }

    /**
     * Скільки коробок третього шару (він як перший) не матиме опори на другому — це помилка другого шару (там
     * порожнеча під ними). Рахується, лише коли шарів щонайменше три.
     */
    val gapsUnderThird: Int
        get() {
            val b = box ?: return 0
            val second = layout2 ?: return 0
            if ((stack?.layers ?: 0) < 3) return 0
            return Layout.unsupported(layout, second, b).size
        }

    /** Обидва шари без помилок (для 3D: показуємо лише те, що можна скласти насправді). */
    val allOk: Boolean
        get() {
            val b = box ?: return false
            return Layout.check(layout, b, overhang, below = belowOf(0), overX = overX).ok &&
                (layout2?.let { Layout.check(it, b, overhang, below = belowOf(1), overX = overX).ok } ?: true) && gapsUnderThird == 0 && !layersDiffer
        }

    /** Другий шар має іншу кількість коробок, ніж перший, — так не можна: у кожному шарі однаково. */
    val layersDiffer: Boolean get() = layout2?.let { it.size != layout.size } ?: false

    val stack: Stack?
        get() {
            val h = boxHmm ?: return null
            val g = boxG ?: return null
            if (layout.isEmpty()) return null
            val second = layout2
            return if (second != null && second.isNotEmpty()) {
                Stacking.stackAlternating(layout.size, second.size, h, g, effectiveHeight, weightLimitG, if (palletOn) palletG else 0)
            } else {
                Stacking.stack(layout.size, h, g, effectiveHeight, weightLimitG, if (palletOn) palletG else 0)
            }
        }

    /** Можна зберегти: є коробка, вага, розкладка без помилок. */
    val canSave: Boolean get() = stack != null && allOk

    /** Бланк для поточного вводу (дата — сьогодні). */
    fun currentView(): CardView? {
        val b = box ?: return null
        val h = boxHmm ?: return null
        val g = boxG ?: return null
        // Як у бланку: довжина — найдовший бік основи, висота — як стоїть на палеті.
        val triple = Triple(maxOf(b.l, b.w), minOf(b.l, b.w), h)
        val unit = unitTriple
        return CardView(
            dateMs = System.currentTimeMillis(),
            sku = sku.trim(),
            box = triple,
            boxG = g,
            unitsPerBox = unitsPerBox,
            unit = unit,
            unitG = Num.grams(unitKg),
            stack = stack,
            palletG = if (palletOn) palletG else 0,
            adr = adr,
            flags = flagsOf(triple, g, unit),
            inner = inner,
            ean = ean,
        )
    }

    /** Знімок розкладки з найбільшою кількістю коробок (для цих розмірів і лімітів). */
    private data class BestSnap(val total: Int, val orientation: Int, val layout: List<Placed>, val layout2: List<Placed>?, val custom: Boolean, val variant: Int)
    private var bestSnap by mutableStateOf<BestSnap?>(null)
    private var bestKey: Any? = null
    private var pendingRestore: BestSnap? = null
    /** Найкраще положення за авторозкладкою (ADR — як вписали, якщо так влазить). */
    private var topOrientation = 0

    /** Найбільше коробок, яке вже бачила (авто будь-якого положення чи своя розкладка) — «Найкраще» на таблі. */
    val bestTotal: Int get() = maxOf(best ?: 0, bestSnap?.total ?: 0)

    private fun noteBest() {
        val b = box ?: return
        if (layoutBox != b || layout.isEmpty() || !allOk) return
        // ADR перекинули на бік — для експерименту можна, але найкращим не вважаю (найкраще — лежачи).
        if (adr && orientation != 0 && topOrientation == 0) return
        val total = stack?.boxes ?: return
        if (total <= 0 || total <= (bestSnap?.total ?: 0)) return
        bestSnap = BestSnap(total, orientation, layout, layout2, custom, variantIndex)
    }

    private fun applySnap(s: BestSnap) {
        parked1 = 0
        parked2 = 0
        editLayer = 0
        selected = null
        layout = s.layout
        layout2 = s.layout2
        layer2Custom = s.layout2 != null
        custom = s.custom
        variantIndex = s.variant
        layoutBox = box
        layoutOverhang = overhang
        layoutLong = longItem
    }

    /** Повернути найкраще (зі зміною положення, якщо воно було іншим). false — нема чого повертати. */
    private fun restoreBest(): Boolean {
        val d = dims ?: return false
        val snap = bestSnap
        val target = if (snap != null && snap.total >= (best ?: 0)) snap.orientation else topOrientation
        if (target == orientation) {
            if (snap != null && snap.total >= (best ?: 0)) applySnap(snap) else applyVariant(firstVariant())
        } else {
            pendingRestore = snap?.takeIf { it.total >= (best ?: 0) }
            custom = false
            manualOrientation = d to target
        }
        return true
    }

    /** Від чого залежить авторозкладка й вибір положення. */
    private data class AutoKey(
        val l: Int?, val w: Int?, val h: Int?,
        val arrows: Boolean, val overhang: Int, val height: Int, val boxG: Long?, val weight: Long, val pallet: Long,
        val manual: Pair<Triple<Int, Int, Int>, Int>?,
        val uniform: Boolean,
        val adr: Boolean,
        val long: Boolean,
    )

    init {
        // Змінились розміри, вага, обмеження чи звис — вибрати найкраще положення й авторозкладку заново
        // (у фоні, з невеликою паузою на введення).
        viewModelScope.launch {
            snapshotFlow {
                AutoKey(
                    len(boxL), len(boxW), boxHeightMm,
                    arrows || palletBox, overhang, effectiveHeight, boxG, weightLimitG, if (palletOn) palletG else 0, manualOrientation, uniform, adr, longItem,
                )
            }
                .distinctUntilChanged()
                .debounce(180)
                .collectLatest { k ->
                    if (k.l == null || k.w == null) {
                        best = null
                        overhangTip = null
                        variants = emptyList()
                        orientations = emptyList()
                        if (!custom) { layout = emptyList(); layoutBox = null }
                        return@collectLatest
                    }
                    var top: Int? = null
                    var tip: Pair<Int, Int>? = null
                    val (chosen, auto, options) = withContext(Dispatchers.Default) {
                        if (k.h == null) {
                            Triple(0, Packer.auto(BoxSize(k.l, k.w), k.overhang, k.uniform, k.long), listOf(0))
                        } else {
                            val ranked = Orient.rank(k.l, k.w, k.h, k.arrows, k.overhang, k.height, k.boxG, k.weight, k.pallet, k.uniform, k.long)
                            // ADR — спершу як вписали (лежить, не перевертати); інші положення лишаються «Перекинути коробки».
                            val first = (if (k.adr) ranked.firstOrNull { it.orientation.index == 0 && it.auto.count > 0 } else null) ?: ranked.firstOrNull()
                            topOrientation = first?.orientation?.index ?: 0
                            if (k.boxG != null) top = first?.total
                            val now = top
                            if (now != null && k.overhang == 0 && !k.arrows) {
                                tip = OVERHANG_TIPS.firstNotNullOfOrNull { oh ->
                                    val more = Orient.rank(k.l, k.w, k.h, k.arrows, oh, k.height, k.boxG, k.weight, k.pallet, k.uniform, k.long).firstOrNull()?.total ?: 0
                                    if (more >= now + maxOf(1, now * OVERHANG_TIP_PCT / 100)) oh to more else null
                                }
                            }
                            val fits = ranked.filter { it.auto.count > 0 }.map { it.orientation.index }
                            val manual = k.manual?.takeIf { it.first == Triple(k.l, k.w, k.h) }?.second
                            val pick = ranked.firstOrNull { it.orientation.index == manual && (!k.arrows || manual == 0) } ?: first ?: ranked.first()
                            Triple(pick.orientation.index, pick.auto, fits)
                        }
                    }
                    orientation = chosen
                    orientations = options
                    // Інші розміри чи ліміти — найкраще шукаю заново (вибір положення вручну — не скидає).
                    val bk = k.copy(manual = null)
                    if (bk != bestKey) { bestKey = bk; bestSnap = null }
                    best = top
                    overhangTip = tip
                    val b = box ?: return@collectLatest
                    val o = k.overhang
                    variants = auto.variants
                    val restore = pendingRestore
                    pendingRestore = null
                    if (restore != null && restore.orientation == chosen) applySnap(restore) else when {
                        layoutBox == b && layoutOverhang == o && layoutLong == k.long && !uniformChanged(k.uniform) -> Unit
                        layoutBox != b -> {
                            if (custom && layoutBox != null && layout.isNotEmpty()) _events.tryEmit(UiEvent.LayoutReset)
                            // Інша коробка — другий шар теж заново (як перший).
                            layout2 = null
                            editLayer = 0
                            applyVariant(firstVariant())
                        }
                        uniformChanged(k.uniform) -> { layout2 = null; editLayer = 0; applyVariant(firstVariant()) }
                        !custom -> applyVariant(firstVariant())
                    }
                    layoutBox = b
                    layoutOverhang = o
                    layoutLong = k.long
                    layoutUniform = k.uniform
                    noteBest()
                }
        }
        // Найкраще, що вже було (авто чи своя розкладка), — запамʼятати, щоб «Авто» могло до нього повернути.
        viewModelScope.launch {
            snapshotFlow { Triple(stack?.boxes, allOk, layout to layout2) }.collect { noteBest() }
        }
    }

    /** Для якого «Довгий товар» зроблено розкладку (перемкнули — авто заново, якщо своєї ще немає). */
    private var layoutLong = false

    /** Для якого режиму «однакові ряди» зроблено розкладку (перемкнули — авто заново). */
    private var layoutUniform: Boolean? = null
    private fun uniformChanged(u: Boolean) = layoutUniform != null && layoutUniform != u

    /** Поставити коробку саме так (0 — як вписано, 1 — на боці, 2 — стоячи), якщо так вона поміщається. */
    fun chooseOrientation(i: Int) {
        val d = dims ?: return
        if (i == orientation) return
        if (i !in orientations) {
            _events.tryEmit(UiEvent.OrientationNoFit)
            return
        }
        manualOrientation = d to i
    }

    
    /**
     * З якого варіанта починати: з перев'язкою — з першого, що справді перев'язується (інакше — з найпростішого).
     */
    private fun firstVariant(): Int {
        val b = box ?: return 0
        if (sameMode) return 0
        return variants.indexOfFirst { Layout.interlock(it, b) != null }.coerceAtLeast(0)
    }

    /** Перев'язку ввімкнено, але тут вона не виходить — шари однакові, між ними кладуть прокладку. */
    val needsSheet: Boolean get() = !sameMode && layout2 == null && layout.isNotEmpty() && (stack?.layers ?: 0) >= 2

    /**
     * Легкі невисокі коробки (до [LIGHT_SHEET_G] і до [LIGHT_SHEET_H_MM] заввишки) самі себе не тримають — прокладка
     * кожні [LIGHT_SHEET_EVERY] шари (найрідше з того, що радять: 1–3 шари), і з перевʼязкою теж. Номери шарів, під
     * якими прокладка; порожньо — шарів замало.
     */
    val lightSheets: List<Int> get() {
        val g = boxG ?: return emptyList()
        val h = boxHmm ?: return emptyList()
        if (g >= LIGHT_SHEET_G || h > LIGHT_SHEET_H_MM) return emptyList()
        val layers = stack?.layers ?: return emptyList()
        return (LIGHT_SHEET_EVERY until layers step LIGHT_SHEET_EVERY).toList()
    }

    /** Під якими шарами прокладка (для 3D): легкі дрібні — кожні 3 шари; інакше без перев'язки — одна посередині. */
    val sheetLayers: List<Int> get() = lightSheets.ifEmpty { if (needsSheet) listOf(maxOf(1, (stack?.layers ?: 0) / 2)) else emptyList() }

    private fun applyVariant(i: Int) {
        parked1 = 0
        variantIndex = i
        layout = variants.getOrNull(i).orEmpty()
        custom = false
        selected = null
        followFirst()
    }

    /** Варіанти для другого шару: інші найкращі розкладки й дзеркальні (щоб шви не збігались). */
    private fun secondCandidates(): List<List<Placed>> {
        val b = box ?: return emptyList()
        // У кожному шарі — стільки ж коробок, скільки в першому (так рахують палету): лише такі варіанти.
        val own = listOf(Layout.mirror(layout, b), Layout.flipX(layout, b), Layout.flipY(layout, b))
        val all = (own + variants + variants.map { Layout.mirror(it, b) }).filter { it.size == layout.size }
            .filter { Layout.unsupported(it, layout, b).isEmpty() }
        return all.distinctBy { it.toSet() }.ifEmpty { listOf(Layout.mirror(layout, b)) }
    }

    /** Чи всі шари однакові (другий повторює перший). */
    val sameAll: Boolean get() = layout2 == null

    /**
     * Режим шарів (перемикач «Усі шари однакові», запам'ятовується): увімкнено — кожен шар як перший; вимкнено —
     * перев'язка: другий шар — дзеркало першого (якщо дзеркало можливе й інакше, ніж перший; ні — шари однакові).
     * Перший шар правиш завжди — решта шарів одразу перебудовуються за режимом.
     */
    var sameMode by mutableStateOf(settings.sameLayers)
        private set

    fun setSameAll(on: Boolean) {
        sameMode = on
        if (!trial) settings.sameLayers = on
        if (!custom && variants.isNotEmpty()) applyVariant(firstVariant()) else followFirst()
        selected = null
    }

    /** Чи на палеті щонайменше два шари (інакше «Шар 2» не існує — і кнопки шарів неактивні). */
    val canTwoLayers: Boolean get() = stack?.let { it.layers >= 2 } ?: true

    /** Чому кнопки шарів бліді — сказати. */
    fun explainLayers() {
        _events.tryEmit(UiEvent.LayersOff(when { !canTwoLayers -> 2; sameMode -> 0; else -> 1 }))
    }

    /** Вибрати шар для редагування (другий — лише коли шари різні й другий шар справді є). */
    fun selectLayer(i: Int) {
        if (box == null) return
        if (i == 1 && (layout2 == null || !canTwoLayers)) return
        editLayer = i
        selected = null
    }

    /** Усі шари однакові (другий — як перший). */
    fun sameLayers() {
        parked2 = 0
        layout2 = null
        editLayer = 0
        selected = null
    }

    private var secondIndex = 0

    /** «Авто»: своя розкладка → найкраща авто; авто → наступний варіант з такою самою кількістю. */
    /**
     * «Авто». Спершу — якщо зараз менше за найкраще, повертаю найкраще (усю палету, з будь-якого шару). Інакше в
     * збиранні другого шару — інший варіант другого шару; [whole] (перегляд усієї палети) — інший варіант усієї палети.
     */
    fun auto(whole: Boolean = false) {
        if (variants.isEmpty()) return
        val now = stack?.boxes ?: 0
        if (now < bestTotal && restoreBest()) {
            // Зараз менше, ніж найкраще, — повертаю найкраще (будь-яке: авто іншого положення чи свою розкладку).
            _events.tryEmit(UiEvent.BestRestored(1))
            return
        }
        if (whole) { editLayer = 0; parked2 = 0 }
        if (editLayer == 1) {
            val list = secondCandidates()
            if (list.isEmpty()) return
            secondIndex = (secondIndex + 1) % list.size
            layout2 = list[secondIndex]
            layer2Custom = true
            parked2 = 0
            selected = null
            _events.tryEmit(if (list.size > 1) UiEvent.Variant(secondIndex + 1, list.size, layer2 = true) else UiEvent.OnlyVariant)
            return
        }
        if (custom) {
            // Своя розкладка → назад до найкращої авто (скільки всього найкращих — щоб було ясно, що далі).
            applyVariant(firstVariant())
            _events.tryEmit(UiEvent.BestRestored(variants.size))
        } else if (variants.size > 1) {
            val next = (variantIndex + 1) % variants.size
            applyVariant(next)
            _events.tryEmit(UiEvent.Variant(next + 1, variants.size))
        } else {
            _events.tryEmit(UiEvent.OnlyVariant)
        }
    }

    private fun edit(list: List<Placed>) {
        if (editLayer == 1) {
            layout2 = list
            layer2Custom = true
            return
        }
        layout = list
        custom = true
        layoutBox = box
        layoutOverhang = overhang
        layoutLong = longItem
        followFirst()
    }

    /** Другий шар — дзеркало першого (ще не правили руками). */
    val layer2Mirror: Boolean get() = layout2 != null && !layer2Custom

    /** Другий шар правили руками — він більше не повторює перший (до наступної зміни першого шару). */
    private var layer2Custom = false

    /** Дрібнота: понад [Packer.MANY_BOXES] у шарі — розкладаю сама сіткою, вручну не правиться (тисячі не потягаєш). */
    val tooManyToEdit: Boolean get() = layout.size > com.blacklaunch.intrivo.intake.pack.Packer.MANY_BOXES

    /**
     * Перший шар змінився (чи режим) — інші шари перебудовуються за режимом: однакові — як перший; перев'язка —
     * дзеркало першого, якщо воно інше й кожна коробка має опору; ні — просто як перший. Правки другого шару руками
     * при цьому замінюються — головний завжди перший шар.
     */
    private fun followFirst() {
        layer2Custom = false
        val b = box
        if (b == null || sameMode || layout.isEmpty()) {
            layout2 = null
        } else {
            // Перев'язка — або справжня (більшість коробок стоїть на двох і більше), або ніякої: тоді шари однакові,
            // а між ними — прокладка. Напівперев'язки не буває.
            layout2 = Layout.interlock(layout, b)
        }
        parked2 = 0
        if (layout2 == null && editLayer == 1) editLayer = 0
    }

    /** Перетягування: [rawX], [rawY] — де під пальцем (мм), коробка прилипає до країв і сусідів. */
    fun move(index: Int, rawX: Int, rawY: Int) {
        val b = box ?: return
        val p = current.getOrNull(index) ?: return
        val snapped = Layout.snap(current, index, rawX, rawY, p.rotated, b, overhang, overX = overX)
        // Коробка впирається в сусідів і край — крізь інші не проходить і не налазить (у вільну щілину — можна).
        val next = Layout.slide(current, index, p, snapped, b, overhang, overX)
        if (next != p) edit(current.toMutableList().also { it[index] = next })
    }

    /**
     * Коробку відпустили: якщо там вона накладається на іншу чи виступає за дозволене, а там, звідки її взяли, усе
     * було гаразд, — повертається назад (червоною лише поки тягнеш; «чому не кладеться» — пояснює повідомлення).
     */
    fun dragEnded(index: Int, from: Placed) {
        val b = box ?: return
        val now = current
        if (index !in now.indices || now[index] == from) return
        val below = belowOf(editLayer)
        fun wrong(list: List<Placed>): Boolean {
            val c = Layout.check(list, b, overhang, below = below, overX = overX)
            return index in c.overlapping || index in c.outside || index in c.unsupported
        }
        if (!wrong(now)) return
        val cn = Layout.check(now, b, overhang, below = below, overX = overX)
        val why = when { index in cn.overlapping -> 0; index in cn.outside -> 1; else -> 2 }
        val back = now.toMutableList().also { it[index] = from }
        if (!wrong(back)) {
            edit(back)
            _events.tryEmit(UiEvent.DropBack(why))
            return
        }
        // Там, звідки взяли, теж було неправильно — ставлю на найближче правильне місце поруч (вільне й з опорою),
        // щоб коробка не лишалась червоною.
        val p = now[index]
        val others = now.filterIndexed { i, _ -> i != index }
        val near = Layout.nearestFree(others, b, overhang, p.x, p.y, p.rotated, maxOf(b.l, b.w), overX = overX) { c ->
            below == null || Layout.unsupported(listOf(c), below, b).isEmpty()
        } ?: return
        edit(now.toMutableList().also { it[index] = near })
    }

    /** Поворот двома пальцями під час перетягування — без перевірок (коробку ще несуть); перевірка — коли відпустять. */
    fun twist(index: Int) {
        val b = box ?: return
        if (index !in current.indices || uniform) { selected = index; rotateSelected(); return }
        edit(current.toMutableList().also { it[index] = Layout.rotate(current, index, b, overhang, overX) })
    }

    fun rotateSelected() {
        val b = box ?: return
        val i = selected ?: return
        if (i !in current.indices) return
        if (uniform) {
            // «Усі коробки в один бік»: повертається весь шар — сіткою в інший бік.
            val turned = Packer.grid(b, !current[i].rotated)
            if (turned.isEmpty()) { _events.tryEmit(UiEvent.NoRoom); return }
            edit(turned)
            selected = null
            return
        }
        // Повернута не має налазити на інші: на місці не влазить — поруч, на найближче вільне; ніде — не повертаю.
        val turned = Layout.rotate(current, i, b, overhang, overX)
        val list = current.toMutableList().also { it[i] = turned }
        val below = belowOf(editLayer)
        val c = Layout.check(list, b, overhang, below = below, overX = overX)
        if (i in c.overlapping || i in c.outside || i in c.unsupported) {
            val others = current.filterIndexed { k, _ -> k != i }
            val near = Layout.nearestFree(others, b, overhang, turned.x, turned.y, turned.rotated, maxOf(b.l, b.w), onlySame = true, overX = overX) { cand ->
                below == null || Layout.unsupported(listOf(cand), below, b).isEmpty()
            }
            if (near == null) { _events.tryEmit(UiEvent.NoRotateRoom); return }
            list[i] = near
        }
        edit(list)
    }

    fun removeSelected() {
        val i = selected ?: return
        if (i !in current.indices) return
        edit(current.toMutableList().also { it.removeAt(i) })
        selected = null
    }

    fun addBox() {
        val b = box ?: return
        val prefer = selected?.let { current.getOrNull(it)?.rotated } ?: current.lastOrNull()?.rotated ?: false
        // «В один бік» — лише в тому самому напрямку, що й решта шару.
        val spot = Layout.freeSpot(current, b, overhang, prefer, onlyPreferred = uniform && current.isNotEmpty(), overX = overX)
        if (spot == null) {
            _events.tryEmit(UiEvent.NoRoom)
            return
        }
        edit(current + spot)
        selected = current.size - 1
    }

    fun fill() {
        val b = box ?: return
        val filled = Layout.fill(current, b, overhang, if (uniform && current.isNotEmpty()) current.first().rotated else null, overX)
        if (filled.size == current.size) _events.tryEmit(UiEvent.NoRoom) else edit(filled)
    }

    /** «Усе в кошик»: шар порожній, усі коробки — у кошику (можна повернути, нічого не загублено). */
    fun allToTray() {
        val n = current.size
        if (n == 0) return
        edit(emptyList())
        selected = null
        if (editLayer == 1) parked2 += n else parked1 += n
    }

    /**
     * Картка, яку зараз редагують (відкрили «Редагувати»), або null — новий товар. Той самий SKU — зберегти означає
     * оновити цю картку; інший SKU — це вже нова картка (стара лишається).
     */
    var editing by mutableStateOf<ProductCard?>(null)
        private set

    /** Розміри коробки з полів (мм) — для пошуку такої самої в історії; null — ще не вписані. */
    val boxDims: List<Int>? get() {
        if (palletBox) return null
        val d = dims ?: return null
        return listOf(d.first, d.second, d.third)
    }

    /** Чи «Зберегти» оновить картку, яку редагують (SKU не міняли). */
    val updatesEditing: Boolean get() = editing?.let { it.sku.trim().equals(sku.trim(), ignoreCase = true) } == true

    /** Скільки разів поля очищали — сторінка «Новий» тоді гортається вгору. */
    var formEpoch by mutableStateOf(0)
        private set

    /** Картка з того, що зараз у полях (id — 0, дата — зараз). */
    private fun cardNow(): ProductCard? {
        val b = box ?: return null
        val h = boxHmm ?: return null
        val g = boxG ?: return null
        val s = stack ?: return null
        if (!allOk) return null
        val unit = unitTriple
        return ProductCard(
            createdAt = System.currentTimeMillis(),
            sku = sku.trim().take(MAX_SKU),
            boxL = b.l, boxW = b.w, boxH = h, boxG = g, unitsPerBox = unitsPerBox,
            unitL = unit?.first, unitW = unit?.second, unitH = unit?.third, unitG = Num.grams(unitKg),
            heightLimit = effectiveHeight, weightLimitG = weightLimitG, palletG = if (palletOn) palletG else 0,
            overhang = overhang, adr = adr, inner = inner, ean = ean.trim().ifEmpty { null }, longItem = longItem, arrows = arrows,
            layout = Layout.encode(layout), customLayout = custom,
            perLayer = s.perLayer, layers = s.layers, boxes = s.boxes, partial = s.partial,
            heightMm = s.heightMm, weightG = s.weightG, limitedByWeight = s.limit == Limit.Weight, layersByHeight = s.layersByHeight,
            layout2 = layout2?.let { Layout.encode(it) }, perLayer2 = if (layout2 != null) s.perLayer2 else 0,
        )
    }

    /**
     * Зберегти в історію. Редагуєш картку й SKU той самий — оновлюється вона. Інакше — нова картка, але без повторів:
     * точно така сама вже є — нічого не дописуємо (подія [UiEvent.AlreadySaved]); цей SKU вже є з іншими даними —
     * спершу питаємо ([UiEvent.SkuExists], далі [replace]). Після збереження поля чисті — можна вписувати наступний.
     */
    fun save() {
        if (trial) return
        val card = cardNow() ?: return
        val ed = editing
        viewModelScope.launch {
            if (ed != null && updatesEditing) {
                write(card.copy(id = ed.id, createdAt = ed.createdAt), updated = true)
                return@launch
            }
            val all = dao.snapshot()
            val same: List<ProductCard> = if (card.sku.isEmpty()) emptyList() else all.filter { it.sku.equals(card.sku, ignoreCase = true) }
            // Точно така сама (і без SKU теж) — не дописую ще одну.
            val twin = all.firstOrNull { it.sku.equals(card.sku, ignoreCase = true) && sameContent(it.copy(sku = card.sku), card) }
            when {
                twin != null -> _events.tryEmit(UiEvent.AlreadySaved(twin))
                same.isNotEmpty() -> _events.tryEmit(UiEvent.SkuExists(same.first()))
                else -> write(card, updated = false)
            }
        }
    }

    /** «Оновити ту картку»: дані з полів — у наявну картку з цим SKU (дата лишається її). */
    fun replace(old: ProductCard) {
        val card = cardNow() ?: return
        viewModelScope.launch { write(card.copy(id = old.id, createdAt = old.createdAt), updated = true) }
    }

    private suspend fun write(card: ProductCard, updated: Boolean) {
        val id = if (updated) { dao.update(card); card.id } else dao.insert(card)
        clearAll()
        _events.tryEmit(UiEvent.Saved(card.copy(id = id), updated))
    }

    /** Те саме за змістом (без дати й id): розміри, вага, ліміти, позначки, розкладка. */
    private fun sameContent(a: ProductCard, b: ProductCard): Boolean =
        a.copy(id = 0, createdAt = 0) == b.copy(id = 0, createdAt = 0)

    /**
     * Номер з камери (штрихкод чи вибраний з фото): EAN — у свій рядок (SKU вписуєш, як і раніше), решта — у SKU.
     * [format] — вид штрихкоду (null — текст з фото).
     */
    fun takeCode(code: String, format: Int?) {
        val c = code.trim()
        if (com.blacklaunch.intrivo.intake.pack.Ean.looksLikeEan(c, format)) ean = c else sku = c.take(MAX_SKU)
    }

    /** «Це SKU»: номер, що програма прийняла за EAN, — насправді SKU. */
    fun eanIsSku() {
        sku = ean.take(MAX_SKU)
        ean = ""
    }

    /** Почати новий товар: поля порожні, обмеження лишаються. */
    fun clearAll() {
        sku = ""; boxL = ""; boxW = ""; boxH = ""; boxKg = ""; units = ""
        unitL = ""; unitW = ""; unitH = ""; unitKg = ""; adr = false; inner = false; ean = ""; arrows = false; palletBox = false; longItem = false; manualOrientation = null
        layout = emptyList(); custom = false; layoutBox = null; layoutOverhang = -1; selected = null
        layout2 = null; editLayer = 0; parked1 = 0; parked2 = 0
        editing = null
        formEpoch++
    }

    /** «Редагувати»: усе з картки — в поля; «Оновити картку» замінить саме її (інший SKU — нова картка). */
    fun edit(card: ProductCard, comma: Boolean) {
        fill(card, comma)
        sku = card.sku
        ean = card.ean.orEmpty()
        editing = card
        _events.tryEmit(UiEvent.Editing(card))
    }

    /** Пробна розкладка: усе з картки — у поля, як «Редагувати», але без збереження (див. [trial]). */
    fun tryLayout(card: ProductCard, comma: Boolean) {
        trial = true
        fill(card, comma)
        sku = card.sku
        editing = null
    }

    /** «Нова за зразком»: усе з картки, крім SKU, — нова картка для іншого товару. */
    fun template(card: ProductCard, comma: Boolean) {
        fill(card, comma)
        sku = ""
        ean = ""
        editing = null
        _events.tryEmit(UiEvent.Template(card))
    }

    /** «Така сама коробка вже є» — узяти з неї все, крім SKU, який уже вписали. */
    fun takeFrom(card: ProductCard, comma: Boolean) {
        val keep = sku
        val keepEan = ean
        val ed = editing
        fill(card, comma)
        sku = keep
        ean = keepEan
        editing = ed
        _events.tryEmit(UiEvent.Template(card))
    }

    /** Усе зі збереженої картки — в поля (крім SKU). */
    private fun fill(card: ProductCard, comma: Boolean) {
        boxL = Num.metres(card.boxL, comma); boxW = Num.metres(card.boxW, comma); boxH = Num.metres(card.boxH, comma)
        boxKg = Num.kilos(card.boxG, comma)
        units = card.unitsPerBox.toString()
        unitL = card.unitL?.let { Num.metres(it, comma) }.orEmpty()
        unitW = card.unitW?.let { Num.metres(it, comma) }.orEmpty()
        unitH = card.unitH?.let { Num.metres(it, comma) }.orEmpty()
        unitKg = card.unitG?.let { Num.kilos(it, comma) }.orEmpty()
        adr = card.adr
        inner = card.inner
        longItem = card.longItem
        arrows = card.arrows
        palletBox = false
        // Збережено так, як коробка стояла (основа + висота) — лишаємо саме це положення.
        manualOrientation = Triple(card.boxL, card.boxW, card.boxH) to 0
        orientation = 0
        if (!card.adr) setHeight(card.heightLimit)
        setWeight(card.weightLimitG)
        setPallet(card.palletG > 0, if (card.palletG > 0) card.palletG else palletG)
        setOverhangMm(card.overhang)
        // Розкладка — та сама (і своя лишається своєю): автоперерахунок її не замінить, бо коробка та сама.
        layoutBox = card.plan
        layoutOverhang = card.overhang
        layoutLong = card.longItem
        layout = Layout.decode(card.layout)
        custom = card.customLayout
        layout2 = card.layout2?.let { Layout.decode(it) }
        layer2Custom = layout2 != null && layout2 != Layout.interlock(layout, card.plan)
        editLayer = 0
        parked1 = 0
        parked2 = 0
        layoutUniform = uniform
        selected = null
    }

    fun delete(card: ProductCard) {
        if (editing?.id == card.id) editing = null
        viewModelScope.launch {
            dao.delete(card)
            _events.tryEmit(UiEvent.Deleted(card))
        }
    }

    fun restore(card: ProductCard) {
        viewModelScope.launch { dao.insert(card) }
    }

    /** Усі картки — у файл (резервна копія). Повертає, скільки записано. */
    suspend fun exportTo(out: java.io.OutputStream): Int = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val cards = dao.snapshot()
        out.bufferedWriter(Charsets.UTF_8).use { it.write(com.blacklaunch.intrivo.intake.data.CardFile.write(cards)) }
        cards.size
    }

    /** Одна картка — у файл (поділитися: у кого є INTAKE, відкриє її у своїй історії). */
    suspend fun writeCard(card: ProductCard, out: java.io.File) = withContext(kotlinx.coroutines.Dispatchers.IO) {
        out.parentFile?.mkdirs()
        out.writeText(com.blacklaunch.intrivo.intake.data.CardFile.write(listOf(card)), Charsets.UTF_8)
    }

    /**
     * Картки з файлу (резервна копія чи картка, якою поділились) — в історію, лише нові. null — не файл INTAKE.
     * [Imported.added] — щойно додані (з id), [Imported.known] — ті, що вже були (з id наявних).
     */
    suspend fun importFrom(input: java.io.InputStream): Imported? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        val text = runCatching { input.bufferedReader(Charsets.UTF_8).use { it.readText() } }.getOrNull() ?: return@withContext null
        val cards = com.blacklaunch.intrivo.intake.data.CardFile.read(text) ?: return@withContext null
        val have = dao.snapshot().toMutableList()
        val added = mutableListOf<ProductCard>()
        val known = mutableListOf<ProductCard>()
        cards.forEach { c ->
            val old = have.firstOrNull { com.blacklaunch.intrivo.intake.data.CardFile.same(it, c) }
            if (old != null) {
                known += old
            } else {
                val saved = c.copy(id = dao.insert(c.copy(id = 0)))
                have += saved
                added += saved
            }
        }
        Imported(added, known)
    }

    data class Imported(val added: List<ProductCard>, val known: List<ProductCard>)

    companion object {
        const val MAX_SKU = 40
    }
}

/** Прокладка кожні [LIGHT_SHEET_EVERY] шари — для коробок легших за це (г)… */
const val LIGHT_SHEET_G = 5_000L
/** …і не вищих за це (мм, як стоять). */
const val LIGHT_SHEET_H_MM = 300
const val LIGHT_SHEET_EVERY = 3
