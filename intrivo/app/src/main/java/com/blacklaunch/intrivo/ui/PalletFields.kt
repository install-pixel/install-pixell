package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Display
import com.blacklaunch.intrivo.calc.PalletResult
import com.blacklaunch.intrivo.ui.theme.Oled

/**
 * Поля палет — однакові в «Палетах» і на екрані SKU: кількість, одиниць у коробці, перемикач «коробок на палеті /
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
    readOnly: Boolean = false,
) {
    val focus = LocalFocusManager.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Labeled(stringResource(R.string.field_qty)) {
            SheetTextField(
                readOnly = readOnly,
                value = qty,
                onValueChange = onQty,
                placeholder = "0",
                suffix = stringResource(R.string.unit_pcs),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            )
        }
        Labeled(stringResource(R.string.field_units_per_box)) {
            SheetTextField(
                readOnly = readOnly,
                value = unitsPerBox,
                onValueChange = onUnitsPerBox,
                placeholder = "0",
                suffix = stringResource(R.string.unit_pcs),
                error = error,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            )
        }
        EqualRow {
            ChoiceChip(stringResource(R.string.mode_total), selected = !byRows) { onByRows(false) }
            ChoiceChip(stringResource(R.string.mode_rows), selected = byRows) { onByRows(true) }
        }
        Box(Modifier.fillMaxWidth().height(104.dp)) {
            if (!byRows) {
                Labeled(stringResource(R.string.field_boxes_per_pallet)) {
                    SheetTextField(
                        readOnly = readOnly,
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
                                readOnly = readOnly,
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
                                readOnly = readOnly,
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
                        if (bpp != null) stringResource(R.string.rows_total, Display.number(bpp.toString(), comma)) else stringResource(R.string.rows_hint),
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
    return (r * n).takeIf { it in 1..com.blacklaunch.intrivo.calc.Pallets.MAX }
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
internal fun ResultBlock(
    r: PalletResult?, comma: Boolean, tags: Boolean = false,
    /** SKU прийнято: справжні таги з прийомів («скільки × по скільки»), а не розрахунок. */
    received: List<com.blacklaunch.intrivo.codes.PalletGroup>? = null,
    unitsPerBox: Long = 0,
) {
    fun n(v: Long) = Display.number(v.toString(), comma)
    val dash = "—"
    if (tags) {
        val groups = received ?: r?.let { x ->
            listOf(
                com.blacklaunch.intrivo.codes.PalletGroup(x.fullPallets.toInt(), x.unitsPerFullPallet),
                com.blacklaunch.intrivo.codes.PalletGroup(if (x.hasPartial) 1 else 0, x.partialUnits),
            )
        }
        return TagsBlock(groups, if (received != null) unitsPerBox else r?.let { x -> if (x.boxesPerPallet > 0) x.unitsPerFullPallet / x.boxesPerPallet else 0 } ?: 0, ::n, received != null)
    }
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
internal fun CuriousBlock(r: PalletResult?, perRow: Long?, comma: Boolean, tags: Boolean = false) {
    fun n(v: Long) = Display.number(v.toString(), comma)
    val dash = "—"
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SmallLine(
            stringResource(R.string.res_boxes),
            r?.let { n(it.boxes) + if (it.looseUnits > 0) "  ·  " + stringResource(R.string.res_loose_n, n(it.looseUnits)) else "" } ?: dash,
        )
        if (!tags) SmallLine(
            stringResource(R.string.res_fill),
            r?.let { if (it.hasPartial) "${(it.partialUnits * 100 / it.unitsPerFullPallet).coerceIn(1, 99)} %" else stringResource(R.string.res_none) } ?: dash,
        )
        if (!tags && perRow != null && perRow > 0) SmallLine(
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

/**
 * Таги у формі прийому (з 0.9.9): таги — просто на різну кількість, без «повних / неповних». «36 тагів:
 * 35 × 66 од. (11 кор.), 1 × 33 од. (5 кор. + 3 од.)» — рахуємо коробками, приймаємо одиницями. Розрахунок — завжди два
 * рядки (рисками), тож нічого не стрибає; [received] — справжні таги з прийомів SKU, скільки їх є.
 */
@Composable
private fun TagsBlock(groups: List<com.blacklaunch.intrivo.codes.PalletGroup>?, unitsPerBox: Long, n: (Long) -> String, received: Boolean) {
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
            Text(stringResource(if (received) R.string.res_tags_received else R.string.res_tags), color = Oled.TextPrimary, fontSize = 20.sp, modifier = Modifier.weight(1f))
            Text(groups?.sumOf { it.pallets.toLong() }?.takeIf { it > 0 }?.let(n) ?: dash, color = Oled.TextPrimary, fontSize = 44.sp)
        }
        val rows = if (groups == null) listOf(null, null) else if (received) groups else groups.map { g -> g.takeIf { it.pallets > 0 } }
        rows.forEach { g ->
            TagLine(
                g?.let { stringResource(R.string.res_tag_line, n(it.pallets.toLong()), n(it.qty)) } ?: dash,
                g?.takeIf { unitsPerBox > 0 }?.let {
                    listOfNotNull(
                        (it.qty / unitsPerBox).takeIf { b -> b > 0 }?.let { b -> stringResource(R.string.res_boxes_n, n(b)) },
                        (it.qty % unitsPerBox).takeIf { u -> u > 0 }?.let { u -> stringResource(R.string.res_units_n, n(u)) },
                    ).joinToString(" + ")
                },
            )
        }
        if (groups == null) FieldHint(stringResource(R.string.res_empty))
    }
}
@Composable
private fun TagLine(text: String, boxes: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = Oled.TextPrimary, fontSize = 20.sp, modifier = Modifier.weight(1f))
        if (boxes != null) Text("($boxes)", color = Oled.TextSecondary, fontSize = 16.sp)
    }
}
