package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.BreakLabels
import com.blacklaunch.intrivo.calc.BreakPart
import com.blacklaunch.intrivo.calc.Breakdown
import com.blacklaunch.intrivo.codes.Terminal
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.Discrepancy
import com.blacklaunch.intrivo.data.Receipt
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground

/*
 * Спільне для приймання (з 0.6): «палет · коробок · одиниць», вибір вузика, брак і надлишок.
 */

/**
 * Екран поверх іншого: дотик у порожнє місце не провалюється на екран під ним (раніше над QR відкривались пошук чи
 * камера доставки). Досить бути ціллю дотику — діти отримують усе, як і раніше.
 */
fun Modifier.blockTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

@Composable
fun breakLabels(): BreakLabels = BreakLabels(
    pallet = stringResource(R.string.bd_pallet),
    tag = stringResource(R.string.bd_tag),
    box = stringResource(R.string.bd_box),
    unit = stringResource(R.string.bd_unit),
)

/** Текст частин із числами, як заведено в мові телефону. */
@Composable
fun breakText(parts: List<BreakPart>, cart: Boolean = false): String {
    val l = breakLabels()
    val comma = decimalComma()
    return Breakdown.text(parts, l, cart) { n(it, comma) }
}

/** Як прийнято рядок: усі прийоми разом («2 пал. × 6 кор. (60 од.) + …») і куди (REC / WSH). */
@Composable
fun receivedText(line: AdviceLine, receipts: List<Receipt>): String? {
    val mine = receipts.filter { it.lineId == line.id }
    if (mine.isEmpty()) return null
    val pallets = mine.filter { !it.cart }
    val carts = mine.filter { it.cart }
    val out = mutableListOf<String>()
    if (pallets.isNotEmpty()) out += breakText(Breakdown.ofReceipts(pallets, line.boxUnits())) + " · ONEWAY"
    if (carts.isNotEmpty()) {
        val where = carts.map { Terminal.vsh(it.vsh) }.filter { it.isNotEmpty() }.distinct().joinToString(", ")
        out += breakText(Breakdown.ofReceipts(carts, line.boxUnits()), cart = true) + " · CRTN" + if (where.isNotEmpty()) " $where" else ""
    }
    return out.joinToString("\n")
}

/**
 * Панель «Очікується · Прийнято · Лишилось» з палетами й коробками — внизу екрана кодів і на екрані SKU, щоб не
 * рахувати в голові.
 */
@Composable
fun FiguresPanel(line: AdviceLine, receipts: List<Receipt>, discrepancies: List<Discrepancy>, now: List<BreakPart>?, cart: Boolean, modifier: Modifier = Modifier) {
    val comma = decimalComma()
    val l = breakLabels()
    val short = discrepancies.filter { it.lineId == line.id && it.kind == Discrepancy.SHORT }.sumOf { it.qty }
    val over = discrepancies.filter { it.lineId == line.id && it.kind == Discrepancy.OVER }.sumOf { it.qty }
    val colleague = discrepancies.filter { it.lineId == line.id && it.kind == Discrepancy.COLLEAGUE }.sumOf { it.qty }
    val left = (line.qty - line.received - short - colleague).coerceAtLeast(0)
    Column(
        modifier
            .fillMaxWidth()
            .background(Oled.Black.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        @Composable
        fun row(title: String, units: Long, detail: String?, accent: Boolean = false) {
            Row(verticalAlignment = Alignment.Top) {
                Text(title, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(0.34f))
                Column(Modifier.weight(0.66f)) {
                    Text("${n(units, comma)} ${l.unit}", color = if (accent) Oled.Accent else Oled.TextPrimary, fontSize = 16.sp)
                    if (!detail.isNullOrEmpty()) Text(detail, color = Oled.TextSecondary, fontSize = 13.sp)
                }
            }
        }
        val upb = line.boxUnits()
        val bpp = line.boxesPerPallet
        val plan = upb > 0 && bpp > 0 && upb < com.blacklaunch.intrivo.scan.PackAlt.PLACEHOLDER_MIN && bpp < com.blacklaunch.intrivo.scan.PackAlt.PLACEHOLDER_MIN
        row(stringResource(R.string.fig_expected), line.qty, if (plan && line.qty > 0) breakText(Breakdown.ofQty(line.qty, upb, bpp)) else null)
        row(stringResource(R.string.fig_received), line.received, receivedText(line, receipts))
        if (colleague > 0) row(stringResource(R.string.fig_colleague), colleague, null)
        val nowUnits = now?.let { Breakdown.units(it) } ?: 0
        if (nowUnits > 0) row(stringResource(R.string.fig_now), nowUnits, breakText(now!!, cart))
        // Зі «Зараз» — що лишиться після цього прийому; без — що лишилось.
        val after = (left - nowUnits).coerceAtLeast(0)
        row(
            stringResource(if (nowUnits > 0) R.string.fig_left_after else R.string.fig_left), after,
            if (plan && after > 0) breakText(Breakdown.ofQty(after, upb, bpp)) else null, accent = after > 0 && (line.received > 0 || nowUnits > 0),
        )
        if (short > 0) row(stringResource(R.string.fig_short), short, "ND", accent = true)
        if (over > 0) row(stringResource(R.string.fig_over), over, discrepancies.filter { it.lineId == line.id && it.kind == Discrepancy.OVER }.joinToString(", ") { it.tag }, accent = true)
    }
}

/** Розпізнаний текст / штрихкод → номер вузика: «WSH012», «*WSH012» або лише цифри. */
fun vshFrom(text: String): String {
    val t = text.uppercase()
    Regex("""[*+]?[VW]SH\s*\d{1,3}""").find(t)?.value?.let { return it.replace(" ", "").replace("VSH", "WSH") }
    val digits = t.filter(Char::isDigit)
    return if (digits.isEmpty()) "" else Terminal.vsh(digits)
}

/**
 * Вузик для CRTN: поточний, останні (дотик — вибрати), вписати цифри, сканувати штрихкод чи взяти з фото. Вибраний
 * лишається в доставці, поки не заміниш (коли повний).
 */
@Composable
fun VshDialog(
    current: String,
    recent: List<String>,
    onPick: (String) -> Unit,
    onScan: (barcode: Boolean) -> Unit,
    onForget: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = LocalHaptics.current
    var typed by remember { mutableStateOf("") }
    var forget by remember { mutableStateOf(false) }
    val value = Terminal.vsh(typed)
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.vsh_title),
        buttons = {
            SheetButton(stringResource(R.string.cancel), onDismiss)
            SheetButton(stringResource(R.string.done), { onPick(value) }, tone = Tone.Confirm, enabled = value.isNotEmpty())
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (current.isNotEmpty()) Text(stringResource(R.string.vsh_current, current), color = Oled.TextPrimary, fontSize = 17.sp)
            SheetTextField(
                typed, { typed = it.filter { c -> c.isLetterOrDigit() || c == '*' || c == '+' }.take(10) }, stringResource(R.string.vsh_hint),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            )
            if (value.isNotEmpty() && value != typed.uppercase()) FieldHint(value)
            EqualRow {
                ChoiceChip(stringResource(R.string.vsh_scan), selected = false) { haptics.tap(); onScan(true) }
                ChoiceChip(stringResource(R.string.vsh_photo), selected = false) { haptics.tap(); onScan(false) }
            }
            if (recent.isNotEmpty()) {
                Text(stringResource(if (forget) R.string.vsh_forget_hint else R.string.vsh_recent), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                recent.chunked(3).forEach { chunk ->
                    EqualRow {
                        chunk.forEach { v ->
                            ChoiceChip(v, selected = v == current) {
                                haptics.tap()
                                if (forget) onForget(v) else onPick(v)
                            }
                        }
                        repeat(3 - chunk.size) { androidx.compose.foundation.layout.Spacer(Modifier) }
                    }
                }
                ChoiceChip(stringResource(if (forget) R.string.vsh_forget_done else R.string.vsh_forget), selected = forget) { haptics.tap(); forget = !forget }
            }
        }
    }
}

/**
 * Брак чи надлишок одного SKU: кількість (для браку — типово стільки, скільки лишилось), для надлишку — номер
 * палети, як на бланку (вписуєш сам). У систему термінала не йде — лише в бланк і історію.
 */
@Composable
fun DiscrepancyDialog(kind: Int, line: AdviceLine, suggested: Long, onDismiss: () -> Unit, onSave: (qty: Long, tag: String) -> Unit) {
    var qty by remember { mutableStateOf(if (suggested > 0) suggested.toString() else "") }
    var tag by remember { mutableStateOf("") }
    val q = qty.toLongOrNull() ?: 0
    // Номер палети вписуємо лише для надлишку; брак — ND, колега — без номера.
    val short = kind != Discrepancy.OVER
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(
            when (kind) { Discrepancy.SHORT -> R.string.short_title; Discrepancy.COLLEAGUE -> R.string.colleague_title; else -> R.string.over_title },
            line.sku.ifEmpty { "—" },
        ),
        buttons = {
            SheetButton(stringResource(R.string.cancel), onDismiss)
            SheetButton(stringResource(R.string.disc_save), { onSave(q, tag) }, tone = Tone.Confirm, enabled = q > 0 && (short || tag.isNotBlank()))
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(when (kind) { Discrepancy.SHORT -> R.string.short_text; Discrepancy.COLLEAGUE -> R.string.colleague_text; else -> R.string.over_text }), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp))
            Text(stringResource(R.string.disc_qty), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
            SheetTextField(
                // Брак — не більше, ніж бракує (0.9.3); надлишок — скільки є.
                qty, { v -> qty = v.filter(Char::isDigit).trimStart('0').take(6).let { d -> if (short && suggested > 0 && (d.toLongOrNull() ?: 0) > suggested) suggested.toString() else d } }, "0",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = if (short) ImeAction.Done else ImeAction.Next),
                suffix = stringResource(R.string.pcs_short),
            )
            if (!short) {
                Text(stringResource(R.string.over_tag), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                SheetTextField(
                    tag, { tag = it.filter { c -> c.isLetterOrDigit() || c == '-' }.take(20) }, "048",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                )
            }
        }
    }
}

/**
 * «Protokół niezgodności» — підказка, щоб переписати в паперовий бланк: на кожен PA окремо брак і окремо надлишок,
 * рядки в порядку стовпчиків бланка (Pre-advice · SKU · Ilość · Numer palety / TAG), дата, номер деліверки.
 * Підпис і галочки — на папері.
 */
@Composable
fun ProtocolScreen(state: com.blacklaunch.intrivo.DeliveryState, onDelete: (Discrepancy) -> Unit, onClose: () -> Unit) {
    val haptics = LocalHaptics.current
    var ask by remember { mutableStateOf<Discrepancy?>(null) }
    val comma = decimalComma()
    androidx.activity.compose.BackHandler { onClose() }
    val backdrop = backdropAmount(ask != null)
    Column(Modifier.fillMaxSize().blockTouches().pageBackground().backdrop(backdrop).screenTop()) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = CALC_GAP, top = 8.dp, bottom = 8.dp)) {
            Text(stringResource(R.string.protocol_title), color = Oled.TextPrimary, fontSize = 22.sp)
            Text(state.delivery.title(), color = Oled.TextSecondary, fontSize = 14.sp)
        }
        Column(
            Modifier.weight(1f).padding(horizontal = 16.dp).bouncyScroll(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val all = state.discrepancies.filter { Discrepancy.onProtocol(it.kind) }
            if (all.isEmpty()) FieldHint(stringResource(R.string.protocol_empty))
            val byPa = all.groupBy { it.pa }
            for ((pa, items) in byPa) {
                for (kind in listOf(Discrepancy.SHORT, Discrepancy.OVER)) {
                    val rows = items.filter { it.kind == kind }
                    if (rows.isEmpty()) continue
                    // Як паперовий бланк (з 0.8): ті самі поля в тому самому порядку — переписувати клітинка в клітинку.
                    PaperSheet(kind, pa, rows, comma) { haptics.tap(); ask = it }
                }
            }
            FieldHint(stringResource(R.string.protocol_hint))
            androidx.compose.foundation.layout.Spacer(Modifier.padding(4.dp))
        }
        ActionBar(onBack = onClose, modifier = Modifier.screenBottom())
    }
    ask?.let { d ->
        ConfirmDialog(
            title = stringResource(R.string.disc_delete_title),
            text = stringResource(R.string.disc_delete_text, d.sku, n(d.qty, comma)),
            action = stringResource(R.string.delete),
            tone = Tone.Danger,
            onDismiss = { ask = null },
            onConfirm = { ask = null; onDelete(d) },
        )
    }
}

private val COLS = floatArrayOf(1.25f, 1.25f, 0.7f, 0.8f)

/** Один бланк «Protokół niezgodności» — білий аркуш, як паперовий: дата, галочки, таблиця, уваги. */
@Composable
private fun PaperSheet(kind: Int, pa: String, rows: List<Discrepancy>, comma: Boolean, onDelete: (Discrepancy) -> Unit) {
    val ink = androidx.compose.ui.graphics.Color(0xFF111111)
    val faint = androidx.compose.ui.graphics.Color(0xFF777777)
    val line = androidx.compose.ui.graphics.Color(0xFFBBBBBB)
    val date = java.text.SimpleDateFormat("dd.MM.yy", java.util.Locale.getDefault()).format(java.util.Date(rows.first().at))
    @Composable
    fun box(on: Boolean, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (on) "☒" else "☐", color = ink, fontSize = 17.sp)
        Text(" $text", color = if (on) ink else faint, fontSize = 14.sp, fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else null)
    }
    Column(
        Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color.White, RoundedCornerShape(10.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Protokół niezgodności", color = ink, fontSize = 18.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("z dnia ", color = faint, fontSize = 14.sp)
            Text(date, color = ink, fontSize = 18.sp)
        }
        box(true, "DOSTAWA")
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            box(kind == Discrepancy.SHORT, "brak towaru")
            box(kind == Discrepancy.OVER, "nadwyżka towaru")
        }
        // Таблиця з лініями, як на папері.
        val heads = listOf("NUMER PRE-ADVICE", "NUMER SKU", "ILOŚĆ", "NUMER PALETY / TAG")
        Column(Modifier.fillMaxWidth().padding(top = 6.dp).border(1.dp, line)) {
            Row(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color(0xFFF1F1F1))) {
                heads.forEachIndexed { i, h -> Text(h, color = ink, fontSize = 10.sp, lineHeight = 12.sp, modifier = Modifier.weight(COLS[i]).padding(4.dp)) }
            }
            rows.forEach { d ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(line))
                Row(Modifier.fillMaxWidth().clickable { onDelete(d) }, verticalAlignment = Alignment.CenterVertically) {
                    listOf(d.pa.ifEmpty { pa }, d.sku, n(d.qty, comma), d.tag).forEachIndexed { i, v ->
                        Text(v, color = ink, fontSize = 15.sp, modifier = Modifier.weight(COLS[i]).padding(horizontal = 4.dp, vertical = 8.dp))
                    }
                }
            }
        }
        val dn = rows.flatMap { it.dn.split(", ") }.filter { it.isNotBlank() }.distinct().joinToString(", ")
        if (dn.isNotEmpty()) {
            Text("Dodatkowe uwagi:", color = faint, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Text("Delivery note $dn", color = ink, fontSize = 15.sp)
        }
        Text(stringResource(R.string.protocol_tap_delete), color = faint, fontSize = 12.sp)
    }
}

/**
 * Під рядком SKU у списках: як прийнято (палети · коробки · шт, куди), скільки лишилось і брак / надлишок — щоб
 * бачити все, гортаючи PA, без відкривання.
 */
@Composable
fun LineFacts(line: AdviceLine, receipts: List<Receipt>, discrepancies: List<Discrepancy>, modifier: Modifier = Modifier) {
    val comma = decimalComma()
    val unit = stringResource(R.string.bd_unit)
    val got = receivedText(line, receipts)
    val mine = discrepancies.filter { it.lineId == line.id }
    val short = mine.filter { Discrepancy.closes(it.kind) }.sumOf { it.qty }
    val left = (line.qty - line.received - short).coerceAtLeast(0)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (got != null) Text(stringResource(R.string.facts_received, got), color = Oled.TextSecondary, fontSize = 13.sp)
        if (line.received > 0 && left > 0 && !line.skipped) {
            val upb = line.boxUnits()
            val bpp = line.boxesPerPallet
            val plan = upb > 0 && bpp > 0 && upb < com.blacklaunch.intrivo.scan.PackAlt.PLACEHOLDER_MIN && bpp < com.blacklaunch.intrivo.scan.PackAlt.PLACEHOLDER_MIN
            Text(
                stringResource(R.string.facts_left, "${n(left, comma)} $unit" + if (plan) " — " + breakText(Breakdown.ofQty(left, upb, bpp)) else ""),
                color = Oled.Accent, fontSize = 13.sp,
            )
        }
        mine.forEach { d ->
            Text(
                discText(d, comma),
                color = if (d.kind == Discrepancy.COLLEAGUE) Oled.TextSecondary else Oled.Accent, fontSize = 13.sp,
            )
        }
    }
}

/** «Брак: 4 од. · ND», «Надлишок: 22 од. · 048», «Прийнято колегою: 100 од.». */
@Composable
fun discText(d: Discrepancy, comma: Boolean): String {
    val unit = stringResource(R.string.bd_unit)
    val what = stringResource(
        when (d.kind) {
            Discrepancy.SHORT -> R.string.fig_short
            Discrepancy.COLLEAGUE -> R.string.fig_colleague
            else -> R.string.fig_over
        },
    )
    return "$what: ${n(d.qty, comma)} $unit" + if (d.tag.isNotEmpty()) " · ${d.tag}" else ""
}

/** Скільки одиниць у коробці — лише для «Розкласти» (контейнер). «Уже на палетах» — коробок не показуємо (0). */
fun AdviceLine.boxUnits(): Long = if (mode == 2) 0 else unitsPerBox
