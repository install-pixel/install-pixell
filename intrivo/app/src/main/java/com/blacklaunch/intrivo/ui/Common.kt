package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import java.text.DecimalFormatSymbols

/** Кома чи крапка — як заведено в мові телефону (у нас: uk, pl — кома; en — крапка). */
fun decimalComma(): Boolean = DecimalFormatSymbols.getInstance().decimalSeparator == ','

/** Кружечок: порожній або з галочкою (рядок прийнято). */
@Composable
internal fun CheckCircle(on: Boolean) {
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .pencilFrame(13.dp, seed = 31, alpha = if (on) 0.9f else 0.45f, ink = if (on) SelectedInk else SheetInk),
        contentAlignment = Alignment.Center,
    ) {
        if (on) GlyphIcon(Glyph.Save, null, tint = SelectedInk, size = 16.dp)
    }
}

/**
 * Нижня смужка екрана з головною дією: «⋯» ліворуч, праворуч — «Назад» і синя дія поруч, однакової висоти.
 * Усе в одному ряду під пальцем — замість окремої маленької кнопки над смужкою «Назад».
 */
@Composable
fun ActionBar(
    action: String,
    /** Галочка на головній дії — лише коли вона щось завершує («SKU прийнято»), з 0.9.4. */
    mark: Boolean = false,
    onAction: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onMore: (() -> Unit)? = null,
    /** «Назад» такого ж розміру, як головна (з 0.8: екран кодів — «Назад» / «Далі» під пальцем). */
    even: Boolean = false,
) {
    val paper = com.blacklaunch.intrivo.ui.theme.Oled.palette.paper
    val page = com.blacklaunch.intrivo.ui.theme.Oled.palette.page
    androidx.compose.foundation.layout.Row(
        modifier
            .fillMaxWidth()
            .drawBehind {
                if (paper) pencilStroke(2.dp.toPx(), 12.dp.toPx(), size.width - 12.dp.toPx(), seed = 23, alpha = 0.35f)
                else drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.45f to page, 1f to page))
            }
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
    ) {
        if (onMore != null) RoundButton(Glyph.More, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.more), onMore, size = 48.dp)
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        SheetButton(
            androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.help_back), onBack,
            modifier = if (even) Modifier.heightIn(min = 52.dp).widthIn(min = 132.dp) else Modifier,
        )
        // Головна дія — більша (з 0.7): у неї влучаєш на ходу, однією рукою.
        SheetButton(
            action, onAction, tone = Tone.Confirm, enabled = enabled, mark = mark,
            modifier = Modifier.heightIn(min = 52.dp).widthIn(min = 132.dp),
        )
    }
}

/** Місце праворуч у заголовках екранів поверх головного — під кнопку калькулятора (0.9.4), щоб вона ні на що не лягала. */
internal val CALC_GAP = 60.dp

/** Висота смуги вгорі екранів без заголовка — під ту саму кнопку. */
internal val CALC_TOP = 52.dp
