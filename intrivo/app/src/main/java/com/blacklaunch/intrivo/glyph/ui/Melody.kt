package com.blacklaunch.intrivo.glyph.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.blacklaunch.intrivo.R

/**
 * Маленький сюрприз: для одного особливого коду звучить коротка мелодія — коли цей код створюють (Enter / ✓) або
 * відкривають уже збережений. Ніде в інтерфейсі про це не сказано.
 *
 * Без «дурних» програвань: поки грає — повторний виклик нічого не робить (не починає спочатку й не накладається);
 * закрив код чи пішов із програми — мелодія м'яко стихає за мить.
 */
object Melody {
    private const val CODE = "210393"
    private const val FADE_MS = 450L
    private const val FADE_STEPS = 9

    private var player: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())

    fun matches(content: String): Boolean = content.trim() == CODE

    fun play(context: Context) {
        if (player != null) return
        main.removeCallbacksAndMessages(null)
        val p = runCatching {
            MediaPlayer.create(
                context.applicationContext,
                R.raw.gl_quiet_note,
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
                0,
            )
        }.getOrNull() ?: return
        player = p
        p.setOnCompletionListener { release() }
        runCatching { p.start() }.onFailure { release() }
    }

    /** М'яко стишити й зупинити (закрили код, програма пішла у фон). */
    fun stop() {
        val p = player ?: return
        main.removeCallbacksAndMessages(null)
        for (i in 1..FADE_STEPS) {
            main.postDelayed({
                if (player === p) {
                    val v = 1f - i.toFloat() / FADE_STEPS
                    runCatching { p.setVolume(v, v) }
                    if (i == FADE_STEPS) release()
                }
            }, FADE_MS * i / FADE_STEPS)
        }
    }

    private fun release() {
        val p = player ?: return
        player = null
        runCatching { p.stop() }
        runCatching { p.release() }
    }
}
