package com.blacklaunch.intrivo.ui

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
    val open = all.filter { it.closedAt == null }.sortedByDescending { it.createdAt }
    val closed = all.filter { it.closedAt != null }.sortedByDescending { it.closedAt }.take(RECENT_CLOSED)
    val shift = shiftNow(overview, now)
    Column(Modifier.fillMaxSize()) {
        if (open.isEmpty() && closed.isEmpty()) {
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
                if (open.isNotEmpty()) item(key = "open") { SectionTitle(stringResource(R.string.home_open)) }
                // Свайп уліво — видалити (з «Повернути» у банері).
                items(open, key = { "o${it.id}" }) { d -> SwipeRow(d.id, true, { onDelete(d) }) { DeliveryCard(d, overview!!, now, comma, highlight = true) { onOpen(d) } } }
                if (closed.isNotEmpty()) item(key = "closed") { SectionTitle(stringResource(R.string.home_closed)) }
                items(closed, key = { "c${it.id}" }) { d -> SwipeRow(d.id, true, { onDelete(d) }) { DeliveryCard(d, overview!!, now, comma, highlight = false) { onClosed(d) } } }
                shift?.takeIf { it.units > 0 }?.let { item(key = "shift") { Box(Modifier.padding(top = 8.dp)) { ShiftBlock(it, comma) } } }
                item(key = "end") { Spacer(Modifier.height(12.dp)) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RoundButton(Glyph.More, stringResource(R.string.more), onMore, size = 48.dp) }
            SheetButton(stringResource(R.string.delivery_new), onNew, tone = Tone.Confirm)
            Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
}

/** Картка доставки: назва, час, «SKU 2 з 6 · палет 3 · вузиків 1». */
@Composable
private fun DeliveryCard(d: Delivery, o: Overview, now: Long, comma: Boolean, highlight: Boolean, onClick: () -> Unit) {
    val advices = o.advices.filter { it.deliveryId == d.id }
    val ids = advices.map { it.id }.toSet()
    val s = Deliveries.summary(d, advices, o.lines.filter { it.adviceId in ids }, o.receipts.filter { it.deliveryId == d.id })
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .then(if (highlight) Modifier.pencilFrame(18.dp, seed = (d.id % 50).toInt() + 3, alpha = 0.6f, frost = Oled.palette.frost) else Modifier)
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(d.name.ifEmpty { dayText(d.createdAt) }, color = if (highlight) Oled.TextPrimary else Oled.TextSecondary, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        TimeLines(d, now)
        Text(
            stringResource(R.string.home_card, s.skusDone, s.skus, n(s.pallets.toLong(), comma), n(s.carts.toLong(), comma)),
            color = Oled.TextSecondary, fontSize = 14.sp,
        )
    }
}

private const val RECENT_CLOSED = 5
