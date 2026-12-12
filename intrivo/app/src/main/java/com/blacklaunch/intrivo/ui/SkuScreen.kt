package com.blacklaunch.intrivo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.DeliveryState
import com.blacklaunch.intrivo.LineDraft
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Deliveries
import com.blacklaunch.intrivo.calc.Display
import com.blacklaunch.intrivo.calc.PalletInput
import com.blacklaunch.intrivo.calc.Pallets
import com.blacklaunch.intrivo.codes.PalletGroup
import com.blacklaunch.intrivo.codes.Terminal
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground

private fun digits(v: String, max: Int = 8) = v.filter { it.isDigit() }.trimStart('0').take(max)

/**
 * Екран одного SKU — усе в одному місці: угорі шматок фото преадвайсу з цим рядком (дотик — фото на весь екран),
 * нижче — ті самі поля, що в «Палетах» (камера вже вписала, будь-що можна виправити), і результат лише цього SKU.
 * «Далі» зберігає числа й відкриває коди для термінала ([onConfirm]). [readOnly] — з історії: лише подивитись.
 */
@Composable
fun SkuScreen(
    state: DeliveryState,
    line: AdviceLine,
    readOnly: Boolean,
    /** Як прийняли останнє SKU в доставці — так і це, поки не вибрали інакше. */
    defaultOnPallets: Boolean,
    onConfirm: (LineDraft) -> Unit,
    onUnconfirm: () -> Unit,
    onDelete: () -> Unit,
    onOpenPhoto: () -> Unit,
    onClose: () -> Unit,
) {
    val comma = decimalComma()
    val focus = LocalFocusManager.current
    val haptics = LocalHaptics.current
    var sku by remember { mutableStateOf(line.sku) }
    var qty by remember { mutableStateOf(line.qty.takeIf { it > 0 }?.toString().orEmpty()) }
    var upb by remember { mutableStateOf(line.unitsPerBox.takeIf { it > 0 }?.toString().orEmpty()) }
    var byRows by remember { mutableStateOf(line.perRow > 0 && line.rows > 0) }
    var bpp by remember { mutableStateOf(line.boxesPerPallet.takeIf { it > 0 }?.toString().orEmpty()) }
    var perRow by remember { mutableStateOf(line.perRow.takeIf { it > 0 }?.toString().orEmpty()) }
    var rowCount by remember { mutableStateOf(line.rows.takeIf { it > 0 }?.toString().orEmpty()) }
    var menu by remember { mutableStateOf(false) }
    var onPallets by remember { mutableStateOf(when (line.mode) { 2 -> true; 1 -> false; else -> defaultOnPallets }) }
    BackHandler { onClose() }
    val expected = qty.toLongOrNull() ?: 0
    val left = (expected - line.received).coerceAtLeast(0)
    // «Уже на палетах»: що приймаємо зараз — групи «палет × по скільки». Типово — усе, що лишилось, однією палетою.
    val rows = remember {
        val saved = if (line.mode == 2) Terminal.parseGroups(line.groups) else emptyList()
        androidx.compose.runtime.mutableStateListOf(
            *(saved.ifEmpty { listOf(PalletGroup(1, left.coerceAtLeast(1))) }).map { it.pallets.toString() to it.qty.toString() }.toTypedArray(),
        )
    }
    val nowGroups = Terminal.groupsOf(rows)

    val boxes = if (byRows) rowsTotal(perRow, rowCount) else bpp.toLongOrNull()
    // «Розкласти»: рахуємо палети з того, що ще лишилось прийняти.
    val result = Pallets.calc(PalletInput(left, upb.toLongOrNull() ?: 0, boxes ?: 0))
    val advice = state.advices.firstOrNull { it.id == line.adviceId }
    val photos = state.photos.filter { it.adviceId == line.adviceId }
    val photo = photos.firstOrNull { it.id == line.photoId } ?: photos.firstOrNull()
    val draftLine = line.copy(sku = sku, qty = qty.toLongOrNull() ?: 0, unitsPerBox = upb.toLongOrNull() ?: 0, boxesPerPallet = boxes ?: 0)
    val kg = advice?.let { Deliveries.lineWeight(draftLine, it, state.lines.filter { o -> o.adviceId == it.id }, state.weights) }
    val mismatch = line.eachesPerPallet > 0 && boxes != null && (upb.toLongOrNull() ?: 0) * boxes != line.eachesPerPallet

    fun draft() = LineDraft(
        sku = sku.trim(),
        qty = qty.toLongOrNull() ?: 0,
        unitsPerBox = upb.toLongOrNull() ?: 0,
        boxesPerPallet = boxes ?: 0,
        perRow = if (byRows) perRow.toLongOrNull() ?: 0 else 0,
        rows = if (byRows) rowCount.toLongOrNull() ?: 0 else 0,
        mode = if (onPallets) 2 else 1,
        groups = Terminal.formatGroups(
            if (onPallets) nowGroups.orEmpty()
            else Terminal.defaultGroups(left, upb.toLongOrNull() ?: 0, boxes ?: 0),
        ),
    )

    Column(Modifier.fillMaxSize().pageBackground().screenTop().imePadding()) {
        // Заголовок: SKU, PA, опис.
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                if (line.sku.isEmpty()) stringResource(R.string.line_title) else stringResource(R.string.line_title_sku, line.sku),
                color = Oled.TextPrimary, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val sub = buildList {
                advice?.let { add(if (it.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, it.number)) }
                if (line.lineNo > 0) add(stringResource(R.string.line_no, line.lineNo))
                if (line.done) add(stringResource(R.string.line_confirmed))
            }
            Text(sub.joinToString(" · "), color = if (line.done) SelectedInk else Oled.TextSecondary, fontSize = 14.sp)
            if (line.description.isNotEmpty()) Text(line.description, color = Oled.TextSecondary, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Column(
            Modifier.weight(1f).padding(horizontal = 16.dp).bouncyScroll(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PhotoBand(photo, line.mark(), height = 150.dp, onOpen = onOpenPhoto)
            if (photo != null && photo.path.isNotEmpty()) FieldHint(stringResource(R.string.photo_tap_hint))
            Column {
                Text(stringResource(R.string.field_sku), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
                SheetTextField(
                    sku, { if (!readOnly) sku = it.filter { c -> !c.isWhitespace() }.take(20) }, "—",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                )
            }
            if (!readOnly) EqualRow {
                ChoiceChip(stringResource(R.string.mode_layout), selected = !onPallets) { haptics.tap(); onPallets = false }
                ChoiceChip(stringResource(R.string.mode_on_pallets), selected = onPallets) { haptics.tap(); onPallets = true }
            }
            if (onPallets) {
                Column {
                    Text(stringResource(R.string.field_expected), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
                    SheetTextField(
                        qty, { if (!readOnly) qty = digits(it) }, "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        suffix = stringResource(R.string.pcs_short),
                    )
                }
                if (line.received > 0) ReceivedLine(line.received, expected, comma)
                Text(stringResource(R.string.receiving_now), color = Oled.TextPrimary, fontSize = 17.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
                GroupEditor(rows, readOnly)
                val now = nowGroups?.sumOf { it.total } ?: 0
                val after = expected - line.received - now
                Text(
                    when {
                        nowGroups == null -> stringResource(R.string.receiving_fill)
                        after > 0 -> stringResource(R.string.receiving_left, Display.number(now.toString(), comma), Display.number(after.toString(), comma))
                        after == 0L -> stringResource(R.string.receiving_all, Display.number(now.toString(), comma))
                        else -> stringResource(R.string.receiving_over, Display.number(now.toString(), comma), Display.number((-after).toString(), comma))
                    },
                    color = if (after < 0 || nowGroups == null) Oled.Accent else Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp),
                )
            } else {
                PalletFields(
                    qty = qty, onQty = { if (!readOnly) qty = digits(it) },
                    unitsPerBox = upb, onUnitsPerBox = { if (!readOnly) upb = digits(it) },
                    byRows = byRows, onByRows = { if (!readOnly) byRows = it },
                    boxesPerPallet = bpp, onBoxesPerPallet = { if (!readOnly) bpp = digits(it) },
                    perRow = perRow, onPerRow = { if (!readOnly) perRow = digits(it) },
                    rows = rowCount, onRows = { if (!readOnly) rowCount = digits(it) },
                    comma = comma,
                    error = mismatch,
                )
                if (mismatch) FieldHint(stringResource(R.string.line_mismatch, Display.number(line.eachesPerPallet.toString(), comma)))
                if (upb.toLongOrNull() == Pallets.PLACEHOLDER || boxes == Pallets.PLACEHOLDER) FieldHint(stringResource(R.string.config_placeholder))
                ResultBlock(result, comma)
                CuriousBlock(result, if (byRows) perRow.toLongOrNull() else null, comma)
                if (line.received > 0) ReceivedLine(line.received, expected, comma)
            }
            kg?.let { Text(stringResource(R.string.line_weight, kgText(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 10.dp)) }
            Spacer(Modifier.height(8.dp))
        }
        if (readOnly) BackBar(onClose, Modifier.screenBottom())
        else ActionBar(
            action = stringResource(R.string.next),
            onAction = { focus.clearFocus(); haptics.confirm(); onConfirm(draft()) },
            onBack = onClose,
            modifier = Modifier.screenBottom(),
            enabled = if (onPallets) nowGroups != null else result != null,
            onMore = { haptics.longPress(); menu = true },
        )
    }
    if (menu) SheetDialog(onDismissRequest = { menu = false }, title = stringResource(R.string.line_title_sku, line.sku.ifEmpty { "—" }), menu = true) {
        if (line.done) MenuRow(Glyph.Undo, stringResource(R.string.line_unconfirm), { menu = false; onUnconfirm() })
        MenuRow(Glyph.Delete, stringResource(R.string.line_delete), { menu = false; onDelete() }, tone = Tone.Danger)
    }
}

/** «Прийнято раніше: 10 з 20 · лишилось 10». */
@Composable
private fun ReceivedLine(received: Long, expected: Long, comma: Boolean) {
    Text(
        stringResource(R.string.received_before, Display.number(received.toString(), comma), Display.number(expected.toString(), comma), Display.number((expected - received).coerceAtLeast(0).toString(), comma)),
        color = Oled.Accent, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp),
    )
}
