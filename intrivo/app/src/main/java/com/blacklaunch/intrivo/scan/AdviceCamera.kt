package com.blacklaunch.intrivo.scan

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.ui.Glyph
import com.blacklaunch.intrivo.ui.LocalHaptics
import com.blacklaunch.intrivo.ui.Notice
import com.blacklaunch.intrivo.ui.RoundButton
import com.blacklaunch.intrivo.ui.SelectedInk
import com.blacklaunch.intrivo.ui.SheetButton
import com.blacklaunch.intrivo.ui.SheetInk
import com.blacklaunch.intrivo.ui.Tone
import com.blacklaunch.intrivo.ui.noticePlace
import com.blacklaunch.intrivo.ui.screenBottom
import com.blacklaunch.intrivo.ui.theme.pageBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Камера для преадвайсів: знімок → видно, що вийшло → «Лишити» (читається у фоні, камера знімає далі) або
 * «Перезняти». Галерея — кнопкою поруч із затвором. «Готово (N)» — усі сторінки зняті, доставка пішла.
 * Камера працює, лише поки видно живу картинку.
 */
@Composable
fun AdviceCamera(newFile: () -> File, onShot: (File) -> Unit, onGallery: (List<Uri>) -> Unit, onClose: (Int) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHaptics.current
    val controller = remember { LifecycleCameraController(context) }
    var torch by remember { mutableStateOf(false) }
    var shots by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    // Знімок, який ще не вирішили — лишити чи перезняти.
    var review by remember { mutableStateOf<File?>(null) }
    var picking by remember { mutableStateOf(false) }

    val live = review == null && !picking
    DisposableEffect(live) {
        if (!live) return@DisposableEffect onDispose { }
        controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        controller.imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }
    LaunchedEffect(torch, live) { if (live) runCatching { controller.enableTorch(torch) } }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_GALLERY)) { uris ->
        picking = false
        if (uris.isNotEmpty()) {
            haptics.confirm()
            shots += uris.size
            onGallery(uris)
        }
    }

    fun keep() {
        val f = review ?: return
        haptics.confirm()
        review = null
        shots++
        onShot(f)
    }

    fun retake() {
        review?.delete()
        review = null
        haptics.tick()
    }

    BackHandler { if (review != null) retake() else onClose(shots) }

    fun shoot() {
        if (busy) return
        busy = true
        haptics.tap()
        val file = newFile()
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    busy = false
                    review = file
                }

                override fun onError(exception: ImageCaptureException) {
                    busy = false
                    haptics.reject()
                    file.delete()
                }
            },
        )
    }

    Box(Modifier.fillMaxSize().pageBackground()) {
        val shown = review
        if (shown == null) {
            if (!picking) AndroidView(
                factory = { ctx -> PreviewView(ctx).apply { setBackgroundColor(android.graphics.Color.TRANSPARENT); this.controller = controller; scaleType = PreviewView.ScaleType.FIT_CENTER } },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            ShotPreview(shown)
        }
        Notice(
            when {
                shown != null -> stringResource(R.string.camera_review)
                shots == 0 -> stringResource(R.string.camera_hint)
                else -> stringResource(R.string.camera_pages, shots)
            },
            modifier = Modifier.align(Alignment.TopCenter).then(Modifier.noticePlace()),
        )
        // Усе рівно по центру: затвор посередині, галерея й ліхтарик — з боків; нижче — «Готово» на всю ширину ряду.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().screenBottom().padding(horizontal = 20.dp, vertical = 8.dp)) {
            if (shown == null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        RoundButton(Glyph.Gallery, stringResource(R.string.delivery_gallery), {
                            picking = true
                            gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }, size = 52.dp)
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        RoundButton(Glyph.Shutter, stringResource(R.string.camera_shoot), ::shoot, enabled = !busy, size = 76.dp)
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        RoundButton(Glyph.Flash, stringResource(R.string.flashlight), { torch = !torch }, ink = if (torch) SelectedInk else SheetInk, size = 52.dp)
                    }
                }
                Spacer(Modifier.padding(top = 12.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (shots == 0) SheetButton(stringResource(R.string.help_back), { onClose(0) })
                    else SheetButton(stringResource(R.string.camera_done, shots), { onClose(shots) }, tone = Tone.Confirm)
                }
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        SheetButton(stringResource(R.string.camera_retake), ::retake)
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        SheetButton(stringResource(R.string.camera_keep), ::keep, tone = Tone.Confirm)
                    }
                }
            }
        }
    }
}

/** Щойно знятий кадр — на весь екран (зменшений, щоб не їсти пам'ять), повернутий, як знімали. */
@Composable
private fun ShotPreview(file: File) {
    val bitmap by produceState<android.graphics.Bitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { decodeUpright(file.path, 1600) }
    }
    bitmap?.let { Image(it.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) }
}

/**
 * Фото з файлу — зменшене точно до [maxSide] (найбільший бік) і повернуте за EXIF. Спершу грубо (inSampleSize, не
 * розпаковуючи все), далі поворот і точне зменшення — одним кроком, без зайвої копії.
 */
fun decodeUpright(path: String, maxSide: Int): android.graphics.Bitmap? {
    val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, o)
    if (o.outWidth <= 0) return null
    var s = 1
    while (maxOf(o.outWidth, o.outHeight) / (s * 2) >= maxSide) s *= 2
    val raw = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
    val deg = runCatching {
        when (android.media.ExifInterface(path).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)
    val k = (maxSide.toFloat() / maxOf(raw.width, raw.height)).coerceAtMost(1f)
    if (deg == 0f && k >= 0.97f) return raw
    val m = android.graphics.Matrix().apply { postRotate(deg); if (k < 1f) postScale(k, k) }
    return android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
}

private const val MAX_GALLERY = 20
