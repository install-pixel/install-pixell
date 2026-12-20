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

/** Природна світла палітра: кремовий фон, шавлія й м'ята, мед, корал. */
object Palette {
    val Cream = Color(0xFFFBF7EE)
    val Card = Color(0xFFFFFFFF)
    val CardSoft = Color(0xFFF4EFE3)
    val Line = Color(0xFFE9E2D2)
    val Ink = Color(0xFF26352C)
    val InkSoft = Color(0xFF5E6E63)
    val Muted = Color(0xFF94A096)

    val Sage = Color(0xFF6E9F7B)
    val SageDeep = Color(0xFF3F7352)
    val Mint = Color(0xFFBFE6D0)
    val MintSoft = Color(0xFFE3F3E8)
    val Honey = Color(0xFFEDB54A)
    val HoneySoft = Color(0xFFFBEBC6)
    val Coral = Color(0xFFE9765F)
    val CoralSoft = Color(0xFFFADCD4)
    val Neutral = Color(0xFF8EA5C4)

    val Protein = Color(0xFF7FA6D8)
    val Fat = Color(0xFFEDB54A)
    val Carbs = Color(0xFF8CC49A)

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
    val radius = 20.dp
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
