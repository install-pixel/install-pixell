package com.blacklaunch.tally.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.tally.R
import com.blacklaunch.tally.TallyViewModel
import com.blacklaunch.tally.DeliveryEvent
import com.blacklaunch.tally.DeliveryViewModel
import com.blacklaunch.tally.delivery
import com.blacklaunch.tally.data.Advice
import com.blacklaunch.tally.data.AdvicePhoto
import com.blacklaunch.tally.UiEvent
import com.blacklaunch.tally.calc.Display
import com.blacklaunch.tally.calc.Expr
import com.blacklaunch.tally.data.TapeEntry
import com.blacklaunch.tally.ui.theme.Oled
import com.blacklaunch.tally.ui.theme.pageBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BannerMsg(val text: String, val action: String? = null, val onAction: () -> Unit = {}, val stamp: Boolean = false, val id: Long = System.nanoTime())

@Composable
fun AppRoot(vm: TallyViewModel, dvm: DeliveryViewModel, keyHaptics: Boolean, onKeyHaptics: (Boolean) -> Unit, onLanguageChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val haptics = LocalHaptics.current
    val settings = remember { com.blacklaunch.tally.settings.AppSettings(context) }
    var warehouse by remember { mutableStateOf(settings.warehouse) }
    var vatRate by remember { mutableStateOf(settings.vatRate) }
    val tape by vm.tape.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = 0) { if (warehouse) 3 else 1 }
    val delivery by dvm.state.collectAsStateWithLifecycle()
    val overview by dvm.overview.collectAsStateWithLifecycle()

    var settingsOpen by remember { mutableStateOf(false) }
    var entryMenu by remember { mutableStateOf<TapeEntry?>(null) }
    var labelFor by remember { mutableStateOf<TapeEntry?>(null) }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    var banner by remember { mutableStateOf<BannerMsg?>(null) }
    // Доставка.
    var cameraOpen by remember { mutableStateOf(false) }
    var findOpen by remember { mutableStateOf<Boolean?>(null) }
    var query by remember { mutableStateOf("") }
    var deliveryMenu by remember { mutableStateOf(false) }
    var startOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var recordsOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var historyId by remember { mutableStateOf<Long?>(null) }
    var adviceMenu by remember { mutableStateOf<Advice?>(null) }
    var adviceEdit by remember { mutableStateOf<Advice?>(null) }
    var adviceDelete by remember { mutableStateOf<Advice?>(null) }
    var lineOpen by remember { mutableStateOf<Long?>(null) }
    var photosOpen by remember { mutableStateOf<List<AdvicePhoto>?>(null) }
    var photoLine by remember { mutableStateOf<com.blacklaunch.tally.data.AdviceLine?>(null) }
    var confirmClose by remember { mutableStateOf(false) }

    fun show(text: String, action: String? = null, stamp: Boolean = false, onAction: () -> Unit = {}) {
        banner = BannerMsg(text, action, onAction, stamp)
    }
    LaunchedEffect(banner) {
        val b = banner ?: return@LaunchedEffect
        delay(if (b.action != null) 4500 else 2200)
        if (banner?.id == b.id) banner = null
    }

    val textDeleted = stringResource(R.string.deleted)
    val textDeletedN = stringResource(R.string.deleted_n)
    val textUndo = stringResource(R.string.undo)
    val textDiv = stringResource(R.string.div_zero)
    val textBig = stringResource(R.string.too_big)
    val textIncomplete = stringResource(R.string.incomplete)
    val textLong = stringResource(R.string.too_long)
    val textCopied = stringResource(R.string.copied)
    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is UiEvent.Rejected -> {
                    haptics.reject()
                    when (e.reason) {
                        UiEvent.Reason.DivByZero -> show(textDiv)
                        UiEvent.Reason.TooBig -> show(textBig)
                        UiEvent.Reason.Incomplete -> show(textIncomplete)
                        UiEvent.Reason.Long -> show(textLong)
                        UiEvent.Reason.Key -> Unit
                    }
                }
                is UiEvent.Deleted -> {
                    haptics.delete()
                    show(if (e.entries.size == 1) textDeleted else textDeletedN.format(e.entries.size), textUndo) { vm.restore(e.entries); banner = null }
                }
            }
        }
    }
    val textReadFailed = stringResource(R.string.read_failed)
    val textLineDeleted = stringResource(R.string.line_deleted)
    val textConfirmed = stringResource(R.string.line_confirmed_banner)
    val textClosed = stringResource(R.string.closed_stamp)
    val textRecord = stringResource(R.string.record_new)
    val textCameraDenied = stringResource(R.string.camera_denied)
    LaunchedEffect(Unit) {
        dvm.events.collect { e ->
            when (e) {
                is DeliveryEvent.Read -> {
                    haptics.confirm()
                    val res = context.resources
                    val parts = buildList {
                        add(if (e.number.isEmpty()) res.getString(R.string.read_page) else res.getString(R.string.advice_title, e.number))
                        add(res.getQuantityString(R.plurals.read_lines, e.added, e.added))
                        if (e.page != null && e.pages != null && e.pages > 1) add(res.getString(R.string.advice_pages, e.page, e.pages))
                        if (e.suspicious > 0) add(res.getQuantityString(R.plurals.read_check, e.suspicious, e.suspicious))
                    }
                    show(parts.joinToString(" · "))
                }
                DeliveryEvent.ReadFailed -> { haptics.reject(); show(textReadFailed) }
                is DeliveryEvent.LineDeleted -> { haptics.delete(); show(textLineDeleted, textUndo) { dvm.restore(e.line); banner = null } }
                is DeliveryEvent.Confirmed -> show(textConfirmed.format(e.line.sku.ifEmpty { "—" }), textUndo) { dvm.restore(e.line); banner = null }
                is DeliveryEvent.Closed -> { haptics.stamp(); show(if (e.records.isNotEmpty()) textRecord else textClosed, stamp = true) }
            }
        }
    }
    val cameraPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) { haptics.reject(); show(textCameraDenied) }
    }
    fun withCamera(open: () -> Unit) {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) open() else cameraPermission.launch(android.Manifest.permission.CAMERA)
    }

    // Перейшли на іншу сторінку — клавіатуру сховати, вибір кількох — закрити.
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect {
            focus.clearFocus()
            selection = null
        }
    }
    // Простий калькулятор — лише перша сторінка.
    LaunchedEffect(warehouse) { if (!warehouse && pager.currentPage != 0) pager.scrollToPage(0) }

    // «Назад»: спершу закриває вибір кількох, потім чистить пошук, потім повертає до «Рахунку», а вже тоді — вихід.
    BackHandler(enabled = selection != null) { selection = null }
    BackHandler(enabled = selection == null && pager.currentPage == 2 && query.isNotEmpty()) { query = "" }
    BackHandler(enabled = selection == null && pager.currentPage != 0 && !(pager.currentPage == 2 && query.isNotEmpty())) {
        scope.launch { pager.animateScrollToPage(0, animationSpec = PAGE_ANIM) }
    }

    fun copy(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Tally", text))
        haptics.tick()
        // Android 13+ сам показує, що скопійовано.
        if (android.os.Build.VERSION.SDK_INT < 33) show(textCopied)
    }

    fun openPallet(entry: TapeEntry) {
        if (!warehouse) return
        vm.openPallet(entry)
        scope.launch { pager.animateScrollToPage(1, animationSpec = PAGE_ANIM) }
    }

    fun openDelivery(entry: TapeEntry) {
        historyId = entry.delivery()?.deliveryId
        historyOpen = true
    }

    fun toggle(entry: TapeEntry) {
        val s = selection ?: return
        haptics.tick()
        selection = if (entry.id in s) s - entry.id else s + entry.id
    }

    val comma = decimalComma()
    val vatLabelAdd = stringResource(R.string.vat_add_label, vatRate)
    val vatLabelSub = stringResource(R.string.vat_sub_label, vatRate)
    val dialogOpen = settingsOpen || entryMenu != null || labelFor != null || deliveryMenu || adviceMenu != null || adviceEdit != null ||
        adviceDelete != null || confirmClose || startOpen || renameOpen || recordsOpen
    val backdrop = backdropAmount(dialogOpen)
    Box(Modifier.fillMaxSize().pageBackground()) {
        Column(Modifier.fillMaxSize().backdrop(backdrop).screenTop().screenBottom().imePadding()) {
            PageTabs(
                tabs = warehouse,
                position = { pager.currentPage + pager.currentPageOffsetFraction },
                selected = { pager.targetPage },
                onSettings = { settingsOpen = true },
                onPick = { scope.launch { pager.animateScrollToPage(it, animationSpec = PAGE_ANIM) } },
            )
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = PAGE_FLING),
            ) { page ->
                when (page) {
                    0 -> CalcPage(
                        vm = vm,
                        tape = tape,
                        keyHaptics = keyHaptics,
                        vatRate = vatRate,
                        onVat = { add -> if (vm.vat(add, vatRate, if (add) vatLabelAdd else vatLabelSub) && keyHaptics) haptics.confirm() },
                        selection = selection,
                        onSelect = ::toggle,
                        onCloseSelection = { selection = null },
                        onInsertSum = {
                            val chosen = tape.orEmpty().filter { it.id in selection.orEmpty() }
                            if (vm.insert(Expr.plain(vm.sum(chosen)), null)) haptics.confirm()
                            selection = null
                        },
                        onDeleteSelected = {
                            vm.delete(tape.orEmpty().filter { it.id in selection.orEmpty() })
                            selection = null
                        },
                        onTapEntry = { e ->
                            when (e.kind) {
                                TapeEntry.KIND_PALLET -> if (warehouse) { haptics.tap(); openPallet(e) }
                                TapeEntry.KIND_DELIVERY -> { haptics.tap(); openDelivery(e) }
                                else -> if (vm.insert(e.result, e.chain)) haptics.tick()
                            }
                        },
                        onEntryMenu = { haptics.longPress(); entryMenu = it },
                        onDeleteEntry = { vm.delete(listOf(it)) },
                    )
                    1 -> PalletPage(vm)
                    else -> DeliveryPage(
                        state = delivery,
                        overview = overview,
                        reading = dvm.reading,
                        query = query,
                        onQuery = { query = it },
                        onScanBarcode = { withCamera { findOpen = true } },
                        onScanText = { withCamera { findOpen = false } },
                        onNew = { startOpen = true },
                        onAddPhotos = { withCamera { cameraOpen = true } },
                        onMore = { haptics.longPress(); deliveryMenu = true },
                        onAdvice = { adviceMenu = it },
                        onLine = { focus.clearFocus(); lineOpen = it.id },
                    )
                }
            }
        }
        val state = delivery
        val openLine = lineOpen?.let { id -> state?.lines?.firstOrNull { it.id == id } }
        if (lineOpen != null && openLine == null) {
            // Рядок ще не з'явився в стані (щойно створений) — чекаємо; видалений — закриваємо.
            LaunchedEffect(lineOpen) { delay(800); if (delivery?.lines?.none { it.id == lineOpen } != false) lineOpen = null }
        }
        if (state != null && openLine != null) androidx.compose.runtime.key(openLine.id) {
            SkuScreen(
                state = state,
                line = openLine,
                readOnly = false,
                onConfirm = { d -> dvm.confirm(openLine, d); lineOpen = null; query = "" },
                onUnconfirm = { dvm.unconfirm(openLine); lineOpen = null },
                onDelete = { lineOpen = null; dvm.deleteLine(openLine) },
                onOpenPhoto = { photoLine = openLine; photosOpen = state.photos.filter { it.adviceId == openLine.adviceId } },
                onClose = { lineOpen = null },
            )
        }
        if (cameraOpen) com.blacklaunch.tally.scan.AdviceCamera(
            newFile = dvm::newPhotoFile,
            onShot = dvm::read,
            onGallery = dvm::import,
            onClose = { shots -> cameraOpen = false; dvm.cameraClosed(shots) },
        )
        findOpen?.let { barcode ->
            com.blacklaunch.tally.scan.FindCamera(
                barcode = barcode,
                onResult = { text ->
                    findOpen = null
                    val digits = text.filter { it.isLetterOrDigit() }.take(20)
                    query = digits
                    // Знайшлось рівно одне SKU — одразу його екран.
                    val st = delivery
                    val hits = st?.lines.orEmpty().filter { com.blacklaunch.tally.calc.Deliveries.match(it.sku, digits) == 2 }
                    if (hits.size == 1 && st?.advices?.none { com.blacklaunch.tally.calc.Deliveries.match(it.number, digits) > 0 } == true) lineOpen = hits[0].id
                },
                onClose = { findOpen = null },
            )
        }
        if (historyOpen) HistoryScreen(dvm, overview, historyId, onRecords = { recordsOpen = true }, onClose = { historyOpen = false; historyId = null })
        photosOpen?.let { PhotoViewer(it, onClose = { photosOpen = null; photoLine = null }, line = photoLine) }
        Banner(banner?.text, banner?.action, banner?.onAction ?: {}, stamp = banner?.stamp == true, key = banner?.id)
    }

    if (deliveryMenu) DeliveryMenu(
        open = delivery != null,
        onDismiss = { deliveryMenu = false },
        onHistory = { deliveryMenu = false; historyId = null; historyOpen = true },
        onRecords = { deliveryMenu = false; recordsOpen = true },
        onManual = { deliveryMenu = false; scope.launch { lineOpen = dvm.addManual().id } },
        onRename = { deliveryMenu = false; renameOpen = true },
        onFinish = { deliveryMenu = false; confirmClose = true },
    )
    if (startOpen) StartDialog(null, onDismiss = { startOpen = false }) { name, ramp ->
        startOpen = false
        dvm.create(name, ramp)
        withCamera { cameraOpen = true }
    }
    if (renameOpen) delivery?.delivery?.let { d ->
        StartDialog(d, onDismiss = { renameOpen = false }) { name, ramp -> renameOpen = false; dvm.rename(name, ramp) }
    }
    if (recordsOpen) RecordsDialog(DeliveryViewModel.RecordKind.entries.map { it to dvm.record(it) }) { recordsOpen = false }
    if (confirmClose) {
        val st = delivery?.let { com.blacklaunch.tally.calc.Deliveries.stats(it.advices, it.lines) }
        val left = st?.let { it.lines - it.linesDone } ?: 0
        ConfirmDialog(
            title = stringResource(R.string.close_title),
            text = stringResource(R.string.close_text) + if (left > 0) "\n\n" + androidx.compose.ui.res.pluralStringResource(R.plurals.close_left, left, left) else "",
            action = stringResource(R.string.close_action),
            tone = Tone.Confirm,
            onDismiss = { confirmClose = false },
            onConfirm = { confirmClose = false; query = ""; dvm.close() },
        )
    }
    adviceMenu?.let { a ->
        val photos = delivery?.photos.orEmpty().filter { it.adviceId == a.id }
        AdviceMenu(
            advice = a,
            photos = photos.size,
            readOnly = false,
            onDismiss = { adviceMenu = null },
            onPhotos = { adviceMenu = null; photoLine = null; photosOpen = photos },
            onAddLine = { adviceMenu = null; scope.launch { lineOpen = dvm.addLine(a).id } },
            onEdit = { adviceMenu = null; adviceEdit = a },
            onDelete = { adviceMenu = null; adviceDelete = a },
        )
    }
    adviceEdit?.let { a ->
        AdviceEditDialog(a, onDismiss = { adviceEdit = null }) { number, kg -> dvm.editAdvice(a, number, kg); adviceEdit = null }
    }
    adviceDelete?.let { a ->
        ConfirmDialog(
            title = stringResource(R.string.advice_delete_title),
            text = stringResource(R.string.advice_delete_text),
            action = stringResource(R.string.delete),
            tone = Tone.Danger,
            onDismiss = { adviceDelete = null },
            onConfirm = { adviceDelete = null; haptics.delete(); dvm.deleteAdvice(a) },
        )
    }

    if (settingsOpen) SettingsDialog(
        keyHaptics = keyHaptics,
        onKeyHaptics = onKeyHaptics,
        warehouse = warehouse,
        onWarehouse = { warehouse = it; settings.warehouse = it },
        vatRate = vatRate,
        onVatRate = { vatRate = it; settings.vatRate = it },
        photosBytes = { dvm.photosBytes() },
        onStorageChanged = { dvm.cleanup() },
        onDismiss = { settingsOpen = false },
        onLanguageChanged = onLanguageChanged,
    )
    entryMenu?.let { e ->
        EntryMenu(
            entry = e,
            comma = comma,
            warehouse = warehouse,
            onDismiss = { entryMenu = null },
            onInsert = { entryMenu = null; if (vm.insert(e.result, e.chain)) haptics.tick() },
            onRepeat = { entryMenu = null; vm.repeat(e) },
            onOpenPallet = { entryMenu = null; if (e.kind == TapeEntry.KIND_DELIVERY) openDelivery(e) else openPallet(e) },
            onCopy = {
                entryMenu = null
                copy(if (e.kind != TapeEntry.KIND_CALC) e.result else Display.number(e.result, comma).replace(Display.GROUP.toString(), ""))
            },
            onLabel = { entryMenu = null; labelFor = e },
            onSelect = { entryMenu = null; selection = setOf(e.id) },
            onDelete = { entryMenu = null; vm.delete(listOf(e)) },
        )
    }
    labelFor?.let { e ->
        LabelDialog(e.label, onDismiss = { labelFor = null }) { text ->
            vm.label(e, text)
            labelFor = null
        }
    }
}

/** Назви сторінок угорі: вибрана — підкреслена (лінія пишеться зліва направо). Шестірня — налаштування. */
@Composable
private fun PageTabs(tabs: Boolean, position: () -> Float, selected: () -> Int, onSettings: () -> Unit, onPick: (Int) -> Unit) {
    val haptics = LocalHaptics.current
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp).heightIn(min = 40.dp)) {
        // Простий калькулятор — без назв сторінок, лише шестірня.
        if (tabs) Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            listOf(R.string.page_calc, R.string.page_pallets, R.string.page_delivery).forEachIndexed { i, title ->
                val grow = remember { androidx.compose.animation.core.Animatable(if (selected() == i) 1f else 0f) }
                val shown = remember { androidx.compose.animation.core.Animatable(if (selected() == i) 1f else 0f) }
                LaunchedEffect(Unit) {
                    snapshotFlow { selected() == i }.collect { on ->
                        if (on) {
                            shown.snapTo(1f)
                            grow.snapTo(0f)
                            grow.animateTo(1f, tween(UNDERLINE_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                        } else {
                            shown.animateTo(0f, tween(UNDERLINE_OUT_MS))
                        }
                    }
                }
                Text(
                    stringResource(title),
                    color = Oled.TextPrimary,
                    fontSize = 19.sp,
                    modifier = Modifier
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { haptics.tap(); onPick(i) }
                        .drawBehind {
                            val a = shown.value
                            if (a > 0.02f) pencilStroke(size.height + 1.dp.toPx(), 0f, size.width, seed = i + 2, alpha = 0.8f * a, progress = grow.value)
                        }
                        .graphicsLayer {
                            val near = 1f - kotlin.math.abs(position() - i).coerceIn(0f, 1f)
                            alpha = 0.5f + 0.5f * near
                        }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 8.dp)
                .size(40.dp)
                .clip(CircleShape)
                .clickable { haptics.tap(); onSettings() },
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.Settings, stringResource(R.string.settings), tint = Oled.TextSecondary, size = 22.dp)
        }
    }
}

private const val UNDERLINE_MS = 320


private const val UNDERLINE_OUT_MS = 220

/** Перехід між сторінками з дотику на назву: плавний розгін і гальмування (як у QRaft). */
private val PAGE_ANIM = tween<Float>(durationMillis = 520, easing = androidx.compose.animation.core.CubicBezierEasing(0.65f, 0f, 0.35f, 1f))

/** Після свайпу — пружина без підскоку. */
private val PAGE_FLING = androidx.compose.animation.core.spring<Float>(
    dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
    stiffness = 220f,
)
