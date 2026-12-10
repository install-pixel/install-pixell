package com.blacklaunch.tally.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.tally.DeliveryState
import com.blacklaunch.tally.R
import com.blacklaunch.tally.calc.Deliveries
import com.blacklaunch.tally.calc.DeliveryStats
import com.blacklaunch.tally.calc.Display
import com.blacklaunch.tally.calc.Pallets
import com.blacklaunch.tally.calc.pallets
import com.blacklaunch.tally.data.Advice
import com.blacklaunch.tally.data.AdviceLine
import com.blacklaunch.tally.ui.theme.Oled
import java.math.BigDecimal
import java.math.RoundingMode

/** Вага для людей: «1 089,7». */
fun kgText(kg: Double, comma: Boolean): String {
    val scale = if (kg >= 100) 0 else 1
    return Display.number(BigDecimal(kg).setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(), comma)
}

private fun n(v: Long, comma: Boolean) = Display.number(v.toString(), comma)

/**
 * Доставка (контейнер): фото преадвайсу — і кожне SKU вже пораховане. Угорі — головне (палет у доставці), під ним —
 * «цікаве» дрібніше; далі картки преадвайсів з рядками: кружечок — готово, дотик до рядка — деталі й «прийнято»
 * (для міксів). Унизу: «⋯» (галерея, вручну, закрити доставку) і синя «Сфотографувати преадвайс».
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DeliveryPage(
    state: DeliveryState?,
    reading: Int,
    onShoot: () -> Unit,
    onMore: () -> Unit,
    onAdvice: (Advice) -> Unit,
    onLine: (AdviceLine) -> Unit,
    onToggle: (AdviceLine) -> Unit,
) {
    val comma = decimalComma()
    val list = rememberLazyListState()
    Column(Modifier.fillMaxSize()) {
        if (state == null || state.advices.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlyphIcon(Glyph.Pallet, null, tint = Oled.TextSecondary, size = 40.dp)
                    Text(stringResource(R.string.delivery_empty), color = Oled.TextPrimary, fontSize = 18.sp, textAlign = TextAlign.Center)
                    Text(stringResource(R.string.delivery_empty_hint), color = Oled.TextSecondary, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
                    if (reading > 0) Text(stringResource(R.string.reading), color = Oled.TextSecondary, fontSize = 14.sp)
                }
            }
        } else {
            val stats = Deliveries.stats(state.advices, state.lines)
            val byAdvice = state.lines.groupBy { it.adviceId }
            LazyColumn(
                state = list,
                modifier = Modifier.weight(1f).fadingEdges(list).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item(key = "summary") { Summary(stats, comma) }
                item(key = "fun") { Curious(stats, comma) }
                if (reading > 0) item(key = "reading") {
                    Text(stringResource(R.string.reading), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(8.dp))
                }
                state.advices.asReversed().forEach { a ->
                    val lines = byAdvice[a.id].orEmpty()
                    item(key = "a${a.id}") { AdviceHeader(a, lines, state.photos.count { it.adviceId == a.id }, comma) { onAdvice(a) } }
                    items(lines, key = { "l${it.id}" }) { l ->
                        LineRow(l, Deliveries.lineWeight(l, a, lines, state.weights), comma, onTap = { onLine(l) }, onToggle = { onToggle(l) })
                    }
                }
                item(key = "end") { Spacer(Modifier.height(12.dp)) }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundButton(Glyph.More, stringResource(R.string.more), onMore, size = 48.dp)
            Spacer(Modifier.weight(1f))
            SheetButton(stringResource(R.string.shoot_advice), onShoot, tone = Tone.Confirm)
        }
    }
}

/** Головне: палет у доставці — великим; під ним дрібно — з чого складається й вага. */
@Composable
private fun Summary(s: DeliveryStats, comma: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .pencilFrame(20.dp, seed = 71, alpha = 0.7f, frost = Oled.palette.frost)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.delivery_pallets), color = Oled.TextPrimary, fontSize = 20.sp, modifier = Modifier.weight(1f))
            Text(n(s.pallets, comma), color = Oled.TextPrimary, fontSize = 44.sp)
        }
        Text(
            stringResource(R.string.delivery_pallets_split, n(s.fullPallets, comma), n(s.partialPallets, comma)),
            color = Oled.TextSecondary, fontSize = 14.sp,
        )
        s.weightKg?.let { total ->
            Text(
                if (s.advicesDone == s.advices) stringResource(R.string.delivery_weight_all, kgText(total, comma))
                else stringResource(R.string.delivery_weight_done, kgText(s.weightDoneKg, comma), kgText(total, comma)),
                color = Oled.TextSecondary, fontSize = 14.sp,
            )
        }
        Text(
            stringResource(R.string.delivery_progress, s.linesDone, s.lines, s.advicesDone, s.advices),
            color = Oled.TextSecondary, fontSize = 14.sp,
        )
        if (s.unknownLines > 0) Text(pluralStringResource(R.plurals.delivery_unknown, s.unknownLines, s.unknownLines), color = Oled.Danger, fontSize = 13.sp)
    }
}

/** «Ніхто не рахує, але цікаво» — дрібно, окремим блоком, щоб не перебивало головне. */
@Composable
private fun Curious(s: DeliveryStats, comma: Boolean) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(stringResource(R.string.curious_title), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(bottom = 2.dp))
        CuriousLine(stringResource(R.string.curious_boxes), n(s.boxes, comma) + if (s.loose > 0) "  ·  " + stringResource(R.string.res_loose_n, n(s.loose, comma)) else "")
        CuriousLine(stringResource(R.string.curious_units), n(s.units, comma))
        s.avgPalletKg?.let { CuriousLine(stringResource(R.string.curious_avg_pallet), stringResource(R.string.kg_approx, kgText(it, comma))) }
        s.avgPartialFill?.let { CuriousLine(stringResource(R.string.curious_partial_fill), "${(it * 100).toInt().coerceIn(1, 99)} %") }
        s.heaviest?.takeIf { s.advices > 1 }?.let { (num, kg) ->
            CuriousLine(stringResource(R.string.curious_heaviest), (if (num.isEmpty()) "" else "$num · ") + stringResource(R.string.kg_value, kgText(kg, comma)))
        }
    }
}

@Composable
private fun CuriousLine(title: String, value: String) {
    Row {
        Text(title, color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = Oled.TextPrimary.copy(alpha = 0.8f), fontSize = 13.sp)
    }
}

/** Шапка картки преадвайсу: номер, скільки рядків готово, вага, сторінки; дотик — меню преадвайсу. */
@Composable
private fun AdviceHeader(a: Advice, lines: List<AdviceLine>, photos: Int, comma: Boolean, onClick: () -> Unit) {
    val pallets = lines.sumOf { it.pallets()?.totalPallets ?: 0L }
    val done = lines.count { it.done }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp)
            .clip(RoundedCornerShape(14.dp))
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
    }
}

/**
 * Рядок SKU: кружечок «готово» ліворуч (окремий дотик), посередині — SKU, кількість, опис, упаковка й прийняте;
 * праворуч — скільки палет. Дотик до рядка — деталі.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LineRow(l: AdviceLine, kg: Double?, comma: Boolean, onTap: () -> Unit, onToggle: () -> Unit) {
    val haptics = LocalHaptics.current
    val r = l.pallets()
    Row(
        Modifier
            .fillMaxWidth()
            .background(Oled.RowFill)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = { haptics.tap(); onTap() })
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).clickable { if (l.done) haptics.tick() else haptics.confirm(); onToggle() },
            contentAlignment = Alignment.Center,
        ) { CheckCircle(l.done) }
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                listOf(l.sku.ifEmpty { "—" }, stringResource(R.string.pcs_value, n(l.qty, comma))).joinToString("  ·  "),
                color = if (l.done) Oled.TextSecondary else Oled.TextPrimary, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (l.description.isNotEmpty()) Text(l.description, color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val info = buildList {
                if (l.unitsPerBox > 0 && l.boxesPerPallet > 0) add(Pallets.PackConfig(l.boxesPerPallet, l.unitsPerBox).text())
                kg?.let { add(stringResource(R.string.kg_approx, kgText(it, comma))) }
            }
            if (info.isNotEmpty()) Text(info.joinToString(" · "), color = Oled.TextSecondary, fontSize = 13.sp)
            if (l.received > 0) Text(receivedText(l, comma), color = if (l.received > l.qty) Oled.Danger else Oled.TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
            if (l.flagged) Text(stringResource(R.string.line_check), color = Oled.Danger, fontSize = 13.sp)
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

/** «прийнято 90 з 114 · бракує 24» / «… · надлишок 6» / «прийнято все». */
@Composable
fun receivedText(l: AdviceLine, comma: Boolean): String {
    val got = stringResource(R.string.received_of, n(l.received, comma), n(l.qty, comma))
    return when {
        l.qty <= 0 -> stringResource(R.string.received_only, n(l.received, comma))
        l.received == l.qty -> stringResource(R.string.received_all)
        l.received < l.qty -> got + " · " + stringResource(R.string.received_missing, n(l.qty - l.received, comma))
        else -> got + " · " + stringResource(R.string.received_extra, n(l.received - l.qty, comma))
    }
}
