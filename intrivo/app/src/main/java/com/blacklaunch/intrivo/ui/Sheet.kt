package com.blacklaunch.intrivo.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/*
 * Оформлення тем: рамки й плашки ([pencilFrame]), край картки під кодом, контури. Колекції — Poise (далека північ:
 * Midnight — полярна ніч, Northern — морозний ранок) і Chronicle (таємний архів: Noir, Ivory — металеві клавіші).
 */

/** Чотири теми: дві колекції, у кожній — темна й світла. */
enum class ThemeMode(val light: Boolean, val typewriter: Boolean = false) {
    MIDNIGHT(light = false),
    NORTHERN(light = true),
    NOIR(light = false, typewriter = true),
    IVORY(light = true, typewriter = true),
}

object AppStyle {
    var mode by mutableStateOf(ThemeMode.MIDNIGHT)

    /** Рамки й значки — склом (і друкарська машинка — рівними лініями), інакше — олівцем. */

    /** Світлий тон теми. */
    val light: Boolean get() = mode.light

    /** Друкарська машинка: шрифт Cousine. */
    val typewriter: Boolean get() = mode.typewriter
}

/** Шрифт «Скла» — Exo 2 (OFL, вбудований): чіткий, трохи технічний, з повною кирилицею. */
val GlassFont = FontFamily(
    Font(R.font.exo2_extralight, FontWeight.ExtraLight),
    Font(R.font.exo2_extralight, FontWeight.Thin),
    Font(R.font.exo2_light, FontWeight.Light),
    Font(R.font.exo2_regular, FontWeight.Normal),
    Font(R.font.exo2_medium, FontWeight.Medium),
    Font(R.font.exo2_semibold, FontWeight.SemiBold),
    Font(R.font.exo2_bold, FontWeight.Bold),
    Font(R.font.exo2_bold, FontWeight.ExtraBold),
    Font(R.font.exo2_bold, FontWeight.Black),
)

/** Шрифт друкарської машинки — Cousine (Apache 2.0, вбудований): моноширинний, як Courier, з кирилицею. */
val TypewriterFont = FontFamily(
    Font(R.font.cousine_regular, FontWeight.Normal),
    Font(R.font.cousine_regular, FontWeight.Light),
    Font(R.font.cousine_regular, FontWeight.Medium),
    Font(R.font.cousine_bold, FontWeight.SemiBold),
    Font(R.font.cousine_bold, FontWeight.Bold),
)

/** Шрифт тем «рівних ліній»: Exo 2 у склі, Cousine у друкарській машинці. */
val UiFont: FontFamily get() = if (AppStyle.typewriter) TypewriterFont else GlassFont

/** Шрифт теми для всього тексту програми. */
@Composable
fun SheetTheme(content: @Composable () -> Unit) {
    val font = TextStyle(fontFamily = UiFont)
    val typography = MaterialTheme.typography.withFont(font)
    // Підсвітку натискання теми (SoftPress) беремо ДО MaterialTheme: усередині нього LocalIndication — уже стандартна
    // «хвиля» Android, і раніше саме вона тихо підміняла натискання тем по всій програмі.
    val themePress = androidx.compose.foundation.LocalIndication.current
    MaterialTheme(colorScheme = MaterialTheme.colorScheme, typography = typography) {
        CompositionLocalProvider(
            androidx.compose.foundation.LocalIndication provides themePress,
            // Рядок — пропорційно розміру шрифту (1,3), а не сталі 24 sp від bodyLarge: інакше дрібні пояснення
            // (13 sp) стоять удвічі розріджено, а великі числа — тісно. Переноси — лише між словами, рівними рядками.
            LocalTextStyle provides LocalTextStyle.current.merge(font).copy(
                lineHeight = 1.3.em,
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
                ),
                lineBreak = androidx.compose.ui.text.style.LineBreak.Paragraph,
                hyphens = androidx.compose.ui.text.style.Hyphens.None,
            ),
            content = content,
        )
    }
}

internal val SheetInk: Color get() = Oled.palette.ink

/**
 * «Вибране» для [pencilFrame]: у «Склі» — яскравий кант, в «Аркуші» — яскравіша й товща лінія олівця.
 * (Вибраний варіант позначається кантом і галочкою, а не кольором — THEMES.md, розділ 2.)
 */
internal val SelectedInk: Color get() = Oled.palette.selectedInk

/** Усі стилі тексту теми — тим самим шрифтом. */
private fun Typography.withFont(font: TextStyle) = Typography(
    displayLarge = displayLarge.merge(font), displayMedium = displayMedium.merge(font), displaySmall = displaySmall.merge(font),
    headlineLarge = headlineLarge.merge(font), headlineMedium = headlineMedium.merge(font), headlineSmall = headlineSmall.merge(font),
    titleLarge = titleLarge.merge(font), titleMedium = titleMedium.merge(font), titleSmall = titleSmall.merge(font),
    bodyLarge = bodyLarge.merge(font), bodyMedium = bodyMedium.merge(font), bodySmall = bodySmall.merge(font),
    labelLarge = labelLarge.merge(font), labelMedium = labelMedium.merge(font), labelSmall = labelSmall.merge(font),
)

/**
 * Рамка плашки. «Аркуш»: заокруглений прямокутник двома штрихами олівцем, сторони ледь хвилясті (кожна рамка —
 * трохи інакша, за [seed]). «Скло»: темне скло з градієнтом і тонким відблиском; кольорова рамка ([ink] — синій
 * «вибрано», червоний «видалити») — тонкою кольоровою гранню. [alpha] — наскільки помітно (неактивне — блідіше).
 */
fun Modifier.pencilFrame(radius: Dp = 14.dp, seed: Int = 0, alpha: Float = 0.8f, width: Dp = 2.2.dp, ink: Color = SheetInk, frost: Float = 1f): Modifier =
    drawWithCache {
        val r = radius.toPx().coerceAtMost(size.minDimension / 2)
        if (AppStyle.typewriter) {
            // Друкарська машинка: плашка з металевим обідком (вибране — латунь), як клавіші в клавіатурі.
            val painter = TypewriterPlate.of(density, AppStyle.light)
            val chosen = ink == SelectedInk
            val rect = android.graphics.RectF(0f, 0f, size.width, size.height)
            val faint = alpha < 0.5f
            onDrawBehind {
                drawIntoCanvas { c ->
                    val nc = c.nativeCanvas
                    // Неактивне — трохи тьмяніше (як і в інших стилях).
                    if (faint) nc.saveLayerAlpha(rect, 170)
                    painter.draw(nc, rect, r, chosen, seed)
                    if (faint) nc.restore()
                }
            }
        } else run {
            val strength = (alpha / 0.8f).coerceIn(0.3f, 1f)
            val selected = ink == SelectedInk
            val edge: Brush = when {
                selected -> Oled.GlintBright
                ink == SheetInk -> Oled.Glint
                else -> SolidColor(ink.copy(alpha = 0.55f * strength))
            }
            val stroke = Stroke(1.dp.toPx())
            // Відблиск: м'яке світло вгорі всередині, до половини висоти (не більше 120 dp).
            val sheenH = (size.height * 0.5f).coerceAtMost(120.dp.toPx())
            val sheen = Brush.verticalGradient(0f to Oled.palette.sheen, 1f to Color.Transparent, startY = 0f, endY = sheenH)
            val shadow = Oled.palette.shadow
            onDrawBehind {
                // Молочне скло — з м'якою тінню, щоб відділялося від блідого тла.
                if (shadow.alpha > 0f && frost >= 1f) {
                    drawRoundRect(shadow, Offset(0f, 1.dp.toPx()), size, CornerRadius(r), alpha = strength)
                    drawRoundRect(shadow, Offset(0f, 2.dp.toPx()), size, CornerRadius(r), alpha = strength)
                }
                drawRoundRect(Oled.Surface, cornerRadius = CornerRadius(r), alpha = strength * frost)
                // На всю форму: нижче sheenH градієнт уже прозорий. Окремий низький прямокутник із тим самим радіусом
                // виходив за межі круглих кнопок («привид» над ними).
                drawRoundRect(sheen, cornerRadius = CornerRadius(r), alpha = strength)
                drawRoundRect(edge, cornerRadius = CornerRadius(r), style = stroke, alpha = if (selected) 1f else strength)
            }
        }
    }

/**
 * Край білої картки під кодом: обвідка лягає саме на край папірця (без проміжного шару між рамкою й білим) —
 * олівцем у «Аркуші», рівною тонкою лінією в інших стилях. Ставити перед `clip(...).background(QrPaper)`.
 */
fun Modifier.cardEdge(radius: Dp, seed: Int = 0): Modifier = drawWithCache {
    val r = radius.toPx().coerceAtMost(size.minDimension / 2)
    if (AppStyle.typewriter) {
        // Машинка: металевий обідок (нікель / бронза) просто по краю папірця.
        val w = 3.dp.toPx()
        val rim = Oled.Glint
        onDrawWithContent {
            drawContent()
            drawRoundRect(rim, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(maxOf(0f, r - w / 2)), style = Stroke(w))
        }
    } else run {
        val w = 1.4.dp.toPx()
        val rim = Oled.TextSecondary.copy(alpha = 0.7f)
        onDrawWithContent {
            drawContent()
            drawRoundRect(rim, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(maxOf(0f, r - w / 2)), style = Stroke(w))
        }
    }
}

/**
 * Контур без тла (рамки на фото, вибраний елемент наклейки, видошукач): олівцем або рівною скляною лінією.
 * [topLeft], [size] — у px.
 */
internal fun DrawScope.outline(topLeft: Offset, size: Size, radius: Float, seed: Int, color: Color, width: Float) {
    run {
        drawRoundRect(color, topLeft, size, CornerRadius(radius), style = Stroke(width * 0.6f))
    }
}

/**
 * Контур «від руки» навколо заокругленого прямокутника (коло — коли радіус ≥ половини сторони): одна плавна лінія
 * з повільним тремтінням, що починається в іншому місці для кожного [seed] і трохи заходить за початок — як коли
 * малюєш рамку олівцем одним рухом.
 */
internal fun pencilLoop(size: Size, radius: Float, seed: Int, wobble: Float): List<Offset> {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return emptyList()
    val r = radius.coerceAtMost(minOf(w, h) / 2f).coerceAtLeast(0.5f)
    val straightW = w - 2 * r
    val straightH = h - 2 * r
    val arc = (Math.PI / 2 * r).toFloat()
    val perimeter = 2 * straightW + 2 * straightH + 4 * arc
    // Точка на контурі за відстанню від верхнього лівого кінця верхньої сторони (за годинниковою стрілкою).
    fun point(d0: Float): Offset {
        var d = ((d0 % perimeter) + perimeter) % perimeter
        fun corner(cx: Float, cy: Float, from: Double): Offset {
            val a = from + d / r
            return Offset(cx + r * cos(a).toFloat(), cy + r * sin(a).toFloat())
        }
        if (d < straightW) return Offset(r + d, 0f)
        d -= straightW
        if (d < arc) return corner(w - r, r, -Math.PI / 2)
        d -= arc
        if (d < straightH) return Offset(w, r + d)
        d -= straightH
        if (d < arc) return corner(w - r, h - r, 0.0)
        d -= arc
        if (d < straightW) return Offset(w - r - d, h)
        d -= straightW
        if (d < arc) return corner(r, h - r, Math.PI / 2)
        d -= arc
        if (d < straightH) return Offset(0f, h - r - d)
        d -= straightH
        return corner(r, r, Math.PI)
    }
    val random = Random(seed)
    val start = random.nextFloat() * perimeter
    val overlap = perimeter * (0.05f + random.nextFloat() * 0.04f)
    val p1 = random.nextFloat() * 6.28f
    val p2 = random.nextFloat() * 6.28f
    // Повільні хвилі (2–3 на весь контур); на малих фігурах — слабші, щоб коло не ставало кутастим.
    val f1 = 2 * 6.2832f / perimeter
    val f2 = 3 * 6.2832f / perimeter
    val wob = wobble * (0.45f + perimeter / 2500f).coerceAtMost(1f)
    val total = perimeter + overlap
    val steps = (total / 4f).toInt().coerceIn(48, 600)
    val centre = Offset(w / 2, h / 2)
    return List(steps + 1) { i ->
        val t = i / steps.toFloat()
        val d = start + total * t
        val base = point(d)
        // Тремтіння — від центру назовні/всередину. Лінія починається трохи всередині, а закінчується, заходячи
        // за початок назовні, — видно, де олівець замкнув рамку.
        val head = ((0.1f - t) / 0.1f).coerceAtLeast(0f)
        val tail = ((t - 0.9f) / 0.1f).coerceAtLeast(0f)
        val drift = wob * (0.65f * sin(d * f1 + p1) + 0.35f * sin(d * f2 + p2)) + wob * 1.6f * tail * tail - wob * 1.2f * head * head
        val dir = (base - centre).let { v -> val len = v.getDistance().coerceAtLeast(1f); Offset(v.x / len, v.y / len) }
        base + dir * drift
    }
}

/**
 * Лінія олівця вздовж [points] завтовшки [width] — посередині повна, до кінців тоншає й загострюється
 * (як справжній штрих: олівець торкається паперу й відривається від нього).
 */
internal fun taperedPath(points: List<Offset>, width: Float): Path {
    val path = Path()
    val n = points.size
    if (n < 2) return path
    val left = ArrayList<Offset>(n)
    val right = ArrayList<Offset>(n)
    for (i in 0 until n) {
        val a = points[maxOf(0, i - 1)]
        val b = points[minOf(n - 1, i + 1)]
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = kotlin.math.hypot(dx, dy).coerceAtLeast(0.001f)
        val t = i / (n - 1f)
        val taper = minOf(1f, t / 0.1f, (1f - t) / 0.14f).coerceAtLeast(0.04f).pow(0.8f)
        val half = width * taper / 2f
        val normal = Offset(-dy / len * half, dx / len * half)
        left += points[i] + normal
        right += points[i] - normal
    }
    path.moveTo(left[0].x, left[0].y)
    for (i in 1 until n) path.lineTo(left[i].x, left[i].y)
    for (i in n - 1 downTo 0) path.lineTo(right[i].x, right[i].y)
    path.close()
    return path
}

/** Точки квадратичної кривої (для штрихів олівцем). */
internal fun quadPoints(from: Offset, control: Offset, to: Offset, steps: Int = 16): List<Offset> = List(steps + 1) { i ->
    val t = i / steps.toFloat()
    val u = 1 - t
    Offset(u * u * from.x + 2 * u * t * control.x + t * t * to.x, u * u * from.y + 2 * u * t * control.y + t * t * to.y)
}

/** Рівна тонка риска (підкреслення вибраного); [progress] < 1 — ще «пишеться» зліва направо. */
@Suppress("UNUSED_PARAMETER")
internal fun DrawScope.pencilStroke(y: Float, from: Float, to: Float, seed: Int, alpha: Float = 0.8f, ink: Color = SheetInk, progress: Float = 1f) {
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0.01f) return
    val a = from + 4.dp.toPx()
    val b = to - 4.dp.toPx()
    drawLine(ink.copy(alpha = alpha), Offset(a, y), Offset(a + (b - a) * p, y), 2.dp.toPx(), cap = StrokeCap.Round)
}


