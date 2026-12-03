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
    /** «Аркуш»: тло — фото справжнього паперу (чорного чи старої карти), рядки списку прозорі над ним. */
    val paper: Boolean = false,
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
        switchOn = Brush.verticalGradient(0f to Color(0xFF9CC0F5), 1f to Color(0xFF6E97D8)),
    )

    /** «Аркуш · Graphite»: білий олівець на чорному зім'ятому папері (фото справжнього паперу, як у клавіатурі). */
    val SheetDark = GlassDark.copy(page = Color(0xFF0D0D0C), dialog = Color(0xFF151513), paper = true, secondary = Color(0xFF8F8C86))

    /** «Аркуш · Parchment»: графітовий олівець на старій карті з плямами (фото паперу, як у клавіатурі). */
    val SheetLight = AppPalette(
        page = Color(0xFFC9A877), text = Color(0xFF2E241A), secondary = Color(0xFF6E5A40), accent = Color(0xFF5E4A32),
        confirm = Color(0xFF2F5B8C), danger = Color(0xFFB03A2E), ink = Color(0xFF3A3128), selectedInk = Color(0xFF1F1A14),
        dialog = Color(0xFFD9BF8F),
        surface = Brush.verticalGradient(0f to Color(0xFFF4EBD6), 1f to Color(0xFFEADFC6)),
        glint = Brush.verticalGradient(0f to Color(0x663A3128), 1f to Color(0x333A3128)),
        glintBright = Brush.verticalGradient(0f to Color(0xCC3A3128), 1f to Color(0x993A3128)),
        knob = Brush.radialGradient(listOf(Color(0xFFF8F1E2), Color(0xFFE4D6BA))),
        fieldFill = Color(0x0A3A3128), fieldFillFocused = Color(0x143A3128), fieldRim = Color(0x553A3128), fieldRimFocused = Color(0xAA3A3128),
        sheen = Color(0x00FFFFFF), light = true, paper = true,
    )

    /** «Chronicle · Noir»: стара друкарська машинка — слонова кістка на графіті, латунь для вибраного. */
    val TypewriterDark = AppPalette(
        page = Color(0xFF0E0D0B), text = Color(0xFFE9DFC6), secondary = Color(0xFF9A907C), accent = Color(0xFFC8B48A),
        confirm = Color(0xFFD9BE7E), danger = Color(0xFFEF8A80), ink = Color(0xFFE9DFC6), selectedInk = Color(0xFFC8B48A),
        dialog = Color(0xFF15130F),
        surface = Brush.verticalGradient(0f to Color(0xFF221F19), 0.5f to Color(0xFF15130F), 1f to Color(0xFF0E0D0B)),
        glint = Brush.verticalGradient(0f to Color(0xFFF4F1E8), 0.5f to Color(0xFF3A362F), 1f to Color(0xFFBDB7A8)),
        glintBright = Brush.verticalGradient(0f to Color(0xFFE2CF9F), 0.4f to Color(0xFFC8B48A), 1f to Color(0xFF8C7A52)),
        knob = Brush.radialGradient(listOf(Color(0xFF3A352B), Color(0xFF12100D))),
        fieldFill = Color(0x0AE9DFC6), fieldFillFocused = Color(0x12E9DFC6), fieldRim = Color(0x40E9DFC6), fieldRimFocused = Color(0x99C8B48A),
        sheen = Color(0x18FFF4DC),
        switchOn = Brush.verticalGradient(0f to Color(0xFFEBD9A6), 0.5f to Color(0xFFB09659), 1f to Color(0xFF6E5A30)),
        knobOn = Brush.radialGradient(listOf(Color(0xFF3A352B), Color(0xFF0B0A09))),
    )

    /** «Chronicle · Ivory»: та сама машинка у світлих тонах — молочна емаль у бронзі, коричневі літери. */
    val TypewriterLight = AppPalette(
        page = Color(0xFFE9DCC4), text = Color(0xFF4A3220), secondary = Color(0xFF8C7354), accent = Color(0xFF9A6B35),
        confirm = Color(0xFF7A4A1C), danger = Color(0xFFB03A2E), ink = Color(0xFF4A3220), selectedInk = Color(0xFF7A4A1C),
        dialog = Color(0xFFF3EAD9),
        surface = Brush.verticalGradient(0f to Color(0xFFFBF6EC), 0.5f to Color(0xFFF3EAD9), 1f to Color(0xFFE9DCC4)),
        glint = Brush.verticalGradient(0f to Color(0xFFF3DDB2), 0.5f to Color(0xFF6E4C26), 1f to Color(0xFFC9A26A)),
        glintBright = Brush.verticalGradient(0f to Color(0xFFC08A48), 0.4f to Color(0xFF9A6B35), 1f to Color(0xFF6E4A22)),
        knob = Brush.radialGradient(listOf(Color(0xFFFBF6EC), Color(0xFFE4D2B0))),
        fieldFill = Color(0x0A4A3220), fieldFillFocused = Color(0x144A3220), fieldRim = Color(0x504A3220), fieldRimFocused = Color(0xAA9A6B35),
        sheen = Color(0x66FFFFFF), light = true, shadow = Color(0x1A4A3220),
        switchOn = Brush.verticalGradient(0f to Color(0xFFF7E3BC), 0.5f to Color(0xFFD8B47C), 1f to Color(0xFF8A5E2C)),
        knobOn = Brush.radialGradient(listOf(Color(0xFFFFFBF2), Color(0xFFE8D9BC))),
    )

    fun of(mode: com.blacklaunch.qrcodes.ui.ThemeMode): AppPalette = when (mode) {
        com.blacklaunch.qrcodes.ui.ThemeMode.MIDNIGHT -> GlassDark
        com.blacklaunch.qrcodes.ui.ThemeMode.NORTHERN -> GlassLight
        com.blacklaunch.qrcodes.ui.ThemeMode.GRAPHITE -> SheetDark
        com.blacklaunch.qrcodes.ui.ThemeMode.PARCHMENT -> SheetLight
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

/**
 * Тло сторінки (чи вікна, [card]) поточної теми: колір, а в «Аркуші» — фото справжнього паперу (чорний зім'ятий
 * чи стара карта), розтягнуте на всю площу (як у клавіатурі).
 */
@Composable
fun androidx.compose.ui.Modifier.pageBackground(card: Boolean = false): androidx.compose.ui.Modifier {
    val p = Oled.palette
    val color = if (card) p.dialog else p.page
    if (!p.paper) return this.then(androidx.compose.ui.Modifier.background(color))
    // Один папір скрізь: і сторінка, і вікна — з того самого аркуша (не «інші листи» всередині).
    val res = if (p.light) com.blacklaunch.qrcodes.R.drawable.sheet_page_light else com.blacklaunch.qrcodes.R.drawable.sheet_keys_dark
    val img = androidx.compose.ui.graphics.ImageBitmap.imageResource(res)
    return this.then(
        androidx.compose.ui.Modifier.background(color).drawWithCache {
            val s = maxOf(size.width / img.width, size.height / img.height)
            val dw = (img.width * s).toInt()
            val dh = (img.height * s).toInt()
            val dx = ((size.width - dw) / 2).toInt()
            val dy = ((size.height - dh) / 2).toInt()
            onDrawBehind {
                drawImage(img, dstOffset = androidx.compose.ui.unit.IntOffset(dx, dy), dstSize = androidx.compose.ui.unit.IntSize(dw, dh), filterQuality = androidx.compose.ui.graphics.FilterQuality.Low)
            }
        },
    )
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
