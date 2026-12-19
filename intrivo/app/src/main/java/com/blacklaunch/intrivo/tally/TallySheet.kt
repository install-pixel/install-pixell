package com.blacklaunch.intrivo.tally

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.blacklaunch.intrivo.tally.settings.AppSettings
import com.blacklaunch.intrivo.tally.ui.AppRoot
import com.blacklaunch.intrivo.ui.LocalHaptics
import com.blacklaunch.intrivo.ui.VolumeKeys
import com.blacklaunch.intrivo.ui.screenTop
import com.blacklaunch.intrivo.ui.theme.Oled

/**
 * Калькулятор Tally на весь екран (з 0.9.4; у 0.9 — шторка на 72 %): той самий Tally — табло, клавіші, стрічка, палети.
 * Виїжджає знизу; ховається свайпом униз по смузі вгорі, «Назад» чи тією ж кнопкою «± =». Вираз і стрічка лишаються
 * (ViewModel живе з програмою, стрічка — у базі), під шторкою теж нічого не скидається.
 */
@Composable
fun TallySheet(open: Boolean, onClose: () -> Unit) {
    // Перший раз — лише коли вперше відкрили (до того Tally не створюємо).
    var used by remember { mutableStateOf(false) }
    if (open) used = true
    if (!used) return
    AnimatedVisibility(open, enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        )
    }
    AnimatedVisibility(
        open,
        enter = slideInVertically(tween(260)) { it },
        exit = slideOutVertically(tween(220)) { it },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Sheet(onClose)
        }
    }
}

@Composable
private fun Sheet(onClose: () -> Unit) {
    val context = LocalContext.current
    val vm: TallyViewModel = viewModel()
    val settings = remember { AppSettings(context) }
    var keyHaptics by remember { mutableStateOf(settings.keyHaptics) }
    LaunchedEffect(Unit) {
        com.blacklaunch.intrivo.tally.ui.Helper.on = settings.helper
        com.blacklaunch.intrivo.tally.ui.Helper.tourShown = settings.tourShown
    }
    // Гучність, поки шторка відкрита, — не гортає коди під нею.
    DisposableEffect(Unit) {
        val before = VolumeKeys.handler
        VolumeKeys.handler = { true }
        onDispose { VolumeKeys.handler = before }
    }
    BackHandler { onClose() }
    // На весь екран (з 0.9.4): на 72 % висоти стрічка й палети не гортались.
    Column(
        Modifier
            .fillMaxSize()
            .background(Oled.palette.page)
            .screenTop()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        // Смуга вгорі: ручка (свайп униз — сховати) і та сама кнопка «± =» праворуч — закрити.
        Box(
            Modifier.fillMaxWidth().height(44.dp).pointerInput(Unit) {
                var dy = 0f
                detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy > 60.dp.toPx()) onClose() }) { _, d -> dy += d }
            },
        ) {
            Box(Modifier.align(Alignment.Center).width(44.dp).height(4.dp).background(Oled.TextSecondary.copy(alpha = 0.5f), CircleShape))
            CalcButton(true, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.calc_close), onClose, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
        }
        Box(Modifier.fillMaxSize()) {
            AppRoot(vm, keyHaptics = keyHaptics, onKeyHaptics = { keyHaptics = it; settings.keyHaptics = it }, onLanguageChanged = { (context as? android.app.Activity)?.recreate() }, inSheet = true)
        }
    }
}

/** Кнопка калькулятора: «±» і «=», як на іконці Tally. */
@Composable
fun CalcButton(on: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    val ink = if (on) Oled.Confirm else Oled.TextSecondary
    Box(
        modifier.size(40.dp).clip(CircleShape).clickable { haptics.tap(); onClick() }.semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(22.dp)) {
            val u = size.width / 24f
            val w = 1.8f * u
            fun l(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(ink, Offset(x1 * u, y1 * u), Offset(x2 * u, y2 * u), w, StrokeCap.Round)
            l(7f, 3f, 7f, 11f); l(3f, 7f, 11f, 7f); l(3f, 13.5f, 11f, 13.5f)
            l(13f, 14f, 21f, 14f); l(13f, 19f, 21f, 19f)
        }
    }
}

