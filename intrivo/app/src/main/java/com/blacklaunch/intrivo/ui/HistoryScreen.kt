package com.blacklaunch.intrivo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.DeliveryViewModel
import com.blacklaunch.intrivo.Overview
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground

/**
 * Історія доставок: закриті доставки, найновіші вгорі, з пошуком (назва, рампа, номер PA чи SKU — 4 останні цифри).
 * Дотик — доставка повністю: підсумок і час, «Цікаво», картки PA, фото, кожне SKU — лише подивитись.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(dvm: DeliveryViewModel, overview: Overview?, openId: Long?, onRecords: () -> Unit, onClose: () -> Unit) {
    var detail by remember { mutableStateOf(openId) }
    var query by remember { mutableStateOf("") }
    var searching by remember { mutableStateOf(false) }
    val comma = decimalComma()
    val now = ticking()
    BackHandler(enabled = detail == null && !searching) { onClose() }
    BackHandler(enabled = detail == null && searching) { searching = false; query = "" }

    Box(Modifier.fillMaxSize().blockTouches().pageBackground()) {
        Column(Modifier.fillMaxSize().screenTop().imePadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = CALC_TOP, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.history_title), color = Oled.TextPrimary, fontSize = 22.sp, modifier = Modifier.weight(1f))
                SheetButton(stringResource(R.string.records_title), onRecords)
            }
            val o = overview
            val closed = o?.deliveries.orEmpty().filter { it.closedAt != null }.sortedByDescending { it.closedAt }
            val byDelivery = o?.advices.orEmpty().groupBy { it.deliveryId }
            val linesByAdvice = o?.lines.orEmpty().groupBy { it.adviceId }
            val q = query.trim()
            val shown = if (q.isEmpty()) closed else closed.filter { d ->
                d.title().contains(q, ignoreCase = true) || byDelivery[d.id].orEmpty().any { a ->
                    Deliveries.match(a.number, q) > 0 || linesByAdvice[a.id].orEmpty().any { Deliveries.match(it.sku, q) > 0 }
                }
            }
            val list = rememberLazyListState()
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fadingEdges(list).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                if (shown.isEmpty()) item {
                    Text(
                        stringResource(if (closed.isEmpty()) R.string.history_empty else R.string.search_none, q),
                        color = Oled.TextSecondary, fontSize = 15.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
                items(shown, key = { it.id }) { d ->
                    val advices = byDelivery[d.id].orEmpty()
                    val lines = advices.flatMap { linesByAdvice[it.id].orEmpty() }
                    val done = Deliveries.progress(advices, lines, o?.weights.orEmpty())
                    // Палети — з прийомів, як на головному й у самій доставці (з 0.9.9.7; з pack-config число різнилось).
                    val pallets = o?.receipts.orEmpty().filter { it.deliveryId == d.id && !it.cart }.sumOf { it.pallets }.toLong()
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .pencilFrame(16.dp, seed = d.id.toInt(), alpha = 0.55f)
                            .clickable { detail = d.id }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.title(), color = Oled.TextPrimary, fontSize = 17.sp, maxLines = 1, modifier = Modifier.weight(1f).marquee())
                            Text(n(pallets, comma), color = Oled.TextPrimary, fontSize = 22.sp)
                        }
                        TimeLines(d, now, o?.receipts.orEmpty().filter { it.deliveryId == d.id }.map { it.at })
                        val parts = buildList {
                            add(pluralStringResource(R.plurals.pallets_n, pallets.toInt(), n(pallets, comma)))
                            done.kg?.let { add(massText(it, comma)) }
                            add(pluralStringResource(R.plurals.advices_n, advices.size, advices.size))
                        }
                        Text(parts.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
            // Пошук — лупою (з 0.9.4.2), на місці нижньої смужки.
            if (searching || query.isNotEmpty()) SearchBar(query, { query = it.take(20) }, stringResource(R.string.history_search_hint), { searching = false; query = "" }, Modifier.screenBottom(), digits = false)
            else ActionBar(onBack = onClose, onSearch = { searching = true }, modifier = Modifier.screenBottom())
        }
        detail?.let { id -> HistoryDetail(dvm, overview, id, onClose = { if (openId != null) onClose() else detail = null }) }
    }
}

/** Одна доставка з історії — лише перегляд (з пошуком усередині). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun HistoryDetail(dvm: DeliveryViewModel, overview: Overview?, id: Long, onClose: () -> Unit) {
    val flow = remember(id) { dvm.detail(id) }
    val state by flow.collectAsState(initial = null)
    var query by remember { mutableStateOf("") }
    var adviceMenu by remember { mutableStateOf<Advice?>(null) }
    var photos by remember { mutableStateOf<List<AdvicePhoto>?>(null) }
    var photoLine by remember { mutableStateOf<AdviceLine?>(null) }
    var lineOpen by remember { mutableStateOf<AdviceLine?>(null) }
    var searching by remember { mutableStateOf(false) }
    val comma = decimalComma()
    val now = ticking()
    BackHandler(enabled = lineOpen == null && photos == null && !searching) { onClose() }
    BackHandler(enabled = lineOpen == null && photos == null && searching) { searching = false; query = "" }

    val backdrop = backdropAmount(adviceMenu != null)
    Box(Modifier.fillMaxSize().blockTouches().pageBackground()) {
        Column(Modifier.fillMaxSize().backdrop(backdrop).screenTop().imePadding()) {
            // Угорі — смуга під кнопку калькулятора, щоб вона не лягала на картки.
            Spacer(Modifier.height(CALC_TOP))
            val s = state
            if (s == null) {
                Box(Modifier.weight(1f))
            } else {
                val list = rememberLazyListState()
                LazyColumn(
                    state = list,
                    modifier = Modifier.weight(1f).fadingEdges(list).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    deliveryItems(s, overview, now, query, comma, onAdvice = { adviceMenu = it }, onLine = { lineOpen = it })
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
            if (searching || query.isNotEmpty()) SearchBar(query, { query = it.filter { c -> c.isLetterOrDigit() }.take(20) }, stringResource(R.string.search_hint), { searching = false; query = "" }, Modifier.screenBottom())
            else ActionBar(onBack = onClose, onSearch = if (s != null) ({ searching = true }) else null, modifier = Modifier.screenBottom())
        }
        val s = state
        if (s != null) {
            lineOpen?.let { l ->
                SkuScreen(
                    state = s, line = l, readOnly = true, defaultOnPallets = l.mode == 2,
                    onConfirm = {},
                    onOpenPhoto = { photoLine = l; photos = s.photos.filter { it.adviceId == l.adviceId } },
                    onClose = { lineOpen = null },
                )
            }
            photos?.let { PhotoViewer(it, onClose = { photos = null; photoLine = null }, line = photoLine) }
            adviceMenu?.let { a ->
                val ps = s.photos.filter { it.adviceId == a.id }
                AdviceMenu(a, ps.size, readOnly = true, onDismiss = { adviceMenu = null }, onPhotos = { adviceMenu = null; photos = ps }, onAddLine = {}, onEdit = {}, onDelete = {})
            }
        }
    }
}
