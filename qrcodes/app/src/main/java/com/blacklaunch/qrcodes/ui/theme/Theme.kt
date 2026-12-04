package com.blacklaunch.qrcodes.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath

/**
 * Кольори однієї теми. Чотири теми — як у клавіатурі (THEMES.md): «Скло» темне й світле (молочне), «Аркуш» темний
 * (білий олівець на чорному) і світлий (графіт на пергаменті).
 */
data class AppPalette(
    /** Тло сторінки. */
    val page: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val confirm: Color,
    val danger: Color,
    /** Олівець «Аркуша» і лінії значків. */
    val ink: Color,
    /** Вибране: яскравіший / густіший штрих. */
    val selectedInk: Color,
    /** Тло вікон (діалогів). */
    val dialog: Color,
    val surface: Brush,
    val glint: Brush,
    val glintBright: Brush,
    val knob: Brush,
    val fieldFill: Color,
    val fieldFillFocused: Color,
    val fieldRim: Color,
    val fieldRimFocused: Color,
    /** Світло вгорі на скляних поверхнях. */
    val sheen: Color,
    /** Світла тема: темні системні значки, тінь під молочним склом. */
    val light: Boolean = false,
    /** Тінь під молочним склом (світле «Скло»); прозоро — без тіні. */
    val shadow: Color = Color.Transparent,
    /** Увімкнений перемикач: синій — лише в сніжному Northern; у машинці — латунь / бронза; деінде — нейтральний. */
    val switchOn: Brush = Brush.verticalGradient(0f to Color(0xFF4A4A4A), 1f to Color(0xFF262626)),
    /** Кулька увімкненого перемикача: світле скло; у машинці — нікель (Noir) чи молочна емаль (Ivory). */
    val knobOn: Brush = Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFBDBDBD))),
    /** М'яка підсвітка під пальцем (SoftPress): обсидіан — світло, сніг — холодна блакить, досьє — латунь. */
    val press: Color = Color(0x1AFFFFFF),
    /** Курсор і «ручки» виділення тексту: обсидіан — біле світло, сніг — крижана блакить, досьє — латунь. */
    val caret: Color = Color(0xFFE6E6E6),
    /** «Аркуш»: тло — фото справжнього паперу (чорного чи старої карти), рядки списку прозорі над ним. */
    val paper: Boolean = false,
    /** Як тема відповідає на дотик (THEMES.md 15.5): обсидіан, іній чи клавіша. */
    val feel: Feel = Feel.OBSIDIAN,
    /** Скляні теми: вікна напівпрозорі (1 — суцільні), під ними просвічує розмитий екран. */
    val frost: Float = 1f,
    /** Наскільки тьмяніє екран під вікном (скло — менше, щоб крізь вікно було що побачити). */
    val backdropDim: Float = 0.7f,
)

/** Характер дотику теми: обсидіан — відблиск і глибина; іній — талий слід під пальцем; клавіша — механічне натискання. */
enum class Feel { OBSIDIAN, FROST, KEY }

object Palettes {
    /** «Скло · Midnight»: чорне скло, світло згори. */
    val GlassDark = AppPalette(
        page = Color(0xFF000000), text = Color(0xFFE6E6E6), secondary = Color(0xFF8C8C8C), accent = Color(0xFFBDBDBD),
        confirm = Color(0xFF8AB4F8), danger = Color(0xFFEF8A80), ink = Color(0xFFEDEDED), selectedInk = Color(0xFFFFFFFF),
        dialog = Color(0xFF0A0A0A),
        surface = Brush.verticalGradient(0f to Color(0xFF1B1B1B), 0.45f to Color(0xFF0D0D0D), 1f to Color(0xFF080808)),
        glint = Brush.verticalGradient(0f to Color(0x80FFFFFF), 0.25f to Color(0x24FFFFFF), 0.8f to Color(0x12FFFFFF), 1f to Color(0x26FFFFFF)),
        glintBright = Brush.verticalGradient(0f to Color(0xB3FFFFFF), 0.3f to Color(0x40FFFFFF), 1f to Color(0x33FFFFFF)),
        knob = Brush.radialGradient(listOf(Color(0xFF3A3A3A), Color(0xFF101010))),
        fieldFill = Color(0x08FFFFFF), fieldFillFocused = Color(0x0FFFFFFF), fieldRim = Color(0x38FFFFFF), fieldRimFocused = Color(0x99FFFFFF),
        sheen = Color(0x14FFFFFF),
        // Обсидіан уночі: темне скло, крізь яке ледь проступає розмите світло екрана.
        frost = 0.62f, backdropDim = 0.45f,
    )

    /**
     * «Скло · Northern»: сніжне молочне скло з холодним блакитним відтінком — білі скляні поверхні, що до низу
     * синіють, з м'якою тінню на блідо-блакитному тлі; графітові літери.
     */
    val GlassLight = AppPalette(
        page = Color(0xFFDCE3EC), text = Color(0xFF1D2127), secondary = Color(0xFF66707C), accent = Color(0xFF55657A),
        confirm = Color(0xFF2B63C6), danger = Color(0xFFC0392B), ink = Color(0xFF1D2127), selectedInk = Color(0xFF0B0E12),
        dialog = Color(0xFFEDF2F8),
        surface = Brush.verticalGradient(0f to Color(0xFFFFFFFF), 0.45f to Color(0xFFF1F5FA), 1f to Color(0xFFDFE7F2)),
        glint = Brush.verticalGradient(0f to Color(0xFFFFFFFF), 0.3f to Color(0xFFCAD5E3), 1f to Color(0xFF9DADC4)),
        glintBright = Brush.verticalGradient(0f to Color(0xFF9CC0F5), 0.3f to Color(0xFF6E97D8), 1f to Color(0xFF5B82C2)),
        knob = Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFDDE6F3))),
        fieldFill = Color(0x0C24476F), fieldFillFocused = Color(0x1424476F), fieldRim = Color(0x4024476F), fieldRimFocused = Color(0x9924476F),
        sheen = Color(0x80FFFFFF), light = true, shadow = Color(0x1A1F3A5F),
        press = Color(0x245C8FD6),
        caret = Color(0xFF3F7BD1),
        switchOn = Brush.verticalGradient(0f to Color(0xFF9CC0F5), 1f to Color(0xFF6E97D8)),
        // Замерзле скло: молочне, світле, під ним розмито видно екран.
        frost = 0.55f, backdropDim = 0.35f,
        feel = Feel.FROST,
    )

    /** «Chronicle · Noir»: стара друкарська машинка — слонова кістка на графіті, латунь для вибраного. */
    val TypewriterDark = AppPalette(
        page = Color(0xFF0E0D0B), text = Color(0xFFE9DFC6), secondary = Color(0xFF9A907C), accent = Color(0xFFC8B48A),
        confirm = Color(0xFFD9BE7E), danger = Color(0xFFEF8A80), ink = Color(0xFFE9DFC6), selectedInk = Color(0xFFC8B48A),
        dialog = Color(0xFF15130F),
        surface = Brush.verticalGradient(0f to Color(0xFF221F19), 0.5f to Color(0xFF15130F), 1f to Color(0xFF0E0D0B)),
        glint = Brush.verticalGradient(0f to Color(0xFFFFFFFF), 0.16f to Color(0xFFE4E0D6), 0.36f to Color(0xFF9E998E), 0.52f to Color(0xFF35322C), 0.7f to Color(0xFFA8A398), 0.86f to Color(0xFFECE8DE), 1f to Color(0xFF8A857A)),
        glintBright = Brush.verticalGradient(0f to Color(0xFFE2CF9F), 0.4f to Color(0xFFC8B48A), 1f to Color(0xFF8C7A52)),
        knob = Brush.radialGradient(listOf(Color(0xFF3A352B), Color(0xFF12100D))),
        fieldFill = Color(0x0AE9DFC6), fieldFillFocused = Color(0x12E9DFC6), fieldRim = Color(0x40E9DFC6), fieldRimFocused = Color(0x99C8B48A),
        sheen = Color(0x18FFF4DC),
        press = Color(0x1FC8B48A),
        caret = Color(0xFFD9BE7E),
        // Доріжка — приглушена стара латунь (як канти кнопок, без «золотого» блиску), кружечок — потертий нікель.
        switchOn = Brush.verticalGradient(0f to Color(0xFF9C8556), 0.5f to Color(0xFF75623A), 1f to Color(0xFF4C3F25)),
        knobOn = Brush.radialGradient(listOf(Color(0xFFE4DFD3), Color(0xFF8F897C))),
        feel = Feel.KEY,
    )

    /** «Chronicle · Ivory»: та сама машинка у світлих тонах — молочна емаль у бронзі, коричневі літери. */
    val TypewriterLight = AppPalette(
        page = Color(0xFFE9DCC4), text = Color(0xFF4A3220), secondary = Color(0xFF8C7354), accent = Color(0xFF9A6B35),
        confirm = Color(0xFF7A4A1C), danger = Color(0xFFB03A2E), ink = Color(0xFF4A3220), selectedInk = Color(0xFF7A4A1C),
        dialog = Color(0xFFF3EAD9),
        surface = Brush.verticalGradient(0f to Color(0xFFFBF6EC), 0.5f to Color(0xFFF3EAD9), 1f to Color(0xFFE9DCC4)),
        // Мідь (обідок під кодом тощо) — полірована, з бліком і відбитим світлом, як обідки плашок.
        glint = Brush.verticalGradient(0f to Color(0xFFFFEBD6), 0.16f to Color(0xFFEFAE7E), 0.36f to Color(0xFFBF6B3C), 0.52f to Color(0xFF73351A), 0.7f to Color(0xFFCC7E4C), 0.86f to Color(0xFFF6C29A), 1f to Color(0xFFA65A2E)),
        glintBright = Brush.verticalGradient(0f to Color(0xFFC08A48), 0.4f to Color(0xFF9A6B35), 1f to Color(0xFF6E4A22)),
        knob = Brush.radialGradient(listOf(Color(0xFFFBF6EC), Color(0xFFE4D2B0))),
        fieldFill = Color(0x0A4A3220), fieldFillFocused = Color(0x144A3220), fieldRim = Color(0x504A3220), fieldRimFocused = Color(0xAA9A6B35),
        sheen = Color(0x66FFFFFF), light = true, shadow = Color(0x1A4A3220),
        press = Color(0x1C8A5E2C),
        caret = Color(0xFF8A5E2C),
        switchOn = Brush.verticalGradient(0f to Color(0xFFF7E3BC), 0.5f to Color(0xFFD8B47C), 1f to Color(0xFF8A5E2C)),
        knobOn = Brush.radialGradient(listOf(Color(0xFFFFFBF2), Color(0xFFE8D9BC))),
        feel = Feel.KEY,
    )

    fun of(mode: com.blacklaunch.qrcodes.ui.ThemeMode): AppPalette = when (mode) {
        com.blacklaunch.qrcodes.ui.ThemeMode.MIDNIGHT -> GlassDark
        com.blacklaunch.qrcodes.ui.ThemeMode.NORTHERN -> GlassLight
        com.blacklaunch.qrcodes.ui.ThemeMode.NOIR -> TypewriterDark
        com.blacklaunch.qrcodes.ui.ThemeMode.IVORY -> TypewriterLight
    }
}

/**
 * Палітра поточної теми (THEMES.md): імена лишилися з часів, коли тема була одна, чорна, — [Black] тепер означає
 * «тло сторінки» поточної теми.
 */
object Oled {
    var palette by mutableStateOf(Palettes.GlassDark)

    val Black: Color get() = palette.page
    val TextPrimary: Color get() = palette.text
    val TextSecondary: Color get() = palette.secondary
    val Accent: Color get() = palette.accent

    /** Стримані акценти (лише там, де важливо): що підтверджує/зберігає і що видаляє. Решта — нейтральна. */
    val Confirm: Color get() = palette.confirm
    val Danger: Color get() = palette.danger

    /** Поверхня скла (THEMES.md, розділ 3): світло падає згори. */
    val Surface: Brush get() = palette.surface

    /** Кант скла: яскравий угорі, тьмяніє донизу. */
    val Glint: Brush get() = palette.glint

    /** Кант вибраного — яскравіший (вибране позначається кантом і галочкою, а не кольором). */
    val GlintBright: Brush get() = palette.glintBright

    /** Кругла кнопка / вибране: скло зі світлом посередині. */
    val Knob: Brush get() = palette.knob

    /** Тло рядка списку: суцільне (щоб рядок, який тягнуть чи свайпають, нічого не просвічував), на папері — прозоре. */
    val RowFill: Color get() = if (palette.paper) Color.Transparent else palette.page
}

/** Тло сторінки (чи вікна, [card]) поточної теми. */
fun androidx.compose.ui.Modifier.pageBackground(card: Boolean = false): androidx.compose.ui.Modifier =
    this.then(androidx.compose.ui.Modifier.background(
        when {
            !card -> Oled.palette.page
            // Скло: вікно — саме напівпрозоре скло (його малює рамка), без суцільної підкладки.
            Oled.palette.frost < 1f -> androidx.compose.ui.graphics.Color.Transparent
            else -> Oled.palette.dialog
        },
    ))

@Composable
fun QrTheme(content: @Composable () -> Unit) {
    val p = Oled.palette
    val colors = if (p.light) {
        lightColorScheme(
            primary = p.accent, onPrimary = p.page, background = p.page, surface = p.dialog,
            surfaceContainerLow = p.dialog, surfaceContainer = p.dialog, surfaceContainerHigh = p.dialog,
            onBackground = p.text, onSurface = p.text, onSurfaceVariant = p.secondary, outline = p.fieldRim, error = p.danger,
        )
    } else {
        darkColorScheme(
            primary = p.accent, onPrimary = p.page, background = p.page, surface = Color(0xFF121212),
            surfaceContainerLow = Color(0xFF121212), surfaceContainer = Color(0xFF161616), surfaceContainerHigh = Color(0xFF1C1C1C),
            onBackground = p.text, onSurface = p.text, onSurfaceVariant = p.secondary, outline = Color(0xFF3A3A3A), error = p.danger,
        )
    }
    MaterialTheme(colorScheme = colors) {
        // Жодної стандартної «хвилі»: своя м'яка заокруглена підсвітка в кольорі теми (THEMES.md, 15.2).
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.foundation.LocalIndication provides SoftPress,
            // Виділення тексту й «ручки» — у кольорі курсора теми, не стандартні.
            androidx.compose.foundation.text.selection.LocalTextSelectionColors provides androidx.compose.foundation.text.selection.TextSelectionColors(p.caret, p.caret.copy(alpha = 0.3f)),
            content = content,
        )
    }
}

/**
 * Підсвітка натискання: заокруглена пляма кольору теми ([AppPalette.press]) на всю кнопку чи рядок — з'являється
 * швидко (90 мс), гасне повільно (320 мс), як тепло від пальця. Гострих кутів не буває: радіус — до 16 dp.
 */
object SoftPress : androidx.compose.foundation.IndicationNodeFactory {
    override fun create(interactionSource: androidx.compose.foundation.interaction.InteractionSource): androidx.compose.ui.node.DelegatableNode = SoftPressNode(interactionSource)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0x50F7
}

private class SoftPressNode(private val source: androidx.compose.foundation.interaction.InteractionSource) :
    androidx.compose.ui.Modifier.Node(), androidx.compose.ui.node.DrawModifierNode {
    /** Наскільки натиснуто (0..1). */
    private var level = androidx.compose.animation.core.Animatable(0f)
    /** Хід ефекту від дотику (0..1): відблиск пробігає склом, талий слід розходиться. */
    private var wave = androidx.compose.animation.core.Animatable(0f)
    private var at = androidx.compose.ui.geometry.Offset.Unspecified

    override fun onAttach() {
        // Кнопка могла зникнути посеред натискання (відкрилось вікно, рядок прогорнувся) — тоді анімацію обірвало, і
        // недогасла підсвітка поверталась разом з кнопкою («відтиск»). Щоразу починаємо з чистого.
        level = androidx.compose.animation.core.Animatable(0f)
        wave = androidx.compose.animation.core.Animatable(0f)
        coroutineScope.launch {
            // Які натискання ще тримаються (як у Material): відпускання чи скасування прибирає саме своє — підсвітка
            // ніколи не «залипає», навіть коли дотик перехопило вікно, що відкрилося.
            val pressed = HashSet<androidx.compose.foundation.interaction.PressInteraction.Press>()
            source.interactions.collect { i ->
                val feel = Oled.palette.feel
                when (i) {
                    is androidx.compose.foundation.interaction.PressInteraction.Press -> {
                        pressed += i
                        at = i.pressPosition
                        // Клавіша — коротко й чітко; скло й іній — м'якше.
                        val down = if (feel == Feel.KEY) 55 else 90
                        launch { level.animateTo(1f, androidx.compose.animation.core.tween(down)) { this@SoftPressNode.invalidateDraw() } }
                        launch {
                            wave.snapTo(0f)
                            val ms = if (feel == Feel.FROST) 520 else 460
                            wave.animateTo(1f, androidx.compose.animation.core.tween(ms, easing = androidx.compose.animation.core.FastOutSlowInEasing)) { this@SoftPressNode.invalidateDraw() }
                        }
                    }
                    is androidx.compose.foundation.interaction.PressInteraction.Release, is androidx.compose.foundation.interaction.PressInteraction.Cancel -> {
                        when (i) {
                            is androidx.compose.foundation.interaction.PressInteraction.Release -> pressed -= i.press
                            is androidx.compose.foundation.interaction.PressInteraction.Cancel -> pressed -= i.press
                            else -> Unit
                        }
                        // Клавіша відскакує; іній замерзає назад повільно, як туман на склі.
                        val up = when (feel) { Feel.KEY -> 140; Feel.FROST -> 380; Feel.OBSIDIAN -> 260 }
                        if (pressed.isEmpty()) launch { level.animateTo(0f, androidx.compose.animation.core.tween(up)) { this@SoftPressNode.invalidateDraw() } }
                    }
                }
            }
        }
    }

    override fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.draw() {
        val a = level.value
        if (a <= 0f) {
            drawContent()
            return
        }
        val p = Oled.palette
        val r = minOf(16.dp.toPx(), size.minDimension / 2)
        val corner = androidx.compose.ui.geometry.CornerRadius(r)
        val shape = androidx.compose.ui.graphics.Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(size.toRect(), corner))
        }
        val W = androidx.compose.ui.graphics.Color.White
        val B = androidx.compose.ui.graphics.Color.Black
        val T = androidx.compose.ui.graphics.Color.Transparent
        val c = if (at.isSpecified) at else center
        // Без сірих заливок (THEMES.md 15.5): кожна тема відповідає світлом свого матеріалу.
        when (p.feel) {
            Feel.OBSIDIAN -> {
                // Обсидіан: ледь осідає вглиб, світло збирається під пальцем, по краю спалахує тонка грань,
                // навскіс пробігає відблиск.
                val s = 1f - 0.02f * a
                scale(s, s) { this@draw.drawContent() }
                val t = wave.value
                clipPath(shape) {
                    val reach = maxOf(size.width, size.height) * 0.75f
                    drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(0f to W.copy(alpha = 0.13f * a), 1f to T, center = c, radius = reach), radius = reach, center = c)
                    val band = maxOf(size.width, size.height) * 0.4f
                    val x = -band + (size.width + band * 2) * t
                    drawRect(
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            0f to T, 0.5f to W.copy(alpha = 0.16f * a * (1f - t * 0.6f)), 1f to T,
                            start = androidx.compose.ui.geometry.Offset(x - band / 2, 0f),
                            end = androidx.compose.ui.geometry.Offset(x + band / 2, size.height),
                        ),
                    )
                }
                drawRoundRect(
                    androidx.compose.ui.graphics.Brush.verticalGradient(0f to W.copy(alpha = 0.45f * a), 1f to W.copy(alpha = 0.08f * a)),
                    cornerRadius = corner,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()),
                )
            }
            Feel.FROST -> {
                drawContent()
                // Талий слід: від пальця розходиться прозоріше, світліше коло — ніби подих на замерзлому склі.
                val reach = maxOf(size.width, size.height) * (0.25f + 0.8f * wave.value)
                clipPath(shape) {
                    drawCircle(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            0f to W.copy(alpha = 0.42f * a),
                            0.55f to p.press.copy(alpha = p.press.alpha * 1.3f * a),
                            1f to T,
                            center = c,
                            radius = reach,
                        ),
                        radius = reach,
                        center = c,
                    )
                }
            }
            Feel.KEY -> {
                // Металева клавіша, як «моно» на старій колонці: була піднята — тепер утиснута. Опускається й ледь
                // меншає, а світло на ній перевертається: тінь угорі, відблиск унизу — поверхня стала увігнутою.
                if (size.width > 220.dp.toPx()) {
                    // Широкий рядок (меню, список) — не клавіша: лише ледь опускається, і зверху лягає тонка тінь,
                    // ніби аркуш притиснули пальцем. Жодної заливки.
                    translate(top = 1.5.dp.toPx() * a) { this@draw.drawContent() }
                    clipPath(shape) {
                        drawRect(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                0f to B.copy(alpha = (if (p.light) 0.16f else 0.4f) * a), 1f to T, startY = 0f, endY = 7.dp.toPx(),
                            ),
                        )
                    }
                    return
                }
                // Гніздо в корпусі: коли клавіша опускається й меншає, довкола неї проступає темна щілина.
                val recess = if (p.light) androidx.compose.ui.graphics.Color(0xFF4A2E16) else B
                clipPath(shape) { drawRect(recess.copy(alpha = (if (p.light) 0.38f else 0.7f) * a)) }
                val s = 1f - 0.045f * a
                translate(top = 2.2.dp.toPx() * a) { scale(s, s) { this@draw.drawContent() } }
                val edge = minOf(size.height * 0.42f, 14.dp.toPx())
                clipPath(shape) {
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to B.copy(alpha = (if (p.light) 0.3f else 0.55f) * a), 1f to T, startY = 0f, endY = edge,
                        ),
                    )
                    drawRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0f to T, 1f to W.copy(alpha = (if (p.light) 0.45f else 0.14f) * a), startY = size.height - edge * 0.7f, endY = size.height,
                        ),
                    )
                }
            }
        }
    }
}
