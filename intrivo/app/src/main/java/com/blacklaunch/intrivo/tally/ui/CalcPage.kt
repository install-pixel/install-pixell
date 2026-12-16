package com.blacklaunch.intrivo.tally.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.tally.TallyViewModel
import com.blacklaunch.intrivo.tally.calc.Display
import com.blacklaunch.intrivo.tally.calc.Expr
import com.blacklaunch.intrivo.tally.data.TapeEntry
import com.blacklaunch.intrivo.tally.pallet
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlinx.coroutines.launch
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Кома чи крапка — як заведено в мові телефону (у нас: uk, pl — кома; en — крапка). */
fun decimalComma(): Boolean = DecimalFormatSymbols.getInstance().decimalSeparator == ','

/** Довгий свайп (частка ширини), що видаляє рядок. */
private const val DELETE_SWIPE = 0.5f

/**
 * Головна сторінка: угорі — стрічка дня (гортається, найновіше внизу, біля табло), під нею — табло з виразом і
 * живим результатом, унизу — клавіатура. У режимі «Вибрати кілька» замість клавіатури — сума вибраного й дії.
 */
@Composable
fun CalcPage(
    vm: TallyViewModel,
    tape: List<TapeEntry>?,
    keyHaptics: Boolean,
    vatRate: Int,
    onVatMenu: () -> Unit,
    onPaste: () -> Unit,
    query: String,
    selection: Set<Long>?,
    onSelect: (TapeEntry) -> Unit,
    onCloseSelection: () -> Unit,
    onInsertSum: () -> Unit,
    onCopySelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onTapEntry: (TapeEntry) -> Unit,
    onEntryMenu: (TapeEntry) -> Unit,
    onDeleteEntry: (TapeEntry) -> Unit,
    onCopyDay: (List<TapeEntry>) -> Unit,
) {
    val comma = decimalComma()
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        TapeList(
            tape = tape,
            comma = comma,
            query = query,
            chains = true,
            emptyText = stringResource(R.string.tl_tape_empty),
            selection = selection,
            onTap = { if (selection != null) onSelect(it) else onTapEntry(it) },
            onLong = { if (selection == null) onEntryMenu(it) else onSelect(it) },
            onDelete = onDeleteEntry,
            onCopyDay = onCopyDay,
            modifier = Modifier.weight(1f),
        )
        // Помічниця: одна підказка «що далі» за станом (порожня стрічка вже сама каже, що робити).
        if (Helper.on && !tape.isNullOrEmpty()) {
            val typing = !vm.input.fresh && vm.input.expr.isNotEmpty() && !Expr.isLoneNumber(vm.input.expr)
            HelperTip(
                stringResource(
                    when {
                        selection != null -> R.string.tl_tip_selected
                        query.isNotEmpty() -> R.string.tl_tip_search
                        typing -> R.string.tl_tip_typing
                        else -> R.string.tl_tip_idle
                    },
                ),
                Modifier.padding(vertical = 6.dp),
                reserve = listOf(R.string.tl_tip_selected, R.string.tl_tip_search, R.string.tl_tip_typing, R.string.tl_tip_idle).map { stringResource(it) },
            )
        }
        if (selection == null) {
            Board(vm, comma, onPaste)
            Spacer(Modifier.height(8.dp))
            Keypad(vm, comma, keyHaptics, vatRate, onVatMenu)
        } else {
            val chosen = tape.orEmpty().filter { it.id in selection }
            SelectionBar(
                count = chosen.size,
                sum = stringResource(R.string.tl_sum_value, Display.number(Expr.plain(vm.sum(chosen)), comma)),
                note = null,
                onClose = onCloseSelection,
                onCopy = onCopySelected,
                onInsert = onInsertSum,
                onDelete = onDeleteSelected,
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Чи підходить рядок під пошук: число (як набране, без пробілів; кома = крапка) чи слово з підпису. */
internal fun TapeEntry.matches(query: String): Boolean {
    val q = query.trim().lowercase().replace(" ", "").replace('\u00A0'.toString(), "").replace(',', '.')
    if (q.isEmpty()) return true
    val hay = listOf(label, expr, result, data.replace(';', ' ')).joinToString(" ").lowercase()
    return q in hay || q in hay.replace(" ", "")
}

// ——— Стрічка ———

/** Один день стрічки. */
private class Day(val key: Int, val start: Long, val entries: List<TapeEntry>)

private fun dayKey(ms: Long): Int {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH)
}

/** Що показувати в списку (знизу вгору: стрічка «росте» від табло). */
private sealed interface TapeItem {
    val key: String

    data class Header(val day: Int, val start: Long, val count: Int, val today: Boolean, val open: Boolean, val entries: List<TapeEntry>) : TapeItem {
        override val key get() = "d$day"
    }

    data class Line(val entry: TapeEntry, val chainNo: Int, val showNo: Boolean, val linkUp: Boolean, val linkDown: Boolean) : TapeItem {
        override val key get() = "e${entry.id}"
    }
}

/**
 * Стрічка — однакова в Калькуляторі й Палетах: дні (сьогодні відкрите, старіші згорнуті), рядки з часом і
 * підписом, свайп «Видалити», затиснути — меню, затиснути заголовок дня — скопіювати день текстом. [query] — пошук:
 * лишаються рядки, що підходять (дні — усі відкриті). [chains] — рейка ланцюжків (у Палетах кожен рядок окремий).
 */
@Composable
internal fun TapeList(
    tape: List<TapeEntry>?,
    comma: Boolean,
    query: String,
    chains: Boolean,
    emptyText: String,
    selection: Set<Long>?,
    onTap: (TapeEntry) -> Unit,
    onLong: (TapeEntry) -> Unit,
    onDelete: (TapeEntry) -> Unit,
    onCopyDay: (List<TapeEntry>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHaptics.current
    // Відкриті дні: сьогодні — завжди; старіші — згорнуті, дотик до заголовка розгортає.
    var opened by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(setOf<Int>()) }
    val today = dayKey(System.currentTimeMillis())
    val searching = query.isNotBlank()
    val items = remember(tape, opened, today, query, chains) {
        val days = tape.orEmpty().filter { it.matches(query) }.groupBy { dayKey(it.createdAt) }.map { (k, list) -> Day(k, list.first().createdAt, list) }.sortedByDescending { it.key }
        buildList {
            days.forEach { day ->
                val isToday = day.key == today
                val open = isToday || searching || day.key in opened
                if (open) {
                    // Номери ланцюжків дня — за порядком появи.
                    val numbers = LinkedHashMap<Long, Int>()
                    day.entries.forEach { numbers.getOrPut(it.chain) { numbers.size + 1 } }
                    val many = chains && numbers.size > 1
                    val es = day.entries
                    for (i in es.indices.reversed()) {
                        val e = es[i]
                        add(
                            TapeItem.Line(
                                entry = e,
                                chainNo = numbers.getValue(e.chain),
                                showNo = many,
                                linkUp = chains && i > 0 && es[i - 1].chain == e.chain,
                                linkDown = chains && i < es.lastIndex && es[i + 1].chain == e.chain,
                            ),
                        )
                    }
                }
                add(TapeItem.Header(day.key, day.start, day.entries.size, isToday, open, day.entries))
            }
        }
    }
    if (tape != null && items.isEmpty()) {
        // Мало місця (великий шрифт у системі, вузький екран) — текст зменшується, поки не влізе цілим;
        // не влазить і найменшим — не показується зовсім: обрізаний рядок гірший за порожнечу.
        val text = if (searching) stringResource(R.string.search_none, query.trim()) else emptyText
        var size by remember(text) { mutableFloatStateOf(15f) }
        var hidden by remember(text) { mutableStateOf(false) }
        Box(modifier.fillMaxWidth().clipToBounds(), contentAlignment = Alignment.BottomCenter) {
            Text(
                text,
                color = Oled.TextSecondary,
                fontSize = size.sp,
                lineHeight = (size * 1.4f).sp,
                textAlign = TextAlign.Center,
                onTextLayout = { r ->
                    if (r.hasVisualOverflow) { if (size > 12f) size -= 1f else hidden = true }
                },
                modifier = Modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 16.dp).alpha(if (hidden) 0f else 1f),
            )
        }
        return
    }
    val list = rememberLazyListState()
    val effect = rememberOverscrollEffect()
    val fits = list.fits
    // Новий рядок — стрічка показує низ (біля табло).
    val newest = tape?.lastOrNull()?.id
    LaunchedEffect(newest) { if (newest != null) list.animateScrollToItem(0) }
    LazyColumn(
        state = list,
        reverseLayout = true,
        modifier = modifier.fillMaxWidth().fadingEdges(list).bounceWhenFits(fits, shared = effect),
        userScrollEnabled = !fits,
        overscrollEffect = effect,
        contentPadding = PaddingValues(top = 12.dp, bottom = 4.dp),
    ) {
        items(items, key = { it.key }) { item ->
            when (item) {
                is TapeItem.Header -> DayHeader(
                    item,
                    Modifier.animateItem(),
                    onLong = { haptics.longPress(); onCopyDay(item.entries) },
                ) {
                    if (!item.today && !searching) {
                        haptics.tap()
                        opened = if (item.day in opened) opened - item.day else opened + item.day
                    }
                }
                is TapeItem.Line -> SwipeRow(
                    id = item.entry.id,
                    enabled = selection == null,
                    onDelete = { onDelete(item.entry) },
                    modifier = Modifier.animateItem(),
                ) {
                    TapeRow(
                        item,
                        comma,
                        selected = selection?.let { item.entry.id in it },
                        onTap = { onTap(item.entry) },
                        onLong = { onLong(item.entry) },
                    )
                }
            }
        }
    }
}

@Composable
private fun DayHeader(item: TapeItem.Header, modifier: Modifier = Modifier, onLong: () -> Unit, onClick: () -> Unit) {
    val title = when {
        item.today -> stringResource(R.string.tl_today)
        item.day == dayKey(System.currentTimeMillis() - TallyViewModel.DAY_MS) -> stringResource(R.string.tl_yesterday)
        else -> SimpleDateFormat("d MMMM", Locale.getDefault()).format(Date(item.start))
    }
    Row(
        modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLong)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(
            if (item.today) item.count.toString() else "${item.count}  ${if (item.open) "▾" else "▸"}",
            color = Oled.TextSecondary,
            fontSize = 14.sp,
        )
    }
}

/**
 * Рядок стрічки. Ліворуч — «рейка» ланцюжка: крапка, і лінія до сусіда, якщо він з того самого ланцюжка; номер —
 * коли за день ланцюжків кілька. Праворуч — вираз (сірим) і результат.
 */
@Composable
private fun TapeRow(item: TapeItem.Line, comma: Boolean, selected: Boolean?, onTap: () -> Unit, onLong: () -> Unit) {
    val e = item.entry
    Row(
        Modifier
            .fillMaxWidth()
            .background(Oled.RowFill)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onTap, onLongClick = onLong)
            .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
            .padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChainRail(item, Modifier.width(30.dp).fillMaxHeight())
        Column(Modifier.weight(1f).padding(vertical = 5.dp)) {
            val time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(e.createdAt))
            // Угорі: ліворуч — час і підпис, праворуч — вираз; нижче — результат (те, що читаєш першим).
            val detail = when (e.kind) {
                TapeEntry.KIND_PALLET -> e.pallet()?.let { p -> stringResource(R.string.tl_tape_pallet_line, Display.number(p.qty.toString(), comma), p.unitsPerBox, p.boxesPerPallet) }.orEmpty()
                else -> Display.expr(e.expr, comma) + " ="
            }
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.padding(end = 10.dp, top = 1.dp)) {
                    Text(time, color = Oled.TextSecondary, fontSize = 12.sp)
                }
                Text(detail, color = Oled.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    e.label,
                    color = Oled.TextPrimary.copy(alpha = 0.85f),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 10.dp),
                )
                Text(
                    when (e.kind) {
                        TapeEntry.KIND_PALLET -> stringResource(R.string.tl_tape_pallet_result, e.result)
                        else -> Display.number(e.result, comma)
                    },
                    color = Oled.TextPrimary,
                    fontSize = 24.sp,
                    textAlign = TextAlign.End,
                )
            }
        }
        if (selected != null) {
            Spacer(Modifier.width(10.dp))
            CheckCircle(selected)
        }
    }
}

/** Рейка ланцюжка: крапка посередині, лінії вгору / вниз до сусідів того ж ланцюжка. */
@Composable
private fun ChainRail(item: TapeItem.Line, modifier: Modifier = Modifier) {
    Box(
        modifier.drawBehind {
            val x = 10.dp.toPx()
            val cy = size.height / 2f
            val ink = Oled.TextSecondary
            val w = 1.4.dp.toPx()
            if (item.linkUp) drawLine(ink.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, cy), w)
            if (item.linkDown) drawLine(ink.copy(alpha = 0.5f), Offset(x, cy), Offset(x, size.height), w)
            drawCircle(ink, radius = 3.dp.toPx(), center = Offset(x, cy))
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        if (item.showNo) Text(
            item.chainNo.toString(),
            color = Oled.TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 17.dp),
        )
    }
}

/** Кружечок вибору: порожній або з галочкою. */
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
 * Рядок зі свайпом уліво «Видалити» (як в INTAKE і EdgeGlyph): лише рух уліво; видаляє довгий свайп (≈ пів ширини),
 * «Видалити» проявляється за рядком. Відпустив раніше — рядок пружно вертається.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SwipeRow(id: Long, enabled: Boolean, onDelete: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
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
                            } else {
                                offset.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow))
                            }
                        }
                    }
                },
        ) { content() }
    }
}

// ——— Табло ———

/**
 * Табло: вираз великим шрифтом (довгий — меншає, далі переноситься), під ним — живий результат. Висота стала:
 * нічого не стрибає, коли набираєш.
 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun Board(vm: TallyViewModel, comma: Boolean, onPaste: () -> Unit) {
    val input = vm.input
    val shown = if (input.expr.isEmpty()) "0" else Display.expr(input.expr, comma)
    val preview = vm.preview
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .pencilFrame(20.dp, seed = 41, alpha = 0.55f, frost = Oled.palette.frost)
            // Затиснути табло — вставити з буфера (одне число або стовпчик чисел сумою).
            .combinedClickable(interactionSource = null, indication = null, onClick = {}, onLongClick = onPaste)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.End,
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(88.dp), contentAlignment = Alignment.BottomEnd) {
            val measurer = rememberTextMeasurer()
            val maxW = constraints.maxWidth
            val maxH = constraints.maxHeight
            val base = androidx.compose.material3.LocalTextStyle.current
            // Найбільший шрифт, з яким вираз уміщається (до 3 рядків), від 46 до 20 sp.
            val size = remember(shown, maxW, maxH, base) {
                var s = 46f
                while (s > 20f) {
                    val r = measurer.measure(shown, base.copy(fontSize = s.sp, lineHeight = (s * 1.15f).sp, textAlign = TextAlign.End), maxLines = 3, constraints = Constraints(maxWidth = maxW))
                    if (!r.hasVisualOverflow && r.size.height <= maxH) break
                    s -= 2f
                }
                s
            }
            Text(
                shown,
                color = if (input.expr.isEmpty()) Oled.TextSecondary else Oled.TextPrimary,
                fontSize = size.sp,
                lineHeight = (size * 1.15f).sp,
                textAlign = TextAlign.End,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        val line = when (preview) {
            is Expr.Result.Ok -> "= " + Display.number(Expr.plain(preview.value), comma)
            Expr.Result.DivByZero -> stringResource(R.string.tl_div_zero)
            Expr.Result.TooBig -> stringResource(R.string.tl_too_big)
            else -> ""
        }
        Text(
            line,
            color = if (preview is Expr.Result.Ok) Oled.TextSecondary else Oled.Danger,
            fontSize = 22.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.height(30.dp),
        )
    }
}

// ——— Клавіатура ———

private enum class Key { C, Back, Percent, Div, D7, D8, D9, Mul, D4, D5, D6, Sub, D1, D2, D3, Add, Paren, D0, Dot, Eq }

/**
 * Клавіатура 4 × 5. Кожна клавіша — плашка теми (скло, іній, металева клавіша) зі своїм дотиком і вібрацією; «=» —
 * єдина синя дія екрана. Довге натискання на «⌫» — стерти все.
 */
@Composable
private fun Keypad(vm: TallyViewModel, comma: Boolean, keyHaptics: Boolean, vatRate: Int, onVatMenu: () -> Unit) {
    val haptics = LocalHaptics.current
    val rows = listOf(
        listOf(Key.C, Key.Back, Key.Percent, Key.Div),
        listOf(Key.D7, Key.D8, Key.D9, Key.Mul),
        listOf(Key.D4, Key.D5, Key.D6, Key.Sub),
        listOf(Key.D1, Key.D2, Key.D3, Key.Add),
        listOf(Key.Paren, Key.D0, Key.Dot, Key.Eq),
    )
    val describeBack = stringResource(R.string.tl_key_backspace)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    KeyButton(
                        key = key,
                        comma = comma,
                        corner = if (key == Key.Percent && vatRate > 0) stringResource(R.string.tl_vat_key) else null,
                        description = if (key == Key.Back) describeBack else null,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            val ok = when (key) {
                                Key.C -> vm.clear()
                                Key.Back -> vm.backspace()
                                Key.Percent -> vm.percent()
                                Key.Div -> vm.op('/')
                                Key.Mul -> vm.op('*')
                                Key.Sub -> vm.op('-')
                                Key.Add -> vm.op('+')
                                Key.Paren -> vm.paren()
                                Key.Dot -> vm.dot()
                                Key.Eq -> vm.equals()
                                else -> vm.digit(key.name.last())
                            }
                            // «Ні» вібрує завжди (через подію); звичайний дотик — якщо ввімкнено в Налаштуваннях.
                            if (ok && keyHaptics) {
                                if (key == Key.Eq) haptics.confirm() else haptics.tap()
                            }
                        },
                        onLongClick = when {
                            key == Key.Back -> ({ if (vm.clear() && keyHaptics) haptics.longPress() })
                            // Затиснути «%» — ПДВ (ставка з Налаштувань), як друга функція клавіші.
                            key == Key.Percent && vatRate > 0 -> ({ haptics.longPress(); onVatMenu() })
                            else -> null
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyButton(key: Key, comma: Boolean, corner: String?, description: String?, modifier: Modifier, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val label = when (key) {
        Key.C -> "C"
        Key.Back -> ""
        Key.Percent -> "%"
        Key.Div -> "÷"
        Key.Mul -> "×"
        Key.Sub -> "−"
        Key.Add -> "+"
        Key.Paren -> "( )"
        Key.Dot -> if (comma) "," else "."
        Key.Eq -> "="
        else -> key.name.last().toString()
    }
    val op = key in setOf(Key.Div, Key.Mul, Key.Sub, Key.Add, Key.Percent, Key.Paren, Key.C, Key.Back)
    val eq = key == Key.Eq
    Box(
        modifier
            .height(60.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .pencilFrame(16.dp, seed = key.ordinal + 50, alpha = if (eq) 0.9f else 0.7f, ink = if (eq) Oled.Confirm else SheetInk)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (key == Key.Back) {
            BackspaceIcon(if (op) Oled.TextSecondary else Oled.TextPrimary)
        } else {
            Text(
                label,
                color = when {
                    eq -> Oled.Confirm
                    op -> Oled.TextPrimary.copy(alpha = 0.78f)
                    else -> Oled.TextPrimary
                },
                fontSize = if (key == Key.Paren || key == Key.C) 24.sp else 30.sp,
            )
        }
        // Друга функція клавіші — дрібно в кутику (як на справжніх калькуляторах).
        if (corner != null) Text(
            corner,
            color = Oled.TextSecondary,
            fontSize = 10.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 5.dp, end = 9.dp),
        )
    }
}

/** Значок «стерти»: стрілка-табличка з хрестиком, тими самими лініями, що й інші значки (світіння лише на темних). */
@Composable
private fun BackspaceIcon(tint: Color) {
    Canvas(Modifier.size(28.dp)) {
        val u = size.minDimension / 24f
        val path = Path().apply {
            moveTo(8f * u, 5f * u)
            lineTo(21f * u, 5f * u)
            lineTo(21f * u, 19f * u)
            lineTo(8f * u, 19f * u)
            lineTo(2.5f * u, 12f * u)
            close()
            moveTo(11.5f * u, 9f * u); lineTo(17.5f * u, 15f * u)
            moveTo(17.5f * u, 9f * u); lineTo(11.5f * u, 15f * u)
        }
        if (!Oled.palette.light) drawPath(path, tint.copy(alpha = tint.alpha * 0.18f), style = Stroke(4.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, tint, style = Stroke(1.8f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

// ——— Вибрати кілька ———

/** Вибір кількох — однаковий у Калькуляторі й Палетах: скільки вибрано, сума, дії. [onInsert] — лише в Калькуляторі. */
@Composable
internal fun SelectionBar(count: Int, sum: String, note: String?, onClose: () -> Unit, onCopy: () -> Unit, onInsert: (() -> Unit)?, onDelete: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .pencilFrame(20.dp, seed = 43, alpha = 0.6f, frost = Oled.palette.frost)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.tl_selected_n, count), color = Oled.TextSecondary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Box(Modifier.size(44.dp).clip(CircleShape).combinedClickable(onClick = onClose), contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.Close, stringResource(R.string.cancel), tint = Oled.TextSecondary, size = 20.dp)
            }
        }
        Text(sum, color = Oled.TextPrimary, fontSize = 26.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
        if (note != null) FieldHint(note)
        EqualRow {
            SheetButton(stringResource(R.string.delete), onDelete, tone = Tone.Danger, enabled = count > 0, compact = true)
            SheetButton(stringResource(R.string.tl_menu_copy), onCopy, enabled = count > 0, compact = true)
            if (onInsert != null) SheetButton(stringResource(R.string.tl_insert_sum), onInsert, tone = Tone.Confirm, enabled = count > 0, compact = true)
        }
    }
}
