package com.blacklaunch.calories.ui

import androidx.annotation.StringRes
import com.blacklaunch.calories.R
import com.blacklaunch.calories.data.Entry
import com.blacklaunch.calories.data.Settings
import com.blacklaunch.calories.domain.HelperRules
import com.blacklaunch.calories.domain.Nutr
import com.blacklaunch.calories.domain.Say

/**
 * Помічниця: правила (коли і що) — у [HelperRules], тут лише текст.
 * Варіант фрази стабільний, поки стан не зміниться.
 */
object Helper {
    private fun texts(say: Say): IntArray = when (say) {
        Say.FIRST -> intArrayOf(R.string.helper_first)
        Say.BACK_LONG -> intArrayOf(R.string.helper_back_long)
        Say.GAP -> intArrayOf(R.string.helper_gap_1, R.string.helper_gap_2, R.string.helper_gap_3)
        Say.MORNING -> intArrayOf(R.string.helper_morning_1, R.string.helper_morning_2)
        Say.EMPTY_NOON -> intArrayOf(R.string.helper_empty_noon)
        Say.EMPTY_LATE -> intArrayOf(R.string.helper_empty_late)
        Say.WATER_MUCH -> intArrayOf(R.string.helper_water_much)
        Say.OVER -> intArrayOf(R.string.helper_over_1, R.string.helper_over_2)
        Say.JUST_SWEET -> intArrayOf(R.string.helper_just_sweet_1, R.string.helper_just_sweet_2)
        Say.JUST_FATTY -> intArrayOf(R.string.helper_just_fatty_1, R.string.helper_just_fatty_2)
        Say.JUST_RED -> intArrayOf(R.string.helper_red_1, R.string.helper_red_2, R.string.helper_red_3)
        Say.JUST_GREEN -> intArrayOf(R.string.helper_green_1, R.string.helper_green_2, R.string.helper_green_3)
        Say.SUGAR -> intArrayOf(R.string.helper_sugar)
        Say.SWEET_DAY -> intArrayOf(R.string.helper_junk)
        Say.FATTY_DAY -> intArrayOf(R.string.helper_fatty_day)
        Say.KETO -> intArrayOf(R.string.helper_keto)
        Say.FREQUENT -> intArrayOf(R.string.helper_frequent)
        Say.LOW -> intArrayOf(R.string.helper_low_1, R.string.helper_low_2)
        Say.GAIN_OK -> intArrayOf(R.string.helper_gain_ok)
        Say.ALMOST -> intArrayOf(R.string.helper_almost)
        Say.GOOD -> intArrayOf(R.string.helper_good_1, R.string.helper_good_2)
        Say.PAST_EMPTY -> intArrayOf(R.string.helper_past_empty)
        Say.PAST_OVER -> intArrayOf(R.string.helper_past_over)
        Say.PAST_LOW -> intArrayOf(R.string.helper_past_low)
        Say.PAST_GOOD -> intArrayOf(R.string.helper_past_good)
    }

    @StringRes
    fun pick(
        s: Settings, total: Nutr, entries: List<Entry>, history: List<Entry>,
        score: Float, isToday: Boolean, nowMs: Long, hour: Double, water: Int,
    ): Int {
        val ids = texts(HelperRules.pick(s, total, entries, history, score, isToday, nowMs, hour, if (s.waterOn) water else 0))
        val seed = (entries.size + (nowMs / 3_600_000L)).toInt()
        return ids[Math.floorMod(seed, ids.size)]
    }
}
