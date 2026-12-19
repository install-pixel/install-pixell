package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn

import androidx.compose.foundation.basicMarquee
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
 * Нижня смужка — однакові місця на всіх екранах (з 0.9.4.2): ліворуч 1) лупа, 2) «⋯» (немає лупи — місце лишається
 * порожнім, щоб «⋯» не стрибало); праворуч «Назад» і синя дія поруч, однакової висоти. Без дії «Назад» — праворуч.
 */
@Composable
fun ActionBar(
    action: String? = null,
    /** Галочка на головній дії — лише коли вона щось завершує («SKU прийнято»), з 0.9.4. */
    mark: Boolean = false,
    onAction: () -> Unit = {},
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onMore: (() -> Unit)? = null,
    /** «Назад» такого ж розміру, як головна (з 0.8: екран кодів — «Назад» / «Далі» під пальцем). */
    even: Boolean = false,
    onSearch: (() -> Unit)? = null,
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
            .padding(start = BAR_EDGE, end = BAR_EDGE, top = 14.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        if (onSearch != null) RoundButton(Glyph.Search, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.search), onSearch, size = 48.dp)
        else if (onMore != null) androidx.compose.foundation.layout.Spacer(Modifier.size(48.dp))
        if (onMore != null) RoundButton(Glyph.More, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.more), onMore, size = 48.dp)
        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
        if (onBack != null) SheetButton(
            androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.help_back), onBack,
            modifier = if (even) Modifier.heightIn(min = 52.dp).widthIn(min = 132.dp) else Modifier,
        )
        // Головна дія — більша (з 0.7): у неї влучаєш на ходу, однією рукою.
        if (action != null) SheetButton(
            action, onAction, tone = Tone.Confirm, enabled = enabled, mark = mark,
            modifier = Modifier.heightIn(min = 52.dp).widthIn(min = 132.dp),
        )
    }
}

/**
 * Пошук, розгорнутий з лупи (з 0.9.4.2): поле (клавіатура одразу), за потреби — штрихкод і цифри з фото, хрестик
 * закриває. Стоїть на місці нижньої смужки.
 */
@Composable
fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    hint: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    digits: Boolean = true,
    onScanBarcode: (() -> Unit)? = null,
    onScanText: (() -> Unit)? = null,
) {
    val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    androidx.compose.foundation.layout.Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = BAR_EDGE - 4.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
    ) {
        SheetTextField(
            query, onQuery, hint,
            modifier = Modifier.weight(1f),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = if (digits) androidx.compose.ui.text.input.KeyboardType.Number else androidx.compose.ui.text.input.KeyboardType.Text,
                imeAction = androidx.compose.ui.text.input.ImeAction.Search,
            ),
            focusRequester = focus,
        )
        if (onScanBarcode != null) RoundButton(Glyph.Barcode, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.find_barcode), onScanBarcode, size = 46.dp)
        if (onScanText != null) RoundButton(Glyph.TextT, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.find_text), onScanText, size = 46.dp)
        RoundButton(Glyph.Close, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.search_close), onClose, size = 46.dp)
    }
}

/** Відступ нижньої смужки від країв — однаковий скрізь. */
internal val BAR_EDGE = 16.dp

/** Місце праворуч у заголовках екранів — під калькулятор і шестерню (з 0.9.4.2 вони на всіх екранах в одних точках). */
internal val CALC_GAP = 104.dp

/** Висота смуги вгорі екранів без заголовка — під ту саму кнопку. */
internal val CALC_TOP = 52.dp

/**
 * Рядок, що не вміщається, повільно прокручується сам (бігучий рядок) замість «…» (з 0.9.6.1): «…» ховає текст
 * так, що його вже не прочитати. Короткий рядок стоїть на місці.
 */
fun Modifier.marquee(): Modifier =
    this.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 2500, velocity = 28.dp)
