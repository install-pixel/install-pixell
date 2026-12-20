package com.blacklaunch.intrivo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.blacklaunch.intrivo.calc.HistoryTree
import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.Overview
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.data.Delivery
import com.blacklaunch.intrivo.ui.theme.Oled

/**
 * Головний екран: доставки, кожна окремою карткою. З 0.9.4.1 — уся історія тут: Сьогодні → не закінчені з минулих днів →
 * цей тиждень → минулі тижні, місяці, роки згорнуті ([HistoryTree], розгортання дотиком). Під списком — «За зміну».
 * Унизу — лупа (пошук розгортається: доставка, REC, дата, SKU, PA, дописана назва) і синя «Нова доставка».
 */
@Composable
fun HomePage(
    overview: Overview?,
    onOpen: (Delivery) -> Unit,
    onClosed: (Delivery) -> Unit,
    onDelete: (Delivery) -> Unit = {},
    onMenu: (Delivery) -> Unit = {},
    onNew: () -> Unit,
    /** Камера пошуку (з 0.9.9.1): штрихкод чи цифри з фото — у поле пошуку. */
    onCamera: (((String) -> Unit) -> Unit)? = null,
) {
    val comma = decimalComma()
    val now = ticking()
    val all = overview?.deliveries.orEmpty().filter { it.startedAt != null || it.closedAt == null }
    val byId = all.associateBy { it.id }
    // Однакові назви (той самий день і REC, без дописаного) — друга й далі з «№2», «№3» (з 0.9.6.1).
    val nos = remember(all) {
        all.groupBy { it.title() }.values.filter { it.size > 1 }
            .flatMap { same -> same.sortedBy { it.createdAt }.mapIndexed { i, d -> d.id to i + 1 }.drop(1) }.toMap()
    }
    val tree = remember(all, now / 60_000) {
        HistoryTree.build(all.map { HistoryTree.Entry(it.id, it.createdAt, it.closedAt == null) }, now)
    }
    var expanded by rememberSaveable { mutableStateOf(setOf<String>()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    BackHandler(enabled = searching) { searching = false; query = "" }
    val shift = shiftNow(overview, now)
    val q = query.trim()
    val found = if (searching && q.isNotEmpty()) all.filter { matches(it, overview!!, q) }.sortedByDescending { it.createdAt } else null

    @Composable
    fun Card(d: Delivery) {
        SwipeRow(d.id, true, { onDelete(d) }) {
            DeliveryCard(d, overview!!, now, comma, highlight = d.closedAt == null, no = nos[d.id], onLongClick = { onMenu(d) }) { if (d.closedAt == null) onOpen(d) else onClosed(d) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (tree.isEmpty) {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GlyphIcon(Glyph.Pallet, null, tint = Oled.TextSecondary, size = 40.dp)
                Text(stringResource(R.string.delivery_empty), color = Oled.TextPrimary, fontSize = 18.sp, textAlign = TextAlign.Center)
                Text(stringResource(R.string.delivery_empty_hint), color = Oled.TextSecondary, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
            }
        } else {
            val list = rememberLazyListState()
            LazyColumn(state = list, modifier = Modifier.weight(1f).fadingEdges(list).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (found != null) {
                    if (found.isEmpty()) item(key = "none") {
                        Text(
                            stringResource(R.string.search_none, q), color = Oled.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                        )
                    }
                    items(found, key = { "f${it.id}" }) { Card(it) }
                } else {
                    var divider = false
                    fun section(key: String, title: Int, ids: List<Long>) {
                        if (ids.isEmpty()) return
                        val line = divider
                        item(key = key) { SectionTitle(stringResource(title), divider = line) }
                        items(ids.mapNotNull { byId[it] }, key = { "$key${it.id}" }) { Card(it) }
                        divider = true
                    }
                    section("today", R.string.home_today, tree.today)
                    // Підсумок зміни (з 1.0) — одразу під сьогоднішніми доставками, до історії: тихе тло без рамки,
                    // щоб не плутати з картками доставок (їх за день буває 2–3).
                    shift?.takeIf { it.units > 0 }?.let {
                        item(key = "shift") {
                            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Oled.RowFill).padding(horizontal = 6.dp, vertical = 10.dp)) { ShiftBlock(it, comma) }
                        }
                        divider = true
                    }
                    section("unfinished", R.string.home_unfinished, tree.unfinished)
                    // «Цей тиждень» — капсула, як групи нижче (з 0.9.8.1): дотик розгортає / згортає.
                    if (tree.week.isNotEmpty()) {
                        val open = "week" in expanded
                        item(key = "week") {
                            Box(Modifier.padding(top = if (divider) 8.dp else 0.dp)) {
                                GroupRow(stringResource(R.string.home_week), tree.week.size, 0, open) { expanded = if (open) expanded - "week" else expanded + "week" }
                            }
                        }
                        if (open) items(tree.week.mapNotNull { byId[it] }, key = { "week${it.id}" }) { d -> Box(Modifier.padding(start = 12.dp)) { Card(d) } }
                        divider = true
                    }
                    if (tree.groups.isNotEmpty()) {
                        val line = divider
                        item(key = "earlier") { SectionTitle(stringResource(R.string.home_earlier), divider = line) }
                    }
                    // Згорнуті групи: тиждень → місяць → рік, з відступом за глибиною.
                    fun group(g: HistoryTree.Group, depth: Int) {
                        val open = g.key in expanded
                        item(key = g.key) {
                            GroupRow(groupLabel(g), g.ids.size, depth, open) { expanded = if (open) expanded - g.key else expanded + g.key }
                        }
                        if (!open) return
                        if (g.children.isEmpty()) items(g.ids.mapNotNull { byId[it] }, key = { "${g.key}#${it.id}" }) { d ->
                            Box(Modifier.padding(start = (12 * depth + 12).dp)) { Card(d) }
                        }
                        else g.children.forEach { group(it, depth + 1) }
                    }
                    tree.groups.forEach { group(it, 0) }
                }
                item(key = "end") { Spacer(Modifier.height(12.dp)) }
            }
        }
        if (searching) SearchBar(query, { query = it.take(30) }, stringResource(R.string.home_search_hint), { searching = false; query = "" }, digits = false, onCamera = onCamera?.let { cam -> { cam { query = it.take(30) } } })
        else ActionBar(stringResource(R.string.delivery_new), onAction = onNew, onSearch = if (!tree.isEmpty) ({ searching = true }) else null)
    }
}

/** Пошук на головному: дописана назва й авто-частина (дата, REC), номер PA, SKU (як у пошуку доставки — кінцеві цифри). */
private fun matches(d: Delivery, o: Overview, q: String): Boolean {
    if (d.title().contains(q, ignoreCase = true)) return true
    val digits = q.filter { it.isDigit() }
    if (digits.length < 3 || digits.length != q.replace(" ", "").length) return false
    val advices = o.advices.filter { it.deliveryId == d.id }
    if (advices.any { Deliveries.match(it.number, digits) > 0 }) return true
    val ids = advices.map { it.id }.toSet()
    return o.lines.any { it.adviceId in ids && Deliveries.match(it.sku, digits) > 0 }
}

private fun groupLabel(g: HistoryTree.Group): String = when (g.kind) {
    HistoryTree.Kind.WEEK -> weekRange(g.from, g.to)
    HistoryTree.Kind.MONTH -> g.from.month.getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, Locale.getDefault())
        .replaceFirstChar { it.titlecase(Locale.getDefault()) }
    HistoryTree.Kind.YEAR -> g.from.year.toString()
}

/** Згорнута група історії — капсула в рамці (з 0.9.8.1), щоб межі було видно: «▸ 7–13.12 · 5 доставок». */
@Composable
private fun GroupRow(label: String, count: Int, depth: Int, open: Boolean, onToggle: () -> Unit) {
    val haptics = LocalHaptics.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = (12 * depth).dp)
            .clip(RoundedCornerShape(16.dp))
            .pencilFrame(16.dp, seed = label.hashCode().mod(40) + 5, alpha = 0.45f, frost = Oled.palette.frost)
            .clickable { haptics.tap(); onToggle() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GlyphIcon(Glyph.Back, null, tint = Oled.TextSecondary, size = 18.dp, modifier = Modifier.rotate(if (open) -90f else 180f))
        Text(label, color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
        Text(pluralStringResource(R.plurals.deliveries_n, count, count), color = Oled.TextSecondary, fontSize = 14.sp)
    }
}

/** «7–13.12» чи «30.11–6.12». */
private fun weekRange(from: java.time.LocalDate, to: java.time.LocalDate): String =
    if (from.month == to.month) "${from.dayOfMonth}–${to.dayOfMonth}.%02d".format(to.monthValue)
    else "${from.dayOfMonth}.%02d–${to.dayOfMonth}.%02d".format(from.monthValue, to.monthValue)

@Composable
private fun SectionTitle(text: String, divider: Boolean = false) {
    Column(Modifier.fillMaxWidth().padding(top = if (divider) 14.dp else 8.dp)) {
        if (divider) Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(Oled.TextSecondary.copy(alpha = 0.35f)))
        Text(text, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp, top = if (divider) 10.dp else 0.dp))
    }
}

/** Як у месенджерах (з 0.8): жовтий кружечок — не закінчена; галочка — закрита; жовта галочка — закрита не вся. */
@Composable
private fun StateMark(open: Boolean, complete: Boolean) {
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        if (open) Box(Modifier.size(12.dp).background(OpenDot, CircleShape))
        else GlyphIcon(Glyph.Save, null, tint = if (complete) Oled.TextSecondary else OpenDot, size = 18.dp)
    }
}

/** Жовтий стану «не закінчена» — однаковий у всіх темах, як сигнал. */
private val OpenDot = androidx.compose.ui.graphics.Color(0xFFE8B931)

/** Картка доставки: назва, час, «SKU 2 з 6 · палет 3 · вузиків 1». */
@Composable
private fun DeliveryCard(d: Delivery, o: Overview, now: Long, comma: Boolean, highlight: Boolean, no: Int? = null, onLongClick: () -> Unit = {}, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    val advices = o.advices.filter { it.deliveryId == d.id }
    val ids = advices.map { it.id }.toSet()
    val lines = o.lines.filter { it.adviceId in ids }
    val s = Deliveries.summary(d, advices, lines, o.receipts.filter { it.deliveryId == d.id })
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            // Закрита — бліда рамка (з 0.9.8.1), щоб кілька поспіль не зливалися в суцільний текст; відкрита — яскрава.
            .pencilFrame(18.dp, seed = (d.id % 50).toInt() + 3, alpha = if (highlight) 0.6f else 0.28f, frost = Oled.palette.frost)
            // Дотик — відкрити, довге утримання — меню (назва, закрити, видалити; з 0.9.6.1), свайп уліво — видалити.
            .combinedClickable(onClick = onClick, onLongClick = { haptics.longPress(); onLongClick() })
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StateMark(open = d.closedAt == null, complete = s.skusDone >= s.skus)
            Text(
                d.title() + (no?.let { " · №$it" } ?: ""), color = if (highlight) Oled.TextPrimary else Oled.TextSecondary, fontSize = 18.sp, maxLines = 1,
                modifier = Modifier.marquee(),
            )
        }
        // «Відкрито 07:12 · Триває 2 год 5 хв» / «Закрито 15:40 · Тривалість 8 год» — робочий час (без перерв і пауз між
        // змінами), на кількох днях — під ним по днях (з 0.9.9.5; було «пауза 20 год»).
        val start = d.startedAt
        if (start == null) Text(stringResource(R.string.delivery_not_started), color = Oled.TextSecondary, fontSize = 14.sp)
        else {
            val end = d.closedAt ?: now
            val events = o.receipts.filter { it.deliveryId == d.id }.map { it.at } + listOfNotNull(d.lastActiveAt)
            val w = androidx.compose.runtime.remember(start, end / 60_000L, events) { com.blacklaunch.intrivo.calc.WorkTime.of(start, end, events) }
            Text(
                if (d.closedAt == null) stringResource(R.string.card_open_running, (if (dayText(start) != dayText(now)) dayText(start) + " " else "") + clock(start), durationText(w.totalMs))
                else stringResource(R.string.card_closed_took, clock(end), durationText(w.totalMs)),
                color = Oled.TextSecondary, fontSize = 14.sp,
            )
            WorkDays(w)
        }
        val card = Deliveries.card(d, s, lines)
        val pallets = card.palletsAbout?.let { stringResource(R.string.card_pallets_about, n(card.pallets.toLong(), comma), n(it, comma)) }
            ?: stringResource(R.string.card_pallets, n(card.pallets.toLong(), comma))
        Text(
            listOfNotNull(stringResource(R.string.card_skus, s.skusDone, s.skus), pallets, card.ready?.let { stringResource(R.string.card_ready, it) }).joinToString(" · "),
            color = Oled.TextSecondary, fontSize = 14.sp,
        )
    }
}

