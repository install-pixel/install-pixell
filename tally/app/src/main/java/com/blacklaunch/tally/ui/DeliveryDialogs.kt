package com.blacklaunch.tally.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import com.blacklaunch.tally.R
import com.blacklaunch.tally.calc.Display
import com.blacklaunch.tally.calc.Pallets
import com.blacklaunch.tally.calc.pallets
import com.blacklaunch.tally.data.Advice
import com.blacklaunch.tally.data.AdviceLine
import com.blacklaunch.tally.data.AdvicePhoto
import com.blacklaunch.tally.ui.theme.Oled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun digits(v: String, max: Int = 8) = v.filter { it.isDigit() }.trimStart('0').take(max)

/**
 * Рядок преадвайсу: виправити те, що камера прочитала не так (SKU, кількість, упаковка), подивитись палети й вагу,
 * вписати прийняте (мікс: «+40», «+50» — показує, скільки бракує). «Готово» зберігає виправлення.
 */
@Composable
fun LineDialog(
    line: AdviceLine,
    kg: Double?,
    onDismiss: () -> Unit,
    onSave: (AdviceLine) -> Unit,
    onAddReceived: (AdviceLine, Long) -> Unit,
    onOpenPallets: (AdviceLine) -> Unit,
    onDelete: (AdviceLine) -> Unit,
) {
    val comma = decimalComma()
    val focus = LocalFocusManager.current
    var sku by remember { mutableStateOf(line.sku) }
    var qty by remember { mutableStateOf(line.qty.takeIf { it > 0 }?.toString().orEmpty()) }
    var upb by remember { mutableStateOf(line.unitsPerBox.takeIf { it > 0 }?.toString().orEmpty()) }
    var bpp by remember { mutableStateOf(line.boxesPerPallet.takeIf { it > 0 }?.toString().orEmpty()) }
    var received by remember(line.received) { mutableStateOf(line.received) }
    var add by remember { mutableStateOf("") }
    fun draft() = line.copy(
        sku = sku.trim(),
        qty = qty.toLongOrNull() ?: 0,
        unitsPerBox = upb.toLongOrNull() ?: 0,
        boxesPerPallet = bpp.toLongOrNull() ?: 0,
        received = received,
    )
    val d = draft()
    SheetDialog(
        onDismissRequest = onDismiss,
        title = if (d.sku.isNotEmpty()) stringResource(R.string.line_title_sku, d.sku) else stringResource(R.string.line_title),
        buttons = {
            SheetButton(stringResource(R.string.help_back), onDismiss)
            SheetButton(stringResource(R.string.done), { onSave(draft()) }, tone = Tone.Confirm)
        },
    ) {
        Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (line.description.isNotEmpty()) Text(line.description, color = Oled.TextSecondary, fontSize = 14.sp)
            FieldLabel(stringResource(R.string.field_sku))
            SheetTextField(sku, { sku = it.filter { c -> !c.isWhitespace() }.take(20) }, "—", keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next))
            FieldLabel(stringResource(R.string.field_qty))
            SheetTextField(qty, { qty = digits(it) }, "0", suffix = stringResource(R.string.unit_pcs), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    FieldLabel(stringResource(R.string.field_units_per_box))
                    SheetTextField(upb, { upb = digits(it) }, "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
                }
                Column(Modifier.weight(1f)) {
                    FieldLabel(stringResource(R.string.field_boxes_per_pallet))
                    SheetTextField(bpp, { bpp = digits(it) }, "0", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }))
                }
            }
            if (line.eachesPerPallet > 0 && d.unitsPerBox * d.boxesPerPallet != line.eachesPerPallet) {
                FieldHint(stringResource(R.string.line_mismatch, Display.number(line.eachesPerPallet.toString(), comma)))
            }
            if (d.unitsPerBox == Pallets.PLACEHOLDER || d.boxesPerPallet == Pallets.PLACEHOLDER) FieldHint(stringResource(R.string.config_placeholder))
            // Що виходить — одним рядком.
            val r = d.pallets()
            Text(
                r?.let { palletSummary(it, comma) } ?: stringResource(R.string.res_empty),
                color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp),
            )
            kg?.let { Text(stringResource(R.string.kg_approx, kgText(it, comma)), color = Oled.TextSecondary, fontSize = 14.sp) }

            // Прийнято (мікс).
            FieldLabel(stringResource(R.string.received_title))
            Text(
                if (d.received > 0) receivedText(d, comma) else stringResource(R.string.received_none),
                color = if (d.received > d.qty && d.qty > 0) Oled.Danger else Oled.TextPrimary, fontSize = 16.sp,
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetTextField(
                    add, { add = it.filter { c -> c.isDigit() || c == '-' }.take(9) }, stringResource(R.string.received_add_hint),
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        add.toLongOrNull()?.let { a -> onAddReceived(draft(), a); received = (received + a).coerceAtLeast(0) }
                        add = ""
                    }),
                )
                SheetButton(stringResource(R.string.received_add), {
                    add.toLongOrNull()?.let { a -> onAddReceived(draft(), a); received = (received + a).coerceAtLeast(0) }
                    add = ""
                    focus.clearFocus()
                }, enabled = add.toLongOrNull()?.let { it != 0L } == true)
            }
            MenuRow(Glyph.Pallet, stringResource(R.string.line_open_pallets), { onOpenPallets(draft()) })
            MenuRow(Glyph.Delete, stringResource(R.string.line_delete), { onDelete(line) }, tone = Tone.Danger)
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, color = Oled.TextSecondary, fontSize = 14.sp, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
}

/** «4 палети: 3 повні по 36 + неповна 6 кор.» */
@Composable
fun palletSummary(r: com.blacklaunch.tally.calc.PalletResult, comma: Boolean): String {
    fun n(v: Long) = Display.number(v.toString(), comma)
    val parts = buildList {
        if (r.fullPallets > 0) add(stringResource(R.string.sum_full, n(r.fullPallets), n(r.unitsPerFullPallet)))
        if (r.hasPartial) {
            val inside = buildList {
                if (r.partialBoxes > 0) add(stringResource(R.string.res_boxes_n, n(r.partialBoxes)))
                if (r.looseUnits > 0) add(stringResource(R.string.res_loose_n, n(r.looseUnits)))
            }.joinToString(" + ")
            add(stringResource(R.string.sum_partial, inside))
        }
    }
    return androidx.compose.ui.res.pluralStringResource(R.plurals.pallets_n, r.totalPallets.toInt(), n(r.totalPallets)) + ": " + parts.joinToString(" + ")
}

/** Меню преадвайсу (дотик до шапки картки). */
@Composable
fun AdviceMenu(advice: Advice, photos: Int, onDismiss: () -> Unit, onPhotos: () -> Unit, onAddLine: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    SheetDialog(
        onDismissRequest = onDismiss,
        title = if (advice.number.isEmpty()) stringResource(R.string.advice_no_number) else stringResource(R.string.advice_title, advice.number),
        menu = true,
    ) {
        if (photos > 0) MenuRow(Glyph.Photo, stringResource(R.string.advice_photos, photos), onPhotos)
        MenuRow(Glyph.Plus, stringResource(R.string.advice_add_line), onAddLine)
        MenuRow(Glyph.Edit, stringResource(R.string.advice_edit), onEdit)
        MenuRow(Glyph.Delete, stringResource(R.string.advice_delete), onDelete, tone = Tone.Danger)
    }
}

/** Номер і вага преадвайсу — вручну (коли камера не прочитала). */
@Composable
fun AdviceEditDialog(advice: Advice, onDismiss: () -> Unit, onDone: (String, Double?) -> Unit) {
    var number by remember { mutableStateOf(advice.number) }
    var kg by remember { mutableStateOf(advice.weightKg?.let { java.math.BigDecimal(it).stripTrailingZeros().toPlainString() }.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    fun done() = onDone(number, kg.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 })
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.advice_edit),
        buttons = {
            SheetButton(stringResource(R.string.help_back), onDismiss)
            SheetButton(stringResource(R.string.done), ::done, tone = Tone.Confirm)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldLabel(stringResource(R.string.field_advice_number))
            SheetTextField(number, { number = it.filter { c -> c.isLetterOrDigit() }.take(20) }, "4700410084", focusRequester = focus, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next))
            FieldLabel(stringResource(R.string.field_weight))
            SheetTextField(kg, { kg = it.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(10) }, "0", suffix = stringResource(R.string.unit_kg), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { done() }))
            WindowHint(stringResource(R.string.advice_edit_hint))
        }
    }
}

/** «⋯» доставки: фото з галереї, преадвайс вручну, закрити доставку. */
@Composable
fun DeliveryMenu(canClose: Boolean, onDismiss: () -> Unit, onGallery: () -> Unit, onManual: () -> Unit, onClose: () -> Unit) {
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.page_delivery), menu = true) {
        MenuRow(Glyph.Gallery, stringResource(R.string.delivery_gallery), onGallery)
        MenuRow(Glyph.Edit, stringResource(R.string.delivery_manual), onManual)
        if (canClose) MenuRow(Glyph.Save, stringResource(R.string.delivery_close), onClose)
    }
}

/** Коротке питання «так / ні». */
@Composable
fun ConfirmDialog(title: String, text: String, action: String, tone: Tone, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    SheetDialog(
        onDismissRequest = onDismiss,
        title = title,
        buttons = {
            SheetButton(stringResource(R.string.help_back), onDismiss)
            SheetButton(action, onConfirm, tone = tone)
        },
    ) {
        WindowHint(text)
    }
}

/**
 * Фото сторінок преадвайсу на весь екран: гортання між сторінками, щипок — збільшити, подвійний дотик — назад до
 * цілої сторінки. «Назад» — унизу праворуч, як на всіх екранах.
 */
@Composable
fun PhotoViewer(photos: List<AdvicePhoto>, onClose: () -> Unit) {
    BackHandler { onClose() }
    val pager = rememberPagerState { photos.size }
    Box(Modifier.fillMaxSize().background(Oled.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
            val path = photos[i].path
            val bitmap by produceState<android.graphics.Bitmap?>(null, path) {
                value = withContext(Dispatchers.IO) {
                    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(path, o)
                    var s = 1
                    while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= 2400) s *= 2
                    val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return@withContext null
                    val deg = runCatching {
                        when (android.media.ExifInterface(path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                    }.getOrDefault(0f)
                    if (deg == 0f) raw else android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, android.graphics.Matrix().apply { postRotate(deg) }, true)
                }
            }
            var scale by remember { mutableFloatStateOf(1f) }
            var offset by remember { mutableStateOf(Offset.Zero) }
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { scale = 1f; offset = Offset.Zero })
                    }
                    .pointerInput(Unit) {
                        // Щипок — двома пальцями; один палець гортає сторінки, поки фото не збільшене.
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                if (event.changes.count { it.pressed } >= 2 || scale > 1f) {
                                    scale = (scale * event.calculateZoom()).coerceIn(1f, 6f)
                                    offset = if (scale == 1f) Offset.Zero else offset + event.calculatePan()
                                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                bitmap?.let {
                    Image(
                        it.asImageBitmap(), null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                        },
                    )
                }
            }
        }
        if (photos.size > 1) Notice(
            stringResource(R.string.photo_page, pager.currentPage + 1, photos.size),
            modifier = Modifier.align(Alignment.TopCenter).then(Modifier.noticePlace()),
        )
        BackBar(onClose, Modifier.align(Alignment.BottomCenter).screenBottom())
    }
}
