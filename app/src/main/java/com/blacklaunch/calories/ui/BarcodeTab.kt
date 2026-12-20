package com.blacklaunch.calories.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.calories.R
import com.blacklaunch.calories.data.FoodItem
import com.blacklaunch.calories.data.Lookup
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import kotlinx.coroutines.launch

private sealed interface ScanState {
    data object Scanning : ScanState
    data class Looking(val code: String, val online: Boolean) : ScanState
    data class NotFound(val code: String) : ScanState
    data class OnlineMiss(val code: String) : ScanState
    data class OnlineFail(val code: String) : ScanState
}

/**
 * Вкладка «Штрих-код»: камера весь час жива, під нею — картка стану фіксованої висоти.
 * Знайдене — одразу в панель порції; невідоме — онлайн (за згодою) або «Вручну» з цим кодом.
 */
@Composable
fun BarcodeTab(vm: AppViewModel, onFound: (FoodItem) -> Unit, onManual: ((String) -> Unit)?, onLabel: ((String) -> Unit)? = null) {
    val context = LocalContext.current
    val bottom = LocalBottomInset.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsStateWithLifecycle()

    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        asked = true
    }
    // Користувач сам відкрив сканер — питаємо про камеру одразу, один раз.
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    var state by remember { mutableStateOf<ScanState>(ScanState.Scanning) }
    var dontAsk by remember { mutableStateOf(false) }
    val found by rememberUpdatedState(onFound)

    fun online(code: String) {
        state = ScanState.Looking(code, online = true)
        scope.launch {
            state = when (val r = vm.fetchOnline(code)) {
                is Lookup.Hit -> { found(r.item); ScanState.Scanning }
                Lookup.Miss -> ScanState.OnlineMiss(code)
                Lookup.Failed -> ScanState.OnlineFail(code)
            }
        }
    }

    fun handle(code: String) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        state = ScanState.Looking(code, online = false)
        scope.launch {
            val item = vm.findBarcode(code)
            when {
                item != null -> { state = ScanState.Scanning; found(item) }
                vm.settings.value.offOnline -> online(code)
                else -> state = ScanState.NotFound(code)
            }
        }
    }

    val active = state == ScanState.Scanning && vm.panel == null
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
                .height(240.dp)
                .clip(RoundedCornerShape(Space.radius))
                .background(Palette.Ink),
            contentAlignment = Alignment.Center,
        ) {
            if (granted) {
                CameraPreview(active, ::handle)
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

        AppCard(Modifier.fillMaxWidth().heightIn(min = 150.dp)) {
            AnimatedContent(state, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "scan") { s ->
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.s)) {
                    when (s) {
                        ScanState.Scanning -> {
                            Text(stringResource(R.string.scan_hint), style = MaterialTheme.typography.titleSmall)
                            Text(
                                stringResource(R.string.scan_hint_sub, fmt(vm.offCount)),
                                style = MaterialTheme.typography.bodySmall, color = Palette.InkSoft,
                            )
                        }
                        is ScanState.Looking -> {
                            CodeLine(s.code)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(18.dp), color = Palette.SageDeep, strokeWidth = 2.dp)
                                Spacer(Modifier.width(Space.s))
                                Text(
                                    stringResource(if (s.online) R.string.scan_online_looking else R.string.scan_looking),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        is ScanState.NotFound -> {
                            CodeLine(s.code)
                            Text(stringResource(R.string.scan_not_found), style = MaterialTheme.typography.titleSmall)
                            Text(stringResource(R.string.scan_consent), style = MaterialTheme.typography.bodySmall, color = Palette.InkSoft)
                            CheckLine(stringResource(R.string.scan_dont_ask), dontAsk) { dontAsk = it }
                            PillButton(stringResource(R.string.scan_search_online), primary = true) {
                                if (dontAsk) vm.updateSettings { it.copy(offOnline = true) }
                                online(s.code)
                            }
                            Actions(s.code, onManual, onLabel) { state = ScanState.Scanning }
                        }
                        is ScanState.OnlineMiss -> {
                            CodeLine(s.code)
                            Text(stringResource(R.string.scan_online_miss), style = MaterialTheme.typography.titleSmall)
                            Actions(s.code, onManual, onLabel) { state = ScanState.Scanning }
                        }
                        is ScanState.OnlineFail -> {
                            CodeLine(s.code)
                            Text(stringResource(R.string.scan_online_fail), style = MaterialTheme.typography.titleSmall)
                            PillButton(stringResource(R.string.scan_retry), primary = true) { online(s.code) }
                            Actions(s.code, onManual, onLabel) { state = ScanState.Scanning }
                        }
                    }
                }
            }
        }
        if (settings.offOnline) {
            Text(stringResource(R.string.off_online_on), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}

/** Камера + розпізнавання. Той самий код, поки він у кадрі, не спрацьовує вдруге. */
@Composable
private fun CameraPreview(active: Boolean, onCode: (String) -> Unit) {
    val context = LocalContext.current
    val owner = rememberCameraOwner()
    val isActive by rememberUpdatedState(active)
    val deliver by rememberUpdatedState(onCode)
    var torch by remember { mutableStateOf(false) }
    val scanner = remember {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
                .build(),
        )
    }
    val controller = remember { LifecycleCameraController(context) }
    val seen = remember { object { var code: String? = null; var at = 0L } }

    DisposableEffect(Unit) {
        val executor = ContextCompat.getMainExecutor(context)
        controller.setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
        controller.setImageAnalysisAnalyzer(
            executor,
            MlKitAnalyzer(listOf(scanner), CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED, executor) { r ->
                val code = r.getValue(scanner)?.firstNotNullOfOrNull { b -> b.rawValue?.takeIf { v -> v.length >= 8 && v.all(Char::isDigit) } }
                    ?: return@MlKitAnalyzer
                val now = SystemClock.uptimeMillis()
                val same = code == seen.code && now - seen.at < 1500
                seen.code = code
                seen.at = now
                if (!same && isActive) deliver(code)
            },
        )
        controller.bindToLifecycle(owner)
        onDispose {
            controller.clearImageAnalysisAnalyzer()
            scanner.close()
        }
    }
    LaunchedEffect(torch) { controller.enableTorch(torch) }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx -> PreviewView(ctx).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } },
            modifier = Modifier.fillMaxSize(),
        )
        ScanFrame(Modifier.align(Alignment.Center).width(240.dp).height(130.dp))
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

/** Кутики рамки — куди наводити код. */
@Composable
private fun ScanFrame(modifier: Modifier) {
    Canvas(modifier) {
        val l = 26.dp.toPx()
        val w = 4.dp.toPx()
        val c = Palette.Mint
        val (x1, y1, x2, y2) = listOf(0f, 0f, size.width, size.height)
        listOf(
            Offset(x1, y1) to Offset(x1 + l, y1), Offset(x1, y1) to Offset(x1, y1 + l),
            Offset(x2, y1) to Offset(x2 - l, y1), Offset(x2, y1) to Offset(x2, y1 + l),
            Offset(x1, y2) to Offset(x1 + l, y2), Offset(x1, y2) to Offset(x1, y2 - l),
            Offset(x2, y2) to Offset(x2 - l, y2), Offset(x2, y2) to Offset(x2, y2 - l),
        ).forEach { (a, b) -> drawLine(c, a, b, w, StrokeCap.Round) }
    }
}

@Composable
internal fun NoCamera(asked: Boolean, onClick: () -> Unit) {
    Column(Modifier.padding(Space.l), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("📷", fontSize = 40.sp)
        Spacer(Modifier.height(Space.s))
        Text(stringResource(R.string.scan_no_camera), color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.m))
        PillButton(stringResource(if (asked) R.string.scan_open_settings else R.string.scan_allow), primary = true, onClick = onClick)
    }
}

@Composable
internal fun CodeLine(code: String) {
    Text(
        code,
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum", letterSpacing = 1.sp),
        color = Palette.InkSoft,
    )
}

@Composable
private fun Actions(code: String, onManual: ((String) -> Unit)?, onLabel: ((String) -> Unit)?, onAgain: () -> Unit) {
    // Етикетка — найшвидше: цифри підставляться самі.
    if (onLabel != null) PillButton(stringResource(R.string.scan_label), Modifier.fillMaxWidth()) { onLabel(code) }
    // Кнопки в рядку — завжди однакової висоти (навіть якщо текст в одній переноситься).
    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        if (onManual != null) PillButton(stringResource(R.string.scan_manual), Modifier.weight(1f).fillMaxHeight()) { onManual(code) }
        PillButton(stringResource(R.string.scan_again), Modifier.weight(1f).fillMaxHeight(), onClick = onAgain)
    }
}

@Composable
private fun CheckLine(text: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (checked) Palette.SageDeep else Color.Transparent)
                .border(2.dp, if (checked) Palette.SageDeep else Palette.Muted, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(Space.s))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun PillButton(text: String, modifier: Modifier = Modifier, primary: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(if (primary) Palette.SageDeep else Palette.CardSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.m, vertical = Space.s),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (primary) Color.White else Palette.Ink,
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}
