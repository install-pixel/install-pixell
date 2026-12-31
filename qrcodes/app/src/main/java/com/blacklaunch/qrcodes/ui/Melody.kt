package com.blacklaunch.qrcodes.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.blacklaunch.qrcodes.R

/**
 * Маленький сюрприз для однієї людини: для одного особливого коду звучить коротка мелодія. Щоб її не почув хтось
 * випадковий, збігтися має все: код — рівно ці цифри, збережений, приватний і відкритий відбитком чи PIN. Ніде в
 * інтерфейсі про це не сказано.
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

    /** [locked] — у телефоні є блокування екрана, тож приватне справді відкрили відбитком чи PIN. */
    fun answers(code: com.blacklaunch.qrcodes.data.QrCode, locked: Boolean): Boolean = locked && code.isPrivate && !code.isForm && code.content.trim() == CODE

    fun play(context: Context) {
        if (player != null) return
        main.removeCallbacksAndMessages(null)
        val p = runCatching {
            MediaPlayer.create(
                context.applicationContext,
                R.raw.quiet_note,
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
