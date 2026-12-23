package com.blacklaunch.intrivo.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Display
import com.blacklaunch.intrivo.calc.Pallets
import com.blacklaunch.intrivo.calc.pallets
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun digits(v: String, max: Int = 8) = v.filter { it.isDigit() }.trimStart('0').take(max)

@Composable
private fun FieldLabel(text: String) {
    Text(text, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
}

/** Меню преадвайсу (дотик до шапки картки). */
@Composable
fun AdviceMenu(advice: Advice, photos: Int, readOnly: Boolean, onDismiss: () -> Unit, onPhotos: () -> Unit, onAddLine: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    SheetDialog(
        onDismissRequest = onDismiss,
        title = if (advice.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, advice.number),
        menu = true,
    ) {
        if (photos > 0) MenuRow(Glyph.Photo, stringResource(R.string.advice_photos, photos), onPhotos)
        if (!readOnly) {
            MenuRow(Glyph.Plus, stringResource(R.string.advice_add_line), onAddLine)
            MenuRow(Glyph.Edit, stringResource(R.string.advice_edit), onEdit)
            MenuRow(Glyph.Delete, stringResource(R.string.advice_delete), onDelete, tone = Tone.Danger)
        }
    }
}

/**
 * Номер і вага преадвайсу — вручну (коли камера не прочитала). Вписав номер PA, який у доставці вже є (з 0.9.1), —
 * спершу видно, що буде (злити в той PA) і що підказують сторінки й рядки; «Злити» — друге натискання.
 */
@Composable
fun AdviceEditDialog(advice: Advice, onDismiss: () -> Unit, mergeHint: (String) -> String? = { null }, onDone: (String, Double?) -> Unit) {
    var number by remember { mutableStateOf(advice.number) }
    var kg by remember { mutableStateOf(advice.weightKg?.let { java.math.BigDecimal(it).stripTrailingZeros().toPlainString() }.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val hint = remember(number) { mergeHint(number.trim()) }
    var asked by remember(number) { mutableStateOf(false) }
    fun done() {
        if (hint != null && !asked) { asked = true; return }
        onDone(number, kg.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 })
    }
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.advice_edit),
        buttons = {
            SheetButton(stringResource(R.string.help_back), onDismiss)
            SheetButton(stringResource(if (hint != null) R.string.merge else R.string.done), ::done, tone = Tone.Confirm)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel(stringResource(R.string.field_advice_number))
            SheetTextField(number, { number = it.filter { c -> c.isLetterOrDigit() }.take(20) }, "4700410084", focusRequester = focus, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
            // Такий PA уже є — що буде, видно одразу, ще до «Злити».
            if (hint != null) androidx.compose.material3.Text(hint, color = if (asked) com.blacklaunch.intrivo.ui.theme.Oled.Accent else com.blacklaunch.intrivo.ui.theme.Oled.TextPrimary, fontSize = 15.sp)
            FieldLabel(stringResource(R.string.field_weight))
            SheetTextField(kg, { kg = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(10) }, "0", suffix = stringResource(R.string.unit_kg), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }))
            WindowHint(stringResource(R.string.advice_edit_hint))
        }
    }
}

/** PA з етикеток чи накладної прочитано не так (з 0.9.9.7): вписати правильний номер — рядки документів перейдуть до нього. */
@Composable
fun DocPaDialog(pa: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var number by remember { mutableStateOf(pa) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun done() { if (number.isNotBlank()) onDone(number) }
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.advice_change_number),
        buttons = {
            SheetButton(stringResource(R.string.help_back), onDismiss)
            SheetButton(stringResource(R.string.done), ::done, tone = Tone.Confirm, enabled = number.isNotBlank())
        },
    ) {
        SheetTextField(
            number, { number = it.filter { c -> c.isLetterOrDigit() }.take(20) }, "4700410084", focusRequester = focus,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }),
        )
    }
}

/** Що буде, якщо вписати [number] у картку [a]: такий PA уже є — текст про злиття й підказки; нема — null. */
fun mergeHint(res: android.content.res.Resources, state: com.blacklaunch.intrivo.DeliveryState?, a: Advice, number: String): String? {
    if (state == null || a.kind != 0 || number.isEmpty() || number == a.number) return null
    val into = state.advices.firstOrNull { it.kind == 0 && it.id != a.id && it.number == number } ?: return null
    val m = com.blacklaunch.intrivo.calc.AdviceCheck.merge(
        into, state.lines.filter { it.adviceId == into.id }, a, state.lines.filter { it.adviceId == a.id }, state.photos.filter { it.adviceId == a.id },
    )
    val parts = mutableListOf(res.getString(R.string.merge_into, number))
    when {
        m.fills -> parts += res.getString(R.string.merge_fills, m.pages.joinToString(", "), m.total)
        m.pageTaken -> parts += res.getString(R.string.merge_page_taken, m.pages.joinToString(", "))
    }
    val r = m.lineRange
    when {
        m.sameLines > 0 -> parts += res.getString(R.string.merge_same_lines, m.sameLines)
        r != null && m.linesFit == true && !m.fills -> parts += res.getString(R.string.merge_lines_fit, r.first, r.last)
        r != null && m.linesFit == false -> parts += res.getString(R.string.merge_lines_clash, r.first, r.last)
    }
    return parts.joinToString(" ")
}

/** «⋯» доставки: історія й рекорди; коли доставка йде — ще преадвайс вручну, назва й «Завершити доставку». */
@Composable
fun DeliveryMenu(open: Boolean, onDismiss: () -> Unit, onRename: () -> Unit, onFinish: () -> Unit, onDelete: () -> Unit, onPallets: Boolean = true, onMode: (() -> Unit)? = null, onReopen: (() -> Unit)? = null) {
    // З 0.9.6.1 — довге утримання картки на головному; історія — на головному, рекорди — у рейтингу, «Додати PA» і
    // протоколи — у самій доставці, тож тут лише те, чого більше ніде нема.
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.page_delivery), menu = true) {
        MenuRow(Glyph.Pin, stringResource(R.string.delivery_rename), onRename)
        // Помилилися з видом доставки (з 0.9.9.3) — той самий рядок меню, що й решта.
        if (open && onMode != null) MenuRow(if (onPallets) Glyph.Box else Glyph.Pallet, stringResource(if (onPallets) R.string.mode_to_container else R.string.mode_to_mix), onMode)
        if (open) MenuRow(Glyph.Save, stringResource(R.string.delivery_close), onFinish)
        else if (onReopen != null) MenuRow(Glyph.Undo, stringResource(R.string.delivery_reopen), onReopen)
        MenuRow(Glyph.Delete, stringResource(R.string.delivery_delete), onDelete, tone = Tone.Danger)
    }
}

/** Назва доставки сама: дата й рампа («10.12 · REC 154»). */
fun autoName(time: Long, ramp: Int): String = dayText(time) + if (ramp > 0) " · REC $ramp" else ""

/**
 * Дописане людиною до назви (з 0.9.4 у `Delivery.name` зберігаємо лише його). Старі доставки, де в назві лежала вся
 * авто-назва (чи вона на початку), — без неї.
 */
fun com.blacklaunch.intrivo.data.Delivery.custom(): String {
    val auto = autoName(createdAt, ramp)
    val n = name.trim()
    return when {
        n == auto -> ""
        n.startsWith("$auto · ") -> n.removePrefix("$auto · ").trim()
        n.startsWith(auto) -> n.removePrefix(auto).trim()
        else -> n
    }
}

/** Назва на екрані: «10.12 · REC 154 · Команда Петра» — авто-частина завжди, дописане — після неї. */
fun com.blacklaunch.intrivo.data.Delivery.title(): String = listOf(autoName(createdAt, ramp), custom()).filter { it.isNotEmpty() }.joinToString(" · ")

/**
 * Нова доставка (чи її назва): дата — сама, рампу вибираєш прокручуванням (REC 150–160), назва складається сама;
 * можна вписати й свою. «Далі» — одразу камера.
 */
@Composable
fun StartDialog(rename: com.blacklaunch.intrivo.data.Delivery?, onDismiss: () -> Unit, onDone: (String, Int, Boolean) -> Unit) {
    val time = rename?.createdAt ?: remember { System.currentTimeMillis() }
    // Нова — рампу вибирає людина (з 0.9.9.8: щоб не прийняти на чужу); «—» (без рампи) — теж вибір, у кінці списку.
    var ramp by remember { mutableStateOf(rename?.ramp) }
    var custom by remember { mutableStateOf(rename?.custom().orEmpty()) }
    var onPallets by remember { mutableStateOf(rename?.onPallets ?: true) }
    // Зберігаємо лише дописане; на екрані — авто-частина + дописане.
    val name = custom.trim()
    val shown = listOf(autoName(time, ramp ?: 0), name).filter { it.isNotEmpty() }.joinToString(" · ")
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(if (rename == null) R.string.delivery_new else R.string.delivery_rename),
        buttons = {
            SheetButton(stringResource(R.string.help_back), onDismiss)
            SheetButton(stringResource(if (rename == null) R.string.next else R.string.done), { ramp?.let { onDone(name, it, onPallets) } }, tone = Tone.Confirm, enabled = ramp != null, mark = rename != null)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel(stringResource(R.string.ramp))
            val list = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = when (val r = ramp) { null -> 0; 0 -> RAMP_LAST - RAMP_FIRST; else -> (r - RAMP_FIRST).coerceAtLeast(0) })
            androidx.compose.foundation.lazy.LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items((RAMP_FIRST..RAMP_LAST).toList()) { r -> ChoiceChip("REC $r", selected = ramp == r, modifier = Modifier.width(96.dp)) { ramp = r } }
                item { ChoiceChip("—", selected = ramp == 0, modifier = Modifier.width(64.dp)) { ramp = 0 } }
            }
            // Місце рядка — завжди, щоб вікно не стрибало, коли рампу вибрали.
            if (rename == null) Text(if (ramp == null) stringResource(R.string.ramp_pick) else "", color = Oled.Accent, fontSize = 15.sp, modifier = Modifier.padding(start = 6.dp))
            FieldLabel(stringResource(R.string.delivery_name))
            SheetTextField(custom, { custom = it.take(com.blacklaunch.intrivo.DeliveryViewModel.MAX_NAME) }, stringResource(R.string.delivery_name_placeholder), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
            WindowHint(stringResource(R.string.delivery_name_hint, shown))
            // Вид доставки — один раз на всю доставку (з 0.9.9.3); змінити — у меню доставки.
            if (rename == null) {
                FieldLabel(stringResource(R.string.delivery_mode))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.mode_layout), selected = !onPallets, modifier = Modifier.weight(1f)) { onPallets = false }
                    ChoiceChip(stringResource(R.string.mode_on_pallets), selected = onPallets, modifier = Modifier.weight(1f)) { onPallets = true }
                }
            }
        }
    }
}

private const val RAMP_FIRST = 150
private const val RAMP_LAST = 160

/** Рекорди: найбільша доставка за палетами, найважча, найбільше SKU, найбільше палет за зміну — з датою й назвою. */
@Composable
fun RecordsDialog(records: List<Pair<com.blacklaunch.intrivo.DeliveryViewModel.RecordKind, com.blacklaunch.intrivo.calc.Record?>>, onDismiss: () -> Unit) {
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.records_title)) {
        Column(Modifier.bouncyScroll()) { RecordsList(records) }
    }
}

/** Рекорди списком (вікно рекордів і екран рейтингу, з 0.9.5). */
@Composable
fun RecordsList(records: List<Pair<com.blacklaunch.intrivo.DeliveryViewModel.RecordKind, com.blacklaunch.intrivo.calc.Record?>>) {
    val comma = decimalComma()
    run {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (records.all { it.second == null }) WindowHint(stringResource(R.string.records_none))
            records.forEach { (kind, r) ->
                if (r == null) return@forEach
                val title = stringResource(
                    when (kind) {
                        com.blacklaunch.intrivo.DeliveryViewModel.RecordKind.Pallets -> R.string.record_pallets
                        com.blacklaunch.intrivo.DeliveryViewModel.RecordKind.Weight -> R.string.record_weight
                        com.blacklaunch.intrivo.DeliveryViewModel.RecordKind.Skus -> R.string.record_skus
                        com.blacklaunch.intrivo.DeliveryViewModel.RecordKind.Shift -> R.string.record_shift
                    },
                )
                val value = when (kind) {
                    com.blacklaunch.intrivo.DeliveryViewModel.RecordKind.Weight -> massText(r.value, comma)
                    else -> Display.number(r.value.toLong().toString(), comma)
                }
                val where = when (kind) {
                    com.blacklaunch.intrivo.DeliveryViewModel.RecordKind.Shift -> stringResource(if (r.name == "1") R.string.shift_first else R.string.shift_second) + " · " + dayText(r.time)
                    // Назва доставки вже починається з дати («14.12 · REC 153») — дату вдруге не пишемо (з 0.9.9.3).
                    else -> dayText(r.time).let { day -> if (r.name.isEmpty()) day else if (r.name.contains(day)) r.name else "${r.name} · $day" }
                }
                // Рекорд зміни — головний (з 1.0): на тлі, назва яскрава, число жирне.
                val shift = kind == com.blacklaunch.intrivo.DeliveryViewModel.RecordKind.Shift
                Column(if (shift) Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Oled.Accent.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 10.dp) else Modifier) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title, color = if (shift) Oled.TextPrimary else Oled.TextSecondary, fontSize = 15.sp,
                            fontWeight = if (shift) FontWeight.SemiBold else null, modifier = Modifier.weight(1f),
                        )
                        Text(value, color = Oled.TextPrimary, fontSize = if (shift) 24.sp else 22.sp, fontWeight = if (shift) FontWeight.Bold else null)
                    }
                    Text(where, color = Oled.TextSecondary, fontSize = 13.sp)
                }
            }
        }
    }
}

/** Коротке питання «так / ні». */
@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    action: String,
    tone: Tone,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    /** Друга дія замість «Назад» (напр. «Закрити як є»); «Назад» телефона однаково — [onDismiss]. */
    dismissText: String? = null,
    onDismissButton: (() -> Unit)? = null,
) {
    SheetDialog(
        onDismissRequest = onDismiss,
        title = title,
        buttons = {
            SheetButton(dismissText ?: stringResource(R.string.help_back), onDismissButton ?: onDismiss)
            SheetButton(action, onConfirm, tone = tone)
        },
    ) {
        WindowHint(text)
    }
}
