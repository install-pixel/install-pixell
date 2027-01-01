package com.blacklaunch.qrcodes.scan

import com.blacklaunch.qrcodes.ui.screenTop
import com.blacklaunch.qrcodes.ui.screenBottom
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.blacklaunch.qrcodes.ui.theme.bodyClickable
import com.blacklaunch.qrcodes.ui.theme.rowClickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.rememberScrollState
import com.blacklaunch.qrcodes.ui.bouncyScroll
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.layout.onGloballyPositioned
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.qr.CodeFormat
import com.blacklaunch.qrcodes.ui.Glyph
import com.blacklaunch.qrcodes.ui.LocalHaptics
import com.blacklaunch.qrcodes.ui.RoundButton
import com.blacklaunch.qrcodes.ui.SheetButton
import com.blacklaunch.qrcodes.ui.SheetInk
import com.blacklaunch.qrcodes.ui.pencilFrame
import com.blacklaunch.qrcodes.ui.noticePlace
import com.blacklaunch.qrcodes.ui.outline
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.pageBackground
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/** Рядок тексту, знайдений на фото, і де він (у пікселях фото). */
data class FoundWord(val text: String, val box: Rect)

/** Рядок тексту з фото — словами (кожне можна вибрати окремо). */
data class FoundLine(val words: List<FoundWord>) {
    val text get() = words.joinToString(" ") { it.text }
}

/** Код, знайдений на фото: зміст, вид і де він (у пікселях фото). */
data class FoundCode(val text: String, val kind: com.blacklaunch.qrcodes.qr.CodeKind, val box: Rect)

private sealed interface PhotoState {
    data object Live : PhotoState
    data object Working : PhotoState
    data class Done(val bitmap: Bitmap, val found: List<FoundLine>) : PhotoState

    /** Кілька кодів на одному фото — вибрати потрібні просто на знімку. */
    data class Codes(val bitmap: Bitmap, val codes: List<FoundCode>) : PhotoState
}

/** Що стало з кодом, який запропонували збирачеві «QR для друку»: чужий, узято, усе зібрано. */
enum class PartTaken { No, Taken, Done }

/**
 * Камера на весь екран.
 * - [scanQr] = true: наводиш на QR-код (чи штрихкод) — його зміст одразу повертається в генератор, і на екрані
 *   з'являється дубль коду.
 * - [scanQr] = false: фото → ML Kit знаходить тексти (лише довші за 5 символів) → торкаєшся потрібного → він
 *   іде в поле, де його можна підправити.
 * Усе розпізнавання — на телефоні, без мережі.
 */
@Composable
fun CameraScreen(
    scanQr: Boolean,
    /** Своя підказка замість звичайної (напр. «наведи на QR на іншому телефоні»). */
    hint: String? = null,
    /** Велике віконце, як для фото: для коду — лише «QR на папері» (густий і великий). Звичайний код — менший квадрат. */
    wide: Boolean = !scanQr,
    /** Усі підказки, що можуть змінити одна одну: місце — одразу під найвищу, рамка не рухається. */
    hints: List<String> = emptyList(),
    onResult: (String, com.blacklaunch.qrcodes.qr.CodeKind?) -> Unit,
    onClose: () -> Unit,
    onMessage: (String) -> Unit,
    /** На фото з галереї кілька різних кодів — усі (зміст і вид); null — береться один, як раніше. */
    onMany: ((List<Pair<String, com.blacklaunch.qrcodes.qr.CodeKind?>>) -> Unit)? = null,
    /** Частини «QR для друку»: кожен код спершу сюди. Своє — збирається, камера працює далі, доки не [PartTaken.Done]. */
    onPart: (String) -> PartTaken = { PartTaken.No },
) {
    val part by rememberUpdatedState(onPart)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHaptics.current
    val scope = rememberCoroutineScope()
    val result by rememberUpdatedState(onResult)
    var torch by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<PhotoState>(PhotoState.Live) }
    var delivered by remember { mutableStateOf(false) }
    val notFoundQr = stringResource(R.string.scan_not_found)
    val notFoundText = stringResource(R.string.text_not_found)

    val scanner: BarcodeScanner = remember { BarcodeScanning.getClient() }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val controller = remember {
        LifecycleCameraController(context).apply {
            // Типові 640×480 читають лише рідкі коди; густий QR з паперу потребує більшого кадру (замір — PaperSheet).
            imageAnalysisResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(android.util.Size(1600, 1200), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .build()
            imageCaptureResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy(android.util.Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER))
                .build()
        }
    }

    /** [format] — що зісканували (QR чи лінійний штрихкод), щоб дубль був таким самим; null — текст із фото. */
    fun deliver(text: String, format: com.blacklaunch.qrcodes.qr.CodeKind? = null) {
        if (delivered) return
        delivered = true
        haptics.longPress()
        result(text, format)
    }

    /** Чи були серед [texts] частини «QR для друку». */
    fun takeParts(texts: List<String?>): Boolean {
        var mine = false
        for (t in texts) {
            if (delivered) return true
            when (if (t == null) PartTaken.No else part(t)) {
                PartTaken.No -> Unit
                PartTaken.Taken -> mine = true
                PartTaken.Done -> { delivered = true; mine = true }
            }
        }
        return mine
    }

    // Поля між краєм картинки й рамкою — частками її ширини й висоти. Одна рамка і для живого сканування, і для знімка.
    val frameInset = remember { mutableStateOf(Offset.Zero) }
    val previewSize = remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // Поки відкритий вибір фото з галереї — камера вимкнена (не працює даремно й не видно під вікном вибору).
    var picking by remember { mutableStateOf(false) }
    DisposableEffect(scanQr, picking) {
        if (picking) return@DisposableEffect onDispose { }
        val executor = ContextCompat.getMainExecutor(context)
        if (scanQr) {
            // Код у рамці — одразу; кнопка-затвор — знімок, на якому видно всі коди (вибрати кілька).
            controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS or CameraController.IMAGE_CAPTURE)
            controller.setImageAnalysisAnalyzer(
                executor,
                MlKitAnalyzer(listOf(scanner), CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED, executor) { r ->
                    if (delivered) return@MlKitAnalyzer
                    // Лише те, що в рамці (координати — у пікселях картинки на екрані): решту, що випадково в кадрі, пропускаємо.
                    val all = r.getValue(scanner).orEmpty().filter { !it.rawValue.isNullOrEmpty() }
                    val inside = inFrame(all.map { b -> b.boundingBox?.let { Offset(it.exactCenterX(), it.exactCenterY()) } }, previewSize.value, frameInset.value)
                        .map { all[it] }
                    if (takeParts(inside.map { it.rawValue })) return@MlKitAnalyzer
                    val found = inside.firstOrNull()
                    if (found != null) deliver(found.rawValue!!, found.codeFormat())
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
    LaunchedEffect(torch) { controller.enableTorch(torch) }

    /** Усі коди на фото (різні, без повторів): нічого — повідомлення, один — одразу, кілька — вибір на знімку. */
    suspend fun findCodes(bitmap: Bitmap) {
        photo = PhotoState.Working
        val codes = withContext(Dispatchers.Default) {
            suspendCancellableCoroutine<List<FoundCode>> { cont ->
                scanner.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { list ->
                        cont.resume(
                            list.filter { !it.rawValue.isNullOrEmpty() && it.boundingBox != null }.distinctBy { it.rawValue }
                                .map { FoundCode(it.rawValue!!, it.codeFormat(), it.boundingBox!!) },
                        )
                    }
                    .addOnFailureListener { cont.resume(emptyList()) }
            }
        }
        when {
            codes.isEmpty() -> {
                photo = PhotoState.Live
                onMessage(notFoundQr)
            }
            takeParts(codes.map { it.text }) -> photo = PhotoState.Live
            codes.size == 1 -> deliver(codes[0].text, codes[0].kind)
            else -> photo = PhotoState.Codes(bitmap, codes)
        }
    }

    suspend fun recognize(bitmap: Bitmap) {
        photo = PhotoState.Working
        val found = withContext(Dispatchers.Default) {
            val text = suspendCancellableCoroutine<com.google.mlkit.vision.text.Text?> { cont ->
                recognizer.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { cont.resume(it) }
                    .addOnFailureListener { cont.resume(null) }
            }
            val lines = text?.textBlocks.orEmpty().flatMap { block -> block.lines }.mapNotNull { line ->
                val words = line.elements.mapNotNull { e -> e.boundingBox?.let { FoundWord(e.text.trim(), it) } }.filter { it.text.isNotEmpty() }
                if (words.isEmpty()) null else FoundLine(words)
            }
            // Рядки, коротші за 6 символів, не показуємо — у довших можна вибрати й окремі слова.
            TextPick.filter(lines) { it.text }
        }
        if (found.isEmpty()) onMessage(notFoundText)
        photo = PhotoState.Done(bitmap, found)
    }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        picking = false
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            if (scanQr) {
                // Усі коди з фото: один — одразу, кілька — вибір просто на знімку.
                val bitmap = withContext(Dispatchers.IO) { loadBitmap(context, uri) }
                if (bitmap != null) findCodes(bitmap) else onMessage(notFoundQr)
            } else {
                val bitmap = withContext(Dispatchers.IO) { loadBitmap(context, uri) }
                if (bitmap != null) recognize(bitmap) else onMessage(notFoundText)
            }
        }
    }

    fun takePhoto() {
        photo = PhotoState.Working
        // Затвор натиснули раніше, ніж камера прокинулась (чи її забрала інша програма), — просто ще раз.
        runCatching { controller.takePicture(
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    // Рівно те, що в рамці (RULES.md, В9).
                    val bitmap = runCatching { image.use { it.toFramedBitmap(frameInset.value) } }.getOrNull()
                    if (bitmap == null) {
                        photo = PhotoState.Live
                        return
                    }
                    scope.launch { if (scanQr) findCodes(bitmap) else recognize(bitmap) }
                }

                override fun onError(exception: ImageCaptureException) {
                    photo = PhotoState.Live
                    onMessage(if (scanQr) notFoundQr else notFoundText)
                }
            },
        ) }.onFailure { photo = PhotoState.Live }
    }

    val done = photo as? PhotoState.Done
    val codesFound = photo as? PhotoState.Codes
    BackHandler { if (done != null || codesFound != null) photo = PhotoState.Live else onClose() }

    Box(Modifier.fillMaxSize().pageBackground()) {
        if (codesFound != null) {
            FoundCodesView(
                codesFound,
                single = onMany == null,
                onPick = { chosen ->
                    if (chosen.size == 1) {
                        deliver(chosen[0].text, chosen[0].kind)
                    } else if (onMany != null && !delivered) {
                        delivered = true
                        haptics.longPress()
                        onMany(chosen.map { it.text to it.kind })
                    }
                },
                onRetake = { photo = PhotoState.Live },
                onClose = onClose,
            )
        } else if (done == null) {
            CameraStage(
                wide = wide,
                hint = hint ?: stringResource(if (scanQr) R.string.scan_hint else R.string.photo_hint),
                hints = hints,
                busy = stringResource(if (scanQr) R.string.looking_for_code else R.string.recognizing),
                working = photo == PhotoState.Working,
                ready = photo == PhotoState.Live,
                torch = torch,
                onGallery = {
                    picking = true
                    pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onShutter = { takePhoto() },
                onTorch = { torch = !torch },
                onClose = onClose,
                onFrame = { frameInset.value = it },
            ) { place ->
                if (!picking) AndroidView(
                    factory = { ctx -> PreviewView(ctx).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
                    modifier = place.onSizeChanged { previewSize.value = it },
                )
            }
        } else {
            FoundTextView(
                done,
                many = onMany != null,
                onPick = { deliver(it) },
                onPickMany = { texts ->
                    if (onMany != null && !delivered) {
                        delivered = true
                        haptics.longPress()
                        onMany(texts.map { it to null })
                    }
                },
                onRetake = { photo = PhotoState.Live },
                onClose = onClose,
            )
        }
    }
}

/**
 * Екран камери без самої камери: [live] — її картинка (у тестах — намальована). Рамка всюди однакова, різний лише розмір:
 * [wide] — велике віконце між підказкою й кнопками (фото, папір), інакше — квадрат посередині (один код, легше влучити).
 */
@Composable
internal fun CameraStage(
    wide: Boolean,
    hint: String,
    hints: List<String>,
    busy: String,
    working: Boolean,
    ready: Boolean,
    torch: Boolean,
    onGallery: () -> Unit,
    onShutter: () -> Unit,
    onTorch: () -> Unit,
    onClose: () -> Unit,
    onFrame: (Offset) -> Unit,
    live: @Composable (Modifier) -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        if (!wide) androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = minOf(maxWidth, maxHeight) * SCAN_SIDE
            FramedView(Offset((maxWidth - side) / 2 / maxWidth, (maxHeight - side) / 2 / maxHeight), onFrame, Modifier.fillMaxSize(), live)
        }
        Column(Modifier.fillMaxSize()) {
            // Підказка — як усі сповіщення програми. Місце — під найвищу з можливих: рамка нижче не ворухнеться (RULES.md, С1).
            com.blacklaunch.qrcodes.ui.SteadyPlace(
                ghosts = {
                    (hints + hint + busy).forEach { com.blacklaunch.qrcodes.ui.Notice(it) }
                },
                modifier = Modifier.noticePlace(),
            ) { com.blacklaunch.qrcodes.ui.Notice(if (working) busy else hint) }
            if (!wide) Spacer(Modifier.weight(1f)) else PhotoFrame(onFrame, Modifier.weight(1f), live)
            // Кнопки — рівно по центру: затвор посередині (великий і виділений), з боків — галерея й ліхтарик;
            // нижче — «Назад» праворуч, як на всіх екранах.
            Column(Modifier.fillMaxWidth().screenBottom()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        RoundButton(Glyph.Gallery, stringResource(R.string.from_gallery), onGallery)
                    }
                    Box(Modifier.weight(1.4f), contentAlignment = Alignment.Center) {
                        ShutterButton(enabled = ready, onClick = onShutter)
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        RoundButton(Glyph.Flash, stringResource(R.string.flashlight), onTorch, ink = if (torch) com.blacklaunch.qrcodes.ui.SelectedInk else SheetInk)
                    }
                    Spacer(Modifier.weight(1f))
                }
                com.blacklaunch.qrcodes.ui.BackBar(onClose)
            }
        }
    }
}

/** Поле довкола рамки, на якому картинка тане в тло теми. */
private val FRAME_FADE = 18.dp

/** Сторона квадрата для одного коду — частка меншої сторони екрана. */
private const val SCAN_SIDE = 0.62f

/** Велике віконце. Картинка — 3:4, як кадр камери, тож нічого не ховається за краєм екрана. */
@Composable
private fun PhotoFrame(onFrame: (Offset) -> Unit, modifier: Modifier, live: @Composable (Modifier) -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        val w = minOf(maxWidth, maxHeight * 3f / 4f)
        val h = w * 4f / 3f
        FramedView(Offset(FRAME_FADE / w, FRAME_FADE / h), onFrame, Modifier.size(w, h), live)
    }
}

/**
 * Картинка камери з рамкою: що в ній, те читається й те буде на знімку. Межа — чітка світла лінія, за нею картинка м'яко
 * тане, далі — тло теми. [inset] — поля рамки частками ширини й висоти картинки.
 */
@Composable
private fun FramedView(inset: Offset, onFrame: (Offset) -> Unit, modifier: Modifier, live: @Composable (Modifier) -> Unit) {
    val page = Oled.palette.page
    androidx.compose.runtime.SideEffect { onFrame(inset) }
    Box(modifier) {
        live(Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize().testTag(PHOTO_FRAME_TAG)) {
            val f = frameIn(size, inset)
            val fade = FRAME_FADE.toPx() - 1f
            val r = 22.dp.toPx()
            fun around(grow: Float) = androidx.compose.ui.geometry.RoundRect(f.inflate(grow), androidx.compose.ui.geometry.CornerRadius(r + grow))
            // Танення — шарами тла, кожен далі від рамки: від третини одразу за межею до суцільного.
            var covered = 0f
            for (i in 0..FADE_STEPS) {
                val t = i / FADE_STEPS.toFloat()
                val want = 0.35f + 0.65f * t
                val ring = androidx.compose.ui.graphics.Path().apply {
                    fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
                    addRect(androidx.compose.ui.geometry.Rect(-1f, -1f, size.width + 1f, size.height + 1f))
                    addRoundRect(around(fade * t))
                }
                drawPath(ring, page.copy(alpha = (1f - (1f - want) / (1f - covered)).coerceIn(0f, 1f)))
                covered = want
            }
            // Межа — біла з темною обвідкою, як затвор: видно на будь-якій картинці й у будь-якій темі.
            val edge = androidx.compose.ui.graphics.Path().apply { addRoundRect(around(0f)) }
            drawPath(edge, Color.Black.copy(alpha = 0.6f), style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx()))
            drawPath(edge, Color.White.copy(alpha = 0.95f), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
    }
}

internal const val PHOTO_FRAME_TAG = "photoFrame"
private const val FADE_STEPS = 14

/** Де рамка на картинці розміром [size]. */
private fun frameIn(size: Size, inset: Offset) =
    androidx.compose.ui.geometry.Rect(size.width * inset.x, size.height * inset.y, size.width * (1 - inset.x), size.height * (1 - inset.y))

/** Номери кодів, чия середина ([centers]) у рамці: найближчий до її центру — перший. */
internal fun inFrame(centers: List<Offset?>, view: androidx.compose.ui.unit.IntSize, inset: Offset): List<Int> {
    val frame = frameIn(Size(view.width.toFloat(), view.height.toFloat()), inset)
    return centers.indices.filter { i -> centers[i]?.let(frame::contains) == true }.sortedBy { (centers[it]!! - frame.center).getDistanceSquared() }
}

/**
 * Що вирізати з кадру [width]×[height], щоб лишилось рівно те, що в рамці. [inset] — поля частками ширини й висоти, коли
 * телефон тримають прямо; кадр «лежачий» (телефон набік) — поля міняються місцями.
 */
internal fun frameCut(width: Int, height: Int, inset: Offset): androidx.compose.ui.unit.IntRect {
    val turned = width > height
    val x = (width * (if (turned) inset.y else inset.x)).toInt()
    val y = (height * (if (turned) inset.x else inset.y)).toInt()
    return androidx.compose.ui.unit.IntRect(x, y, width - x, height - y)
}

/** Великий затвор посередині — помітний: подвійне кільце й світле коло всередині (як у камері телефона). */
@Composable
private fun ShutterButton(enabled: Boolean, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    val description = stringResource(R.string.take_photo)
    Box(
        Modifier
            .size(80.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(enabled = enabled) { haptics.tap(); onClick() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // На живій картинці камери — завжди біле (як у камері телефона) з тонкою темною обвідкою: видно на будь-якому тлі
        // і в будь-якій темі.
        Canvas(Modifier.fillMaxSize().graphicsLayer { alpha = if (enabled) 1f else 0.5f }) {
            val r = size.minDimension / 2
            val ringW = 4.dp.toPx()
            drawCircle(Color.Black.copy(alpha = 0.35f), r - ringW / 2, style = androidx.compose.ui.graphics.drawscope.Stroke(ringW + 2.dp.toPx()))
            drawCircle(Color.White, r - ringW / 2 - 1.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(ringW))
            drawCircle(Color.Black.copy(alpha = 0.25f), r * 0.7f)
            drawCircle(Color.White.copy(alpha = 0.95f), r * 0.66f)
        }
    }
}

/**
 * Фото з усіма знайденими словами. Торкнись слова — вибрати/зняти; веди пальцем по словах — вибрати кілька поспіль.
 * Нижче — той самий текст рядками: слова-«таблички» і кнопка «весь рядок». Внизу — що вибрано, і «Готово»:
 * вибране йде в поле, де його ще можна підправити.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FoundTextView(
    state: PhotoState.Done,
    /** Можна зібрати з одного фото кілька кодів (кожен — зі свого шматка тексту). */
    many: Boolean,
    onPick: (String) -> Unit,
    onPickMany: (List<String>) -> Unit,
    onRetake: () -> Unit,
    onClose: () -> Unit,
) {
    val haptics = LocalHaptics.current
    // Уже зібрані коди з цього фото: вибрав слова → «+ Ще код» → вибираєш наступні.
    val tray = remember(state) { androidx.compose.runtime.mutableStateListOf<String>() }
    var selected by remember(state) { mutableStateOf<Set<WordRef>>(emptySet()) }
    val words = state.found.map { line -> line.words.map { it.text } }
    val joined = TextPick.join(words, selected)
    // Вибране можна підправити вручну (ML Kit інколи плутає літери). Змінили вибір слів — текст знову збирається зі слів.
    var edited by remember(state) { mutableStateOf<String?>(null) }
    var lastJoined by remember(state) { mutableStateOf(joined) }
    if (joined != lastJoined) {
        lastJoined = joined
        edited = null
    }
    val chosen = (edited ?: joined).trim()

    fun toggle(ref: WordRef) {
        haptics.tap()
        selected = if (ref in selected) selected - ref else selected + ref
    }

    // Затиснув слово й ведеш — вибирається (або знімається) все від першого слова до того, що під пальцем.
    val order = remember(state) { state.found.flatMapIndexed { li, line -> line.words.indices.map { WordRef(li, it) } } }
    val drag = remember(state) { RangeDrag(order) }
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
    // Де стоїть кожне слово-«табличка» у списку (для вибору пальцем і там).
    val chipBounds = remember(state) { HashMap<WordRef, androidx.compose.ui.geometry.Rect>() }
    var listOrigin by remember(state) { mutableStateOf(Offset.Zero) }

    Column(Modifier.fillMaxSize().screenTop().screenBottom().imePadding().padding(16.dp)) {
        Text(
            stringResource(if (state.found.isEmpty()) R.string.text_not_found else R.string.text_pick),
            color = Oled.TextPrimary,
            fontSize = 18.sp,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val bw = state.bitmap.width.toFloat()
            val bh = state.bitmap.height.toFloat()
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val scale = minOf(boxW / bw, boxH / bh)
            val offX = (boxW - bw * scale) / 2f
            val offY = (boxH - bh * scale) / 2f
            val padPx = with(density) { 6.dp.toPx() }
            fun hit(p: Offset): WordRef? {
                state.found.forEachIndexed { li, line ->
                    line.words.forEachIndexed { wi, w ->
                        val r = w.box
                        if (p.x >= offX + r.left * scale - padPx && p.x <= offX + r.right * scale + padPx &&
                            p.y >= offY + r.top * scale - padPx && p.y <= offY + r.bottom * scale + padPx
                        ) return WordRef(li, wi)
                    }
                }
                return null
            }
            Image(state.bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(state) { detectTapGestures { tap -> hit(tap)?.let(::toggle) } }
                    .pointerInput(state) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { p -> startRange(hit(p)) },
                            onDrag = { change, _ -> moveRange(hit(change.position)) },
                            onDragEnd = { drag.end() },
                            onDragCancel = { drag.end() },
                        )
                    },
            ) {
                state.found.forEachIndexed { li, line ->
                    line.words.forEachIndexed { wi, w ->
                        val on = WordRef(li, wi) in selected
                        val r = w.box
                        val pad = 2.dp.toPx()
                        val ww = r.width() * scale + 2 * pad
                        val hh = r.height() * scale + 2 * pad
                        translate(offX + r.left * scale - pad, offY + r.top * scale - pad) {
                            drawRect(if (on) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.2f), size = Size(ww, hh))
                            outline(Offset.Zero, Size(ww, hh), 4.dp.toPx(), li * 31 + wi, if (on) com.blacklaunch.qrcodes.ui.SelectedInk else SheetInk.copy(alpha = 0.6f), (if (on) 2.4 else 1.4).dp.toPx())
                        }
                    }
                }
            }
        }
        if (state.found.isNotEmpty()) {
            fun chipAt(p: Offset): WordRef? {
                val abs = p + listOrigin
                return chipBounds.entries.firstOrNull { it.value.inflate(4f).contains(abs) }?.key
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp)
                    .padding(top = 10.dp)
                    .bouncyScroll()
                    // Усередині прокрутки: після затискання тягнемо вибір, а не прокручуємо список.
                    .onGloballyPositioned { listOrigin = it.positionInRoot() }
                    .pointerInput(state) {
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
                for (li in state.found.indices) {
                    val line = state.found[li]
                    val all = line.words.indices.all { WordRef(li, it) in selected }
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                        // Позначка «весь рядок»: порожній квадратик — не вибрано, з галочкою — вибрано цілий рядок.
                        Box(
                            Modifier
                                .padding(top = 2.dp)
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .bodyClickable {
                                    haptics.tap()
                                    val refs = line.words.indices.map { WordRef(li, it) }.toSet()
                                    selected = if (all) selected - refs else selected + refs
                                }
                                .pencilFrame(8.dp, seed = li + 70, alpha = if (all) 0.9f else 0.5f, ink = if (all) com.blacklaunch.qrcodes.ui.SelectedInk else SheetInk),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (all) com.blacklaunch.qrcodes.ui.GlyphIcon(Glyph.Save, stringResource(R.string.text_line_all), tint = com.blacklaunch.qrcodes.ui.SelectedInk, size = 20.dp)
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
                                        .pencilFrame(10.dp, seed = li * 13 + wi, alpha = if (on) 0.9f else 0.3f, ink = if (on) com.blacklaunch.qrcodes.ui.SelectedInk else SheetInk)
                                        .onGloballyPositioned { chipBounds[WordRef(li, wi)] = androidx.compose.ui.geometry.Rect(it.positionInRoot(), it.size.toSize()) }
                                        .rowClickable { toggle(WordRef(li, wi)) }
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        // Що піде в код — можна торкнутись і підправити. Висота сталa (два рядки), щоб фото не стрибало.
        Box(Modifier.fillMaxWidth().padding(top = 10.dp).pencilFrame(14.dp, seed = 77, alpha = 0.5f).padding(horizontal = 14.dp, vertical = 10.dp)) {
            val value = edited ?: joined
            if (value.isEmpty()) {
                Text(stringResource(R.string.text_pick_none), color = Oled.TextSecondary, fontSize = 18.sp, minLines = 2, maxLines = 2)
            }
            com.blacklaunch.qrcodes.ui.SoftTextField(
                value = value,
                onValueChange = { edited = it },
                textStyle = androidx.compose.material3.LocalTextStyle.current.copy(color = Oled.TextPrimary, fontSize = 18.sp),
                minLines = 2,
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        // Зібрані коди (кілька з одного фото): кожен — табличкою, дотик — прибрати.
        if (many && tray.isNotEmpty()) {
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                tray.forEachIndexed { i, t ->
                    Text(
                        "${i + 1}. " + t.replace(Regex("\\s+"), " ") + "  ×",
                        color = Oled.TextPrimary, fontSize = 15.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 220.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .bodyClickable { haptics.tap(); tray.removeAt(i) }
                            .pencilFrame(10.dp, seed = 300 + i, alpha = 0.8f)
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }
        val total = tray.size + if (chosen.isNotEmpty()) 1 else 0
        // Кнопки сталими рядками (недоступна — притемнена): нічого не стрибає.
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SheetButton(stringResource(R.string.clear), { selected = emptySet(); edited = null }, enabled = selected.isNotEmpty() || !edited.isNullOrEmpty(), compact = true, modifier = Modifier.weight(1f))
            if (many) {
                // Вибране — окремим кодом у «кошик», і далі вибирати наступний шматок тексту.
                SheetButton(stringResource(R.string.text_add_code), {
                    haptics.tick()
                    tray.add(chosen)
                    selected = emptySet()
                    edited = null
                }, enabled = chosen.isNotEmpty() && tray.size < com.blacklaunch.qrcodes.qr.Batch.MAX, compact = true, modifier = Modifier.weight(1f))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SheetButton(
                if (tray.isEmpty()) stringResource(R.string.done) else stringResource(R.string.text_done_n, total),
                {
                    if (tray.isEmpty()) onPick(chosen) else onPickMany(tray.toList() + listOfNotNull(chosen.takeIf { it.isNotEmpty() }))
                },
                tone = com.blacklaunch.qrcodes.ui.Tone.Confirm,
                enabled = total > 0,
                compact = true,
                modifier = Modifier.weight(1f),
            )
        }
        // «Назад» — до камери (зняти ще раз).
        com.blacklaunch.qrcodes.ui.BackBar(onRetake)
    }
}

/**
 * Кілька кодів на одному фото: кожен обведений на знімку; дотик — поставити / зняти ✓ (спершу вибрані всі).
 * «Далі» — вибрані йдуть далі (один — одразу в поле, кілька — у нову папку). [single] — можна вибрати лише один.
 */
@Composable
private fun FoundCodesView(state: PhotoState.Codes, single: Boolean, onPick: (List<FoundCode>) -> Unit, onRetake: () -> Unit, onClose: () -> Unit) {
    val haptics = LocalHaptics.current
    var selected by remember(state) { mutableStateOf(if (single) emptySet() else state.codes.indices.toSet()) }
    fun toggle(i: Int) {
        haptics.tap()
        selected = when {
            single -> setOf(i)
            i in selected -> selected - i
            else -> selected + i
        }
    }
    Column(Modifier.fillMaxSize().screenTop().screenBottom().padding(16.dp)) {
        Text(
            stringResource(if (single) R.string.codes_pick_one else R.string.codes_pick, state.codes.size),
            color = Oled.TextPrimary,
            fontSize = 18.sp,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val bw = state.bitmap.width.toFloat()
            val bh = state.bitmap.height.toFloat()
            val density = LocalDensity.current
            val boxW = with(density) { maxWidth.toPx() }
            val boxH = with(density) { maxHeight.toPx() }
            val scale = minOf(boxW / bw, boxH / bh)
            val offX = (boxW - bw * scale) / 2f
            val offY = (boxH - bh * scale) / 2f
            val padPx = with(density) { 10.dp.toPx() }
            fun hit(p: Offset): Int? = state.codes.indices.firstOrNull { i ->
                val r = state.codes[i].box
                p.x >= offX + r.left * scale - padPx && p.x <= offX + r.right * scale + padPx &&
                    p.y >= offY + r.top * scale - padPx && p.y <= offY + r.bottom * scale + padPx
            }
            Image(state.bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            Canvas(Modifier.fillMaxSize().pointerInput(state) { detectTapGestures { tap -> hit(tap)?.let(::toggle) } }) {
                state.codes.forEachIndexed { i, c ->
                    val on = i in selected
                    val r = c.box
                    val pad = 4.dp.toPx()
                    val ww = r.width() * scale + 2 * pad
                    val hh = r.height() * scale + 2 * pad
                    translate(offX + r.left * scale - pad, offY + r.top * scale - pad) {
                        // Вибраний — яскрава рамка й ✓ у кутку; ні — тьмяна рамка й притемнення.
                        if (!on) drawRect(Color.Black.copy(alpha = 0.35f), size = Size(ww, hh))
                        outline(Offset.Zero, Size(ww, hh), 6.dp.toPx(), i * 37 + 11, if (on) com.blacklaunch.qrcodes.ui.SelectedInk else SheetInk.copy(alpha = 0.55f), (if (on) 3.0 else 1.6).dp.toPx())
                        if (on) {
                            val d = 22.dp.toPx()
                            drawCircle(Color.Black.copy(alpha = 0.6f), d / 2, Offset(ww - d / 2, d / 2))
                            val k = d / 24f
                            val tick = androidx.compose.ui.graphics.Path().apply {
                                moveTo(ww - d + 6f * k, 12.5f * k)
                                lineTo(ww - d + 10.5f * k, 17f * k)
                                lineTo(ww - d + 18f * k, 8f * k)
                            }
                            drawPath(tick, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                        }
                    }
                }
            }
        }
        com.blacklaunch.qrcodes.ui.WindowHint(stringResource(if (single) R.string.codes_pick_one_hint else R.string.codes_pick_hint))
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SheetButton(
                stringResource(R.string.codes_next, selected.size),
                { onPick(selected.sorted().map { state.codes[it] }) },
                tone = com.blacklaunch.qrcodes.ui.Tone.Confirm,
                enabled = selected.isNotEmpty(),
                compact = true,
                modifier = Modifier.weight(1f),
            )
        }
        // «Назад» — до камери (зняти ще раз), як скрізь — унизу праворуч.
        com.blacklaunch.qrcodes.ui.BackBar(onRetake)
    }
}

/** Відсканований вид — той самий для дубля (EAN-8 → EAN-8, Data Matrix → Data Matrix…). */
private fun com.google.mlkit.vision.barcode.common.Barcode.codeFormat(): com.blacklaunch.qrcodes.qr.CodeKind = when (format) {
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_CODE_128 -> com.blacklaunch.qrcodes.qr.CodeKind.CODE128
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_CODE_39 -> com.blacklaunch.qrcodes.qr.CodeKind.CODE39
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_CODE_93 -> com.blacklaunch.qrcodes.qr.CodeKind.CODE93
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_CODABAR -> com.blacklaunch.qrcodes.qr.CodeKind.CODABAR
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_13 -> com.blacklaunch.qrcodes.qr.CodeKind.EAN13
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_EAN_8 -> com.blacklaunch.qrcodes.qr.CodeKind.EAN8
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_ITF -> com.blacklaunch.qrcodes.qr.CodeKind.ITF
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_A -> com.blacklaunch.qrcodes.qr.CodeKind.UPCA
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_UPC_E -> com.blacklaunch.qrcodes.qr.CodeKind.UPCE
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_DATA_MATRIX -> com.blacklaunch.qrcodes.qr.CodeKind.DATA_MATRIX
    com.google.mlkit.vision.barcode.common.Barcode.FORMAT_AZTEC -> com.blacklaunch.qrcodes.qr.CodeKind.AZTEC
    else -> com.blacklaunch.qrcodes.qr.CodeKind.QR
}

/** Знімок, повернутий так, як тримали телефон: спершу те, що камера показувала на екрані (cropRect), далі — лише рамка. */
private fun ImageProxy.toFramedBitmap(inset: Offset): Bitmap {
    val raw = toBitmap()
    val seen = cropRect.takeIf { !it.isEmpty && android.graphics.Rect(0, 0, raw.width, raw.height).contains(it) }
        ?: android.graphics.Rect(0, 0, raw.width, raw.height)
    val turn = Matrix().apply { postRotate(imageInfo.rotationDegrees.toFloat()) }
    val upright = Bitmap.createBitmap(raw, seen.left, seen.top, seen.width(), seen.height(), turn, true)
    val cut = frameCut(upright.width, upright.height, inset)
    return Bitmap.createBitmap(upright, cut.left, cut.top, cut.width, cut.height)
}

/** Усі коди на картинці, якою поділились (без камери): зміст і вид. Нічого чи не картинка — порожньо. */
suspend fun codesIn(context: Context, uri: Uri): List<Pair<String, com.blacklaunch.qrcodes.qr.CodeKind?>> {
    val bitmap = withContext(Dispatchers.IO) { loadBitmap(context, uri) } ?: return emptyList()
    val scanner = BarcodeScanning.getClient()
    return try {
        suspendCancellableCoroutine { cont ->
            scanner.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { list -> cont.resume(list.filter { !it.rawValue.isNullOrEmpty() }.map { it.rawValue!! to it.codeFormat() }) }
                .addOnFailureListener { cont.resume(emptyList()) }
        }
    } finally {
        scanner.close()
    }
}

/** Картинка з галереї, зменшена до ~2000 px (для розпізнавання більше не треба). */
private fun loadBitmap(context: Context, uri: Uri): Bitmap? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val max = maxOf(info.size.width, info.size.height)
            if (max > MAX_SIDE) {
                val k = MAX_SIDE / max.toFloat()
                decoder.setTargetSize((info.size.width * k).toInt(), (info.size.height * k).toInt())
            }
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
    }
}.getOrNull()

private const val MAX_SIDE = 2000
