package com.blacklaunch.qrcodes.ui

import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.compositionLocalOf

/**
 * Єдиний вібровідгук (як у Black Glass): легкий «тап» на натисканнях,
 * сильніший — на довгому натисканні. Вимикається одним перемикачем у налаштуваннях.
 */
class Haptics(private val view: View?, private val enabled: Boolean) {
    /**
     * Натискання: кнопка, перемикач, пункт меню. Кожна тема — своя на дотик (THEMES.md 15.5): обсидіан — чіткий
     * скляний клац, іній — ледь відчутний м'який дотик, досьє — механічне «клац-клац» клавіші (натиснув і відпустив).
     */
    fun tap() {
        when (com.blacklaunch.qrcodes.ui.theme.Oled.palette.feel) {
            com.blacklaunch.qrcodes.ui.theme.Feel.OBSIDIAN -> perform(HapticFeedbackConstants.VIRTUAL_KEY)
            com.blacklaunch.qrcodes.ui.theme.Feel.FROST -> perform(HapticFeedbackConstants.CLOCK_TICK)
            com.blacklaunch.qrcodes.ui.theme.Feel.KEY -> {
                perform(HapticFeedbackConstants.KEYBOARD_TAP)
                if (enabled) view?.postDelayed({ view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY_RELEASE) }, KEY_RELEASE_MS)
            }
        }
    }

    /** Збережено, готово: чітке «так». */
    fun confirm() = perform(if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)

    /** Видалено: глухий «тук» — річ пішла (Android 11+; раніше — як довге натискання). */
    fun delete() = perform(if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.GESTURE_END else HapticFeedbackConstants.LONG_PRESS)

    /** Не вийшло (немає місця, не та дія): коротке подвійне «ні». */
    fun reject() = perform(if (android.os.Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS)

    /** Довге натискання: меню програми, налаштування, початок перетягування. */
    fun longPress() = perform(HapticFeedbackConstants.LONG_PRESS)

    /** Перемикання профілю свайпом. */
    fun tick() = perform(HapticFeedbackConstants.CLOCK_TICK)

    private companion object {
        const val KEY_RELEASE_MS = 55L
    }

    private fun perform(type: Int) {
        if (enabled) view?.performHapticFeedback(type)
    }
}

val LocalHaptics = compositionLocalOf { Haptics(view = null, enabled = false) }
