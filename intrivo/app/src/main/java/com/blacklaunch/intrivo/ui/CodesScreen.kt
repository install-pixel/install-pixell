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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.blacklaunch.intrivo.codes.Terminal
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.settings.AppSettings
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground

/** Клавіші гучності для лічильника палет: екран кодів ставить обробник, MainActivity його кличе. */
object VolumeKeys {
    /** true — «гучніше» (назад), false — «тихіше» (далі). Повертає, чи клавішу забрали. */
    var handler: ((up: Boolean) -> Boolean)? = null
}

private enum class Step { Login, Advice, Sku, Form }

/** Тримач останньої версії дії «далі/назад» для жестів і клавіш. */
private class Mover {
    var move: (Boolean) -> Unit = {}
}

/**
 * Коди для термінала одного SKU: угорі кроки (2112 · PA · SKU · Палети), посередині — великий QR на білій картці,
 * під ним — «Палета 3 з 10». Наступна палета — дотик по коду, свайп або клавіша гучності. Неповна палета — інша
 * рамка й підпис. Унизу — Locn, Type, «+ дата», «+ pack-config». «Готово» — SKU прийнято.
 */
@Composable
fun CodesScreen(
    state: DeliveryState,
    line: AdviceLine,
    onGroups: (String) -> Unit,
    onStarted: () -> Unit,
    onDone: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHaptics.current
    val settings = remember { AppSettings(context) }
    val term = remember { TermSettings(arrowO = settings.arrowO, endEnter = settings.endEnter, enter = settings.enterMode) }
    val advice = state.advices.firstOrNull { it.id == line.adviceId }
    val left = (line.qty - line.received).coerceAtLeast(0)
    val groups = Terminal.parseGroups(line.groups).ifEmpty { Terminal.defaultGroups(left, line.unitsPerBox, line.boxesPerPallet) }
    val slots = Terminal.expand(groups)
    var step by remember { mutableStateOf(if (settings.login) Step.Login else Step.Advice) }
    var slot by remember { mutableIntStateOf(0) }
    var locn by remember { mutableStateOf(Terminal.locn(state.delivery.ramp)) }
    // Палета чи вузик — вибрано на екрані SKU.
    val cart = line.cart
    var withDate by remember { mutableStateOf(false) }
    var withPack by remember { mutableStateOf(false) }
    var day by remember { mutableStateOf("") }
    var month by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    var groupsOpen by remember { mutableStateOf(false) }
    BackHandler { onClose() }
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

    val steps = buildList { if (settings.login) add(Step.Login); add(Step.Advice); add(Step.Sku); add(Step.Form) }
    fun move(forward: Boolean) {
        if (step == Step.Form && slots.isNotEmpty()) {
            val next = slot + if (forward) 1 else -1
            if (next in slots.indices) { slot = next; haptics.tick(); return }
            if (forward) { haptics.reject(); return }
        }
        val i = steps.indexOf(step) + if (forward) 1 else -1
        if (i in steps.indices) {
            step = steps[i]
            if (step == Step.Form && !forward) slot = slots.lastIndex.coerceAtLeast(0)
            haptics.tick()
        } else {
            haptics.reject()
        }
    }
    // Свіжа [move] для жестів і гучності — простим полем, не станом: посилання на локальну функцію «рівні» між
    // перемальовуваннями, і стан лишив би найпершу (коли палет ще не було — числа з екрана SKU пишуться трохи пізніше).
    val mover = remember { Mover() }
    mover.move = ::move
    val moveNow: (Boolean) -> Unit = { mover.move(it) }
    DisposableEffect(Unit) {
        VolumeKeys.handler = { up -> mover.move(!up); true }
        onDispose { VolumeKeys.handler = null }
    }

    val date = if (withDate) TermDate(day.toIntOrNull() ?: 0, month.toIntOrNull() ?: 0, year.toIntOrNull() ?: -1).takeIf { it.valid } else null
    val current = slots.getOrNull(slot)
    val content = when (step) {
        Step.Login -> Terminal.LOGIN
        Step.Advice -> advice?.number?.takeIf { it.isNotEmpty() }?.let { Terminal.advice(it, term) }.orEmpty()
        Step.Sku -> line.sku.takeIf { it.isNotEmpty() }?.let { Terminal.sku(it, term) }.orEmpty()
        Step.Form -> current?.let {
            Terminal.form(it.qty, locn, if (cart) Terminal.TYPE_CART else Terminal.TYPE_PALLET, date, if (withPack) Terminal.pack(line.sku) else null, term)
        }.orEmpty()
    }
    val matrix = remember(content) { QrMatrix.encode(content) }
    val odd = step == Step.Form && current?.odd == true

    val backdrop = backdropAmount(menu || groupsOpen)
    Column(Modifier.fillMaxSize().pageBackground().backdrop(backdrop).screenTop().imePadding()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.line_title_sku, line.sku.ifEmpty { "—" }), color = Oled.TextPrimary, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = buildList {
                advice?.let { add(if (it.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, it.number)) }
                if (line.lineNo > 0) add(stringResource(R.string.codes_line, line.lineNo))
            }
            Text(sub.joinToString(" · "), color = Oled.TextSecondary, fontSize = 14.sp)
        }
        EqualRow(Modifier.padding(horizontal = 16.dp)) {
            steps.forEach { s ->
                ChoiceChip(
                    when (s) {
                        Step.Login -> Terminal.LOGIN
                        Step.Advice -> stringResource(R.string.codes_step_pa)
                        Step.Sku -> stringResource(R.string.codes_step_sku)
                        Step.Form -> stringResource(R.string.codes_step_pallets)
                    },
                    selected = step == s,
                ) { haptics.tap(); step = s }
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
                else Text(stringResource(R.string.codes_empty), color = Color.Black, fontSize = 16.sp)
            }
            when (step) {
                Step.Login -> Unit
                Step.Advice -> {
                    BigNumber(advice?.number.orEmpty())
                    FieldHint(stringResource(if (term.enter == Terminal.ENTER_NONE) R.string.codes_pa_hint_manual else R.string.codes_pa_hint))
                }
                Step.Sku -> {
                    BigNumber(line.sku)
                    if (line.lineNo > 0) Text(stringResource(R.string.codes_line, line.lineNo), color = Oled.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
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
                Step.Form -> if (current == null) {
                    FieldHint(stringResource(R.string.codes_no_pallets))
                } else {
                    Text(stringResource(if (cart) R.string.codes_cart_of else R.string.codes_pallet_of, current.number, current.of), color = Oled.TextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.codes_qty, n(current.qty, decimalComma())) +
                            if (odd) " · " + stringResource(if (current.number == current.of && groups.last().pallets == 1) R.string.codes_partial else R.string.codes_other) else "",
                        color = if (odd) Oled.Accent else Oled.TextSecondary, fontSize = 18.sp,
                    )
                    FieldHint(stringResource(R.string.codes_next_hint))
                }
            }
            if (step == Step.Form) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.codes_locn), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp))
                    SheetTextField(
                        locn, { locn = it.filter { c -> !c.isWhitespace() }.take(MAX_LOCN) }, "rec150",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Done),
                    )
                    Text(
                        stringResource(R.string.codes_type_value, stringResource(if (cart) R.string.codes_type_cart else R.string.codes_type_pallet)),
                        color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp),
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
        }
        ActionBar(
            action = stringResource(R.string.codes_received),
            onAction = { haptics.confirm(); onDone() },
            onBack = onClose,
            modifier = Modifier.screenBottom(),
            onMore = { haptics.longPress(); menu = true },
        )
    }
    if (menu) SheetDialog(onDismissRequest = { menu = false }, title = stringResource(R.string.line_title_sku, line.sku.ifEmpty { "—" }), menu = true) {
        MenuRow(Glyph.Pallet, stringResource(R.string.codes_groups), { menu = false; groupsOpen = true })
    }
    if (groupsOpen) GroupsDialog(
        groups = groups,
        expected = left,
        fallback = Terminal.defaultGroups(left, line.unitsPerBox, line.boxesPerPallet).ifEmpty { listOf(PalletGroup(1, left.coerceAtLeast(1))) },
        onDismiss = { groupsOpen = false },
    ) { g -> groupsOpen = false; slot = 0; onGroups(Terminal.formatGroups(g)) }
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

/**
 * Палети різного розміру: групи «скільки палет × по скільки». Унизу — сума й різниця з тим, що чекали.
 * «Як рахує калькулятор» — назад до розрахунку з упаковки.
 */
@Composable
private fun GroupsDialog(groups: List<PalletGroup>, expected: Long, fallback: List<PalletGroup>, onDismiss: () -> Unit, onDone: (List<PalletGroup>) -> Unit) {
    val rows = remember { androidx.compose.runtime.mutableStateListOf(*groups.map { it.pallets.toString() to it.qty.toString() }.toTypedArray()) }
    val parsed = Terminal.groupsOf(rows).orEmpty()
    val comma = decimalComma()
    val total = parsed.sumOf { it.total }
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.codes_groups),
        buttons = {
            SheetButton(stringResource(R.string.cancel), onDismiss)
            SheetButton(stringResource(R.string.done), { onDone(parsed) }, tone = Tone.Confirm, enabled = parsed.isNotEmpty())
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GroupEditor(rows, readOnly = false)
            ChoiceChip(stringResource(R.string.groups_reset), selected = false) { rows.clear(); rows.addAll(fallback.map { it.pallets.toString() to it.qty.toString() }) }
            Text(stringResource(R.string.groups_total, n(total, comma), n(expected, comma)), color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
            if (expected > 0 && total != expected) {
                val diff = total - expected
                Text(stringResource(R.string.groups_diff, (if (diff > 0) "+" else "−") + n(kotlin.math.abs(diff), comma)), color = Oled.Accent, fontSize = 15.sp, modifier = Modifier.padding(start = 6.dp))
            }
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
internal fun GroupEditor(rows: androidx.compose.runtime.snapshots.SnapshotStateList<Pair<String, String>>, readOnly: Boolean) {
    val haptics = LocalHaptics.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.groups_pallets), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 6.dp))
            Text(stringResource(R.string.groups_qty), color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f).padding(start = 6.dp))
        }
        rows.forEachIndexed { i, (p, q) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val num = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
                SheetTextField(p, { if (!readOnly) rows[i] = it.filter(Char::isDigit).take(3) to q }, "1", Modifier.weight(1f), keyboardOptions = num, error = p.isNotEmpty() && (p.toIntOrNull() ?: 0) < 1, suffix = "×")
                SheetTextField(q, { if (!readOnly) rows[i] = p to it.filter(Char::isDigit).take(5) }, "0", Modifier.weight(1f), keyboardOptions = num, error = q.isNotEmpty() && (q.toLongOrNull() ?: 0) < 1)
            }
        }
        if (!readOnly) EqualRow {
            ChoiceChip(stringResource(R.string.groups_add), selected = false) { if (rows.size < MAX_GROUPS) { haptics.tap(); rows.add("1" to "") } }
            if (rows.size > 1) ChoiceChip(stringResource(R.string.groups_remove_last), selected = false) { haptics.tap(); rows.removeAt(rows.lastIndex) }
        }
    }
}

private const val MAX_LOCN = 12
private const val MAX_GROUPS = 8
private const val SWIPE_DP = 60
private const val QR_CARD_DP = 170
