package com.blacklaunch.calories.ui

import androidx.annotation.StringRes
import com.blacklaunch.calories.R
import com.blacklaunch.calories.data.Entry
import com.blacklaunch.calories.data.Settings
import com.blacklaunch.calories.domain.DayMood
import com.blacklaunch.calories.domain.DayMoodCalc
import com.blacklaunch.calories.domain.Goal
import com.blacklaunch.calories.domain.Health
import com.blacklaunch.calories.domain.Nutr

/**
 * Помічниця-тренерка: обирає одну фразу за станом дня, паузою від останнього запису
 * і звичками (рідко/часто їсть). Варіант фрази стабільний, поки стан не зміниться.
 */
object Helper {
    @StringRes
    fun pick(
        s: Settings,
        total: Nutr,
        entries: List<Entry>,
        history: List<Entry>,
        score: Float,
        isToday: Boolean,
        nowMs: Long,
        hour: Double,
    ): Int {
        val goal = s.kcalGoal.coerceAtLeast(1)
        val ratio = total.kcal / goal
        val gain = s.goal == Goal.GAIN
        val mood = DayMoodCalc.mood(ratio, s.goal, score, hour)

        if (!isToday) return when {
            entries.isEmpty() -> R.string.helper_past_empty
            mood == DayMood.OVER -> R.string.helper_past_over
            ratio < 0.6 -> R.string.helper_past_low
            else -> R.string.helper_past_good
        }
        if (history.isEmpty()) return R.string.helper_first

        val last = history.maxOf { it.time }
        val gapH = (nowMs - last) / 3_600_000.0
        val seed = (entries.size + (nowMs / 3_600_000L)).toInt()
        fun v(vararg ids: Int) = ids[Math.floorMod(seed, ids.size)]

        val red = entries.filter { it.health == Health.RED.ordinal }.sumOf { it.kcal }
        val lastToday = entries.maxByOrNull { it.time }
        val justAte = lastToday != null && nowMs - lastToday.time < 15 * 60_000L

        return when {
            gapH >= 24 -> R.string.helper_back_long
            gapH >= 6 && hour in 8.0..22.0 -> v(R.string.helper_gap_1, R.string.helper_gap_2, R.string.helper_gap_3)
            entries.isEmpty() -> if (hour < 11) v(R.string.helper_morning_1, R.string.helper_morning_2) else R.string.helper_empty_late
            !gain && ratio > 1.05 -> v(R.string.helper_over_1, R.string.helper_over_2)
            total.sugar > s.sugarLimit -> R.string.helper_sugar
            justAte && lastToday!!.health == Health.RED.ordinal -> v(R.string.helper_red_1, R.string.helper_red_2, R.string.helper_red_3)
            total.kcal > 0 && red / total.kcal > 0.45 -> R.string.helper_junk
            s.diet.keto && total.carbs > s.carbs -> R.string.helper_keto
            // Часто перекушує: багато записів сьогодні.
            entries.size >= 7 -> R.string.helper_frequent
            // Рідко їсть: помітно відстає від графіка.
            mood == DayMood.LOW -> v(R.string.helper_low_1, R.string.helper_low_2)
            justAte && lastToday!!.health == Health.GREEN.ordinal -> v(R.string.helper_green_1, R.string.helper_green_2, R.string.helper_green_3)
            gain && ratio > 1.0 -> R.string.helper_gain_ok
            ratio >= 0.85 -> R.string.helper_almost
            else -> v(R.string.helper_good_1, R.string.helper_good_2)
        }
    }
}
