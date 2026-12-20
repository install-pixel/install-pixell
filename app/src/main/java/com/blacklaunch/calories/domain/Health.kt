package com.blacklaunch.calories.domain

/** Колір корисності продукту. */
enum class Health { GREEN, YELLOW, RED }

/** Дієти та обмеження користувача. */
data class Diet(
    val vegetarian: Boolean = false,
    val vegan: Boolean = false,
    val keto: Boolean = false,
    val glutenFree: Boolean = false,
    val lactoseFree: Boolean = false,
    val strictSugar: Boolean = false,
    /** Теги небажаного: spicy, tomato, citrus, chocolate, alcohol, hotdrink, redfood. */
    val avoidTags: Set<String> = emptySet(),
    /** Власні слова небажаного (шукаються в назві). */
    val avoidWords: List<String> = emptyList(),
)

object Rating {
    private val greenCats = setOf("veg", "fruit")
    private val redCats = setOf("sweets", "snacks")

    /**
     * Правила без ML: категорія + цукор / насичені жири / сіль на 100 г (світлофор FSA),
     * Nutri-Score і NOVA з Open Food Facts. [override] — ручна оцінка з вбудованої бази.
     */
    fun rate(
        category: String,
        per100: Nutr,
        tags: Set<String>,
        nutriscore: String?,
        nova: Int?,
        override: Int?,
        strictSugar: Boolean,
        isDrink: Boolean = category == "drinks",
    ): Health {
        if (strictSugar && "sweetfruit" in tags) return Health.RED
        if (override != null) return Health.entries[override.coerceIn(0, 2)]

        // Світлофор: для напоїв пороги вдвічі нижчі.
        val d = if (isDrink) 2.0 else 1.0
        var points = 0
        points += level(per100.sugar, 5.0 / d, 22.5 / d)
        points += level(per100.satFat, 1.5 / d, 5.0 / d)
        points += level(per100.salt, 0.3 / d, 1.5 / d)
        if (per100.kcal > 450) points += 1

        val ns = nutriscore?.lowercase()
        when (ns) {
            "a" -> points -= 2
            "b" -> points -= 1
            "d" -> points += 1
            "e" -> points += 2
        }
        if (nova == 4) points += 1
        if (category in greenCats) points -= 2
        if (category in redCats) points += 1
        if ("alcohol" in tags) points += 2

        // Солодкі напої (кола, лимонади) — червоні навіть без інших ознак; сік (~9 г) лишається жовтим.
        if (isDrink && per100.sugar > 10.0 && "alcohol" !in tags) return Health.RED

        val highCount = listOf(
            per100.sugar > 22.5 / d, per100.satFat > 5.0 / d, per100.salt > 1.5 / d,
        ).count { it }
        return when {
            highCount >= 2 || points >= 3 -> Health.RED
            points >= 1 || highCount == 1 -> Health.YELLOW
            else -> Health.GREEN
        }
    }

    private fun level(v: Double, mid: Double, high: Double) = when {
        v > high -> 2
        v > mid -> 1
        else -> 0
    }

    /** Чи суперечить продукт дієті / списку небажаного (попереджувальна позначка). */
    fun conflicts(diet: Diet, name: String, tags: Set<String>): Boolean {
        if (diet.vegan && tags.any { it in setOf("meat", "fish", "dairy", "egg", "honey", "nonvegan") }) return true
        if (diet.vegetarian && tags.any { it in setOf("meat", "fish", "nonveg") }) return true
        if (diet.glutenFree && "gluten" in tags && "gf" !in tags) return true
        if (diet.lactoseFree && "lactose" in tags && "lf" !in tags) return true
        if (diet.avoidTags.any { it in tags }) return true
        val low = name.lowercase()
        return diet.avoidWords.any { it.isNotBlank() && low.contains(stem(it.trim().lowercase())) }
    }

    /** Основа слова для пошуку з відмінками: «кінза» → «кінз» (кінзою), «cebula» → «cebul» (cebulą). */
    fun stem(w: String): String = when {
        w.contains(' ') -> w
        w.length >= 7 -> w.dropLast(2)
        w.length >= 5 -> w.dropLast(1)
        else -> w
    }
}

/** Загальна оцінка дня 0 (чудово) … 1 (дуже погано) для кольору дня. */
object DayScore {
    fun score(
        total: Nutr,
        kcalGoal: Int,
        goal: Goal,
        redKcal: Double,
        sugarLimit: Int,
    ): Float {
        if (total.kcal <= 0.0 || kcalGoal <= 0) return 0f
        val ratio = total.kcal / kcalGoal
        // Перевищення норми: для набору — м'якше і лише від +25 %.
        val over = when (goal) {
            Goal.GAIN -> ((ratio - 1.25) / 0.5).coerceIn(0.0, 1.0) * 0.5
            else -> ((ratio - 1.0) / 0.3).coerceIn(0.0, 1.0)
        }
        val redShare = (redKcal / total.kcal)
        val junk = ((redShare - 0.15) / 0.45).coerceIn(0.0, 1.0)
        val sugar = if (sugarLimit > 0) ((total.sugar / sugarLimit - 1.0) / 1.0).coerceIn(0.0, 1.0) else 0.0
        val s = over * 0.5 + junk * 0.3 + sugar * 0.2 + over * junk * 0.3
        return s.coerceIn(0.0, 1.0).toFloat()
    }
}

/** Настрій дня для картки на головному: від нього залежить її колір. */
enum class DayMood { GOOD, LOW, WARN, OVER }

object DayMoodCalc {
    /**
     * Очікувана частка норми до цієї години: 7:00 — 0, 21:00 — уся.
     * [hour] — для минулих днів передавати 24.
     */
    fun expected(hour: Double): Double = ((hour - 7.0) / 14.0).coerceIn(0.0, 1.0)

    fun mood(ratio: Double, goal: Goal, score: Float, hour: Double): DayMood {
        val gain = goal == Goal.GAIN
        return when {
            !gain && ratio > 1.08 -> DayMood.OVER
            gain && ratio > 1.35 -> DayMood.WARN
            score > 0.45f -> DayMood.WARN
            !gain && ratio > 0.97 -> DayMood.WARN
            // «Замало»: помітно відстаєш від графіка (з обіду, щоб зранку не лякати).
            hour >= 12.0 && ratio < expected(hour) - if (gain) 0.2 else 0.35 -> DayMood.LOW
            else -> DayMood.GOOD
        }
    }
}
