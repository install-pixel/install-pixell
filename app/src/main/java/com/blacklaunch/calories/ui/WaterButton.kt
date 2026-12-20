package com.blacklaunch.calories.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blacklaunch.calories.R
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space

private val BUBBLE = 52.dp
private val ITEM_H = 46.dp
private val ITEM_GAP = 6.dp
private val MENU_GAP = 10.dp

/**
 * Кнопка води над лівим слотом. Тап — склянка. Затиснути — стовпчик кількостей:
 * ведеш палець угору й відпускаєш на потрібному; відпустив на самій кнопці — стовпчик лишається, можна тапнути.
 */
@Composable
fun WaterButton(glassMl: Int, visible: Boolean, bottom: Dp, onAdd: (Int) -> Unit) {
    // Знизу вгору: найближче до пальця — найменше.
    val amounts = listOf(50, glassMl, 500, 1000, 1500, 2000).distinct().sorted()
    var open by remember { mutableStateOf(false) }
    var hover by remember { mutableStateOf(-1) }
    val haptic = LocalHapticFeedback.current
    val add by rememberUpdatedState(onAdd)
    val glass by rememberUpdatedState(glassMl)
    val list by rememberUpdatedState(amounts)
    var pressed by remember { mutableStateOf(false) }
    val sc by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.5f, stiffness = 600f), label = "wb")

    if (!visible && open) open = false

    Box(Modifier.fillMaxSize()) {
        if (open) {
            Box(
                Modifier.fillMaxSize().background(Color(0x2226352C))
                    .clickable(remember { MutableInteractionSource() }, null) { open = false; hover = -1 },
            )
        }
        AnimatedVisibility(
            open && visible,
            enter = fadeIn(tween(150)) + expandVertically(tween(200), expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(150), shrinkTowards = Alignment.Bottom),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = Space.l, bottom = bottom + BUBBLE + MENU_GAP),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(ITEM_GAP)) {
                amounts.asReversed().forEach { ml ->
                    val i = amounts.indexOf(ml)
                    val sel = hover == i
                    Box(
                        Modifier
                            .height(ITEM_H)
                            .width(176.dp)
                            .shadow(if (sel) 8.dp else 4.dp, RoundedCornerShape(16.dp), ambientColor = Palette.Water, spotColor = Palette.Water)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (sel) Palette.Water else Palette.Card)
                            .clickable { add(ml); open = false; hover = -1 }
                            .padding(horizontal = Space.m),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        val name = when (ml) {
                            50 -> stringResource(R.string.water_sip)
                            glassMl -> stringResource(R.string.water_glass)
                            else -> null
                        }
                        Text(
                            if (name != null) "$name · ${waterAmount(ml)}" else waterAmount(ml),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (sel) Color.White else Palette.Ink,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        AnimatedVisibility(
            visible,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.align(Alignment.BottomStart).padding(start = Space.l + (SLOT - BUBBLE) / 2, bottom = bottom),
        ) {
            val label = stringResource(R.string.water_add)
            Box(
                Modifier
                    .size(BUBBLE)
                    .scale(sc)
                    .shadow(10.dp, CircleShape, ambientColor = Palette.Water, spotColor = Palette.Water)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(Palette.WaterTop, Palette.Water)))
                    .semantics { contentDescription = label }
                    .pointerInput(Unit) {
                        val step = (ITEM_H + ITEM_GAP).toPx()
                        val gap = MENU_GAP.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            pressed = true
                            val long = try {
                                withTimeout(viewConfiguration.longPressTimeoutMillis) { waitForUpOrCancellation() }
                                    .also { pressed = false }
                                    ?.let { add(glass); open = false }
                                false
                            } catch (_: PointerEventTimeoutCancellationException) {
                                true
                            }
                            if (!long) return@awaitEachGesture
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            open = true
                            hover = -1
                            while (true) {
                                val ev = awaitPointerEvent()
                                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed) break
                                val up = -ch.position.y - gap
                                val idx = if (up < 0) -1 else (up / step).toInt().takeIf { it in list.indices } ?: -1
                                if (idx != hover && idx >= 0) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                hover = idx
                                ch.consume()
                            }
                            pressed = false
                            if (hover >= 0) {
                                add(list[hover])
                                open = false
                            }
                            hover = -1
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { Icon(AppIcons.Glass, null, tint = Color.White, modifier = Modifier.size(26.dp)) }
        }
    }
}
