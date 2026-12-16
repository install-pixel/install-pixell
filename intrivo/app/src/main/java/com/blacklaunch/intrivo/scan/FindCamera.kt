package com.blacklaunch.intrivo.scan

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import androidx.activity.compose.BackHandler
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.ui.BackBar
import com.blacklaunch.intrivo.ui.Glyph
import com.blacklaunch.intrivo.ui.GlyphIcon
import com.blacklaunch.intrivo.ui.LocalHaptics
import com.blacklaunch.intrivo.ui.Notice
import com.blacklaunch.intrivo.ui.RoundButton
import com.blacklaunch.intrivo.ui.SelectedInk
import com.blacklaunch.intrivo.ui.SheetButton
import com.blacklaunch.intrivo.ui.SheetInk
import com.blacklaunch.intrivo.ui.SheetTextField
import com.blacklaunch.intrivo.ui.Tone
import com.blacklaunch.intrivo.ui.bouncyScroll
import com.blacklaunch.intrivo.ui.noticePlace
import com.blacklaunch.intrivo.ui.outline
import com.blacklaunch.intrivo.ui.pencilFrame
import com.blacklaunch.intrivo.ui.screenBottom
import com.blacklaunch.intrivo.ui.screenTop
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Слово з фото і де воно (у пікселях фото). */
private data class FoundWord(val text: String, val box: Rect)

/** Рядок тексту з фото — словами (кожне можна вибрати окремо). */
private data class FoundLine(val words: List<FoundWord>) {
    val text get() = words.joinToString(" ") { it.text }
}

/**
 * Пошук SKU на коробці (як в EdgeGlyph):
 * - [barcode] = true: наводиш на штрихкод — щойно він у рамці, значення йде в пошук;
 * - [barcode] = false: фото → ML Kit знаходить тексти (довші за 5 символів) → торкаєшся потрібних цифр (або ведеш
 *   пальцем по кількох) → «Готово». Вибране можна підправити.
 * Усе розпізнавання — на телефоні, без мережі.
 */
@Composable
fun FindCamera(barcode: Boolean, onResult: (String) -> Unit, onClose: () -> Unit, digitsOnly: Boolean = false) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    var torch by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Pair<Bitmap, List<FoundLine>>?>(null) }
    var delivered by remember { mutableStateOf(false) }
    var notFound by remember { mutableStateOf(false) }

    val scanner = remember { BarcodeScanning.getClient() }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val controller = remember { LifecycleCameraController(context) }
    val previewSize = remember { mutableStateOf(IntSize.Zero) }

    fun deliver(text: String) {
        if (delivered) return
        delivered = true
        haptics.longPress()
        onResult(text)
    }

    val live = found == null
    DisposableEffect(barcode, live) {
        if (!live) return@DisposableEffect onDispose { }
        val executor = ContextCompat.getMainExecutor(context)
        if (barcode) {
            controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            controller.setImageAnalysisAnalyzer(
                executor,
                MlKitAnalyzer(listOf(scanner), CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED, executor) { r ->
                    // Лише код у рамці: решту, що випадково в кадрі, пропускаємо.
                    val view = previewSize.value
                    val frame = scanFrame(view.width.toFloat(), view.height.toFloat())
                    val code = r.getValue(scanner)?.firstOrNull { b ->
                        val box = b.boundingBox
                        val inside = box == null || view.width == 0 || frame.contains(box.exactCenterX(), box.exactCenterY())
                        !b.rawValue.isNullOrBlank() && inside
                    }
                    if (code != null) deliver(code.rawValue!!.trim())
                },
            )
        } else {
            controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        }
        controller.bindToLifecycle(lifecycleOwner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            controller.unbind()
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            scanner.close()
            recognizer.close()
        }
    }
    LaunchedEffect(torch, live) { if (live) runCatching { controller.enableTorch(torch) } }
    LaunchedEffect(notFound) { if (notFound) { kotlinx.coroutines.delay(2200); notFound = false } }

    suspend fun recognize(bitmap: Bitmap) {
        val lines = withContext(Dispatchers.Default) {
            val text = suspendCancellableCoroutine<com.google.mlkit.vision.text.Text?> { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resume(null) }
            }
            val all = text?.textBlocks.orEmpty().flatMap { it.lines }.mapNotNull { line ->
                val words = line.elements.mapNotNull { e -> e.boundingBox?.let { FoundWord(e.text.trim(), it) } }
                    .filter { if (digitsOnly) TextPick.number(it.text) else it.text.isNotEmpty() }
                if (words.isEmpty()) null else FoundLine(words)
            }
            // SKU / PA — лише числа: решту напису на товарі не показуємо (з 0.8).
            if (digitsOnly) all.distinctBy { it.text } else TextPick.filter(all) { it.text }
        }
        working = false
        if (lines.isEmpty()) {
            haptics.reject()
            notFound = true
        } else found = bitmap to lines
    }

    fun takePhoto() {
        if (working) return
        working = true
        haptics.tap()
        controller.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    val bitmap = image.use { it.toUprightBitmap() }
                    scope.launch { recognize(bitmap) }
                }

                override fun onError(exception: ImageCaptureException) {
                    working = false
                    haptics.reject()
                }
            },
        )
    }

    val picked = found
    BackHandler { if (picked != null) found = null else onClose() }

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (picked == null) {
            AndroidView(
                factory = { ctx -> PreviewView(ctx).apply { setBackgroundColor(android.graphics.Color.TRANSPARENT); this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
                modifier = Modifier.fillMaxSize().onSizeChanged { previewSize.value = it },
            )
            if (barcode) ScanFrame()
            Notice(
                stringResource(
                    when {
                        notFound -> R.string.text_not_found
                        working -> R.string.reading
                        barcode -> R.string.find_barcode_hint
                        else -> R.string.find_text_hint
                    },
                ),
                modifier = Modifier.align(Alignment.TopCenter).then(Modifier.noticePlace()),
            )
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().screenBottom()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f))
                    Box(Modifier.weight(1.4f), contentAlignment = Alignment.Center) {
                        if (!barcode) RoundButton(Glyph.Shutter, stringResource(R.string.camera_shoot), ::takePhoto, enabled = !working, size = 76.dp)
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        RoundButton(Glyph.Flash, stringResource(R.string.flashlight), { torch = !torch }, ink = if (torch) SelectedInk else SheetInk, size = 52.dp)
                    }
                }
                BackBar(onClose)
            }
        } else {
            FoundTextView(picked.first, picked.second, onPick = ::deliver, onRetake = { found = null })
        }
    }
}

/** Видошукач, як в EdgeGlyph: усе довкола рамки — тло теми (видно лише те, що зчитується), рамка — скляною гранню. */
@Composable
private fun ScanFrame() {
    Canvas(Modifier.fillMaxSize()) {
        val f = scanFrame(size.width, size.height)
        val r = 28.dp.toPx()
        val hole = androidx.compose.ui.graphics.Path().apply {
            fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            addRect(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
            addRoundRect(androidx.compose.ui.geometry.RoundRect(f.left, f.top, f.right, f.bottom, androidx.compose.ui.geometry.CornerRadius(r)))
        }
        drawPath(hole, Oled.Black)
        drawRoundRect(Oled.GlintBright, Offset(f.left, f.top), Size(f.width(), f.height()), androidx.compose.ui.geometry.CornerRadius(r), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
    }
}

/** Рамка для штрихкоду — широка (лінійні коди довгі). Код зараховується, якщо його центр усередині. */
private fun scanFrame(w: Float, h: Float): android.graphics.RectF {
    val fw = w * 0.84f
    val fh = minOf(h * 0.3f, fw * 0.6f)
    val left = (w - fw) / 2f
    val top = (h - fh) / 2f
    return android.graphics.RectF(left, top, left + fw, top + fh)
}

/**
 * Фото з усіма знайденими словами. Торкнись слова — вибрати/зняти; затисни й веди — вибрати кілька поспіль.
 * Нижче — той самий текст рядками («таблички» і квадратик «весь рядок»). Що вибрано — у полі, можна підправити.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FoundTextView(bitmap: Bitmap, found: List<FoundLine>, onPick: (String) -> Unit, onRetake: () -> Unit) {
    val haptics = LocalHaptics.current
    var selected by remember(found) { mutableStateOf<Set<WordRef>>(emptySet()) }
    val words = found.map { line -> line.words.map { it.text } }
    val joined = TextPick.join(words, selected)
    var edited by remember(found) { mutableStateOf<String?>(null) }
    var lastJoined by remember(found) { mutableStateOf(joined) }
    if (joined != lastJoined) {
        lastJoined = joined
        edited = null
    }
    val chosen = (edited ?: joined).trim()

    fun toggle(ref: WordRef) {
        haptics.tap()
        selected = if (ref in selected) selected - ref else selected + ref
    }

    val order = remember(found) { found.flatMapIndexed { li, line -> line.words.indices.map { WordRef(li, it) } } }
    val drag = remember(found) { RangeDrag(order) }
    fun startRange(ref: WordRef?) {
        if (ref == null) return
        haptics.longPress()
        selected = drag.start(ref, selected)
    }
    fun moveRange(ref: WordRef?) {
        val next = drag.move(ref) ?: return
        if (next != selected) {
            haptics.tick()
            selected = next
        }
    }
    val chipBounds = remember(found) { HashMap<WordRef, androidx.compose.ui.geometry.Rect>() }
    var listOrigin by remember(found) { mutableStateOf(Offset.Zero) }

    Column(Modifier.fillMaxSize().screenTop().screenBottom().imePadding().padding(16.dp)) {
        Text(stringResource(R.string.text_pick), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(bottom = 10.dp))
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val scale = minOf(boxW / bw, boxH / bh)
            val offX = (boxW - bw * scale) / 2f
            val offY = (boxH - bh * scale) / 2f
            val padPx = with(density) { 6.dp.toPx() }
            fun hit(p: Offset): WordRef? {
                found.forEachIndexed { li, line ->
                    line.words.forEachIndexed { wi, w ->
                        val r = w.box
                        if (p.x >= offX + r.left * scale - padPx && p.x <= offX + r.right * scale + padPx &&
                            p.y >= offY + r.top * scale - padPx && p.y <= offY + r.bottom * scale + padPx
                        ) return WordRef(li, wi)
                    }
                }
                return null
            }
            Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(found) { detectTapGestures { tap -> hit(tap)?.let(::toggle) } }
                    .pointerInput(found) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { p -> startRange(hit(p)) },
                            onDrag = { change, _ -> moveRange(hit(change.position)) },
                            onDragEnd = { drag.end() },
                            onDragCancel = { drag.end() },
                        )
                    },
            ) {
                found.forEachIndexed { li, line ->
                    line.words.forEachIndexed { wi, w ->
                        val on = WordRef(li, wi) in selected
                        val r = w.box
                        val pad = 2.dp.toPx()
                        val ww = r.width() * scale + 2 * pad
                        val hh = r.height() * scale + 2 * pad
                        translate(offX + r.left * scale - pad, offY + r.top * scale - pad) {
                            drawRect(if (on) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.2f), size = Size(ww, hh))
                            outline(Offset.Zero, Size(ww, hh), 4.dp.toPx(), li * 31 + wi, if (on) SelectedInk else SheetInk.copy(alpha = 0.6f), (if (on) 2.4 else 1.4).dp.toPx())
                        }
                    }
                }
            }
        }
        fun chipAt(p: Offset): WordRef? {
            val abs = p + listOrigin
            return chipBounds.entries.firstOrNull { it.value.inflate(4f).contains(abs) }?.key
        }
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 200.dp)
                .padding(top = 10.dp)
                .bouncyScroll()
                .onGloballyPositioned { listOrigin = it.positionInRoot() }
                .pointerInput(found) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { p -> startRange(chipAt(p)) },
                        onDrag = { change, _ ->
                            change.consume()
                            moveRange(chipAt(change.position))
                        },
                        onDragEnd = { drag.end() },
                        onDragCancel = { drag.end() },
                    )
                },
        ) {
            for (li in found.indices) {
                val line = found[li]
                val all = line.words.indices.all { WordRef(li, it) in selected }
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier
                            .padding(top = 2.dp)
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .pencilFrame(8.dp, seed = li + 70, alpha = if (all) 0.9f else 0.5f, ink = if (all) SelectedInk else SheetInk)
                            .clickable {
                                haptics.tap()
                                val refs = line.words.indices.map { WordRef(li, it) }.toSet()
                                selected = if (all) selected - refs else selected + refs
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (all) GlyphIcon(Glyph.Save, stringResource(R.string.text_line_all), tint = SelectedInk, size = 20.dp)
                    }
                    androidx.compose.foundation.layout.FlowRow(
                        Modifier.weight(1f).padding(start = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        line.words.forEachIndexed { wi, w ->
                            val on = WordRef(li, wi) in selected
                            Text(
                                w.text,
                                color = if (on) Oled.TextPrimary else Oled.TextSecondary,
                                fontSize = 17.sp,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (on) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                                    .pencilFrame(10.dp, seed = li * 13 + wi, alpha = if (on) 0.9f else 0.3f, ink = if (on) SelectedInk else SheetInk)
                                    .onGloballyPositioned { chipBounds[WordRef(li, wi)] = androidx.compose.ui.geometry.Rect(it.positionInRoot(), it.size.toSize()) }
                                    .clickable { toggle(WordRef(li, wi)) }
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }
        SheetTextField(
            value = edited ?: joined,
            onValueChange = { edited = it },
            placeholder = stringResource(R.string.text_pick_none),
            modifier = Modifier.padding(top = 10.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SheetButton(stringResource(R.string.clear), { selected = emptySet(); edited = null }, enabled = selected.isNotEmpty() || !edited.isNullOrEmpty(), compact = true, modifier = Modifier.weight(1f))
            SheetButton(stringResource(R.string.done), { onPick(chosen) }, tone = Tone.Confirm, enabled = chosen.isNotEmpty(), compact = true, modifier = Modifier.weight(1f))
        }
        BackBar(onRetake)
    }
}

/** Кадр з камери — повернутий так, як тримали телефон. */
private fun ImageProxy.toUprightBitmap(): Bitmap {
    val raw = toBitmap()
    val degrees = imageInfo.rotationDegrees
    if (degrees == 0) return raw
    val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, Matrix().apply { postRotate(degrees.toFloat()) }, true)
    if (rotated != raw) raw.recycle()
    return rotated
}
