package com.blacklaunch.qrcodes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.blacklaunch.qrcodes.ui.theme.Oled
import kotlinx.coroutines.delay

/**
 * Свій курсор (THEMES.md 15.5): заокруглений, у кольорі теми, і не блимає різко, а м'яко «дихає» — плавно гасне й
 * з'являється. Поки друкуєш чи рухаєш курсор — горить рівно. Стандартний курсор Android так не вміє, тому малюємо свій
 * поверх поля; коли текст не вміщується й поле прокручується — повертаємо стандартний (він знає про прокрутку).
 */
class SoftCaretState {
    var layout by mutableStateOf<TextLayoutResult?>(null)
    var box by mutableStateOf(IntSize.Zero)

    /** Текст уміщується без прокрутки — свій курсор стоїть точно там, де треба. */
    val fits: Boolean
        get() {
            val l = layout ?: return false
            return box != IntSize.Zero && l.size.width <= box.width + 1 && l.size.height <= box.height + 1
        }

    /** Стандартний курсор поля: прозорий, поки малюємо свій. */
    fun brush(): Brush = SolidColor(if (fits) Color.Transparent else Oled.palette.caret)
}

@Composable
fun rememberSoftCaret(): SoftCaretState = remember { SoftCaretState() }

/** Ставити на обгортку саме тексту поля (того самого розміру й місця, що й текст). */
@Composable
fun Modifier.softCaret(state: SoftCaretState, selection: TextRange, focused: Boolean, text: String): Modifier {
    val color = Oled.palette.caret
    val glow = remember { Animatable(1f) }
    LaunchedEffect(focused, text, selection) {
        glow.snapTo(1f)
        if (!focused) return@LaunchedEffect
        delay(CARET_HOLD_MS)
        while (true) {
            glow.animateTo(0f, tween(CARET_FADE_OUT_MS, easing = FastOutSlowInEasing))
            delay(CARET_DARK_MS)
            glow.animateTo(1f, tween(CARET_FADE_IN_MS, easing = FastOutSlowInEasing))
            delay(CARET_LIT_MS)
        }
    }
    return this
        .onSizeChanged { state.box = it }
        .drawWithContent {
            drawContent()
            val l = state.layout ?: return@drawWithContent
            if (!focused || !selection.collapsed || !state.fits) return@drawWithContent
            val r = l.getCursorRect(selection.start.coerceIn(0, l.layoutInput.text.length))
            val w = 2.4.dp.toPx()
            val inset = r.height * 0.06f
            drawRoundRect(
                color,
                topLeft = Offset((r.left - w / 2).coerceAtLeast(0f), r.top + inset),
                size = Size(w, r.height - inset * 2),
                cornerRadius = CornerRadius(w / 2),
                // Не гасне до кінця — ледь жевріє, як вуглинка: курсор не «губиться» між спалахами.
                alpha = 0.12f + 0.88f * glow.value,
            )
        }
}

private const val CARET_HOLD_MS = 600L
private const val CARET_FADE_OUT_MS = 520
private const val CARET_DARK_MS = 140L
private const val CARET_FADE_IN_MS = 380
private const val CARET_LIT_MS = 460L

/**
 * Звичайне текстове поле (рядок або кілька) з м'яким курсором — для місць, де значення зберігається як рядок.
 * Виділення тримаємо всередині, тож курсор знає, де стоїть.
 */
@Composable
fun SoftTextField(
    value: String,
    onValueChange: (String) -> Unit,
    textStyle: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
    interactionSource: androidx.compose.foundation.interaction.MutableInteractionSource? = null,
) {
    val interaction = interactionSource ?: remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = field.copy(text = value, selection = TextRange(value.length))
    val caret = rememberSoftCaret()
    androidx.compose.foundation.text.BasicTextField(
        value = field,
        onValueChange = {
            field = it
            if (it.text != value) onValueChange(it.text)
        },
        textStyle = textStyle,
        cursorBrush = caret.brush(),
        minLines = minLines,
        maxLines = maxLines,
        interactionSource = interaction,
        onTextLayout = { caret.layout = it },
        modifier = modifier.softCaret(caret, field.selection, focused, field.text),
    )
}
