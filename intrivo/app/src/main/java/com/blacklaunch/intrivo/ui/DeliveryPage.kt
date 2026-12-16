package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.blacklaunch.intrivo.calc.DocIssue
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.calc.Pallets
import com.blacklaunch.intrivo.calc.ShiftFact
import com.blacklaunch.intrivo.calc.DeliverySummary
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

/** «За зміну»: зміна, у яку зараз [now], і що в ній прийнято (за фактом — прийоми в її межах); null — поза змінами. */
internal fun shiftNow(overview: Overview?, now: Long): ShiftFact? {
    val o = overview ?: return null
    val shift = Shifts.of(now) ?: return null
    return Deliveries.shiftFact(shift.number, Shifts.bounds(shift, now), o.receipts)
}

/**
 * Доставка (контейнер). Немає — «Нова доставка» посередині внизу. Є — пошук унизу (4 останні цифри SKU чи PA,
 * штрихкод або цифри з фото), підсумок з часом, «Цікаво» (доставка й зміна) і картки преадвайсів. Дотик до SKU —
 * екран SKU. Унизу: «⋯» і посередині синя «Додати преадвайс».
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
    onOthers: (List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit,
    onFromDocs: (String) -> Unit,
    onAddLine: ((Advice, String) -> Unit)? = null,
    onProtocol: (() -> Unit)? = null,
) {
    val comma = decimalComma()
    val now = ticking()
    // Клавіатура відкрита (шукаєш) — пошук лежить просто на ній, кнопки під ним ховаємо (як у Гліфі).
    val typing = WindowInsets.isImeVisible
    Column(Modifier.fillMaxSize()) {
        if (state != null) {
            val list = rememberLazyListState()
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fadingEdges(list).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                deliveryItems(state, overview, now, reading, query, comma, onAdvice, onLine, onOthers, onFromDocs, onAddLine, onProtocol)
                item(key = "end") { Spacer(Modifier.height(12.dp)) }
            }
            // Пошук унизу, як у Гліфі й лаунчері: під пальцем і не під банерами, що з'являються вгорі.
            SearchRow(query, onQuery, onScanBarcode, onScanText)
        }
        if (state == null || !typing) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RoundButton(Glyph.More, stringResource(R.string.more), onMore, size = 48.dp) }
            SheetButton(stringResource(R.string.delivery_add_advice), onAddPhotos, tone = Tone.Confirm)
            Box(Modifier.weight(1f))
        }
    }
}

/** Пошук (унизу, над кнопками): поле для цифр і дві кнопки — штрихкод і цифри з фото. */
@Composable
private fun SearchRow(query: String, onQuery: (String) -> Unit, onScanBarcode: () -> Unit, onScanText: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
    onOthers: (List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit = {},
    onFromDocs: ((String) -> Unit)? = null,
    onAddLine: ((Advice, String) -> Unit)? = null,
    onProtocol: (() -> Unit)? = null,
) {
    val byAdvice = state.lines.groupBy { it.adviceId }
    val byLine = state.receipts.groupBy { it.lineId }
    // Звірка з наклейками й деліверкою (з 0.5) — для позначок у рядках і «подивись N» у шапці PA.
    val checks = state.advices.flatMap { a -> com.blacklaunch.intrivo.calc.Docs.check(a, byAdvice[a.id].orEmpty(), state.docs) }.associateBy { it.line.id }
    fun look(a: Advice) = byAdvice[a.id].orEmpty().count { checks[it.id]?.needsLook == true }
    fun row(l: AdviceLine, a: Advice, lines: List<AdviceLine>, highlight: Boolean, onTap: () -> Unit): @Composable () -> Unit = {
        LineRow(l, Deliveries.layout(l, state.delivery), byLine[l.id].orEmpty(), comma, highlight, onTap, checks[l.id], sources = query.isNotEmpty(), discrepancies = state.discrepancies)
    }
    if (query.isEmpty()) {
        val summary = Deliveries.summary(state.delivery, state.advices, state.lines, state.receipts)
        val stats = Deliveries.stats(state.advices, state.lines)
        item(key = "summary") { Summary(state.delivery, summary, now, comma) }
        item(key = "fun") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Curious(stats, summary, comma)
                if (state.delivery.closedAt == null) shiftNow(overview, now)?.takeIf { it.units > 0 }?.let { ShiftBlock(it, comma) }
            }
        }
        // Бланк браку / надлишку — на видноті, щойно є хоч один запис (з 0.8).
        val onSheet = state.discrepancies.count { com.blacklaunch.intrivo.data.Discrepancy.onProtocol(it.kind) }
        if (onSheet > 0 && onProtocol != null) item(key = "protocol") {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).pencilFrame(18.dp, seed = 41, alpha = 0.6f).clickable(onClick = onProtocol).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.protocol_card, onSheet), color = Oled.TextPrimary, fontSize = 17.sp, modifier = Modifier.weight(1f))
                Text("›", color = Oled.TextSecondary, fontSize = 20.sp)
            }
        }
        if (state.others.isNotEmpty()) item(key = "others") { OthersCard(state, comma, onFromDocs, onPhotos = onOthers) { onOthers(state.others) } }
        if (reading > 0) item(key = "reading") {
            Text(stringResource(R.string.reading), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
        }
        state.advices.asReversed().forEach { a ->
            val lines = byAdvice[a.id].orEmpty()
            item(key = "a${a.id}") { AdviceHeader(a, lines, state.photos.count { it.adviceId == a.id }, comma, highlight = false, look = look(a)) { onAdvice(a) } }
            items(lines, key = { "l${it.id}" }) { l -> row(l, a, lines, false) { onLine(l) }() }
        }
        // Помічниця: що робити далі (вимикається в Налаштуваннях).
        if (Helper.on && state.delivery.closedAt == null) item(key = "tip") {
            HelperTip(
                stringResource(
                    when {
                        state.advices.isEmpty() -> R.string.tip_delivery_empty
                        checks.values.any { it.needsLook } -> R.string.tip_delivery_look
                        else -> R.string.tip_delivery
                    },
                ),
                Modifier.padding(top = 16.dp, bottom = 8.dp),
            )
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
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.search_none, query), color = Oled.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
                // Камера не знайшла цього SKU — додати вручну в потрібний PA (повний номер — одразу вписаний).
                if (onAddLine != null) state.advices.filter { it.kind == 0 }.take(6).forEach { a ->
                    SheetButton(
                        stringResource(R.string.add_sku_to, if (a.number.isEmpty()) "—" else a.number),
                        { onAddLine(a, if (query.length >= 8 && query.all(Char::isDigit)) query else "") },
                    )
                }
            }
        }
        found.forEach { (a, lines, m) ->
            val all = byAdvice[a.id].orEmpty()
            item(key = "a${a.id}") { AdviceHeader(a, all, state.photos.count { it.adviceId == a.id }, comma, highlight = m.second, look = look(a)) { onAdvice(a) } }
            items(lines, key = { "l${it.first.id}" }) { (l, lm) -> row(l, a, all, lm > 0) { onLine(l) }() }
        }
    }
}

/**
 * Головне: назва й час; великим — SKU прийнято з усіх; нижче — PA готові, палети ONEWAY і вузики CRTN (з прийомів),
 * вага за преадвайсами; прогноз палет — лише для SKU, які розкладаємо з контейнера.
 */
@Composable
private fun Summary(d: Delivery, s: DeliverySummary, now: Long, comma: Boolean) {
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
            Text(stringResource(R.string.summary_skus), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.weight(1f).padding(bottom = 8.dp))
            Text(s.skusDone.toString(), color = Oled.TextPrimary, fontSize = 44.sp)
            Text(" / " + s.skus, color = Oled.TextSecondary, fontSize = 22.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        Text(stringResource(R.string.summary_advices, s.advicesDone, s.advices), color = Oled.TextSecondary, fontSize = 14.sp)
        Text(stringResource(R.string.summary_received, n(s.pallets.toLong(), comma), n(s.carts.toLong(), comma)), color = Oled.TextSecondary, fontSize = 14.sp)
        s.layoutLeft?.let { Text(stringResource(R.string.summary_layout_left, n(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp) }
        s.weightKg?.let { Text(stringResource(R.string.summary_weight, kgText(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp) }
        if (s.layoutUnknown > 0) Text(pluralStringResource(R.plurals.delivery_unknown, s.layoutUnknown, s.layoutUnknown), color = Oled.Accent, fontSize = 13.sp)
    }
}

/** Фото, що не преадвайси (наклейки палет, деліверки): поки лише зберігаємо; дотик — подивитись. */
@Composable
private fun OthersCard(
    state: DeliveryState, comma: Boolean, onFromDocs: ((String) -> Unit)?,
    onPhotos: (List<com.blacklaunch.intrivo.data.AdvicePhoto>) -> Unit = {}, onClick: () -> Unit,
) {
    val count = state.others.size
    val docs = state.docs
    val issues = remember(state.advices, state.lines, docs) { Docs.issues(state.advices, state.lines, docs) }
    val haptics = com.blacklaunch.intrivo.ui.LocalHaptics.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.others_title), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.weight(1f))
            Text(pluralStringResource(R.plurals.photos_n, count, count) + "  ›", color = Oled.TextSecondary, fontSize = 15.sp)
        }
        if (docs.isNotEmpty()) {
            val pallets = Docs.pallets(docs).size
            val notes = docs.filter { it.kind == Docs.NOTE }.map { it.dn to it.page }.distinct().size
            val tags = docs.filter { it.kind == Docs.TAG }.map { it.hu }.distinct().size
            Text(stringResource(R.string.docs_summary, pallets, notes, tags), color = Oled.TextSecondary, fontSize = 14.sp)
        }
        val unreadPhotos = state.others.filter { p -> docs.none { it.photoId == p.id } }
        val unread = unreadPhotos.size
        if (unread > 0) Text(stringResource(R.string.docs_unread, unread), color = Oled.TextSecondary, fontSize = 13.sp)
        // Фото за видами по всій доставці (з 0.5): дотик — гортати лише цей вид.
        fun ofKind(k: Int) = state.others.filter { p -> docs.any { it.photoId == p.id && it.kind == k } }
        val kinds = listOf(
            R.string.adv_cat_advice to state.photos.filter { it.path.isNotEmpty() },
            R.string.adv_cat_labels to ofKind(Docs.LABEL),
            R.string.adv_cat_notes to ofKind(Docs.NOTE),
            R.string.cat_tags to ofKind(Docs.TAG),
            R.string.cat_unread to unreadPhotos,
        ).filter { it.second.isNotEmpty() }
        if (kinds.isNotEmpty()) Row(
            Modifier.padding(top = 6.dp).horizontalScroll(androidx.compose.foundation.rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            kinds.forEach { (title, list) -> ChoiceChip(stringResource(title, list.size), selected = false) { haptics.tap(); onPhotos(list) } }
        }
        // «Деліверка каже інакше» тепер — у звірці кожного PA (червоним у рядках і «подивись N» у шапці).
        // «У документах є, у преадвайсі нема» — коротко, одним рядком на PA (з 0.8): дотик — розгорнути.
        var wide by remember { mutableStateOf(false) }
        issues.filterIsInstance<DocIssue.NotInAdvice>().groupBy { it.pa }.forEach { (pa, list) ->
            val skus = list.map { it.sku }.distinct()
            val shown = if (wide) skus else skus.take(SHORT_SKUS)
            val more = skus.size - shown.size
            Text(
                stringResource(R.string.issue_not_in_advice_pa, pa, shown.joinToString(", ") + if (more > 0) " " + stringResource(R.string.issue_more, more) else ""),
                color = Oled.Accent, fontSize = 14.sp,
                modifier = Modifier.padding(top = 4.dp).clickable(enabled = skus.size > SHORT_SKUS) { wide = !wide },
            )
        }
        issues.filter { it !is DocIssue.NoteDiffers && it !is DocIssue.NotInAdvice }.forEach { issue ->
            val n = { v: Long -> Display.number(v.toString(), comma) }
            val text = when (issue) {
                is DocIssue.NoAdvice -> {
                    val where = listOfNotNull(
                        issue.pallets.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.doc_pallets, it.joinToString(", ")) },
                        issue.notes.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.doc_note, it.joinToString(", ")) },
                    ).joinToString(" · ")
                    if (where.isEmpty()) stringResource(R.string.issue_no_advice_plain, issue.pa) else stringResource(R.string.issue_no_advice, issue.pa, where)
                }
                is DocIssue.NotInAdvice -> stringResource(R.string.issue_not_in_advice, issue.sku, issue.pa, n(issue.qty))
                is DocIssue.NoteDiffers -> stringResource(R.string.issue_note_differs, issue.sku, n(issue.note), n(issue.advice))
            }
            Text(text, color = Oled.Accent, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
            if (issue is DocIssue.NoAdvice && onFromDocs != null) {
                ChoiceChip(stringResource(R.string.docs_create_pa), selected = false) { haptics.confirm(); onFromDocs(issue.pa) }
            }
        }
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

/** «Цікаво» — дрібно, окремим блоком: скільки перекинуто вручну, найважчий PA. */
@Composable
private fun Curious(s: DeliveryStats, sum: DeliverySummary, comma: Boolean) {
    val heaviest = s.heaviest?.takeIf { s.advices > 1 }
    if (sum.units == 0L && heaviest == null) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.curious_title), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 2.dp))
        if (sum.units > 0) CuriousLine(stringResource(R.string.curious_by_hand), stringResource(R.string.units_value, n(sum.units, comma)))
        heaviest?.let { (num, kg) ->
            CuriousLine(stringResource(R.string.curious_heaviest), (if (num.isEmpty()) "" else "$num · ") + stringResource(R.string.kg_value, kgText(kg, comma)))
        }
    }
}

/** «За зміну» — за фактом: що прийнято в межах зміни в усіх доставках. */
@Composable
internal fun ShiftBlock(t: ShiftFact, comma: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(if (t.shift == 1) R.string.shift_first else R.string.shift_second), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 2.dp))
        CuriousLine(stringResource(R.string.shift_deliveries), t.deliveries.toString())
        CuriousLine(stringResource(R.string.shift_pallets), n(t.pallets.toLong(), comma))
        CuriousLine(stringResource(R.string.shift_carts), n(t.carts.toLong(), comma))
        CuriousLine(stringResource(R.string.curious_by_hand), stringResource(R.string.units_value, n(t.units, comma)))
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
private fun AdviceHeader(a: Advice, lines: List<AdviceLine>, photos: Int, comma: Boolean, highlight: Boolean, look: Int = 0, onClick: () -> Unit) {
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
            add(stringResource(R.string.advice_skus, lines.size))
            a.weightKg?.let { add(stringResource(R.string.kg_value, kgText(it, comma))) }
            if (a.pages > 1) add(stringResource(R.string.advice_pages, a.seen.size, a.pages))
            if (photos > 0) add(pluralStringResource(R.plurals.photos_n, photos, photos))
            if (a.fromDocs) add(stringResource(R.string.advice_from_docs))
        }
        Text(parts.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
        if (look > 0) Text(stringResource(R.string.advice_look, look), color = Oled.Danger, fontSize = 13.sp)
        val missing = if (a.pages > 1) (1..a.pages).filter { it !in a.seen } else emptyList()
        if (missing.isNotEmpty()) Text(stringResource(R.string.advice_missing_pages, missing.joinToString(", ")), color = Oled.Danger, fontSize = 13.sp)
        if (lines.isEmpty()) Text(stringResource(R.string.advice_unread), color = Oled.Danger, fontSize = 13.sp)
    }
}

/**
 * Рядок SKU: галочка ліворуч (прийнято все), SKU, кількість, опис, упаковка, прийнято частину. Праворуч: «Розкласти» —
 * скільки палет вийде; «Уже на палетах» — скільки лишилось прийняти (готове — скільки палет і вузиків пішло).
 */
@Composable
private fun LineRow(
    l: AdviceLine, layout: Boolean, got: List<com.blacklaunch.intrivo.data.Receipt>, comma: Boolean, highlight: Boolean, onTap: () -> Unit,
    check: com.blacklaunch.intrivo.calc.LineCheck? = null, sources: Boolean = false,
    discrepancies: List<com.blacklaunch.intrivo.data.Discrepancy> = emptyList(),
) {
    val haptics = LocalHaptics.current
    val r = if (layout) Pallets.calc(com.blacklaunch.intrivo.calc.PalletInput((l.qty - l.received).coerceAtLeast(0), l.unitsPerBox, l.boxesPerPallet)) else null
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
            }
            if (info.isNotEmpty()) Text(info.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
            // Прийнято частину (чи не стільки, скільки чекали) — видно одразу в списку.
            if (l.received > l.qty) Text(stringResource(R.string.line_received_over, n(l.received, comma), n(l.qty, comma)), color = Oled.Accent, fontSize = 13.sp)
            // Як прийнято (палети · коробки · шт, куди), що лишилось, брак / надлишок (з 0.6).
            LineFacts(l, got, discrepancies)
            if (l.flagged && !l.done && check?.needsLook != true) Text(stringResource(R.string.line_check), color = Oled.Accent, fontSize = 13.sp)
            // Звірка: прочитано 0 / документи кажуть інакше / нема в деліверці / «Не приїхало».
            when (check?.status) {
                com.blacklaunch.intrivo.calc.CheckStatus.ZERO -> R.string.line_look_zero
                com.blacklaunch.intrivo.calc.CheckStatus.DIFF -> R.string.line_look_diff
                com.blacklaunch.intrivo.calc.CheckStatus.NOT_IN_NOTE -> R.string.line_look_not_in_note
                com.blacklaunch.intrivo.calc.CheckStatus.SKIPPED -> R.string.line_skipped
                else -> null
            }?.let { Text(stringResource(it), color = if (check?.needsLook == true) Oled.Danger else Oled.TextSecondary, fontSize = 13.sp) }
            // У пошуку — що кажуть усі джерела, щоб звірити, не відкриваючи.
            if (sources && check != null && (check.labels != null || check.note != null)) Text(checkSources(check, comma), color = Oled.TextSecondary, fontSize = 13.sp)
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(start = 8.dp, end = 8.dp)) {
            val pallets = got.filter { !it.cart }.sumOf { it.pallets }
            val carts = got.filter { it.cart }.sumOf { it.pallets }
            val left = (l.qty - l.received).coerceAtLeast(0)
            val (big, small) = when {
                l.done || (left == 0L && got.isNotEmpty()) -> (if (carts > 0 && pallets == 0) carts else pallets).toString() to
                    if (carts > 0 && pallets == 0) pluralStringResource(R.plurals.carts_word, carts) else pluralStringResource(R.plurals.pallets_word, pallets)
                layout -> (r?.let { n(it.totalPallets, comma) } ?: "—") to
                    (r?.let { if (it.hasPartial && it.fullPallets > 0) "${n(it.fullPallets, comma)} + 1" else pluralStringResource(R.plurals.pallets_word, it.totalPallets.toInt()) } ?: "")
                l.qty <= 0 -> "—" to stringResource(R.string.line_left_short)
                else -> n(left, comma) to stringResource(R.string.line_left_short)
            }
            Text(big, color = if (l.done) Oled.TextSecondary else Oled.TextPrimary, fontSize = 22.sp)
            Text(small, color = Oled.TextSecondary, fontSize = 12.sp)
        }
    }
}

private const val SHORT_SKUS = 3
