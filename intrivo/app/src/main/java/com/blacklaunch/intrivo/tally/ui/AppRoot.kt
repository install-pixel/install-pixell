package com.blacklaunch.intrivo.tally.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.tally.TallyViewModel
import com.blacklaunch.intrivo.tally.UiEvent
import com.blacklaunch.intrivo.tally.calc.Display
import com.blacklaunch.intrivo.tally.calc.Expr
import com.blacklaunch.intrivo.tally.data.TapeEntry
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class BannerMsg(val text: String, val action: String? = null, val onAction: () -> Unit = {}, val stamp: Boolean = false, val id: Long = System.nanoTime())

@Composable
fun AppRoot(vm: TallyViewModel, keyHaptics: Boolean, onKeyHaptics: (Boolean) -> Unit, onLanguageChanged: () -> Unit, inSheet: Boolean = false, onCloseSheet: (() -> Unit)? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val haptics = LocalHaptics.current
    val settings = remember { com.blacklaunch.intrivo.tally.settings.AppSettings(context) }
    var palletsOn by remember { mutableStateOf(settings.warehouse) }
    var vatRate by remember { mutableStateOf(settings.vatRate) }
    var decimals by remember { mutableStateOf(settings.decimals) }
    LaunchedEffect(decimals) { vm.decimals = decimals }
    val tape by vm.tape.collectAsStateWithLifecycle()
    // Дві стрічки: розрахунки — у Калькуляторі, палети — у Палетах (не змішуються).
    val calcTape = remember(tape) { tape?.filter { it.kind != TapeEntry.KIND_PALLET } }
    val palletTape = remember(tape) { tape?.filter { it.kind == TapeEntry.KIND_PALLET } }
    val pager = rememberPagerState(initialPage = 0) { if (palletsOn) 2 else 1 }

    var settingsOpen by remember { mutableStateOf(false) }
    var entryMenu by remember { mutableStateOf<TapeEntry?>(null) }
    var labelFor by remember { mutableStateOf<TapeEntry?>(null) }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    var banner by remember { mutableStateOf<BannerMsg?>(null) }
    var vatMenu by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    fun show(text: String, action: String? = null, stamp: Boolean = false, onAction: () -> Unit = {}) {
        banner = BannerMsg(text, action, onAction, stamp)
    }
    LaunchedEffect(banner) {
        val b = banner ?: return@LaunchedEffect
        delay(if (b.action != null) 4500 else 2200)
        if (banner?.id == b.id) banner = null
    }

    val textDeleted = stringResource(R.string.tl_deleted)
    val textDeletedN = stringResource(R.string.tl_deleted_n)
    val textUndo = stringResource(R.string.undo)
    val textDiv = stringResource(R.string.tl_div_zero)
    val textBig = stringResource(R.string.tl_too_big)
    val textIncomplete = stringResource(R.string.tl_incomplete)
    val textLong = stringResource(R.string.tl_too_long)
    val textCopied = stringResource(R.string.tl_copied)
    val textCleared = stringResource(R.string.tl_cleared)
    val textSaved = stringResource(R.string.tl_saved_stamp)
    val textKey = stringResource(R.string.tl_reject_key)
    val textNothing = stringResource(R.string.tl_reject_nothing)
    val textPallet = stringResource(R.string.tl_reject_pallet)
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
                        // Відмова — завжди з причиною (HELPER.md).
                        UiEvent.Reason.Key -> show(textKey)
                        UiEvent.Reason.Nothing -> show(textNothing)
                        UiEvent.Reason.Pallet -> show(textPallet)
                        UiEvent.Reason.Paste -> Unit
                    }
                }
                is UiEvent.Deleted -> {
                    haptics.delete()
                    show(if (e.entries.size == 1) textDeleted else textDeletedN.format(e.entries.size), textUndo) { vm.restore(e.entries); banner = null }
                }
                is UiEvent.Cleared -> show(textCleared, textUndo) { vm.restoreInput(e.before); banner = null }
                UiEvent.PalletSaved -> { haptics.stamp(); show(textSaved, stamp = true) }
            }
        }
    }

    // Перейшли на іншу сторінку — клавіатуру сховати, вибір кількох — закрити.
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect {
            focus.clearFocus()
            selection = null
        }
    }
    // Простий калькулятор — лише перша сторінка.
    LaunchedEffect(palletsOn) { if (!palletsOn && pager.currentPage != 0) pager.scrollToPage(0) }

    fun closeSearch() { searchOpen = false; query = ""; focus.clearFocus() }

    // «Назад»: вибір кількох → пошук → з Палет на Калькулятор → вихід.
    BackHandler(enabled = selection != null) { selection = null }
    BackHandler(enabled = selection == null && searchOpen) { closeSearch() }
    BackHandler(enabled = selection == null && !searchOpen && pager.currentPage != 0) {
        scope.launch { pager.animateScrollToPage(0, animationSpec = PAGE_ANIM) }
    }

    val comma = decimalComma()
    fun copy(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("Tally", text))
        haptics.tick()
        // Android 13+ сам показує, що скопійовано.
        if (android.os.Build.VERSION.SDK_INT < 33) show(textCopied)
    }
    fun copyLines(entries: List<TapeEntry>, withDate: Boolean) {
        if (entries.isNotEmpty()) copy(TapeText.lines(context.resources, entries, comma, withDate))
    }

    val textPasted = stringResource(R.string.tl_pasted_n)
    val textPasteEmpty = stringResource(R.string.tl_paste_empty)
    fun paste() {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        val n = vm.paste(text)
        when {
            n == 0 -> show(textPasteEmpty)
            n > 1 -> { haptics.confirm(); show(textPasted.format(n)) }
            else -> haptics.tick()
        }
    }

    fun toggle(entry: TapeEntry) {
        val s = selection ?: return
        haptics.tick()
        selection = if (entry.id in s) s - entry.id else s + entry.id
    }
    fun chosen(list: List<TapeEntry>?) = list.orEmpty().filter { it.id in selection.orEmpty() }

    val vatLabelAdd = stringResource(R.string.tl_vat_add_label, vatRate)
    val vatLabelSub = stringResource(R.string.tl_vat_sub_label, vatRate)
    val dialogOpen = settingsOpen || entryMenu != null || labelFor != null || vatMenu || (Helper.on && !Helper.tourShown)
    val backdrop = backdropAmount(dialogOpen)
    Box(Modifier.fillMaxSize().pageBackground()) {
        // У шторці Intrivo (з 0.9) — без відступу під рядок стану: шторка й так унизу.
        Column(Modifier.fillMaxSize().backdrop(backdrop).then(if (inSheet) Modifier else Modifier.screenTop()).screenBottom().imePadding()) {
            if (searchOpen) {
                SearchBar(query, onQuery = { query = it }, onClose = ::closeSearch)
            } else {
                PageTabs(
                    tabs = palletsOn,
                    position = { pager.currentPage + pager.currentPageOffsetFraction },
                    selected = { pager.targetPage },
                    onSearch = { selection = null; searchOpen = true },
                    onSettings = { settingsOpen = true },
                    onPick = { scope.launch { pager.animateScrollToPage(it, animationSpec = PAGE_ANIM) } },
                    onCloseSheet = onCloseSheet,
                )
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f),
                beyondViewportPageCount = 1,
                flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = PAGE_FLING),
            ) { page ->
                when (page) {
                    0 -> CalcPage(
                        vm = vm,
                        tape = calcTape,
                        keyHaptics = keyHaptics,
                        vatRate = vatRate,
                        onVatMenu = { vatMenu = true },
                        onPaste = { haptics.longPress(); paste() },
                        query = query,
                        selection = selection,
                        onSelect = ::toggle,
                        onCloseSelection = { selection = null },
                        onInsertSum = {
                            if (vm.insert(Expr.plain(vm.sum(chosen(calcTape))), null)) haptics.confirm()
                            selection = null
                        },
                        onCopySelected = { copyLines(chosen(calcTape), withDate = false); selection = null },
                        onDeleteSelected = { vm.delete(chosen(calcTape)); selection = null },
                        onTapEntry = { e -> if (vm.insert(e.result, e.chain)) haptics.tick() },
                        onEntryMenu = { haptics.longPress(); entryMenu = it },
                        onDeleteEntry = { vm.delete(listOf(it)) },
                        onCopyDay = { copyLines(it, withDate = true) },
                    )
                    else -> PalletPage(
                        vm = vm,
                        tape = palletTape,
                        query = query,
                        selection = selection,
                        onSelect = ::toggle,
                        onCloseSelection = { selection = null },
                        onCopySelected = { copyLines(chosen(palletTape), withDate = false); selection = null },
                        onDeleteSelected = { vm.delete(chosen(palletTape)); selection = null },
                        onEntryMenu = { haptics.longPress(); entryMenu = it },
                        onDeleteEntry = { vm.delete(listOf(it)) },
                        onCopyDay = { copyLines(it, withDate = true) },
                        onSave = { if (vm.savePallet()) haptics.confirm() },
                    )
                }
            }
        }
        Banner(banner?.text, banner?.action, banner?.onAction ?: {}, stamp = banner?.stamp == true, key = banner?.id)
    }

    // Знайомство при першому запуску (HELPER.md): 4 кроки від її імені. Один раз; «Я вже вмію» — ще й вимикає підказки.
    if (Helper.on && !Helper.tourShown) {
        fun done(helper: Boolean) {
            Helper.tourShown = true
            settings.tourShown = true
            if (!helper) { Helper.on = false; settings.helper = false }
        }
        SheetDialog(
            onDismissRequest = { done(true) },
            title = stringResource(R.string.tl_tour_title),
            buttons = {
                SheetButton(stringResource(R.string.tl_tour_skip), { done(false) })
                SheetButton(stringResource(R.string.tl_tour_ok), { done(true) }, tone = Tone.Confirm)
            },
        ) {
            Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(R.string.tl_tour_1, R.string.tl_tour_2, R.string.tl_tour_3, if (palletsOn) R.string.tl_tour_4 else R.string.tl_tour_4_simple).forEachIndexed { i, id ->
                    Row {
                        Text("${i + 1}", color = Oled.TextPrimary, fontSize = 17.sp, modifier = Modifier.width(26.dp))
                        Text(stringResource(id), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    }
                }
                Text(stringResource(R.string.tl_tour_note), color = Oled.TextSecondary.copy(alpha = 0.8f), fontSize = 13.sp)
            }
        }
    }

    if (vatMenu) SheetDialog(onDismissRequest = { vatMenu = false }, title = stringResource(R.string.tl_vat_menu_title, vatRate), menu = true) {
        MenuRow(Glyph.Plus, stringResource(R.string.tl_vat_add, vatRate), {
            vatMenu = false
            if (vm.vat(true, vatRate, vatLabelAdd) && keyHaptics) haptics.confirm()
        })
        MenuRow(Glyph.Eraser, stringResource(R.string.tl_vat_sub, vatRate), {
            vatMenu = false
            if (vm.vat(false, vatRate, vatLabelSub) && keyHaptics) haptics.confirm()
        })
    }

    if (settingsOpen) SettingsDialog(
        keyHaptics = keyHaptics,
        onKeyHaptics = onKeyHaptics,
        warehouse = palletsOn,
        onWarehouse = { palletsOn = it; settings.warehouse = it },
        vatRate = vatRate,
        onVatRate = { vatRate = it; settings.vatRate = it },
        decimals = decimals,
        onDecimals = { decimals = it; settings.decimals = it },
        onDismiss = { settingsOpen = false },
        onLanguageChanged = onLanguageChanged,
    )
    entryMenu?.let { e ->
        EntryMenu(
            entry = e,
            comma = comma,
            onDismiss = { entryMenu = null },
            onInsert = { entryMenu = null; if (vm.insert(e.result, e.chain)) haptics.tick() },
            onRepeat = { entryMenu = null; vm.repeat(e) },
            onOpenPallet = { entryMenu = null; focus.clearFocus(); vm.openPallet(e) },
            onCopy = {
                entryMenu = null
                if (e.kind == TapeEntry.KIND_PALLET) copyLines(listOf(e), withDate = false)
                else copy(Display.number(e.result, comma).replace(Display.GROUP.toString(), ""))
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

/** Пошук угорі (замість назв сторінок): число чи слово з підпису; стрічка відкритої сторінки лишає те, що підходить. */
@Composable
private fun SearchBar(query: String, onQuery: (String) -> Unit, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        SheetTextField(
            value = query,
            onValueChange = { onQuery(it.take(40)) },
            placeholder = stringResource(R.string.tl_search_hint),
            modifier = Modifier.weight(1f),
            focusRequester = focus,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { manager.clearFocus() }),
        )
        RoundIcon(Glyph.Close, stringResource(R.string.cancel), onClose)
    }
}

@Composable
private fun RoundIcon(glyph: Glyph, description: String, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    Box(
        Modifier
            .padding(start = 4.dp)
            .size(40.dp)
            .clip(CircleShape)
            .clickable { haptics.tap(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, description, tint = Oled.TextSecondary, size = 22.dp)
    }
}

/** Назви сторінок угорі: вибрана — підкреслена (лінія пишеться зліва направо). Ліворуч — пошук, праворуч — налаштування. */
@Composable
private fun PageTabs(tabs: Boolean, position: () -> Float, selected: () -> Int, onSearch: () -> Unit, onSettings: () -> Unit, onPick: (Int) -> Unit, onCloseSheet: (() -> Unit)? = null) {
    val haptics = LocalHaptics.current
    // У шторці Intrivo (з 0.9.6): свайп униз по цьому ряду ховає шторку; «± =» і шестерня — у тих самих точках, що
    // на головному Intrivo (TopButtons: шестерня з краю, «± =» за 40 + 12 dp від неї) — нічого не перескакує.
    val drag = if (onCloseSheet == null) Modifier else Modifier.pointerInput(Unit) {
        var dy = 0f
        detectVerticalDragGestures(onDragStart = { dy = 0f }, onDragEnd = { if (dy > 60.dp.toPx()) onCloseSheet() }) { _, d -> dy += d }
    }
    Box(Modifier.fillMaxWidth().then(drag).padding(top = 10.dp, bottom = 6.dp).heightIn(min = 40.dp)) {
        if (onCloseSheet != null) Box(Modifier.align(Alignment.TopCenter).offset(y = (-7).dp).width(36.dp).height(3.dp).background(Oled.TextSecondary.copy(alpha = 0.45f), CircleShape))
        // Простий калькулятор — без назв сторінок.
        if (tabs) Row(Modifier.align(if (onCloseSheet != null) Alignment.CenterStart else Alignment.Center).padding(start = if (onCloseSheet != null) 16.dp else 0.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            listOf(R.string.tl_page_calc, R.string.tl_page_pallets).forEachIndexed { i, title ->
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
        // Пошук по стрічці прибрано (з 0.9.8): у програмі свій пошук, а вкладки так не налазять на «± =».
        if (onCloseSheet != null) com.blacklaunch.intrivo.tally.CalcButton(
            true, stringResource(com.blacklaunch.intrivo.R.string.calc_close), onCloseSheet, Modifier.align(Alignment.CenterEnd).padding(end = 60.dp),
        )
        Box(Modifier.align(Alignment.CenterEnd).padding(end = 8.dp)) {
            RoundIcon(Glyph.Settings, stringResource(R.string.settings), onSettings)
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
