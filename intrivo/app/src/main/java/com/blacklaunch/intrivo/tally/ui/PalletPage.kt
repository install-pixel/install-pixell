package com.blacklaunch.intrivo.tally.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.tally.TallyViewModel
import com.blacklaunch.intrivo.tally.calc.Display
import com.blacklaunch.intrivo.tally.calc.PalletResult
import com.blacklaunch.intrivo.tally.palletResult
import com.blacklaunch.intrivo.ui.theme.Oled

/**
 * Палети — як калькулятор, тільки для палет: угорі своя стрічка (окремо від Калькулятора, ті самі дії: підпис,
 * меню, свайп, пошук, копіювати день, вибрати кілька), під нею — поля й результат, що рахується, поки вписуєш.
 * «Записати» кладе розрахунок у стрічку; дотик до рядка — відкрити його знову. Поки відкрита клавіатура — лише поля.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PalletPage(
    vm: TallyViewModel,
    tape: List<com.blacklaunch.intrivo.tally.data.TapeEntry>?,
    query: String,
    selection: Set<Long>?,
    onSelect: (com.blacklaunch.intrivo.tally.data.TapeEntry) -> Unit,
    onCloseSelection: () -> Unit,
    onCopySelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onEntryMenu: (com.blacklaunch.intrivo.tally.data.TapeEntry) -> Unit,
    onDeleteEntry: (com.blacklaunch.intrivo.tally.data.TapeEntry) -> Unit,
    onCopyDay: (List<com.blacklaunch.intrivo.tally.data.TapeEntry>) -> Unit,
    onSave: () -> Unit,
) {
    val comma = decimalComma()
    val focus = LocalFocusManager.current
    val haptics = LocalHaptics.current
    val result = vm.palletResult
    val typing = androidx.compose.foundation.layout.WindowInsets.isImeVisible
    // Записані палети (з 0.9.9.1) — капсула над формою; дотик — уся історія на весь екран, «Назад» — знову форма.
    // Раніше історія ділила екран із формою й стискалась до одного рядка.
    var historyOpen by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    val showHistory = historyOpen || selection != null || query.isNotEmpty()
    androidx.activity.compose.BackHandler(enabled = historyOpen && selection == null) { historyOpen = false }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        if (!typing && !showHistory) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .pencilFrame(16.dp, seed = 23, alpha = 0.45f, frost = Oled.palette.frost)
                    .clickable { haptics.tap(); focus.clearFocus(); historyOpen = true }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlyphIcon(Glyph.Back, null, tint = Oled.TextSecondary, size = 18.dp, modifier = Modifier.rotate(180f))
                Text(stringResource(R.string.tl_pallet_history), color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
                Text(Display.number((tape?.size ?: 0).toString(), comma), color = Oled.TextSecondary, fontSize = 14.sp)
            }
        }
        if (!typing && showHistory) {
            TapeList(
                tape = tape,
                comma = comma,
                query = query,
                chains = false,
                emptyText = stringResource(R.string.tl_pallet_tape_empty),
                selection = selection,
                onTap = { e ->
                    if (selection != null) onSelect(e) else { haptics.tap(); focus.clearFocus(); vm.openPallet(e); historyOpen = false }
                },
                onLong = { if (selection == null) onEntryMenu(it) else onSelect(it) },
                onDelete = onDeleteEntry,
                onCopyDay = onCopyDay,
                modifier = Modifier.weight(1f),
            )
            if (selection == null) BackBar({ historyOpen = false })
        }
        if (selection != null) {
            val chosen = tape.orEmpty().filter { it.id in selection }
            val results = chosen.mapNotNull { it.palletResult() }
            fun n(v: Long) = Display.number(v.toString(), comma)
            SelectionBar(
                count = chosen.size,
                sum = stringResource(R.string.tl_pallet_sum, n(results.sumOf { it.totalPallets }), n(results.sumOf { it.boxes })),
                note = null,
                onClose = onCloseSelection,
                onCopy = onCopySelected,
                onInsert = null,
                onDelete = onDeleteSelected,
            )
            Spacer(Modifier.height(8.dp))
        } else if (!showHistory || typing) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (typing) Modifier.weight(1f).bouncyScroll() else Modifier)
                    .padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (typing) Spacer(Modifier.height(4.dp))
                PalletFields(
                    qty = vm.qty, onQty = vm::changeQty,
                    unitsPerBox = vm.unitsPerBox, onUnitsPerBox = vm::changeUnitsPerBox,
                    byRows = vm.byRows, onByRows = vm::changeByRows,
                    boxesPerPallet = vm.boxesPerPallet, onBoxesPerPallet = vm::changeBoxesPerPallet,
                    perRow = vm.perRow, onPerRow = vm::changePerRow,
                    rows = vm.rows, onRows = vm::changeRows,
                    comma = comma,
                )
                ResultBlock(result, comma)
                CuriousBlock(result, if (vm.byRows) vm.perRow.toLongOrNull() else null, comma)
                // Помічниця: що далі. Поки полів не вистачає — те, що треба вписати, вже написано вище.
                // Місце під підказку однакове в обох режимах і з результатом чи без — перемикач нічого не зсуває.
                if (Helper.on && !typing) {
                    val ready = stringResource(R.string.tl_tip_pallet_ready)
                    val rowsTip = stringResource(R.string.tl_tip_pallet_rows)
                    HelperTip(
                        when {
                            result != null -> ready
                            !vm.byRows -> rowsTip
                            else -> ""
                        },
                        reserve = listOf(ready, rowsTip),
                    )
                }
                EqualRow(Modifier.padding(top = 2.dp, bottom = 8.dp)) {
                    SheetButton(stringResource(R.string.clear), { focus.clearFocus(); vm.clearPallet() }, compact = true)
                    // Тьмяна «Записати» на дотик пояснює, чому (HELPER.md): через подію з причиною.
                    androidx.compose.foundation.layout.Box {
                        SheetButton(stringResource(R.string.tl_pallet_save), { focus.clearFocus(); onSave() }, tone = Tone.Confirm, enabled = result != null, compact = true, modifier = Modifier.fillMaxSize())
                        if (result == null) androidx.compose.foundation.layout.Box(
                            Modifier.matchParentSize().clickable(interactionSource = null, indication = null) { vm.savePallet() },
                        )
                    }
                }
            }
        }
    }
}

/**
 * Поля палет: кількість, одиниць у коробці, перемикач «коробок на палеті /
 * ряд × рядів» і відповідні поля. Перемикач нічого не зсуває (обидва варіанти однакової висоти).
 */
@Composable
fun PalletFields(
    qty: String, onQty: (String) -> Unit,
    unitsPerBox: String, onUnitsPerBox: (String) -> Unit,
    byRows: Boolean, onByRows: (Boolean) -> Unit,
    boxesPerPallet: String, onBoxesPerPallet: (String) -> Unit,
    perRow: String, onPerRow: (String) -> Unit,
    rows: String, onRows: (String) -> Unit,
    comma: Boolean,
    error: Boolean = false,
) {
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Кількість і одиниць у коробці — поруч: так поля, результат і стрічка вміщаються на одному екрані.
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Labeled(stringResource(R.string.tl_field_qty), Modifier.weight(1f)) {
                SheetTextField(
                    value = qty,
                    onValueChange = onQty,
                    placeholder = "0",
                    suffix = stringResource(R.string.unit_pcs),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                )
            }
            Labeled(stringResource(R.string.field_units_per_box), Modifier.weight(1f)) {
                SheetTextField(
                    value = unitsPerBox,
                    onValueChange = onUnitsPerBox,
                    placeholder = "0",
                    suffix = stringResource(R.string.unit_pcs),
                    error = error,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                )
            }
        }
        EqualRow {
            ChoiceChip(stringResource(R.string.mode_total), selected = !byRows) { onByRows(false) }
            ChoiceChip(stringResource(R.string.tl_mode_rows), selected = byRows) { onByRows(true) }
        }
        Box(Modifier.fillMaxWidth().height(104.dp)) {
            if (!byRows) {
                Labeled(stringResource(R.string.field_boxes_per_pallet)) {
                    SheetTextField(
                        value = boxesPerPallet,
                        onValueChange = onBoxesPerPallet,
                        placeholder = "0",
                        suffix = stringResource(R.string.unit_boxes),
                        error = error,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                    )
                }
            } else {
                Column {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Labeled(stringResource(R.string.field_per_row), Modifier.weight(1f)) {
                            SheetTextField(
                                value = perRow,
                                onValueChange = onPerRow,
                                placeholder = "0",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                                textAlign = TextAlign.Center,
                            )
                        }
                        Text("×", color = Oled.TextSecondary, fontSize = 22.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp))
                        Labeled(stringResource(R.string.field_rows), Modifier.weight(1f)) {
                            SheetTextField(
                                value = rows,
                                onValueChange = onRows,
                                placeholder = "0",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    val bpp = rowsTotal(perRow, rows)
                    FieldHint(
                        if (bpp != null) stringResource(R.string.rows_total, Display.number(bpp.toString(), comma)) else stringResource(R.string.tl_rows_hint),
                        Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

/** «у ряду × рядів» → коробок на палеті; null — не вписано. */
fun rowsTotal(perRow: String, rows: String): Long? {
    val r = perRow.toLongOrNull() ?: return null
    val n = rows.toLongOrNull() ?: return null
    return (r * n).takeIf { it in 1..com.blacklaunch.intrivo.tally.calc.Pallets.MAX }
}

@Composable
private fun Labeled(label: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier) {
        Text(label, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, bottom = 4.dp))
        content()
    }
}

/**
 * Результат — завжди того самого розміру (порожні значення — рисками), щоб нічого не стрибало, поки вписуєш.
 * Як у складі: палет разом, повні (по скільки одиниць і коробок), неповна (одиниць = коробок + розсипом).
 */
@Composable
internal fun ResultBlock(r: PalletResult?, comma: Boolean) {
    fun n(v: Long) = Display.number(v.toString(), comma)
    val dash = "—"
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .pencilFrame(20.dp, seed = 61, alpha = 0.7f, frost = Oled.palette.frost)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.res_total), color = Oled.TextPrimary, fontSize = 20.sp, modifier = Modifier.weight(1f))
            Text(r?.let { n(it.totalPallets) } ?: dash, color = Oled.TextPrimary, fontSize = 44.sp)
        }
        ResultLine(
            stringResource(R.string.res_full),
            r?.let { n(it.fullPallets) } ?: dash,
            r?.takeIf { it.fullPallets > 0 }?.let { stringResource(R.string.res_full_each, n(it.unitsPerFullPallet), n(it.boxesPerPallet)) },
        )
        ResultLine(
            stringResource(R.string.res_partial),
            r?.let { if (it.hasPartial) "1" else stringResource(R.string.res_none) } ?: dash,
            r?.takeIf { it.hasPartial }?.let { partialText(it, ::n) },
        )
        if (r == null) FieldHint(stringResource(R.string.res_empty))
    }
}

/**
 * «Цікаве» — дрібно, під головним, щоб не перебивало: коробок разом, наскільки заповнена неповна палета, а якщо
 * рахували рядами — скільки повних рядів на неповній. Рядки є завжди (рисками), тож нічого не стрибає.
 */
@Composable
internal fun CuriousBlock(r: PalletResult?, perRow: Long?, comma: Boolean) {
    fun n(v: Long) = Display.number(v.toString(), comma)
    val dash = "—"
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SmallLine(
            stringResource(R.string.res_boxes),
            r?.let { n(it.boxes) + if (it.looseUnits > 0) "  ·  " + stringResource(R.string.res_loose_n, n(it.looseUnits)) else "" } ?: dash,
        )
        SmallLine(
            stringResource(R.string.res_fill),
            r?.let { if (it.hasPartial) "${(it.partialUnits * 100 / it.unitsPerFullPallet).coerceIn(1, 99)} %" else stringResource(R.string.res_none) } ?: dash,
        )
        if (perRow != null && perRow > 0) SmallLine(
            stringResource(R.string.res_partial_rows),
            r?.takeIf { it.hasPartial }?.let { stringResource(R.string.res_rows_value, n(it.partialBoxes / perRow), n(it.partialBoxes % perRow)) } ?: dash,
        )
    }
}

@Composable
private fun SmallLine(title: String, value: String) {
    Row {
        Text(title, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(value, color = Oled.TextPrimary.copy(alpha = 0.8f), fontSize = 14.sp)
    }
}

@Composable
private fun partialText(r: PalletResult, n: (Long) -> String): String {
    val parts = buildList {
        if (r.partialBoxes > 0) add(stringResource(R.string.res_boxes_n, n(r.partialBoxes)))
        if (r.looseUnits > 0) add(stringResource(R.string.res_loose_n, n(r.looseUnits)))
    }
    return stringResource(R.string.res_partial_units, n(r.partialUnits), parts.joinToString(" + "))
}

@Composable
private fun ResultLine(title: String, value: String, detail: String?) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Oled.TextSecondary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            Text(value, color = Oled.TextPrimary, fontSize = 20.sp)
        }
        // Пояснення — сталої висоти (рядок є завжди, навіть порожній).
        Text(detail.orEmpty(), color = Oled.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().alpha(if (detail == null) 0f else 1f))
    }
}
