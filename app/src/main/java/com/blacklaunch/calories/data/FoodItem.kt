package com.blacklaunch.calories.data

import com.blacklaunch.calories.domain.Diet
import com.blacklaunch.calories.domain.Health
import com.blacklaunch.calories.domain.Nutr
import com.blacklaunch.calories.domain.PortionUnit
import com.blacklaunch.calories.domain.Rating

/** Єдина модель продукту для інтерфейсу: з каталогу, від користувача або «моя страва». */
data class FoodItem(
    val ref: String,
    val name: String,
    val brand: String?,
    val imageKey: String?,
    val emoji: String,
    val category: String,
    val per100: Nutr,
    val unit: PortionUnit,
    val unitGrams: Double,
    val packageGrams: Double?,
    val health: Health,
    val warn: Boolean,
    val tags: Set<String>,
    /** Вага однієї штуки, яку задав користувач («у пачці N шт» або «= 1 шт»); null — не задано. */
    val pieceGrams: Double? = null,
) {
    /** Калорійність типової порції (одна одиниця). */
    val unitKcal: Double get() = per100.kcal * unitGrams / 100.0
}

fun tagSet(s: String): Set<String> = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()

fun Food.localName(lang: String): String = when (lang) {
    "uk" -> nameUk ?: nameEn ?: namePl
    "en" -> nameEn ?: namePl
    else -> namePl
}

fun Food.toItem(lang: String, diet: Diet): FoodItem {
    val base = localName(lang)
    // Продукти OFF часто мають однакові назви («Mleko») — додаємо бренд.
    val name = if (brand != null && !base.contains(brand, ignoreCase = true)) "$base · $brand" else base
    val t = tagSet(tags)
    val per = Nutr(kcal, protein ?: 0.0, fat ?: 0.0, satFat ?: 0.0, carbs ?: 0.0, sugar ?: 0.0, salt ?: 0.0)
    return FoodItem(
        ref = "c:$id",
        name = name,
        brand = brand,
        imageKey = key ?: com.blacklaunch.calories.domain.ImageGuess.guess(base),
        emoji = emoji ?: Categories.emoji(category),
        category = category,
        per100 = per,
        unit = PortionUnit.of(unit ?: if (packageGrams != null) "package" else "grams"),
        unitGrams = unitGrams ?: packageGrams ?: 100.0,
        packageGrams = packageGrams,
        health = Rating.rate(category, per, t, nutriscore, nova, health, diet.strictSugar),
        warn = Rating.conflicts(diet, name, t),
        tags = t,
    )
}

fun UserFood.toItem(diet: Diet): FoodItem {
    val t = tagSet(tags)
    val per = Nutr(kcal, protein ?: 0.0, fat ?: 0.0, satFat ?: 0.0, carbs ?: 0.0, sugar ?: 0.0, salt ?: 0.0)
    return FoodItem(
        ref = "u:$id",
        name = name,
        brand = brand,
        imageKey = com.blacklaunch.calories.domain.ImageGuess.guess(name),
        emoji = Categories.emoji(category),
        category = category,
        per100 = per,
        unit = PortionUnit.of(unit),
        unitGrams = unitGrams,
        packageGrams = packageGrams,
        health = Rating.rate(category, per, t, nutriscore, nova, null, diet.strictSugar),
        warn = Rating.conflicts(diet, name, t),
        tags = t,
    )
}

fun Dish.toItem(items: List<DishItem>, diet: Diet): FoodItem {
    val grams = items.sumOf { it.grams }.coerceAtLeast(1.0)
    val total = items.fold(Nutr()) { a, i -> a + Nutr(i.kcal, i.protein, i.fat, i.satFat, i.carbs, i.sugar, i.salt) }
    val t = items.flatMap { tagSet(it.tags) }.toSet()
    // Колір страви — за часткою калорій з «червоних» і «жовтих» компонентів.
    val kcal = total.kcal.coerceAtLeast(1.0)
    val red = items.filter { it.health == 2 }.sumOf { it.kcal } / kcal
    val yellow = items.filter { it.health == 1 }.sumOf { it.kcal } / kcal
    val h = when {
        red > 0.4 -> Health.RED
        red + yellow > 0.5 -> Health.YELLOW
        else -> Health.GREEN
    }
    return FoodItem(
        ref = "d:$id",
        name = name,
        brand = null,
        imageKey = items.firstOrNull()?.imageKey,
        emoji = emoji,
        category = "dish",
        per100 = total.scale(100.0 / grams),
        unit = PortionUnit.PORTION,
        unitGrams = grams,
        packageGrams = null,
        health = h,
        warn = Rating.conflicts(diet, name, t) || items.any { Rating.conflicts(diet, it.name, tagSet(it.tags)) },
        tags = t,
    )
}

/** Категорії вбудованої бази: ключ → емодзі-заглушка (до ілюстрацій). Назви — у ресурсах cat_*. */
object Categories {
    val all = listOf(
        "fruit", "veg", "meat", "sides", "bread", "dairy", "salad",
        "soup", "dish", "sweets", "drinks", "snacks", "extras",
    )
    private val emojis = mapOf(
        "fruit" to "🍎", "veg" to "🥦", "meat" to "🍗", "sides" to "🍚", "bread" to "🍞",
        "dairy" to "🧀", "salad" to "🥗", "soup" to "🍲", "dish" to "🥟", "sweets" to "🍰",
        "drinks" to "🥤", "snacks" to "🥨", "extras" to "🫒", "other" to "🛒",
    )

    fun emoji(cat: String) = emojis[cat] ?: "🛒"
}
