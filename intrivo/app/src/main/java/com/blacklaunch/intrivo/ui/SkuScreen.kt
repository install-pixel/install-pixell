package com.blacklaunch.intrivo.ui

import kotlinx.coroutines.launch
import androidx.activity.compose.BackHandler
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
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

/** Очікувана кількість — до 6 цифр (999 999). */
private const val QTY_DIGITS = 6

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
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var sku by remember { mutableStateOf(line.sku) }
    var qty by remember { mutableStateOf(line.qty.takeIf { it > 0 }?.toString().orEmpty()) }
    var upb by remember { mutableStateOf(line.unitsPerBox.takeIf { it > 0 }?.toString().orEmpty()) }
    var byRows by remember { mutableStateOf(line.perRow > 0 && line.rows > 0) }
    var bpp by remember { mutableStateOf(line.boxesPerPallet.takeIf { it > 0 }?.toString().orEmpty()) }
    var perRow by remember { mutableStateOf(line.perRow.takeIf { it > 0 }?.toString().orEmpty()) }
    var rowCount by remember { mutableStateOf(line.rows.takeIf { it > 0 }?.toString().orEmpty()) }
    var discOpen by remember { mutableStateOf(0) }
    var receiptAsk by remember { mutableStateOf<com.blacklaunch.intrivo.data.Receipt?>(null) }
    var discAsk by remember { mutableStateOf<com.blacklaunch.intrivo.data.Discrepancy?>(null) }
    // Варіанти pack-config рядка (основний і запасні, як «1P-99999B-1E»).
    val configs = remember(line.configs) { com.blacklaunch.intrivo.scan.PackAlt.parse(line.configs) }
    // Що кажуть наклейки палет і деліверка про це SKU (з 0.4).
    val adviceNumber = state.advices.firstOrNull { it.id == line.adviceId }?.number.orEmpty()
    val docs = remember(state.docs, line.sku, adviceNumber) { Docs.forSku(adviceNumber, line.sku, state.docs) }
    // Є наклейки — це готові палети: типово «Уже на палетах».
    // Вид — від доставки (з 0.9.9.3: «Контейнер» / «Мікс» вибирають у «Новій доставці», не на кожному SKU); SKU, на яке
    // вже приймали, лишається, як приймали.
    val onPallets = if (line.received > 0 && line.mode != 0) line.mode == 2 else defaultOnPallets
    val expected = qty.toLongOrNull() ?: 0
    val left = (expected - line.received).coerceAtLeast(0)
    // «Уже на палетах»: що приймаємо зараз — групи «палет × по скільки». Вписане раніше (до «Назад») — як було.
    val rows = remember {
        // Без того, що вже закрито колегою чи браком (з 0.7).
        val open = (left - state.discrepancies.filter { it.lineId == line.id && com.blacklaunch.intrivo.data.Discrepancy.closes(it.kind) }.sumOf { it.qty }).coerceAtLeast(0)
        val saved = (if (line.mode == 2) Terminal.parseGroups(line.groups) else emptyList())
            .let { g -> if (open > 0 && g.size == 1 && g[0].pallets == 1 && g[0].qty > open) listOf(PalletGroup(1, open)) else g }
        // «Приймаю зараз» (0.9.3): лише з наклейки палети, яку зараз розбираєш (з якої приймали попереднє SKU), якщо її
        // прочитано; інакше порожньо — без вгадування з Eaches per Pallet чи всіх наклейок.
        val previous = state.receipts.filter { it.lineId != line.id }.maxByOrNull { it.at }
            ?.let { r -> state.lines.firstOrNull { it.id == r.lineId } }
            ?.let { l -> state.advices.firstOrNull { it.id == l.adviceId }?.number.orEmpty() to l.sku }
        val fromLabel = Docs.onCurrentPallet(adviceNumber, line.sku, previous, state.docs)
            ?.let { q -> if (open > 0) q.coerceAtMost(open) else q }
        androidx.compose.runtime.mutableStateListOf(
            *(saved.map { it.pallets.toString() to it.qty.toString() }.ifEmpty { listOf("1" to (fromLabel?.toString() ?: "")) }).toTypedArray(),
        )
    }
    val nowGroups = Terminal.groupsOf(rows)
    // Поле очікуваної кількості: не прочитана — відкрите одразу й не ховається, поки вписуєш (до 0.9.3 перша ж цифра
    // робила кількість > 0, поле зникало разом із клавіатурою).
    var editExpected by remember { mutableStateOf(line.qty <= 0) }
    val expectedFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    // Менше за одну коробку на палеті — радше на вузик (CRTN); поки людина не вибрала сама — так і ставимо.
    val unitsInBox = upb.toLongOrNull() ?: 0
    val small = onPallets && unitsInBox > 1 && (nowGroups?.maxOfOrNull { it.qty } ?: 0) in 1 until unitsInBox
    var cartChosen by remember { mutableStateOf(if (line.mode != 0) line.cart else null) }
    val cart = cartChosen ?: small

    val boxes = if (byRows) rowsTotal(perRow, rowCount) else bpp.toLongOrNull()
    // «Розкласти»: рахуємо палети з того, що ще лишилось прийняти.
    val result = Pallets.calc(PalletInput(left, upb.toLongOrNull() ?: 0, boxes ?: 0))
    val done = expected > 0 && left <= 0 && line.received > 0
    val advice = state.advices.firstOrNull { it.id == line.adviceId }
    val draftLine = line.copy(sku = sku, qty = qty.toLongOrNull() ?: 0, unitsPerBox = upb.toLongOrNull() ?: 0, boxesPerPallet = boxes ?: 0)
    val kg = advice?.let { Deliveries.lineWeight(draftLine, it, state.lines.filter { o -> o.adviceId == it.id }, state.weights) }
    val mismatch = line.eachesPerPallet > 0 && boxes != null && (upb.toLongOrNull() ?: 0) * boxes != line.eachesPerPallet
    // Червоне — лише коли так прочитала камера (рядок позначений і людина ще не міняла). Свій вибір (30 коробок замість
    // 40) — спокійний напис «інакше, ніж у преадвайсі».
    val edited = (upb.toLongOrNull() ?: 0) != line.unitsPerBox || (boxes ?: 0) != line.boxesPerPallet
    val readWrong = mismatch && line.flagged && !edited
    // Брак і прийняте колегою закривають решту рядка; колега ще й показується в «Прийнято» (з 0.7).
    val myShort = state.discrepancies.filter { it.lineId == line.id && com.blacklaunch.intrivo.data.Discrepancy.closes(it.kind) }.sumOf { it.qty }
    val myColleague = state.discrepancies.filter { it.lineId == line.id && it.kind == com.blacklaunch.intrivo.data.Discrepancy.COLLEAGUE }.sumOf { it.qty }
    val shots = skuShots(state, line, sku)
    var viewer by remember { mutableStateOf<Int?>(null) }
    // Новий продукт із цим SKU в базі (з 0.9.9.4) — «Подивитися розкладку»; нема — місце кнопки порожнє.
    val context = androidx.compose.ui.platform.LocalContext.current
    val card by androidx.compose.runtime.produceState<com.blacklaunch.intrivo.intake.data.ProductCard?>(null, line.sku) {
        value = if (line.sku.isEmpty()) null else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { com.blacklaunch.intrivo.intake.data.CardDatabase.get(context).cards().bySku(line.sku) }.getOrNull()
        }
    }
    var layoutOpen by remember { mutableStateOf(false) }
    // Записали колегу чи брак — «Приймаю зараз» підлаштовується під нову решту, якщо людина його не міняла.
    val leftOpen = (left - myShort).coerceAtLeast(0)
    var autoRow by remember { mutableStateOf(rows.singleOrNull()) }
    var lastLeft by remember { mutableStateOf(leftOpen) }
    androidx.compose.runtime.LaunchedEffect(leftOpen) {
        // Лише коли решта змінилась на цьому екрані (не при відкритті — там уже те, що вписав раніше).
        if (leftOpen == lastLeft) return@LaunchedEffect
        lastLeft = leftOpen
        // Без вгадування (0.9.3): лише зменшуємо, якщо вписане більше за нову решту.
        val r = rows.singleOrNull()
        if (r != null && r == autoRow && leftOpen > 0 && (r.second.toLongOrNull() ?: 0) > leftOpen) {
            rows[0] = r.first to leftOpen.toString()
            autoRow = rows[0]
        }
    }
    // Більше, ніж чекали, прийняти не можна (з 0.9.9.8): або змінити «Очікується», або записати надлишок.
    val tooMany = onPallets && expected > 0 && (nowGroups?.sumOf { it.total } ?: 0) > leftOpen
    // Прийнято все, що чекали (360 з 360), — далі лише «Надлишок», не ще одна палета (0.9.3).
    val full = expected > 0 && leftOpen <= 0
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
    val backdrop = backdropAmount(discOpen != 0 || receiptAsk != null || discAsk != null)
    Column(Modifier.fillMaxSize().blockTouches().pageBackground().backdrop(backdrop).screenTop().imePadding()) {
        // Заголовок: SKU, PA, опис. Праворуч — місце під кнопку калькулятора.
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = CALC_TOP, bottom = 8.dp)) {
            Text(
                if (line.sku.isEmpty()) stringResource(R.string.line_title) else stringResource(R.string.line_title_sku, line.sku),
                color = Oled.TextPrimary, fontSize = 22.sp, maxLines = 2, // SKU не біжить (з 0.9.9)
            )
            val sub = buildList {
                advice?.let { add(if (it.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, it.number)) }
                if (line.lineNo > 0) add(stringResource(R.string.line_no, line.lineNo))
                if (line.skipped) add(stringResource(R.string.line_skipped)) else if (line.done) add(stringResource(R.string.line_confirmed))
            }
            Text(sub.joinToString(" · "), color = if (line.done) SelectedInk else Oled.TextSecondary, fontSize = 14.sp)
            if (line.description.isNotEmpty()) Text(line.description, color = Oled.TextSecondary, fontSize = 14.sp)
        }
        Column(
            Modifier.weight(1f).padding(horizontal = 16.dp).bouncyScroll(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ShotStrip(shots) { haptics.tap(); viewer = it }
            // NEW PRODUCT у преадвайсі — плашка вгорі; картка — кнопкою «Новий продукт» біля калькулятора (з 0.9.7:
            // SKU, PA, опис і REC уже вписані).
            if (line.newProduct && !readOnly) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Oled.Accent.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlyphIcon(Glyph.Box, null, tint = Oled.Accent, size = 22.dp)
                    Text(stringResource(R.string.new_product_hint), color = Oled.Accent, fontSize = 15.sp)
                }
            }
            if (line.flagged && !readOnly) {
                Text(stringResource(R.string.check_hint), color = Oled.Accent, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp))
                ChoiceChip(stringResource(R.string.check_done), selected = false) { haptics.confirm(); onChecked() }
            }
            // Звірка з наклейками й деліверкою — лише коли справді є на що глянути (з 0.7: непрочитане — не помилка).
            val check = advice?.let { a ->
                // Разом з іншими рядками PA: те саме SKU може бути на кількох лініях (з 0.9.9.8).
                val now = line.copy(qty = expected, checked = line.checked || expected != line.qty)
                Docs.check(a, state.lines.map { if (it.id == line.id) now else it }, state.docs).firstOrNull { it.line.id == line.id }
            }
            if (check != null && (check.needsLook || check.status == com.blacklaunch.intrivo.calc.CheckStatus.SKIPPED)) {
                Column(Modifier.padding(horizontal = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(checkSources(check, comma), color = Oled.TextPrimary, fontSize = 15.sp)
                    if (!readOnly) CheckNote(check, comma, onTake = { haptics.confirm(); qty = it.toString(); onTake(it) }, onSkip = { haptics.tap(); onSkip(it) }, onPhotos = null)
                    // Перевірив і все так — червоне знімається (з 0.8).
                    if (!readOnly && check.needsLook && !line.flagged) ChoiceChip(stringResource(R.string.check_done), selected = false) { haptics.confirm(); onChecked() }
                }
            }
            // SKU не прочитане — поле одразу тут; прочитане — унизу («Виправити SKU»).
            if (line.sku.isEmpty() && !readOnly) SkuField(sku, readOnly) { sku = it }
            // Три великі числа — головне на екрані.
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Накладна каже те саме — тихим підписом під числом (з 0.9.9.3); інакше — помітним рядком нижче.
                BigFigure(
                    stringResource(R.string.fig_expected), if (expected > 0) Display.number(expected.toString(), comma) else "—", Modifier.weight(1f),
                    caption = docs.inNote?.takeIf { it == expected && expected > 0 }?.let { stringResource(R.string.fig_note_same) },
                )
                BigFigure(stringResource(R.string.fig_received), Display.number((line.received + myColleague).toString(), comma), Modifier.weight(1f))
                BigFigure(stringResource(R.string.fig_left), if (expected > 0) Display.number((left - myShort).coerceAtLeast(0).toString(), comma) else "—", Modifier.weight(1f), accent = expected > 0 && left - myShort > 0 && line.received > 0)
            }
            if (myColleague > 0) FieldHint(stringResource(R.string.received_split, Display.number(line.received.toString(), comma), Display.number(myColleague.toString(), comma)))
            // «Змінити «Очікується»» — і в контейнері, коли прийнято все (там поля сірі, більше — лише надлишок чи нове число).
            if (!readOnly && (onPallets || done)) {
                if (editExpected) {
                    if (line.qty <= 0) FieldHint(stringResource(R.string.expected_unread))
                    SheetTextField(
                        qty, { qty = digits(it, QTY_DIGITS) }, "0",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus() }),
                        suffix = stringResource(R.string.pcs_short),
                        focusRequester = expectedFocus,
                    )
                } else ChoiceChip(stringResource(R.string.fig_expected_edit), selected = false) {
                    haptics.tap(); editExpected = true
                    scope.launch { kotlinx.coroutines.delay(60); runCatching { expectedFocus.requestFocus() } }
                }
            }
            if (onPallets) {
                // Документи кажуть про все SKU, а воно може бути й на інших лініях цього PA.
                val others = if (line.sku.isEmpty()) 0 else state.lines.filter { it.adviceId == line.adviceId && it.id != line.id && it.sku == line.sku && !it.skipped }.sumOf { it.qty }
                DocsLines(docs, if (expected > 0) expected + others else expected, comma)
                Text(stringResource(R.string.receiving_now), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
                // Прийнято все — поля сірі, вписати не можна (з 0.9.9.3): більше — лише «Надлишок» чи «Змінити «Очікується»».
                GroupEditor(rows, readOnly || done || line.skipped, cart)
                val now = nowGroups?.sumOf { it.total } ?: 0
                val after = expected - line.received - myShort - now
                if (!done) Text(
                    when {
                        nowGroups == null -> stringResource(R.string.receiving_fill)
                        expected <= 0 -> stringResource(R.string.receiving_no_expected, Display.number(now.toString(), comma))
                        after > 0 -> stringResource(R.string.receiving_left, Display.number(now.toString(), comma), Display.number(after.toString(), comma))
                        after == 0L -> stringResource(R.string.receiving_all, Display.number(now.toString(), comma))
                        else -> stringResource(R.string.receiving_over, Display.number(now.toString(), comma), Display.number((-after).toString(), comma))
                    },
                    color = if ((after < 0 && expected > 0) || nowGroups == null) Oled.Accent else Oled.TextSecondary, fontSize = 16.sp, modifier = Modifier.padding(horizontal = 6.dp),
                )
                // Коробок тут не показуємо (з 0.7): вузик, як і раніше, підставиться сам, але без підказки про коробку.
                PlaceChips(cart, false, 0, comma, readOnly) { cartChosen = it }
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
                    qty = qty, onQty = { if (!readOnly) qty = digits(it, QTY_DIGITS) },
                    unitsPerBox = upb, onUnitsPerBox = { if (!readOnly) upb = digits(it) },
                    byRows = byRows, onByRows = { if (!readOnly) byRows = it },
                    boxesPerPallet = bpp, onBoxesPerPallet = { if (!readOnly) bpp = digits(it) },
                    perRow = perRow, onPerRow = { if (!readOnly) perRow = digits(it) },
                    rows = rowCount, onRows = { if (!readOnly) rowCount = digits(it) },
                    readOnly = readOnly || done,
                    comma = comma,
                    error = readWrong,
                )
                if (readWrong) FieldHint(stringResource(R.string.line_mismatch, Display.number(line.eachesPerPallet.toString(), comma)))
                else if (mismatch) FieldHint(stringResource(R.string.line_own_config, Display.number(line.eachesPerPallet.toString(), comma)))
                if (upb.toLongOrNull() == Pallets.PLACEHOLDER || boxes == Pallets.PLACEHOLDER) FieldHint(stringResource(R.string.config_placeholder))
                // Місце кнопки — завжди (екран не стрибає, коли картка знайшлась); без картки — невидима.
                SheetButton(
                    stringResource(R.string.layout_view), { haptics.tap(); focus.clearFocus(); layoutOpen = true },
                    enabled = card != null, modifier = Modifier.fillMaxWidth().alpha(if (card != null) 1f else 0f).clearIfHidden(card == null),
                )
                // Прийнято все — показуємо, що прийнято (великим), поля сірі; більше — лише «Надлишок» (з 0.9.9).
                val got = if (done) myReceipts.flatMap { r ->
                    Terminal.parseGroups(r.groups).ifEmpty { listOf(PalletGroup(r.pallets.coerceAtLeast(1), r.qty / r.pallets.coerceAtLeast(1))) }
                }.groupBy { it.qty }.map { (q, g) -> PalletGroup(g.sumOf { it.pallets }, q) }.sortedByDescending { it.qty } else null
                ResultBlock(result, comma, tags = true, received = got, unitsPerBox = upb.toLongOrNull() ?: 0)
                if (!done) CuriousBlock(result, if (byRows) perRow.toLongOrNull() else null, comma, tags = true)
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
                    ItemRow(discText(d, comma), readOnly, accent = d.kind != com.blacklaunch.intrivo.data.Discrepancy.COLLEAGUE) { discAsk = d }
                }
            }
            // Не сходиться — тут, унизу, без меню: брак (скільки бракує — порахую сама), надлишок (впишеш), колега.
            if (!readOnly) {
                if (full) Text(stringResource(R.string.sku_full), color = SelectedInk, fontSize = 15.sp, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
                val leftNow = (expected - line.received - myShort).coerceAtLeast(0)
                Text(stringResource(R.string.disc_section), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, top = 10.dp))
                EqualRow {
                    SheetButton(
                        if (leftNow > 0) stringResource(R.string.short_button_n, Display.number(leftNow.toString(), comma)) else stringResource(R.string.fig_short),
                        { discOpen = com.blacklaunch.intrivo.data.Discrepancy.SHORT }, compact = true, enabled = leftNow > 0 && !line.skipped, modifier = Modifier.fillMaxWidth(),
                    )
                    SheetButton(stringResource(R.string.fig_over), { discOpen = com.blacklaunch.intrivo.data.Discrepancy.OVER }, compact = true, enabled = !line.skipped, modifier = Modifier.fillMaxWidth())
                }
                SheetButton(
                    stringResource(R.string.fig_colleague), { discOpen = com.blacklaunch.intrivo.data.Discrepancy.COLLEAGUE },
                    enabled = (leftNow > 0 || expected <= 0) && !line.skipped, modifier = Modifier.fillMaxWidth(),
                )
                // «Не приїхало» — вручну, завжди (з 0.9.9.8); уже щось прийнято чи записано — сіра: решта йде в «Брак».
                SheetButton(
                    stringResource(if (line.skipped) R.string.chk_unskip else R.string.chk_skip), { focus.clearFocus(); haptics.tap(); onSkip(!line.skipped) },
                    enabled = line.skipped || (line.received <= 0 && myDisc.isEmpty()), modifier = Modifier.fillMaxWidth(),
                )
                // Прийнято все — SKU вже не виправити (лише надлишок і «Змінити «Очікується»»), поле сіре (з 0.9.9.4).
                if (line.sku.isNotEmpty()) {
                    SkuField(sku, readOnly || full, title = stringResource(R.string.sku_fix), modifier = if (full) Modifier.alpha(0.45f) else Modifier) { sku = it }
                }
            }
            kg?.let { Text(stringResource(R.string.line_weight, kgText(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 10.dp)) }
            if (Helper.on && !readOnly && !line.skipped) HelperTip(stringResource(if (line.done || full) R.string.tip_sku_done else R.string.tip_sku), Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
        }
        // Чому «Далі» сіре — одразу над ним.
        if (tooMany && !full && !readOnly && !line.skipped) Text(
            stringResource(R.string.over_hint), color = Oled.Accent, fontSize = 15.sp, modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = BAR_FADE),
        )
        if (readOnly) ActionBar(onBack = onClose, modifier = Modifier.screenBottom())
        else ActionBar(
            action = stringResource(R.string.next),
            onAction = {
                focus.clearFocus()
                haptics.confirm(); onConfirm(draft())
            },
            onBack = { focus.clearFocus(); back() },
            modifier = Modifier.screenBottom(),
            enabled = !full && !line.skipped && if (onPallets) nowGroups != null && !tooMany else result != null,
        )
    }
    if (discOpen != 0) DiscrepancyDialog(
        kind = discOpen, line = line,
        // Зразок номера палети — останній надлишок доставки, інакше «001» (з 0.9.9.4).
        tagHint = state.discrepancies.filter { it.kind == com.blacklaunch.intrivo.data.Discrepancy.OVER && it.tag.isNotBlank() }.maxByOrNull { it.at }?.tag ?: "001",
        suggested = if (discOpen != com.blacklaunch.intrivo.data.Discrepancy.OVER) (expected - line.received - myShort).coerceAtLeast(0) else 0,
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
    card?.takeIf { layoutOpen }?.let { c ->
        com.blacklaunch.intrivo.intake.ui.LayoutTryScreen(
            c, left = leftOpen,
            // «Вписати у форму» (з 0.9.9.5): од. у коробці й коробок на тагу — у поля; лише поки є що приймати.
            onApply = if (readOnly || done) null else { u, b -> upb = u.toString(); bpp = b.toString(); byRows = false; layoutOpen = false },
        ) { layoutOpen = false }
    }
    viewer?.let { start ->
        PhotoViewer(shots.map { it.photo }, onClose = { viewer = null }, marks = shots.map { it.mark }, captions = shots.map { it.caption }, startAt = start)
    }
}

/** Невидима кнопка не читається вголос (TalkBack) — лише тримає місце. */
private fun Modifier.clearIfHidden(hidden: Boolean): Modifier = if (hidden) clearAndSetSemantics { } else this

/** Поле SKU (виправити, якщо камера прочитала не так чи не прочитала зовсім). */
@Composable
private fun SkuField(sku: String, readOnly: Boolean, title: String = stringResource(R.string.field_sku), modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    Column(modifier.padding(top = 6.dp)) {
        Text(title, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
        SheetTextField(
            readOnly = readOnly,
            value = sku, onValueChange = { if (!readOnly) onChange(it.filter { c -> !c.isWhitespace() }.take(20)) }, placeholder = "—",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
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

/** Число з підписом: «Очікується / 10». */
@Composable
private fun BigFigure(title: String, value: String, modifier: Modifier = Modifier, accent: Boolean = false, caption: String? = null) {
    Column(modifier) {
        Text(title, color = Oled.TextSecondary, fontSize = 14.sp, maxLines = 1, modifier = Modifier.marquee())
        Text(value, color = if (accent) Oled.Accent else Oled.TextPrimary, fontSize = 32.sp, maxLines = 1)
        if (caption != null) Text(caption, color = Oled.TextSecondary, fontSize = 12.sp, maxLines = 1)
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
    val read = docs.onLabels.filter { it.second > 0 }
    // Наклейки є, але на жодній кількість не прочиталась — так і кажемо (не «0 шт»).
    if (docs.hasLabels && read.isEmpty()) Text(
        stringResource(R.string.sku_labels_none_read, docs.onLabels.joinToString(", ") { it.first.toString() }),
        color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp),
    )
    if (read.isNotEmpty()) {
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
            color = if (total == expected || expected <= 0 || total < expected) Oled.TextSecondary else Oled.Accent, fontSize = 15.sp,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
    docs.inNote?.takeIf { it != expected || expected <= 0 }?.let { note ->
        Text(
            stringResource(R.string.sku_in_note, n(note)),
            color = if (note == expected) Oled.TextSecondary else Oled.Accent, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 6.dp),
        )
    }
}
