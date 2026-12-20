package com.blacklaunch.calories.domain

/** Перевірка однієї порції на явну помилку чи небезпечну кількість. */
enum class Sanity { OK, WARN, BLOCK }

object Limits {
    /** Межа «точно забагато за раз» у грамах (мл) для категорії; понад ×3 — неможливо. */
    private fun warnGrams(category: String): Double = when (category) {
        "fruit", "veg", "salad" -> 1500.0
        "drinks" -> 3000.0
        "soup" -> 2000.0
        "extras" -> 250.0        // соуси, олія, масло
        "snacks" -> 400.0        // горіхи, чипси
        "sweets" -> 600.0
        "bread" -> 800.0
        "meat", "dish", "sides" -> 1500.0
        "dairy" -> 2000.0        // молоко, кефір
        else -> 1500.0
    }

    /** Межа на кількість штук/тарілок у кроку панелі. */
    const val MAX_QTY = 20.0

    fun check(category: String, grams: Double, kcal: Double, salt: Double): Sanity {
        val w = warnGrams(category)
        return when {
            grams > w * 3 || kcal > 8000 || salt > 30 -> Sanity.BLOCK
            grams > w || kcal > 2500 || salt > 10 -> Sanity.WARN
            else -> Sanity.OK
        }
    }
}
