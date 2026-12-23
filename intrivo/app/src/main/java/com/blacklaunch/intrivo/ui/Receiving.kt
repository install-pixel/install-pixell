package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.text.withStyle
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
    Regex("""[*+]*[VW]SH\s*\d{1,3}""").find(t)?.value?.let { return Terminal.vsh(it) }
    // Самі цифри — лише коли це весь код і їх 1–3; штрихкод товару — не вузик (з 0.9.9.7).
    val plain = t.trim()
    val number = plain.trimStart('*', '+')
    return if (number.length in 1..3 && number.all { it in '0'..'9' }) Terminal.vsh(plain) else ""
}

/** Порядок вузиків — за трьома останніми цифрами номера (з 0.9.9.3): початок буває різний, кінець — завжди 3 цифри. */
fun vshOrder(v: String): Int = v.takeLast(3).filter(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE

/**
 * Вузик для CRTN: поточний, вписати цифри чи камера (штрихкод за замовчуванням, «з фото» — у самій камері), нижче —
 * усі, що вже були, одним стовпчиком за номером (дотик — вибрати, свайп уліво — прибрати, «Повернути» в банері).
 * Список прокручується всередині, вікно не росте (видно ≈3).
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
    val value = Terminal.vsh(typed)
    val sorted = remember(recent) { recent.sortedWith(compareBy({ vshOrder(it) }, { it })) }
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
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetTextField(
                    typed, { typed = it.filter { c -> c.isLetterOrDigit() || c == '*' || c == '+' }.take(10) }, stringResource(R.string.vsh_hint),
                    modifier = Modifier.weight(1f),
                    // Телефонна клавіатура: ті самі великі цифри, але є «*» і «+» (з 0.9.9.8).
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                )
                // Та сама кнопка камери, що біля пошуку (46 dp), — режим «штрихкод / з фото» вибирають у камері.
                val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                RoundButton(Glyph.Photo, stringResource(R.string.search_camera), { keyboard?.hide(); onScan(true) }, size = 46.dp)
            }
            if (value.isNotEmpty() && value != typed.uppercase()) FieldHint(value)
            if (sorted.isNotEmpty()) {
                Text(stringResource(R.string.vsh_recent_swipe), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                androidx.compose.foundation.lazy.LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 168.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(sorted, key = { it }) { v ->
                        SwipeRow(v.hashCode().toLong(), true, { onForget(v) }, Modifier.animateItem()) {
                            ChoiceChip(v, selected = v == current, modifier = Modifier.fillMaxWidth()) { haptics.tap(); onPick(v) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Брак чи надлишок одного SKU: кількість (для браку — типово стільки, скільки лишилось), для надлишку — номер
 * палети (вписуєш сам; зразок — останній надлишок або «001»). У систему термінала не йде — лише в бланк і історію.
 */
@Composable
fun DiscrepancyDialog(kind: Int, line: AdviceLine, suggested: Long, tagHint: String = "001", onDismiss: () -> Unit, onSave: (qty: Long, tag: String) -> Unit) {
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
                    tag, { tag = it.filter { c -> c.isLetterOrDigit() || c == '-' }.take(20) }, tagHint,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                )
            }
        }
    }
}

/**
 * «Protokół niezgodności» (з 0.9.6 — як паперовий бланк, фото 19.12): на кожен PA окремо брак і окремо надлишок.
 * Шапка «Protokół niezgodności», NR — порожньо, «z dnia» — дата, ☒ DOSTAWA, галочки виду, таблиця Pre-advice · SKU ·
 * Ilość · Numer palety / TAG (брак — ND), «Dodatkowe uwagi» — номер деліверки, «Protokół sporządził» — ім'я з
 * налаштувань (дотик — вписати). [pa] — лише цей PA (з блоку доставки); null — усі.
 */
@Composable
fun ProtocolScreen(state: com.blacklaunch.intrivo.DeliveryState, onDelete: (Discrepancy) -> Unit, onClose: () -> Unit, pa: String? = null) {
    val haptics = LocalHaptics.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val signer = remember { com.blacklaunch.intrivo.intake.settings.AppSettings(context) }
    var name by remember { mutableStateOf(signer.signer) }
    var nameOpen by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Discrepancy?>(null) }
    val comma = decimalComma()
    androidx.activity.compose.BackHandler { onClose() }
    val backdrop = backdropAmount(ask != null || nameOpen)
    Column(Modifier.fillMaxSize().blockTouches().pageBackground().backdrop(backdrop).screenTop()) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = CALC_TOP, bottom = 8.dp)) {
            Text(stringResource(R.string.protocol_title), color = Oled.TextPrimary, fontSize = 22.sp)
            Text(listOfNotNull(state.delivery.title(), pa?.takeIf { it.isNotEmpty() }?.let { "DN $it" }).joinToString(" · "), color = Oled.TextSecondary, fontSize = 14.sp)
        }
        Column(
            Modifier.weight(1f).padding(horizontal = 12.dp).bouncyScroll(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Один бланк — одна накладна (з 0.9.9.3): у бланку лише одне поле для накладної, тож різні PA й SKU однієї
            // накладної — разом, інша накладна — інший бланк; брак і надлишок — окремо. [pa] тут — номер накладної.
            val all = state.discrepancies.filter { Discrepancy.onProtocol(it.kind) && (pa == null || noteOf(it) == pa) }
            if (all.isEmpty()) FieldHint(stringResource(R.string.protocol_empty))
            for ((num, items) in all.groupBy { noteOf(it) }) {
                for (kind in listOf(Discrepancy.SHORT, Discrepancy.OVER)) {
                    val rows = items.filter { it.kind == kind }
                    if (rows.isEmpty()) continue
                    PaperSheet(kind, num, rows, comma, name, onName = { haptics.tap(); nameOpen = true }) { haptics.tap(); ask = it }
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
    if (nameOpen) {
        var text by remember { mutableStateOf(name) }
        SheetDialog(
            onDismissRequest = { nameOpen = false },
            title = stringResource(R.string.protocol_signer),
            buttons = {
                SheetButton(stringResource(R.string.help_back), { nameOpen = false })
                SheetButton(stringResource(R.string.done), { name = text.trim(); signer.signer = name; nameOpen = false }, tone = Tone.Confirm, mark = true)
            },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetTextField(text, { text = it.take(40) }, "Jan Kowalski", keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
                FieldHint(stringResource(R.string.protocol_signer_hint))
            }
        }
    }
}

private val COLS = floatArrayOf(1.3f, 1.3f, 0.65f, 0.95f)

/** Накладна, до якої належить запис бланка (перша, якщо їх кілька); "" — невідома. */
internal fun noteOf(d: Discrepancy): String = d.dn.split(", ").firstOrNull { it.isNotBlank() }.orEmpty()

/** Рядків у таблиці паперового бланка. */
private const val PAPER_ROWS = 10

/** Один бланк — білий аркуш, розкладений як паперовий (клітинка в клітинку). */
@Composable
private fun PaperSheet(kind: Int, note: String, rows: List<Discrepancy>, comma: Boolean, name: String, onName: () -> Unit, onDelete: (Discrepancy) -> Unit) {
    val ink = androidx.compose.ui.graphics.Color(0xFF111111)
    val pen = androidx.compose.ui.graphics.Color(0xFF1F3FA8)
    val faint = androidx.compose.ui.graphics.Color(0xFF666666)
    val line = androidx.compose.ui.graphics.Color(0xFF333333)
    val bold = androidx.compose.ui.text.font.FontWeight.Bold
    val date = java.text.SimpleDateFormat("dd.MM.yy", java.util.Locale.getDefault()).format(java.util.Date(rows.first().at))
    @Composable
    fun box(on: Boolean, text: String, en: String) = Text(
        // Одним текстом — переноситься як на папері, а не стовпчиком по літері.
        androidx.compose.ui.text.buildAnnotatedString {
            withStyle(androidx.compose.ui.text.SpanStyle(color = if (on) pen else ink, fontSize = 15.sp)) { append(if (on) "☒" else "☐") }
            withStyle(androidx.compose.ui.text.SpanStyle(color = ink, fontSize = 12.sp, fontWeight = bold)) { append("–$text ") }
            withStyle(androidx.compose.ui.text.SpanStyle(color = faint, fontSize = 10.sp)) { append("($en)") }
        },
        lineHeight = 16.sp, modifier = Modifier.padding(vertical = 1.dp),
    )
    val cell = Modifier.border(0.5.dp, line)
    Column(
        Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Color.White, RoundedCornerShape(6.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Шапка — без логотипу й коду форми, лише назва.
        Box(Modifier.fillMaxWidth().then(cell).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text("Protokół niezgodności", color = ink, fontSize = 16.sp, fontWeight = bold)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text("PROTOKÓŁ NIEZGODNOŚCI NR", color = ink, fontSize = 11.sp, fontWeight = bold)
                Text("NONCONFORMITY PROTOCOL No  ______", color = faint, fontSize = 10.sp)
            }
            Column(horizontalAlignment = Alignment.Start) {
                Text("z dnia", color = ink, fontSize = 11.sp, fontWeight = bold)
                Text(date, color = pen, fontSize = 17.sp)
            }
        }
        box(true, "DOSTAWA", "delivery")
        Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
            Column(Modifier.weight(1f).fillMaxSize().then(cell).padding(6.dp)) {
                Text("Niezgodności przy dostawie", color = ink, fontSize = 11.sp, fontWeight = bold, modifier = Modifier.padding(bottom = 4.dp))
                box(false, "uszkodzenia towaru", "goods damaged")
                box(kind == Discrepancy.SHORT, "brak towaru", "goods missing")
                box(kind == Discrepancy.OVER, "nadwyżka towaru", "surplus goods")
                box(false, "inne", "others")
            }
            Column(Modifier.weight(1f).fillMaxSize().then(cell).padding(6.dp)) {
                Text("Rodzaj uszkodzenia", color = ink, fontSize = 11.sp, fontWeight = bold, modifier = Modifier.padding(bottom = 4.dp))
                box(false, "uszkodzenie w oryginalnej palecie/kartonie", "damage in original pallet")
                box(false, "uszkodzenie podczas prac magazynowych", "damage in the warehouse")
            }
        }
        val heads = listOf("NUMER PRE-ADVICE", "NUMER SKU", "ILOŚĆ", "NUMER PALETY / TAG")
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                heads.forEachIndexed { i, h ->
                    Box(Modifier.weight(COLS[i]).fillMaxSize().then(cell).padding(3.dp), contentAlignment = Alignment.Center) {
                        Text(h, color = ink, fontSize = 9.sp, lineHeight = 11.sp, fontWeight = bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            for (r in 0 until maxOf(PAPER_ROWS, rows.size)) {
                val d = rows.getOrNull(r)
                val values = d?.let { listOf(it.pa, it.sku, n(it.qty, comma), it.tag.ifEmpty { if (kind == Discrepancy.SHORT) "ND" else "" }) } ?: listOf("", "", "", "")
                Row(Modifier.fillMaxWidth().height(30.dp).then(if (d != null) Modifier.clickable { onDelete(d) } else Modifier)) {
                    values.forEachIndexed { i, v ->
                        // По центру клітинки (з 0.9.9.3), як вписують на папері; довгий номер трохи менший, щоб влазив.
                        Box(Modifier.weight(COLS[i]).fillMaxSize().then(cell).padding(horizontal = 2.dp), contentAlignment = Alignment.Center) {
                            Text(v, color = pen, fontSize = if (v.length > 10) 12.sp else 14.sp, maxLines = 1, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
            }
        }
        val dn = note
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                Text("Dodatkowe uwagi / ", color = ink, fontSize = 11.sp, fontWeight = bold)
                Text("additional remarks:", color = faint, fontSize = 10.sp)
            }
            Box(Modifier.fillMaxWidth().height(40.dp).then(cell).padding(horizontal = 6.dp), contentAlignment = Alignment.CenterStart) {
                if (dn.isNotEmpty()) Text(dn, color = pen, fontSize = 14.sp)
            }
        }
        // Підпис і акцептація — кожне своїм рядком (з 0.9.9.3): ім'я й прізвище влазять повністю.
        @Composable
        fun signRow(pl: String, en: String, content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit, onTap: (() -> Unit)?) =
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.width(118.dp)) {
                    Text(pl, color = ink, fontSize = 11.sp, fontWeight = bold)
                    Text(en, color = faint, fontSize = 10.sp)
                }
                Box(
                    Modifier.weight(1f).height(36.dp).then(cell).then(if (onTap != null) Modifier.clickable(onClick = onTap) else Modifier).padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart, content = content,
                )
            }
        signRow("Protokół sporządził", "Prepared by", {
            Text(name.ifEmpty { stringResource(R.string.protocol_signer_tap) }, color = if (name.isEmpty()) faint else pen, fontSize = if (name.isEmpty()) 11.sp else 14.sp, maxLines = 1)
        }, onName)
        signRow("Akceptacja", "Approved", {}, null)
        Text(stringResource(R.string.protocol_tap_delete), color = faint, fontSize = 11.sp)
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
