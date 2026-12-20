package com.blacklaunch.calories.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.blacklaunch.calories.CaloriesApp
import com.blacklaunch.calories.data.Dish
import com.blacklaunch.calories.data.DishItem
import com.blacklaunch.calories.data.Entry
import com.blacklaunch.calories.data.FoodItem
import com.blacklaunch.calories.data.Recent
import com.blacklaunch.calories.data.Settings
import com.blacklaunch.calories.data.UserFood
import com.blacklaunch.calories.domain.Portion
import com.blacklaunch.calories.domain.PortionUnit
import com.blacklaunch.calories.domain.Size
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale

/** Що відкрито в панелі порції. */
enum class PanelMode { ADD, EDIT, DISH_ADD, DISH_EDIT }

data class PanelState(
    val item: FoodItem,
    val portion: Portion,
    val mode: PanelMode,
    val entry: Entry? = null,
    /** Позиція компонента в редакторі страви (для DISH_EDIT). */
    val index: Int = -1,
    /** Звідки відкрито — ключ спільного елемента картинки. */
    val origin: String = "",
)

/** Компонент страви, що редагується. */
data class DishPart(val item: FoodItem, val portion: Portion)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val c = app as CaloriesApp
    private val repo = c.repo
    private val prefs = c.prefs

    val settings: StateFlow<Settings> = prefs.settings

    private val dietFlow = settings.map { it.diet }

    val lang: String
        get() = settings.value.lang.ifEmpty {
            Locale.getDefault().language.let { if (it in setOf("uk", "pl", "en")) it else "en" }
        }

    private val _day = MutableStateFlow(LocalDate.now().toEpochDay())
    val day: StateFlow<Long> = _day.asStateFlow()

    private val langFlow = settings.map { s ->
        s.lang.ifEmpty { Locale.getDefault().language.let { if (it in setOf("uk", "pl", "en")) it else "en" } }
    }.distinctUntilChanged()

    val entries: StateFlow<List<Entry>> = _day.flatMapLatest { repo.entries(it, langFlow) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Скільки води випито за обраний день, мл. */
    val water: StateFlow<Int> = _day.flatMapLatest { repo.water(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun addWater(ml: Int) {
        val day = _day.value
        viewModelScope.launch {
            val id = repo.addWater(day, ml)
            lastDeleted = Undo.WaterAdd(id, ml)
        }
    }

    /** Останні записи за всі дні — для помічниці (паузи, частота їжі). */
    val history: StateFlow<List<Entry>> = repo.history(120)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recents: StateFlow<List<Recent>> = repo.recents(dietFlow, langFlow)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dishes: StateFlow<List<Pair<Dish, FoodItem>>> = repo.dishes(dietFlow)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val dishDraft = DishDraft()

    var panel by mutableStateOf<PanelState?>(null)
        private set

    var searchQuery by mutableStateOf("")
        private set
    var searchResults by mutableStateOf<List<FoodItem>>(emptyList())
        private set
    private var searchJob: Job? = null

    var categoryItems by mutableStateOf<List<FoodItem>>(emptyList())
        private set

    /** Останнє видалене — для «Повернути». */
    var lastDeleted by mutableStateOf<Undo?>(null)
        private set

    var offCount by mutableStateOf(0)
        private set

    init {
        viewModelScope.launch { offCount = runCatching { repo.offCount() }.getOrDefault(0) }
    }

    fun updateSettings(f: (Settings) -> Settings) = prefs.update(f)

    // ---------- Дні ----------

    val today: Long get() = LocalDate.now().toEpochDay()
    fun prevDay() { _day.value -= 1 }
    fun nextDay() { if (_day.value < today) _day.value += 1 }
    fun goToday() { _day.value = today }

    // ---------- Пошук і категорії ----------

    fun search(q: String) {
        searchQuery = q
        searchJob?.cancel()
        if (q.trim().length < 2) {
            searchResults = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(180)
            searchResults = repo.search(q, lang, settings.value.diet)
        }
    }

    fun openCategory(cat: String) {
        categoryItems = emptyList()
        viewModelScope.launch { categoryItems = repo.category(cat, lang, settings.value.diet) }
    }

    // ---------- Панель порції ----------

    /** Якщо продукт не має «людської» одиниці, а користувач задав вагу штуки — відкриваємо одразу штуками. */
    fun defaultPortion(item: FoodItem): Portion {
        val pg = item.pieceGrams
        if (pg != null && item.unit in setOf(PortionUnit.GRAMS, PortionUnit.PACKAGE, PortionUnit.PORTION)) return Portion(PortionUnit.PIECE, 1.0, Size.M, pg)
        return Portion(item.unit, 1.0, Size.M, item.unitGrams)
    }

    private fun withPiece(item: FoodItem): FoodItem =
        if (item.unit == PortionUnit.PIECE) item else prefs.pieceGrams(item.ref)?.let { item.copy(pieceGrams = it) } ?: item

    fun piecesInPack(item: FoodItem): Int = prefs.piecesInPack(item.ref)

    /** «У пачці N шт»: вага штуки = пачка / N; лишаємось на вкладці «Упаковка», поруч з'являється «Шт». */
    fun setPiecesInPack(n: Int) {
        val p = panel ?: return
        val pkg = p.item.packageGrams ?: return
        val g = pkg / n
        prefs.setPiece(p.item.ref, g, n)
        panel = p.copy(item = p.item.copy(pieceGrams = g))
    }

    /** «= 1 шт»: поточна вага в грамах стає вагою штуки, переходимо на штуки. */
    fun savePieceFromGrams() {
        val p = panel ?: return
        val g = p.portion.grams.takeIf { it > 0 } ?: return
        prefs.setPiece(p.item.ref, g, 0)
        panel = p.copy(item = p.item.copy(pieceGrams = g), portion = Portion(PortionUnit.PIECE, 1.0, Size.M, g))
    }

    fun openAdd(item: FoodItem, portion: Portion? = null, origin: String = "", forDish: Boolean = false) {
        val it = withPiece(item)
        panel = PanelState(it, portion ?: defaultPortion(it), if (forDish) PanelMode.DISH_ADD else PanelMode.ADD, origin = origin)
    }

    fun openEdit(e: Entry) {
        viewModelScope.launch {
            val p = Portion.decode(e.portion, e.grams)
            val g = e.grams.coerceAtLeast(1.0)
            val unitGrams = if (p.unit == PortionUnit.GRAMS) 100.0 else g / (p.qty * p.size.k)
            val item = FoodItem(
                ref = e.ref, name = e.name, brand = null, imageKey = e.imageKey, emoji = e.emoji, category = "",
                per100 = com.blacklaunch.calories.domain.Nutr(e.kcal, e.protein, e.fat, e.satFat, e.carbs, e.sugar, e.salt).scale(100.0 / g),
                unit = p.unit, unitGrams = unitGrams, packageGrams = null,
                health = com.blacklaunch.calories.domain.Health.entries[e.health.coerceIn(0, 2)],
                warn = false, tags = com.blacklaunch.calories.data.tagSet(e.tags),
            )
            panel = PanelState(item, p, PanelMode.EDIT, entry = e, origin = "e:${e.id}")
        }
    }

    fun openDishPart(index: Int, part: DishPart) {
        panel = PanelState(withPiece(part.item), part.portion, PanelMode.DISH_EDIT, index = index, origin = "dp:$index")
    }

    fun setPortion(p: Portion) {
        panel = panel?.copy(portion = p)
    }

    fun closePanel() {
        panel = null
    }

    /** Підтвердження панелі. Для страви повертає компонент, інакше null. */
    fun confirmPanel(): Pair<PanelState, DishPart>? {
        val p = panel ?: return null
        panel = null
        return when (p.mode) {
            PanelMode.ADD -> {
                viewModelScope.launch { repo.add(p.item, p.portion, _day.value) }
                null
            }
            PanelMode.EDIT -> {
                viewModelScope.launch { p.entry?.let { repo.update(it, p.item, p.portion) } }
                null
            }
            PanelMode.DISH_ADD, PanelMode.DISH_EDIT -> p to DishPart(p.item, p.portion)
        }
    }

    fun delete(e: Entry) {
        lastDeleted = Undo.EntryDel(e)
        viewModelScope.launch { repo.delete(e) }
    }

    fun undoDelete() {
        val u = lastDeleted ?: return
        lastDeleted = null
        viewModelScope.launch {
            when (u) {
                is Undo.EntryDel -> repo.restore(u.entry)
                is Undo.DishDel -> repo.restoreDish(u.dish, u.items)
                is Undo.WaterAdd -> repo.removeWater(u.id)
            }
        }
    }

    fun clearUndo() {
        lastDeleted = null
    }

    // ---------- Штрих-код ----------

    suspend fun findBarcode(code: String): FoodItem? = repo.byBarcode(code, lang, settings.value.diet)

    suspend fun fetchOnline(code: String): com.blacklaunch.calories.data.Lookup =
        repo.fetchOnline(code, lang, settings.value.diet)

    /** Продукт з етикетки (на 100 г): зберегти й одразу відкрити панель порції. */
    fun addLabelFood(f: ManualForm) {
        viewModelScope.launch {
            val item = repo.addUserFood(
                UserFood(
                    code = f.code.takeIf { it.isNotBlank() }, name = f.name.trim(), kcal = f.kcal ?: return@launch,
                    protein = f.p, fat = f.f, satFat = f.sf, carbs = f.c, sugar = f.sugar, salt = f.salt,
                    unit = "grams", unitGrams = 100.0,
                ),
            ) ?: return@launch
            openAdd(item, null, "l")
        }
    }

    // ---------- Вручну ----------

    fun addManual(name: String, kcal: Double, grams: Double?, protein: Double?, fat: Double?, carbs: Double?, code: String? = null) {
        val g = grams?.takeIf { it > 0 } ?: 100.0
        val k = 100.0 / g
        viewModelScope.launch {
            val item = repo.addUserFood(
                UserFood(
                    code = code?.takeIf { it.isNotBlank() },
                    name = name.trim(), kcal = kcal * k, protein = protein?.times(k), fat = fat?.times(k),
                    carbs = carbs?.times(k), unit = "portion", unitGrams = g,
                ),
            ) ?: return@launch
            repo.add(item, Portion(PortionUnit.PORTION, 1.0, Size.M, g), _day.value)
        }
    }

    // ---------- Мої страви ----------

    suspend fun loadDish(id: Long): Pair<Dish, List<DishPart>>? {
        val d = dishes.value.firstOrNull { it.first.id == id }?.first ?: return null
        val diet = settings.value.diet
        val parts = repo.dishItems(id).map { i ->
            val g = i.grams.coerceAtLeast(1.0)
            val per100 = com.blacklaunch.calories.domain.Nutr(i.kcal, i.protein, i.fat, i.satFat, i.carbs, i.sugar, i.salt).scale(100.0 / g)
            val saved = i.portion.takeIf { it.isNotBlank() }?.let { Portion.decode(it, g) }
            // Живий продукт дає справжні одиниці (Шт / Упаковка); поживність — знімок зі страви.
            val live = repo.byRef(i.ref, lang, diet)
            val item = if (live != null) {
                withPiece(live.copy(per100 = per100, imageKey = i.imageKey ?: live.imageKey, emoji = i.emoji, health = com.blacklaunch.calories.domain.Health.entries[i.health.coerceIn(0, 2)]))
            } else {
                val p = saved ?: Portion(PortionUnit.GRAMS, g / 100.0, Size.M, g)
                FoodItem(
                    ref = i.ref, name = i.name, brand = null, imageKey = i.imageKey, emoji = i.emoji, category = "",
                    per100 = per100,
                    unit = p.unit, unitGrams = if (p.unit == PortionUnit.GRAMS) 100.0 else g / (p.qty * p.size.k), packageGrams = null,
                    health = com.blacklaunch.calories.domain.Health.entries[i.health.coerceIn(0, 2)],
                    warn = false, tags = com.blacklaunch.calories.data.tagSet(i.tags),
                )
            }
            DishPart(item, saved ?: guessPortion(item, g))
        }
        return d to parts
    }

    /** Старі складники (лише грами): якщо вага рівно ділиться на штуки — показуємо штуками. */
    private fun guessPortion(item: FoodItem, g: Double): Portion {
        val piece = if (item.unit == PortionUnit.PIECE) item.unitGrams else item.pieceGrams
        if (piece != null && piece > 0) {
            val q = Math.round(g / piece * 2) / 2.0
            if (q >= 0.5 && kotlin.math.abs(q * piece - g) <= g * 0.02) return Portion(PortionUnit.PIECE, q, Size.M, g)
        }
        return Portion(PortionUnit.GRAMS, g / 100.0, Size.M, g)
    }

    fun saveDish(id: Long, name: String, parts: List<DishPart>) {
        val items = parts.map { (it_, p) ->
            val n = it_.per100.scale(p.grams / 100.0)
            DishItem(
                dishId = 0, ref = it_.ref, name = it_.name, imageKey = it_.imageKey, emoji = it_.emoji, grams = p.grams,
                kcal = n.kcal, protein = n.protein, fat = n.fat, satFat = n.satFat, carbs = n.carbs, sugar = n.sugar,
                salt = n.salt, health = it_.health.ordinal, tags = it_.tags.joinToString(","), portion = p.encode(),
            )
        }
        val emoji = parts.firstOrNull()?.item?.emoji ?: "🍽️"
        viewModelScope.launch { repo.saveDish(Dish(id = id, name = name.trim(), emoji = emoji), items) }
    }

    fun deleteDish(id: Long) {
        val dish = dishes.value.firstOrNull { it.first.id == id }?.first
        viewModelScope.launch {
            val items = repo.dishItems(id)
            repo.deleteDish(id)
            if (dish != null) lastDeleted = Undo.DishDel(dish, items)
        }
    }
}

/** Що можна повернути після видалення. */
sealed interface Undo {
    data class EntryDel(val entry: Entry) : Undo
    data class DishDel(val dish: Dish, val items: List<DishItem>) : Undo
    /** Не видалення, а щойно додана вода: «+250 мл · Повернути». */
    data class WaterAdd(val id: Long, val ml: Int) : Undo
}
