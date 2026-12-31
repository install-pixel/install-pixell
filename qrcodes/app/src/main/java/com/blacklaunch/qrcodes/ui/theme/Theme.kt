package com.blacklaunch.qrcodes.ui.theme

import androidx.compose.foundation.clickable
import androidx.compose.ui.composed
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.draw.drawWithContent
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
        page = Color(0xFFDCE3EC), text = Color(0xFF1D2127), secondary = Color(0xFF596270), accent = Color(0xFF55657A),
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
        page = Color(0xFFE9DCC4), text = Color(0xFF4A3220), secondary = Color(0xFF6F583C), accent = Color(0xFF9A6B35),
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
            // На Android до 12 розмиття фону немає — там вікно з суцільною підкладкою.
            Oled.palette.frost < 1f && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S -> androidx.compose.ui.graphics.Color.Transparent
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

/**
 * Те саме натискання для рядків списку й меню — вони без власного корпусу, тож рамка чи гніздо довкола з'являлись би
 * нізвідки. Світло розпливається від пальця на весь рядок. І лише коли палець справді тримають: початок гортання рядок не торкає.
 */
object RowPress : androidx.compose.foundation.IndicationNodeFactory {
    override fun create(interactionSource: androidx.compose.foundation.interaction.InteractionSource): androidx.compose.ui.node.DelegatableNode = SoftPressNode(interactionSource, row = true)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0x50F8
}

/** Дотик для рядка без корпусу (список, меню, перемикач) — з [RowPress]. Кнопки й плитки — звичайний `clickable`. */
fun androidx.compose.ui.Modifier.rowClickable(enabled: Boolean = true, onClick: () -> Unit): androidx.compose.ui.Modifier =
    clickable(interactionSource = null, indication = RowPress, enabled = enabled, onClick = onClick)

/**
 * Те саме натискання для кнопок із власним корпусом: вони й у спокої мають вигляд теми (іній у Northern) і показують, що
 * ввімкнені ([LocalSelected]). Решта (значки без рамки) у спокої чисті.
 */
object BodyPress : androidx.compose.foundation.IndicationNodeFactory {
    override fun create(interactionSource: androidx.compose.foundation.interaction.InteractionSource): androidx.compose.ui.node.DelegatableNode = SoftPressNode(interactionSource, body = true)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0x50F9
}

/**
 * Дотик для кнопки з корпусом — з [BodyPress]. Джерело дотиків — своє, а не null: без нього Compose створює малюнок
 * натискання аж після першого дотику, і доти кнопка стояла б без інею, а вибрана — без свого вигляду.
 */
fun androidx.compose.ui.Modifier.bodyClickable(enabled: Boolean = true, onClick: () -> Unit): androidx.compose.ui.Modifier = composed {
    val source = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    clickable(interactionSource = source, indication = BodyPress, enabled = enabled, onClick = onClick)
}

private class SoftPressNode(private val source: androidx.compose.foundation.interaction.InteractionSource, private val row: Boolean = false, private val body: Boolean = false) :
    androidx.compose.ui.Modifier.Node(), androidx.compose.ui.node.DrawModifierNode, androidx.compose.ui.node.CompositionLocalConsumerModifierNode {
    /** Наскільки натиснуто (0..1). */
    private var level = androidx.compose.animation.core.Animatable(0f)
    /** Наскільки ефект розплився від дотику до країв (0..1). */
    private var wave = androidx.compose.animation.core.Animatable(0f)
    private var at = androidx.compose.ui.geometry.Offset.Unspecified

    override fun onAttach() {
        // Кнопка могла зникнути посеред натискання (відкрилось вікно, рядок прогорнувся) — тоді анімацію обірвало, і
        // недогасла підсвітка поверталась разом з кнопкою («відтиск»). Щоразу починаємо з чистого.
        level = androidx.compose.animation.core.Animatable(0f)
        wave = androidx.compose.animation.core.Animatable(0f)
        coroutineScope.launch {
            // Один дотик — один хід: світло розпливається від пальця до країв і лише тоді гасне, хоч би як швидко палець
            // підняли. Скасований (почалось гортання) — гасне одразу. Новий дотик заступає попередній, тож підсвітка не «залипає».
            var show: kotlinx.coroutines.Job? = null
            var current: androidx.compose.foundation.interaction.PressInteraction.Press? = null
            var lifted = kotlinx.coroutines.CompletableDeferred<Boolean>()
            source.interactions.collect { i ->
                when (i) {
                    is androidx.compose.foundation.interaction.PressInteraction.Press -> {
                        show?.cancel()
                        val up = kotlinx.coroutines.CompletableDeferred<Boolean>()
                        current = i
                        lifted = up
                        show = launch { touch(i.pressPosition, up) }
                    }
                    is androidx.compose.foundation.interaction.PressInteraction.Release -> if (i.press === current) lifted.complete(true)
                    is androidx.compose.foundation.interaction.PressInteraction.Cancel -> if (i.press === current) lifted.complete(false)
                }
            }
        }
    }

    /** Хід одного дотику. [up] — палець підняли: true — натиснув, false — скасовано. */
    private suspend fun touch(from: androidx.compose.ui.geometry.Offset, up: kotlinx.coroutines.CompletableDeferred<Boolean>) = kotlinx.coroutines.coroutineScope {
        // Рядок трохи чекає, чи це не початок гортання; короткий дотик не чекає — палець уже підняли.
        if (row && kotlinx.coroutines.withTimeoutOrNull(ROW_WAIT_MS) { up.await() } == false) return@coroutineScope
        val feel = Oled.palette.feel
        // Повторний дотик, поки ще світиться: хід триває, а не починається з порожнього (інакше блимнуло б).
        if (level.value < 0.15f) {
            wave.snapTo(0f)
            at = from
        }
        val spread = launch {
            launch { level.animateTo(1f, androidx.compose.animation.core.tween(if (feel == Feel.KEY && !row) 55 else 90)) { this@SoftPressNode.invalidateDraw() } }
            // Клавіша нічого не розливає — лише коротко лишається натиснутою, щоб дотик було видно.
            val ms = when { feel == Feel.KEY && !row -> KEY_HOLD_MS; feel == Feel.FROST -> MELT_MS; else -> SPREAD_MS }
            wave.animateTo(1f, androidx.compose.animation.core.tween(ms, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) { this@SoftPressNode.invalidateDraw() }
        }
        val tapped = up.await()
        if (tapped) spread.join() else spread.cancel()
        // Клавіша відскакує; іній замерзає назад повільно, як туман на склі.
        val out = when { !tapped -> 160; row -> 240; feel == Feel.KEY -> 140; feel == Feel.FROST -> 380; else -> 260 }
        level.animateTo(0f, androidx.compose.animation.core.tween(out)) { this@SoftPressNode.invalidateDraw() }
    }

    override fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.draw() {
        val a = level.value
        // Лише кнопки, рядки й плитки: на великих площах (тло на весь екран, наклейка) ефект був би недоречним.
        if (size.minDimension > MAX_PRESS_SIDE.toPx()) {
            drawContent()
            return
        }
        // Перемикач (вибране лишається) — повідомляє, наскільки він увімкнений; звичайна кнопка — 0.
        val sel = this@SoftPressNode.currentValueOf(LocalSelected)?.invoke() ?: 0f
        val c = if (at.isSpecified) at else center
        val wide = size.width > 220.dp.toPx()
        // ЄДИНЕ ПРАВИЛО (THEMES.md 15.5): спокій — натиснув (тримаєш) — відпустив; перемикач лишається «натиснутим».
        if (row) {
            // Рядок без корпусу: світло теми розпливається від пальця на весь рядок — без гнізда, рамки й кільця.
            drawContent()
            if (a > 0.001f) rowLight(a, wave.value, c)
            return
        }
        when (Oled.palette.feel) {
            Feel.OBSIDIAN -> {
                // Полярна ніч: натиснута — ледь осідає й під пальцем темне сяйво розпливається до країв;
                // увімкнений перемикач тримає спокійне сяйво.
                val s = 1f - 0.03f * a
                if (a > 0f) scale(s, s) { this@draw.drawContent() } else drawContent()
                if (sel > 0.01f) aurora(sel * 1.2f, center)
                if (a > 0f) spill(c, wave.value) { aurora(a * 0.9f, c) }
            }
            Feel.FROST -> {
                // Морозний ранок: кнопки в спокої — під легким інеєм; тепло пальця розтоплює його від місця дотику
                // до країв (і від короткого дотику теж); відпустив — іній повільно повертається. Увімкнене — розморожене.
                // Дотик ніколи не «створює» іній: де його не було (широкі рядки), лишається тільки талий слід.
                drawContent()
                val coat = if (wide || !body) 0f else REST_FROST * (1f - sel)
                frost(coat, c, wave.value * a, warm = a)
            }
            // Клавіша: натиснута чи увімкнена — втиснута в гніздо; відпустив звичайну — відскочила.
            Feel.KEY -> {
                val k = maxOf(a, sel)
                if (k > 0.001f) keySink(k) { this@draw.drawContent() } else drawContent()
                // Увімкнена вже втиснута — на дотик її торкає світло лампи, щоб і вона відповіла.
                if (sel * a > 0.001f) rowLight(sel * a, 1f, c)
            }
        }
    }
}

/**
 * Перемикач («Додай / Зміни», «QR / Штрихкод», розміри…): наскільки увімкнений (0..1, з плавним переходом). Задати
 * довкола кнопки — і натискання теми само покаже вибране своїм матеріалом, без обведень.
 */
val LocalSelected = androidx.compose.runtime.compositionLocalOf<(() -> Float)?> { null }

/** Сила інею на кнопках у спокої (Northern). */
private const val REST_FROST = 0.6f

/** Заокруглена форма кнопки, як у натискання (до 16 dp). */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.pressShape(): Pair<androidx.compose.ui.graphics.Path, Float> {
    val r = minOf(16.dp.toPx(), size.minDimension / 2)
    return androidx.compose.ui.graphics.Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(size.toRect(), androidx.compose.ui.geometry.CornerRadius(r)))
    } to r
}

/**
 * Малює [light] лише там, куди він уже розплився від точки [c]: м'яка пляма без кільця й чіткого краю; [t] = 1 — усюди.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.spill(c: androidx.compose.ui.geometry.Offset, t: Float, light: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    if (t >= 1f) {
        light()
        return
    }
    val far = maxOf(c.x, size.width - c.x).let { x -> maxOf(c.y, size.height - c.y).let { y -> kotlin.math.hypot(x, y) } }
    // Повна сила — до 55 % радіуса, далі м'яко сходить нанівець: у кінці ходу пляма накриває й найдальший кут.
    val reach = 12.dp.toPx() + far / 0.55f * t
    val canvas = drawContext.canvas
    canvas.saveLayer(size.toRect(), androidx.compose.ui.graphics.Paint())
    light()
    drawRect(
        androidx.compose.ui.graphics.Brush.radialGradient(0f to androidx.compose.ui.graphics.Color.Black, 0.55f to androidx.compose.ui.graphics.Color.Black, 1f to androidx.compose.ui.graphics.Color.Transparent, center = c, radius = reach),
        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
    )
    canvas.restore()
}

private val AURORA_TEAL = androidx.compose.ui.graphics.Color(0xFF2A9C8E)
private val AURORA_VIOLET = androidx.compose.ui.graphics.Color(0xFF6A58B0)

/** Світло рядка (список, меню, перемикач): розпливається від пальця. Midnight — тихе сяйво, решта — рівний колір теми. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.rowLight(a: Float, t: Float, c: androidx.compose.ui.geometry.Offset) {
    val r = androidx.compose.ui.geometry.CornerRadius(minOf(14.dp.toPx(), size.minDimension / 2))
    spill(c, t) {
        if (Oled.palette.feel == Feel.OBSIDIAN) {
            drawRoundRect(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(AURORA_TEAL.copy(alpha = 0.17f * a), AURORA_VIOLET.copy(alpha = 0.17f * a))), cornerRadius = r)
        } else {
            drawRoundRect(Oled.palette.press.let { it.copy(alpha = it.alpha * a) }, cornerRadius = r)
        }
    }
}

/**
 * Темне північне сяйво (Midnight): чорний обсидіан — ледь бірюзові й фіолетові відсвіти з глибини навколо точки [c].
 * Кольору мало — це той самий чорний вайб. Від пальця до країв його розливає [spill].
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.aurora(a: Float, c: androidx.compose.ui.geometry.Offset) {
    val (shape, _) = pressShape()
    val Br = androidx.compose.ui.graphics.Brush
    val T = androidx.compose.ui.graphics.Color.Transparent
    val big = maxOf(size.width, size.height)
    clipPath(shape) {
        val rise = size.height * 0.225f
        for ((col, dx, k) in listOf(Triple(AURORA_TEAL, -0.14f, 1f), Triple(AURORA_VIOLET, 0.154f, 0.85f))) {
            val r = big * 0.475f
            translate(c.x + big * dx, c.y - rise * k) {
                scale(1.6f, 0.55f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                    drawCircle(Br.radialGradient(0f to col.copy(alpha = 0.22f * a * k), 0.6f to col.copy(alpha = 0.06f * a * k), 1f to T, center = androidx.compose.ui.geometry.Offset.Zero, radius = r), radius = r, center = androidx.compose.ui.geometry.Offset.Zero)
                }
            }
        }
        // Глянець чорного каменю — ледь-ледь.
        drawCircle(Br.radialGradient(0f to androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f * a), 1f to T, center = c, radius = big * 0.2f), radius = big * 0.2f, center = c)
    }
}

/**
 * Іній (Northern): білий край і кристалики по краях; [thaw] 0..1 — відлига від точки [c]: усередині кола іній
 * зник, по краю кола — смужка води; коли коло дійшло до найдальшого кута — розтанула вся кнопка.
 * [thaw] < 0 — без відлиги (спокійний іній на невибраній кнопці).
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.frost(coat: Float, c: androidx.compose.ui.geometry.Offset, thaw: Float, warm: Float) {
    if (coat <= 0.001f && warm <= 0.001f) return
    val (shape, r) = pressShape()
    val W = androidx.compose.ui.graphics.Color.White
    val T = androidx.compose.ui.graphics.Color.Transparent
    val Br = androidx.compose.ui.graphics.Brush
    val far = listOf(androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height)).maxOf { (it - c).getDistance() }
    // Талий круг: росте від пальця, поки тримаєш; відпустив — змикається (іній повертається).
    val reach = if (thaw > 0f) 6.dp.toPx() * warm + (far + 4.dp.toPx()) * thaw else 0f
    val melt = ((thaw - 0.55f) / 0.45f).coerceIn(0f, 1f)
    val hole = androidx.compose.ui.graphics.Path().apply { if (reach > 0f) addOval(androidx.compose.ui.geometry.Rect(c, reach)) }
    clipPath(shape) {
        if (coat > 0.001f) {
            // Іній — лише поза талим колом.
            clipPath(hole, clipOp = androidx.compose.ui.graphics.ClipOp.Difference) {
                for ((inset, al0) in listOf(0.8f to 0.75f, 2.4f to 0.4f, 5f to 0.2f, 9f to 0.08f)) {
                    val d = inset.dp.toPx()
                    drawRoundRect(
                        W.copy(alpha = al0 * (1f - melt) * coat),
                        topLeft = androidx.compose.ui.geometry.Offset(d, d),
                        size = androidx.compose.ui.geometry.Size(size.width - 2 * d, size.height - 2 * d),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius((r - d).coerceAtLeast(0f)),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.2.dp.toPx()),
                    )
                }
                val rnd = java.util.Random((size.width * 31 + size.height).toLong())
                val arm = 2.6.dp.toPx()
                repeat(12) {
                    val side = rnd.nextInt(4)
                    val along = rnd.nextFloat()
                    val deep = (2f + rnd.nextFloat() * 6f).dp.toPx()
                    val pt = when (side) {
                        0 -> androidx.compose.ui.geometry.Offset(along * size.width, deep)
                        1 -> androidx.compose.ui.geometry.Offset(along * size.width, size.height - deep)
                        2 -> androidx.compose.ui.geometry.Offset(deep, along * size.height)
                        else -> androidx.compose.ui.geometry.Offset(size.width - deep, along * size.height)
                    }
                    val al = (0.5f + rnd.nextFloat() * 0.4f) * coat * (1f - melt)
                    val angle0 = rnd.nextFloat() * 0.3
                    for (k in 0 until 3) {
                        val ang = Math.PI / 3 * k + angle0
                        val dx = (kotlin.math.cos(ang) * arm).toFloat()
                        val dy = (kotlin.math.sin(ang) * arm).toFloat()
                        drawLine(W.copy(alpha = al), pt - androidx.compose.ui.geometry.Offset(dx, dy), pt + androidx.compose.ui.geometry.Offset(dx, dy), strokeWidth = 0.9.dp.toPx())
                    }
                }
            }
        }
        if (reach > 0f && warm > 0.001f) {
            // Тепло пальця: ледь прохолодна чиста пляма й по її краю — смужка води.
            drawCircle(Br.radialGradient(0f to W.copy(alpha = 0.10f * warm), 0.85f to androidx.compose.ui.graphics.Color(0xFF9CC3E6).copy(alpha = 0.14f * warm), 1f to T, center = c, radius = reach), radius = reach, center = c)
            drawCircle(W.copy(alpha = 0.7f * warm * (1f - melt)), radius = reach * 0.94f, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
        }
    }
}

/** Поле вводу (Northern): у спокої — під інеєм, поки пишеш — розморожене (плавно). В інших темах нічого не додає. */
@androidx.compose.runtime.Composable
fun androidx.compose.ui.Modifier.fieldFrost(focused: Boolean): androidx.compose.ui.Modifier {
    val k = androidx.compose.animation.core.animateFloatAsState(if (focused) 1f else 0f, androidx.compose.animation.core.tween(if (focused) 420 else 700), label = "fieldFrost")
    return this.drawWithContent {
        drawContent()
        if (Oled.palette.feel == Feel.FROST) {
            val coat = REST_FROST * (1f - k.value)
            if (coat > 0.001f) frost(coat, center, 0f, 0f)
        }
    }
}

/**
 * Металева клавіша (Chronicle): [a] 0..1 — наскільки втиснута. Клавіша не «меншає», а опускається в точене металеве
 * гніздо: стінки гнізда — метал теми (нікель / латунь у Noir, мідь у Ivory) зі світлом лампи згори — верхня стінка в
 * тіні, нижня губа блищить; на саму клавішу від верхнього краю лягає м'яка тінь, її краї трохи темнішають (менше
 * світла в глибині). Текст лишається чистим — жодних заливок поверх нього. Рядки — те саме гніздо, лише тонше.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.keySink(a: Float, content: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit) {
    val p = Oled.palette
    val (shape, r) = pressShape()
    val Br = androidx.compose.ui.graphics.Brush
    val B = androidx.compose.ui.graphics.Color.Black
    val W = androidx.compose.ui.graphics.Color.White
    val T = androidx.compose.ui.graphics.Color.Transparent
    val wide = size.width > 220.dp.toPx()
    val s = 1f - (if (wide) 0f else 0.022f) * a
    val down = (if (wide) 1.6f else 2.6f).dp.toPx() * a
    // Рядок теж сідає в гніздо з усіх боків (тонші стінки), а не лише «тінь згори».
    val wall = (if (wide) 1.6f else 2.2f).dp.toPx() * a
    val face = androidx.compose.ui.geometry.RoundRect(
        androidx.compose.ui.geometry.Rect(
            wall + (1f - s) * size.width / 2f,
            wall + down + (1f - s) * size.height / 2f,
            size.width - wall - (1f - s) * size.width / 2f,
            size.height - wall + down * 0.35f - (1f - s) * size.height / 2f,
        ),
        androidx.compose.ui.geometry.CornerRadius((r - wall).coerceAtLeast(0f)),
    )
    val facePath = androidx.compose.ui.graphics.Path().apply { addRoundRect(face) }
    val gap = androidx.compose.ui.graphics.Path().apply { op(shape, facePath, androidx.compose.ui.graphics.PathOperation.Difference) }
    // Метал гнізда: темний (тінь) — метал теми — світла губа знизу.
    val deep = if (p.light) androidx.compose.ui.graphics.Color(0xFF2E1A0A) else B
    val metal = p.accent
    val shine = if (p.light) androidx.compose.ui.graphics.Color(0xFFFFE2C4) else androidx.compose.ui.graphics.Color(0xFFFFF0C8)
    clipPath(gap) {
        drawRect(
            Br.verticalGradient(
                0f to deep.copy(alpha = 0.92f * a),
                0.45f to deep.copy(alpha = 0.7f * a),
                0.8f to metal.copy(alpha = 0.75f * a),
                1f to shine.copy(alpha = 0.85f * a),
            ),
        )
        // Бічні стінки — трохи світліші зліва (світло падає згори-зліва).
        drawRect(Br.horizontalGradient(0f to W.copy(alpha = (if (p.light) 0.18f else 0.10f) * a), 0.25f to T, 0.75f to T, 1f to B.copy(alpha = 0.18f * a)))
    }
    // Точений зовнішній край: темна риска згори, світла — знизу.
    val edgeW = 1.dp.toPx()
    drawPath(shape, Br.verticalGradient(0f to deep.copy(alpha = 0.55f * a), 0.5f to T, 1f to shine.copy(alpha = 0.6f * a)), style = androidx.compose.ui.graphics.drawscope.Stroke(edgeW))
    translate(top = down) { scale(s, s) { content() } }
    clipPath(facePath) {
        // Тінь від верхнього краю гнізда на клавішу.
        val edge = minOf(face.height * 0.3f, 9.dp.toPx())
        drawRect(Br.verticalGradient(0f to B.copy(alpha = (if (p.light) 0.30f else 0.55f) * a), 1f to T, startY = face.top, endY = face.top + edge))
        // У глибині менше світла: краї клавіші ледь темнішають (центр — чистий).
        val cx = face.left + face.width / 2
        val cy = face.top + face.height / 2
        val rr = maxOf(face.width, face.height) * 0.75f
        drawRect(Br.radialGradient(0.55f to T, 1f to B.copy(alpha = (if (p.light) 0.10f else 0.22f) * a), center = androidx.compose.ui.geometry.Offset(cx, cy), radius = rr))
    }
    // Відблиск на нижній губі гнізда — вузький, по центру.
    clipPath(gap) {
        val lip = 1.4.dp.toPx()
        drawLine(
            Br.horizontalGradient(0f to T, 0.5f to shine.copy(alpha = 0.95f * a), 1f to T, startX = r * 0.5f, endX = size.width - r * 0.5f),
            androidx.compose.ui.geometry.Offset(r * 0.5f, size.height - lip),
            androidx.compose.ui.geometry.Offset(size.width - r * 0.5f, size.height - lip),
            strokeWidth = lip,
        )
    }
}

/** За скільки світло розпливається від пальця до країв (однаково для короткого й довгого дотику). */
private const val SPREAD_MS = 340

/** Те саме для інею (Northern): тане трохи повільніше, щоб відлигу було видно. */
private const val MELT_MS = 460

/** Скільки клавіша (Chronicle) щонайменше лишається втиснутою. */
private const val KEY_HOLD_MS = 110

/** Скільки рядок чекає, перш ніж відповісти (понад 100 мс самого Compose): за цей час гортання вже почалось. */
private const val ROW_WAIT_MS = 90L

/** Найбільша менша сторона, на якій ще малюється натискання (більше — це вже не кнопка). */
private val MAX_PRESS_SIDE = 260.dp
