package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.ui.theme.Oled

/**
 * Нижня смуга кожної камери (з 0.9.8 — одна на всі: преадвайси, пошук, вузик, коробка в новому продукті). Місця сталі:
 * угорі — режими (якщо камера їх має), посередині — галерея ліворуч, затвор по центру, ліхтарик праворуч, унизу —
 * «Назад» праворуч, як на всіх екранах. Чого в цій камері нема, не малюється, але місце лишається — кнопки не
 * стрибають від камери до камери. Тло смуги доходить до самого низу екрана (під системну панель теж).
 *
 * [review] — замість ряду кнопок (той самий простір): напр. «Перезняти» / «Лишити» після кадру.
 * [bottom] — головна дія по центру (напр. «Готово (3)»); «Назад» праворуч лишається.
 */
@Composable
fun CameraBar(
    modifier: Modifier = Modifier,
    modes: List<String> = emptyList(),
    mode: Int = 0,
    onMode: (Int) -> Unit = {},
    onGallery: (() -> Unit)? = null,
    onShutter: (() -> Unit)? = null,
    shutterEnabled: Boolean = true,
    torch: Boolean = false,
    onTorch: (() -> Unit)? = null,
    onBack: () -> Unit,
    review: (@Composable RowScope.() -> Unit)? = null,
    bottom: (@Composable () -> Unit)? = null,
) {
    val haptics = LocalHaptics.current
    val page = Oled.palette.page
    val paper = Oled.palette.paper
    Column(
        modifier
            .fillMaxWidth()
            .drawBehind {
                if (paper) pencilStroke(2.dp.toPx(), 12.dp.toPx(), size.width - 12.dp.toPx(), seed = 23, alpha = 0.35f)
                else drawRect(Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.18f to page.copy(alpha = 0.85f), 1f to page))
            }
            .screenBottom()
            .padding(top = 20.dp),
    ) {
        // Режими — завжди в тому самому ряду; нема режимів — порожній ряд тієї ж висоти.
        Box(Modifier.fillMaxWidth().height(MODES_ROW).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            if (modes.size > 1) EqualRow {
                modes.forEachIndexed { i, m -> ChoiceChip(m, selected = mode == i) { haptics.tap(); onMode(i) } }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(BUTTONS_ROW).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (review != null) review()
            else {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (onGallery != null) RoundButton(Glyph.Gallery, stringResource(R.string.camera_gallery), onGallery, size = SIDE)
                    else Spacer(Modifier.size(SIDE))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (onShutter != null) RoundButton(Glyph.Shutter, stringResource(R.string.camera_shoot), onShutter, enabled = shutterEnabled, size = SHUTTER)
                    else Spacer(Modifier.size(SHUTTER))
                }
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (onTorch != null) RoundButton(Glyph.Flash, stringResource(R.string.flashlight), onTorch, ink = if (torch) SelectedInk else SheetInk, size = SIDE)
                    else Spacer(Modifier.size(SIDE))
                }
            }
        }
        // Як нижня смужка всюди (з 0.9.8.1): головна («Готово») — по центру під затвором, «Назад» — завжди праворуч.
        BarRow(
            Modifier.fillMaxWidth().padding(start = BAR_EDGE, end = BAR_EDGE, top = 8.dp, bottom = 10.dp + BAR_LIFT).heightIn(min = BAR_ROW),
            center = bottom,
            end = { SheetButton(stringResource(R.string.help_back), onBack) },
        )
    }
}

private val MODES_ROW = 48.dp
private val BUTTONS_ROW = 84.dp
private val SIDE = 52.dp
private val SHUTTER = 76.dp
