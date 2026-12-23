package com.blacklaunch.intrivo.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import com.blacklaunch.intrivo.DeliveryState
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.codes.PalletGroup
import com.blacklaunch.intrivo.codes.QrMatrix
import com.blacklaunch.intrivo.codes.TermDate
import com.blacklaunch.intrivo.codes.TermSettings
import com.blacklaunch.intrivo.codes.CodeStep
import com.blacklaunch.intrivo.codes.CodeSteps
import com.blacklaunch.intrivo.codes.Terminal
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.settings.AppSettings
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground

/** Клавіші гучності для лічильника палет: екран кодів ставить обробник, MainActivity його кличе. */
object VolumeKeys {
    private val takers = mutableListOf<(Boolean) -> Boolean>()

    /** true — «гучніше» (назад), false — «тихіше» (далі). Повертає, чи клавішу забрали. Діє той, хто відкрився останнім. */
    val handler: ((up: Boolean) -> Boolean)? get() = takers.lastOrNull()

    /**
     * Забрати клавіші; повертає, як віддати. Кожен віддає лише своє (з 0.9.9.7): калькулятор, що ще закривається, не
     * поверне старий обробник поверх щойно відкритих кодів.
     */
    fun take(taker: (up: Boolean) -> Boolean): () -> Unit {
        takers += taker
        return { takers.remove(taker) }
    }
}

/** Тримач останньої версії дії «далі/назад» для жестів і клавіш. */
private class Mover {
    var move: (Boolean) -> Unit = {}
}

/**
 * Коди для термінала одного SKU (0.6 — як працює термінал): (2112) → PA → і по колу на кожну палету чи таг:
 * SKU (Enter Enter) → форма (→ вузик для CRTN). Після Enter форми термінал знову питає SKU — тому SKU перед кожною
 * формою. Наступний код — дотик по коду, свайп або клавіша гучності. Під кодом — «Палета 3 з 10» і панель
 * «Очікується · Прийнято · Зараз · Лишилось» з палетами й коробками. «2112» — лише на першому прийомі доставки.
 */
@Composable
fun CodesScreen(
    state: DeliveryState,
    line: AdviceLine,
    carts: List<String>,
    onStarted: () -> Unit,
    /** Прийнято; дата «Д/М/Р» (порожньо — без дати) лишається в рядку для наступних прийомів (з 0.8). */
    onDone: (String) -> Unit,
    onClose: () -> Unit,
    /** Дату вписали, але не прийняли — теж зберегти. */
    onDate: (String) -> Unit = {},
    /** Це SKU вже приймали з датою — дата ввімкнена сама (саму дату не пам'ятаємо). */
    askDate: Boolean = false,
    onVsh: (String) -> Unit,
    onScanVsh: (barcode: Boolean) -> Unit,
    onForgetVsh: (String) -> Unit,
    /** Прийняти лише перші стільки тагів (з 0.9.9.7): решта лишається на потім. */
    onPart: (String, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val haptics = LocalHaptics.current
    val settings = remember { AppSettings(context) }
    // Enter — CR, стрілка — ESC [ B: саме вони спрацювали на терміналі (тест 14.12); інші способи прибрано.
    val term = remember { TermSettings(arrowO = false, endEnter = settings.endEnter, enter = Terminal.ENTER_CR) }
    val advice = state.advices.firstOrNull { it.id == line.adviceId }
    val left = (line.qty - line.received).coerceAtLeast(0)
    val groups = Terminal.parseGroups(line.groups).ifEmpty { Terminal.defaultGroups(left, line.unitsPerBox, line.boxesPerPallet) }
    val slots = Terminal.expand(groups)
    // Палета чи вузик — вибрано на екрані SKU.
    val cart = line.cart
    // «2112» — лише коли в доставці ще нічого не приймали (далі термінал уже в меню приймання).
    // З 0.9.7 — «завжди» в налаштуваннях: код на кожному SKU.
    val login = remember { settings.login && (settings.loginAlways || state.receipts.isEmpty()) }
    val loginCode = remember { settings.loginCode }
    // PA — лише коли термінал ще не в цьому PA (з 0.9.7).
    val needAdvice = remember {
        val last = state.receipts.maxByOrNull { it.at }
        val lastLine = last?.let { r -> state.lines.firstOrNull { it.id == r.lineId } }
        val otherAfter = last != null && state.lines.any { it.adviceId != line.adviceId && (it.startedAt ?: 0) > last.at }
        com.blacklaunch.intrivo.codes.AdviceStep.needed(line.adviceId, lastLine?.adviceId, otherAfter)
    }
    // PA лишається в стрічці (гортаєш назад — є), але термінал уже в ньому — починаємо з SKU (з 0.9.8).
    val seq = CodeSteps.of(login, slots.size, cart)
    val fresh = if (needAdvice || login) 0 else seq.indexOfFirst { it.kind == CodeStep.Kind.Sku }.coerceAtLeast(0)
    // Де зупинились минулого разу (з 0.9.9.7) — для тих самих тагів: вийшов на 20-му з 36 — далі з нього ж.
    val place = remember { com.blacklaunch.intrivo.data.CodesPlace(context) }
    val groupsKey = Terminal.formatGroups(groups)
    val resumed = remember(groupsKey) {
        place.get(line.id, groupsKey)?.let { (slot, kind) -> seq.indexOfFirst { it.slot == slot && it.kind.name == kind } }?.takeIf { it > 0 } ?: -1
    }
    var pos by remember(groupsKey) { mutableIntStateOf(if (resumed > 0) resumed else fresh) }
    if (pos > seq.lastIndex) pos = seq.lastIndex
    val step = seq[pos]
    LaunchedEffect(groupsKey, step) {
        if (step.slot > 0 || (step.slot == 0 && step.kind != CodeStep.Kind.Sku)) place.set(line.id, groupsKey, step.slot, step.kind.name)
        else if (step.slot == 0) place.clear(line.id)
    }
    // Locn, змінений тут, — той самий для всієї доставки (з 0.9.9.7).
    var locn by remember { mutableStateOf(place.locn(state.delivery.id, state.delivery.ramp) ?: Terminal.locn(state.delivery.ramp)) }
    // Старе «VSH…» (до 0.6.0) — як «WSH…».
    val vsh = Terminal.vsh(state.delivery.vsh)
    // Дата рядка: вписана раз — та сама, поки не приймеш усе SKU в цьому PA (з 0.8).
    // З 0.9.3: і з іншого рядка того самого SKU в цьому PA (однакове SKU двома рядками).
    val saved = remember {
        val own = line.date.ifEmpty { state.lines.firstOrNull { it.id != line.id && it.adviceId == line.adviceId && it.sku == line.sku && it.date.isNotEmpty() }?.date.orEmpty() }
        own.split('/').takeIf { it.size == 3 }
    }
    var withDate by remember { mutableStateOf(saved != null || askDate) }
    var withPack by remember { mutableStateOf(false) }
    var day by remember { mutableStateOf(saved?.get(0).orEmpty()) }
    var month by remember { mutableStateOf(saved?.get(1).orEmpty()) }
    var year by remember { mutableStateOf(saved?.get(2).orEmpty()) }
    var vshOpen by remember { mutableStateOf(false) }
    fun dateText() = if (withDate && TermDate(day.toIntOrNull() ?: 0, month.toIntOrNull() ?: 0, year.toIntOrNull() ?: -1).valid) "$day/$month/$year" else ""
    fun close() {
        val d = dateText()
        if (d != line.date && d.isNotEmpty()) onDate(d)
        onClose()
    }
    BackHandler { close() }
    LaunchedEffect(line.id) { onStarted() }

    // Код на екрані — яскравість на максимум (якщо не вимкнено в Налаштуваннях), екран не гасне.
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val before = window?.attributes?.screenBrightness
        window?.let { w ->
            if (settings.brightCodes) w.attributes = w.attributes.apply { screenBrightness = 1f }
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.let { w ->
                w.attributes = w.attributes.apply { screenBrightness = before ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
                w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    val date = if (withDate) TermDate(day.toIntOrNull() ?: 0, month.toIntOrNull() ?: 0, year.toIntOrNull() ?: -1).takeIf { it.valid } else null
    // Дата ввімкнена, але не дописана — коду форми нема й далі не йдемо (з 0.9.9.7): інакше в термінал пішла б форма без дати.
    val dateMissing = step.kind == CodeStep.Kind.Form && withDate && date == null
    // Нема SKU чи вузика — сканувати нічого; спершу вписати.
    val stuck = dateMissing || (step.kind == CodeStep.Kind.Sku && line.sku.isEmpty()) || (step.kind == CodeStep.Kind.Cart && vsh.isEmpty())
    fun move(forward: Boolean) {
        if (forward && stuck) { haptics.reject(); return }
        val next = pos + if (forward) 1 else -1
        if (next in seq.indices) { pos = next; haptics.tick() } else haptics.reject()
    }
    // Свіжа [move] для жестів і гучності — простим полем, не станом: посилання на локальну функцію «рівні» між
    // перемальовуваннями, і стан лишив би найпершу.
    val mover = remember { Mover() }
    mover.move = ::move
    val moveNow: (Boolean) -> Unit = { mover.move(it) }
    DisposableEffect(Unit) {
        val release = VolumeKeys.take { up -> mover.move(!up); true }
        onDispose { release() }
    }

    val current = slots.getOrNull(step.slot.coerceAtLeast(0))
    val content = when (step.kind) {
        CodeStep.Kind.Login -> Terminal.login(term, loginCode)
        CodeStep.Kind.Advice -> advice?.number?.takeIf { it.isNotEmpty() }?.let { Terminal.advice(it, term) }.orEmpty()
        CodeStep.Kind.Sku -> line.sku.takeIf { it.isNotEmpty() }?.let { Terminal.sku(it, term) }.orEmpty()
        CodeStep.Kind.Form -> current?.takeIf { !dateMissing }?.let {
            Terminal.form(it.qty, locn, if (cart) Terminal.TYPE_CART else Terminal.TYPE_PALLET, date, if (withPack) Terminal.pack(line.sku) else null, term)
        }.orEmpty()
        CodeStep.Kind.Cart -> vsh.takeIf { it.isNotEmpty() }?.let { Terminal.cart(it, term) }.orEmpty()
    }
    val matrix = remember(content) { QrMatrix.encode(content) }
    val odd = step.kind == CodeStep.Kind.Form && current?.odd == true

    val backdrop = backdropAmount(vshOpen)
    Column(Modifier.fillMaxSize().blockTouches().pageBackground().backdrop(backdrop).screenTop().imePadding()) {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = CALC_TOP, bottom = 8.dp)) {
            Text(stringResource(R.string.line_title_sku, line.sku.ifEmpty { "—" }), color = Oled.TextPrimary, fontSize = 22.sp, maxLines = 2)
            val sub = buildList {
                advice?.let { add(if (it.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, it.number)) }
                if (line.lineNo > 0) add(stringResource(R.string.codes_line, line.lineNo))
                add(if (cart) "CRTN" else "ONEWAY")
            }
            Text(sub.joinToString(" · "), color = Oled.TextSecondary, fontSize = 14.sp)
        }
        // Кроки: дотик — перейти (SKU / форма / вузик — тієї палети, на якій зараз).
        val kinds = seq.map { it.kind }.distinct()
        EqualRow(Modifier.padding(horizontal = 16.dp)) {
            kinds.forEach { k ->
                ChoiceChip(
                    when (k) {
                        CodeStep.Kind.Login -> loginCode
                        CodeStep.Kind.Advice -> stringResource(R.string.codes_step_pa)
                        CodeStep.Kind.Sku -> stringResource(R.string.codes_step_sku)
                        CodeStep.Kind.Form -> stringResource(R.string.codes_step_form)
                        CodeStep.Kind.Cart -> stringResource(R.string.codes_step_cart)
                    },
                    selected = step.kind == k,
                ) {
                    haptics.tap()
                    val slotNow = step.slot.coerceAtLeast(0)
                    val target = seq.indexOfFirst { it.kind == k && (it.slot < 0 || it.slot == slotNow) }
                    if (target >= 0) pos = target
                }
            }
        }
        // Свайп будь-де посередині: вліво — далі, вправо — назад.
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var dx = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dx = 0f },
                        onDragEnd = { if (kotlin.math.abs(dx) > SWIPE_DP.dp.toPx()) moveNow(dx < 0) },
                    ) { _, d -> dx += d }
                }
                .padding(horizontal = 16.dp)
                .bouncyScroll(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Код: дотик — далі.
            Box(
                Modifier
                    .padding(top = 12.dp)
                    // Як в EdgeGlyph: невеликий код легше зловити сканером (великий не влазить у його рамку).
                    .size(QR_CARD_DP.dp)
                    .background(Color.White, RoundedCornerShape(12.dp))
                    .then(if (odd) Modifier.border(4.dp, Oled.Accent, RoundedCornerShape(12.dp)) else Modifier)
                    .pointerInput(Unit) { detectTapGestures { moveNow(true) } }
                    .padding(12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (matrix != null) QrCanvas(matrix)
                else Text(stringResource(if (dateMissing) R.string.codes_date_missing else R.string.codes_empty), color = Color.Black, fontSize = 16.sp, textAlign = TextAlign.Center)
            }
            // Яка палета зараз — на кожному її коді (SKU, форма, вузик).
            if (step.slot >= 0 && current != null) {
                Text(
                    stringResource(R.string.codes_tag_of, current.number, current.of),
                    color = Oled.TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold,
                )
            }
            // Відкрили не з початку — видно чому, і можна почати спочатку.
            if (resumed > 0 && pos == resumed && step.slot > 0) {
                FieldHint(stringResource(R.string.codes_resumed, step.slot + 1))
                ChoiceChip(stringResource(R.string.codes_restart), selected = false) { haptics.tap(); pos = fresh }
            }
            when (step.kind) {
                CodeStep.Kind.Login -> FieldHint(stringResource(if (settings.loginAlways) R.string.codes_login_hint_always else R.string.codes_login_hint))
                CodeStep.Kind.Advice -> {
                    BigNumber(advice?.number.orEmpty())
                    FieldHint(stringResource(if (term.enter == Terminal.ENTER_NONE) R.string.codes_pa_hint_manual else R.string.codes_pa_hint))
                }
                CodeStep.Kind.Sku -> {
                    BigNumber(line.sku)
                    if (line.lineNo > 0) Text(stringResource(R.string.codes_line, line.lineNo), color = Oled.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    // Те саме SKU на кількох лініях цього PA — термінал може взяти не ту: попереджаємо з кількостями.
                    val twins = state.lines.filter { it.adviceId == line.adviceId && it.sku == line.sku && line.sku.isNotEmpty() }
                    if (twins.size > 1) {
                        val comma = decimalComma()
                        Text(
                            stringResource(R.string.codes_twin_lines, twins.sortedBy { it.lineNo }.joinToString(", ") { t ->
                                context.getString(R.string.codes_twin_line, t.lineNo, n(t.qty, comma))
                            }),
                            color = Oled.Accent, fontSize = 16.sp,
                        )
                    }
                    FieldHint(stringResource(if (term.enter == Terminal.ENTER_NONE) R.string.codes_sku_hint_manual else R.string.codes_sku_hint))
                }
                CodeStep.Kind.Form -> if (current == null) {
                    FieldHint(stringResource(R.string.codes_no_pallets))
                } else {
                    Text(
                        breakText(com.blacklaunch.intrivo.calc.Breakdown.parts(listOf(PalletGroup(1, current.qty)), line.boxUnits()), cart) +
                            if (odd) " · " + stringResource(if (current.number == current.of && groups.last().pallets == 1) R.string.codes_partial else R.string.codes_other) else "",
                        // Головне на формі — що на тагу (з 0.9.9.3): великим і темним; решта нижче — блідо.
                        color = if (odd) Oled.Accent else Oled.TextPrimary, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    )
                }
                CodeStep.Kind.Cart -> {
                    if (vsh.isEmpty()) {
                        Text(stringResource(R.string.vsh_none), color = Oled.Accent, fontSize = 17.sp)
                    } else {
                        BigNumber(vsh)
                    }
                    ChoiceChip(stringResource(if (vsh.isEmpty()) R.string.vsh_choose else R.string.vsh_change), selected = false) { haptics.tap(); vshOpen = true }
                    FieldHint(stringResource(R.string.codes_cart_hint))
                }
            }
            // Як гортати коди — лише на першому коді (з 0.9.9.3): на формі вже запізно.
            if (pos == 0) FieldHint(stringResource(R.string.codes_next_hint))
            if (pos == seq.lastIndex && slots.isNotEmpty()) FieldHint(stringResource(R.string.codes_last_hint))
            Box(Modifier.alpha(if (step.kind == CodeStep.Kind.Form) 0.6f else 1f)) {
                FiguresPanel(
                    line, state.receipts, state.discrepancies,
                    now = com.blacklaunch.intrivo.calc.Breakdown.parts(groups, line.boxUnits()), cart = cart,
                )
            }
            if (step.kind == CodeStep.Kind.Form) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.codes_locn), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                    SheetTextField(
                        locn, { locn = it.filter { c -> !c.isWhitespace() }.take(MAX_LOCN); place.setLocn(state.delivery.id, state.delivery.ramp, locn) }, "rec150",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                    )
                    EqualRow {
                        ChoiceChip(stringResource(R.string.codes_with_date), selected = withDate) { haptics.tap(); withDate = !withDate }
                        ChoiceChip(stringResource(R.string.codes_with_pack), selected = withPack) { haptics.tap(); withPack = !withPack }
                    }
                    if (withDate) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val num = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
                            SheetTextField(day, { day = it.filter(Char::isDigit).take(2) }, stringResource(R.string.codes_day), Modifier.weight(1f), keyboardOptions = num, error = day.isNotEmpty() && (day.toIntOrNull() ?: 0) !in 1..31)
                            SheetTextField(month, { month = it.filter(Char::isDigit).take(2) }, stringResource(R.string.codes_month), Modifier.weight(1f), keyboardOptions = num, error = month.isNotEmpty() && (month.toIntOrNull() ?: 0) !in 1..12)
                            SheetTextField(year, { year = it.filter(Char::isDigit).take(4) }, stringResource(R.string.codes_year), Modifier.weight(1.3f), keyboardOptions = num.copy(imeAction = ImeAction.Done))
                        }
                        if (date == null) FieldHint(stringResource(R.string.codes_date_hint))
                    }
                }
            }
            // Прийняти лише те, що вже проскановано (з 0.9.9.7): решту — потім; помилився — «Повернути» в банері.
            if (step.slot in 1 until slots.size) SheetButton(
                stringResource(R.string.codes_part, step.slot, slots.size),
                { haptics.confirm(); place.clear(line.id); onPart(dateText(), step.slot) },
                mark = false,
            )
            // Таги різного розміру — у формі SKU («Назад»), вузик — на кроці «Вузик» (з 0.9.8.2 — без дублів тут).
        }
        // «Назад» / «Далі» гортають коди, як дотик чи гучність; «SKU прийнято» — лише на останньому (з 0.8: щоб
        // не закрити прийом випадково).
        val last = pos >= seq.lastIndex
        ActionBar(
            action = stringResource(if (last) R.string.codes_received else R.string.next),
            mark = last,
            onAction = { if (last && !stuck) { haptics.confirm(); place.clear(line.id); onDone(dateText()) } else moveNow(true) },
            enabled = !stuck,
            onBack = { if (pos == 0) close() else moveNow(false) },
            modifier = Modifier.screenBottom(),
            even = true,
        )
    }
    if (vshOpen) VshDialog(
        current = vsh,
        recent = carts,
        onPick = { v -> vshOpen = false; onVsh(v) },
        onScan = { b -> vshOpen = false; onScanVsh(b) },
        onForget = onForgetVsh,
        onDismiss = { vshOpen = false },
    )
}

/** Модулі QR — чорні квадрати на білому (картка вже біла й з полем навколо). */
@Composable
internal fun QrCanvas(m: QrMatrix) {
    Canvas(Modifier.fillMaxSize()) {
        val cell = size.minDimension / m.size
        val off = Offset((size.width - cell * m.size) / 2, (size.height - cell * m.size) / 2)
        for (y in 0 until m.size) for (x in 0 until m.size) {
            if (m[x, y]) drawRect(Color.Black, Offset(off.x + x * cell, off.y + y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

/** Великий номер під кодом (PA, SKU) — щоб звірити, не скануючи. */
@Composable
private fun BigNumber(text: String) {
    if (text.isNotEmpty()) Text(text, color = Oled.TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
}

/**
 * Редактор груп палет: рядки «палет × по скільки», «Додати групу» й «Прибрати останню». Спільний для екрана SKU
 * («Уже на палетах») і вікна «Палети різного розміру».
 */
@Composable
internal fun GroupEditor(rows: androidx.compose.runtime.snapshots.SnapshotStateList<Pair<String, String>>, readOnly: Boolean, cart: Boolean = false) {
    val haptics = LocalHaptics.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.groups_tags), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 6.dp))
            Text(stringResource(R.string.groups_qty), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 6.dp))
            if (!readOnly && rows.size > 1) Spacer(Modifier.width(44.dp))
        }
        rows.forEachIndexed { i, (p, q) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val num = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
                SheetTextField(p, { if (!readOnly) rows[i] = it.filter(Char::isDigit).take(3) to q }, "1", Modifier.weight(1f), keyboardOptions = num, readOnly = readOnly, error = p.isNotEmpty() && (p.toIntOrNull() ?: 0) < 1, suffix = "×")
                SheetTextField(q, { if (!readOnly) rows[i] = p to it.filter(Char::isDigit).take(5) }, "0", Modifier.weight(1f), keyboardOptions = num, readOnly = readOnly, error = q.isNotEmpty() && (q.toLongOrNull() ?: 0) < 1)
                // Прибрати будь-яку палету (не лише останню).
                if (!readOnly && rows.size > 1) RoundButton(Glyph.Close, stringResource(R.string.groups_remove), { if (i < rows.size) rows.removeAt(i) }, size = 36.dp)
            }
        }
        if (!readOnly) ChoiceChip(stringResource(R.string.groups_add_tag), selected = false) {
            if (rows.size < MAX_GROUPS) { haptics.tap(); rows.add("1" to "") }
        }
    }
}

private const val MAX_LOCN = 12
private const val MAX_GROUPS = 20
private const val SWIPE_DP = 60
private const val QR_CARD_DP = 170
