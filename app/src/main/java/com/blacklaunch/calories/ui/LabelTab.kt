package com.blacklaunch.calories.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.blacklaunch.calories.R
import com.blacklaunch.calories.domain.LabelParser
import com.blacklaunch.calories.domain.LabelValues
import com.blacklaunch.calories.domain.OcrLine
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

private enum class LabelState { READY, READING, FAILED }

/**
 * Вкладка «Етикетка»: знімок таблиці поживності → цифри на 100 г → «Вручну» (там перевірити й назвати).
 * [code] — штрих-код, якого не знайшли (якщо прийшли зі сканера): збережеться з продуктом.
 */
@Composable
fun LabelTab(code: String, onResult: (LabelValues) -> Unit) {
    val context = LocalContext.current
    val bottom = LocalBottomInset.current

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        asked = true
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    var state by remember { mutableStateOf(LabelState.READY) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, top = Space.s, bottom = bottom + Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(340.dp)
                .clip(RoundedCornerShape(Space.radius))
                .background(Palette.Ink),
            contentAlignment = Alignment.Center,
        ) {
            if (granted) {
                LabelCamera(
                    busy = state == LabelState.READING,
                    onShot = { state = LabelState.READING },
                    onLines = { lines ->
                        val v = LabelParser.parse(lines)
                        dumpOcr(context, lines, v)
                        if (v.found >= 1 || v.kcal != null) {
                            state = LabelState.READY
                            onResult(v)
                        } else {
                            state = LabelState.FAILED
                        }
                    },
                )
            } else {
                NoCamera(asked) {
                    if (!asked) launcher.launch(Manifest.permission.CAMERA)
                    else context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }

        AppCard(Modifier.fillMaxWidth().heightIn(min = 110.dp)) {
            AnimatedContent(state, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "label") { s ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    if (code.isNotEmpty()) CodeLine(code)
                    when (s) {
                        LabelState.READY -> {
                            Text(stringResource(R.string.label_hint), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.label_hint_sub), style = MaterialTheme.typography.bodySmall, color = Palette.InkSoft)
                        }
                        LabelState.READING -> Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = Palette.SageDeep, strokeWidth = 2.dp)
                            Spacer(Modifier.width(Space.s))
                            Text(stringResource(R.string.label_reading), style = MaterialTheme.typography.bodyMedium)
                        }
                        LabelState.FAILED -> {
                            Text(stringResource(R.string.label_failed), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.label_hint_sub), style = MaterialTheme.typography.bodySmall, color = Palette.InkSoft)
                        }
                    }
                }
            }
        }
    }
}

/** Камера з кнопкою-затвором; знімок → ML Kit (текст) → рядки з рамками. */
@Composable
private fun LabelCamera(busy: Boolean, onShot: () -> Unit, onLines: (List<OcrLine>) -> Unit) {
    val context = LocalContext.current
    val owner = rememberCameraOwner()
    val haptics = LocalHapticFeedback.current
    val deliver by rememberUpdatedState(onLines)
    var torch by remember { mutableStateOf(false) }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    val controller = remember {
        LifecycleCameraController(context).apply {
            // Таблиця — дрібна частина кадру: потрібна повна роздільність, інакше цифри ~10 px і ML Kit їх не бачить.
            imageCaptureResolutionSelector = ResolutionSelector.Builder()
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        }
    }

    DisposableEffect(Unit) {
        controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        controller.bindToLifecycle(owner)
        onDispose { recognizer.close() }
    }
    LaunchedEffect(torch) { controller.enableTorch(torch) }

    fun recognize(img: InputImage) {
        recognizer.process(img)
            .addOnSuccessListener { text ->
                deliver(
                    text.textBlocks.flatMap { it.lines }.mapNotNull { l ->
                        val b = l.boundingBox ?: return@mapNotNull null
                        OcrLine(l.text, b.left, b.top, b.right, b.bottom)
                    },
                )
            }
            .addOnFailureListener { deliver(emptyList()) }
    }

    // Фото з галереї: зручно зняти звичайною камерою (зум, фокус) і підставити сюди.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && !busy) {
            onShot()
            val img = runCatching { InputImage.fromFilePath(context, uri) }.getOrNull()
            if (img == null) deliver(emptyList()) else recognize(img)
        }
    }

    fun shoot() {
        if (busy) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        onShot()
        val executor = ContextCompat.getMainExecutor(context)
        controller.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val rotation = image.imageInfo.rotationDegrees
                val bitmap = runCatching { image.toBitmap() }.getOrNull()
                image.close()
                if (bitmap == null) { deliver(emptyList()); return }
                recognize(InputImage.fromBitmap(bitmap, rotation))
            }

            override fun onError(exception: ImageCaptureException) {
                deliver(emptyList())
            }
        })
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx -> PreviewView(ctx).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
            modifier = Modifier.fillMaxSize(),
        )
        // Затвор.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = Space.l)
                .size(68.dp)
                .clip(CircleShape)
                .border(4.dp, Color.White, CircleShape)
                .padding(6.dp)
                .clip(CircleShape)
                .background(if (busy) Palette.Muted else Palette.Mint)
                .clickable(enabled = !busy) { shoot() },
            contentAlignment = Alignment.Center,
        ) {
            if (busy) CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
        }
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(Space.m)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0x66000000))
                .clickable(enabled = !busy) {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Gallery, stringResource(R.string.label_gallery), tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(Space.m)
                .size(44.dp)
                .clip(CircleShape)
                .background(if (torch) Palette.Honey else Color(0x66000000))
                .clickable { torch = !torch },
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.Flash, stringResource(R.string.scan_torch), tint = if (torch) Palette.Ink else Color.White, modifier = Modifier.size(22.dp))
        }
    }
}

/** Останній розпізнаний текст — у files/label_last.txt (для діагностики через adb run-as). */
private fun dumpOcr(context: android.content.Context, lines: List<OcrLine>, v: LabelValues) {
    runCatching {
        val sb = StringBuilder()
        sb.append("result: ").append(v).append('\n').append("lines: ").append(lines.size).append('\n')
        lines.sortedWith(compareBy({ it.top }, { it.left })).forEach {
            sb.append("[${it.left},${it.top} h=${it.h}] ").append(it.text).append('\n')
        }
        java.io.File(context.filesDir, "label_last.txt").writeText(sb.toString())
    }
}
