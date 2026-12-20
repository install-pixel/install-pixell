package com.blacklaunch.calories.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.calories.R
import com.blacklaunch.calories.domain.Health

/** Тема «Соковитий»: теплий крем, соковита м'ята з глянцем, мед, корал. */
object Palette {
    val Cream = Color(0xFFFFF8EC)
    val Card = Color(0xFFFFFFFF)
    val CardSoft = Color(0xFFF5EEDF)
    val Line = Color(0xFFEFE7D6)
    val Ink = Color(0xFF1F2A24)
    val InkSoft = Color(0xFF5F6E64)
    val Muted = Color(0xFF9AA59C)

    val Sage = Color(0xFF2EC4A0)
    val SageDeep = Color(0xFF14A889)
    val Mint = Color(0xFFB4F2D8)
    val MintSoft = Color(0xFFE2FAEF)
    val Honey = Color(0xFFFFB84D)
    val HoneySoft = Color(0xFFFFEDC8)
    val Coral = Color(0xFFF2675A)
    val CoralSoft = Color(0xFFFFDCD4)
    val Neutral = Color(0xFF8E9EE8)
    val Water = Color(0xFF3FA9E6)
    val WaterTop = Color(0xFF7FD0F7)
    val WaterSoft = Color(0xFFDDF1FC)

    /** Головна кнопка: градієнт згори вниз + світлий кант (глянець). */
    val PrimaryTop = Color(0xFF43D9A0)
    val PrimaryBottom = Color(0xFF14A889)

    /** Помічниця. */
    val HelperTop = Color(0xFFFFD36E)
    val HelperBottom = Color(0xFFFF9F6B)

    val Protein = Color(0xFF3A6FB8)
    val Fat = Color(0xFFC98A00)
    val Carbs = Color(0xFF2E8A4E)

    /** Картка дня: три кольори градієнта і колір тексту на ній. */
    class Mood(val a: Color, val b: Color, val c: Color, val ink: Color)

    fun mood(m: com.blacklaunch.calories.domain.DayMood): Mood = when (m) {
        com.blacklaunch.calories.domain.DayMood.GOOD -> Mood(Color(0xFF8EF0A6), Color(0xFF3FD7B4), Color(0xFF22B8A8), Color(0xFF073B33))
        com.blacklaunch.calories.domain.DayMood.LOW -> Mood(Color(0xFFD6DEFF), Color(0xFFB3C0F7), Color(0xFF94A3EA), Color(0xFF1C2558))
        com.blacklaunch.calories.domain.DayMood.WARN -> Mood(Color(0xFFFFE491), Color(0xFFFFC560), Color(0xFFFFA24C), Color(0xFF4A2C00))
        com.blacklaunch.calories.domain.DayMood.OVER -> Mood(Color(0xFFFFB8A3), Color(0xFFFF8573), Color(0xFFF25C5C), Color(0xFF4A0F0A))
    }

    fun health(h: Health) = when (h) {
        Health.GREEN -> Sage
        Health.YELLOW -> Honey
        Health.RED -> Coral
    }

    /** Колір дня: 0 — зелений, 0,5 — медовий, 1 — корал (плавно). */
    fun dayColor(score: Float): Color = if (score < 0.5f) lerp(Color(0xFF79C08D), Honey, score * 2)
    else lerp(Honey, Coral, (score - 0.5f) * 2)

    /** Смуга калорій: зелена до 85 %, жовта до 100 %, червона понад (для набору — нейтральна). */
    fun calorieBar(ratio: Float, gain: Boolean): Color = when {
        ratio <= 0.85f -> Sage
        ratio <= 1.0f -> lerp(Sage, Honey, (ratio - 0.85f) / 0.15f)
        gain -> Neutral
        else -> lerp(Honey, Coral, ((ratio - 1f) / 0.1f).coerceIn(0f, 1f))
    }
}

/** Сітка відступів: усе кратне 4 dp. */
object Space {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val screen = 20.dp
    val radius = 22.dp
}

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
private fun nunito(w: Int) = Font(
    R.font.nunito, FontWeight(w),
    variationSettings = FontVariation.Settings(FontVariation.weight(w)),
)

val Nunito = FontFamily(nunito(400), nunito(500), nunito(600), nunito(700), nunito(800), nunito(900))

/** Цифри однакової ширини — щоб значення не «стрибали». */
const val TNUM = "tnum"

private val base = TextStyle(fontFamily = Nunito, color = Palette.Ink, fontFeatureSettings = TNUM)

val AppTypography = Typography(
    displayLarge = base.copy(fontSize = 40.sp, lineHeight = 44.sp, fontWeight = FontWeight.ExtraBold),
    displayMedium = base.copy(fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold),
    headlineMedium = base.copy(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold),
    headlineSmall = base.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    titleLarge = base.copy(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold),
    titleMedium = base.copy(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold),
    titleSmall = base.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
    bodyLarge = base.copy(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium),
    bodyMedium = base.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium),
    bodySmall = base.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Palette.InkSoft),
    labelLarge = base.copy(fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold),
    labelMedium = base.copy(fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
    labelSmall = base.copy(fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = Palette.InkSoft),
)

@Composable
fun CaloriesTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Palette.SageDeep,
            onPrimary = Color.White,
            primaryContainer = Palette.Mint,
            onPrimaryContainer = Palette.Ink,
            secondary = Palette.Sage,
            background = Palette.Cream,
            onBackground = Palette.Ink,
            surface = Palette.Cream,
            onSurface = Palette.Ink,
            surfaceVariant = Palette.CardSoft,
            onSurfaceVariant = Palette.InkSoft,
            surfaceContainer = Palette.Card,
            surfaceContainerHigh = Palette.Card,
            surfaceContainerLow = Palette.Card,
            outline = Palette.Line,
            outlineVariant = Palette.Line,
            error = Palette.Coral,
        ),
        typography = AppTypography,
        content = content,
    )
}
