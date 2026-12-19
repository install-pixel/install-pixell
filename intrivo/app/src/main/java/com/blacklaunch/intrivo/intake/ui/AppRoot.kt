package com.blacklaunch.intrivo.intake.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.intrivo.intake.PaletaViewModel
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.intake.UiEvent
import com.blacklaunch.intrivo.intake.data.ProductCard
import com.blacklaunch.intrivo.intake.scan.CameraScreen
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground
import com.blacklaunch.intrivo.intake.view
import com.blacklaunch.intrivo.intake.sameBoxAs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BannerMsg(val text: String, val action: String? = null, val onAction: () -> Unit = {}, val stamp: Boolean = false, val id: Long = System.nanoTime())

/** Куди піде засканований номер. */
private enum class ScanTarget { Sku, Search }

@Composable
fun AppRoot(vm: PaletaViewModel, incoming: android.net.Uri? = null, onIncomingConsumed: () -> Unit = {}, onLanguageChanged: () -> Unit, onClose: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val cards by vm.cards.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = 0) { 2 }

    var settingsOpen by remember { mutableStateOf(false) }
    var limitDialog by remember { mutableStateOf<LimitDialog?>(null) }
    var cardMenu by remember { mutableStateOf<ProductCard?>(null) }
    var detail by remember { mutableStateOf<ProductCard?>(null) }
    var scanFor by rememberSaveable { mutableStateOf<ScanTarget?>(null) }
    var pendingScan by remember { mutableStateOf<ScanTarget?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var searching by rememberSaveable { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = searching || query.isNotEmpty()) { searching = false; query = "" }
    var banner by remember { mutableStateOf<BannerMsg?>(null) }

    fun show(text: String, action: String? = null, stamp: Boolean = false, onAction: () -> Unit = {}) {
        banner = BannerMsg(text, action, onAction, stamp)
    }
    val haptics = LocalHaptics.current
    LaunchedEffect(banner) {
        val b = banner ?: return@LaunchedEffect
        delay(if (b.action != null) 4500 else 2200)
        if (banner?.id == b.id) banner = null
    }

    val res = context.resources
    val textOpen = stringResource(R.string.ik_open)
    val textNoSku = stringResource(R.string.ik_no_sku)
    var skuExists by remember { mutableStateOf<ProductCard?>(null) }
    val textReset = stringResource(R.string.ik_layout_reset)
    val textNoRoom = stringResource(R.string.ik_no_room)
    val textNoRotate = stringResource(R.string.ik_no_rotate_room)
    val textOnly = stringResource(R.string.ik_only_variant)
    val textDeleted = stringResource(R.string.ik_deleted)
    val textUndo = stringResource(R.string.undo)
    val textNoCamera = stringResource(R.string.ik_camera_denied)
    val variantFormat = stringResource(R.string.ik_variant_n)
    val variant2Format = stringResource(R.string.ik_variant_n_layer2)
    val textBest = stringResource(R.string.ik_best_restored)
    val bestFormat = stringResource(R.string.ik_best_restored_n)
    val textOrientNoFit = stringResource(R.string.ik_orientation_no_fit)
    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                // Збережено — поля вже чисті (вписуй наступний); видно, що саме збереглось. «Виправити» — назад у поля.
                is UiEvent.Saved -> {
                    haptics.confirm()
                    val c = e.card
                    val boxes = res.getQuantityString(R.plurals.ik_tally_boxes, c.boxes, c.boxes)
                    val name = c.sku.ifBlank { textNoSku }
                    val text = res.getString(if (e.updated) R.string.ik_saved_updated else R.string.ik_saved_sku, name, boxes)
                    // Без «Виправити»: редагувати можна будь-коли з історії — банер лише каже, що збережено.
                    show(text)
                }
                is UiEvent.AlreadySaved -> { haptics.reject(); show(res.getString(R.string.ik_already_saved, e.card.sku), textOpen) { detail = e.card; banner = null } }
                is UiEvent.SkuExists -> { haptics.reject(); skuExists = e.card }
                is UiEvent.Editing -> show(res.getString(R.string.ik_editing_now, e.card.sku.ifBlank { textNoSku }))
                is UiEvent.Template -> show(res.getString(R.string.ik_template_now, e.card.sku.ifBlank { textNoSku }))
                is UiEvent.DropBack -> { haptics.reject(); show(res.getString(when (e.why) { 0 -> R.string.ik_drop_back_overlap; 1 -> R.string.ik_drop_back_outside; else -> R.string.ik_drop_back_support })) }
                is UiEvent.LayersOff -> show(res.getString(when (e.why) { 0 -> R.string.ik_layers_off_same; 1 -> R.string.ik_layers_off_sheet; else -> R.string.ik_layers_off_one }))
                UiEvent.LayoutReset -> show(textReset)
                UiEvent.NoRoom -> { haptics.reject(); show(textNoRoom) }
                UiEvent.NoRotateRoom -> { haptics.reject(); show(textNoRotate) }
                UiEvent.OnlyVariant -> show(textOnly)
                is UiEvent.Variant -> show(String.format(if (e.layer2) variant2Format else variantFormat, e.index, e.total))
                is UiEvent.BestRestored -> show(if (e.total > 1) String.format(bestFormat, e.total) else textBest)
                UiEvent.OrientationNoFit -> show(textOrientNoFit)
                is UiEvent.Deleted -> { haptics.delete(); show(textDeleted, textUndo) { vm.restore(e.card); banner = null } }
            }
        }
    }
    // Перейшли на іншу сторінку — клавіатуру сховати.
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { focus.clearFocus() } }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scanFor = pendingScan else show(textNoCamera)
        pendingScan = null
    }
    fun scan(target: ScanTarget) {
        focus.clearFocus()
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            scanFor = target
        } else {
            pendingScan = target
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    // Поділитися: текст картки (прочитає будь-хто) і файл картки — у кого є INTAKE, дотиком відкриє її у своїй історії.
    fun share(card: ProductCard) {
        val text = cardText(context, card.view())
        scope.launch {
            val safe = card.sku.ifBlank { "card" }.replace(Regex("[^A-Za-z0-9._-]"), "_").take(40)
            val file = java.io.File(context.cacheDir, "shared/INTAKE-$safe.json")
            val uri = runCatching {
                vm.writeCard(card, file)
                androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
            }.getOrNull()
            val intent = Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_TEXT, text)
                if (uri != null) {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    clipData = android.content.ClipData.newRawUri(null, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } else {
                    type = "text/plain"
                }
            }
            runCatching { context.startActivity(Intent.createChooser(intent, null)) }
        }
    }

    // Резервна копія: файл вибирає користувач (системне вікно), доступ — лише до нього.
    val textExported = stringResource(R.string.ik_backup_exported)
    val textImported = stringResource(R.string.ik_backup_imported)
    val textBadFile = stringResource(R.string.ik_backup_bad_file)
    val textReceived = stringResource(R.string.ik_received_card)
    val textKnown = stringResource(R.string.ik_received_known)
    val exportFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val n = runCatching { context.contentResolver.openOutputStream(uri)?.use { vm.exportTo(it) } }.getOrNull()
            show(if (n != null) textExported.format(n) else textBadFile)
        }
    }
    // Відкрити файл (резервну копію чи картку від колеги): одна картка — одразу показати її; кілька — скільки додано.
    fun importUri(uri: android.net.Uri) {
        scope.launch {
            val r = runCatching { context.contentResolver.openInputStream(uri)?.use { vm.importFrom(it) } }.getOrNull()
            when {
                r == null -> { haptics.reject(); show(textBadFile) }
                r.added.size + r.known.size == 1 -> {
                    val card = (r.added + r.known).first()
                    if (r.added.isNotEmpty()) haptics.confirm()
                    show((if (r.added.isNotEmpty()) textReceived else textKnown).format(card.sku.ifBlank { textNoSku }))
                    detail = card
                }
                else -> { haptics.confirm(); show(textImported.format(r.added.size)) }
            }
        }
    }
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri(uri)
    }
    LaunchedEffect(incoming) {
        val uri = incoming ?: return@LaunchedEffect
        onIncomingConsumed()
        importUri(uri)
    }

    fun toEditor() {
        detail = null
        cardMenu = null
        scope.launch { pager.animateScrollToPage(0, animationSpec = PAGE_ANIM) }
    }
    fun edit(card: ProductCard) { vm.edit(card, decimalComma()); toEditor() }
    fun template(card: ProductCard) { vm.template(card, decimalComma()); toEditor() }
    fun takeFrom(card: ProductCard) { vm.takeFrom(card, decimalComma()); detail = null }

    fun delete(card: ProductCard) {
        detail = null
        cardMenu = null
        vm.delete(card)
    }

    // Цей SKU уже є в історії — підказка під полем.
    val skuNow = vm.sku.trim()
    val editingId = vm.editing?.id
    val eanNow = vm.ean.trim()
    val known = remember(cards, skuNow, eanNow, editingId) {
        if (skuNow.isEmpty() && eanNow.isEmpty()) null
        else cards?.firstOrNull { it.id != editingId && ((skuNow.isNotEmpty() && it.sku.equals(skuNow, ignoreCase = true)) || (eanNow.isNotEmpty() && it.ean == eanNow)) }
    }
    // Така сама коробка вже є (±1 см, ±5 % ваги) — можна взяти готову розкладку.
    val dimsNow = vm.boxDims
    val gNow = vm.boxG
    val similar = remember(cards, dimsNow, gNow, editingId) {
        if (dimsNow == null) emptyList() else cards.orEmpty().filter { it.id != editingId && it.sameBoxAs(dimsNow, gNow) }
    }

    // В Intrivo (з 0.9): «Назад» — з історії до розрахунку, з розрахунку — у приймання.
    if (onClose != null) androidx.activity.compose.BackHandler(enabled = detail == null && scanFor == null && !settingsOpen && limitDialog == null && cardMenu == null && !searching && query.isEmpty()) {
        if (pager.currentPage != 0) scope.launch { pager.animateScrollToPage(0, animationSpec = PAGE_ANIM) } else onClose()
    }
    val dialogOpen = settingsOpen || limitDialog != null || cardMenu != null
    val backdrop = backdropAmount(dialogOpen)

    // Повноекранні екрани (картка, сканер) міняються «через тло», як в EdgeGlyph: нижній відступає вглиб і зникає.
    val baseCover = coverAmount(detail != null || scanFor != null)
    Box(Modifier.fillMaxSize().pageBackground()) {
        Column(Modifier.fillMaxSize().recede(baseCover).backdrop(backdrop).screenTop().screenBottom().imePadding()) {
            PageTabs(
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
                    0 -> EditorPage(
                        vm = vm,
                        known = known,
                        similar = similar,
                        onTake = { takeFrom(it) },
                        onScan = { scan(ScanTarget.Sku) },
                        onOpenKnown = { detail = it },
                        onLimit = { limitDialog = it },
                    )
                    else -> HistoryPage(
                        cards = cards,
                        query = query,
                        onQuery = { query = it },
                        onScan = { scan(ScanTarget.Search) },
                        onOpen = { detail = it },
                        onMenu = { cardMenu = it },
                        onDelete = { delete(it) },
                    )
                }
            }
            // В Intrivo «Назад» — унизу, як на всіх екранах (з 0.9.8; раніше стрілка вгорі ліворуч).
            // Пошук в історії — унизу, як скрізь в Intrivo (з 0.9.9.1): лупа ліворуч на смужці → поле над клавіатурою з камерою.
            val onHistory = pager.currentPage == 1
            if (onHistory && (searching || query.isNotEmpty())) {
                com.blacklaunch.intrivo.ui.SearchBar(
                    query, { query = it.take(40) }, stringResource(R.string.ik_search_hint),
                    onClose = { searching = false; query = "" },
                    onCamera = { scan(ScanTarget.Search) },
                )
            } else if (onClose != null) com.blacklaunch.intrivo.ui.ActionBar(
                onBack = {
                    if (pager.currentPage != 0) scope.launch { pager.animateScrollToPage(0, animationSpec = PAGE_ANIM) } else onClose()
                },
                onSearch = if (onHistory && !cards.isNullOrEmpty()) ({ searching = true }) else null,
            )
        }

        // Збережена картка на весь екран.
        AnimatedVisibility(
            visible = detail != null,
            enter = ScreenEnter,
            exit = ScreenExit,
        ) {
            // Картка лишається на екрані, поки тане (detail уже null).
            var last by remember { mutableStateOf<ProductCard?>(null) }
            detail?.let { last = it }
            last?.let { card ->
                DetailScreen(
                    card = card,
                    onBack = { detail = null },
                    onEdit = { edit(card) },
                    onTemplate = { template(card) },
                    onShare = { share(card) },
                    onDelete = { delete(card) },
                )
            }
        }

        scanFor?.let { target ->
            // Камера як у QRaft: штрихкод у рамці — одразу; затвор чи галерея — фото, з якого вибираєш цифри.
            CameraScreen(
                onResult = { code, format ->
                    scanFor = null
                    when (target) {
                        ScanTarget.Sku -> vm.takeCode(code, format)
                        ScanTarget.Search -> query = code.trim().take(40)
                    }
                },
                onClose = { scanFor = null },
                onMessage = { show(it) },
            )
        }

        Banner(banner?.text, banner?.action, banner?.onAction ?: {}, stamp = banner?.stamp == true, key = banner?.id)
    }

    if (settingsOpen) SettingsDialog(
        onDismiss = { settingsOpen = false },
        onLanguageChanged = onLanguageChanged,
        onExport = {
            settingsOpen = false
            exportFile.launch("intake-${java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date())}.json")
        },
        onImport = {
            settingsOpen = false
            importFile.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
        },
    )
    when (limitDialog) {
        LimitDialog.Height -> HeightDialog(vm.heightLimit, vm.adr, onDismiss = { limitDialog = null }) { vm.setHeight(it); limitDialog = null }
        LimitDialog.Weight -> WeightDialog(vm.weightLimitG, vm.palletOn, vm.palletG, onDismiss = { limitDialog = null }) { limit, on, pallet ->
            vm.setWeight(limit)
            vm.setPallet(on, pallet)
            limitDialog = null
        }
        LimitDialog.Overhang -> OverhangDialog(vm.overhang, onDismiss = { limitDialog = null }) { vm.setOverhangMm(it); limitDialog = null }
        null -> Unit
    }
    // Знайомство для новачка: при першому запуску (історія порожня, помічник увімкнено) — 4 кроки простими словами.
    // Один раз; «Я вже вмію» — ще й вимикає підказки помічника, щоб нічого не заважало.
    val settingsStore = remember { com.blacklaunch.intrivo.intake.settings.AppSettings(context) }
    if (Helper.on && !Helper.tourShown && cards?.isEmpty() == true) {
        fun done(helper: Boolean) {
            Helper.tourShown = true
            settingsStore.tourShown = true
            if (!helper) { Helper.on = false; settingsStore.helper = false }
        }
        SheetDialog(
            onDismissRequest = { done(true) },
            title = stringResource(R.string.ik_tour_title),
            buttons = {
                SheetButton(stringResource(R.string.ik_tour_skip), { done(false) })
                SheetButton(stringResource(R.string.ik_tour_ok), { done(true) }, tone = Tone.Confirm)
            },
        ) {
            Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(R.string.ik_tour_1, R.string.ik_tour_2, R.string.ik_tour_3, R.string.ik_tour_4).forEachIndexed { i, id ->
                    Row {
                        Text("${i + 1}", color = Oled.TextPrimary, fontSize = 17.sp, modifier = Modifier.width(26.dp))
                        Text(stringResource(id), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    }
                }
                Text(stringResource(R.string.ik_tour_note), color = Oled.TextSecondary.copy(alpha = 0.8f), fontSize = 13.sp)
            }
        }
    }
    // Цей SKU вже є з іншими даними — оновити ту картку чи нічого не робити (двох карток з одним SKU не робимо).
    skuExists?.let { old ->
        SheetDialog(
            onDismissRequest = { skuExists = null },
            title = stringResource(R.string.ik_sku_exists_title, old.sku),
            buttons = {
                SheetButton(stringResource(R.string.cancel), { skuExists = null })
                SheetButton(stringResource(R.string.ik_update_card), { skuExists = null; vm.replace(old) }, tone = Tone.Confirm)
            },
        ) {
            Text(stringResource(R.string.ik_sku_exists_body, listDate(old.createdAt)), color = Oled.TextSecondary, fontSize = 16.sp)
        }
    }
    cardMenu?.let { card ->
        CardMenu(
            card,
            onDismiss = { cardMenu = null },
            onOpen = { cardMenu = null; detail = card },
            onEdit = { edit(card) },
            onTemplate = { template(card) },
            onShare = { cardMenu = null; share(card) },
            onDelete = { delete(card) },
        )
    }
}

/** Назви сторінок угорі: вибрана — підкреслена олівцем (лінія пишеться зліва направо). Шестірня — налаштування. */
@Composable
private fun PageTabs(position: () -> Float, selected: () -> Int, onSettings: () -> Unit, onPick: (Int) -> Unit) {
    val haptics = LocalHaptics.current
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            listOf(R.string.ik_page_new, R.string.ik_page_history).forEachIndexed { i, title ->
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
                    fontSize = 20.sp,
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
