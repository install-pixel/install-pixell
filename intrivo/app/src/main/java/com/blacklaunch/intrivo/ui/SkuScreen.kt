package com.blacklaunch.intrivo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.blacklaunch.intrivo.calc.Docs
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
    /** «Перевірено»: рядок звірили з фото — позначка «могла прочитати не так» зникає. */
    onChecked: () -> Unit = {},
    onTake: (Long) -> Unit = {},
    onSkip: (Boolean) -> Unit = {},
    onUnconfirm: () -> Unit,
    onDelete: () -> Unit,
    onOpenPhoto: () -> Unit,
    onClose: () -> Unit,
    /** «Назад» з виправленнями: SKU, кількість, упаковка — у рядок без приймання (з 0.6). */
    onSaveEdits: (LineDraft, String) -> Unit = { _, _ -> },
    /** Брак / надлишок для бланка: вид, кількість, номер палети. */
    onDiscrepancy: (Int, Long, String) -> Unit = { _, _, _ -> },
    onDeleteDiscrepancy: (com.blacklaunch.intrivo.data.Discrepancy) -> Unit = {},
    onDeleteReceipt: (Long) -> Unit = {},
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
    var discOpen by remember { mutableStateOf(0) }
    var receiptAsk by remember { mutableStateOf<com.blacklaunch.intrivo.data.Receipt?>(null) }
    var discAsk by remember { mutableStateOf<com.blacklaunch.intrivo.data.Discrepancy?>(null) }
    // Варіанти pack-config рядка (основний і запасні, як «1P-99999B-1E»).
    val configs = remember(line.configs) { com.blacklaunch.intrivo.scan.PackAlt.parse(line.configs) }
    // Що кажуть наклейки палет і деліверка про це SKU (з 0.4).
    val adviceNumber = state.advices.firstOrNull { it.id == line.adviceId }?.number.orEmpty()
    val docs = remember(state.docs, line.sku, adviceNumber) { Docs.forSku(adviceNumber, line.sku, state.docs) }
    // Є наклейки — це готові палети: типово «Уже на палетах».
    var onPallets by remember { mutableStateOf(when (line.mode) { 2 -> true; 1 -> false; else -> defaultOnPallets || docs.hasLabels }) }
    val expected = qty.toLongOrNull() ?: 0
    val left = (expected - line.received).coerceAtLeast(0)
    // «Уже на палетах»: що приймаємо зараз — групи «палет × по скільки». Типово — одна палета, на ній стільки, скільки
    // за преадвайсом стає на палету (Eaches per Pallet), але не більше, ніж лишилось.
    val rows = remember {
        val saved = if (line.mode == 2) Terminal.parseGroups(line.groups) else emptyList()
        val perPallet = line.eachesPerPallet.takeIf { it > 0 }?.coerceAtMost(left) ?: left
        // Нічого ще не прийнято, а наклейки є — «Приймаю зараз» з наклейок (палет × скільки на кожній).
        val fromLabels = if (line.received == 0L) docs.groups() else emptyList()
        androidx.compose.runtime.mutableStateListOf(
            *(saved.ifEmpty { fromLabels.ifEmpty { listOf(PalletGroup(1, perPallet.coerceAtLeast(1))) } }).map { it.pallets.toString() to it.qty.toString() }.toTypedArray(),
        )
    }
    val nowGroups = Terminal.groupsOf(rows)
    var editExpected by remember { mutableStateOf(false) }
    // Менше за одну коробку на палеті — радше на вузик (CRTN); поки людина не вибрала сама — так і ставимо.
    val unitsInBox = upb.toLongOrNull() ?: 0
    val small = onPallets && unitsInBox > 1 && (nowGroups?.maxOfOrNull { it.qty } ?: 0) in 1 until unitsInBox
    var cartChosen by remember { mutableStateOf(if (line.mode != 0) line.cart else null) }
    val cart = cartChosen ?: small

    val boxes = if (byRows) rowsTotal(perRow, rowCount) else bpp.toLongOrNull()
    // «Розкласти»: рахуємо палети з того, що ще лишилось прийняти.
    val result = Pallets.calc(PalletInput(left, upb.toLongOrNull() ?: 0, boxes ?: 0))
    val advice = state.advices.firstOrNull { it.id == line.adviceId }
    val photos = state.photos.filter { it.adviceId == line.adviceId }
    // Фото рядка — сторінка преадвайсу або (PA з документів) наклейка / деліверка з «Інших фото».
    val photo = (photos + state.others).firstOrNull { it.id == line.photoId } ?: photos.firstOrNull()
    val draftLine = line.copy(sku = sku, qty = qty.toLongOrNull() ?: 0, unitsPerBox = upb.toLongOrNull() ?: 0, boxesPerPallet = boxes ?: 0)
    val kg = advice?.let { Deliveries.lineWeight(draftLine, it, state.lines.filter { o -> o.adviceId == it.id }, state.weights) }
    val mismatch = line.eachesPerPallet > 0 && boxes != null && (upb.toLongOrNull() ?: 0) * boxes != line.eachesPerPallet
    // Червоне — лише коли так прочитала камера (рядок позначений і людина ще не міняла). Свій вибір (30 коробок замість
    // 40) — спокійний напис «інакше, ніж у преадвайсі».
    val edited = (upb.toLongOrNull() ?: 0) != line.unitsPerBox || (boxes ?: 0) != line.boxesPerPallet
    val readWrong = mismatch && line.flagged && !edited
    val myShort = state.discrepancies.filter { it.lineId == line.id && it.kind == com.blacklaunch.intrivo.data.Discrepancy.SHORT }.sumOf { it.qty }
    val myReceipts = state.receipts.filter { it.lineId == line.id }
    val myDisc = state.discrepancies.filter { it.lineId == line.id }

    fun draft() = LineDraft(
        sku = sku.trim(),
        qty = qty.toLongOrNull() ?: 0,
        unitsPerBox = upb.toLongOrNull() ?: 0,
        boxesPerPallet = boxes ?: 0,
        perRow = if (byRows) perRow.toLongOrNull() ?: 0 else 0,
        rows = if (byRows) rowCount.toLongOrNull() ?: 0 else 0,
        mode = if (onPallets) 2 else 1,
        cart = cart,
        groups = Terminal.formatGroups(
            if (onPallets) nowGroups.orEmpty()
            else Terminal.defaultGroups(left, upb.toLongOrNull() ?: 0, boxes ?: 0),
        ),
    )

    // «Назад»: виправлене (SKU, кількість, упаковка) — у рядок, без приймання.
    fun back() {
        if (!readOnly) onSaveEdits(draft(), line.configs)
        onClose()
    }
    BackHandler { back() }

    // Меню SKU відкрите — екран під ним розмитий, як під усіма вікнами.
    val backdrop = backdropAmount(menu || discOpen != 0 || receiptAsk != null || discAsk != null)
    Column(Modifier.fillMaxSize().blockTouches().pageBackground().backdrop(backdrop).screenTop().imePadding()) {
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
            if (line.flagged && !readOnly) {
                Text(stringResource(R.string.check_hint), color = Oled.Accent, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp))
                ChoiceChip(stringResource(R.string.check_done), selected = false) { haptics.confirm(); onChecked() }
            }
            // Звірка з наклейками й деліверкою (з 0.5): що каже кожне джерело, «скоріш за все», «Не приїхало».
            val check = advice?.let { Docs.check(it, listOf(line.copy(qty = expected)), state.docs).firstOrNull() }
            if (check != null && check.status != com.blacklaunch.intrivo.calc.CheckStatus.OK && check.status != com.blacklaunch.intrivo.calc.CheckStatus.NO_DOCS) {
                Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(checkSources(check, comma), color = Oled.TextPrimary, fontSize = 15.sp)
                    if (!readOnly) CheckNote(check, comma, onTake = { haptics.confirm(); qty = it.toString(); onTake(it) }, onSkip = { haptics.tap(); onSkip(it) }, onPhotos = null)
                }
            }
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
                // Три числа: очікується (з преадвайсу) · прийнято · лишилось. «Очікується» правиться окремо, щоб не
                // переписати преадвайс випадково, коли хочеш вписати, скільки приймаєш.
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigFigure(stringResource(R.string.fig_expected), Display.number(expected.toString(), comma), Modifier.weight(1f))
                    BigFigure(stringResource(R.string.fig_received), Display.number(line.received.toString(), comma), Modifier.weight(1f))
                    BigFigure(stringResource(R.string.fig_left), Display.number((left - myShort).coerceAtLeast(0).toString(), comma), Modifier.weight(1f))
                }
                if (!readOnly) {
                    if (editExpected) SheetTextField(
                        qty, { qty = digits(it) }, "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        suffix = stringResource(R.string.pcs_short),
                    ) else ChoiceChip(stringResource(R.string.fig_expected_edit), selected = false) { haptics.tap(); editExpected = true }
                }
                if (check == null || check.status == com.blacklaunch.intrivo.calc.CheckStatus.OK) DocsLines(docs, expected, comma)
                Text(stringResource(R.string.receiving_now), color = Oled.TextPrimary, fontSize = 17.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
                GroupEditor(rows, readOnly, cart)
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
                PlaceChips(cart, small, unitsInBox, comma, readOnly) { cartChosen = it }
            } else {
                if (configs.size > 1 && !readOnly) {
                    Text(stringResource(R.string.config_variants), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                    EqualRow {
                        configs.forEach { c ->
                            ChoiceChip("1P-${c.boxes}B-${c.units}E", selected = upb == c.units.toString() && !byRows && bpp == c.boxes.toString()) {
                                haptics.tap(); upb = c.units.toString(); bpp = c.boxes.toString(); byRows = false
                            }
                        }
                    }
                }
                PalletFields(
                    qty = qty, onQty = { if (!readOnly) qty = digits(it) },
                    unitsPerBox = upb, onUnitsPerBox = { if (!readOnly) upb = digits(it) },
                    byRows = byRows, onByRows = { if (!readOnly) byRows = it },
                    boxesPerPallet = bpp, onBoxesPerPallet = { if (!readOnly) bpp = digits(it) },
                    perRow = perRow, onPerRow = { if (!readOnly) perRow = digits(it) },
                    rows = rowCount, onRows = { if (!readOnly) rowCount = digits(it) },
                    comma = comma,
                    error = readWrong,
                )
                if (readWrong) FieldHint(stringResource(R.string.line_mismatch, Display.number(line.eachesPerPallet.toString(), comma)))
                else if (mismatch) FieldHint(stringResource(R.string.line_own_config, Display.number(line.eachesPerPallet.toString(), comma)))
                if (upb.toLongOrNull() == Pallets.PLACEHOLDER || boxes == Pallets.PLACEHOLDER) FieldHint(stringResource(R.string.config_placeholder))
                ResultBlock(result, comma)
                CuriousBlock(result, if (byRows) perRow.toLongOrNull() else null, comma)
                if (line.received > 0 || myDisc.isNotEmpty()) FiguresPanel(line, state.receipts, state.discrepancies, now = null, cart = cart)
                PlaceChips(cart, false, 0, comma, readOnly) { cartChosen = it }
            }
            // Прийоми й брак / надлишок цього SKU — кожен можна скасувати (помилився — переприйняти).
            if (myReceipts.isNotEmpty() || myDisc.isNotEmpty()) {
                Text(stringResource(R.string.receipts_title), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
                val time = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                myReceipts.forEach { r ->
                    val parts = com.blacklaunch.intrivo.calc.Breakdown.ofReceipts(listOf(r), line.unitsPerBox)
                    val where = if (r.cart) "CRTN" + if (r.vsh.isNotEmpty()) " ${Terminal.vsh(r.vsh)}" else "" else "ONEWAY"
                    ItemRow(time.format(java.util.Date(r.at)) + " · " + breakText(parts, r.cart) + " · " + where, readOnly) { receiptAsk = r }
                }
                myDisc.forEach { d ->
                    val what = stringResource(if (d.kind == com.blacklaunch.intrivo.data.Discrepancy.SHORT) R.string.fig_short else R.string.fig_over)
                    ItemRow("$what · ${Display.number(d.qty.toString(), comma)} ${stringResource(R.string.bd_unit)} · ${d.tag}", readOnly, accent = true) { discAsk = d }
                }
            }
            kg?.let { Text(stringResource(R.string.line_weight, kgText(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 10.dp)) }
            if (Helper.on && !readOnly) HelperTip(stringResource(if (line.done) R.string.tip_sku_done else R.string.tip_sku), Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
        }
        if (readOnly) BackBar(onClose, Modifier.screenBottom())
        else ActionBar(
            action = stringResource(R.string.next),
            onAction = { focus.clearFocus(); haptics.confirm(); onConfirm(draft()) },
            onBack = { focus.clearFocus(); back() },
            modifier = Modifier.screenBottom(),
            enabled = if (onPallets) nowGroups != null else result != null,
            onMore = { haptics.longPress(); menu = true },
        )
    }
    if (menu) SheetDialog(onDismissRequest = { menu = false }, title = stringResource(R.string.line_title_sku, line.sku.ifEmpty { "—" }), menu = true) {
        val leftNow = (expected - line.received - myShort).coerceAtLeast(0)
        if (leftNow > 0) MenuRow(Glyph.Edit, stringResource(R.string.short_menu, Display.number(leftNow.toString(), comma)), { menu = false; discOpen = com.blacklaunch.intrivo.data.Discrepancy.SHORT })
        MenuRow(Glyph.Plus, stringResource(R.string.over_menu), { menu = false; discOpen = com.blacklaunch.intrivo.data.Discrepancy.OVER })
        if (line.done || line.received > 0 || myDisc.isNotEmpty()) MenuRow(Glyph.Undo, stringResource(R.string.line_unconfirm), { menu = false; onUnconfirm() })
        MenuRow(Glyph.Delete, stringResource(R.string.line_delete), { menu = false; onDelete() }, tone = Tone.Danger)
    }
    if (discOpen != 0) DiscrepancyDialog(
        kind = discOpen, line = line,
        suggested = if (discOpen == com.blacklaunch.intrivo.data.Discrepancy.SHORT) (expected - line.received - myShort).coerceAtLeast(0) else 0,
        onDismiss = { discOpen = 0 },
    ) { q, tag -> val k = discOpen; discOpen = 0; haptics.confirm(); onDiscrepancy(k, q, tag) }
    receiptAsk?.let { r ->
        ConfirmDialog(
            title = stringResource(R.string.receipt_delete_title),
            text = stringResource(R.string.receipt_delete_text, Display.number(r.qty.toString(), comma)),
            action = stringResource(R.string.delete),
            tone = Tone.Danger,
            onDismiss = { receiptAsk = null },
            onConfirm = { receiptAsk = null; haptics.delete(); onDeleteReceipt(r.id) },
        )
    }
    discAsk?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.disc_delete_title),
            text = stringResource(R.string.disc_delete_text, d.sku, Display.number(d.qty.toString(), comma)),
            action = stringResource(R.string.delete),
            tone = Tone.Danger,
            onDismiss = { discAsk = null },
            onConfirm = { discAsk = null; haptics.delete(); onDeleteDiscrepancy(d) },
        )
    }
}

/** Рядок списку прийомів: текст і «×» (скасувати). */
@Composable
private fun ItemRow(text: String, readOnly: Boolean, accent: Boolean = false, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = if (accent) Oled.Accent else Oled.TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (!readOnly) RoundButton(Glyph.Close, stringResource(R.string.delete), onDelete, size = 36.dp)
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

/** Число з підписом: «Очікується / 10». */
@Composable
private fun BigFigure(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = Oled.TextPrimary, fontSize = 26.sp, maxLines = 1)
    }
}

/** Куди: палета (ONEWAY) чи вузик (CRTN). Менше за коробку — порада «радше на вузик». */
@Composable
private fun PlaceChips(cart: Boolean, small: Boolean, unitsInBox: Long, comma: Boolean, readOnly: Boolean, onPick: (Boolean) -> Unit) {
    val haptics = LocalHaptics.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.place_title), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        EqualRow {
            ChoiceChip(stringResource(R.string.place_pallet), selected = !cart) { if (!readOnly) { haptics.tap(); onPick(false) } }
            ChoiceChip(stringResource(R.string.place_cart), selected = cart) { if (!readOnly) { haptics.tap(); onPick(true) } }
        }
        if (small) FieldHint(stringResource(R.string.place_small_hint, Display.number(unitsInBox.toString(), comma)))
    }
}

/** «На наклейках: 10 шт · палети 2, 3 — сходиться з очікуваним» і «У деліверці: 46 шт». */
@Composable
private fun DocsLines(docs: com.blacklaunch.intrivo.calc.SkuDocs, expected: Long, comma: Boolean) {
    val n = { v: Long -> Display.number(v.toString(), comma) }
    if (docs.hasLabels) {
        val total = docs.labelTotal
        val base = stringResource(R.string.sku_on_labels, n(total), docs.onLabels.joinToString(", ") { it.first.toString() })
        val tail = when {
            expected <= 0 -> ""
            total == expected -> " " + stringResource(R.string.sku_labels_match)
            total < expected -> " " + stringResource(R.string.sku_labels_less, n(expected - total))
            else -> " " + stringResource(R.string.sku_labels_more, n(total - expected))
        }
        val unread = docs.onLabels.any { it.second <= 0 }
        Text(
            base + tail + if (unread) " " + stringResource(R.string.sku_labels_unread) else "",
            color = if (total == expected && !unread) Oled.TextSecondary else Oled.Accent, fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
    docs.inNote?.let { note ->
        Text(
            stringResource(R.string.sku_in_note, n(note)),
            color = if (note == expected) Oled.TextSecondary else Oled.Accent, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}
