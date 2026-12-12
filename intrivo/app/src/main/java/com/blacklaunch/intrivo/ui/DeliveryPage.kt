package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.DeliveryState
import com.blacklaunch.intrivo.Overview
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.calc.DeliveryStats
import com.blacklaunch.intrivo.calc.Display
import com.blacklaunch.intrivo.calc.Pallets
import com.blacklaunch.intrivo.calc.Progress
import com.blacklaunch.intrivo.calc.ShiftTotals
import com.blacklaunch.intrivo.calc.Shifts
import com.blacklaunch.intrivo.calc.pallets
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Delivery
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlinx.coroutines.delay
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Вага для людей: «1 089,7». */
fun kgText(kg: Double, comma: Boolean): String {
    val scale = if (kg >= 100) 0 else 1
    return Display.number(BigDecimal(kg).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), comma)
}

/** Вага коротко: до тонни — «540 кг», далі — «1,09 т». */
@Composable
fun massText(kg: Double, comma: Boolean): String =
    if (kg < 1000) stringResource(R.string.kg_approx, kgText(kg, comma))
    else stringResource(R.string.tons_approx, Display.number(BigDecimal(kg / 1000).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), comma))

internal fun n(v: Long, comma: Boolean) = Display.number(v.toString(), comma)

internal fun clock(time: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(time))

internal fun dayText(time: Long): String = SimpleDateFormat("dd.MM", Locale.getDefault()).format(Date(time))

@Composable
internal fun durationText(ms: Long): String {
    val (h, m) = Shifts.hoursMinutes(ms)
    return if (h > 0) stringResource(R.string.duration_hm, h, m) else stringResource(R.string.duration_m, m)
}

/** Поточний час, що оновлюється (для «триває»). */
@Composable
internal fun ticking(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(15_000)
            value = System.currentTimeMillis()
        }
    }
    return now
}

/** «За зміну»: зміна, у яку зараз [now], і що в ній опрацьовано; null — поза змінами. */
internal fun shiftNow(overview: Overview?, now: Long): ShiftTotals? {
    val o = overview ?: return null
    val shift = Shifts.of(now) ?: return null
    return Deliveries.shiftTotals(shift.number, Shifts.bounds(shift, now), o.deliveries, o.advices, o.lines, o.weights)
}

/**
 * Доставка (контейнер). Немає — «Нова доставка» посередині внизу. Є — угорі пошук (4 останні цифри SKU чи PA,
 * штрихкод або цифри з фото), підсумок з часом, «Цікаво» (доставка й зміна) і картки преадвайсів. Дотик до SKU —
 * екран SKU. Унизу: «⋯» і посередині синя «Додати преадвайс».
 */
@Composable
fun DeliveryPage(
    state: DeliveryState?,
    overview: Overview?,
    reading: Int,
    query: String,
    onQuery: (String) -> Unit,
    onScanBarcode: () -> Unit,
    onScanText: () -> Unit,
    onNew: () -> Unit,
    onAddPhotos: () -> Unit,
    onMore: () -> Unit,
    onAdvice: (Advice) -> Unit,
    onLine: (AdviceLine) -> Unit,
) {
    val comma = decimalComma()
    val now = ticking()
    Column(Modifier.fillMaxSize()) {
        if (state == null) {
            val shift = shiftNow(overview, now)
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GlyphIcon(Glyph.Pallet, null, tint = Oled.TextSecondary, size = 40.dp)
                Text(stringResource(R.string.delivery_empty), color = Oled.TextPrimary, fontSize = 18.sp, textAlign = TextAlign.Center)
                Text(stringResource(R.string.delivery_empty_hint), color = Oled.TextSecondary, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
                if (shift != null && shift.deliveries > 0) Box(Modifier.padding(top = 16.dp)) { ShiftBlock(shift, comma) }
            }
        } else {
            SearchRow(query, onQuery, onScanBarcode, onScanText)
            val list = rememberLazyListState()
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fadingEdges(list).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                deliveryItems(state, overview, now, reading, query, comma, onAdvice, onLine)
                item(key = "end") { Spacer(Modifier.height(12.dp)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RoundButton(Glyph.More, stringResource(R.string.more), onMore, size = 48.dp) }
            if (state == null) SheetButton(stringResource(R.string.delivery_new), onNew, tone = Tone.Confirm)
            else SheetButton(stringResource(R.string.delivery_add_advice), onAddPhotos, tone = Tone.Confirm)
            Box(Modifier.weight(1f))
        }
    }
}

/** Пошук угорі: поле для цифр і дві кнопки — штрихкод і цифри з фото. */
@Composable
private fun SearchRow(query: String, onQuery: (String) -> Unit, onScanBarcode: () -> Unit, onScanText: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetTextField(
            query,
            { onQuery(it.filter { c -> c.isLetterOrDigit() }.take(20)) },
            stringResource(R.string.search_hint),
            modifier = Modifier.weight(1f),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Search),
            trailing = if (query.isEmpty()) null else ({
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { onQuery("") }, contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Close, stringResource(R.string.clear), tint = Oled.TextSecondary, size = 18.dp)
                }
            }),
        )
        RoundButton(Glyph.Barcode, stringResource(R.string.find_barcode), onScanBarcode, size = 46.dp)
        RoundButton(Glyph.TextT, stringResource(R.string.find_text), onScanText, size = 46.dp)
    }
}

/**
 * Вміст доставки для списку (і для перегляду з історії): підсумок, «Цікаво», картки. З пошуком — лише збіги:
 * спершу за кінцем номера, далі — будь-де; знайдене підсвічене.
 */
internal fun LazyListScope.deliveryItems(
    state: DeliveryState,
    overview: Overview?,
    now: Long,
    reading: Int,
    query: String,
    comma: Boolean,
    onAdvice: (Advice) -> Unit,
    onLine: (AdviceLine) -> Unit,
) {
    val byAdvice = state.lines.groupBy { it.adviceId }
    if (query.isEmpty()) {
        val stats = Deliveries.stats(state.advices, state.lines)
        val done = Deliveries.progress(state.advices, state.lines, state.weights)
        item(key = "summary") { Summary(state.delivery, stats, done, now, comma) }
        item(key = "fun") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Curious(stats, done, comma)
                if (state.delivery.closedAt == null) shiftNow(overview, now)?.let { ShiftBlock(it, comma) }
            }
        }
        if (reading > 0) item(key = "reading") {
            Text(stringResource(R.string.reading), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
        }
        state.advices.asReversed().forEach { a ->
            val lines = byAdvice[a.id].orEmpty()
            item(key = "a${a.id}") { AdviceHeader(a, lines, state.photos.count { it.adviceId == a.id }, comma, highlight = false) { onAdvice(a) } }
            items(lines, key = { "l${it.id}" }) { l -> LineRow(l, Deliveries.lineWeight(l, a, lines, state.weights), comma, highlight = false) { onLine(l) } }
        }
    } else {
        // Пошук: PA за номером — з усіма рядками; інакше — лише SKU, що підходять.
        val found = state.advices.mapNotNull { a ->
            val lines = byAdvice[a.id].orEmpty()
            val am = Deliveries.match(a.number, query)
            val lm = lines.map { it to Deliveries.match(it.sku, query) }.filter { it.second > 0 }
            val best = maxOf(am, lm.maxOfOrNull { it.second } ?: 0)
            if (best == 0) null else Triple(a, if (am > 0) lines.map { it to 0 } else lm.sortedByDescending { it.second }, Pair(best, am > 0))
        }.sortedByDescending { it.third.first }
        if (found.isEmpty()) item(key = "none") {
            Text(stringResource(R.string.search_none, query), color = Oled.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
        }
        found.forEach { (a, lines, m) ->
            val all = byAdvice[a.id].orEmpty()
            item(key = "a${a.id}") { AdviceHeader(a, all, state.photos.count { it.adviceId == a.id }, comma, highlight = m.second) { onAdvice(a) } }
            items(lines, key = { "l${it.first.id}" }) { (l, lm) -> LineRow(l, Deliveries.lineWeight(l, a, all, state.weights), comma, highlight = lm > 0) { onLine(l) } }
        }
    }
}

/** Головне: назва, час (почато, триває, перерва), палет опрацьовано — великим, план і вага — дрібніше. */
@Composable
private fun Summary(d: Delivery, s: DeliveryStats, done: Progress, now: Long, comma: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .pencilFrame(20.dp, seed = 71, alpha = 0.7f, frost = Oled.palette.frost)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(d.name.ifEmpty { stringResource(R.string.page_delivery) }, color = Oled.TextPrimary, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        TimeLines(d, now)
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
            Text(stringResource(R.string.delivery_done_pallets), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.weight(1f).padding(bottom = 8.dp))
            Text(n(done.pallets, comma), color = Oled.TextPrimary, fontSize = 44.sp)
            Text(" / " + n(s.pallets, comma), color = Oled.TextSecondary, fontSize = 22.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        Text(stringResource(R.string.delivery_pallets_split, n(s.fullPallets, comma), n(s.partialPallets, comma)), color = Oled.TextSecondary, fontSize = 14.sp)
        s.weightKg?.let { total ->
            Text(stringResource(R.string.delivery_weight_done, kgText(done.kg ?: 0.0, comma), kgText(total, comma)), color = Oled.TextSecondary, fontSize = 14.sp)
        }
        Text(stringResource(R.string.delivery_progress, s.linesDone, s.lines, s.advicesDone, s.advices), color = Oled.TextSecondary, fontSize = 14.sp)
        if (s.unknownLines > 0) Text(pluralStringResource(R.plurals.delivery_unknown, s.unknownLines, s.unknownLines), color = Oled.Danger, fontSize = 13.sp)
    }
}

/** «Почато 14:05 · триває 1 год 12 хв» / «14:05–15:40 · 1 год 35 хв» і «перерва 30 хв · чистий час …». */
@Composable
internal fun TimeLines(d: Delivery, now: Long) {
    val start = d.startedAt
    if (start == null) {
        Text(stringResource(R.string.delivery_not_started), color = Oled.TextSecondary, fontSize = 14.sp)
        return
    }
    val end = d.closedAt ?: now
    val total = end - start - d.pausedMs
    Text(
        if (d.closedAt == null) stringResource(R.string.delivery_running, clock(start), durationText(total))
        else stringResource(R.string.delivery_ran, dayText(start), clock(start), clock(end), durationText(total)),
        color = Oled.TextSecondary, fontSize = 14.sp,
    )
    val pause = Shifts.breakOverlap(start, end)
    if (pause > 60_000) Text(stringResource(R.string.delivery_break, durationText(pause), durationText(total - pause)), color = Oled.TextSecondary, fontSize = 14.sp)
}

/** «Цікаво» — дрібно, окремим блоком: що командою перекинуто, тонаж, середня палета, заповнення, найважчий PA. */
@Composable
private fun Curious(s: DeliveryStats, done: Progress, comma: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.curious_title), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 2.dp))
        CuriousLine(stringResource(R.string.curious_thrown), stringResource(R.string.curious_thrown_value, n(done.boxes, comma), n(done.units, comma)))
        done.kg?.let { CuriousLine(stringResource(R.string.curious_mass), massText(it, comma)) }
        s.avgPalletKg?.let { CuriousLine(stringResource(R.string.curious_avg_pallet), stringResource(R.string.kg_approx, kgText(it, comma))) }
        s.avgPartialFill?.let { CuriousLine(stringResource(R.string.curious_partial_fill), "${(it * 100).toInt().coerceIn(1, 99)} %") }
        s.heaviest?.takeIf { s.advices > 1 }?.let { (num, kg) ->
            CuriousLine(stringResource(R.string.curious_heaviest), (if (num.isEmpty()) "" else "$num · ") + stringResource(R.string.kg_value, kgText(kg, comma)))
        }
    }
}

/** «За зміну» — усі доставки, що почались у цій зміні. */
@Composable
internal fun ShiftBlock(t: ShiftTotals, comma: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(if (t.shift == 1) R.string.shift_first else R.string.shift_second), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 2.dp))
        CuriousLine(stringResource(R.string.shift_deliveries), t.deliveries.toString())
        CuriousLine(stringResource(R.string.shift_pallets), n(t.progress.pallets, comma))
        CuriousLine(stringResource(R.string.curious_thrown), stringResource(R.string.curious_thrown_value, n(t.progress.boxes, comma), n(t.progress.units, comma)))
        t.progress.kg?.let { CuriousLine(stringResource(R.string.curious_mass), massText(it, comma)) }
    }
}

@Composable
internal fun CuriousLine(title: String, value: String) {
    Row {
        Text(title, color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = Oled.TextPrimary.copy(alpha = 0.8f), fontSize = 13.sp)
    }
}

/** Шапка картки преадвайсу: номер, скільки рядків готово, вага, сторінки; дотик — меню преадвайсу. */
@Composable
private fun AdviceHeader(a: Advice, lines: List<AdviceLine>, photos: Int, comma: Boolean, highlight: Boolean, onClick: () -> Unit) {
    val pallets = lines.sumOf { it.pallets()?.totalPallets ?: 0L }
    val done = lines.count { it.done }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(if (highlight) Modifier.background(SelectedInk.copy(alpha = 0.12f)).border(1.5.dp, SelectedInk.copy(alpha = 0.7f), RoundedCornerShape(14.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (a.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, a.number),
                color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.weight(1f),
            )
            if (lines.isNotEmpty() && done == lines.size) GlyphIcon(Glyph.Save, null, tint = SelectedInk, size = 18.dp)
            Text("  $done / ${lines.size}", color = Oled.TextSecondary, fontSize = 15.sp)
            Text("  ›", color = Oled.TextSecondary, fontSize = 20.sp)
        }
        val parts = buildList {
            add(pluralStringResource(R.plurals.pallets_n, pallets.toInt(), n(pallets, comma)))
            a.weightKg?.let { add(stringResource(R.string.kg_value, kgText(it, comma))) }
            if (a.pages > 1) add(stringResource(R.string.advice_pages, a.seen.size, a.pages))
            if (photos > 0) add(pluralStringResource(R.plurals.photos_n, photos, photos))
        }
        Text(parts.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
        val missing = if (a.pages > 1) (1..a.pages).filter { it !in a.seen } else emptyList()
        if (missing.isNotEmpty()) Text(stringResource(R.string.advice_missing_pages, missing.joinToString(", ")), color = Oled.Danger, fontSize = 13.sp)
        if (lines.isEmpty()) Text(stringResource(R.string.advice_unread), color = Oled.Danger, fontSize = 13.sp)
    }
}

/** Рядок SKU: галочка ліворуч (підтверджено), SKU, кількість, опис, упаковка; праворуч — палети. Дотик — екран SKU. */
@Composable
private fun LineRow(l: AdviceLine, kg: Double?, comma: Boolean, highlight: Boolean, onTap: () -> Unit) {
    val haptics = LocalHaptics.current
    val r = l.pallets()
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlight) SelectedInk.copy(alpha = 0.12f) else Oled.RowFill)
            .then(if (highlight) Modifier.border(1.5.dp, SelectedInk.copy(alpha = 0.7f), shape) else Modifier)
            .clickable { haptics.tap(); onTap() }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { CheckCircle(l.done) }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                listOf(l.sku.ifEmpty { "—" }, stringResource(R.string.pcs_value, n(l.qty, comma))).joinToString("  ·  "),
                color = if (l.done) Oled.TextSecondary else Oled.TextPrimary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (l.description.isNotEmpty()) Text(l.description, color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val info = buildList {
                if (l.unitsPerBox > 0 && l.boxesPerPallet > 0) add(
                    if (l.perRow > 0 && l.rows > 0) stringResource(R.string.line_rows_config, n(l.perRow, comma), n(l.rows, comma), n(l.unitsPerBox, comma))
                    else Pallets.PackConfig(l.boxesPerPallet, l.unitsPerBox).text(),
                )
                kg?.let { add(stringResource(R.string.kg_approx, kgText(it, comma))) }
            }
            if (info.isNotEmpty()) Text(info.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
            // Прийнято частину (чи не стільки, скільки чекали) — видно одразу в списку.
            if (l.received > 0 && l.received != l.qty) Text(
                if (l.received < l.qty) stringResource(R.string.line_received_part, n(l.received, comma), n(l.qty, comma), n(l.qty - l.received, comma))
                else stringResource(R.string.line_received_over, n(l.received, comma), n(l.qty, comma)),
                color = Oled.Accent, fontSize = 13.sp,
            )
            if (l.flagged && !l.done) Text(stringResource(R.string.line_check), color = Oled.Danger, fontSize = 13.sp)
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp, end = 8.dp)) {
            Text(r?.let { n(it.totalPallets, comma) } ?: "—", color = if (l.done) Oled.TextSecondary else Oled.TextPrimary, fontSize = 22.sp)
            Text(
                r?.let { if (it.hasPartial && it.fullPallets > 0) "${n(it.fullPallets, comma)} + 1" else pluralStringResource(R.plurals.pallets_word, it.totalPallets.toInt()) } ?: "",
                color = Oled.TextSecondary, fontSize = 12.sp,
            )
        }
    }
}
