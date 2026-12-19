package com.blacklaunch.intrivo.glyph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.blacklaunch.intrivo.glyph.settings.AppSettings
import com.blacklaunch.intrivo.glyph.ui.AppRoot

/**
 * Glyph усередині Intrivo (з 0.9.9): кнопка QR у верхньому ряду відкриває весь Glyph — улюблені, генерація, форми,
 * історія, етикетки — як INTAKE і Tally. Теми, мова й підказки — спільні з Intrivo; дані Glyph — у своїх prefs `gl_…`,
 * базі `gl_qrcodes.db` і теках `gl_…`, тож нічого Intrivo не чіпають. «Назад» на головній вкладці — назад в Intrivo.
 */
@Composable
fun GlyphHost(onClose: () -> Unit, topBar: @Composable (onSettings: () -> Unit) -> Unit) {
    val context = LocalContext.current
    val vm: QrViewModel = viewModel()
    remember {
        com.blacklaunch.intrivo.glyph.ui.EnterAfter.load(context)
        com.blacklaunch.intrivo.glyph.ui.QrBrightness.init(AppSettings(context))
        true
    }
    // Пішли з Glyph — мелодія (якщо грає) м'яко стихає.
    DisposableEffect(Unit) { onDispose { com.blacklaunch.intrivo.glyph.ui.Melody.stop() } }
    AppRoot(vm, sharedText = null, onSharedConsumed = {}, onLanguageChanged = {}, onClose = onClose, topBar = topBar)
}
