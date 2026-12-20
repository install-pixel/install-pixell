package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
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
 * Нижня смужка — три сталі місця на всіх екранах (з 0.9.8.1): лівий кут — лупа, центр — головна дія (там само, де
 * затвор камери), правий кут — завжди «Назад». Чого нема — місце порожнє, решта не зсувається. Смужка піднята на
 * [BAR_LIFT] від низу: на самому краю незручно влучати.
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
    /** «Назад» такої ж висоти, як головна (екран кодів — «Назад» / «Далі» під пальцем). */
    even: Boolean = false,
    onSearch: (() -> Unit)? = null,
) {
    val paper = com.blacklaunch.intrivo.ui.theme.Oled.palette.paper
    val page = com.blacklaunch.intrivo.ui.theme.Oled.palette.page
    // Тло — до modifier: з screenBottom() доходить до самого низу (під системну панель). Ряд завжди BAR_ROW заввишки —
    // і без синьої дії, тож «Назад» на всіх екранах стоїть точка в точку (з 0.9.9).
    BarRow(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                if (paper) pencilStroke(2.dp.toPx(), 12.dp.toPx(), size.width - 12.dp.toPx(), seed = 23, alpha = 0.35f)
                else {
                    // Тло суцільне вже над кнопками, а згасає вище смужки (з 0.9.9.5): раніше суцільне починалось
                    // посередині висоти — на фото «Назад» стояла наполовину на чорному.
                    val fade = BAR_FADE.toPx()
                    val solid = 6.dp.toPx()
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(0f to page.copy(alpha = 0f), 1f to page, startY = -fade, endY = solid),
                        topLeft = androidx.compose.ui.geometry.Offset(0f, -fade),
                        size = androidx.compose.ui.geometry.Size(size.width, fade + solid),
                    )
                    drawRect(page, topLeft = androidx.compose.ui.geometry.Offset(0f, solid), size = androidx.compose.ui.geometry.Size(size.width, size.height - solid))
                }
            }
            .then(modifier)
            .padding(start = BAR_EDGE, end = BAR_EDGE, top = 14.dp, bottom = 10.dp + BAR_LIFT)
            .heightIn(min = BAR_ROW),
        start = onSearch?.let { { RoundButton(Glyph.Search, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.search), it, size = 48.dp) } },
        // Головна дія — більша (з 0.7): у неї влучаєш на ходу, однією рукою.
        center = action?.let {
            {
                SheetButton(
                    it, onAction, tone = Tone.Confirm, enabled = enabled, mark = mark,
                    modifier = Modifier.heightIn(min = 52.dp).widthIn(min = 132.dp),
                )
            }
        },
        end = onBack?.let {
            {
                SheetButton(
                    androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.help_back), it,
                    modifier = if (even) Modifier.heightIn(min = 52.dp) else Modifier,
                )
            }
        },
    )
}

/**
 * Ряд «лівий кут · центр · правий кут» (з 0.9.8.1). Центр — точно посередині екрана; якщо широкий і не влазить між
 * кутами, зсувається, але ніколи не налазить на них (ширина обмежена місцем між ними).
 */
@Composable
internal fun BarRow(
    modifier: Modifier = Modifier,
    start: (@Composable () -> Unit)? = null,
    center: (@Composable () -> Unit)? = null,
    end: (@Composable () -> Unit)? = null,
    gap: androidx.compose.ui.unit.Dp = 10.dp,
) {
    androidx.compose.ui.layout.Layout(
        content = {
            Box { start?.invoke() }
            Box { center?.invoke() }
            Box { end?.invoke() }
        },
        modifier = modifier,
    ) { ms, c ->
        val loose = c.copy(minWidth = 0, minHeight = 0)
        val g = gap.roundToPx()
        val s = ms[0].measure(loose)
        val e = ms[2].measure(loose.copy(maxWidth = (c.maxWidth - s.width).coerceAtLeast(0)))
        val left = if (s.width > 0) s.width + g else 0
        val right = if (e.width > 0) e.width + g else 0
        val m = ms[1].measure(loose.copy(maxWidth = (c.maxWidth - left - right).coerceAtLeast(0)))
        val h = maxOf(s.height, m.height, e.height, c.minHeight)
        layout(c.maxWidth, h) {
            s.place(0, (h - s.height) / 2)
            e.place(c.maxWidth - e.width, (h - e.height) / 2)
            val x = ((c.maxWidth - m.width) / 2).coerceIn(left, (c.maxWidth - right - m.width).coerceAtLeast(left))
            m.place(x, (h - m.height) / 2)
        }
    }
}

/**
 * Пошук, розгорнутий з лупи (з 0.9.4.2): поле (клавіатура одразу), за потреби — одна кнопка камери (з 0.9.9; штрихкод
 * чи цифри з фото вибирають уже в камері), хрестик закриває. Стоїть на місці нижньої смужки; над клавіатурою його
 * піднімає `imePadding()` кореня екрана, а [modifier] — `screenBottom()`.
 */
@Composable
fun SearchBar(
    query: String,
    onQuery: (String) -> Unit,
    hint: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    digits: Boolean = true,
    onCamera: (() -> Unit)? = null,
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
        // Перед камерою — сховати клавіатуру, інакше вона закриває режими й «Назад» камери (з 0.9.9).
        val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
        val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
        if (onCamera != null) RoundButton(Glyph.Photo, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.search_camera), {
            keyboard?.hide(); focusManager.clearFocus(); onCamera()
        }, size = 46.dp)
        RoundButton(Glyph.Close, androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.search_close), onClose, size = 46.dp)
    }
}

/** Відступ нижньої смужки від країв — однаковий скрізь. */
internal val BAR_EDGE = 16.dp

/** Наскільки нижня смужка піднята над краєм екрана (з 0.9.8.1) — однаково в смужці, камері й «Назад». */
internal val BAR_LIFT = 10.dp

/** Висота ряду нижньої смужки — як у синьої дії; однакова скрізь, щоб «Назад» не смикався між екранами. */
internal val BAR_ROW = 52.dp

/** Наскільки вище нижньої смужки згасає її тло (з 0.9.9.5). */
internal val BAR_FADE = 24.dp

/**
 * Верхній ряд кожного екрана — лише під кнопки праворуч (новий продукт, калькулятор, шестерня; з 0.9.8). Заголовок
 * екрана — під ним, на всю ширину, тож будь-який номер PA чи SKU влазить і нічого не налазить.
 */
internal val CALC_TOP = 52.dp

/**
 * Рядок, що не вміщається, повільно прокручується сам (бігучий рядок) замість «…» (з 0.9.6.1): «…» ховає текст
 * так, що його вже не прочитати. Короткий рядок стоїть на місці. Лише для назв і описів: номери SKU / PA / лінії
 * не біжать ніколи (з 0.9.9) — їх ставимо окремим нерухомим текстом поруч, а біжить тільки решта.
 */
fun Modifier.marquee(): Modifier =
    // Повільніше (з 0.9.9.3: 28 → 20 dp/с) — назву встигаєш прочитати.
    this.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 2500, velocity = 20.dp)

/**
 * Бігучий рядок, що заходить у туман (з 0.9.9.3): краї ліворуч і праворуч м'яко зникають, тож текст не обрізається
 * різко біля сусіднього номера.
 */
fun Modifier.fadedMarquee(edge: androidx.compose.ui.unit.Dp = 14.dp): Modifier =
    this
        .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val w = edge.toPx().coerceAtMost(size.width / 3)
            drawRect(
                androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black), 0f, w),
                size = androidx.compose.ui.geometry.Size(w, size.height), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
            drawRect(
                androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(androidx.compose.ui.graphics.Color.Black, androidx.compose.ui.graphics.Color.Transparent), size.width - w, size.width),
                topLeft = androidx.compose.ui.geometry.Offset(size.width - w, 0f), size = androidx.compose.ui.geometry.Size(w, size.height),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }
        .marquee()
