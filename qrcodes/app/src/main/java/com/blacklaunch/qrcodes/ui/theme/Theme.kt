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
    /** Тло — фото пергаменту (світлий «Аркуш»). */
    val parchment: Boolean = false,
)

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
    )

    /** «Скло · Northern»: молочне скло — білі скляні поверхні з м'якою тінню на блідому склі, графітові літери. */
    val GlassLight = AppPalette(
        page = Color(0xFFE6E9ED), text = Color(0xFF1D2127), secondary = Color(0xFF6B717A), accent = Color(0xFF5F6670),
        confirm = Color(0xFF2B63C6), danger = Color(0xFFC0392B), ink = Color(0xFF1D2127), selectedInk = Color(0xFF0B0E12),
        dialog = Color(0xFFF2F4F6),
        surface = Brush.verticalGradient(0f to Color(0xFFFFFFFF), 0.45f to Color(0xFFF5F6F8), 1f to Color(0xFFEAEDF0)),
        glint = Brush.verticalGradient(0f to Color(0xFFFFFFFF), 0.3f to Color(0xFFD5DAE0), 1f to Color(0xFFAEB5BF)),
        glintBright = Brush.verticalGradient(0f to Color(0xFF9CC0F5), 0.3f to Color(0xFF6E97D8), 1f to Color(0xFF5B82C2)),
        knob = Brush.radialGradient(listOf(Color(0xFFFFFFFF), Color(0xFFDDE6F3))),
        fieldFill = Color(0x0A1D2127), fieldFillFocused = Color(0x121D2127), fieldRim = Color(0x381D2127), fieldRimFocused = Color(0x991D2127),
        sheen = Color(0x80FFFFFF), light = true, shadow = Color(0x14202A36),
    )

    /** «Аркуш · Graphite»: білий олівець на чорному папері. */
    val SheetDark = GlassDark

    /** «Аркуш · Parchment»: графітовий олівець на старому пергаменті (фото паперу, як у клавіатурі). */
    val SheetLight = AppPalette(
        page = Color(0xFFCBC1AE), text = Color(0xFF3A3128), secondary = Color(0xFF7D6E58), accent = Color(0xFF6B5A44),
        confirm = Color(0xFF2F5B8C), danger = Color(0xFFB03A2E), ink = Color(0xFF3A3128), selectedInk = Color(0xFF1F1A14),
        dialog = Color(0xFFE9DECA),
        surface = Brush.verticalGradient(0f to Color(0xFFF4EBD6), 1f to Color(0xFFEADFC6)),
        glint = Brush.verticalGradient(0f to Color(0x663A3128), 1f to Color(0x333A3128)),
        glintBright = Brush.verticalGradient(0f to Color(0xCC3A3128), 1f to Color(0x993A3128)),
        knob = Brush.radialGradient(listOf(Color(0xFFF8F1E2), Color(0xFFE4D6BA))),
        fieldFill = Color(0x0A3A3128), fieldFillFocused = Color(0x143A3128), fieldRim = Color(0x553A3128), fieldRimFocused = Color(0xAA3A3128),
        sheen = Color(0x00FFFFFF), light = true, parchment = true,
    )

    fun of(glass: Boolean, light: Boolean): AppPalette = when {
        glass && light -> GlassLight
        glass -> GlassDark
        light -> SheetLight
        else -> SheetDark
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
}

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
    MaterialTheme(colorScheme = colors, content = content)
}
