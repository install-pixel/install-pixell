package com.blacklaunch.intrivo.glyph.ui

import androidx.compose.foundation.gestures.detectTapGestures
import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import kotlinx.coroutines.launch
import androidx.compose.animation.core.FastOutSlowInEasing

import androidx.compose.animation.core.tween

import androidx.compose.animation.togetherWith

import androidx.compose.animation.slideOutHorizontally

import androidx.compose.animation.slideInHorizontally

import androidx.compose.animation.fadeOut

import androidx.compose.animation.fadeIn

import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.glyph.data.QrCode
import com.blacklaunch.intrivo.glyph.qr.CodeFormat
import com.blacklaunch.intrivo.glyph.qr.Symbol
import com.blacklaunch.intrivo.glyph.qr.codeFormat
import com.blacklaunch.intrivo.glyph.qr.codeKind
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.fieldFrost
import com.blacklaunch.intrivo.ui.theme.pageBackground

/** Вибір способу вводу (кнопка всередині капсули). */
@Composable
fun ModeMenu(onDismiss: () -> Unit, onPick: (InputMode) -> Unit, onForm: (FormKind) -> Unit, onBatch: (Boolean) -> Unit = {}, onFields: () -> Unit = {}, onNewFolder: () -> Unit = {}, onMyLabels: () -> Unit = {}) {
    // Новачкові — спершу три швидкі способи зробити код; решта — двома групами, що відкриваються в тому ж вікні.
    var page by remember { mutableIntStateOf(0) }
    SheetDialog(
        onDismissRequest = onDismiss,
        menu = true,
        title = stringResource(
            when (page) {
                1 -> R.string.gl_forms_title
                2 -> R.string.gl_batch_title
                else -> R.string.gl_mode_choose
            },
        ),
        buttons = if (page == 0) null else { { SheetButton(stringResource(R.string.gl_help_back), { page = 0 }) } },
    ) {
        // Гортання меню дає саме вікно (SheetDialog menu) — своє тут подвоїло б його й завісило б екран.
        Column {
            when (page) {
                1 -> {
                    // Готові види: телефон, що сканує такий код, сам пропонує підключитися, зберегти контакт, відкрити сайт.
                    MenuRow(Glyph.Wifi, stringResource(R.string.gl_form_wifi), { onForm(FormKind.Wifi) })
                    MenuRow(Glyph.Person, stringResource(R.string.gl_form_contact), { onForm(FormKind.Contact) })
                    MenuRow(Glyph.Globe, stringResource(R.string.gl_form_site), { onForm(FormKind.Site) })
                }
                2 -> {
                    MenuRow(Glyph.Grid, stringResource(R.string.gl_batch_series), { onBatch(false) })
                    MenuRow(Glyph.TextT, stringResource(R.string.gl_batch_list), { onBatch(true) })
                }
                else -> {
                    Text(stringResource(R.string.gl_menu_quick), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp))
                    MenuRow(Glyph.Keyboard, stringResource(R.string.gl_mode_manual), { onPick(InputMode.Manual) })
                    MenuRow(Glyph.ScanQr, stringResource(R.string.gl_mode_scan), { onPick(InputMode.ScanQr) })
                    MenuRow(Glyph.Photo, stringResource(R.string.gl_mode_photo), { onPick(InputMode.PhotoText) })
                    Text(stringResource(R.string.gl_menu_more), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, top = 10.dp, bottom = 2.dp))
                    MenuRow(Glyph.Wifi, stringResource(R.string.gl_menu_ready), { page = 1 })
                    MenuRow(Glyph.Grid, stringResource(R.string.gl_batch_title), { page = 2 })
                    MenuRow(Glyph.Template, stringResource(R.string.gl_form_entry_sub), { onFields() })
                    MenuRow(Glyph.Folder, stringResource(R.string.gl_folder_new), onNewFolder)
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) MenuRow(Glyph.Gallery, stringResource(R.string.gl_my_labels), onMyLabels)
                }
            }
        }
    }
}

/**
 * На фото кілька кодів: список (усі вже вибрані ✓, дотик — зняти чи поставити), назва папки і «Зберегти (N)» —
 * вибрані лягають у нову папку.
 */
@Composable
fun ManyFoundDialog(
    found: List<Pair<String, com.blacklaunch.intrivo.glyph.qr.CodeKind?>>,
    suggestedFolder: String,
    /** Ті, що вже збережені: зміст → де лежать (назва папки; порожньо — загальний список). */
    existing: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: (List<Pair<String, com.blacklaunch.intrivo.glyph.qr.CodeKind?>>, String) -> Unit,
) {
    val haptics = LocalHaptics.current
    // Нові — одразу вибрані; ті, що вже є, — ні (щоб не переїхали непомітно з того місця, де їх зберегли).
    val picked = remember { androidx.compose.runtime.mutableStateListOf<Int>().apply { addAll(found.indices.filter { found[it].first !in existing }) } }
    var folder by remember { mutableStateOf("") }
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.gl_many_found_title, found.size), tall = true, buttons = {
        SheetButton(stringResource(R.string.gl_cancel), onDismiss)
        SheetButton(
            stringResource(R.string.gl_many_save, picked.size),
            { onSave(picked.sorted().map { found[it] }, folder.trim().ifEmpty { suggestedFolder }) },
            tone = Tone.Confirm,
            enabled = picked.isNotEmpty(),
        )
    }) {
        Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SheetTextField(folder, { folder = it.take(Limits.NAME) }, suggestedFolder)
            found.forEachIndexed { i, (text, _) ->
                val on = i in picked
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { haptics.tap(); if (on) picked.remove(i) else picked.add(i) }.padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(26.dp).pencilFrame(13.dp, seed = i + 5, alpha = if (on) 0.9f else 0.35f, ink = if (on) SelectedInk else SheetInk),
                        contentAlignment = Alignment.Center,
                    ) { if (on) GlyphIcon(Glyph.Save, null, tint = Oled.TextPrimary, size = 16.dp) }
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Text(text.replace(Regex("\\s+"), " "), color = Oled.TextPrimary, fontSize = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        existing[text]?.let { where ->
                            Text(
                                if (where.isEmpty()) stringResource(R.string.gl_many_exists_list) else stringResource(R.string.gl_many_exists_folder, where),
                                color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            WindowHint(stringResource(R.string.gl_many_found_hint))
        }
    }
}

/** Меню збереженого коду (довге натискання). */
@Composable
fun ItemMenu(
    code: QrCode,
    isForm: Boolean = false,
    onDismiss: () -> Unit,
    onFavorite: () -> Unit,
    onRename: () -> Unit,
    onContent: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onToFolder: () -> Unit,
    onFromFolder: (() -> Unit)?,
    /** «Вибрати кілька» — режим вибору, цей код уже вибраний (null — пункту немає). */
    onSelect: (() -> Unit)? = null,
    /** Меню відкрили з коду на весь екран — є перемикач яскравості (null — немає). */
    onBrightness: (() -> Unit)? = null,
    /** Форма у вибраному: чи її код на обкладинці плитки (null — пункту немає). */
    cover: Boolean? = null,
    onCover: () -> Unit = {},
    /** «Enter після коду»: увімкнено / вимкнено (null — для цього виду коду неможливо, пункту немає). */
    enter: Boolean? = null,
    onEnter: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val action = remember(code.content) { com.blacklaunch.intrivo.glyph.qr.ContentAction.detect(code.content) }
    val noApp = stringResource(R.string.gl_action_no_app)
    SheetDialog(onDismissRequest = onDismiss, title = code.title, menu = true) {
        Column {
            // Як камера телефона: посилання — відкрити, Wi‑Fi — підключитися, контакт — зберегти…
            if (action != null && !isForm) {
                MenuRow(action.glyph(), stringResource(action.label()), {
                    onDismiss()
                    if (!launch(context, action)) android.widget.Toast.makeText(context, noApp, android.widget.Toast.LENGTH_SHORT).show()
                })
            }
            if (onBrightness != null) MenuRow(Glyph.Flash, stringResource(if (QrBrightness.on) R.string.gl_forms_bright_off else R.string.gl_forms_bright_on), onBrightness)
            MenuRow(
                if (code.isFavorite) Glyph.StarEmpty else Glyph.Star,
                stringResource(if (code.isFavorite) R.string.gl_favorite_remove else R.string.gl_favorite_add),
                onFavorite,
            )
            MenuRow(Glyph.Edit, stringResource(R.string.gl_rename), onRename)
            if (isForm) {
                MenuRow(Glyph.Template, stringResource(R.string.gl_forms_edit), onContent)
                if (cover != null) MenuRow(Glyph.Grid, stringResource(if (cover) R.string.gl_form_cover_off else R.string.gl_form_cover_on), onCover)
                // Спільний QR форми — такий, з яким вона відкривається (запам'ятоване або типове).
                MenuRow(Glyph.Print, stringResource(R.string.gl_sel_to_label), onShare)
            } else {
                MenuRow(Glyph.TextT, stringResource(R.string.gl_content_edit), onContent)
                MenuRow(Glyph.Print, stringResource(R.string.gl_sel_to_label), onShare)
                MenuRow(Glyph.Copy, stringResource(R.string.gl_copy_text), onCopy)
                // Для систем, що після сканування чекають підтвердження: код сам «натискає» Enter.
                if (enter != null) SwitchRow(
                    stringResource(R.string.gl_enter_after_title),
                    enter,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    subtitle = stringResource(R.string.gl_enter_after_desc),
                ) { onEnter() }
            }
            if (onSelect != null) MenuRow(Glyph.Save, stringResource(R.string.gl_select_many), onSelect)
            MenuRow(Glyph.Folder, stringResource(R.string.gl_folder_move), onToFolder)
            if (onFromFolder != null) MenuRow(Glyph.Back, stringResource(R.string.gl_folder_take_out), onFromFolder)
            MenuRow(Glyph.Delete, stringResource(R.string.gl_delete), onDelete, tone = Tone.Danger)
        }
    }
}

/** Своя назва коду. Порожня — підписом знову буде зміст. */
@Composable
fun RenameDialog(code: QrCode, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    var name by remember { mutableStateOf(code.name.orEmpty()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.gl_rename), buttons = {
        SheetButton(stringResource(R.string.gl_cancel), onDismiss)
        SheetButton(stringResource(R.string.gl_apply), { onApply(name) }, tone = Tone.Confirm)
    }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetTextField(
                name,
                { name = it.take(Limits.NAME) },
                placeholder = displayTitleOf(code),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                focusRequester = focus,
            )
            WindowHint(stringResource(R.string.gl_rename_hint))
        }
    }
}

/** Підказка в полі назви: якщо назви немає — зміст; якщо є — не показуємо зміст (там може бути пароль). */
private fun displayTitleOf(code: QrCode): String = if (code.name == null) code.title else ""

/**
 * Код на весь екран — щоб відсканували з телефона. Яскравість екрана на цей час — максимальна.
 * [codes] — сусіди (вибране чи список, з якого відкрили): гортаються вправо-вліво; з боків видно краї сусідніх кодів,
 * унизу — крапки (де ти зараз). На рівні коду гортається й від самого краю (системний «назад» там вимкнено).
 * [onCurrent] — який код зараз на екрані (для «⋯», назви, яскравості).
 */
@Composable
fun FullscreenCode(
    codes: List<QrCode>,
    start: Int,
    covered: Boolean,
    onDismiss: () -> Unit,
    onMenu: (QrCode) -> Unit,
    onLeaving: () -> Unit = {},
    onCurrent: (QrCode) -> Unit = {},
) {
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = start.coerceIn(0, (codes.size - 1).coerceAtLeast(0))) { codes.size }
    val current = codes.getOrNull(pager.currentPage) ?: codes.firstOrNull() ?: return
    LaunchedEffect(current.id) { onCurrent(current) }
    // Виринає зблизька, коли сторінки під ним уже відступили; закривається — відпливає, і сторінки повертаються.
    val shown = remember { androidx.compose.animation.core.Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(SCREEN_SWAP_MS, easing = FastOutSlowInEasing)) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(current.content) {
        if (Melody.matches(current.content)) Melody.play(ctx)
        onDispose { if (Melody.matches(current.content)) Melody.stop() }
    }
    val haptics = LocalHaptics.current
    LaunchedEffect(pager) {
        // Перегорнув на інший код — легкий тік.
        var last = pager.currentPage
        androidx.compose.runtime.snapshotFlow { pager.currentPage }.collect { if (it != last) { last = it; haptics.tick() } }
    }
    val close: () -> Unit = {
        if (!leaving) {
            leaving = true
            onLeaving()
            scope.launch {
                shown.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                onDismiss()
            }
        }
    }
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // Яскравість — у власному вікні діалогу (воно зверху, система бере яскравість із нього). Поки поверх відкрите
        // меню — звичайна яскравість, а код розмитий і притемнений, як усе під меню.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        remember(window) { window?.calmWindow(); 0 }
        LaunchedEffect(window, StatusBar.hidden) { StatusBar.apply(window) }
        // Підвищена яскравість — спільне налаштування (у меню «⋯»); тоді світиться код, решта приглушена.
        val bright = QrBrightness.on
        val dim = if (bright && !covered) FORM_DIM else 1f
        DisposableEffect(window, covered, bright) {
            window?.attributes = window?.attributes?.apply {
                screenBrightness = if (covered || !bright) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL
            }
            onDispose { }
        }
        val blur = backdropAmount(covered)
        val many = codes.size > 1
        val feel = Oled.palette.feel
        // Тло вікна прозоре на час появи: під ним видно, як сторінки відступають (а не різко чорний екран).
        Box(Modifier.fillMaxSize().boostFrameRate(window).screenSwap { shown.value }.pageBackground().backdrop(blur).screenTop().screenBottom()) {
            androidx.compose.foundation.pager.HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                pageSpacing = 16.dp,
                beyondViewportPageCount = 1,
                userScrollEnabled = many,
                key = { codes[it].id },
            ) { page ->
                val code = codes[page]
                val symbol = remember(code.content, code.format, EnterAfter.isOn(code.id), EnterWay.mode) { SymbolCache.forCode(code) }
                val bars = code.codeFormat == CodeFormat.BARCODE
                BoxWithConstraints(
                    Modifier.fillMaxSize().graphicsLayer {
                        // Кожна тема гортає по-своєму: досьє — аркуш просто зсувається й тьмяніє; північ — код
                        // м'яко пропливає вглиб.
                        val off = kotlin.math.abs((pager.currentPage - page) + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
                        if (feel == com.blacklaunch.intrivo.ui.theme.Feel.KEY) {
                            alpha = 1f - 0.45f * off
                        } else {
                            alpha = 1f - 0.55f * off
                            val sc = 1f - 0.1f * off
                            scaleX = sc
                            scaleY = sc
                        }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    // Той самий розмір, що й угорі на «Створити» (у межах сторінки): великий код сканер не бере зблизька.
                    // Зі стрілками з боків — код трохи вужчий, щоб вони його не торкались.
                    val room = maxWidth - if (many) 88.dp else 16.dp
                    // Затиснути код — меню цього коду (замість «⋯» на смужці: у Intrivo «⋯» немає).
                    Column(
                        Modifier.pointerInput(code.id) {
                            detectTapGestures(onLongPress = { haptics.longPress(); onMenu(code) })
                        },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CodeImage(
                            symbol,
                            (if (bars) Modifier.width(barPreviewWidth(room)) else Modifier.size(qrPreviewSide(room)))
                                // На рівні коду жест від краю — гортання, а не системний «назад».
                                .then(if (many) Modifier.systemGestureExclusion() else Modifier),
                            seed = code.id.toInt(),
                            radius = 14.dp,
                            barcode = bars,
                        )
                        Text(
                            code.title,
                            color = Oled.TextPrimary,
                            fontSize = 22.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 16.dp).graphicsLayer { alpha = dim },
                        )
                        // Код сам «натискає» Enter — видно одразу, без меню.
                        if (EnterAfter.isOn(code.id) && com.blacklaunch.intrivo.glyph.qr.Symbol.supportsEnter(code.codeKind)) Text(
                            stringResource(R.string.gl_enter_badge),
                            color = Oled.TextSecondary,
                            fontSize = 14.sp,
                            modifier = Modifier.padding(top = 6.dp).graphicsLayer { alpha = dim },
                        )
                    }
                }
            }
            // Є сусіди — стрілки з боків (видно, що можна гортати; дотик — перейти).
            if (many) {
                val canBack = pager.currentPage > 0
                val canNext = pager.currentPage < codes.size - 1
                val arrows = listOf(Triple(Alignment.CenterStart, "‹", canBack), Triple(Alignment.CenterEnd, "›", canNext))
                arrows.forEach { (side, mark, on) ->
                    if (on) Box(
                        Modifier
                            .align(side)
                            .padding(horizontal = 4.dp)
                            .size(width = 36.dp, height = 72.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                haptics.tap()
                                scope.launch { pager.animateScrollToPage(pager.currentPage + if (mark == "›") 1 else -1) }
                            }
                            .graphicsLayer { alpha = dim },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(mark, color = Oled.TextSecondary.copy(alpha = 0.7f), fontSize = 34.sp)
                    }
                }
            }
            // Де ти зараз: крапки (кодів небагато) або «3 / 25».
            if (many) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp).graphicsLayer { alpha = dim }) {
                if (codes.size <= MAX_DOTS) {
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                        repeat(codes.size) { i ->
                            val on = i == pager.currentPage
                            Box(
                                Modifier
                                    .size(if (on) 8.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(if (on) Oled.TextPrimary else Oled.TextSecondary.copy(alpha = 0.45f)),
                            )
                        }
                    }
                } else {
                    Text("${pager.currentPage + 1} / ${codes.size}", color = Oled.TextSecondary, fontSize = 14.sp)
                }
            }
            // «Назад» — унизу праворуч, як скрізь; меню коду — довгим утриманням самого коду.
            BackBar(close, Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = dim })
        }
    }
}

/** Більше кодів — замість крапок «3 / 25». */
private const val MAX_DOTS = 12

/**
 * Налаштування: мова (як у телефоні або одна з трьох) і стиль («Аркуш» — від руки, «Скло» — Black Glass).
 * Стиль міняється одразу; мова — після короткого перезапуску екрана.
 */
@Composable
fun SettingsDialog(onDismiss: () -> Unit, onLanguageChanged: () -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val settings = remember { com.blacklaunch.intrivo.glyph.settings.AppSettings(context) }
    var language by remember { mutableStateOf(settings.language) }
    // Довідка відкривається в тому самому вікні (того самого розміру): сторінки міняються плавно, «Назад» — на крок.
    var page by remember { mutableStateOf<SettingsPage>(SettingsPage.Main) }
    var pageForward by remember { mutableStateOf(true) }
    val current = page
    // Рядок кнопок є на всіх сторінках (на головній — «Закрити», далі — «Назад»): висота вмісту не міняється, і
    // перехід між сторінками не смикається.
    val back: @Composable () -> Unit = when (current) {
        SettingsPage.Main -> { { SheetButton(stringResource(R.string.gl_help_back), onDismiss) } }
        else -> { { SheetButton(stringResource(R.string.gl_help_back), { page = current.up() }) } }
    }
    SheetDialog(
        // Дотик повз вікно — закрити; «Назад» на сторінці довідки — крок назад (BackHandler нижче).
        onDismissRequest = onDismiss,
        title = stringResource(
            when (current) {
                SettingsPage.Main -> R.string.gl_settings
                SettingsPage.Help -> R.string.gl_help
                SettingsPage.Scanner -> R.string.gl_scanner_test
                is SettingsPage.Topic -> current.topic.title
            },
        ),
        buttons = back,
        tall = true,
    ) {
        androidx.activity.compose.BackHandler(enabled = current != SettingsPage.Main) { page = current.up() }
        androidx.compose.animation.AnimatedContent(
            targetState = current,
            transitionSpec = {
                pageForward = targetState.depth > initialState.depth
                // Сам рух — перегортання ([pageTurn]) на кожній сторінці; тут лише тримаємо обидві до кінця.
                (androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished)
                    .using(null)
            },
            label = "settingsPage",
        ) { shown ->
            val turn = pageTurn { pageForward }
            when (shown) {
                SettingsPage.Main -> Column(Modifier.fillMaxSize().then(turn).bouncyScroll()) {
                    // Довідка — першою: тут усі приховані жести, розкладені за темами.
                    MenuRow(Glyph.Bookmark, stringResource(R.string.gl_help), { page = SettingsPage.Help })
                    // Усередині Intrivo (з 0.9.9): теми, мова, рядок стану, підказки й Enter — спільні, у налаштуваннях Intrivo.
                    Text(stringResource(R.string.gl_settings_screen), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwitchRow(stringResource(R.string.gl_bright_title), QrBrightness.on, subtitle = stringResource(R.string.gl_bright_desc)) {
                            if (it != QrBrightness.on) QrBrightness.toggle()
                        }
                    }
                    // Резервна копія: усі коди — у файл (наприклад, у «Завантаження» чи на диск) і назад.
                    Text(stringResource(R.string.gl_settings_backup), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    MenuRow(Glyph.Download, stringResource(R.string.gl_backup_export), onExport)
                    MenuRow(Glyph.Copy, stringResource(R.string.gl_backup_import), onImport)
                    WindowHint(stringResource(R.string.gl_backup_hint))
                }
                SettingsPage.Scanner -> ScannerTest(EnterWay.mode, Modifier.fillMaxSize().then(turn)) { EnterWay.choose(context, it) }
                SettingsPage.Help -> Column(Modifier.fillMaxSize().then(turn).bouncyScroll()) {
                    HelpTopic.entries.forEach { t -> MenuRow(t.glyph, stringResource(t.title), { page = SettingsPage.Topic(t) }) }
                }
                is SettingsPage.Topic -> Text(
                    stringResource(shown.topic.body),
                    color = Oled.TextPrimary.copy(alpha = 0.9f),
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    modifier = Modifier.fillMaxSize().then(turn).bouncyScroll(),
                )
            }
        }
    }
}

/** Назва теми — як у клавіатурі (однакова всіма мовами). */
@Composable
private fun themeName(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.MIDNIGHT -> R.string.gl_style_glass_dark
        ThemeMode.NORTHERN -> R.string.gl_style_glass_light
        ThemeMode.NOIR -> R.string.gl_style_tw_dark
        ThemeMode.IVORY -> R.string.gl_style_tw_light
    },
)

/** Сторінки вікна Налаштувань. */
private sealed interface SettingsPage {
    data object Main : SettingsPage
    data object Help : SettingsPage
    data object Scanner : SettingsPage
    data class Topic(val topic: HelpTopic) : SettingsPage
}

private val SettingsPage.depth: Int get() = when (this) {
    SettingsPage.Main -> 0
    SettingsPage.Help, SettingsPage.Scanner -> 1
    is SettingsPage.Topic -> 2
}

private fun SettingsPage.up(): SettingsPage = when (this) {
    is SettingsPage.Topic -> SettingsPage.Help
    else -> SettingsPage.Main
}


/** Теми довідки «Як користуватися»: назва й докладний текст. */
private enum class HelpTopic(val title: Int, val body: Int, val glyph: Glyph) {
    Create(R.string.gl_help_create_t, R.string.gl_help_create, Glyph.Keyboard),
    Forms(R.string.gl_help_forms_t, R.string.gl_help_forms, Glyph.Template),
    Camera(R.string.gl_help_camera_t, R.string.gl_help_camera, Glyph.ScanQr),
    Saved(R.string.gl_help_list_t, R.string.gl_help_list, Glyph.Search),
    Folders(R.string.gl_help_folders_t, R.string.gl_help_folders, Glyph.Folder),
    Favorites(R.string.gl_help_fav_t, R.string.gl_help_fav, Glyph.Star),
    Print(R.string.gl_help_print_t, R.string.gl_help_print, Glyph.Print),
    Settings(R.string.gl_help_settings_t, R.string.gl_help_settings, Glyph.Settings),
}


/** Рядок вибору: назва, пояснення і галочка, якщо вибрано. */
@Composable
internal fun ChoiceRow(title: String, subtitle: String?, selected: Boolean, tag: String? = null, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
            .clickable { haptics.tap(); onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = if (selected) Oled.TextPrimary else Oled.TextSecondary, fontSize = 17.sp)
                // Темна чи світла — маленькою позначкою поруч із назвою.
                if (tag != null) Text(
                    tag,
                    color = Oled.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .border(1.dp, Oled.TextSecondary.copy(alpha = 0.45f), androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            if (subtitle != null) Text(subtitle, color = Oled.TextSecondary, fontSize = 14.sp)
        }
        if (selected) GlyphIcon(Glyph.Save, null, tint = SelectedInk)
    }
}

/** Форми для QR-кодів, які телефон розуміє сам. */
enum class FormKind { Wifi, Contact, Site }

/**
 * Форма: заповнюєш поля — у поле вводу йде готовий текст коду, а назва (мережа, ім'я, сайт) стане назвою коду, тож
 * пароль чи телефон ніде не підписуються. [onDone] — (текст коду, назва).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PayloadForm(kind: FormKind, onDismiss: () -> Unit, onDone: (String, String) -> Unit) {
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    var d by remember { mutableStateOf("") }
    var security by remember { mutableStateOf(com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.WPA) }
    var hidden by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val title = stringResource(
        when (kind) {
            FormKind.Wifi -> R.string.gl_form_wifi
            FormKind.Contact -> R.string.gl_form_contact
            FormKind.Site -> R.string.gl_form_site
        },
    )
    val ready = when (kind) {
        FormKind.Wifi -> a.isNotBlank()
        FormKind.Contact -> a.isNotBlank() && (b.isNotBlank() || c.isNotBlank())
        FormKind.Site -> a.isNotBlank()
    }
    // Вікно під вміст: поля, вибір і підказка — без порожнечі до кнопок.
    SheetDialog(onDismissRequest = onDismiss, title = title, buttons = {
        SheetButton(stringResource(R.string.gl_cancel), onDismiss)
        SheetButton(stringResource(R.string.gl_done), {
            val p = com.blacklaunch.intrivo.glyph.qr.Payloads
            when (kind) {
                FormKind.Wifi -> onDone(p.wifi(a.trim(), b, security, hidden), "Wi‑Fi: ${a.trim()}")
                FormKind.Contact -> onDone(p.contact(a, b, c, d), a.trim())
                FormKind.Site -> onDone(p.url(a), p.siteName(a))
            }
        }, tone = Tone.Confirm, enabled = ready)
    }) {
        Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (kind) {
                FormKind.Wifi -> {
                    SheetTextField(a, { a = it }, stringResource(R.string.gl_form_wifi_ssid), focusRequester = focus)
                    // Поле пароля — завжди на місці (без пароля просто не враховується): нічого не стрибає.
                    SheetTextField(b, { b = it }, stringResource(R.string.gl_form_wifi_password), keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Password))
                    // Кнопки — рівними парами на всю ширину.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("WPA/WPA2/WPA3", security == com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.WPA, Modifier.weight(1f)) { security = com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.WPA }
                        ChoiceChip(stringResource(R.string.gl_form_wifi_wpa3_only), security == com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.WPA3, Modifier.weight(1f)) { security = com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.WPA3 }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChoiceChip("WEP", security == com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.WEP, Modifier.weight(1f)) { security = com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.WEP }
                        ChoiceChip(stringResource(R.string.gl_form_wifi_open), security == com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.NONE, Modifier.weight(1f)) { security = com.blacklaunch.intrivo.glyph.qr.Payloads.WifiSecurity.NONE }
                    }
                    ChoiceChip(stringResource(R.string.gl_form_wifi_hidden), hidden, Modifier.fillMaxWidth()) { hidden = !hidden }
                }
                FormKind.Contact -> {
                    SheetTextField(a, { a = it }, stringResource(R.string.gl_form_contact_name), focusRequester = focus)
                    SheetTextField(b, { b = it }, stringResource(R.string.gl_form_contact_phone), keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
                    SheetTextField(c, { c = it }, stringResource(R.string.gl_form_contact_email), keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Email))
                    SheetTextField(d, { d = it }, stringResource(R.string.gl_form_contact_org))
                }
                FormKind.Site -> {
                    SheetTextField(a, { a = it }, stringResource(R.string.gl_form_site_address), keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri), focusRequester = focus)
                }
            }
            // Підказка — своя для кожного виду: що зробить телефон, який відсканує цей код.
            WindowHint(stringResource(when (kind) { FormKind.Wifi -> R.string.gl_form_hint; FormKind.Contact -> R.string.gl_form_hint_contact; FormKind.Site -> R.string.gl_form_hint_site }))
        }
    }
}

/** Назва папки (нова чи перейменування). */
@Composable
fun FolderNameDialog(title: String, initial: String, onDismiss: () -> Unit, suggested: String? = null, onApply: (String) -> Unit) {
    // Нова папка: поле порожнє, а типова назва («Папка 2») — лише підказкою; почав писати — вона зникає, нічого не
    // дописується. Не ввів нічого — береться саме вона.
    var name by remember { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val result = name.trim().ifEmpty { suggested.orEmpty() }
    SheetDialog(onDismissRequest = onDismiss, title = title, buttons = {
        SheetButton(stringResource(R.string.gl_cancel), onDismiss)
        SheetButton(stringResource(R.string.gl_apply), { onApply(result) }, tone = Tone.Confirm, enabled = result.isNotBlank())
    }) {
        SheetTextField(name, { name = it.take(Limits.NAME) }, suggested ?: stringResource(R.string.gl_folder_name_hint), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), focusRequester = focus)
    }
}

/** Меню папки: відкрити, назва, друк усіх її кодів, розпустити. */
@Composable
fun FolderMenu(folder: com.blacklaunch.intrivo.glyph.data.Folder, onDismiss: () -> Unit, onRename: () -> Unit, onPrintAll: (() -> Unit)?, onUngroup: () -> Unit, onDelete: () -> Unit) {
    SheetDialog(onDismissRequest = onDismiss, title = folder.name, menu = true) {
        Column {
            MenuRow(Glyph.Edit, stringResource(R.string.gl_folder_rename), onRename)
            if (onPrintAll != null) MenuRow(Glyph.Print, stringResource(R.string.gl_folder_print_all), onPrintAll)
            MenuRow(Glyph.Close, stringResource(R.string.gl_folder_ungroup), onUngroup)
            MenuRow(Glyph.Delete, stringResource(R.string.gl_folder_delete), onDelete, tone = Tone.Danger)
        }
    }
}

/** Попередження перед видаленням папки з усім вмістом — назавжди, тому червона кнопка й окреме питання. */
@Composable
fun FolderDeleteDialog(folder: com.blacklaunch.intrivo.glyph.data.Folder, count: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.gl_folder_delete_title, folder.name), buttons = {
        SheetButton(stringResource(R.string.gl_cancel), onDismiss)
        SheetButton(stringResource(R.string.gl_folder_delete_confirm), onConfirm, tone = Tone.Danger)
    }) {
        Text(
            if (count > 0) stringResource(R.string.gl_folder_delete_text, count) else stringResource(R.string.gl_folder_delete_empty),
            fontSize = 16.sp,
        )
    }
}

/** «У папку…»: наявні папки й «Нова папка». */
@Composable
fun FolderPicker(
    folders: List<com.blacklaunch.intrivo.glyph.data.Folder>,
    current: Long?,
    onDismiss: () -> Unit,
    onPick: (com.blacklaunch.intrivo.glyph.data.Folder) -> Unit,
    onNew: () -> Unit,
    /** Вийняти з папки в загальний список (null — пункту немає). */
    onTakeOut: (() -> Unit)? = null,
) {
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.gl_folder_move)) {
        Column(Modifier.bouncyScroll()) {
            if (onTakeOut != null) MenuRow(Glyph.Back, stringResource(R.string.gl_folder_take_out), onTakeOut)
            folders.filter { it.id != current }.forEach { f -> MenuRow(Glyph.Folder, f.name, { onPick(f) }) }
            MenuRow(Glyph.Plus, stringResource(R.string.gl_folder_new), onNew)
        }
    }
}

/**
 * Зміст коду: усе, що закодовано, — видно цілком і можна виправити (одна буква не та — не треба створювати заново).
 * Якщо такий зміст цим кодом не закодувати (задовгий QR, кирилиця в штрихкоді) — «Застосувати» неактивна й пояснення.
 */
@Composable
fun ContentDialog(code: QrCode, onDismiss: () -> Unit, onApply: (String) -> Unit) {
    var text by remember { mutableStateOf(code.content) }
    val format = code.codeFormat
    val valid = remember(text, code.format) { com.blacklaunch.intrivo.glyph.qr.Symbol.encode(text.trim(), code.codeKind) != null }
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.gl_content_edit), buttons = {
        SheetButton(stringResource(R.string.gl_cancel), onDismiss)
        SheetButton(stringResource(R.string.gl_apply), { onApply(text) }, tone = Tone.Confirm, enabled = valid && text.isNotBlank())
    }) {
        Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(
                        run {
                            Modifier
                                .clip(shape)
                                .background(if (focused) Oled.palette.fieldFillFocused else Oled.palette.fieldFill)
                                .border(1.dp, if (focused) Oled.palette.fieldRimFocused else Oled.palette.fieldRim, shape)
                        },
                    )
                    .fieldFrost(focused)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                com.blacklaunch.intrivo.ui.SoftTextField(
                    value = text,
                    onValueChange = { text = it },
                    textStyle = fieldStyle().copy(color = Oled.TextPrimary),
                    minLines = 3,
                    maxLines = 12,
                    interactionSource = interaction,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(
                if (valid || text.isBlank()) stringResource(R.string.gl_content_edit_hint, text.trim().length) else stringResource(kindHint(code.codeKind)),
                color = if (valid || text.isBlank()) Oled.TextSecondary else Oled.Danger,
                fontSize = 14.sp,
            )
        }
    }
}

/** Вибір виду коду: квадратні (QR, Data Matrix, Aztec) і штрихкоди (авто чи конкретний), з тим, що кожен приймає. */
@Composable
fun KindPicker(current: com.blacklaunch.intrivo.glyph.qr.CodeKind, onDismiss: () -> Unit, onPick: (com.blacklaunch.intrivo.glyph.qr.CodeKind) -> Unit) {
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(if (current.format == com.blacklaunch.intrivo.glyph.qr.CodeFormat.BARCODE) R.string.gl_kind_title_bar else R.string.gl_kind_title_qr),
        // Квадратних видів лише три — звичайне вікно під вміст; штрихкодів багато — високе, з прокруткою.
        tall = current.format == com.blacklaunch.intrivo.glyph.qr.CodeFormat.BARCODE) {
        Column(Modifier.bouncyScroll()) {
            // Лише види вибраної категорії: для QR — квадратні, для штрихкоду — лінійні (типово «Авто»).
            com.blacklaunch.intrivo.glyph.qr.CodeKind.entries.filter { it.format == current.format }.forEach { k ->
                val title = if (k == com.blacklaunch.intrivo.glyph.qr.CodeKind.AUTO) stringResource(R.string.gl_kind_auto) else k.title
                ChoiceRow(title, stringResource(kindHint(k)), selected = k == current) { onPick(k) }
            }
        }
    }
}

internal fun kindHint(k: com.blacklaunch.intrivo.glyph.qr.CodeKind): Int = when (k) {
    com.blacklaunch.intrivo.glyph.qr.CodeKind.QR -> R.string.gl_kind_hint_qr
    com.blacklaunch.intrivo.glyph.qr.CodeKind.DATA_MATRIX -> R.string.gl_kind_hint_datamatrix
    com.blacklaunch.intrivo.glyph.qr.CodeKind.AZTEC -> R.string.gl_kind_hint_aztec
    com.blacklaunch.intrivo.glyph.qr.CodeKind.AUTO -> R.string.gl_kind_hint_auto
    com.blacklaunch.intrivo.glyph.qr.CodeKind.CODE128 -> R.string.gl_kind_hint_code128
    com.blacklaunch.intrivo.glyph.qr.CodeKind.CODE39 -> R.string.gl_kind_hint_code39
    com.blacklaunch.intrivo.glyph.qr.CodeKind.CODE93 -> R.string.gl_kind_hint_code93
    com.blacklaunch.intrivo.glyph.qr.CodeKind.EAN13 -> R.string.gl_kind_hint_ean13
    com.blacklaunch.intrivo.glyph.qr.CodeKind.EAN8 -> R.string.gl_kind_hint_ean8
    com.blacklaunch.intrivo.glyph.qr.CodeKind.UPCA -> R.string.gl_kind_hint_upca
    com.blacklaunch.intrivo.glyph.qr.CodeKind.UPCE -> R.string.gl_kind_hint_upce
    com.blacklaunch.intrivo.glyph.qr.CodeKind.ITF -> R.string.gl_kind_hint_itf
    com.blacklaunch.intrivo.glyph.qr.CodeKind.CODABAR -> R.string.gl_kind_hint_codabar
}

/**
 * Багато кодів одразу. Серія: початок + номер (з нулями) + кінець — напр. «ПАЛЕТА-001…100». Список: кожен рядок — код.
 * Видно, що вийде, і скільки не підходить для вибраного виду коду; усі нові коди — в одну папку.
 */
@Composable
fun BatchDialog(list: Boolean, kind: com.blacklaunch.intrivo.glyph.qr.CodeKind, onDismiss: () -> Unit, onCreate: (List<String>, String) -> Unit) {
    var prefix by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("1") }
    var count by remember { mutableStateOf("10") }
    var digits by remember { mutableStateOf("3") }
    var suffix by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf("") }
    val contents = remember(list, prefix, first, count, digits, suffix, text) {
        if (list) {
            com.blacklaunch.intrivo.glyph.qr.Batch.lines(text)
        } else {
            com.blacklaunch.intrivo.glyph.qr.Batch.series(prefix, first.toLongOrNull() ?: 1, count.toIntOrNull() ?: 0, digits.toIntOrNull() ?: 0, suffix)
        }
    }
    val invalid = remember(contents, kind) { contents.count { com.blacklaunch.intrivo.glyph.qr.Symbol.encode(it, kind) == null } }
    val folderDefault = (if (list) stringResource(R.string.gl_batch_list_folder) else prefix.trim().trimEnd('-', '_', ' ', '/', '.').ifEmpty { stringResource(R.string.gl_batch_series_folder) })
    val number = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number, imeAction = ImeAction.Next)
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(if (list) R.string.gl_batch_list else R.string.gl_batch_series), tall = true, buttons = {
        SheetButton(stringResource(R.string.gl_cancel), onDismiss)
        SheetButton(stringResource(R.string.gl_batch_create), { onCreate(contents, folder.trim().ifEmpty { folderDefault }) }, tone = Tone.Confirm, enabled = contents.isNotEmpty() && invalid == 0)
    }) {
        Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (list) {
                val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                val shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            run {
                                Modifier.clip(shape).background(if (focused) Oled.palette.fieldFillFocused else Oled.palette.fieldFill).border(1.dp, if (focused) Oled.palette.fieldRimFocused else Oled.palette.fieldRim, shape)
                            },
                        )
                    .fieldFrost(focused)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    if (text.isEmpty()) Text(stringResource(R.string.gl_batch_list_hint), color = Oled.TextSecondary, fontSize = 16.sp)
                    com.blacklaunch.intrivo.ui.SoftTextField(
                        value = text,
                        onValueChange = { text = it.take(Limits.LIST_TEXT) },
                        textStyle = fieldStyle().copy(color = Oled.TextPrimary),
                        minLines = 5,
                        maxLines = 12,
                        interactionSource = interaction,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                SheetTextField(prefix, { prefix = it.take(Limits.NAME) }, stringResource(R.string.gl_batch_prefix), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SheetTextField(first, { first = it.filter(Char::isDigit).take(12) }, stringResource(R.string.gl_batch_first), Modifier.weight(1f), keyboardOptions = number)
                    SheetTextField(count, { count = it.filter(Char::isDigit).take(4) }, stringResource(R.string.gl_batch_count), Modifier.weight(1f), keyboardOptions = number)
                    SheetTextField(digits, { digits = it.filter(Char::isDigit).take(2) }, stringResource(R.string.gl_batch_digits), Modifier.weight(1f), keyboardOptions = number)
                }
                FieldHint(stringResource(R.string.gl_batch_numbers_hint))
                SheetTextField(suffix, { suffix = it.take(Limits.NAME) }, stringResource(R.string.gl_batch_suffix), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
            }
            SheetTextField(folder, { folder = it.take(Limits.NAME) }, folderDefault, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done))
            // Більше, ніж можна за раз, — береться перша тисяча, і про це видно.
            val wanted = if (list) remember(text) { text.lineSequence().count { it.isNotBlank() } } else count.toIntOrNull() ?: 0
            if (wanted > com.blacklaunch.intrivo.glyph.qr.Batch.MAX) FieldHint(stringResource(R.string.gl_batch_capped, com.blacklaunch.intrivo.glyph.qr.Batch.MAX))
            if (contents.isNotEmpty()) {
                val sample = if (contents.size <= 3) contents.joinToString(", ") else contents.take(2).joinToString(", ") + " … " + contents.last()
                Text(stringResource(R.string.gl_batch_preview, contents.size, sample), color = Oled.TextPrimary, fontSize = 15.sp)
            }
            if (invalid > 0) {
                Text(stringResource(R.string.gl_batch_invalid, invalid) + " " + stringResource(kindHint(kind)), color = Oled.Danger, fontSize = 14.sp)
            }
        }
    }
}


/** Вибір одного зі збережених кодів (з пошуком за назвою чи змістом). */
@Composable
fun SavedCodePicker(saved: List<QrCode>, onDismiss: () -> Unit, onPick: (QrCode) -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = remember(saved, query) {
        val q = query.trim()
        if (q.isEmpty()) saved else saved.filter { it.title.contains(q, ignoreCase = true) || it.content.contains(q, ignoreCase = true) }
    }
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.gl_fields_from_saved), tall = true) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetTextField(query, { query = it }, stringResource(R.string.gl_search_hint))
            Column(Modifier.bouncyScroll()) {
                shown.forEach { code ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable { onPick(code) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Text(code.title, color = Oled.TextPrimary, fontSize = 16.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        // Своя назва ховає зміст — покажемо, що саме підставиться.
                        if (code.name != null) Text(code.content, color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
