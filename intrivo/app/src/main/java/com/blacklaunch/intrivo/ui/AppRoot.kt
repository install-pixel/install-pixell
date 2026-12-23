package com.blacklaunch.intrivo.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Display
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.DeliveryEvent
import com.blacklaunch.intrivo.DeliveryViewModel
import com.blacklaunch.intrivo.data.Advice
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BannerMsg(val text: String, val action: String? = null, val onAction: () -> Unit = {}, val stamp: Boolean = false, val ms: Long = 0, val id: Long = System.nanoTime())

@Composable
fun AppRoot(dvm: DeliveryViewModel, onLanguageChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val haptics = LocalHaptics.current
    val delivery by dvm.state.collectAsStateWithLifecycle()
    val overview by dvm.overview.collectAsStateWithLifecycle()
    val rating by dvm.rating.collectAsStateWithLifecycle()

    var settingsOpen by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<BannerMsg?>(null) }
    // Доставка.
    var cameraOpen by remember { mutableStateOf(false) }
    var findOpen by remember { mutableStateOf<Boolean?>(null) }
    // Куди віддати знайдене камерою пошуку: null — пошук доставки, інакше — пошук екрана поверх (PA).
    var findTo by remember { mutableStateOf<((String) -> Unit)?>(null) }
    var query by remember { mutableStateOf("") }
    // Меню доставки — довге утримання картки на головному (з 0.9.6.1; «⋯» у доставці прибрано).
    var deliveryMenu by remember { mutableStateOf<com.blacklaunch.intrivo.data.Delivery?>(null) }
    var startOpen by remember { mutableStateOf(false) }
    var renameFor by remember { mutableStateOf<com.blacklaunch.intrivo.data.Delivery?>(null) }
    var recordsOpen by remember { mutableStateOf(false) }
    var ratingOpen by remember { mutableStateOf(false) }
    var historyOpen by remember { mutableStateOf(false) }
    var historyId by remember { mutableStateOf<Long?>(null) }
    var adviceMenu by remember { mutableStateOf<Advice?>(null) }
    // Відкритий екран PA (з 0.5) — за id, щоб бачити свіжий стан.
    var adviceOpen by remember { mutableStateOf<Long?>(null) }
    var adviceEdit by remember { mutableStateOf<Advice?>(null) }
    // «Додати PA вручну»: PA з'явиться, лише коли вписано номер (з 0.9.9.7).
    var adviceNew by remember { mutableStateOf(false) }
    // SKU, щойно додане вручну (id і що було вписано від початку), — вийшов, нічого не вписавши, — зникає.
    var newLine by remember { mutableStateOf<Pair<Long, String>?>(null) }
    // Номер PA в документах — виправити: рядки й номер, як прочитано.
    var docsFix by remember { mutableStateOf<Pair<List<Long>, String>?>(null) }
    val reading by dvm.reading.collectAsStateWithLifecycle()
    var adviceDelete by remember { mutableStateOf<Advice?>(null) }
    var lineOpen by remember { mutableStateOf<Long?>(null) }
    var photosOpen by remember { mutableStateOf<List<AdvicePhoto>?>(null) }
    var photoLine by remember { mutableStateOf<com.blacklaunch.intrivo.data.AdviceLine?>(null) }
    var closeFor by remember { mutableStateOf<com.blacklaunch.intrivo.data.Delivery?>(null) }
    // Коди для термінала: рядок, для якого відкрито.
    var codesOpen by remember { mutableStateOf<Long?>(null) }
    // Вузик для CRTN — скан штрихкоду (true) чи цифри з фото (false).
    var vshScan by remember { mutableStateOf<Boolean?>(null) }
    var protocolOpen by remember { mutableStateOf(false) }
    var protocolPa by remember { mutableStateOf<String?>(null) }
    var calcOpen by remember { mutableStateOf(false) }
    // «Новий продукт» (з 0.9.7 — кнопка біля калькулятора): що відомо там, де натиснув.
    // Довге утримання рядка SKU в PA — меню (з 0.9.7).
    var lineMenu by remember { mutableStateOf<com.blacklaunch.intrivo.data.AdviceLine?>(null) }
    var intakeFor by remember { mutableStateOf<NewProductContext?>(null) }
    var glyphOpen by remember { mutableStateOf(false) }
    val carts by dvm.carts.collectAsStateWithLifecycle()
    val skuDates by dvm.skuDates.collectAsStateWithLifecycle()
    // Відкрита доставка з минулої зміни — питаємо раз за запуск.
    var resumeAsked by remember { mutableStateOf(false) }

    // «Новий продукт»: на екрані SKU чи кодів — SKU, PA, опис і REC; на екрані PA — PA й REC; у доставці — REC;
    // на головному — нічого (дата бланка — завжди сьогодні).
    fun openNewProduct() {
        val st = delivery
        val rec = st?.delivery?.ramp?.takeIf { it > 0 }?.toString().orEmpty()
        val line = (codesOpen ?: lineOpen)?.let { id -> st?.lines?.firstOrNull { it.id == id } }
        val adviceId = line?.adviceId ?: adviceOpen
        val pa = adviceId?.let { id -> st?.advices?.firstOrNull { it.id == id }?.number }.orEmpty()
        intakeFor = NewProductContext(sku = line?.sku.orEmpty(), pa = pa, description = line?.description.orEmpty(), rec = rec)
    }

    fun addLine(a: Advice, sku: String = "") { scope.launch { val l = dvm.addLine(a, sku); newLine = l.id to sku; lineOpen = l.id } }

    fun show(text: String, action: String? = null, stamp: Boolean = false, ms: Long = 0, onAction: () -> Unit = {}) {
        banner = BannerMsg(text, action, onAction, stamp, ms)
    }
    LaunchedEffect(banner) {
        val b = banner ?: return@LaunchedEffect
        delay(if (b.ms > 0) b.ms else if (b.action != null) 4500 else 2200)
        if (banner?.id == b.id) banner = null
    }

    val textUndo = stringResource(R.string.undo)
    val textNotAdvice = stringResource(R.string.not_advice)
    val textReadFailed = stringResource(R.string.read_failed)
    val textLineDeleted = stringResource(R.string.line_deleted)
    val textConfirmed = stringResource(R.string.line_confirmed_banner)
    val textLineDone = stringResource(R.string.line_done_banner)
    val textPaDone = stringResource(R.string.pa_done_banner)
    val textAllDone = stringResource(R.string.delivery_done_banner)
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
                        if (e.page != null && e.pages != null && e.pages > 1) add(res.getString(R.string.advice_pages, e.page.toString(), e.pages))
                        if (e.suspicious > 0) add(res.getQuantityString(R.plurals.read_check, e.suspicious, e.suspicious))
                    }
                    show(parts.joinToString(" · "))
                }
                DeliveryEvent.ReadFailed -> { haptics.reject(); show(textReadFailed) }
                DeliveryEvent.NotAdvice -> { haptics.tick(); show(textNotAdvice) }
                is DeliveryEvent.DocRead -> {
                    haptics.confirm()
                    show(
                        when (e.kind) {
                            Docs.LABEL -> if (e.pallet > 0) context.getString(R.string.doc_read_label, e.pallet, e.rows) else context.getString(R.string.doc_read_label_plain, e.rows)
                            Docs.NOTE -> context.getString(R.string.doc_read_note, e.rows)
                            else -> context.getString(R.string.doc_read_tag)
                        },
                    )
                }
                is DeliveryEvent.ProtocolAdded -> show(
                    context.getString(if (e.kind == com.blacklaunch.intrivo.data.Discrepancy.SHORT) R.string.protocol_added_short else R.string.protocol_added_over, Display.number(e.qty.toString(), decimalComma()), e.sku.ifEmpty { "—" }),
                    context.getString(R.string.protocol_open), ms = 6_000,
                ) { protocolPa = null; protocolOpen = true; banner = null }
                is DeliveryEvent.Merged -> {
                    haptics.confirm()
                    // Відкритий був PA, який злили, — тепер відкритий той, у який злили.
                    if (adviceOpen != null) adviceOpen = e.into
                    show(context.getString(R.string.advice_merged, e.pa, e.moved))
                }
                is DeliveryEvent.FromDocs -> { haptics.confirm(); show(context.getString(R.string.from_docs, e.pa, e.skus)) }
                is DeliveryEvent.LineDeleted -> { haptics.delete(); show(textLineDeleted, textUndo, ms = com.blacklaunch.intrivo.DELETE_UNDO_MS) { dvm.undoDeleteLine(e.line); banner = null } }
                is DeliveryEvent.AdviceDeleted -> {
                    haptics.delete()
                    show(context.getString(R.string.advice_deleted, e.advice.number.ifEmpty { "—" }), textUndo, ms = com.blacklaunch.intrivo.DELETE_UNDO_MS) { dvm.undoDeleteAdvice(e.advice); banner = null }
                }
                is DeliveryEvent.Confirmed -> {
                    // Закрито PA / усю доставку (з 1.0) — тим самим повідомленням, де й «прийнято», і відчутним стуком.
                    val sku = e.line.sku.ifEmpty { "—" }
                    val text = (if (e.qty > 0) textConfirmed.format(sku, Display.number(e.qty.toString(), decimalComma())) else textLineDone.format(sku)) +
                        when {
                            e.allDone -> "\n" + textAllDone
                            e.paDone != null -> "\n" + textPaDone.format(e.paDone)
                            else -> ""
                        }
                    if (e.paDone != null) haptics.stamp()
                    show(text, textUndo) { dvm.undoReceipt(e.line, e.receipt); banner = null }
                }
                is DeliveryEvent.Skipped -> {
                    val text = context.getString(if (e.on) R.string.skipped_banner else R.string.unskipped_banner, e.line.sku.ifEmpty { "—" }) +
                        when {
                            e.allDone -> "\n" + textAllDone
                            e.paDone != null -> "\n" + textPaDone.format(e.paDone)
                            else -> ""
                        }
                    if (e.paDone != null) haptics.stamp()
                    show(text, textUndo) { dvm.restore(e.line); banner = null }
                }
                is DeliveryEvent.QtyTaken -> show(
                    context.getString(R.string.qty_taken_banner, Display.number(e.qty.toString(), decimalComma()), e.line.sku.ifEmpty { "—" }), textUndo,
                ) { dvm.restore(e.line); banner = null }
                is DeliveryEvent.CartForgot -> { haptics.delete(); show(context.getString(R.string.cart_forgot, e.vsh), textUndo) { dvm.restoreCart(e.vsh); banner = null } }
                is DeliveryEvent.DeliveryDeleted -> {
                    haptics.delete()
                    show(context.getString(R.string.delivery_deleted, e.name), textUndo, ms = com.blacklaunch.intrivo.DELETE_UNDO_MS) { dvm.undoDelete(e.id); banner = null }
                }
                is DeliveryEvent.Closed -> {
                    // Скільки палет було саме в цій доставці (з 0.9.9.5 — число рахувалось, але не показувалось).
                    haptics.stamp()
                    show((if (e.records.isNotEmpty()) textRecord else textClosed) + " · " + context.resources.getQuantityString(R.plurals.pallets_n, e.pallets.toInt(), Display.number(e.pallets.toString(), decimalComma())), textUndo, stamp = true, ms = com.blacklaunch.intrivo.DELETE_UNDO_MS) { dvm.reopen(e.id); banner = null }
                }
                is DeliveryEvent.Reopened -> { haptics.confirm(); historyOpen = false; historyId = null; show(context.getString(R.string.delivery_reopened, e.name)) }
                is DeliveryEvent.PhotoDeleted -> { haptics.delete(); show(context.getString(R.string.photo_deleted), textUndo, ms = com.blacklaunch.intrivo.DELETE_UNDO_MS) { dvm.undoDeletePhoto(e); banner = null } }
                is DeliveryEvent.PhotosDeleted -> { haptics.delete(); show(context.getString(R.string.photos_deleted, e.items.size), textUndo, ms = com.blacklaunch.intrivo.DELETE_UNDO_MS) { e.items.forEach { dvm.undoDeletePhoto(it) }; banner = null } }
                is DeliveryEvent.DocsDismissed -> show(context.getString(R.string.docs_dismissed, e.pa), textUndo, ms = com.blacklaunch.intrivo.DELETE_UNDO_MS) { dvm.undoDismissDocs(e); banner = null }
                is DeliveryEvent.LineReset -> { haptics.delete(); show(context.getString(R.string.line_reset, e.line.sku.ifEmpty { "—" }), textUndo, ms = com.blacklaunch.intrivo.DELETE_UNDO_MS) { dvm.undoReset(e); banner = null } }
            }
        }
    }
    // Що відкрити, коли дозволять камеру (щоб після «Дозволити» не тиснути кнопку вдруге).
    var afterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }
    val cameraPermission = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok ->
        val then = afterPermission
        afterPermission = null
        if (ok) then?.invoke() else { haptics.reject(); show(textCameraDenied) }
    }
    fun withCamera(open: () -> Unit) {
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) open() else { afterPermission = open; cameraPermission.launch(android.Manifest.permission.CAMERA) }
    }

    // «Назад»: спершу чистить пошук, а вже тоді — вихід.
    BackHandler(enabled = query.isNotEmpty()) { query = "" }
    // З доставки — на головний (список доставок).
    BackHandler(enabled = query.isEmpty() && delivery != null) { dvm.select(null) }

    // «Що нового» — раз після встановлення кожної версії (з 0.9.9.8); знову — з довідки.
    val appSettings = remember { com.blacklaunch.intrivo.settings.AppSettings(context) }
    val version = remember { appVersion(context) }
    var newsOpen by remember { mutableStateOf(appSettings.newsSeen < version.first) }
    // Вікно «Доставка з минулої зміни» — теж вікно: фон під ним розмитий, як під іншими.
    val resumeOpen = delivery?.delivery?.let { !resumeAsked && dvm.fromLastShift(it) } == true
    val dialogOpen = settingsOpen || deliveryMenu != null || adviceMenu != null || adviceEdit != null || adviceNew || docsFix != null ||
        adviceDelete != null || lineMenu != null || closeFor != null || startOpen || renameFor != null || recordsOpen || resumeOpen || newsOpen
    val backdrop = backdropAmount(dialogOpen)
    Box(Modifier.fillMaxSize().pageBackground()) {
        Column(Modifier.fillMaxSize().backdrop(backdrop).screenTop().screenBottom().imePadding()) {
            TopBar(onSettings = { settingsOpen = true }, calcOn = calcOpen, onCalc = { calcOpen = !calcOpen }, onNewProduct = { openNewProduct() }, onTitle = if (delivery == null) ({ ratingOpen = true }) else null, rating = rating, onGlyph = { glyphOpen = true })
            if (delivery == null) Box(Modifier.weight(1f)) {
                HomePage(
                    overview = overview,
                    onOpen = { haptics.tap(); resumeAsked = false; dvm.select(it.id) },
                    onDelete = { dvm.deleteDelivery(it.id, it.title()) },
                    onMenu = { deliveryMenu = it },
                    onClosed = { haptics.tap(); historyId = it.id; historyOpen = true },
                    onNew = { startOpen = true },
                    onCamera = { give -> withCamera { findTo = give; findOpen = true } },
                )
            } else Box(Modifier.weight(1f)) { DeliveryPage(
                state = delivery,
                overview = overview,
                query = query,
                onQuery = { query = it },
                onCamera = { withCamera { findTo = null; findOpen = true } },
                onNew = { startOpen = true },
                onAddPhotos = { withCamera { cameraOpen = true } },
                onAdvice = { haptics.tap(); adviceOpen = it.id },
                onLine = { focus.clearFocus(); lineOpen = it.id },
                onOthers = { photoLine = null; photosOpen = it },
                onFromDocs = { dvm.adviceFromDocs(it) },
                onAddLine = { a, sku -> focus.clearFocus(); addLine(a, sku) },
                onProtocol = { pa -> haptics.tap(); protocolPa = pa; protocolOpen = true },
                onAddAdvice = { haptics.tap(); adviceNew = true },
                onBack = { query = ""; dvm.select(null) },
                onAdviceMenu = { adviceMenu = it },
                onDeleteAdvice = { dvm.deleteAdviceLater(it) },
                onDeleteLine = { dvm.deleteLine(it) },
                onFixDocs = { ids, pa -> docsFix = ids to pa },
                onDismissDocs = { ids, pa -> dvm.dismissDocs(ids, pa) },
                onDeletePhotos = { dvm.deletePhotos(it) },
                reading = delivery?.let { reading[it.delivery.id] } ?: 0,
            ) }
        }
        val state = delivery
        val openAdvice = adviceOpen?.let { id -> state?.advices?.firstOrNull { it.id == id } }
        if (state == null || (adviceOpen != null && openAdvice == null)) LaunchedEffect(adviceOpen) { adviceOpen = null }
        if (state != null && openAdvice != null) androidx.compose.runtime.key(openAdvice.id) {
            AdviceScreen(
                state = state,
                advice = openAdvice,
                onLine = { focus.clearFocus(); lineOpen = it.id },
                onPhotos = { list, l -> photoLine = l; photosOpen = list },
                onTake = { l, q -> dvm.takeQty(l.id, q) },
                onSkip = { l, on -> dvm.skip(l.id, on) },
                onEdit = { haptics.tap(); adviceEdit = openAdvice },
                onClose = { adviceOpen = null },
                modifier = Modifier.backdrop(backdrop),
                onAddLine = { addLine(openAdvice) },
                onLineMenu = { lineMenu = it },
                onDeleteLine = { dvm.deleteLine(it) },
                readOnly = state.delivery.closedAt != null,
                onCamera = { give -> withCamera { findTo = give; findOpen = true } },
            )
        }
        val openLine = lineOpen?.let { id -> state?.lines?.firstOrNull { it.id == id } }
        if (lineOpen != null && openLine == null) {
            // Рядок ще не з'явився в стані (щойно створений) — чекаємо; видалений — закриваємо.
            LaunchedEffect(lineOpen) { delay(800); if (delivery?.lines?.none { it.id == lineOpen } != false) lineOpen = null }
        }
        if (state != null && openLine != null) androidx.compose.runtime.key(openLine.id) {
            SkuScreen(
                state = state,
                line = openLine,
                readOnly = state.delivery.closedAt != null,
                defaultOnPallets = state.delivery.onPallets,
                onConfirm = { d -> dvm.save(openLine, d); codesOpen = openLine.id; lineOpen = null; query = "" },
                onChecked = { dvm.checked(openLine.id) },
                onTake = { q -> dvm.takeQty(openLine.id, q) },
                onSkip = { on -> dvm.skip(openLine.id, on) },
                onSaveEdits = { d, c -> dvm.saveEdits(openLine, d, c) },
                onDiscrepancy = { k, q, t -> dvm.discrepancy(openLine, k, q, t) },
                onDeleteDiscrepancy = { dvm.deleteDiscrepancy(it) },
                onDeleteReceipt = { dvm.deleteReceipt(openLine, it) },
                onOpenPhoto = {
                    photoLine = openLine
                    // Сторінки преадвайсу + наклейки й деліверки, де є це SKU (гортаєш і звіряєш), фото рядка — першим.
                    val docPhotos = state.others.filter { p -> p.id == openLine.photoId || (openLine.sku.isNotEmpty() && state.docs.any { it.photoId == p.id && it.sku == openLine.sku }) }
                    photosOpen = (state.photos.filter { it.adviceId == openLine.adviceId } + docPhotos).distinctBy { it.id }
                },
                onClose = {
                    lineOpen = null
                    newLine?.takeIf { it.first == openLine.id }?.let { (id, sku) -> dvm.dropIfEmpty(id, sku) }
                    newLine = null
                },
            )
        }
        val codesLine = codesOpen?.let { id -> state?.lines?.firstOrNull { it.id == id } }
        if (state != null && codesLine != null && state.delivery.closedAt != null) LaunchedEffect(codesLine.id) { codesOpen = null }
        if (state != null && codesLine != null && state.delivery.closedAt == null) androidx.compose.runtime.key(codesLine.id) {
            CodesScreen(
                state = state,
                line = codesLine,
                carts = carts,
                onStarted = { dvm.started(codesLine.id) },
                onDone = { d -> dvm.received(codesLine.id, d); codesOpen = null },
                onPart = { d, tags -> dvm.received(codesLine.id, d, tags); codesOpen = null },
                // «Назад» з кодів — у форму SKU (з 0.9.9.4): там виправити CRTN / вузик чи групи; звідти — уже в PA.
                onClose = { codesOpen = null; lineOpen = codesLine.id },
                onDate = { d -> dvm.setDate(codesLine.id, d) },
                askDate = codesLine.sku in skuDates,
                onVsh = { dvm.setVsh(it) },
                onScanVsh = { b -> withCamera { vshScan = b } },
                onForgetVsh = { dvm.forgetCart(it) },
            )
        }
        // «Новий продукт» — INTAKE з SKU, PA, описом і REC доставки (з 0.9).
        intakeFor?.let { c ->
            Box(Modifier.fillMaxSize().blockTouches()) {
                com.blacklaunch.intrivo.intake.IntakeHost(
                    sku = c.sku,
                    pa = c.pa,
                    description = c.description,
                    rec = c.rec,
                    onClose = { intakeFor = null },
                )
            }
        }
        // Коди QR — уся програма Glyph (з 0.9.9); «Назад» — туди, звідки прийшли.
        if (glyphOpen) Box(Modifier.fillMaxSize().blockTouches()) {
            com.blacklaunch.intrivo.glyph.GlyphHost(onClose = { glyphOpen = false }) { onGlyphSettings ->
                // Ті самі значки, що скрізь; шестірня — налаштування кодів, QR підсвічений і закриває коди.
                TopButtons(onGlyphSettings, calcOpen, { calcOpen = !calcOpen }, { glyphOpen = false; openNewProduct() }, onGlyph = { glyphOpen = false }, glyphOn = true, tools = false)
            }
        }
        if (protocolOpen && state != null) ProtocolScreen(state, onDelete = { haptics.delete(); dvm.deleteDiscrepancy(it) }, onClose = { protocolOpen = false }, pa = protocolPa)
        vshScan?.let { barcode ->
            com.blacklaunch.intrivo.scan.FindCamera(
                barcode = barcode,
                onResult = { text ->
                    vshScan = null
                    val v = vshFrom(text)
                    if (v.isNotEmpty()) dvm.setVsh(v) else { haptics.reject(); show(context.getString(R.string.not_cart, text.take(30))) }
                },
                onClose = { vshScan = null },
            )
        }
        if (cameraOpen) com.blacklaunch.intrivo.scan.AdviceCamera(
            newFile = dvm::newPhotoFile,
            onShot = { dvm.read(it) },
            onGallery = dvm::import,
            onClose = { shots -> cameraOpen = false; dvm.cameraClosed(shots) },
        )
        findOpen?.let { barcode ->
            com.blacklaunch.intrivo.scan.FindCamera(
                digitsOnly = true,
                barcode = barcode,
                onResult = { text ->
                    findOpen = null
                    val digits = text.filter { it.isLetterOrDigit() }.take(20)
                    val to = findTo
                    findTo = null
                    if (to != null) { to(digits); return@FindCamera }
                    query = digits
                    // Знайшлось рівно одне SKU — одразу його екран.
                    val st = delivery
                    val hits = st?.lines.orEmpty().filter { com.blacklaunch.intrivo.calc.Deliveries.match(it.sku, digits) == 2 }
                    if (hits.size == 1 && st?.advices?.none { com.blacklaunch.intrivo.calc.Deliveries.match(it.number, digits) > 0 } == true) lineOpen = hits[0].id
                },
                onClose = { findOpen = null; findTo = null },
            )
        }
        if (ratingOpen) RatingScreen(rating, DeliveryViewModel.RecordKind.entries.map { it to dvm.record(it) }) { ratingOpen = false }
        if (historyOpen) HistoryScreen(dvm, overview, historyId, onRecords = { recordsOpen = true }, onClose = { historyOpen = false; historyId = null })
        photosOpen?.let { PhotoViewer(it, onClose = { photosOpen = null; photoLine = null }, line = photoLine, state = delivery,
            onDelete = if (delivery?.delivery?.let { d -> d.closedAt == null } != true) null else ({ p ->
                dvm.deletePhoto(p)
                photosOpen = photosOpen?.filter { x -> x.id != p.id }?.takeIf { l -> l.isNotEmpty() }
            }),
            onReread = { p -> dvm.reread(p); photosOpen = photosOpen?.filter { x -> x.id != p.id }?.takeIf { l -> l.isNotEmpty() } },
        ) }
        // Калькулятор на будь-якому екрані (з 0.9): на екранах поверх головного — кнопка в правому верхньому куті.
        // Значки вгорі — лише там, де вони стануть у пригоді під час приймання (з 0.9.9.3): головний, доставка, PA, SKU,
        // коди. Протокол, історія, рейтинг, перегляд фото, калькулятор, новий продукт, коди QR — лише «Назад».
        val overScreen = (lineOpen != null || codesOpen != null || adviceOpen != null) && !protocolOpen && !historyOpen && !ratingOpen
        if (overScreen && intakeFor == null && !glyphOpen && photosOpen == null && viewersOpen == 0 && !cameraOpen && findOpen == null && vshScan == null) {
            Box(Modifier.fillMaxWidth().screenTop().padding(top = TOP_PAD).height(TOP_ROW)) {
                TopButtons({ settingsOpen = true }, calcOpen, { calcOpen = !calcOpen }, { openNewProduct() }, Modifier.align(Alignment.CenterEnd), onGlyph = { glyphOpen = true })
            }
        }
        com.blacklaunch.intrivo.tally.TallySheet(calcOpen) { calcOpen = false }
        Banner(banner?.text, banner?.action, banner?.onAction ?: {}, stamp = banner?.stamp == true, key = banner?.id)
    }

    deliveryMenu?.let { d ->
        DeliveryMenu(
            open = d.closedAt == null,
            onDismiss = { deliveryMenu = null },
            onRename = { deliveryMenu = null; renameFor = d },
            onFinish = { deliveryMenu = null; closeFor = d },
            onDelete = { deliveryMenu = null; query = ""; dvm.deleteDelivery(d.id, d.title()) },
            onPallets = d.onPallets,
            onMode = { deliveryMenu = null; dvm.setMode(d.id, !d.onPallets) },
            onReopen = { deliveryMenu = null; dvm.reopen(d.id) },
        )
    }
    if (startOpen) StartDialog(null, onDismiss = { startOpen = false }) { name, ramp, onPallets ->
        startOpen = false
        dvm.create(name, ramp, onPallets)
        withCamera { cameraOpen = true }
    }
    renameFor?.let { d ->
        StartDialog(d, onDismiss = { renameFor = null }) { name, ramp, _ -> renameFor = null; dvm.rename(name, ramp, d.id) }
    }
    if (recordsOpen) RecordsDialog(DeliveryViewModel.RecordKind.entries.map { it to dvm.record(it) }) { recordsOpen = false }
    closeFor?.let { d ->
        val o = overview
        val ids = o?.advices.orEmpty().filter { it.deliveryId == d.id }
        val st = com.blacklaunch.intrivo.calc.Deliveries.stats(ids, o?.lines.orEmpty().filter { l -> ids.any { it.id == l.adviceId } })
        val left = st.lines - st.linesDone
        // Палети саме цієї доставки (прийоми ONEWAY, без вузиків) — щоб переписати в папери до закриття (з 0.9.9.5).
        val pallets = o?.receipts.orEmpty().filter { it.deliveryId == d.id && !it.cart }.sumOf { it.pallets }
        ConfirmDialog(
            title = stringResource(R.string.close_title),
            text = stringResource(R.string.close_pallets, Display.number(pallets.toString(), decimalComma())) + "\n\n" + stringResource(R.string.close_text) + if (left > 0) "\n\n" + androidx.compose.ui.res.pluralStringResource(R.plurals.close_left, left, left) else "",
            action = stringResource(R.string.close_action),
            tone = Tone.Confirm,
            onDismiss = { closeFor = null },
            onConfirm = { closeFor = null; query = ""; dvm.close(id = d.id) },
        )
    }
    lineMenu?.let { l ->
        val disc = delivery?.discrepancies.orEmpty().any { it.lineId == l.id }
        SheetDialog(onDismissRequest = { lineMenu = null }, title = stringResource(R.string.line_title_sku, l.sku.ifEmpty { "—" }), menu = true) {
            // «Не приїхало» — вручну (з 0.9.9.8); щось уже прийнято чи записано — лише «Брак» на екрані SKU.
            if (l.skipped) MenuRow(Glyph.Undo, stringResource(R.string.chk_unskip), { lineMenu = null; dvm.skip(l.id, false) })
            else if (l.received <= 0 && !disc) MenuRow(Glyph.Close, stringResource(R.string.chk_skip), { lineMenu = null; dvm.skip(l.id, true) })
            if ((l.done && !l.skipped) || l.received > 0 || disc) MenuRow(Glyph.Undo, stringResource(R.string.line_unconfirm), { lineMenu = null; dvm.unconfirm(l) })
            MenuRow(Glyph.Delete, stringResource(R.string.line_delete), { lineMenu = null; dvm.deleteLine(l) }, tone = Tone.Danger)
        }
    }
    adviceMenu?.let { a ->
        val photos = delivery?.photos.orEmpty().filter { it.adviceId == a.id }
        AdviceMenu(
            advice = a,
            photos = photos.size,
            readOnly = delivery?.delivery?.closedAt != null,
            onDismiss = { adviceMenu = null },
            onPhotos = { adviceMenu = null; photoLine = null; photosOpen = photos },
            onAddLine = { adviceMenu = null; addLine(a) },
            onEdit = { adviceMenu = null; adviceEdit = a },
            onDelete = { adviceMenu = null; adviceOpen = null; adviceDelete = a },
        )
    }
    adviceEdit?.let { a ->
        AdviceEditDialog(a, onDismiss = { adviceEdit = null }, mergeHint = { mergeHint(context.resources, delivery, a, it) }) { number, kg -> dvm.editAdvice(a, number, kg); adviceEdit = null }
    }
    if (adviceNew) AdviceEditDialog(Advice(deliveryId = 0, number = "", createdAt = 0), onDismiss = { adviceNew = false }) { number, kg ->
        adviceNew = false
        if (number.isNotBlank()) scope.launch { adviceOpen = dvm.addAdvice(number, kg).id }
    }
    docsFix?.let { (ids, pa) -> DocPaDialog(pa, onDismiss = { docsFix = null }) { docsFix = null; dvm.fixDocPa(ids, it) } }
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

    // Після питання про доставку з минулої зміни, не поверх нього.
    if (newsOpen && !resumeOpen) NewsDialog(version.second) { newsOpen = false; appSettings.newsSeen = version.first }

    if (settingsOpen) SettingsDialog(
        photosBytes = { dvm.photosBytes() },
        onStorageChanged = { dvm.cleanup() },
        onDismiss = { settingsOpen = false },
        onLanguageChanged = onLanguageChanged,
    )
    // Доставку лишили відкритою з минулої зміни: продовжити (ніч не рахуємо) чи закрити як є (кінець — остання дія).
    val open = delivery?.delivery
    if (!resumeAsked && open != null && dvm.fromLastShift(open)) {
        ConfirmDialog(
            title = stringResource(R.string.resume_title),
            text = stringResource(R.string.resume_text, open.title()),
            action = stringResource(R.string.resume_continue),
            tone = Tone.Confirm,
            dismissText = stringResource(R.string.resume_close),
            onDismissButton = { resumeAsked = true; dvm.close(open.lastActiveAt) },
            onDismiss = { resumeAsked = true; dvm.resume() },
            onConfirm = { resumeAsked = true; dvm.resume() },
        )
    } else if (open != null) {
        LaunchedEffect(open.id) { resumeAsked = true }
    }
}

/** Угорі: назва доставки зліва — у самій сторінці; тут лише шестірня праворуч. */
@Composable
private fun TopBar(onSettings: () -> Unit, calcOn: Boolean = false, onCalc: () -> Unit = {}, onNewProduct: () -> Unit = {}, onTitle: (() -> Unit)? = null, rating: com.blacklaunch.intrivo.calc.RatingState? = null, onGlyph: () -> Unit = {}) {
    val haptics = LocalHaptics.current
    Box(Modifier.fillMaxWidth().padding(top = TOP_PAD, bottom = 6.dp).height(TOP_ROW)) {
        // Назва — лише на головному (з 0.9.4.2); під нею рейтинг «3,4 · Вмілий», дотик — екран рейтингу (з 0.9.5).
        if (onTitle != null) Column(
            // Ліворуч (з 0.9.9): посередині назва налазила б на чотири кнопки праворуч.
            Modifier.align(Alignment.CenterStart).padding(start = 10.dp).clip(RoundedCornerShape(10.dp)).clickable { haptics.tap(); onTitle() }.padding(horizontal = 10.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(stringResource(R.string.app_name), color = Oled.TextPrimary, fontSize = 17.sp, lineHeight = 19.sp)
            if (rating != null) Text(ratingLine(rating), color = Oled.TextSecondary, fontSize = 12.sp, lineHeight = 14.sp)
        }
        TopButtons(onSettings, calcOn, onCalc, onNewProduct, Modifier.align(Alignment.CenterEnd), onGlyph = onGlyph)
    }
}

/**
 * «Новий продукт», калькулятор і шестерня — на всіх екранах в одних і тих самих точках (з 0.9.4.2; «Новий продукт» —
 * з 0.9.7, ліворуч від калькулятора).
 */
@Composable
internal fun TopButtons(onSettings: () -> Unit, calcOn: Boolean, onCalc: () -> Unit, onNewProduct: () -> Unit, modifier: Modifier = Modifier, onGlyph: () -> Unit = {}, glyphOn: Boolean = false, tools: Boolean = true) {
    val haptics = LocalHaptics.current
    Row(modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        // [tools] = false — у доповненні (коди QR): лише його шестірня, на тому самому місці; решта не потрібна.
        if (!tools) {
            Box(Modifier.size(40.dp).clip(CircleShape).clickable { haptics.tap(); onSettings() }, contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.Settings, stringResource(R.string.settings), tint = Oled.TextSecondary, size = 22.dp)
            }
            return@Row
        }
        // Коди QR (Glyph усередині, з 0.9.9) — крайній ліворуч, перед новим продуктом.
        Box(Modifier.size(40.dp).clip(CircleShape).clickable { haptics.tap(); onGlyph() }, contentAlignment = Alignment.Center) {
            GlyphIcon(Glyph.ScanQr, stringResource(R.string.glyph_open), tint = if (glyphOn) SelectedInk else Oled.TextSecondary, size = 22.dp)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).clickable { haptics.tap(); onNewProduct() }, contentAlignment = Alignment.Center) {
            GlyphIcon(Glyph.Box, stringResource(R.string.new_product), tint = Oled.TextSecondary, size = 22.dp)
        }
        com.blacklaunch.intrivo.tally.CalcButton(calcOn, stringResource(R.string.calc_open), onCalc)
        Box(Modifier.size(40.dp).clip(CircleShape).clickable { haptics.tap(); onSettings() }, contentAlignment = Alignment.Center) {
            GlyphIcon(Glyph.Settings, stringResource(R.string.settings), tint = Oled.TextSecondary, size = 22.dp)
        }
    }
}

/** Що вписати в бланк нового продукту: лише відоме з місця, звідки натиснули (порожнє — невідоме). */
data class NewProductContext(val sku: String = "", val pa: String = "", val description: String = "", val rec: String = "")

private val TOP_PAD = 10.dp
private val TOP_ROW = 40.dp
