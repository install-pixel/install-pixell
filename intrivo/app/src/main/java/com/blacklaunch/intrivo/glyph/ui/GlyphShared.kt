package com.blacklaunch.intrivo.glyph.ui

// Те, що є лише в Glyph-копіях спільних файлів (Components / StatusBar) — щоб спільні файли Intrivo не чіпати.

import android.os.Build
import android.view.Window
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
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
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.glyph.qr.Symbol
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.fieldFrost
import com.blacklaunch.intrivo.ui.theme.pageBackground
import kotlinx.coroutines.launch
import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

/** Звідки береться текст для коду. */
enum class InputMode { Manual, ScanQr, PhotoText }

fun InputMode.glyph(): Glyph = when (this) {
    InputMode.Manual -> Glyph.Keyboard
    InputMode.ScanQr -> Glyph.ScanQr
    InputMode.PhotoText -> Glyph.Photo
}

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
                    stringResource(if (searching) R.string.gl_search_hint else R.string.gl_input_hint),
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
                    GlyphIcon(if (searching) Glyph.Search else mode.glyph(), stringResource(if (searching) R.string.gl_search else R.string.gl_mode_choose), tint = Oled.TextSecondary)
                }
            },
            trailingIcon = when {
                value.text.isNotEmpty() -> {
                    {
                        Text(
                            stringResource(R.string.gl_clear),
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
                            GlyphIcon(Glyph.Search, stringResource(R.string.gl_search), tint = Oled.TextSecondary)
                        }
                    }
                }
                else -> null
            },
        )
        }
        Spacer(Modifier.width(10.dp))
        if (searching) {
            RoundButton(glyph = Glyph.Close, description = stringResource(R.string.gl_close), onClick = onCloseSearch)
        } else {
            RoundButton(
                glyph = Glyph.Save,
                description = stringResource(R.string.gl_save),
                onClick = onSave,
                ink = if (canSave) Oled.Confirm else SheetInk,
                enabled = canSave,
            )
        }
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

val QrPaper = Color(0xFFEDEDED)

private val QrDark = Color(0xFF000000)

/**
 * Прозорість скляних вікон: розмиття фону під ними є з Android 12; на старших — вікно непрозоре, щоб текст під ним
 * ніколи не просвічував.
 */
val dialogFrost: Float get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Oled.palette.frost else 1f

/**
 * Підвищена яскравість для коду, який сканують з екрана (на весь екран і у формі): одне налаштування на всю програму,
 * перемикається в меню «⋯» там, де показано код.
 */
object QrBrightness {
    var on by mutableStateOf(true)
    private var save: (Boolean) -> Unit = {}

    fun init(settings: com.blacklaunch.intrivo.glyph.settings.AppSettings) {
        on = settings.qrBright
        save = { settings.qrBright = it }
    }

    fun toggle() {
        on = !on
        save(on)
    }
}

private val FieldShape = RoundedCornerShape(28.dp)

/** Пропорція штрихкоду (ширина / висота). */
const val BAR_ASPECT = 2.2f

/** Тиха зона навколо QR у попередньому перегляді, модулів. */
private const val PREVIEW_QUIET = 2

/** Поява / зникнення екранів поверх, мс. */
const val OPEN_MS = 180
const val CLOSE_MS = 280
