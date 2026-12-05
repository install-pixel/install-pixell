package com.blacklaunch.qrcodes.ui

import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.compositionLocalOf
import com.blacklaunch.qrcodes.ui.theme.Feel
import com.blacklaunch.qrcodes.ui.theme.Oled

/**
 * Вібровідгук (THEMES.md 15.5): кожна тема — свій матеріал і на дотик, а кожна подія — своя «фраза».
 *
 * Фрази складаються з примітивів вібромотора (Android 11+, якщо телефон їх уміє: клац, тик, глухий удар, наростання,
 * спад). Де примітивів немає — найближчий стандартний відгук системи. Вібрує як «дотик» (USAGE_TOUCH), тож
 * вимкнений у системі відгук на дотик вимикає й наш.
 *
 * - Midnight (полярна ніч, обсидіан): чіткий короткий клац, як камінь об камінь.
 * - Northern (морозний ранок, іній): ледь відчутне потріскування льоду — два тихі тики.
 * - Noir / Ivory (таємний архів, клавіша): справжня клавіша — тверде «клац» униз і легке «тик» угору.
 */
class Haptics(private val view: View?, private val enabled: Boolean) {
    private val vibrator: Vibrator? by lazy {
        val c = view?.context ?: return@lazy null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            c.getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            c.getSystemService(Vibrator::class.java)
        }
    }

    /**
     * Натискання: кнопка, перемикач, пункт меню. Три теми — три різні на дотик матеріали (впізнати із заплющеними очима):
     * Midnight — один чистий дзвінкий клац; Northern — тихе потріскування льоду (кілька дрібних тиків); Chronicle —
     * важка механічна клавіша: глухе «тук» униз і різке «клац» угору.
     */
    fun tap() = when (Oled.palette.feel) {
        Feel.OBSIDIAN -> phrase(HapticFeedbackConstants.VIRTUAL_KEY, P.CLICK to 1f)
        Feel.FROST -> phrase(HapticFeedbackConstants.CLOCK_TICK, P.TICK to 0.35f, P.LOW_TICK at 26 to 0.55f, P.TICK at 30 to 0.25f, P.LOW_TICK at 34 to 0.3f)
        Feel.KEY -> phrase(HapticFeedbackConstants.KEYBOARD_TAP, P.THUD to 0.9f, P.CLICK at 85 to 1f)
    }

    /** Збережено, готово: наростання й упевнене «так». */
    fun confirm() = when (Oled.palette.feel) {
        Feel.OBSIDIAN -> phrase(confirmFallback, P.QUICK_RISE to 0.7f, P.CLICK at 30 to 1f)
        Feel.FROST -> phrase(confirmFallback, P.SLOW_RISE to 0.5f, P.TICK at 60 to 0.9f, P.TICK at 60 to 0.5f)
        // Досьє: головне «так» дає сам штамп, коли лягає на сповіщення ([stamp]).
        Feel.KEY -> phrase(confirmFallback, P.CLICK to 0.7f)
    }

    /** Штамп «ЗБЕРЕЖЕНО» лягає на сповіщення: важкий удар печатки й відлуння. */
    fun stamp() = phrase(confirmFallback, P.THUD to 1f, P.THUD at 110 to 0.4f)

    /** Видалено, прибрано: річ «падає» — спад і глухий удар. */
    fun delete() = phrase(
        if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.GESTURE_END else HapticFeedbackConstants.LONG_PRESS,
        P.QUICK_FALL to 1f, P.THUD at 40 to 1f,
    )

    /** Не вийшло (немає місця, не та дія): різке подвійне «ні». */
    fun reject() = when (Oled.palette.feel) {
        Feel.KEY -> phrase(rejectFallback, P.THUD to 1f, P.THUD at 120 to 1f)
        else -> phrase(rejectFallback, P.CLICK to 1f, P.CLICK at 110 to 1f)
    }

    /** Довге натискання: меню, початок перетягування — предмет «піднявся» під пальцем. */
    fun longPress() = when (Oled.palette.feel) {
        Feel.KEY -> phrase(HapticFeedbackConstants.LONG_PRESS, P.THUD to 1f, P.QUICK_RISE at 30 to 0.6f)
        Feel.FROST -> phrase(HapticFeedbackConstants.LONG_PRESS, P.SLOW_RISE to 0.6f, P.LOW_TICK at 20 to 0.8f)
        Feel.OBSIDIAN -> phrase(HapticFeedbackConstants.LONG_PRESS, P.QUICK_RISE to 0.8f, P.CLICK at 20 to 0.9f)
    }

    /** Дрібний крок: перетягування через межу, перемикання сторінки. */
    fun tick() = when (Oled.palette.feel) {
        Feel.FROST -> phrase(HapticFeedbackConstants.CLOCK_TICK, P.LOW_TICK to 0.8f)
        Feel.KEY -> phrase(HapticFeedbackConstants.CLOCK_TICK, P.CLICK to 0.5f)
        Feel.OBSIDIAN -> phrase(HapticFeedbackConstants.CLOCK_TICK, P.TICK to 0.9f)
    }

    private val rejectFallback = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS

    private val confirmFallback = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY

    /** Один примітив фрази: що, через скільки мс після попереднього, з якою силою. */
    private data class Step(val primitive: Int, val delay: Int, val scale: Float)

    /** Примітиви (значення з VibrationEffect.Composition, щоб код компілювався й на старших API). */
    private object P {
        const val CLICK = 1
        const val THUD = 2
        const val SPIN = 3
        const val QUICK_RISE = 4
        const val SLOW_RISE = 5
        const val QUICK_FALL = 6
        const val TICK = 7
        const val LOW_TICK = 8
    }

    private infix fun Int.at(delay: Int) = this to delay
    private infix fun Pair<Int, Int>.to(scale: Float) = Step(first, second, scale)
    private infix fun Int.to(scale: Float) = Step(this, 0, scale)

    // Значення примітивів передаємо числами (рівні константам VibrationEffect.Composition) — лінт цього не бачить.
    @android.annotation.SuppressLint("WrongConstant")
    private fun phrase(fallback: Int, vararg steps: Step) {
        if (!enabled || view == null) return
        val v = vibrator
        if (Build.VERSION.SDK_INT >= 30 && v != null && v.hasVibrator()) {
            val ids = steps.map { it.primitive }.distinct().toIntArray()
            if (runCatching { v.areAllPrimitivesSupported(*ids) }.getOrDefault(false)) {
                val effect = VibrationEffect.startComposition().apply {
                    steps.forEach { addPrimitive(it.primitive, it.scale.coerceIn(0f, 1f), it.delay) }
                }.compose()
                val ok = runCatching {
                    if (Build.VERSION.SDK_INT >= 33) {
                        v.vibrate(effect, android.os.VibrationAttributes.createForUsage(android.os.VibrationAttributes.USAGE_TOUCH))
                    } else {
                        @Suppress("DEPRECATION")
                        v.vibrate(effect, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                    }
                }.isSuccess
                if (ok) return
            }
        }
        view.performHapticFeedback(fallback)
    }
}

val LocalHaptics = compositionLocalOf { Haptics(view = null, enabled = false) }
