package com.blacklaunch.intrivo.glyph.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.blacklaunch.intrivo.ui.theme.Oled

/**
 * Повзунок у стилі програми (як шкала програвання в лаунчері).
 *  - «Аркуш»: уся шкала — тонка тьмяна, ледь хвиляста лінія олівцем, вибране — товстіший штрих по ній, повзунок —
 *    кружечок, обведений олівцем.
 *  - «Скло»: рівна тонка світла лінія, вибране — яскравіше, повзунок — скляна кнопка зі світлим кантом.
 * Дотик — одразу туди, тягнути — плавно. [valueRange] — як у звичайного повзунка.
 */
@Composable
fun HandSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val change by rememberUpdatedState(onValueChange)
    val range by rememberUpdatedState(valueRange)
    val haptics = LocalHaptics.current
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(1e-6f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val ink = if (enabled) Oled.TextPrimary else Oled.TextSecondary
    Canvas(
        modifier
            .height(36.dp)
            .then(
                if (!enabled) {
                    Modifier
                } else {
                    Modifier.pointerInput(Unit) {
                        val pad = 12.dp.toPx()
                        fun valueAt(x: Float): Float {
                            val f = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                            return range.start + f * (range.endInclusive - range.start)
                        }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            haptics.tick()
                            change(valueAt(down.position.x))
                            while (true) {
                                val event = awaitPointerEvent()
                                val c = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) break
                                c.consume()
                                change(valueAt(c.position.x))
                            }
                        }
                    }
                },
            ),
    ) {
        val pad = 12.dp.toPx()
        val y = size.height / 2
        val start = pad
        val end = size.width - pad
        val x = start + (end - start) * fraction
        run {
            drawLine(ink.copy(alpha = 0.22f), Offset(start, y), Offset(end, y), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            if (x > start) drawLine(ink.copy(alpha = 0.9f), Offset(start, y), Offset(x, y), 3.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val r = 9.dp.toPx()
            drawCircle(Oled.Knob, r, Offset(x, y))
            drawCircle(Oled.Glint, r, Offset(x, y), style = Stroke(1.2.dp.toPx()))
        }
    }
}
