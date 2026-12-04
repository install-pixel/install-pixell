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
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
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
import com.blacklaunch.qrcodes.ui.theme.pageBackground

private val FieldShape = RoundedCornerShape(28.dp)

/** Звідки береться текст для коду. */
enum class InputMode { Manual, ScanQr, PhotoText }

fun InputMode.glyph(): Glyph = when (this) {
    InputMode.Manual -> Glyph.Keyboard
    InputMode.ScanQr -> Glyph.ScanQr
    InputMode.PhotoText -> Glyph.Photo
}

/** Стиль тексту в полі «Аркуша»: рядок обрізаний до літер, щоб курсор був звичайної висоти (як у Black Glass). */
private val HandFieldStyle = TextStyle(
    fontSize = 18.sp,
    fontFamily = HandFont,
    // Висота рядка = висота курсора: трохи менша, щоб курсор не стирчав над рукописними літерами.
    lineHeight = 20.sp,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)

/** Стиль тексту в полях: «Аркуш» — від руки, «Скло» — звичайний шрифт. */
@Composable
internal fun fieldStyle(): TextStyle = if (LocalSheet.current) HandFieldStyle else TextStyle(fontFamily = UiFont, fontSize = 18.sp, lineHeight = 22.sp, lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both))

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
                .focusRequester(focusRequester)
                .defaultMinSize(minHeight = TextFieldDefaults.MinHeight),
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
                Text(
                    stringResource(if (searching) R.string.search_hint else R.string.input_hint),
                    color = Oled.TextSecondary,
                    // Невеликий проміжок від курсора; якщо раптом задовго — «…», а не обрізане слово.
                    modifier = Modifier.padding(start = 4.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                        Text(
                            stringResource(R.string.clear),
                            color = Oled.TextSecondary,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { haptics.tap(); onClear() }.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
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
            .clickable(enabled = enabled) { haptics.tap(); onClick() }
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
fun backdropAmount(open: Boolean): State<Float> =
    animateFloatAsState(if (open) 1f else 0f, tween(if (open) OPEN_MS else CLOSE_MS), label = "backdrop")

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
    val dismiss: () -> Unit = {
        // Закриття жестом «назад» чи дотиком повз вікно — спершу плавно ховаємо, потім прибираємо.
        if (!closing) {
            closing = true
            scope.launch {
                shown.animateTo(0f, tween(closeMs, easing = FastOutSlowInEasing))
                onDismissRequest()
                closing = false
            }
        }
    }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(openMs, easing = if (key) androidx.compose.animation.core.LinearOutSlowInEasing else FastOutSlowInEasing)) }
    // Вікно на весь екран (без системних полів): клавіатура піднімає вміст плавно, разом з анімацією системи.
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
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
                .pencilFrame(24.dp, seed = 7, frost = Oled.palette.frost)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (title != null) Text(title, color = Oled.TextPrimary, fontSize = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Довгий вміст гортається всередині; біля заголовка й кнопок плавно тане, без різкої межі.
            // Плавні краї — у самій прокрутці вмісту (bouncyScroll): лише коли є що гортати.
            // Три види вікон (THEMES.md 15.3): меню — за вмістом, знизу; великі (налаштування, довідка) — сталої висоти;
            // решта — не нижчі за спільний мінімум, тож короткі питання всі однакові й не «стрибають» від вікна до вікна.
            Box(Modifier.weight(1f, fill = tall).then(if (!tall && !menu) Modifier.heightIn(min = DIALOG_BODY_MIN) else Modifier)) {
                CompositionLocalProvider(LocalContentColor provides Oled.TextSecondary) { content() }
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
    val glass = AppStyle.glass
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { haptics.tap(); onClick() }
            .pencilFrame(14.dp, text.length, alpha = if (enabled) 0.75f else 0.3f, ink = if (tone == Tone.Neutral) SheetInk else color)
            // Компактна — для рядка з кількох рівних кнопок: менші поля, щоб напис не обрізався.
            .padding(horizontal = if (compact) 4.dp else 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        // «Скло»: головна дія (синя) — ще й з галочкою, як у Black Glass.
        if (tone == Tone.Confirm && glass && !compact) {
            GlyphIcon(Glyph.Save, null, tint = color, size = 16.dp)
            Spacer(Modifier.width(6.dp))
        }
        // Завжди один рядок: кнопка не росте в висоту й не «ламається» на два рядки.
        Text(text, color = color, fontSize = if (compact) 14.sp else 15.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Пункт меню. «Скло»: значок, назва й «›». «Аркуш»: просто написаний рядок зі стрілкою «→», без значка
 * (THEMES.md, розділ 4). Червоний — лише те, що безповоротно видаляє.
 */
@Composable
fun MenuRow(glyph: Glyph, text: String, onClick: () -> Unit, tone: Tone = Tone.Neutral) {
    val haptics = LocalHaptics.current
    val sheet = LocalSheet.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { haptics.tap(); onClick() }
            .padding(horizontal = if (sheet) 6.dp else 8.dp, vertical = if (sheet) 10.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!sheet) {
            GlyphIcon(glyph, null, tint = if (tone == Tone.Neutral) Oled.TextSecondary else tone.color(), size = 22.dp)
            Spacer(Modifier.width(16.dp))
        }
        Text(text, color = if (tone == Tone.Neutral) Oled.TextPrimary else tone.color(), fontSize = if (sheet) 19.sp else 17.sp, modifier = Modifier.weight(1f))
        Text(if (sheet) "→" else "›", color = Oled.TextSecondary, fontSize = if (sheet) 20.sp else 22.sp)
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
) {
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .fillMaxWidth()
            .then(
                if (AppStyle.glass) {
                    Modifier
                        .clip(shape)
                        .background(if (focused) Oled.palette.fieldFillFocused else Oled.palette.fieldFill)
                        .border(1.dp, if (focused) Oled.palette.fieldRimFocused else Oled.palette.fieldRim, shape)
                } else {
                    Modifier.pencilFrame(14.dp, seed = 23, alpha = if (focused) 0.9f else 0.6f)
                },
            )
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
                    val r = size.height / 2 + grow
                    canvas.nativeCanvas.drawRoundRect(-grow, -grow, size.width + grow, size.height + grow, r, r, paint)
                }
            }
            .background(Oled.Black, RoundedCornerShape(NOTICE_HEIGHT / 2))
            .pencilFrame(NOTICE_HEIGHT / 2, seed = 17)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (stamp && Oled.palette.feel == com.blacklaunch.qrcodes.ui.theme.Feel.KEY) {
            // Досьє: замість напису — чорнильний штамп, що з розмаху опускається на плашку й лишається трохи навскоси.
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { InkStamp(text) }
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
            SheetButton(action, onAction)
        }
    }
}

/**
 * Штамп «ЗБЕРЕЖЕНО» (THEMES.md 15.8): піднятий над плашкою, він плавно, без ривка, опускається, ледь «присідає» від
 * удару й лишається — червоне чорнило, трохи навскоси, як на справі в архіві.
 */
@Composable
private fun InkStamp(text: String) {
    val k = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        // Плашка з'являється — і за мить штамп опускається: повільно в повітрі, швидко в кінці, з легким відскоком.
        kotlinx.coroutines.delay(STAMP_WAIT_MS)
        k.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.6f, stiffness = 520f))
    }
    val ink = if (Oled.palette.light) Color(0xFFA8301F) else Color(0xFFD9604F)
    Box(
        Modifier
            .graphicsLayer {
                val t = k.value
                val s = 1.9f - 0.9f * t
                scaleX = s
                scaleY = s
                rotationZ = -6f
                alpha = (t * 1.6f).coerceIn(0f, 1f) * 0.92f
            }
            .border(2.5.dp, ink, RoundedCornerShape(6.dp))
            .padding(horizontal = 14.dp, vertical = 1.dp),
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
private val NOTICE_HALO = 22.dp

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
 * Вибір-«табличка» (QR / Штрихкод, товщина пера тощо). Вибраний — яскравий кант із м'яким світінням довкола і
 * яскравий текст; невибрані — тьмяніші. Без галочки: місце не резервується, тож назва вміщається повністю (не
 * влазить — шрифт трохи менший). Текст в один рядок; розмір кнопки від вибору не міняється.
 */
@Composable
fun ChoiceChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    val glow = SelectedInk
    Row(
        modifier
            // Світіння вибраного — м'який ореол кольору канту трохи за межами кнопки.
            .drawBehind {
                if (selected) {
                    val r = 14.dp.toPx()
                    for ((grow, a) in GLOW) {
                        val g = grow.dp.toPx()
                        drawRoundRect(
                            glow.copy(alpha = a), topLeft = androidx.compose.ui.geometry.Offset(-g, -g),
                            size = androidx.compose.ui.geometry.Size(size.width + 2 * g, size.height + 2 * g),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(r + g),
                            style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()),
                        )
                    }
                }
            }
            .graphicsLayer { alpha = if (selected) 1f else 0.72f }
            .clip(RoundedCornerShape(14.dp))
            // Дотик — перед малюнком плашки: у досьє втискається вся кнопка, з обідком.
            .clickable { haptics.tap(); onClick() }
            .pencilFrame(14.dp, seed = text.length + 3, alpha = if (selected) 1f else 0.35f, ink = if (selected) SelectedInk else SheetInk)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text,
            style = androidx.compose.material3.LocalTextStyle.current.copy(
                color = if (selected) Oled.TextPrimary else Oled.TextSecondary,
                fontSize = 15.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            ),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = 15.sp, stepSize = 0.5.sp),
        )
    }
}

/** Світіння вибраної таблички: на скільки dp за край і наскільки помітно (кілька тонких кілець — м'який ореол). */
private val GLOW = listOf(1.5f to 0.35f, 3f to 0.18f, 4.5f to 0.08f)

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
    minFontSize: androidx.compose.ui.unit.TextUnit = 9.sp,
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val base = androidx.compose.material3.LocalTextStyle.current.copy(
        lineBreak = androidx.compose.ui.text.style.LineBreak.Heading,
        hyphens = androidx.compose.ui.text.style.Hyphens.None,
    )
    androidx.compose.foundation.layout.BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
        val maxPx = constraints.maxWidth.toFloat()
        val longest = remember(text) { text.split(' ', '\n').maxByOrNull { it.length }.orEmpty() }
        val size = remember(text, maxPx, fontSize, base) {
            var s = fontSize.value
            if (constraints.hasBoundedWidth) {
                while (s > minFontSize.value) {
                    val w = measurer.measure(longest, base.copy(fontSize = s.sp), maxLines = 1, softWrap = false).size.width
                    if (w <= maxPx) break
                    s -= 0.5f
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
 * Ряд однакових за шириною кнопок: кожна — як найширша з них (але всі разом не ширші за ряд), по центру.
 * Перемикання чи зміна напису не змінює їхніх розмірів.
 */
@Composable
fun EqualWidthRow(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable () -> Unit) {
    androidx.compose.ui.layout.Layout(content = content, modifier = modifier) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val n = measurables.size.coerceAtLeast(1)
        val widest = measurables.maxOfOrNull { it.maxIntrinsicWidth(constraints.maxHeight) } ?: 0
        val limit = if (constraints.hasBoundedWidth) (constraints.maxWidth - gapPx * (n - 1)) / n else widest
        val w = minOf(widest, limit).coerceAtLeast(0)
        val placeables = measurables.map { it.measure(androidx.compose.ui.unit.Constraints.fixedWidth(w)) }
        val h = placeables.maxOfOrNull { it.height } ?: 0
        val total = w * n + gapPx * (n - 1)
        val width = if (constraints.hasBoundedWidth) constraints.maxWidth else total
        layout(width, h) {
            var x = (width - total) / 2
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
