package com.blacklaunch.calories.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.calories.domain.Health
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space
import java.text.NumberFormat
import kotlin.math.roundToInt

// ---------- Спільні переходи (shared elements) ----------

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalShared = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnim = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Елемент, що «перетікає» між екранами (кільце калорій тощо). */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.shared(key: String): Modifier {
    val s = LocalShared.current ?: return this
    val a = LocalAnim.current ?: return this
    return with(s) { this@shared.sharedBounds(rememberSharedContentState(key), a) }
}

// ---------- Числа ----------

private val nf: NumberFormat get() = NumberFormat.getIntegerInstance()

fun fmt(v: Double): String = nf.format(v.roundToInt())
fun fmt(v: Int): String = nf.format(v)

/** Грами: до 10 — з однією цифрою після коми. */
fun fmtG(v: Double): String = if (v < 10 && v > 0) String.format("%.1f", v) else fmt(v)

/** Плавно анімоване ціле число. */
@Composable
fun animatedInt(target: Double): Int {
    val v by animateFloatAsState(target.toFloat(), tween(450), label = "num")
    return v.roundToInt()
}

// ---------- Картки ----------

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    color: Color = Palette.Card,
    padding: Dp = Space.l,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .shadow(6.dp, RoundedCornerShape(Space.radius), ambientColor = Color(0x22745A2A), spotColor = Color(0x22745A2A))
            .clip(RoundedCornerShape(Space.radius))
            .background(color)
            .padding(padding),
        content = content,
    )
}

// ---------- Кільце й смуги ----------

@Composable
fun CalorieRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    stroke: Dp = 12.dp,
    track: Color = Palette.Line,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 60f), label = "ring")
    val c by animateColorAsState(color, tween(500), label = "ringc")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSizeCompat()) {
            val sw = stroke.toPx()
            val inset = sw / 2
            val arcSize = Size(size.width - sw, size.height - sw)
            drawArc(track, -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(sw))
            if (p > 0f) drawArc(c, -90f, 360f * p, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

private fun Modifier.matchParentSizeCompat() = this.fillMaxWidth().fillMaxHeight()

@Composable
fun ProgressLine(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 8.dp,
    track: Color = Palette.Line,
) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), spring(dampingRatio = 0.9f, stiffness = 80f), label = "bar")
    val c by animateColorAsState(color, tween(500), label = "barc")
    Canvas(modifier.fillMaxWidth().height(height)) {
        val r = size.height / 2
        drawRoundRect(track, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        if (p > 0f) {
            val w = (size.width * p).coerceAtLeast(size.height)
            drawRoundRect(c, size = Size(w, size.height), cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
        }
    }
}

// ---------- Картинки продуктів ----------

/** Кеш ілюстрацій з assets/food: при прокручуванні сітки не декодуємо щоразу; відсутні теж пам'ятаємо. */
private object FoodImages {
    private val cache = android.util.LruCache<String, Any>(160)
    private val none = Any()

    fun get(ctx: android.content.Context, key: String): androidx.compose.ui.graphics.ImageBitmap? {
        cache.get(key)?.let { return if (it === none) null else it as androidx.compose.ui.graphics.ImageBitmap }
        val b = runCatching {
            ctx.assets.open("food/$key.webp").use { android.graphics.BitmapFactory.decodeStream(it) }
        }.getOrNull()?.asImageBitmap()
        cache.put(key, b ?: none)
        return b
    }
}

/**
 * Картинка продукту: ілюстрація з assets/food/<key>.webp, якщо є,
 * інакше емодзі-заглушка на м'якому кружечку.
 */
@Composable
fun FoodImage(imageKey: String?, emoji: String, size: Dp, modifier: Modifier = Modifier, background: Color = Palette.CardSoft) {
    val ctx = LocalContext.current
    val bmp = remember(imageKey) { imageKey?.let { FoodImages.get(ctx, it) } }
    Box(
        modifier.size(size).clip(CircleShape).background(background),
        contentAlignment = Alignment.Center,
    ) {
        if (bmp != null) Image(bmp, null, Modifier.size(size * 0.86f))
        else Text(emoji, fontSize = (size.value * 0.5f).sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun HealthDot(h: Health, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    Box(modifier.size(size).clip(CircleShape).background(Palette.health(h)))
}

/** Попереджувальна позначка (дієта / небажане). */
@Composable
fun WarnBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(18.dp).clip(CircleShape).background(Palette.Honey),
        contentAlignment = Alignment.Center,
    ) { Text("!", color = Color.White, fontSize = 12.sp, style = MaterialTheme.typography.labelMedium) }
}

// ---------- Плитка продукту ----------

@Composable
fun FoodTile(
    name: String,
    imageKey: String?,
    emoji: String,
    caption: String,
    health: Health,
    warn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    image: @Composable (Modifier) -> Unit = { m -> FoodImage(imageKey, emoji, 64.dp, m) },
) {
    Column(
        modifier
            .shadow(4.dp, RoundedCornerShape(18.dp), ambientColor = Color(0x18745A2A), spotColor = Color(0x18745A2A))
            .clip(RoundedCornerShape(18.dp))
            .background(Palette.Card)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(top = Space.m, start = Space.s, end = Space.s, bottom = Space.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            image(Modifier)
            if (warn) WarnBadge(Modifier.align(Alignment.TopEnd))
        }
        Spacer(Modifier.height(Space.s))
        // Назва — рівно 2 рядки місця, щоб плитки однакової висоти.
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            minLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Space.xs))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HealthDot(health, size = 8.dp)
            Spacer(Modifier.width(Space.xs))
            Text(caption, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

// ---------- Вибір (чипи) ----------

@Composable
fun Chip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sub: String? = null,
) {
    val bg by animateColorAsState(if (selected) Palette.SageDeep else Palette.Card, tween(200), label = "chip")
    val fg by animateColorAsState(if (selected) Color.White else Palette.Ink, tween(200), label = "chipf")
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(BorderStroke(1.dp, if (selected) Color.Transparent else Palette.Line), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = Space.m, vertical = Space.s + 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg, maxLines = 1, textAlign = TextAlign.Center)
        if (sub != null) Text(sub, style = MaterialTheme.typography.labelSmall, color = fg.copy(alpha = 0.75f), maxLines = 1)
    }
}

// ---------- Поля вводу ----------

@Composable
fun Field(
    value: String,
    onValue: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    number: Boolean = false,
    suffix: String? = null,
    big: Boolean = false,
    error: Boolean = false,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
) {
    val style = if (big) MaterialTheme.typography.displayMedium else MaterialTheme.typography.titleMedium
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Card)
            .border(BorderStroke(if (error) 2.dp else 1.dp, if (error) Palette.Coral else Palette.Line), RoundedCornerShape(16.dp))
            .padding(horizontal = Space.l, vertical = if (big) Space.l else Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(Space.s))
        }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, style = style.copy(color = Palette.Muted), maxLines = 1)
            BasicTextField(
                value = value,
                onValueChange = { v ->
                    onValue(if (number) v.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.').take(7) else v)
                },
                singleLine = true,
                textStyle = style,
                cursorBrush = SolidColor(Palette.SageDeep),
                keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (suffix != null) {
            Spacer(Modifier.width(Space.s))
            Text(suffix, style = MaterialTheme.typography.bodyMedium.copy(color = Palette.InkSoft))
        }
        if (trailing != null) {
            Spacer(Modifier.width(Space.s))
            trailing()
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall.copy(color = Palette.InkSoft),
        modifier = modifier.padding(top = Space.l, bottom = Space.s),
    )
}

@Composable
fun Label(text: String, size: TextUnit = 13.sp, color: Color = Palette.InkSoft, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.labelMedium) {
    Text(text, style = style.copy(color = color, fontSize = size), modifier = modifier, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Поточний час, що оновлюється щохвилини (для привітань і «настрою дня»). */
@Composable
fun rememberNow(): java.time.LocalDateTime {
    var now by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(java.time.LocalDateTime.now()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000)
            now = java.time.LocalDateTime.now()
        }
    }
    return now
}
