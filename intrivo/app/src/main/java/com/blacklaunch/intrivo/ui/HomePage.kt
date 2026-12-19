package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
 * Головний екран: доставки, кожна окремою карткою. Відкриті — угорі (їх може бути кілька), нижче — кілька останніх
 * закритих; уся історія — у «⋯». Під списком — «За зміну». Унизу — «⋯» і синя «Нова доставка».
 */
@Composable
fun HomePage(
    overview: Overview?,
    onOpen: (Delivery) -> Unit,
    onClosed: (Delivery) -> Unit,
    onDelete: (Delivery) -> Unit = {},
    onNew: () -> Unit,
    onMore: () -> Unit,
) {
    val comma = decimalComma()
    val now = ticking()
    val all = overview?.deliveries.orEmpty().filter { it.startedAt != null || it.closedAt == null }
    // Сьогоднішні — угорі (найновіша перша); вчорашні й старші — під розділювачем «Раніше»: спершу незакінчені (з 0.8).
    val dayStart = remember(now / 60_000) {
        java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis
    }
    val today = all.filter { it.createdAt >= dayStart }.sortedByDescending { it.createdAt }
    val open = all.filter { it.createdAt < dayStart && it.closedAt == null }.sortedByDescending { it.createdAt }
    val closed = all.filter { it.createdAt < dayStart && it.closedAt != null }.sortedByDescending { it.closedAt }.take(RECENT_CLOSED)
    val shift = shiftNow(overview, now)
    Column(Modifier.fillMaxSize()) {
        if (today.isEmpty() && open.isEmpty() && closed.isEmpty()) {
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
                if (today.isNotEmpty()) item(key = "today") { SectionTitle(stringResource(R.string.home_today)) }
                // Свайп уліво — видалити (з «Повернути» у банері).
                items(today, key = { "t${it.id}" }) { d ->
                    SwipeRow(d.id, true, { onDelete(d) }) { DeliveryCard(d, overview!!, now, comma, highlight = d.closedAt == null) { if (d.closedAt == null) onOpen(d) else onClosed(d) } }
                }
                if (open.isNotEmpty() || closed.isNotEmpty()) item(key = "earlier") { SectionTitle(stringResource(R.string.home_earlier), divider = today.isNotEmpty()) }
                items(open, key = { "o${it.id}" }) { d -> SwipeRow(d.id, true, { onDelete(d) }) { DeliveryCard(d, overview!!, now, comma, highlight = true) { onOpen(d) } } }
                items(closed, key = { "c${it.id}" }) { d -> SwipeRow(d.id, true, { onDelete(d) }) { DeliveryCard(d, overview!!, now, comma, highlight = false) { onClosed(d) } } }
                shift?.takeIf { it.units > 0 }?.let { item(key = "shift") { Box(Modifier.padding(top = 8.dp)) { ShiftBlock(it, comma) } } }
                item(key = "end") { Spacer(Modifier.height(12.dp)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RoundButton(Glyph.More, stringResource(R.string.more), onMore, size = 48.dp) }
            SheetButton(stringResource(R.string.delivery_new), onNew, tone = Tone.Confirm, mark = false)
            Box(Modifier.weight(1f))
        }
    }
}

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
private fun DeliveryCard(d: Delivery, o: Overview, now: Long, comma: Boolean, highlight: Boolean, onClick: () -> Unit) {
    val advices = o.advices.filter { it.deliveryId == d.id }
    val ids = advices.map { it.id }.toSet()
    val lines = o.lines.filter { it.adviceId in ids }
    val s = Deliveries.summary(d, advices, lines, o.receipts.filter { it.deliveryId == d.id })
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .then(if (highlight) Modifier.pencilFrame(18.dp, seed = (d.id % 50).toInt() + 3, alpha = 0.6f, frost = Oled.palette.frost) else Modifier)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StateMark(open = d.closedAt == null, complete = s.skusDone >= s.skus)
            Text(d.title(), color = if (highlight) Oled.TextPrimary else Oled.TextSecondary, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        // З 0.9.4: «Відкрито 07:12 · Триває 2 год 5 хв» / «Закрито 15:40 · Тривалість 8 год»; паузу окремо не пишемо.
        val start = d.startedAt
        if (start == null) Text(stringResource(R.string.delivery_not_started), color = Oled.TextSecondary, fontSize = 14.sp)
        else {
            val end = d.closedAt ?: now
            val total = end - start - d.pausedMs
            Text(
                if (d.closedAt == null) stringResource(R.string.card_open_running, clock(start), durationText(total))
                else stringResource(R.string.card_closed_took, clock(end), durationText(total)),
                color = Oled.TextSecondary, fontSize = 14.sp,
            )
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

private const val RECENT_CLOSED = 5
