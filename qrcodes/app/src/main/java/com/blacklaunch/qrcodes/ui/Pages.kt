package com.blacklaunch.qrcodes.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.layout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.zIndex
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.qr.CodeFormat
import com.blacklaunch.qrcodes.qr.Symbol
import com.blacklaunch.qrcodes.qr.codeFormat
import com.blacklaunch.qrcodes.qr.codeKind
import com.blacklaunch.qrcodes.ui.theme.Oled
import java.text.DateFormat
import java.util.Date

/**
 * Перша сторінка — «Вибране»: відзначені коди сіткою (на телефоні — у два стовпчики, на ширшому екрані — більше).
 * Дотик — код на весь екран. Довге натискання: відпустив на місці — меню; затиснув і ведеш — код їде за пальцем,
 * інші розступаються (так міняєш порядок); кинув на плашку вгорі — прибрати з вибраного (як «Прибрати» в Black Glass).
 */
@Composable
fun FavoritesPage(
    favorites: List<QrCode>?,
    onOpen: (QrCode) -> Unit,
    onMenu: (QrCode) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onUnfavorite: (QrCode) -> Unit,
    zone: DropZone,
    /** Зміст коду на обкладинці форми (null — звичайна плитка форми). */
    coverOf: (QrCode) -> String? = { null },
) {
    val haptics = LocalHaptics.current
    if (favorites == null) return
    if (favorites.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.favorites_empty), color = Oled.TextSecondary, fontSize = 18.sp, textAlign = TextAlign.Center)
        }
        return
    }
    val grid = rememberLazyGridState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var order by remember { mutableStateOf(favorites) }
    // Після перетягування тримаємо новий порядок, доки база його не поверне (інакше коди на мить стрибають назад).
    var pending by remember { mutableStateOf<List<Long>?>(null) }
    if (pending != null && favorites.map { it.id } == pending) pending = null
    if (draggingId == null && pending == null) order = favorites
    if (pending != null && draggingId == null) {
        val byId = favorites.associateBy { it.id }
        order = pending!!.mapNotNull { byId[it] } + favorites.filter { it.id !in pending!! }
    }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    var gridOrigin by remember { mutableStateOf(Offset.Zero) }

    fun itemAt(p: Offset) = grid.layoutInfo.visibleItemsInfo.firstOrNull {
        p.x >= it.offset.x && p.x <= it.offset.x + it.size.width && p.y >= it.offset.y && p.y <= it.offset.y + it.size.height
    }

    Box(Modifier.fillMaxSize()) {
        // Кілька кодів, що поміщаються, — теж гойдаються на краях, як усе в програмі.
        val gridFits = !grid.canScrollForward && !grid.canScrollBackward
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 150.dp),
            state = grid,
            userScrollEnabled = !gridFits,
            modifier = Modifier
                .fillMaxSize()
                .bounceWhenFits(gridFits)
                .onGloballyPositioned { gridOrigin = it.positionInRoot() }
                .fadingEdges(grid)
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val item = itemAt(down.position) ?: return@awaitEachGesture
                        val held = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                        val code = order.firstOrNull { it.id == item.key } ?: return@awaitEachGesture
                        haptics.longPress()
                        grab = down.position - Offset(item.offset.x.toFloat(), item.offset.y.toFloat())
                        finger = held.position
                        val ghostSymbol = SymbolCache.forCode(code)
                        // Поки лише тримаєш — нічого не відривається й плашка «Прибрати» не з'являється (відпустиш —
                        // меню, без «смику»). Повів пальцем — плитка відривається й іде за ним, угорі — «Прибрати».
                        fun lift() {
                            draggingId = code.id
                            zone.visible = true
                            // Код, що тягнеш, малюється над усім (і над плашкою «Прибрати»), а не всередині сітки.
                            zone.ghostSize = item.size
                            zone.ghostAt = gridOrigin + finger - grab
                            zone.ghost = { FavTile(code, ghostSymbol, coverOf, null) }
                        }
                        var moved = false
                        while (true) {
                            // Initial — щоб дотик після довгого натискання не відкрив ще й код на весь екран.
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            event.changes.forEach { it.consume() }
                            if (!change.pressed) break
                            if (!moved && (change.position - held.position).getDistance() > viewConfiguration.touchSlop) {
                                moved = true
                                lift()
                            }
                            finger = change.position
                            if (!moved) continue
                            zone.ghostAt = gridOrigin + finger - grab
                            // Плитка під пальцем вища за плашку: влучив, щойно палець дійшов трохи нижче її краю.
                            val over = zone.rect.copy(bottom = zone.rect.bottom + 40.dp.toPx()).contains(gridOrigin + finger)
                            if (over != zone.over) haptics.tick()
                            zone.over = over
                            // Міняємо місцями, лише коли палець у середині чужої клітинки (не на межі) — без сіпання.
                            val target = itemAt(finger)?.takeIf { t ->
                                val ix = t.size.width * 0.22f
                                val iy = t.size.height * 0.22f
                                finger.x >= t.offset.x + ix && finger.x <= t.offset.x + t.size.width - ix &&
                                    finger.y >= t.offset.y + iy && finger.y <= t.offset.y + t.size.height - iy
                            }
                            if (!over && target != null && target.key != code.id) {
                                val from = order.indexOfFirst { it.id == code.id }
                                val to = order.indexOfFirst { it.id == target.key }
                                if (from >= 0 && to >= 0) {
                                    // Сітка тримається за перший видимий код — без цього вона «їде» слідом за ним.
                                    grid.requestScrollToItem(grid.firstVisibleItemIndex, grid.firstVisibleItemScrollOffset)
                                    order = order.toMutableList().apply { add(to, removeAt(from)) }
                                    haptics.tick()
                                }
                            }
                        }
                        val dropped = zone.over && moved
                        if (dropped) {
                            // Влучив: код пірнає в плашку (меншає й тоне в ній), плашка ковтає його — і тоді прибрано.
                            haptics.delete()
                            scope.launch {
                                zone.swallow.snapTo(0f)
                                zone.swallow.animateTo(1f, tween(SWALLOW_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                                onUnfavorite(code)
                                zone.ghost = null
                                zone.over = false
                                zone.visible = false
                                draggingId = null
                                zone.swallow.snapTo(0f)
                            }
                            return@awaitEachGesture
                        }
                        zone.ghost = null
                        zone.over = false
                        zone.visible = false
                        when {
                            !moved -> onMenu(code)
                            order.map { it.id } != favorites.map { it.id } -> {
                                pending = order.map { it.id }
                                onReorder(order.map { it.id })
                            }
                        }
                        draggingId = null
                    }
                },
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            items(order, key = { it.id }) { code ->
                val press = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                val symbol = remember(code.content, code.format, EnterAfter.isOn(code.id), EnterWay.mode) { SymbolCache.forCode(code) }
                val dragged = code.id == draggingId
                Column(
                    Modifier
                        .zIndex(if (dragged) 1f else 0f)
                        .then(if (dragged) Modifier else Modifier.animateItem(fadeInSpec = ITEM_IN, fadeOutSpec = ITEM_OUT))
                        .graphicsLayer {
                            // Сам код під пальцем малює [DropGhost] поверх усього; тут лишається порожнє місце, куди він
                            // повернеться (або куди стануть інші).
                            if (dragged) alpha = 0f
                        }
                        // Натискається вся плитка, але «прогинається» лише сама картка — підпис стоїть на місці.
                        .clickable(interactionSource = press, indication = null) { haptics.tap(); onOpen(code) }
                        .padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    FavTile(code, symbol, coverOf, press)
                }
            }
        }
    }
}

/** Плитка вибраного: картка коду (або форми) і підпис. [press] — натискання, від якого прогинається лише картка. */
@Composable
private fun FavTile(code: QrCode, symbol: Symbol?, coverOf: (QrCode) -> String?, press: androidx.compose.foundation.interaction.MutableInteractionSource?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).then(if (press != null) Modifier.indication(press, com.blacklaunch.qrcodes.ui.theme.BodyPress) else Modifier)) {
    val cover = if (code.isForm) coverOf(code) else null
    val coverSymbol = remember(cover) { cover?.let { Symbol.encode(it, com.blacklaunch.qrcodes.qr.CodeKind.QR) } }
    if (coverSymbol != null) {
        // Код на обкладинці — сканують просто з вибраного, не відкриваючи форму.
        CodeImage(coverSymbol, Modifier.fillMaxWidth(), seed = code.id.toInt())
    } else if (code.isPrivate) {
        // Приватне — без самого коду: інакше його зчитали б просто зі списку.
        Box(Modifier.fillMaxWidth().aspectRatio(1f).pencilFrame(16.dp, seed = code.id.toInt(), alpha = 0.7f), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphIcon(Glyph.Lock, null, size = 56.dp)
                Text(stringResource(R.string.private_mark), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    } else if (code.isForm) {
        // Форма для сканера — квадратна плитка зі значком форми (дотик — відкрити заповнення).
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).pencilFrame(16.dp, seed = code.id.toInt(), alpha = 0.7f),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GlyphIcon(Glyph.Template, null, size = 56.dp)
                Text(stringResource(R.string.form_entry_sub), color = Oled.TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
            }
        }
    } else {
        // Штрихкод нижчий за QR — ставимо його посередині такої самої квадратної клітинки, щоб підписи
        // в ряду стояли на одній лінії.
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            CodeImage(symbol, Modifier.fillMaxWidth(), seed = code.id.toInt(), barcode = code.codeFormat == CodeFormat.BARCODE)
        }
    }
    }
    // Назва — до двох рядків, переноси лише між словами; довге слово (напр. «Прийомка(шаблон)») не рветься,
    // а трохи зменшується, щоб уміститися.
    FitLabel(code.title, color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
    }
}

/** Плашка, на яку кидають код, щоб прибрати з вибраного. Малюється вгорі екрана (над вкладками, не на кодах). */
class DropZone {
    var visible by mutableStateOf(false)
    var over by mutableStateOf(false)
    var rect by mutableStateOf(androidx.compose.ui.geometry.Rect.Zero)
    /** Код, що тягнуть (малюється поверх плашки), де він (лівий верхній кут у вікні) і якого розміру. */
    var ghost by mutableStateOf<(@Composable () -> Unit)?>(null)
    var ghostAt by mutableStateOf(Offset.Zero)
    var ghostSize by mutableStateOf(androidx.compose.ui.unit.IntSize.Zero)
    /** 0 → 1: кинутий код пірнає в плашку. */
    val swallow = androidx.compose.animation.core.Animatable(0f)
}

/** Код під пальцем — над усім, і над плашкою: видно, що кладеш його саме на неї. */
@Composable
fun DropGhost(zone: DropZone) {
    val tile = zone.ghost ?: return
    var origin by remember { mutableStateOf(Offset.Zero) }
    val d = androidx.compose.ui.platform.LocalDensity.current
    val shrink by androidx.compose.animation.core.animateFloatAsState(if (zone.over) 0.56f else 1f, tween(160), label = "ghostShrink")
    // Підйом (ЄДИНЕ ПРАВИЛО для «тримай і тягни»): плитка лишається свого розміру (щойно натиснута — ледь менша, і
    // м'яко вертається до свого), без збільшення; меншає лише над плашкою «Прибрати».
    val lift = remember(tile) { androidx.compose.animation.core.Animatable(LIFT_FROM) }
    androidx.compose.runtime.LaunchedEffect(tile) { lift.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = 420f)) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        Box(
            Modifier
                .size(with(d) { zone.ghostSize.width.toDp() }, with(d) { zone.ghostSize.height.toDp() })
                .graphicsLayer {
                    val k = zone.swallow.value
                    val half = Offset(zone.ghostSize.width / 2f, zone.ghostSize.height / 2f)
                    val from = zone.ghostAt - origin
                    val to = zone.rect.center - origin - half
                    translationX = from.x + (to.x - from.x) * k
                    translationY = from.y + (to.y - from.y) * k
                    val sc = shrink * lift.value * (1f - 0.85f * k)
                    scaleX = sc
                    scaleY = sc
                    alpha = (1f - k * k) * 0.96f
                },
        ) { tile() }
    }
}

/**
 * Плашка-ціль для перетягування («Прибрати», «Видалити»). Влучив — вона трохи більшає й наливається червоним (разом із
 * тіком вібрації в того, хто тягне): ясно, що відпустиш — і прибрано. [onRect] — де вона (з запасом), для перевірки.
 */
@Composable
fun DropTargetPill(text: String, over: Boolean, onRect: (androidx.compose.ui.geometry.Rect) -> Unit, modifier: Modifier = Modifier, gulp: () -> Float = { 0f }) {
    val grow by androidx.compose.animation.core.animateFloatAsState(if (over) 1.08f else 1f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "dropGrow")
    // У спокої — вже червонувата (ясно, що це «прибрати»); під кодом — налита червоним, яскрава.
    val page = Oled.palette.page
    val rest = Oled.Danger.copy(alpha = 0.2f).compositeOver(page)
    // На темних темах червоний світліший (для тексту) — для заливки беремо глибший, щоб білий напис читався.
    val hot = if (Oled.palette.light) Oled.Danger else androidx.compose.ui.graphics.lerp(Oled.Danger, Color(0xFFB71C1C), 0.7f)
    val fill by androidx.compose.animation.animateColorAsState(if (over) hot else rest, tween(140), label = "dropFill")
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .onGloballyPositioned { onRect(it.boundsInRoot().inflate(24f)) }
            .graphicsLayer {
                // Ковтнула код — коротко «здувається» й повертається.
                val g = kotlin.math.sin(Math.PI * gulp()).toFloat()
                val sc = grow * (1f + 0.07f * g)
                scaleX = sc
                scaleY = sc
            }
            // Своя плашка (не плита теми — та перекривала б червоне): червоне скло з відблиском угорі й червоним краєм.
            .background(fill, RoundedCornerShape(NOTICE_RADIUS))
            .background(
                Brush.verticalGradient(0f to Color.White.copy(alpha = if (over) 0.22f else 0.14f), 0.5f to Color.Transparent),
                RoundedCornerShape(NOTICE_RADIUS),
            )
            .border(if (over) 2.dp else 1.5.dp, Oled.Danger.copy(alpha = if (over) 1f else 0.7f), RoundedCornerShape(NOTICE_RADIUS)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (over) Color.White else Oled.Danger,
            fontSize = 17.sp,
            fontWeight = if (over) androidx.compose.ui.text.font.FontWeight.Medium else null,
        )
    }
}

/** Сама плашка — того ж розміру й на тому ж місці, що й сповіщення. */
@Composable
fun DropZonePill(zone: DropZone, text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = zone.visible,
            enter = fadeIn(tween(OPEN_MS)),
            exit = fadeOut(tween(CLOSE_MS)),
            modifier = Modifier.noticePlace(),
        ) {
            DropTargetPill(text, zone.over || zone.swallow.value > 0f, { zone.rect = it }, gulp = { zone.swallow.value })
        }
    }
}

/**
 * Друга сторінка — створення: зверху код того, що вводиш (живцем), під ним — збережені, внизу — капсула вводу.
 * Свайп уліво по збереженому — видалити, довге натискання — меню, дотик — на весь екран.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CreatePage(
    input: TextFieldValue,
    onInputChange: (TextFieldValue) -> Unit,
    mode: InputMode,
    onModeClick: () -> Unit,
    onSave: () -> Unit,
    saved: List<QrCode>?,
    folders: List<com.blacklaunch.qrcodes.data.Folder>,
    listActions: SavedListActions,
    focusRequester: FocusRequester,
    format: com.blacklaunch.qrcodes.qr.CodeKind,
    onFormatChange: (com.blacklaunch.qrcodes.qr.CodeKind) -> Unit,
    /** Пошук у збережених — у тій самій капсулі. */
    searching: Boolean = false,
    searchValue: TextFieldValue = TextFieldValue(""),
    onSearchChange: (TextFieldValue) -> Unit = {},
    onSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    openFolderId: Long? = null,
    onOpenFolder: (Long?) -> Unit = {},
    /** Режим «Вибрати кілька»: скільки вибрано (null — звичайна капсула внизу). */
    selectionCount: Int? = null,
    onSelectionClose: () -> Unit = {},
    onSelectionLabel: () -> Unit = {},
    onSelectionFolder: () -> Unit = {},
    onSelectionDelete: () -> Unit = {},
    onSelectionShare: () -> Unit = {},
    onSelectionAll: () -> Unit = {},
) {
    val haptics = LocalHaptics.current
    val symbol = remember(input.text, format) { Symbol.encode(input.text, format) }
    val tooLong = input.text.isNotEmpty() && symbol == null
    val barcode = format.format == CodeFormat.BARCODE
    // Довжина правильна, а контрольна цифра — ні: кажемо, яка має бути, а не «12 або 13 цифр».
    val checkDigit = if (tooLong) Symbol.expectedCheckDigit(input.text, format) else null
    var kindPicker by remember { mutableStateOf(false) }
    // Список збережених і його гойдання — спільні з прев'ю вгорі: жест по прев'ю гортає й гойдає список.
    // У папки список свій ([FolderPages]), тож загальний лишається там, де його залишив.
    val rootList = androidx.compose.foundation.lazy.rememberLazyListState()
    val rootScroll = androidx.compose.foundation.rememberOverscrollEffect()
    var listState by remember { mutableStateOf(rootList) }
    var overscroll by remember { mutableStateOf(rootScroll) }
    // Поле з кодом порожнє — під час гортання від'їжджає вгору, щоб було видно більше папок. Є код чи пошук — стоїть.
    val decay = androidx.compose.animation.rememberSplineBasedDecay<Float>()
    val lift = remember(decay) { HeaderLift(rootList, decay) }
    // Список, капсула й кнопки внизу сторінок не гортають (лише місце під код і назви вгорі).
    val hold = LocalPageHold.current
    val free = input.text.isEmpty() && !searching
    androidx.compose.runtime.SideEffect { lift.allowed = free }
    androidx.compose.runtime.LaunchedEffect(free) {
        lift.stop()
        if (!free && lift.hidden > 0f) androidx.compose.animation.core.animate(lift.hidden, 0f, animationSpec = tween(OPEN_MS)) { v, _ -> lift.hidden = v }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = PAGE_SIDE, vertical = 8.dp).catchGlide(lift)) {
        // Під час пошуку вгорі нічого не створюємо — місце віддаємо знайденому.
        AnimatedVisibility(!searching, enter = androidx.compose.animation.expandVertically(tween(OPEN_MS)) + fadeIn(tween(OPEN_MS)), exit = androidx.compose.animation.shrinkVertically(tween(CLOSE_MS)) + fadeOut(tween(CLOSE_MS))) {
        Column {
        // Що створюємо — вибирається раз тут і зберігається з кодом (у списку, на весь екран, на наклейці — так само).
        // Три однакові кнопки: QR-код, Штрихкод і вид кодування (для вибраного з них — «▾» відкриває список саме його видів).
        EqualWidthRow(Modifier.fillMaxWidth().padding(bottom = 12.dp), gap = 8.dp) {
            ChoiceChip(stringResource(R.string.format_qr), !barcode) { if (barcode) onFormatChange(com.blacklaunch.qrcodes.qr.CodeKind.QR) }
            ChoiceChip(stringResource(R.string.format_barcode), barcode) { if (!barcode) onFormatChange(com.blacklaunch.qrcodes.qr.CodeKind.AUTO) }
            ChoiceChip((if (format == com.blacklaunch.qrcodes.qr.CodeKind.AUTO) stringResource(R.string.kind_auto) else format.title) + " ▾", false) { kindPicker = true }
        }
        if (kindPicker) {
            KindPicker(format, onDismiss = { kindPicker = false }) {
                onFormatChange(it)
                kindPicker = false
            }
        }
        }
        }
        Column(Modifier.fillMaxWidth().liftedBy(lift).dragIntoList(listState, overscroll, lift)) {
        AnimatedVisibility(!searching, enter = androidx.compose.animation.expandVertically(tween(OPEN_MS)) + fadeIn(tween(OPEN_MS)), exit = androidx.compose.animation.shrinkVertically(tween(CLOSE_MS)) + fadeOut(tween(CLOSE_MS))) {
        // Віконце сталого розміру — однакове для QR і штрихкоду (нічого не стрибає): біла картка, QR — квадратом по
        // центру, штрихкод — смугою на всю ширину.
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val cardH = qrPreviewSide(maxWidth)
            val cardW = minOf(maxWidth * 0.86f, cardH * 1.35f)
            if (symbol != null) {
                Box(
                    Modifier
                        .size(cardW, cardH)
                        // Обвідка — саме по краю білої картки, без проміжного шару.
                        .cardEdge(14.dp, seed = 3)
                        .clip(RoundedCornerShape(14.dp))
                        .background(QrPaper),
                    contentAlignment = Alignment.Center,
                ) {
                    CodeImage(
                        symbol,
                        if (barcode) Modifier.width(cardW - 32.dp) else Modifier.size(cardH - 28.dp),
                        framed = false,
                    )
                }
            } else {
                Box(Modifier.size(cardW, cardH).pencilFrame(14.dp, seed = 3, alpha = 0.35f).padding(20.dp), contentAlignment = Alignment.Center) {
                    Text(
                        if (checkDigit != null) stringResource(R.string.kind_check_digit, checkDigit.toString()) else stringResource(
                            when {
                                !tooLong -> R.string.preview_hint
                                // Не підходить — підказка саме для цього виду (що він приймає).
                                format == com.blacklaunch.qrcodes.qr.CodeKind.AUTO -> R.string.barcode_invalid
                                format == com.blacklaunch.qrcodes.qr.CodeKind.QR -> R.string.too_long
                                else -> kindHint(format)
                            },
                        ),
                        color = if (tooLong) Oled.Danger else Oled.TextSecondary,
                        fontSize = 17.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        }
        // Помічниця: одна підказка «що далі» за станом (не повторює текст у віконці — лише доповнює).
        if (Helper.on && selectionCount == null) HelperTip(
            stringResource(
                when {
                    searching -> R.string.tip_search
                    tooLong -> R.string.tip_fix
                    input.text.isNotEmpty() -> R.string.tip_ready
                    else -> R.string.tip_empty
                },
            ),
            Modifier.padding(top = 10.dp),
            all = listOf(R.string.tip_fix, R.string.tip_ready, R.string.tip_empty).map { stringResource(it) },
        )
        // Над віконцем і під ним — однакові 12 dp: прев'ю стоїть рівно між кнопками й списком.
        Spacer(Modifier.height(12.dp))
        }
        // Відкрити папку — перегорнути сторінку вглиб, «Назад» — назад (RULES.md, С7): назва, рядки й «Назад» ідуть разом,
        // і два списки ніколи не просвічують один крізь одного.
        androidx.compose.animation.AnimatedContent(
            targetState = openFolderId,
            transitionSpec = {
                (androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished)
                    .using(null)
            },
            label = "folderPage",
            modifier = Modifier.weight(1f).fillMaxWidth().holdsPage(hold).ignoreSideways().nestedScroll(lift).toScreenEdges(PAGE_SIDE),
        ) { shown ->
            val active = shown == openFolderId
            val list = if (shown == null) rootList else androidx.compose.foundation.lazy.rememberLazyListState()
            val effect = if (shown == null) rootScroll else androidx.compose.foundation.rememberOverscrollEffect()
            // Верх сторінки гортає й гойдає той список, що зараз на екрані.
            if (active) androidx.compose.runtime.SideEffect {
                listState = list
                overscroll = effect
                lift.list = list
            }
            Column(Modifier.fillMaxSize().then(pageTurn { openFolderId != null }).padding(horizontal = PAGE_SIDE)) {
                SavedList(
                    saved, folders, listActions, Modifier.weight(1f).fillMaxWidth(),
                    query = if (searching) searchValue.text else "",
                    openFolderId = shown,
                    onOpenFolder = onOpenFolder,
                    listState = list,
                    overscroll = effect,
                    headerHidden = lift.lifted,
                    active = active,
                )
                // У папці — «Назад» унизу праворуч, рівно над ✓ (той самий правий край, що й у кнопки збереження).
                if (shown != null) AnimatedVisibility(
                    selectionCount == null && !searching,
                    enter = androidx.compose.animation.expandVertically(tween(OPEN_MS)) + fadeIn(tween(OPEN_MS)),
                    exit = androidx.compose.animation.shrinkVertically(tween(CLOSE_MS)) + fadeOut(tween(CLOSE_MS)),
                ) { BackBar({ onOpenFolder(null) }, edge = 0.dp) }
            }
        }
        Box(Modifier.holdsPage(hold)) {
        if (selectionCount != null) {
            SelectionBar(selectionCount, onSelectionClose, onSelectionLabel, onSelectionFolder, onSelectionDelete, onSelectionShare, onSelectionAll)
        } else InputCapsule(
            value = if (searching) searchValue else input,
            onValueChange = if (searching) onSearchChange else onInputChange,
            mode = mode,
            onModeClick = onModeClick,
            onClear = { if (searching) onSearchChange(TextFieldValue("")) else onInputChange(TextFieldValue("")) },
            onSave = onSave,
            canSave = symbol != null,
            focusRequester = focusRequester,
            modifier = Modifier.padding(top = 8.dp),
            searching = searching,
            onSearch = onSearch,
            onCloseSearch = onCloseSearch,
        )
        }
    }
}

/** Нижня панель режиму вибору: скільки вибрано, «скасувати» і дії з вибраними. */
@Composable
private fun SelectionBar(count: Int, onClose: () -> Unit, onLabel: () -> Unit, onFolder: () -> Unit, onDelete: () -> Unit, onShare: () -> Unit, onAll: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // «Вибрано: N» і «Назад» праворуч — вийти з вибору (те саме місце й вигляд, що скрізь).
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.padding(start = 6.dp).weight(1f).height(ButtonSize.height), contentAlignment = Alignment.CenterStart) {
                ButtonLabel(stringResource(R.string.selected_n, count), Oled.TextPrimary, fontSize = 17.sp, align = TextAlign.Start)
            }
            SheetButton(stringResource(R.string.select_all), onAll, compact = true)
            Spacer(Modifier.width(8.dp))
            SheetButton(stringResource(R.string.help_back), onClose)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton(stringResource(R.string.sel_to_label), onLabel, tone = Tone.Confirm, enabled = count > 0, compact = true, modifier = Modifier.weight(1f))
            SheetButton(stringResource(R.string.give), onShare, enabled = count > 0, compact = true, modifier = Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetButton(stringResource(R.string.sel_to_folder), onFolder, enabled = count > 0, compact = true, modifier = Modifier.weight(1f))
            SheetButton(stringResource(R.string.delete), onDelete, tone = Tone.Danger, enabled = count > 0, compact = true, modifier = Modifier.weight(1f))
        }
    }
}

/** Ширина штрихкоду вгорі «Створити» і на весь екран: ширший за QR, щоб смуги не були надто тонкими. */
fun barPreviewWidth(available: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp = minOf(available * 0.92f, 360.dp)

/** Розмір коду вгорі сторінки «Створити» — такий самий і в коду на весь екран (зручно для сканера). */
fun qrPreviewSide(available: androidx.compose.ui.unit.Dp): androidx.compose.ui.unit.Dp = minOf(available * 0.62f, 260.dp)

/** Рядок збереженого коду: маленький код, назва (зміст ховається, якщо є своя назва), дата, зірка вибраного. */
@Composable
internal fun SavedRow(code: QrCode, modifier: Modifier, checked: Boolean? = null) {
    val symbol = remember(code.content, code.format, EnterAfter.isOn(code.id), EnterWay.mode) { SymbolCache.forCode(code) }
    Row(
        Modifier
            .fillMaxWidth()
            .background(Oled.RowFill)
            .then(modifier)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) {
            if (code.isPrivate) {
                Box(Modifier.size(48.dp).pencilFrame(10.dp, seed = code.id.toInt(), alpha = 0.7f), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Lock, stringResource(R.string.private_mark), size = 26.dp)
                }
            } else if (code.isForm) {
                // Форма для сканера — значок форми, а не код.
                Box(Modifier.size(48.dp).pencilFrame(10.dp, seed = code.id.toInt(), alpha = 0.7f), contentAlignment = Alignment.Center) {
                    GlyphIcon(Glyph.Template, null, size = 26.dp)
                }
            } else {
                val bars = code.codeFormat == CodeFormat.BARCODE
                CodeImage(symbol, Modifier.width(if (bars) 60.dp else 48.dp), seed = code.id.toInt(), radius = 8.dp, barcode = bars)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(code.title, color = Oled.TextPrimary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                (if (code.isForm) stringResource(R.string.form_entry_sub) + " · " else "") +
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(code.createdAt)),
                color = Oled.TextSecondary,
                fontSize = 13.sp,
            )
        }
        if (code.isFavorite) {
            GlyphIcon(Glyph.Star, stringResource(R.string.in_favorites), tint = Oled.TextSecondary, size = 20.dp)
        }
        if (checked != null) {
            // Режим вибору: кружечок, вибраний — яскравий кант і ✓.
            Box(
                Modifier.padding(start = 10.dp).size(28.dp).pencilFrame(14.dp, seed = code.id.toInt(), alpha = if (checked) 0.95f else 0.35f, ink = if (checked) SelectedInk else SheetInk),
                contentAlignment = Alignment.Center,
            ) {
                if (checked) GlyphIcon(Glyph.Save, null, tint = Oled.TextPrimary, size = 16.dp)
            }
        }
    }
}

private const val SWALLOW_MS = 280

/** З якого розміру (частка від піднятого) виростає піднята плитка — як натиснута кнопка. */
internal const val LIFT_FROM = 0.97f

/** Поля сторінки «Створити» збоку. */
private val PAGE_SIDE = 16.dp

/** Ширше за поля сторінки, до самих країв екрана: те, що рухається вбік, не зрізає невидима межа поля. */
private fun Modifier.toScreenEdges(side: Dp): Modifier = layout { measurable, constraints ->
    val extra = side.roundToPx()
    val placeable = measurable.measure(constraints.copy(minWidth = constraints.minWidth + 2 * extra, maxWidth = constraints.maxWidth + 2 * extra))
    layout(placeable.width - 2 * extra, placeable.height) { placeable.place(-extra, 0) }
}
