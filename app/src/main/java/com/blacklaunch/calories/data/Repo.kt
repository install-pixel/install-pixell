package com.blacklaunch.calories.data

import com.blacklaunch.calories.domain.Diet
import com.blacklaunch.calories.domain.Health
import com.blacklaunch.calories.domain.Nutr
import com.blacklaunch.calories.domain.Portion
import com.blacklaunch.calories.domain.PortionUnit
import com.blacklaunch.calories.domain.Rating
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.text.Normalizer

/** Продукт у «Нещодавніх» разом з останньою порцією — щоб додати за 2 тапи. */
data class Recent(val item: FoodItem, val last: Portion, val count: Int)

/** Результат пошуку за штрих-кодом онлайн. */
sealed interface Lookup {
    data class Hit(val item: FoodItem) : Lookup
    data object Miss : Lookup
    data object Failed : Lookup
}

class Repo(private val catalog: CatalogDb, private val user: UserDb) {
    private val foods = catalog.foods()
    private val dao = user.dao()

    fun entries(day: Long, lang: Flow<String>): Flow<List<Entry>> =
        combine(dao.entries(day), lang) { list, l -> localize(list, l) }
    fun history(limit: Int): Flow<List<Entry>> = dao.lastEntries(limit)

    /**
     * Запис зберігає назву мовою, якою його додали. Для вбудованих продуктів каталогу
     * показуємо назву поточною мовою (решта — знімок як є: OFF, мої продукти, страви).
     */
    private suspend fun localize(list: List<Entry>, lang: String): List<Entry> {
        val ids = list.mapNotNull { e -> e.ref.takeIf { it.startsWith("c:") }?.substring(2)?.toLongOrNull() }.distinct()
        if (ids.isEmpty()) return list
        val names = foods.byIds(ids).filter { it.source == 0 }.associate { "c:${it.id}" to it.localName(lang) }
        return list.map { e -> names[e.ref]?.let { e.copy(name = it) } ?: e }
    }

    fun recents(diet: Flow<Diet>, lang: Flow<String>): Flow<List<Recent>> =
        combine(dao.lastEntries(400), diet, lang) { raw, d, l ->
            val list = localize(raw, l)
            val now = System.currentTimeMillis()
            list.groupBy { it.ref }.map { (_, es) ->
                val last = es.first()
                val ageDays = (now - last.time) / 86_400_000.0
                val score = es.size * 1.0 + 6.0 / (1.0 + ageDays)
                score to Recent(fromEntry(last, d), Portion.decode(last.portion, last.grams), es.size)
            }.sortedByDescending { it.first }.take(30).map { it.second }
        }

    /** FoodItem з останнього запису: той самий продукт, та сама граматура однієї одиниці. */
    private fun fromEntry(e: Entry, diet: Diet): FoodItem {
        val p = Portion.decode(e.portion, e.grams)
        val g = e.grams.coerceAtLeast(1.0)
        val t = tagSet(e.tags)
        val unitGrams = (g / (p.qty * p.size.k)).takeIf { it.isFinite() && it > 0 } ?: g
        return FoodItem(
            ref = e.ref, name = e.name, brand = null, imageKey = e.imageKey ?: com.blacklaunch.calories.domain.ImageGuess.guess(e.name), emoji = e.emoji,
            category = "", per100 = Nutr(e.kcal, e.protein, e.fat, e.satFat, e.carbs, e.sugar, e.salt).scale(100.0 / g),
            unit = p.unit, unitGrams = if (p.unit == PortionUnit.GRAMS) 100.0 else unitGrams, packageGrams = null,
            health = Health.entries[e.health.coerceIn(0, 2)], warn = Rating.conflicts(diet, e.name, t), tags = t,
        )
    }

    suspend fun category(cat: String, lang: String, diet: Diet): List<FoodItem> =
        foods.builtinByCategory(cat).map { it.toItem(lang, diet) }

    suspend fun search(query: String, lang: String, diet: Diet): List<FoodItem> {
        val q = normalize(query)
        if (q.length < 2) return emptyList()
        // Кілька слів — у будь-якому порядку («ser plastry» знайде «Ser gouda plastry»).
        val words = q.split(' ').filter { it.length >= 2 }.ifEmpty { listOf(q) }
        val key = words.maxBy { it.length }
        val mine = dao.searchUserFoods(query.trim().lowercase().split(' ').maxBy { it.length })
            .filter { f -> val t = normalize(f.name + " " + (f.brand ?: "")); words.all { it in t } }
            .map { it.toItem(diet) }
        val cat = (if (words.size == 1) foods.search(q, 60) else foods.search(key, 600).filter { f -> words.all { it in f.search } }.take(60))
            .map { it.toItem(lang, diet) }
        return (mine + cat).distinctBy { it.ref }
    }

    /** Спершу мої продукти, потім каталог; UPC-A (12 цифр) і EAN-13 з нулем попереду — той самий код. */
    suspend fun byBarcode(code: String, lang: String, diet: Diet): FoodItem? {
        val variants = buildList {
            add(code)
            if (code.length == 12) add("0$code")
            if (code.length == 13 && code.startsWith("0")) add(code.substring(1))
        }
        for (c in variants) dao.userFoodByCode(c)?.let { return it.toItem(diet) }
        for (c in variants) foods.byCode(c)?.let { return it.toItem(lang, diet) }
        return null
    }

    /** Запит до OFF; знайдене зберігаємо як мій продукт — наступного разу знайдеться без мережі. */
    suspend fun fetchOnline(code: String, lang: String, diet: Diet): Lookup =
        when (val r = OffOnline.fetch(code, lang)) {
            is OffOnline.Result.Found -> addUserFood(r.food)?.let { Lookup.Hit(it) } ?: Lookup.Failed
            OffOnline.Result.NotFound -> Lookup.Miss
            OffOnline.Result.Failed -> Lookup.Failed
        }

    suspend fun offCount(): Int = foods.offCount()

    fun water(day: Long): Flow<Int> = dao.waterDay(day)
    suspend fun addWater(day: Long, ml: Int, time: Long = System.currentTimeMillis()): Long = dao.insert(Water(day = day, time = time, ml = ml))
    suspend fun removeWater(id: Long) = dao.deleteWater(id)

    /** Живий продукт за посиланням «c:» / «u:» — щоб знати його одиниці (штука, упаковка). */
    suspend fun byRef(ref: String, lang: String, diet: Diet): FoodItem? {
        val id = ref.substring(2).toLongOrNull() ?: return null
        return when {
            ref.startsWith("c:") -> foods.byId(id)?.toItem(lang, diet)
            ref.startsWith("u:") -> dao.userFood(id)?.toItem(diet)
            else -> null
        }
    }

    fun dishes(diet: Flow<Diet>): Flow<List<Pair<Dish, FoodItem>>> =
        combine(dao.dishes(), dao.allDishItems(), diet) { ds, items, d ->
            val byDish = items.groupBy { it.dishId }
            ds.map { it to it.toItem(byDish[it.id].orEmpty(), d) }
        }

    suspend fun dishItems(id: Long) = dao.dishItems(id)
    suspend fun saveDish(d: Dish, items: List<DishItem>) = dao.saveDish(d, items)
    suspend fun deleteDish(id: Long) = dao.removeDish(id)
    suspend fun restoreDish(d: Dish, items: List<DishItem>) = dao.restoreDish(d, items)

    suspend fun addUserFood(f: UserFood): FoodItem? {
        val id = dao.insert(f)
        return dao.userFood(id)?.toItem(Diet())
    }

    suspend fun add(item: FoodItem, portion: Portion, day: Long, time: Long = System.currentTimeMillis()): Long =
        dao.insert(entryOf(item, portion, day, time))

    suspend fun update(old: Entry, item: FoodItem, portion: Portion) =
        dao.update(entryOf(item, portion, old.day, old.time).copy(id = old.id))

    suspend fun delete(e: Entry) = dao.delete(e)
    suspend fun restore(e: Entry) = dao.insert(e)

    private fun entryOf(item: FoodItem, p: Portion, day: Long, time: Long): Entry {
        val n = item.per100.scale(p.grams / 100.0)
        return Entry(
            day = day, time = time, ref = item.ref, name = item.name, imageKey = item.imageKey,
            emoji = item.emoji, grams = p.grams, portion = p.encode(),
            kcal = n.kcal, protein = n.protein, fat = n.fat, satFat = n.satFat, carbs = n.carbs,
            sugar = n.sugar, salt = n.salt, health = item.health.ordinal, tags = item.tags.joinToString(","),
        )
    }

    companion object {
        /** Пошуковий ключ: нижній регістр без діакритики (ł → l). Те саме робить tools/build_catalog.py. */
        fun normalize(s: String): String {
            val n = Normalizer.normalize(s.lowercase().trim(), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
            return n.replace('ł', 'l').replace("ё", "е").replace("й", "и")
        }
    }
}

/** Підсумки дня. */
fun List<Entry>.total(): Nutr = fold(Nutr()) { a, e -> a + Nutr(e.kcal, e.protein, e.fat, e.satFat, e.carbs, e.sugar, e.salt) }
