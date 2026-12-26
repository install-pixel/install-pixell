package com.blacklaunch.qrcodes.share

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.Contents
import com.blacklaunch.qrcodes.data.Exchange
import com.blacklaunch.qrcodes.data.Plan
import com.blacklaunch.qrcodes.data.Selection
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.qr.Symbol
import com.blacklaunch.qrcodes.ui.CodeImage
import com.blacklaunch.qrcodes.ui.Glyph
import com.blacklaunch.qrcodes.ui.MenuRow
import com.blacklaunch.qrcodes.ui.SheetButton
import com.blacklaunch.qrcodes.ui.SheetDialog
import com.blacklaunch.qrcodes.ui.Tone
import com.blacklaunch.qrcodes.ui.WindowHint
import com.blacklaunch.qrcodes.ui.theme.Oled
import java.io.File

/** Що піде й скільки приватного лишиться тут; шляхи: на телефон поруч, файлом чи на папері. */
@Composable
fun GiveDialog(vm: QrViewModel, what: Selection, onDismiss: () -> Unit, onNearby: () -> Unit, onFile: () -> Unit, onPaper: () -> Unit = {}) {
    val plan by produceState<Plan?>(null, what) { value = vm.plan(what) }
    GiveBody(plan, Nearby.supported(LocalContext.current), onDismiss, onNearby, onFile, all = what == Selection.Everything, onPaper = onPaper)
}

@Composable
fun GiveBody(plan: Plan?, nearby: Boolean, onDismiss: () -> Unit, onNearby: () -> Unit, onFile: () -> Unit, all: Boolean = false, onPaper: () -> Unit = {}) {
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.give), menu = true) {
        Column {
            val p = plan ?: return@Column
            Column(Modifier.padding(start = 8.dp, end = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (p.isEmpty) Text(stringResource(R.string.give_nothing), color = Oled.TextPrimary, fontSize = 16.sp)
                else Summary(p.codes, p.forms, p.labels, p.names)
                if (p.hidden > 0) Text(stringResource(R.string.give_hidden, p.hidden), color = Oled.TextSecondary, fontSize = 15.sp)
            }
            if (!p.isEmpty) {
                if (nearby) MenuRow(Glyph.ScanPhone, stringResource(R.string.give_nearby), onNearby)
                MenuRow(Glyph.Share, stringResource(R.string.give_file), onFile)
                // Наклейки на папір не йдуть: лише коди й форми.
                if (p.codes + p.forms > 0) MenuRow(Glyph.Print, stringResource(R.string.paper_title), onPaper)
                WindowHint(stringResource(if (nearby) R.string.give_hint else R.string.near_old))
                if (all) WindowHint(stringResource(R.string.give_move))
            }
        }
    }
}

/** «Коди: 12 · Наклейки: 2» і кілька перших назв. */
@Composable
private fun Summary(codes: Int, forms: Int, labels: Int, names: List<String>) {
    Text(counts(codes, forms, labels), color = Oled.TextPrimary, fontSize = 17.sp)
    if (names.isNotEmpty()) {
        val more = codes + forms + labels > names.size
        Text(names.joinToString(", ") + if (more) "…" else "", color = Oled.TextSecondary, fontSize = 14.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun counts(codes: Int, forms: Int, labels: Int): String = LocalContext.current.let { counts(it, codes, forms, labels) }

fun counts(context: Context, codes: Int, forms: Int, labels: Int): String = listOfNotNull(
    if (codes > 0) context.getString(R.string.give_codes, codes) else null,
    if (forms > 0) context.getString(R.string.give_forms, forms) else null,
    if (labels > 0) context.getString(R.string.give_labels, labels) else null,
).joinToString(" · ")

/** Отримане: що прийшло — і лише після «Додати» воно з'являється в програмі. */
@Composable
fun GotDialog(about: Contents, onDismiss: () -> Unit, onAdd: () -> Unit) {
    val empty = about.codes + about.forms + about.labels == 0
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(if (about.gift) R.string.got_title else R.string.settings_backup), buttons = {
        SheetButton(stringResource(R.string.cancel), onDismiss)
        SheetButton(stringResource(R.string.got_add), onAdd, tone = Tone.Confirm, enabled = !empty || !about.gift)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Summary(about.codes, about.forms, about.labels, about.names) }
            WindowHint(
                when {
                    !about.gift -> stringResource(R.string.got_hint_backup)
                    about.codes + about.forms == 0 -> stringResource(R.string.got_hint_labels)
                    about.labels == 0 -> stringResource(R.string.got_hint)
                    else -> stringResource(R.string.got_hint) + " " + stringResource(R.string.got_hint_labels)
                },
            )
        }
    }
}

/** «Прийняти»: QR для іншого телефону → хід передавання → файл у [onGot]. */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
@Composable
fun ReceiveDialog(onDismiss: () -> Unit, onGot: (File) -> Unit) {
    val context = LocalContext.current.applicationContext
    var round by remember { mutableStateOf(0) }
    val receiver = remember(round) { NearbyReceiver(context) }
    DisposableEffect(receiver) {
        receiver.start()
        onDispose { receiver.close() }
    }
    val state by receiver.state.collectAsState()
    LaunchedEffect(state) { (state as? NearbyState.Received)?.let { onGot(it.file) } }
    NearbyBody(state, stringResource(R.string.exchange_receive), onDismiss) { round++ }
}

/** Пошук телефону з [invite] і передавання; готово — [onSent]. */
@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
@Composable
fun SendDialog(vm: QrViewModel, what: Selection, invite: Invite, onDismiss: () -> Unit, onSent: () -> Unit) {
    val context = LocalContext.current.applicationContext
    var round by remember { mutableStateOf(0) }
    var broken by remember { mutableStateOf(false) }
    val file by produceState<File?>(null, what) {
        // Не вміщається в пам'ять телефона чи файл пошкоджений — кажемо, а не закриваємось.
        val made = runCatching { Exchange.tempFile(context, "give.glyph").also { vm.pack(what, it.outputStream()) } }
        made.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it }
        value = made.getOrNull()
        broken = made.isFailure
    }
    val ready = file
    if (broken) {
        NearbyBody(NearbyState.Failed(Trouble.NoFile), stringResource(R.string.give), onDismiss) {}
        return
    }
    if (ready == null) {
        NearbyBody(NearbyState.Preparing, stringResource(R.string.give), onDismiss) {}
        return
    }
    val sender = remember(round, ready) { NearbySender(context, invite, ready) }
    DisposableEffect(sender) {
        sender.start()
        onDispose { sender.close() }
    }
    val state by sender.state.collectAsState()
    LaunchedEffect(state) { if (state == NearbyState.Sent) onSent() }
    NearbyBody(state, stringResource(R.string.give), onDismiss, sending = true) { round++ }
}

@Composable
fun NearbyBody(state: NearbyState, title: String, onDismiss: () -> Unit, sending: Boolean = false, onAgain: () -> Unit) {
    SheetDialog(onDismissRequest = onDismiss, title = title, buttons = {
        SheetButton(stringResource(R.string.cancel), onDismiss)
        if (state is NearbyState.Failed && state.why != Trouble.Unsupported && state.why != Trouble.NoFile) SheetButton(stringResource(R.string.near_again), onAgain, tone = Tone.Confirm)
    }) {
        // Поки триває обмін, екран не гасне: згаслий телефон Bluetooth сповільнює.
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (state) {
                is NearbyState.Waiting -> {
                    val symbol = remember(state.text) { Symbol.encode(state.text, CodeKind.QR) }
                    CodeImage(symbol, Modifier.size(248.dp), seed = 31, radius = 14.dp)
                    WindowHint(stringResource(R.string.near_receive_hint))
                }
                is NearbyState.Moving -> {
                    val percent = (state.part * 100).toInt()
                    Line(stringResource(if (sending) R.string.near_sending else R.string.near_receiving, percent))
                    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(Oled.TextSecondary.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxWidth(state.part.coerceIn(0.02f, 1f)).fillMaxHeight().background(Oled.Accent))
                    }
                }
                NearbyState.Searching -> Line(stringResource(R.string.near_searching))
                NearbyState.Preparing -> Line(stringResource(R.string.near_preparing))
                NearbyState.Sent -> Line(stringResource(R.string.near_sent))
                is NearbyState.Received -> Line(stringResource(R.string.got_title))
                is NearbyState.Failed -> Line(
                    stringResource(
                        when (state.why) {
                            Trouble.Unsupported -> R.string.near_fail_unsupported
                            Trouble.LocationOff -> R.string.near_fail_location
                            Trouble.NotFound -> R.string.near_fail_found
                            Trouble.Lost -> R.string.near_fail_lost
                            Trouble.NoFile -> R.string.give_failed
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun Line(text: String) = Text(text, color = Oled.TextPrimary, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp))

/**
 * Перед обміном напряму: дозвіл «Пристрої поруч» і ввімкнений Bluetooth. Повертає «підготуй і зроби»; не вийшло —
 * [onProblem] з поясненням.
 */
@Composable
fun rememberNearbyGate(onProblem: (Int) -> Unit): (sending: Boolean, go: () -> Unit) -> Unit {
    val context = LocalContext.current
    var next by remember { mutableStateOf<(() -> Unit)?>(null) }
    fun finish(ok: Boolean, problem: Int) {
        val go = next
        next = null
        if (ok) go?.invoke() else onProblem(problem)
    }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { finish(it.resultCode == Activity.RESULT_OK || Nearby.isOn(context), R.string.near_bt_off) }
    fun power() {
        if (Nearby.isOn(context)) finish(true, 0) else turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got -> if (got.values.all { it }) power() else finish(false, R.string.near_denied) }
    return { sending, go ->
        next = go
        val missing = Nearby.permissions(sending).filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) power() else ask.launch(
            // Точну геолокацію Android 12+ віддає лише разом із приблизною; для Android 10–11 це просто та сама відповідь.
            (missing + if (android.Manifest.permission.ACCESS_FINE_LOCATION in missing) listOf(android.Manifest.permission.ACCESS_COARSE_LOCATION) else emptyList()).toTypedArray(),
        )
    }
}

/** Пакет — файлом через звичайне «Поділитися». */
suspend fun shareGlyphFile(context: Context, vm: QrViewModel, what: Selection, chooserTitle: String): Boolean {
    val dir = withContext(Dispatchers.IO) { ShareFiles.newDir(context) }
    val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())
    val file = File(dir, "Glyph-$day.glyph")
    vm.pack(what, file.outputStream())
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    val intent = Intent(Intent.ACTION_SEND).setType("application/octet-stream").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = android.content.ClipData.newRawUri(null, uri)
    return ShareFiles.send(context, intent, chooserTitle)
}
