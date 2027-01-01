package com.blacklaunch.qrcodes.ui

import androidx.compose.ui.composed
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxHeight

import kotlinx.coroutines.launch

import androidx.compose.runtime.snapshotFlow

import androidx.compose.runtime.rememberCoroutineScope

import androidx.compose.runtime.LaunchedEffect

import androidx.compose.animation.core.Animatable

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import com.blacklaunch.qrcodes.ui.theme.rowClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import android.os.Build
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.qr.Symbol
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.bodyClickable
import com.blacklaunch.qrcodes.ui.theme.fieldFrost
import com.blacklaunch.qrcodes.ui.theme.pageBackground

private val FieldShape = RoundedCornerShape(28.dp)

/** Звідки береться текст для коду. */
enum class InputMode { Manual, ScanQr, PhotoText }

fun InputMode.glyph(): Glyph = when (this) {
    InputMode.Manual -> Glyph.Keyboard
    InputMode.ScanQr -> Glyph.ScanQr
    InputMode.PhotoText -> Glyph.Photo
}

/** Стиль тексту в полях — шрифт теми. */
@Composable
internal fun fieldStyle(): TextStyle = TextStyle(fontFamily = UiFont, fontSize = 18.sp, lineHeight = 22.sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both))

/**
 * Капсула внизу — як поле пошуку Black Glass, на тому самому місці: поле з рамкою олівцем, усередині ліворуч —
 * вибір способу (вручну / сканувати QR / текст із фото), праворуч — «Очистити»; збоку — кругла кнопка «Зберегти».
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun InputCapsule(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    mode: InputMode,
    onModeClick: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit,
    canSave: Boolean,
    focusRequester: FocusRequester,
    modifier: Modifier = Modifier,
    /** Пошук у збережених: та сама капсула, лупа ліворуч, кругла кнопка — «закрити пошук». */
    searching: Boolean = false,
    onSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
) {
    val haptics = LocalHaptics.current
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // Свій м'який курсор (SoftCaret): поле — просте, з тим самим оформленням Material, щоб знати, де каретка.
    val caret = rememberSoftCaret()
    val colors = TextFieldDefaults.colors(
        focusedTextColor = Oled.TextPrimary,
        unfocusedTextColor = Oled.TextPrimary,
        cursorColor = Oled.palette.caret,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
    )
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .pencilFrame(28.dp, seed = 11)
                .clip(FieldShape)
                .fieldFrost(focused)
                .focusRequester(focusRequester)
                // Порожнє поле й один рядок тексту — однаково високі й з великим системним шрифтом.
                .defaultMinSize(minHeight = TextFieldDefaults.MinHeight + 12.dp * (androidx.compose.ui.platform.LocalDensity.current.fontScale - 1f).coerceIn(0f, 1f)),
            maxLines = 4,
            textStyle = fieldStyle().copy(color = Oled.TextPrimary),
            cursorBrush = caret.brush(),
            keyboardOptions = KeyboardOptions(imeAction = if (searching) ImeAction.Search else ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (canSave) onSave() }),
            interactionSource = interaction,
            onTextLayout = { caret.layout = it },
        ) { inner ->
        TextFieldDefaults.DecorationBox(
            value = value.text,
            innerTextField = { Box(Modifier.softCaret(caret, value.selection, focused, value.text)) { inner() } },
            enabled = true,
            singleLine = false,
            visualTransformation = androidx.compose.ui.text.input.VisualTransformation.None,
            interactionSource = interaction,
            colors = colors,
            container = {},
            placeholder = {
                // Невеликий проміжок від курсора; не вміщається — дрібніше, а не обрізане слово.
                // Висота стала й не більша за рядок тексту: перша літера не міняє висоти капсули.
                Box(Modifier.padding(start = 4.dp).height(24.dp), contentAlignment = Alignment.CenterStart) {
                    ButtonLabel(stringResource(if (searching) R.string.search_hint else R.string.input_hint), Oled.TextSecondary, fontSize = 16.sp, align = TextAlign.Start)
                }
            },
            leadingIcon = {
                Box(
                    Modifier
                        .padding(start = 6.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !searching) { haptics.tap(); onModeClick() },
                    contentAlignment = Alignment.Center,
                ) {
                    GlyphIcon(if (searching) Glyph.Search else mode.glyph(), stringResource(if (searching) R.string.search else R.string.mode_choose), tint = Oled.TextSecondary)
                }
            },
            trailingIcon = when {
                value.text.isNotEmpty() -> {
                    {
                        // Стале місце: зі збільшеним шрифтом слово забирало поле, капсула росла й штовхала список.
                        Box(
                            Modifier.padding(end = 6.dp).size(width = 80.dp, height = 40.dp).clip(RoundedCornerShape(12.dp)).clickable { haptics.tap(); onClear() }.padding(horizontal = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) { ButtonLabel(stringResource(R.string.clear), Oled.TextSecondary) }
                    }
                }
                // Порожня капсула — лупа в кінці: дотик — пошук у збережених (дотик у поле — створення коду).
                !searching -> {
                    {
                        Box(
                            Modifier.padding(end = 6.dp).size(40.dp).clip(CircleShape).clickable { haptics.tap(); onSearch() },
                            contentAlignment = Alignment.Center,
                        ) {
                            GlyphIcon(Glyph.Search, stringResource(R.string.search), tint = Oled.TextSecondary)
                        }
                    }
                }
                else -> null
            },
        )
        }
        Spacer(Modifier.width(10.dp))
        if (searching) {
            RoundButton(glyph = Glyph.Close, description = stringResource(R.string.close), onClick = onCloseSearch)
        } else {
            RoundButton(
                glyph = Glyph.Save,
                description = stringResource(R.string.save),
                onClick = onSave,
                ink = if (canSave) Oled.Confirm else SheetInk,
                enabled = canSave,
            )
        }
    }
}

/** Кругла кнопка 56 dp з рамкою олівцем — як мікрофон у Black Glass. */
@Composable
fun RoundButton(glyph: Glyph, description: String, onClick: () -> Unit, ink: Color = SheetInk, enabled: Boolean = true, size: Dp = 56.dp) {
    val haptics = LocalHaptics.current
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            // Дотик — перед малюнком кнопки: втискається вся кнопка (у досьє — разом із металевим обідком).
            .bodyClickable(enabled = enabled) { haptics.tap(); onClick() }
            .background(Oled.Black, CircleShape)
            .pencilFrame(size / 2, seed = 13, ink = ink, alpha = if (enabled) 0.85f else 0.35f),
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph, description, tint = if (enabled) ink else Oled.TextSecondary.copy(alpha = 0.5f))
    }
}

/**
 * Код на екрані: чорне на світлому «папірці» в рамці (олівцем чи склом). Світле тло — щоб код читав будь-який сканер
 * (інвертований, світлий на чорному, читають не всі). QR — квадрат, штрихкод — широка плашка зі смугами.
 * [symbol] null — порожній папірець потрібної форми ([barcode]).
 */
@Composable
fun CodeImage(
    symbol: Symbol?,
    modifier: Modifier = Modifier,
    seed: Int = 5,
    radius: Dp = 14.dp,
    barcode: Boolean = symbol is Symbol.Bars,
    /** false — без власної рамки й папірця (код малюється всередині чужої картки). */
    framed: Boolean = true,
) {
    Box(
        modifier
            .aspectRatio(if (barcode) BAR_ASPECT else 1f)
            .then(
                if (framed) {
                    // Обвідка — саме по краю білого папірця, без проміжку.
                    Modifier.cardEdge(radius, seed = seed).clip(RoundedCornerShape(radius)).background(QrPaper)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        when (symbol) {
            is Symbol.Qr -> Canvas(Modifier.fillMaxSize()) {
                val matrix = symbol.matrix
                val total = matrix.size + 2 * PREVIEW_QUIET
                val cell = size.minDimension / total
                val off = (size.minDimension - cell * matrix.size) / 2f
                for (y in 0 until matrix.size) {
                    var x = 0
                    while (x < matrix.size) {
                        if (!matrix[x, y]) { x++; continue }
                        val start = x
                        while (x < matrix.size && matrix[x, y]) x++
                        drawRect(
                            QrDark,
                            topLeft = androidx.compose.ui.geometry.Offset(off + start * cell, off + y * cell),
                            size = androidx.compose.ui.geometry.Size((x - start) * cell + 0.5f, cell + 0.5f),
                        )
                    }
                }
            }
            is Symbol.Bars -> Canvas(Modifier.fillMaxSize()) {
                val bars = symbol.modules
                val cell = size.width / (bars.size + 2 * Symbol.BAR_QUIET)
                val top = size.height * 0.12f
                val h = size.height * 0.76f
                var x = 0
                while (x < bars.size) {
                    if (!bars[x]) { x++; continue }
                    val start = x
                    while (x < bars.size && bars[x]) x++
                    drawRect(
                        QrDark,
                        topLeft = androidx.compose.ui.geometry.Offset((Symbol.BAR_QUIET + start) * cell, top),
                        size = androidx.compose.ui.geometry.Size((x - start) * cell + 0.3f, h),
                    )
                }
            }
            null -> Unit
        }
    }
}

/** Ширина до висоти плашки штрихкоду на екрані. */
const val BAR_ASPECT = 2.2f

/** На екрані поле навколо коду менше за друковане (там — проміжки між кодами). */
private const val PREVIEW_QUIET = 2
val QrPaper = Color(0xFFEDEDED)
private val QrDark = Color(0xFF000000)

/** Час появи й зникнення вікон і розмиття — як у Black Glass. */
const val OPEN_MS = 180
const val CLOSE_MS = 280

/**
 * Рядок чи плитка в списку з'являється й зникає (пошук, видалення, новий код): спершу старий швидко тане, і лише тоді
 * проступає новий — на одному місці ніколи не видно двох написів одразу.
 */
private const val ITEM_OUT_MS = 90
internal val ITEM_OUT = tween<Float>(ITEM_OUT_MS)
internal val ITEM_IN = tween<Float>(OPEN_MS, delayMillis = ITEM_OUT_MS)

/** Вікна: з'являються й ховаються трохи повільніше за дрібні елементи — плавно, без ривка. */
private const val DIALOG_OPEN_MS = 320
private const val DIALOG_CLOSE_MS = 240
private const val DIALOG_OPEN_KEY_MS = 210
private const val DIALOG_CLOSE_KEY_MS = 150
private val BACKDROP_BLUR = 10.dp
private val BACKDROP_BLUR_GLASS = 18.dp

/**
 * Фон під відкритим вікном/меню — розмитий і притемнений (як головний екран Black Glass під пошуком). Розмиття
 * плавно з'являється й тане; на Android 11 і старших — лише притемнення.
 */
@Composable
fun backdropAmount(open: Boolean): State<Float> {
    // Вікно почало закриватися — фон проясняється разом з ним, а не після (інакше кілька кадрів видно порожнє розмиття).
    val on = open && DialogMotion.closing == 0
    return animateFloatAsState(if (on) 1f else 0f, tween(if (on) OPEN_MS else DIALOG_CLOSE_MS, easing = FastOutSlowInEasing), label = "backdrop")
}

/**
 * Повноекранні екрани (форма, наклейка, камера, «Мої наклейки», код на весь екран) міняються «через тло»
 * (THEMES.md 15.4): той, що був, відступає вглиб і зникає, і лише тоді новий виринає зблизька — два екрани ніколи
 * не просвічують один крізь одного. Закриття — навпаки: верхній відпливає, нижній повертається.
 */
const val SCREEN_SWAP_MS = 340
private const val SCREEN_IN_DELAY_MS = 110
private const val SCREEN_OUT_MS = 140

val ScreenEnter: androidx.compose.animation.EnterTransition =
    fadeIn(tween(SCREEN_SWAP_MS - SCREEN_IN_DELAY_MS, delayMillis = SCREEN_IN_DELAY_MS)) +
        androidx.compose.animation.scaleIn(tween(SCREEN_SWAP_MS, easing = FastOutSlowInEasing), initialScale = 0.94f)

val ScreenExit: androidx.compose.animation.ExitTransition =
    fadeOut(tween(SCREEN_OUT_MS)) +
        androidx.compose.animation.scaleOut(tween(SCREEN_OUT_MS + 80, easing = FastOutSlowInEasing), targetScale = 0.96f)

/** Наскільки екран закритий іншим повноекранним (0..1). */
@Composable
fun coverAmount(covered: Boolean): State<Float> =
    animateFloatAsState(if (covered) 1f else 0f, tween(if (covered) 260 else 320, easing = FastOutSlowInEasing), label = "cover")

/** Екран під іншим: відступає вглиб і повністю зникає вже на початку руху (не просвічує крізь новий). */
fun Modifier.recede(cover: State<Float>): Modifier = graphicsLayer {
    val v = cover.value
    if (v <= 0f) return@graphicsLayer
    alpha = 1f - (v / 0.4f).coerceIn(0f, 1f)
    val sc = 1f - 0.05f * v
    scaleX = sc
    scaleY = sc
}

/** Те саме для екрана в окремому вікні (код на весь екран): 0 → 1 — з'являється, 1 → 0 — зникає. */
fun Modifier.screenSwap(shown: () -> Float): Modifier = graphicsLayer {
    val k = shown()
    alpha = ((k - 0.3f) / 0.7f).coerceIn(0f, 1f)
    val sc = 0.94f + 0.06f * k
    scaleX = sc
    scaleY = sc
}

/** Вікно без системного затемнення й системної анімації — появу малюємо самі. Викликати якомога раніше. */
fun android.view.Window.calmWindow() {
    setDimAmount(0f)
    clearFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    setWindowAnimations(0)
}

/** Скільки вікон зараз закриваються (фон під ними вже має прояснюватися). */
object DialogMotion {
    var closing by mutableStateOf(0)
    /** Скільки вікон відкрито зараз (будь-де: на сторінках, у формі, наклейці…) — під ними все розмивається. */
    var open by mutableStateOf(0)
}

/**
 * Прозорість скляних вікон: розмиття фону під ними є з Android 12; на старших — вікно непрозоре, щоб текст під ним
 * ніколи не просвічував.
 */
val dialogFrost: Float get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Oled.palette.frost else 1f

/**
 * Зміна сторінки в межах одного місця (налаштування → довідка → розділ, вкладки наклейки): не «одне тане, інше
 * проступає» (два тексти накладаються), а перегортання — м'який край іде через сторінку, і кожна точка показує лише
 * одну з двох: за краєм — уже нова, перед ним — ще стара. Нова трохи під'їжджає, стара трохи відступає (глибина).
 * [forward] — вглиб (нова приходить справа) чи назад (зліва).
 */
@Composable
fun androidx.compose.animation.AnimatedVisibilityScope.pageTurn(forward: () -> Boolean): Modifier {
    val e by transition.animateFloat(
        transitionSpec = { tween(PAGE_TURN_MS, easing = FastOutSlowInEasing) },
        label = "pageTurn",
    ) { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
    val entering = transition.targetState == androidx.compose.animation.EnterExitState.Visible
    return Modifier
        .graphicsLayer {
            val fw = forward()
            // Нова сторінка — з того боку, звідки йде край; стара — відступає в протилежний.
            val fromRight = if (entering) fw else !fw
            val shift = (1f - e) * (if (entering) 28.dp else 14.dp).toPx()
            translationX = if (fromRight) shift else -shift
            compositingStrategy = CompositingStrategy.Offscreen
        }
        .drawWithContent {
            drawContent()
            if (e >= 1f) return@drawWithContent
            val fw = forward()
            val fromRight = if (entering) fw else !fw
            val band = PAGE_TURN_EDGE.toPx()
            val w = size.width + band
            // Край проходить увесь аркуш (з запасом на свою м'якість): видима частина — з боку, звідки сторінка йде.
            val edge = if (fromRight) size.width + band / 2 - w * e else -band / 2 + w * e
            val solid = Color.Black
            val none = Color.Transparent
            drawRect(
                Brush.horizontalGradient(
                    if (fromRight) listOf(none, solid) else listOf(solid, none),
                    startX = edge - band / 2,
                    endX = edge + band / 2,
                ),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }
}

private const val PAGE_TURN_MS = 380
private const val TITLE_OUT_MS = 120
private const val TITLE_IN_MS = 220
private val PAGE_TURN_EDGE = 72.dp

/** Значення читається лише під час малювання — вміст під вікном не перебудовується щокадру. */
fun Modifier.backdrop(amount: State<Float>): Modifier = graphicsLayer {
    val k = amount.value
    // Скло: розмиття сильніше, а притемнення менше — крізь напівпрозоре вікно видно м'яке світло екрана.
    val p = Oled.palette
    val radius = (if (p.frost < 1f) BACKDROP_BLUR_GLASS else BACKDROP_BLUR).toPx() * k
    renderEffect = if (radius > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BlurEffect(radius, radius, TileMode.Decal) else null
    alpha = 1f - p.backdropDim * k
}

/**
 * Вікно поверх програми без системного затемнення (фон розмиває [backdrop]), з'являється плавно: проявляється й
 * трохи підіймається.
 */
@Composable
fun SmoothDialog(onDismissRequest: () -> Unit, menu: Boolean = false, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    // Досьє — коротко й рішуче (тека висувається одним рухом); інші теми — м'якше.
    val key = Oled.palette.feel == com.blacklaunch.qrcodes.ui.theme.Feel.KEY
    val openMs = if (key) DIALOG_OPEN_KEY_MS else DIALOG_OPEN_MS
    val closeMs = if (key) DIALOG_CLOSE_KEY_MS else DIALOG_CLOSE_MS
    // 0 → 1: вікно з'являється (проявляється, трохи підіймається й «доростає»), разом плавно наростає розмиття фону.
    val shown = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    // Вікно прибрали посеред закриття — лічильник не має «зависнути» (інакше фон більше не розмиється).
    var counted by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        DialogMotion.open++
        onDispose {
            DialogMotion.open = (DialogMotion.open - 1).coerceAtLeast(0)
            if (counted) DialogMotion.closing = (DialogMotion.closing - 1).coerceAtLeast(0)
        }
    }
    val dismiss: () -> Unit = {
        // Закриття жестом «назад» чи дотиком повз вікно — спершу плавно ховаємо, потім прибираємо.
        if (!closing) {
            closing = true
            DialogMotion.closing++
            counted = true
            scope.launch {
                shown.animateTo(0f, tween(closeMs, easing = FastOutSlowInEasing))
                DialogMotion.closing = (DialogMotion.closing - 1).coerceAtLeast(0)
                counted = false
                onDismissRequest()
                closing = false
            }
        }
    }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(openMs, easing = if (key) androidx.compose.animation.core.LinearOutSlowInEasing else FastOutSlowInEasing)) }
    // Вікно на весь екран (без системних полів): клавіатура піднімає вміст плавно, разом з анімацією системи.
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        // Ще до першого кадру: інакше вікно на мить показується з системним затемненням (сірий спалах).
        remember(window) { window?.calmWindow(); 0 }
        SideEffect {
            window?.setDimAmount(0f)
            window?.setWindowAnimations(0)
            @Suppress("DEPRECATION")
            window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        }
        // Рядок стану і у вікні — як у всій програмі (сховано — лише свайпом згори).
        androidx.compose.runtime.LaunchedEffect(window, StatusBar.hidden) { StatusBar.apply(window) }
        // Вікно відкривається плавно — висока частота на час анімації; далі — на час дотиків (Modifier.boostFrameRate).
        androidx.compose.runtime.LaunchedEffect(window) { FrameRate.boost(window) }
        // Фон за вікном — розмитий самою системою (Android 12+), як у Black Glass; сила розмиття йде разом з анімацією,
        // тож воно не «вмикається» різко.
        if (window != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            LaunchedEffect(window) {
                var last = -1
                snapshotFlow { (DIALOG_BLUR_PX * shown.value).toInt() }.collect { r ->
                    if (r != last && window.decorView.isAttachedToWindow) {
                        last = r
                        // Вікно могло вже зникнути (закрили кнопкою) — тоді просто пропускаємо.
                        runCatching { window.attributes = window.attributes.also { it.blurBehindRadius = r } }
                    }
                }
            }
        }
        // Тло на весь екран: дотик повз вікно — закрити; саме вікно дотики «забирає» собі.
        Box(
            Modifier
                .fillMaxSize()
                .boostFrameRate(window)
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) { dismiss() }
                .systemBarsPadding()
                .imePadding(),
            // Два види вікон (THEMES.md 15.3): меню дій — унизу, під пальцем; питання й пояснення — трохи нижче центру.
            contentAlignment = if (menu) Alignment.BottomCenter else androidx.compose.ui.BiasAlignment(0f, 0.18f),
        ) {
        Box(
            Modifier
                .clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}
                .graphicsLayer {
                val k = shown.value
                alpha = k
                // Кожна тема з'являється по-своєму (THEMES.md 15.4):
                when (Oled.palette.feel) {
                    // обсидіан — виринає з глибини скла (росте з меншого);
                    com.blacklaunch.qrcodes.ui.theme.Feel.OBSIDIAN -> {
                        val sc = 0.9f + 0.1f * k
                        scaleX = sc
                        scaleY = sc
                        translationY = (1f - k) * (if (menu) 72.dp else 12.dp).toPx()
                    }
                    // іній — проступає з туману: спершу розмите, далі різкішає;
                    com.blacklaunch.qrcodes.ui.theme.Feel.FROST -> {
                        val sc = 0.97f + 0.03f * k
                        scaleX = sc
                        scaleY = sc
                        translationY = (1f - k) * (if (menu) 48.dp else 16.dp).toPx()
                        val fog = (1f - k) * 14.dp.toPx()
                        renderEffect = if (fog > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BlurEffect(fog, fog, TileMode.Decal) else null
                    }
                    // досьє — без «дихання»: меню висувається, як тека з шухляди, аркуш — рівно підсувається.
                    com.blacklaunch.qrcodes.ui.theme.Feel.KEY -> {
                        translationY = (1f - k) * (if (menu) 96.dp else 18.dp).toPx()
                    }
                }
            },
        ) {
            content()
        }
        }
    }
}

private const val DIALOG_BLUR_PX = 48

/** Найменша висота вмісту звичайного вікна — спільний «середній» розмір для коротких питань. */
private val DIALOG_BODY_MIN = 200.dp

/** Вікно в стилі «Аркуша»: чорна плашка в рамці олівцем, кнопки праворуч. */
@Composable
fun SheetDialog(
    onDismissRequest: () -> Unit,
    title: String?,
    buttons: (@Composable () -> Unit)? = null,
    /** Вікно сталої висоти (Налаштування з довідкою): не міняє розміру, коли міняється вміст. */
    tall: Boolean = false,
    /** Меню дій (з «⋯», за довгим натисканням) — виїжджає знизу, до пальця. */
    menu: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Вікно без своїх кнопок — однаково отримує «Назад» унизу праворуч (ніколи не треба шукати, як вийти).
    val actions: @Composable () -> Unit = buttons ?: { SheetButton(stringResource(R.string.help_back), onDismissRequest) }
    SmoothDialog(onDismissRequest, menu = menu) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = if (menu) 12.dp else 24.dp)
                .fillMaxWidth()
                .then(if (tall) Modifier.fillMaxHeight(0.82f) else Modifier)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(24.dp))
                .pageBackground(card = true)
                .pencilFrame(24.dp, seed = 7, frost = dialogFrost)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Заголовок міняється разом зі сторінкою: старий коротко тане й ледь здіймається, новий проступає знизу
            // (не накладаються — новий починає, коли старого вже майже немає).
            if (title != null) androidx.compose.animation.AnimatedContent(
                targetState = title,
                transitionSpec = {
                    (fadeIn(tween(TITLE_IN_MS, delayMillis = TITLE_OUT_MS - 30)) + slideInVertically(tween(TITLE_IN_MS + TITLE_OUT_MS, easing = FastOutSlowInEasing)) { it / 3 }) togetherWith
                        (fadeOut(tween(TITLE_OUT_MS)) + slideOutVertically(tween(TITLE_OUT_MS)) { -it / 4 })
                },
                label = "dialogTitle",
            ) { t -> Text(t, color = Oled.TextPrimary, fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
            // Довгий вміст гортається всередині; біля заголовка й кнопок плавно тане, без різкої межі.
            // Плавні краї — у самій прокрутці вмісту (bouncyScroll): лише коли є що гортати.
            // Три види вікон (THEMES.md 15.3): меню — за вмістом, знизу; великі (налаштування, довідка) — сталої висоти;
            // решта — не нижчі за спільний мінімум, тож короткі питання всі однакові й не «стрибають» від вікна до вікна.
            Box(Modifier.weight(1f, fill = tall).then(if (!tall && !menu) Modifier.heightIn(min = DIALOG_BODY_MIN) else Modifier)) {
                CompositionLocalProvider(LocalContentColor provides Oled.TextSecondary) {
                    // Меню завжди вміщується: якщо пунктів більше, ніж влазить (великий шрифт, малий екран), — гортається
                    // з м'якими краями, а не обрізається. Вміст меню сам не гортається — це правило для всіх меню.
                    if (menu) Column(Modifier.bouncyScroll()) { content() } else content()
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                actions()
            }
        }
    }
}

/** Значення кнопки: звичайна, «підтвердити» (синя рамка) чи «видалити» (червона). */
enum class Tone { Neutral, Confirm, Danger }

fun Tone.color(): Color = when (this) {
    Tone.Neutral -> Oled.TextPrimary
    Tone.Confirm -> Oled.Confirm
    Tone.Danger -> Oled.Danger
}

/** Кнопка-«табличка» з рамкою олівцем (як кнопки вікон Black Glass в «Аркуші»). */
@Composable
fun SheetButton(text: String, onClick: () -> Unit, tone: Tone = Tone.Neutral, enabled: Boolean = true, compact: Boolean = false, modifier: Modifier = Modifier) {
    val haptics = LocalHaptics.current
    val color = if (enabled) tone.color() else Oled.TextSecondary.copy(alpha = 0.45f)
    Row(
        // Розмір сталий (RULES.md, К1): [modifier] може задати свою ширину (частку ряду, увесь рядок), напис — ні.
        modifier
            .width(if (compact) ButtonSize.compactWidth else ButtonSize.width)
            .height(ButtonSize.height)
            .clip(RoundedCornerShape(14.dp))
            .bodyClickable(enabled = enabled) { haptics.tap(); onClick() }
            .pencilFrame(14.dp, text.length, alpha = if (enabled) 0.75f else 0.3f, ink = if (tone == Tone.Neutral) SheetInk else color)
            // Компактна — для рядка з кількох рівних кнопок: менші поля, щоб напис не обрізався.
            .padding(horizontal = if (compact) 4.dp else 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        // «Скло»: головна дія (синя) — ще й з галочкою, як у Black Glass.
        if (tone == Tone.Confirm && !compact) {
            GlyphIcon(Glyph.Save, null, tint = color, size = 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        ButtonLabel(text, color, fontSize = if (compact) 14.sp else 15.sp)
    }
}

/**
 * Пункт меню. «Скло»: значок, назва й «›». «Аркуш»: просто написаний рядок зі стрілкою «→», без значка
 * (THEMES.md, розділ 4). Червоний — лише те, що безповоротно видаляє.
 */
@Composable
fun MenuRow(glyph: Glyph, text: String, onClick: () -> Unit, tone: Tone = Tone.Neutral) {
    val haptics = LocalHaptics.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .rowClickable { haptics.tap(); onClick() }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlyphIcon(glyph, null, tint = if (tone == Tone.Neutral) Oled.TextSecondary else tone.color(), size = 22.dp)
        Spacer(Modifier.width(16.dp))
        Text(text, color = if (tone == Tone.Neutral) Oled.TextPrimary else tone.color(), fontSize = 17.sp, modifier = Modifier.weight(1f))
        Text("›", color = Oled.TextSecondary, fontSize = 22.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

/**
 * Поле вводу у вікні (назва, свій розмір). «Аркуш» — у рамці олівцем. «Скло» — заокруглене 16 dp, тонкий кант
 * (під час введення яскравіший), ледь світле тло, курсор — основним кольором тексту (THEMES.md, розділ 3).
 */
@Composable
fun SheetTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    focusRequester: FocusRequester? = null,
    /** Назва поля над ним: видно й тоді, коли поле вже заповнене ([placeholder] — лише приклад). */
    label: String? = null,
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.fillMaxWidth()) {
    if (label != null) Text(label, color = Oled.TextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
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
        if (value.isEmpty()) Text(placeholder, color = Oled.TextSecondary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Свій м'який курсор знає, де стоїть каретка, — тож тримаємо значення разом із виділенням.
        var field by remember { mutableStateOf(TextFieldValue(value, androidx.compose.ui.text.TextRange(value.length))) }
        if (field.text != value) field = field.copy(text = value, selection = androidx.compose.ui.text.TextRange(value.length))
        val caret = rememberSoftCaret()
        BasicTextField(
            value = field,
            onValueChange = {
                field = it
                if (it.text != value) onValueChange(it.text)
            },
            singleLine = true,
            textStyle = fieldStyle().copy(color = Oled.TextPrimary),
            cursorBrush = caret.brush(),
            keyboardOptions = keyboardOptions,
            interactionSource = interaction,
            onTextLayout = { caret.layout = it },
            modifier = Modifier
                .fillMaxWidth()
                .softCaret(caret, field.selection, focused, field.text)
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
        )
    }
    }
}

/**
 * Сповіщення — завжди однакове: на всю ширину (з полями), сталої висоти, вгорі під рядком стану, на чорному клаптику
 * в рамці олівцем. Дія («Повернути») — праворуч. Так само виглядають і підказки камери.
 */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, stamp: Boolean = false) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = NOTICE_HEIGHT)
            // М'яка темна «тінь» довкола: те, що під сповіщенням (кнопки, заголовок), плавно притемнюється до його краю,
            // тож плашка лежить зверху, а не «наліплена» на чужі елементи.
            .drawBehind {
                // Розмиту тінь апаратне малювання вміє з Android 9; на старіших — без неї.
                // Ореол — кольору тла теми: на темній — темний, на світлій — світлий (чорна «пляма» на світлому — бруд).
                val haloColor = Oled.palette.page.toArgb()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) drawIntoCanvas { canvas ->
                    val halo = NOTICE_HALO.toPx()
                    val paint = android.graphics.Paint().apply {
                        isAntiAlias = true
                        color = haloColor
                        alpha = 235
                        maskFilter = android.graphics.BlurMaskFilter(halo, android.graphics.BlurMaskFilter.Blur.NORMAL)
                    }
                    val grow = halo * 0.6f
                    val r = NOTICE_RADIUS.toPx() + grow
                    canvas.nativeCanvas.drawRoundRect(-grow, -grow, size.width + grow, size.height + grow, r, r, paint)
                }
            }
            // Заокруглений прямокутник, як кнопки (не капсула): капсули в програмі — лише поле вводу тексту.
            .background(Oled.Black, RoundedCornerShape(NOTICE_RADIUS))
            .pencilFrame(NOTICE_RADIUS, seed = 17)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (stamp && Oled.palette.feel == com.blacklaunch.qrcodes.ui.theme.Feel.KEY) {
            // Досьє: замість напису — чорнильний штамп, що з розмаху опускається на плашку й лишається трохи навскоси.
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { InkStamp(stringResource(R.string.stamp_saved)) }
        } else Text(
            text,
            color = Oled.TextPrimary,
            fontSize = 17.sp,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (action != null) {
            Spacer(Modifier.width(12.dp))
            SheetButton(action, onAction, compact = true)
        }
    }
}

/**
 * Штамп «ЗБЕРЕЖЕНО» (THEMES.md 15.8): піднятий над плашкою, він опускається, ледь «присідає» від удару й лишається.
 * Рівно (жодного тексту навскоси), у подвійній рамці, архівним фіолетово-синім чорнилом — як печатка «Погоджено»:
 * червоне в нас означає небезпеку, а збереження — добра новина. Удар відчувається вібрацією саме тоді, коли штамп лягає.
 */
@Composable
private fun InkStamp(text: String) {
    val haptics = LocalHaptics.current
    val k = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        // Плашка з'являється — і за мить штамп опускається: повільно в повітрі, швидко в кінці, з легким відскоком.
        kotlinx.coroutines.delay(STAMP_WAIT_MS)
        var hit = false
        k.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 520f)) {
            if (!hit && value > 0.92f) {
                hit = true
                haptics.stamp()
            }
        }
    }
    val ink = if (Oled.palette.light) Color(0xFF34479A) else Color(0xFF9AAEF0)
    Box(
        Modifier
            .graphicsLayer {
                val t = k.value
                val s = 1.45f - 0.45f * t
                scaleX = s
                scaleY = s
                alpha = (t * 1.6f).coerceIn(0f, 1f) * 0.92f
            }
            // Подвійна рамка печатки: товста зовні, тонка всередині.
            .border(2.dp, ink, RoundedCornerShape(6.dp))
            .padding(2.5.dp)
            .border(1.dp, ink.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
            .padding(horizontal = 12.dp, vertical = 0.dp),
    ) {
        Text(
            text.uppercase(),
            color = ink,
            fontSize = 19.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            letterSpacing = 3.sp,
            maxLines = 1,
        )
    }
}

private const val STAMP_WAIT_MS = 90L

private val NOTICE_HEIGHT = 56.dp
private val NOTICE_HALO = 30.dp

/** Заокруглення плашок-повідомлень і плашки «Прибрати» — у тій самій родині, що й кнопки (14–16 dp). */
val NOTICE_RADIUS = 16.dp

/** Місце сповіщень — одне на всю програму: угорі, під рядком стану. */
fun Modifier.noticePlace(): Modifier = screenTop().padding(start = 20.dp, end = 20.dp, top = 12.dp)

/**
 * Верх екрана: відступ завжди такий, ніби рядок стану видно (і коли його сховано), плюс трохи повітря — нічого не
 * впирається в кут (THEMES.md 15.3).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun Modifier.screenTop(): Modifier = composed {
    Modifier
        .windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility.only(WindowInsetsSides.Top))
        .padding(top = SCREEN_AIR)
}

/** Низ екрана: над системною смужкою й ще трохи вище — кнопки зручно натискати, не впираються в край. */
fun Modifier.screenBottom(): Modifier = navigationBarsPadding().padding(bottom = SCREEN_AIR)

/** Повітря між краєм екрана (рядком стану, системною смужкою) і першим рядом кнопок. */
val SCREEN_AIR = 10.dp

/** Сповіщення, що з'являється й тане («Збережено», «Видалено» + «Повернути», «Немає місця»…). */
@Composable
fun Banner(text: String?, action: String? = null, onAction: () -> Unit = {}, stamp: Boolean = false, key: Any? = null) {
    var shown by remember { mutableStateOf("") }
    var shownAction by remember { mutableStateOf<String?>(null) }
    var shownStamp by remember { mutableStateOf(false) }
    var shownKey by remember { mutableStateOf<Any?>(null) }
    if (text != null) {
        shown = text
        shownAction = action
        shownStamp = stamp
        shownKey = key
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        AnimatedVisibility(
            visible = text != null,
            // Проявлення — не стандартним fadeIn: той малює плашку в окремий шар розміром із неї, і м'який ореол довкола
            // на час анімації обрізався прямокутником («обрізки» по кутах). Тут прозорість діє на кожен штрих окремо.
            enter = slideInVertically(tween(OPEN_MS)) { -it / 3 },
            exit = slideOutVertically(tween(CLOSE_MS)) { -it / 3 },
            modifier = Modifier.noticePlace(),
        ) {
            val a by transition.animateFloat(
                transitionSpec = { tween(if (targetState == androidx.compose.animation.EnterExitState.Visible) OPEN_MS else CLOSE_MS) },
                label = "notice",
            ) { if (it == androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
            androidx.compose.runtime.key(shownKey) {
                Notice(
                    shown, action = shownAction, onAction = onAction, stamp = shownStamp,
                    modifier = Modifier.graphicsLayer {
                        alpha = a
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    },
                )
            }
        }
    }
}

/** Наскільки плавно тане край прокрутки (THEMES.md, розділ 5). */
val EdgeFade = 18.dp

/**
 * Список, що гортається, не обрізається різко: вгорі й унизу вміст плавно тане в чорне — але ЛИШЕ з того боку, куди
 * ще можна гортати, і не більше, ніж уже прогорнуто. У спокої (на самому верху чи коли все вміщається) нічого не тане,
 * тож верхній край першого поля чи рамки лишається чітким.
 */
fun Modifier.fadingEdges(top: Dp = EdgeFade, bottom: Dp = EdgeFade): Modifier =
    fadeMask({ top.toPx() }, { bottom.toPx() })

/**
 * Для [androidx.compose.foundation.ScrollState] (звичайна прокрутка). [active] — 0…1, наскільки краї тануть через
 * сам жест: так край не обрізається різко, коли вміст гойдається, хоч у спокої він чіткий.
 */
fun Modifier.fadingEdges(state: androidx.compose.foundation.ScrollState, active: () -> Float = { 0f }, edge: Dp = EdgeFade): Modifier = fadeMask(
    top = { maxOf(minOf(state.value.toFloat(), edge.toPx()), edge.toPx() * active()) },
    bottom = {
        val max = state.maxValue
        val left = if (max == Int.MAX_VALUE) 0f else minOf((max - state.value).toFloat(), edge.toPx())
        maxOf(left, edge.toPx() * active())
    },
)

/** Для списку. */
@Composable
fun Modifier.fadingEdges(state: androidx.compose.foundation.lazy.LazyListState, edge: Dp = EdgeFade): Modifier {
    val active = edgeActivity(state.isScrollInProgress)
    return fadeMask(
        top = { maxOf(if (state.firstVisibleItemIndex > 0) edge.toPx() else minOf(state.firstVisibleItemScrollOffset.toFloat(), edge.toPx()), edge.toPx() * active()) },
        bottom = {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            val left = when {
                last == null -> 0f
                last.index < info.totalItemsCount - 1 -> edge.toPx()
                else -> minOf((last.offset + last.size - info.viewportEndOffset + info.afterContentPadding).toFloat().coerceAtLeast(0f), edge.toPx())
            }
            maxOf(left, edge.toPx() * active())
        },
    )
}

/** Для сітки. */
@Composable
fun Modifier.fadingEdges(state: androidx.compose.foundation.lazy.grid.LazyGridState, edge: Dp = EdgeFade): Modifier {
    val active = edgeActivity(state.isScrollInProgress)
    return fadeMask(
        top = { maxOf(if (state.firstVisibleItemIndex > 0) edge.toPx() else minOf(state.firstVisibleItemScrollOffset.toFloat(), edge.toPx()), edge.toPx() * active()) },
        bottom = {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()
            val left = when {
                last == null -> 0f
                last.index < info.totalItemsCount - 1 -> edge.toPx()
                else -> minOf((last.offset.y + last.size.height - info.viewportEndOffset + info.afterContentPadding).toFloat().coerceAtLeast(0f), edge.toPx())
            }
            maxOf(left, edge.toPx() * active())
        },
    )
}

/** Маска країв: [top] і [bottom] — у px, рахуються під час малювання (не перебудовують екран при прокрутці). */
private fun Modifier.fadeMask(top: androidx.compose.ui.unit.Density.() -> Float, bottom: androidx.compose.ui.unit.Density.() -> Float): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val t = top().coerceIn(0f, size.height / 3)
        val b = bottom().coerceIn(0f, size.height / 3)
        if (t > 0.5f) {
            drawRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black, startY = 0f, endY = t),
                size = androidx.compose.ui.geometry.Size(size.width, t),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }
        if (b > 0.5f) {
            drawRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = size.height - b, endY = size.height),
                topLeft = androidx.compose.ui.geometry.Offset(0f, size.height - b),
                size = androidx.compose.ui.geometry.Size(size.width, b),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }
    }

/**
 * Сталі розміри кнопок (RULES.md, К1): та сама кнопка — того самого розміру в кожній мові, темі, зі шрифтом будь-якої
 * величини й у кожному стані. Під розмір підлаштовується напис ([ButtonLabel]), а не навпаки.
 */
object ButtonSize {
    val height = 42.dp
    /** Звичайна кнопка вікна («Скасувати», «Зберегти», «Назад»): дві поруч уміщаються й на вузькому екрані (360 dp). */
    val width = 132.dp
    /** Компактна кнопка поруч із текстом («Вибрати все», «Повернути»). */
    val compactWidth = 112.dp
    /** Рівні кнопки в ряд на планшеті не розтягуються ширше. */
    val shareMax = 200.dp
    /** Напис за потреби меншає, але не дрібніше за це (RULES.md, Т3) — у dp, бо від системного шрифту не росте. */
    val minText = 11.dp
}

/**
 * Напис на кнопці: спершу один рядок звичайного розміру, далі — менший шрифт, далі — два рядки з переносом лише між
 * словами. Кнопка від цього не міняється.
 */
@Composable
fun ButtonLabel(text: String, color: Color, modifier: Modifier = Modifier, fontSize: androidx.compose.ui.unit.TextUnit = 15.sp, align: TextAlign = TextAlign.Center) {
    androidx.compose.foundation.text.BasicText(
        text,
        modifier = modifier,
        style = androidx.compose.material3.LocalTextStyle.current.copy(color = color, fontSize = fontSize, lineHeight = 1.15.em, letterSpacing = 0.03.em, textAlign = align),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        autoSize = remember(fontSize) { LabelFit(fontSize) },
    )
}

private data class LabelFit(val max: androidx.compose.ui.unit.TextUnit) : androidx.compose.foundation.text.TextAutoSize {
    override fun androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope.getFontSize(constraints: androidx.compose.ui.unit.Constraints, text: androidx.compose.ui.text.AnnotatedString): androidx.compose.ui.unit.TextUnit {
        val low = ButtonSize.minText.toPx()
        val step = 0.5.dp.toPx()
        for (lines in 1..2) {
            var px = maxOf(max.toPx(), low)
            while (px >= low) {
                val r = performLayout(constraints, text, px.toSp())
                // Кінець рядка — лише на межі слова: «Штрих-код» посеред слова не рветься.
                val whole = (0 until r.lineCount - 1).all { line -> r.getLineEnd(line).let { it >= text.length || text[it - 1].isWhitespace() || text[it].isWhitespace() } }
                if (r.lineCount <= lines && !r.hasVisualOverflow && whole) return px.toSp()
                px -= step
            }
        }
        return low.toSp()
    }
}

/**
 * Місце, що не міняє висоти: [ghosts] — усі можливі варіанти вмісту. Вони лише міряються (не малюються й не ловлять
 * дотиків), тож місце одразу таке, як для найвищого, і зміна [content] нічого довкола не зсуває (RULES.md, С1).
 */
@Composable
fun SteadyPlace(ghosts: @Composable () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(contents = listOf(content, ghosts), modifier = modifier) { (shown, all), constraints ->
        val loose = constraints.copy(minHeight = 0)
        val placeables = shown.map { it.measure(loose) }
        val ghostSizes = all.map { it.measure(loose) }
        val h = maxOf(placeables.maxOfOrNull { it.height } ?: 0, ghostSizes.maxOfOrNull { it.height } ?: 0)
        val w = maxOf(placeables.maxOfOrNull { it.width } ?: 0, ghostSizes.maxOfOrNull { it.width } ?: 0)
        layout(w.coerceIn(constraints.minWidth, constraints.maxWidth), h.coerceIn(constraints.minHeight, constraints.maxHeight)) { placeables.forEach { it.placeRelative(0, 0) } }
    }
}

/**
 * Вибір-«табличка» (QR / Штрихкод, товщина пера тощо). Вибраний показує матеріал теми (LocalSelected): сяйво /
 * розморожена / втиснута клавіша. Галочки немає навмисно (RULES.md, К2): вона тричі поверталась і щоразу міняла розмір.
 */
@Composable
fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    // Вибір перетікає плавно. Сам вигляд вибраного малює натискання теми — те саме правило, що й для дотику.
    val selState = animateFloatAsState(if (selected) 1f else 0f, tween(260, easing = FastOutSlowInEasing), label = "chipSel")
    val sel by selState
    val level = remember(selState) { { selState.value } }
    androidx.compose.runtime.CompositionLocalProvider(com.blacklaunch.qrcodes.ui.theme.LocalSelected provides level) {
    Row(
        modifier
            .height(ButtonSize.height)
            .clip(RoundedCornerShape(14.dp))
            // Дотик — перед малюнком плашки: у досьє втискається вся кнопка, з обідком.
            .bodyClickable { haptics.tap(); onClick() }
            // Читач екрана каже «вибрано» — на екрані це видно з матеріалу.
            .semantics { this.selected = selected }
            .pencilFrame(14.dp, seed = text.length + 3, alpha = 0.6f + 0.4f * sel)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        ButtonLabel(text, Oled.TextPrimary)
    }
    }
}

/**
 * Короткий підпис під значком/зразком: до двох рядків, переноси лише між словами. Якщо найдовше слово не вміщається
 * в ширину (наприклад, «Завантажити»), шрифт трохи зменшується — слово не рветься посередині.
 */
@Composable
fun FitLabel(
    text: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    modifier: Modifier = Modifier,
    lineHeight: androidx.compose.ui.unit.TextUnit = androidx.compose.ui.unit.TextUnit.Unspecified,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val base = androidx.compose.material3.LocalTextStyle.current.copy(
        lineBreak = androidx.compose.ui.text.style.LineBreak.Heading,
        hyphens = androidx.compose.ui.text.style.Hyphens.None,
        // Проміжок між літерами в sp не меншав разом зі шрифтом, і слово все одно рвалось.
        letterSpacing = 0.em,
    )
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val maxPx = constraints.maxWidth.toFloat()
        val longest = remember(text) { text.split(' ', '\n').maxByOrNull { it.length }.orEmpty() }
        // Межа — у dp: зі збільшеним системним шрифтом напис усе одно має вміститись цілим словом.
        val low = with(androidx.compose.ui.platform.LocalDensity.current) { ButtonSize.minText.toSp().value }
        val size = remember(text, maxPx, fontSize, base, low) {
            var s = fontSize.value
            if (constraints.hasBoundedWidth) {
                while (s > low) {
                    val w = measurer.measure(longest, base.copy(fontSize = s.sp), maxLines = 1, softWrap = false).size.width
                    if (w <= maxPx) break
                    s = maxOf(s - 0.5f, low)
                }
            }
            s.sp
        }
        val lh = if (lineHeight == androidx.compose.ui.unit.TextUnit.Unspecified) androidx.compose.ui.unit.TextUnit.Unspecified else (lineHeight.value * size.value / fontSize.value).sp
        Text(
            text,
            color = color,
            fontSize = size,
            lineHeight = lh,
            maxLines = 2,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            style = base,
        )
    }
}

/**
 * Ряд рівних кнопок: ряд ділиться порівну, хоч би що на них було написано. Тож ні вибір, ні мова, ні шрифт, ні інший
 * напис поруч («QR» / «Авто») їхніх розмірів не міняють.
 */
@Composable
fun EqualWidthRow(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier.fillMaxWidth()) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val n = measurables.size.coerceAtLeast(1)
        val w = minOf((constraints.maxWidth - gapPx * (n - 1)) / n, ButtonSize.shareMax.roundToPx()).coerceAtLeast(0)
        val placeables = measurables.map { it.measure(androidx.compose.ui.unit.Constraints.fixedWidth(w)) }
        val h = placeables.maxOfOrNull { it.height } ?: 0
        val total = w * n + gapPx * (n - 1)
        layout(constraints.maxWidth, h) {
            var x = (constraints.maxWidth - total) / 2
            placeables.forEach { p ->
                p.placeRelative(x, (h - p.height) / 2)
                x += w + gapPx
            }
        }
    }
}

/*
 * Підказки — за одним правилом:
 *  - [WindowHint] — пояснення до всього вікна чи розділу: сірим, після всіх варіантів (унизу вмісту);
 *  - [FieldHint] — пояснення до одного поля: дрібніше, одразу під ним;
 *  - що вписати в порожнє поле — сірим усередині поля (placeholder);
 *  - на панелі інструментів (малювання) — один рядок угорі панелі.
 */

/** Підказка до всього вікна чи розділу — сірим, унизу вмісту. */
@Composable
fun WindowHint(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Oled.TextSecondary, fontSize = 14.sp, lineHeight = 19.sp, modifier = modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 8.dp))
}

/** Підказка до одного поля — дрібніше, одразу під ним. */
@Composable
fun FieldHint(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Oled.TextSecondary, fontSize = 13.sp, lineHeight = 17.sp, modifier = modifier.padding(horizontal = 4.dp))
}

/**
 * «Назад» — однаково на всіх екранах (як у Налаштуваннях): «таблетка» внизу праворуч над смужкою, що вгорі плавно
 * тане (вміст м'яко ховається під неї). Якщо внизу є своя панель (капсула, кнопки камери) — смужка стоїть над нею.
 * «⋯» — ліворуч від «Назад» у тому ж ряду ([onMore]); налаштування (рідкісне) — угорі праворуч.
 */
@Composable
fun BackBar(onBack: () -> Unit, modifier: Modifier = Modifier, text: String = stringResource(R.string.help_back), onMore: (() -> Unit)? = null, edge: Dp = 20.dp) {
    val paper = Oled.palette.paper
    val page = Oled.palette.page
    Box(
        modifier
            .fillMaxWidth()
            .drawBehind {
                if (paper) {
                    // На папері — тонка риска олівцем угорі смужки замість заливки (папір не перекриваємо).
                    pencilStroke(2.dp.toPx(), 12.dp.toPx(), size.width - 12.dp.toPx(), seed = 23, alpha = 0.35f)
                } else {
                    drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(0f to page.copy(alpha = 0f), 0.45f to page, 1f to page))
                }
            }
            .padding(start = edge, end = edge, top = 14.dp, bottom = 10.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        // «⋯» — у тому самому ряду, але на протилежному краю: обидві під пальцем, і не сплутаєш (не впритул одна до одної).
        if (onMore != null) Box(Modifier.align(Alignment.CenterStart)) { RoundButton(Glyph.More, stringResource(R.string.more), onMore, size = 48.dp) }
        SheetButton(text, onBack)
    }
}
