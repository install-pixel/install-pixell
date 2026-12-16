package com.blacklaunch.intrivo.intake.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlin.math.abs
import kotlin.math.sign

/** Найшвидше обертання (градусів за секунду) при повністю відхиленій ручці. */
private const val YAW_DEG_PER_S = 150f
private const val PITCH_DEG_PER_S = 90f
/** За скільки секунд швидкість доганяє ручку (і згасає, коли відпустив) — розгін і гальмування плавні, як подіум. */
private const val EASE_S = 0.1f
/** Мертва зона посередині (частка радіуса) — легкий дотик не крутить. */
private const val DEAD_ZONE = 0.08f

/**
 * Джойстик, як у сенсорних іграх: тягнеш ручку — палета крутиться, тим швидше, чим далі відхилив (м'яко біля
 * центру — можна точно навести). Вліво / вправо — навколо палети, угору — більше збоку, униз — більше згори.
 * Дотик без руху — [onTap] (вид зверху). Кольори — з палітри теми.
 */
@Composable
fun Joystick(
    description: String,
    onTurn: (dYaw: Float, dPitch: Float) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
    /** Ручку відпустили після обертання: швидкість (градусів за секунду) — щоб докрутити до зручного кута. null — просто гальмувати. */
    onRelease: ((vYaw: Float, vPitch: Float) -> Unit)? = null,
) {
    val haptics = LocalHaptics.current
    var knob by remember { mutableStateOf(Offset.Zero) } // -1…1 по обох осях
    var held by remember { mutableStateOf(false) }
    // Чи цей дотик крутив (а не просто торкнувся — тоді це «знову зверху», докручувати не треба).
    val turned = remember { booleanArrayOf(false) }
    val turn by rememberUpdatedState(onTurn)
    val tap by rememberUpdatedState(onTap)
    val release by rememberUpdatedState(onRelease)
    // Поки ручку тримають (і ще мить після — плавне гальмування) — щокадру крутимо зі швидкістю за відхиленням.
    // Швидкість не стрибає за пальцем, а мʼяко його доганяє: обертання рівне, без посмикувань.
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { held }.collect { on -> if (on) spinLoop({ held }, { knob }, { dy, dp -> turn(dy, dp) }, release?.let { r -> { vy: Float, vp: Float -> if (turned[0]) r(vy, vp) } }) }
    }
    Canvas(
        modifier
            .size(size)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    val r = this.size.width / 2f
                    val centre = Offset(r, r)
                    var moved = false
                    turned[0] = false
                    held = true
                    haptics.tick()
                    fun set(p: Offset) {
                        val v = (p - centre) / (r * 0.72f)
                        val len = v.getDistance()
                        knob = if (len > 1f) v / len else v
                        if (len > DEAD_ZONE) { moved = true; turned[0] = true }
                    }
                    set(down.position)
                    while (true) {
                        val e = awaitPointerEvent()
                        val c = e.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        set(c.position)
                        c.consume()
                    }
                    held = false
                    knob = Offset.Zero
                    if (!moved) { haptics.tap(); tap() }
                }
            },
    ) {
        val tone = Oled.palette
        val r = this.size.width / 2f
        val c = Offset(r, r)
        drawCircle(tone.text.copy(alpha = 0.05f), r - 1.dp.toPx(), c)
        drawCircle(tone.text.copy(alpha = 0.35f), r - 1.dp.toPx(), c, style = Stroke(1.dp.toPx()))
        // Стрілки на чотири боки — що джойстик крутить.
        val a = 5.dp.toPx()
        val e = r - 9.dp.toPx()
        val ink = tone.text.copy(alpha = 0.45f)
        fun tri(tip: Offset, dir: Offset) {
            val n = Offset(-dir.y, dir.x)
            drawPath(Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(tip.x - dir.x * a + n.x * a * 0.8f, tip.y - dir.y * a + n.y * a * 0.8f)
                lineTo(tip.x - dir.x * a - n.x * a * 0.8f, tip.y - dir.y * a - n.y * a * 0.8f)
                close()
            }, ink)
        }
        tri(Offset(c.x + e, c.y), Offset(1f, 0f))
        tri(Offset(c.x - e, c.y), Offset(-1f, 0f))
        tri(Offset(c.x, c.y - e), Offset(0f, -1f))
        tri(Offset(c.x, c.y + e), Offset(0f, 1f))
        // Ручка.
        val k = c + knob * (r * 0.72f) * 0.62f
        val kr = r * 0.38f
        drawCircle(tone.accent.copy(alpha = if (held) 0.45f else 0.25f), kr, k)
        drawCircle(tone.accent, kr, k, style = Stroke(1.4.dp.toPx()))
    }
}

private suspend fun spinLoop(held: () -> Boolean, knob: () -> Offset, turn: (Float, Float) -> Unit, release: ((Float, Float) -> Unit)?) {
    var last = withFrameNanos { it }
    var vx = 0f
    var vy = 0f
    while (true) {
        val now = withFrameNanos { it }
        val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f)
        last = now
        fun curve(v: Float): Float {
            val a = ((abs(v) - DEAD_ZONE) / (1f - DEAD_ZONE)).coerceIn(0f, 1f)
            return sign(v) * Math.pow(a.toDouble(), 1.4).toFloat()
        }
        val h = held()
        val tx = if (h) curve(knob().x) else 0f
        val ty = if (h) curve(knob().y) else 0f
        val k = 1f - kotlin.math.exp(-dt / EASE_S)
        vx += (tx - vx) * k
        vy += (ty - vy) * k
        // Відпустили: хто вміє докручувати — докручує сам (від цієї швидкості), інакше — плавно гальмуємо.
        if (!h && release != null) { release(vx * YAW_DEG_PER_S, vy * PITCH_DEG_PER_S); break }
        if (!h && abs(vx) < 0.01f && abs(vy) < 0.01f) break
        if (vx != 0f || vy != 0f) turn(vx * YAW_DEG_PER_S * dt, vy * PITCH_DEG_PER_S * dt)
    }
}
