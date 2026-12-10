package com.blacklaunch.tally.scan

import androidx.activity.compose.BackHandler
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.blacklaunch.tally.R
import com.blacklaunch.tally.ui.Glyph
import com.blacklaunch.tally.ui.LocalHaptics
import com.blacklaunch.tally.ui.Notice
import com.blacklaunch.tally.ui.RoundButton
import com.blacklaunch.tally.ui.SelectedInk
import com.blacklaunch.tally.ui.SheetButton
import com.blacklaunch.tally.ui.SheetInk
import com.blacklaunch.tally.ui.Tone
import com.blacklaunch.tally.ui.noticePlace
import com.blacklaunch.tally.ui.screenBottom
import com.blacklaunch.tally.ui.theme.Oled
import java.io.File

/**
 * Камера для преадвайсу: знімаєш сторінку за сторінкою (скільки завгодно), кожна одразу читається у фоні.
 * «Готово» — назад до доставки. Камера працює, лише поки видно цей екран.
 */
@Composable
fun AdviceCamera(newFile: () -> File, onShot: (File) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptics = LocalHaptics.current
    val controller = remember { LifecycleCameraController(context) }
    var torch by remember { mutableStateOf(false) }
    var shots by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE)
        controller.imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }
    LaunchedEffect(torch) { runCatching { controller.enableTorch(torch) } }
    BackHandler { onClose() }

    fun shoot() {
        if (busy) return
        busy = true
        haptics.confirm()
        val file = newFile()
        controller.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    busy = false
                    shots++
                    onShot(file)
                }

                override fun onError(exception: ImageCaptureException) {
                    busy = false
                    haptics.reject()
                    file.delete()
                }
            },
        )
    }

    Box(Modifier.fillMaxSize().background(Oled.Black)) {
        AndroidView(
            factory = { ctx -> PreviewView(ctx).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FIT_CENTER } },
            modifier = Modifier.fillMaxSize(),
        )
        Notice(
            if (shots == 0) stringResource(R.string.camera_hint) else stringResource(R.string.camera_pages, shots),
            modifier = Modifier.align(Alignment.TopCenter).then(Modifier.noticePlace()),
        )
        // Як камера в EdgeGlyph: ліхтарик ліворуч, затвор посередині, «Готово» праворуч — усе під пальцем.
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().screenBottom().padding(horizontal = 20.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                RoundButton(Glyph.Flash, stringResource(R.string.flashlight), { torch = !torch }, ink = if (torch) SelectedInk else SheetInk, size = 52.dp)
                RoundButton(Glyph.Shutter, stringResource(R.string.camera_shoot), ::shoot, enabled = !busy, size = 76.dp)
                Box(Modifier.width(110.dp), contentAlignment = Alignment.CenterEnd) {
                    SheetButton(stringResource(if (shots == 0) R.string.help_back else R.string.done), onClose, tone = if (shots == 0) Tone.Neutral else Tone.Confirm)
                }
            }
        }
    }
}
