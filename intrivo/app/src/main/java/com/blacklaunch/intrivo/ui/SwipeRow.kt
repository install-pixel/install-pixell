package com.blacklaunch.intrivo.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlinx.coroutines.launch

/**
 * Рядок зі свайпом уліво «Видалити» (як у Tally, INTAKE і EdgeGlyph): лише рух уліво; видаляє довгий свайп
 * (≈ пів ширини), «Видалити» проявляється за рядком. Відпустив раніше — рядок пружно вертається. Після видалення —
 * банер «Повернути» (робить той, хто кличе).
 */
@Composable
fun SwipeRow(id: Long, enabled: Boolean, onDelete: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    val fade = with(LocalDensity.current) { 56.dp.toPx() }
    Box(modifier.fillMaxWidth().onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }) {
        val progress = (-offset.value / (width * DELETE_SWIPE)).coerceIn(0f, 1f)
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val edge = size.width + offset.value
                    val e0 = (edge / size.width).coerceIn(0f, 1f)
                    val e1 = ((edge + fade) / size.width).coerceIn(0f, 1f)
                    drawRect(Brush.horizontalGradient(0f to Color.Transparent, e0 to Color.Transparent, e1 to Color.Black, 1f to Color.Black), blendMode = BlendMode.DstIn)
                },
        ) {
            Row(
                Modifier.align(Alignment.CenterEnd).padding(end = 20.dp).graphicsLayer {
                    alpha = progress
                    val sc = 0.85f + 0.15f * progress
                    scaleX = sc
                    scaleY = sc
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.delete), color = if (progress >= 1f) Oled.Danger else Oled.Danger.copy(alpha = 0.75f), fontSize = 17.sp)
                Spacer(Modifier.width(8.dp))
                GlyphIcon(Glyph.Delete, null, tint = Oled.Danger)
            }
        }
        Box(
            Modifier
                .graphicsLayer { translationX = offset.value }
                .pointerInput(id, enabled) {
                    if (!enabled) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var start = 0f
                        val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                            if (over < 0f) {
                                change.consume()
                                start = over
                            }
                        } ?: return@awaitEachGesture
                        var reached = false
                        scope.launch { offset.snapTo((offset.value + start).coerceIn(-width, 0f)) }
                        horizontalDrag(drag.id) { change ->
                            val next = (offset.value + change.positionChange().x).coerceIn(-width, 0f)
                            val now = -next >= width * DELETE_SWIPE
                            if (now != reached) haptics.tick()
                            reached = now
                            scope.launch { offset.snapTo(next) }
                            change.consume()
                        }
                        scope.launch {
                            if (-offset.value >= width * DELETE_SWIPE) {
                                offset.animateTo(-width, tween(CLOSE_MS))
                                onDelete()
                                // Повернули («Повернути») — рядок знову на місці.
                                offset.snapTo(0f)
                            } else {
                                offset.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    }
                },
        ) { content() }
    }
}

private const val DELETE_SWIPE = 0.5f
