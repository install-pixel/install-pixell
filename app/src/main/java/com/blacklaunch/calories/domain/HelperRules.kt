package com.blacklaunch.calories.domain

import com.blacklaunch.calories.data.Entry
import com.blacklaunch.calories.data.Settings

/** Що сказати помічниці. Кожна фраза — лише за конкретної причини (див. [HelperRules.pick]). */
enum class Say {
    FIRST, BACK_LONG, GAP, MORNING, EMPTY_NOON, EMPTY_LATE,
    WATER_MUCH, OVER, JUST_SWEET, JUST_FATTY, JUST_RED, JUST_GREEN,
    SUGAR, SWEET_DAY, FATTY_DAY, KETO, FREQUENT, LOW, GAIN_OK, ALMOST, GOOD,
    PAST_EMPTY, PAST_OVER, PAST_LOW, PAST_GOOD,
}

/** Що за їжа в записі — за поживністю на 100 г (категорії в записі немає). */
object FoodKind {
    private fun per100(e: Entry, v: Double) = if (e.grams > 0) v * 100.0 / e.grams else 0.0

    /** Солодощі / випічка: багато цукру й не «зелене» (фрукти, навіть фініки, сюди не потрапляють). */
    fun sweet(e: Entry): Boolean = e.health != Health.GREEN.ordinal && per100(e, e.sugar) > 15.0

    /** Жирне / солоне: ковбаса, сир, фастфуд. */
    fun fatty(e: Entry): Boolean = e.health == Health.RED.ordinal && !sweet(e) &&
        (per100(e, e.satFat) > 5.0 || per100(e, e.salt) > 1.5 || per100(e, e.fat) > 20.0)
}

object HelperRules {
    /** Записи, між якими менше 40 хв, — один прийом їжі (сніданок з 4 продуктів — не 4 перекуси). */
    fun meals(entries: List<Entry>): Int {
        var n = 0
        var last = Long.MIN_VALUE
        entries.map { it.time }.sorted().forEach { t ->
            if (last == Long.MIN_VALUE || t - last > 40 * 60_000L) n++
            last = t
        }
        return n
    }

    fun pick(
        s: Settings,
        total: Nutr,
        entries: List<Entry>,
        history: List<Entry>,
        score: Float,
        isToday: Boolean,
        nowMs: Long,
        hour: Double,
        water: Int = 0,
    ): Say {
        val goal = s.kcalGoal.coerceAtLeast(1)
        val ratio = total.kcal / goal
        val gain = s.goal == Goal.GAIN
        val mood = DayMoodCalc.mood(ratio, s.goal, score, hour)

        if (!isToday) return when {
            entries.isEmpty() -> Say.PAST_EMPTY
            mood == DayMood.OVER -> Say.PAST_OVER
            ratio < 0.6 -> Say.PAST_LOW
            else -> Say.PAST_GOOD
        }
        if (history.isEmpty()) return Say.FIRST

        val lastAny = history.maxOf { it.time }
        if ((nowMs - lastAny) / 3_600_000.0 >= 24) return Say.BACK_LONG

        if (entries.isEmpty() && WaterLimits.state(water, s.waterGoal) == WaterState.MUCH) return Say.WATER_MUCH
        if (entries.isEmpty()) return when {
            hour < 11 -> Say.MORNING
            hour < 14 -> Say.EMPTY_NOON
            else -> Say.EMPTY_LATE
        }

        val lastToday = entries.maxBy { it.time }
        val gapH = (nowMs - lastToday.time) / 3_600_000.0
        if (gapH >= 6 && hour in 8.0..22.0) return Say.GAP
        if (WaterLimits.state(water, s.waterGoal) == WaterState.MUCH) return Say.WATER_MUCH
        if (!gain && ratio > 1.05) return Say.OVER

        // Реакція на щойно записане — саме про цю їжу.
        if (nowMs - lastToday.time < 15 * 60_000L) {
            when {
                FoodKind.sweet(lastToday) -> return Say.JUST_SWEET
                FoodKind.fatty(lastToday) -> return Say.JUST_FATTY
                lastToday.health == Health.RED.ordinal -> return Say.JUST_RED
            }
        }

        val kcal = total.kcal.coerceAtLeast(1.0)
        val sweets = entries.filter(FoodKind::sweet)
        val sweetSugar = sweets.sumOf { it.sugar }
        // Цукор понад ліміт і здебільшого із солодощів (не з фруктів).
        if (total.sugar > s.sugarLimit && sweetSugar >= total.sugar * 0.5) return Say.SUGAR
        if (sweets.size >= 2 && sweets.sumOf { it.kcal } / kcal >= 0.3) return Say.SWEET_DAY
        if (entries.filter(FoodKind::fatty).sumOf { it.kcal } / kcal >= 0.45) return Say.FATTY_DAY
        if (s.diet.keto && total.carbs > s.carbs) return Say.KETO
        // Часто перекушує: багато окремих прийомів, і останні — не овочі/фрукти.
        if (meals(entries) >= 6 && entries.sortedByDescending { it.time }.take(2).any { it.health != Health.GREEN.ordinal }) return Say.FREQUENT
        if (mood == DayMood.LOW) return Say.LOW
        if (nowMs - lastToday.time < 15 * 60_000L && lastToday.health == Health.GREEN.ordinal) return Say.JUST_GREEN
        if (gain && ratio > 1.0) return Say.GAIN_OK
        if (ratio >= 0.85 && hour < 20) return Say.ALMOST
        return Say.GOOD
    }
}
