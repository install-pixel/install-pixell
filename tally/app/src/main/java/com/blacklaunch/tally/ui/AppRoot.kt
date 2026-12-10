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
fun AppRoot(vm: TallyViewModel, keyHaptics: Boolean, onKeyHaptics: (Boolean) -> Unit, onLanguageChanged: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val haptics = LocalHaptics.current
    val tape by vm.tape.collectAsStateWithLifecycle()
    val pager = rememberPagerState(initialPage = 0) { 2 }

    var settingsOpen by remember { mutableStateOf(false) }
    var entryMenu by remember { mutableStateOf<TapeEntry?>(null) }
    var labelFor by remember { mutableStateOf<TapeEntry?>(null) }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    var banner by remember { mutableStateOf<BannerMsg?>(null) }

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
    val textSaved = stringResource(R.string.saved_stamp)
    val textPlaceholder = stringResource(R.string.config_placeholder)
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
                UiEvent.PalletSaved -> { haptics.confirm(); show(textSaved, stamp = true) }
                UiEvent.Placeholder -> { haptics.reject(); show(textPlaceholder) }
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

    // «Назад»: спершу закриває вибір кількох, потім із «Палет» повертає до «Рахунку», а вже тоді — вихід.
    BackHandler(enabled = selection != null) { selection = null }
    BackHandler(enabled = selection == null && pager.currentPage != 0) {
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
        vm.openPallet(entry)
        scope.launch { pager.animateScrollToPage(1, animationSpec = PAGE_ANIM) }
    }

    fun toggle(entry: TapeEntry) {
        val s = selection ?: return
        haptics.tick()
        selection = if (entry.id in s) s - entry.id else s + entry.id
    }

    val comma = decimalComma()
    val dialogOpen = settingsOpen || entryMenu != null || labelFor != null
    val backdrop = backdropAmount(dialogOpen)
    Box(Modifier.fillMaxSize().pageBackground()) {
        Column(Modifier.fillMaxSize().backdrop(backdrop).screenTop().screenBottom().imePadding()) {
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
                    0 -> CalcPage(
                        vm = vm,
                        tape = tape,
                        keyHaptics = keyHaptics,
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
                            if (e.kind == TapeEntry.KIND_PALLET) {
                                haptics.tap(); openPallet(e)
                            } else if (vm.insert(e.result, e.chain)) haptics.tick()
                        },
                        onEntryMenu = { haptics.longPress(); entryMenu = it },
                        onDeleteEntry = { vm.delete(listOf(it)) },
                    )
                    else -> PalletPage(vm)
                }
            }
        }
        Banner(banner?.text, banner?.action, banner?.onAction ?: {}, stamp = banner?.stamp == true, key = banner?.id)
    }

    if (settingsOpen) SettingsDialog(
        keyHaptics = keyHaptics,
        onKeyHaptics = onKeyHaptics,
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
            onOpenPallet = { entryMenu = null; openPallet(e) },
            onCopy = {
                entryMenu = null
                copy(if (e.kind == TapeEntry.KIND_PALLET) e.result else Display.number(e.result, comma).replace(Display.GROUP.toString(), ""))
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
private fun PageTabs(position: () -> Float, selected: () -> Int, onSettings: () -> Unit, onPick: (Int) -> Unit) {
    val haptics = LocalHaptics.current
    Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        Row(Modifier.align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            listOf(R.string.page_calc, R.string.page_pallets).forEachIndexed { i, title ->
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
