package com.blacklaunch.intrivo.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Де рядок на фото (частки 0..1). */
data class Mark(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val cx get() = (left + right) / 2
    val cy get() = (top + bottom) / 2
}

/** Рамка рядка з запасом донизу: кількість («Qty Due») у преадвайсі надрукована трохи нижче за решту рядка. */
fun AdviceLine.mark(): Mark? = if (!hasBox) null else {
    val h = boxBottom - boxTop
    Mark(boxLeft, (boxTop - h * 0.15f).coerceAtLeast(0f), boxRight, (boxBottom + h * 0.6f).coerceAtMost(1f))
}

/** Фото для екрана: [bitmap] — готове; [failed] — не відкрилось (дотик — [retry]); інакше ще розгортається. */
class PhotoState(val bitmap: Bitmap?, val failed: Boolean, val retry: () -> Unit, val gone: Boolean = false)

@Composable
internal fun photoBitmap(path: String, maxSide: Int): PhotoState {
    var attempt by remember(path) { androidx.compose.runtime.mutableIntStateOf(0) }
    val ready = remember(path, maxSide, attempt) { if (path.isEmpty()) null else PhotoCache.cached(path, maxSide) }
    val loaded by produceState<Pair<Bitmap?, Boolean>>(ready to (ready != null), path, maxSide, attempt) {
        if (ready == null && path.isNotEmpty()) value = PhotoCache.load(path, maxSide) to true
    }
    val (bitmap, done) = loaded
    // Файлу вже нема — «ще раз» не допоможе: пишемо, що фото видалене (числа лишились).
    val gone = remember(path, done, bitmap) { done && bitmap == null && path.isNotEmpty() && !java.io.File(path).exists() }
    return PhotoState(bitmap, failed = done && bitmap == null && path.isNotEmpty() && !gone, retry = { attempt++ }, gone = gone)
}

/** Підпис замість фото: нема / видалене / не відкрилось (дотик — ще раз) / розгортається. */
@Composable
internal fun photoMissing(photo: AdvicePhoto?, state: PhotoState?): String = stringResource(
    when {
        photo == null -> R.string.photo_none
        photo.path.isEmpty() || state?.gone == true -> R.string.photo_removed
        state?.failed == true -> R.string.photo_failed
        else -> R.string.reading
    },
)

/**
 * Мініатюра сторінки на екрані SKU: показує шматок фото довкола рядка цього SKU (сам рядок обведено), щоб звірити
 * цифри, не відкриваючи нічого. Без місця — уся сторінка. Дотик — фото на весь екран.
 */
@Composable
fun PhotoBand(photo: AdvicePhoto?, mark: Mark?, height: Dp, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    // Стрічка SKU: 1600 px досить, щоб прочитати рядок (з 0.9.1; було 2400 — повне фото на кожну картку).
    val pic = photo?.let { photoBitmap(it.path, BAND_PX) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(Oled.Black)
            .clickable(enabled = photo != null && photo.path.isNotEmpty()) { if (pic?.failed == true) pic.retry() else onOpen() },
        contentAlignment = Alignment.Center,
    ) {
        val bitmap = pic?.bitmap
        if (bitmap == null) {
            Text(photoMissing(photo, pic), color = Oled.TextSecondary, fontSize = 14.sp)
        } else {
            val image = remember(bitmap) { bitmap.asImageBitmap() }
            val ink = markInk()
            Canvas(Modifier.fillMaxSize()) {
                val iw = bitmap.width.toFloat()
                val ih = bitmap.height.toFloat()
                val aspect = size.width / size.height
                // Шматок фото: по ширині — увесь рядок (з полями), по висоті — кілька рядків довкола.
                var cw: Float
                var ch: Float
                var cx: Float
                var cy: Float
                if (mark != null) {
                    val mw = (mark.right - mark.left) * iw
                    val mh = (mark.bottom - mark.top) * ih
                    cw = mw * 1.08f
                    ch = cw / aspect
                    if (ch < mh * 3.5f) { ch = mh * 3.5f; cw = ch * aspect }
                    cx = mark.cx * iw
                    cy = mark.cy * ih
                } else {
                    cw = iw; ch = iw / aspect
                    if (ch > ih) { ch = ih; cw = ih * aspect }
                    cx = iw / 2; cy = ih / 2
                }
                cw = cw.coerceAtMost(iw); ch = ch.coerceAtMost(ih)
                val left = (cx - cw / 2).coerceIn(0f, iw - cw)
                val top = (cy - ch / 2).coerceIn(0f, ih - ch)
                val k = minOf(size.width / cw, size.height / ch)
                val dw = cw * k
                val dh = ch * k
                val dx = (size.width - dw) / 2
                val dy = (size.height - dh) / 2
                drawImage(
                    image,
                    srcOffset = IntOffset(left.toInt(), top.toInt()),
                    srcSize = IntSize(cw.toInt().coerceAtLeast(1), ch.toInt().coerceAtLeast(1)),
                    dstOffset = IntOffset(dx.toInt(), dy.toInt()),
                    dstSize = IntSize(dw.toInt(), dh.toInt()),
                )
                if (mark != null) {
                    val pad = 3.dp.toPx()
                    val l = dx + (mark.left * iw - left) * k - pad
                    val t = dy + (mark.top * ih - top) * k - pad
                    val r = dx + (mark.right * iw - left) * k + pad
                    val b = dy + (mark.bottom * ih - top) * k + pad
                    drawRoundRect(ink.copy(alpha = 0.16f), Offset(l, t), Size(r - l, b - t), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
                    drawRoundRect(ink, Offset(l, t), Size(r - l, b - t), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()), style = Stroke(2.dp.toPx()))
                }
            }
        }
    }
}

/**
 * Фото сторінок на весь екран: гортання між сторінками; щипок — збільшити (точка під пальцями лишається на місці),
 * фото ніколи не тікає за край; подвійний дотик — збільшити там / назад до цілої сторінки. Рядок SKU ([line]) —
 * обведений, і фото відкривається одразу на ньому. «Назад» — унизу праворуч, як на всіх екранах.
 */
@Composable
fun PhotoViewer(
    photos: List<AdvicePhoto>,
    onClose: () -> Unit,
    line: AdviceLine? = null,
    /** Рамка на кожному фото (з 0.7: стрічка екрана SKU — рядок преадвайсу, наклейки, деліверки). */
    marks: List<Mark?>? = null,
    /** Підпис кожного фото («Наклейка · палета 3 · 40 од.»). */
    captions: List<String>? = null,
    startAt: Int? = null,
    /** Доставка — щоб підписати наклейки й деліверки («Палета 5», «Деліверка 900… · стор. 2/3»; з 0.8). */
    state: com.blacklaunch.intrivo.DeliveryState? = null,
    /** Видалити це фото / прочитати його ще раз (з 0.9.9.7); null — лише перегляд. */
    onDelete: ((AdvicePhoto) -> Unit)? = null,
    onReread: ((AdvicePhoto) -> Unit)? = null,
) {
    BackHandler { onClose() }
    // Поки відкрито перегляд — угорі жодних значків (калькулятор, новий продукт), з 0.9.9.
    androidx.compose.runtime.DisposableEffect(Unit) { viewersOpen++; onDispose { viewersOpen-- } }
    // Збільшене фото — підпис угорі плавно ховається, щоб не закривав верх фото (з 0.8).
    val zoomed = remember { androidx.compose.runtime.mutableStateMapOf<Int, Boolean>() }
    val start = startAt ?: photos.indexOfFirst { line != null && it.id == line.photoId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { photos.size }
    Box(Modifier.fillMaxSize().blockTouches().background(Oled.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { i ->
            val photo = photos.getOrNull(i) ?: return@HorizontalPager
            val pic = photoBitmap(photo.path, VIEW_PX)
            val bitmap = pic.bitmap
            val mark = if (marks != null) marks.getOrNull(i) else line?.takeIf { it.photoId == photo.id }?.mark()
            if (bitmap == null) {
                Box(Modifier.fillMaxSize().clickable(enabled = pic.failed) { pic.retry() }, contentAlignment = Alignment.Center) {
                    Text(photoMissing(photo, pic), color = Oled.TextSecondary, fontSize = 15.sp)
                }
            } else ZoomImage(bitmap, mark) { zoomed[i] = it }
        }
        val caption = captions?.getOrNull(pager.currentPage) ?: photos.getOrNull(pager.currentPage)?.let { photoLabel(state, it) }
        val shown by androidx.compose.animation.core.animateFloatAsState(if (zoomed[pager.currentPage] == true) 0f else 1f, label = "caption")
        if ((photos.size > 1 || caption != null) && shown > 0.01f) ViewerTitle(
            listOfNotNull(caption, if (photos.size > 1) stringResource(if (captions != null || caption != null) R.string.shot_n else R.string.photo_page, pager.currentPage + 1, photos.size) else null).joinToString(" · "),
            modifier = Modifier.align(Alignment.TopCenter).then(Modifier.noticePlace()).graphicsLayer { alpha = shown },
        )
        // «Видалити фото», а для непрочитаного — ще й «Прочитати ще раз» (з 0.9.9.7): над смужкою, «Назад» — на своєму місці.
        val here = photos.getOrNull(pager.currentPage)
        androidx.compose.foundation.layout.Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            if (here != null && onDelete != null && shown > 0.01f) androidx.compose.foundation.layout.Row(
                Modifier.graphicsLayer { alpha = shown }.padding(bottom = 6.dp).background(Oled.palette.page, RoundedCornerShape(14.dp)),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
            ) {
                val unread = state != null && state.others.any { it.id == here.id } && state.docs.none { it.photoId == here.id }
                if (unread && onReread != null && here.path.isNotEmpty()) SheetButton(stringResource(R.string.photo_reread), { onReread(here) })
                SheetButton(stringResource(R.string.photo_delete), { onDelete(here) })
            }
            ActionBar(onBack = onClose, modifier = Modifier.screenBottom())
        }
    }
}

@Composable
private fun ZoomImage(bitmap: Bitmap, mark: Mark?, onZoomed: (Boolean) -> Unit = {}) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var box by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var placed by remember { mutableStateOf(false) }
    val ink = markInk()
    val big = scale > 1.05f
    androidx.compose.runtime.LaunchedEffect(big) { onZoomed(big) }
    val iw = bitmap.width.toFloat()
    val ih = bitmap.height.toFloat()

    fun fit(): Size {
        if (box.width == 0) return Size.Zero
        val k = minOf(box.width / iw, box.height / ih)
        return Size(iw * k, ih * k)
    }

    /** Фото не виходить за край: зсув обмежений тим, наскільки збільшене фото більше за екран. */
    fun clamp(o: Offset, s: Float): Offset {
        val f = fit()
        val mx = ((f.width * s - box.width) / 2).coerceAtLeast(0f)
        val my = ((f.height * s - box.height) / 2).coerceAtLeast(0f)
        return Offset(o.x.coerceIn(-mx, mx), o.y.coerceIn(-my, my))
    }

    /** Збільшити до [s] так, щоб точка [c] (від центру екрана) лишилась під пальцем. */
    fun zoomAt(c: Offset, s: Float) {
        val next = s.coerceIn(1f, MAX_ZOOM)
        val z = next / scale
        offset = clamp(c - (c - offset) * z, next)
        scale = next
    }

    /** Точка на фото (частки) → зсув від центру екрана при масштабі 1. */
    fun pointOf(fx: Float, fy: Float): Offset {
        val f = fit()
        return Offset((fx - 0.5f) * f.width, (fy - 0.5f) * f.height)
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged {
                box = it
                // Відкрили з екрана SKU — одразу збільшено на його рядку.
                if (!placed && it.width > 0 && mark != null) {
                    placed = true
                    val f = fit()
                    // Сторінка преадвайсу (широка) — рядок ширший за екран, щоб цифри читались; вертикальне фото
                    // наклейки чи деліверки — рядок увесь у ширину екрана (кількість стоїть із краю, її треба бачити).
                    val fitRow = box.width / ((mark.right - mark.left) * f.width)
                    val s = if (ih > iw) (fitRow * 0.95f).coerceIn(1f, 3.5f) else (fitRow * 1.6f).coerceIn(1.6f, 3.5f)
                    scale = s
                    offset = clamp(-pointOf(mark.cx, mark.cy) * s, s)
                }
            }
            .pointerInput(bitmap) {
                detectTapGestures(onDoubleTap = { p ->
                    val c = p - Offset(box.width / 2f, box.height / 2f)
                    if (scale > 1.05f) { scale = 1f; offset = Offset.Zero } else zoomAt(c, 2.5f)
                })
            }
            .pointerInput(bitmap) {
                // Щипок — двома пальцями; один палець гортає сторінки, поки фото не збільшене.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val two = event.changes.count { it.pressed } >= 2
                        if (two || scale > 1.01f) {
                            val zoom = if (two) event.calculateZoom() else 1f
                            val c = event.calculateCentroid(useCurrent = true) - Offset(box.width / 2f, box.height / 2f)
                            if (zoom != 1f) zoomAt(c, scale * zoom)
                            val pan = event.calculatePan()
                            val before = offset
                            offset = clamp(offset + pan, scale)
                            // Дійшли до краю збільшеного фото одним пальцем — далі гортається сторінка.
                            val stuck = !two && before == offset && kotlin.math.abs(pan.x) > kotlin.math.abs(pan.y)
                            if (!stuck) event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val f = fit()
            if (f.width == 0f) return@Canvas
            val dx = (size.width - f.width * scale) / 2 + offset.x
            val dy = (size.height - f.height * scale) / 2 + offset.y
            val dw = f.width * scale
            val dh = f.height * scale
            drawImage(image, dstOffset = IntOffset(dx.toInt(), dy.toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()))
            if (mark != null) {
                val pad = 3.dp.toPx()
                val l = dx + mark.left * dw - pad
                val t = dy + mark.top * dh - pad
                drawRoundRect(
                    ink, Offset(l, t), Size((mark.right - mark.left) * dw + 2 * pad, (mark.bottom - mark.top) * dh + 2 * pad),
                    androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()), style = Stroke(2.dp.toPx()),
                )
            }
        }
    }
}

private const val MAX_ZOOM = 6f

/** Стрічка фото на екрані SKU. */
private const val BAND_PX = 1600

/** Фото на весь екран: як збережене (сторінка після читання — 2200 px). */
private const val VIEW_PX = 2200

/** Скільки переглядів фото відкрито зараз — поки хоч один, угорі не малюємо значків (`AppRoot`). */
internal var viewersOpen by androidx.compose.runtime.mutableIntStateOf(0)

/**
 * Підпис угорі перегляду («Преадвайс · 1 / 2», з 0.9.9) — плашка кольору теми (світла на світлій, темна на темній), без
 * ореолу й без зміни кольору при зумі: суцільне тло, тож коли ховається, лише блякне.
 */
@Composable
private fun ViewerTitle(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .background(Oled.palette.page, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .pencilFrame(14.dp, seed = 17, alpha = 0.6f)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Може містити номер PA — не біжить, за потреби переноситься (з 0.9.9).
        Text(text, color = Oled.TextPrimary, fontSize = 17.sp, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/**
 * Колір рамки рядка на фото — колір теми (з 0.9.9.3). У світлій сніжній темі «вибране» майже чорне й зливається з
 * друком, тож там — її синій (той самий, що в синіх кнопках): видно й на білому папері.
 */
@Composable
internal fun markInk(): androidx.compose.ui.graphics.Color {
    val s = SelectedInk
    return if (s.luminance() < 0.02f) Oled.palette.confirm else s
}
