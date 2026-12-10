package com.blacklaunch.tally.ui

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
import com.blacklaunch.tally.DeliveryState
import com.blacklaunch.tally.LineDraft
import com.blacklaunch.tally.R
import com.blacklaunch.tally.calc.Deliveries
import com.blacklaunch.tally.calc.Display
import com.blacklaunch.tally.calc.PalletInput
import com.blacklaunch.tally.calc.Pallets
import com.blacklaunch.tally.data.AdviceLine
import com.blacklaunch.tally.ui.theme.Oled
import com.blacklaunch.tally.ui.theme.pageBackground

private fun digits(v: String, max: Int = 8) = v.filter { it.isDigit() }.trimStart('0').take(max)

/**
 * Екран одного SKU — усе в одному місці: угорі шматок фото преадвайсу з цим рядком (дотик — фото на весь екран),
 * нижче — ті самі поля, що в «Палетах» (камера вже вписала, будь-що можна виправити), і результат лише цього SKU.
 * «Підтвердити» фіксує розрахунок — у списку з'являється галочка. [readOnly] — з історії: лише подивитись.
 */
@Composable
fun SkuScreen(
    state: DeliveryState,
    line: AdviceLine,
    readOnly: Boolean,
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
    var rows by remember { mutableStateOf(line.rows.takeIf { it > 0 }?.toString().orEmpty()) }
    var menu by remember { mutableStateOf(false) }
    BackHandler { onClose() }

    val boxes = if (byRows) rowsTotal(perRow, rows) else bpp.toLongOrNull()
    val result = Pallets.calc(PalletInput(qty.toLongOrNull() ?: 0, upb.toLongOrNull() ?: 0, boxes ?: 0))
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
        rows = if (byRows) rows.toLongOrNull() ?: 0 else 0,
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
            PalletFields(
                qty = qty, onQty = { if (!readOnly) qty = digits(it) },
                unitsPerBox = upb, onUnitsPerBox = { if (!readOnly) upb = digits(it) },
                byRows = byRows, onByRows = { if (!readOnly) byRows = it },
                boxesPerPallet = bpp, onBoxesPerPallet = { if (!readOnly) bpp = digits(it) },
                perRow = perRow, onPerRow = { if (!readOnly) perRow = digits(it) },
                rows = rows, onRows = { if (!readOnly) rows = digits(it) },
                comma = comma,
                error = mismatch,
            )
            if (mismatch) FieldHint(stringResource(R.string.line_mismatch, Display.number(line.eachesPerPallet.toString(), comma)))
            if (upb.toLongOrNull() == Pallets.PLACEHOLDER || boxes == Pallets.PLACEHOLDER) FieldHint(stringResource(R.string.config_placeholder))
            ResultBlock(result, comma)
            CuriousBlock(result, if (byRows) perRow.toLongOrNull() else null, comma)
            kg?.let { Text(stringResource(R.string.line_weight, kgText(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 10.dp)) }
            Spacer(Modifier.height(8.dp))
        }
        if (!readOnly) {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                SheetButton(
                    stringResource(if (line.done) R.string.line_save else R.string.line_confirm),
                    { focus.clearFocus(); haptics.confirm(); onConfirm(draft()) },
                    tone = Tone.Confirm,
                    enabled = result != null,
                )
            }
        }
        BackBar(onClose, Modifier.screenBottom(), onMore = if (readOnly) null else ({ haptics.longPress(); menu = true }))
    }
    if (menu) SheetDialog(onDismissRequest = { menu = false }, title = stringResource(R.string.line_title_sku, line.sku.ifEmpty { "—" }), menu = true) {
        if (line.done) MenuRow(Glyph.Undo, stringResource(R.string.line_unconfirm), { menu = false; onUnconfirm() })
        MenuRow(Glyph.Delete, stringResource(R.string.line_delete), { menu = false; onDelete() }, tone = Tone.Danger)
    }
}
