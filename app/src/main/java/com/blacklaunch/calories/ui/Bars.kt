package com.blacklaunch.calories.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space

/** Дія в слоті панелі. */
data class SlotAction(
    val label: String,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/** Перемикач днів у заголовку. */
data class DayNav(val onPrev: () -> Unit, val onNext: (() -> Unit)?)

/**
 * Вміст спільних панелей. Кожен слот має фіксоване місце: якщо дії немає —
 * місце лишається порожнім, а не зсуває сусідів.
 */
data class Bars(
    val title: String = "",
    val dayNav: DayNav? = null,
    val back: (() -> Unit)? = null,
    val right: SlotAction? = null,
    val secondary: SlotAction? = null,
    val primary: SlotAction? = null,
    val primaryColor: Color = Palette.SageDeep,
)

class BarHost {
    var current: Any? by mutableStateOf(null)
    var bars: Bars by mutableStateOf(Bars())
}

val LocalBarHost = staticCompositionLocalOf { BarHost() }

/** Екран повідомляє, що показувати в панелях; враховується лише поточний (цільовий) екран. */
@Composable
fun ScreenBars(owner: Any, bars: Bars) {
    val host = LocalBarHost.current
    SideEffect { if (host.current == owner) host.bars = bars }
}

private val fade = fadeIn(tween(180)) togetherWith fadeOut(tween(120))

@Composable
fun TopBar(bars: Bars) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = Space.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Slot48(bars.back?.let { SlotAction("", Icons.AutoMirrored.Filled.ArrowBack, onClick = it) })
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            AnimatedContent(bars.title to bars.dayNav, transitionSpec = { fade }, label = "title") { (title, nav) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    if (nav != null) Slot48(SlotAction("", Icons.AutoMirrored.Filled.KeyboardArrowLeft, onClick = nav.onPrev), small = true)
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = if (nav != null) Modifier.width(140.dp) else Modifier,
                    )
                    if (nav != null) Slot48(nav.onNext?.let { SlotAction("", Icons.AutoMirrored.Filled.KeyboardArrowRight, onClick = it) }, small = true)
                }
            }
        }
        Slot48(bars.right)
    }
}

@Composable
private fun Slot48(action: SlotAction?, small: Boolean = false) {
    val size = if (small) 40.dp else 48.dp
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        if (action?.icon != null) {
            Box(
                Modifier
                    .size(size)
                    .clip(CircleShape)
                    .clickable(enabled = action.enabled, onClick = action.onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(action.icon, action.label, tint = Palette.Ink, modifier = Modifier.size(if (small) 22.dp else 24.dp))
            }
        }
    }
}

@Composable
fun BottomBar(bars: Bars) {
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = Space.screen, end = Space.screen, top = Space.s, bottom = Space.m)
            .height(56.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        // Слот другорядної дії — фіксована ширина.
        Box(Modifier.width(112.dp).fillMaxHeight56(), contentAlignment = Alignment.Center) {
            AnimatedContent(bars.secondary, transitionSpec = { fade }, label = "sec") { a ->
                if (a != null) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(28.dp))
                            .background(Palette.CardSoft)
                            .clickable(enabled = a.enabled, onClick = a.onClick)
                            .alpha(if (a.enabled) 1f else 0.4f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (a.icon != null) {
                                Icon(a.icon, null, tint = Palette.Ink, modifier = Modifier.size(20.dp))
                                if (a.label.isNotEmpty()) Spacer(Modifier.width(Space.xs))
                            }
                            if (a.label.isNotEmpty()) Text(a.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                        }
                    }
                } else Spacer(Modifier.fillMaxSize())
            }
        }
        // Головна кнопка — завжди тут.
        val color by animateColorAsState(
            if (bars.primary?.enabled == false) Palette.Muted else bars.primaryColor, tween(250), label = "pc",
        )
        Box(Modifier.weight(1f).fillMaxHeight56(), contentAlignment = Alignment.Center) {
            val p = bars.primary
            if (p != null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .shadow(10.dp, RoundedCornerShape(28.dp), ambientColor = color, spotColor = color)
                        .clip(RoundedCornerShape(28.dp))
                        .background(color)
                        .clickable(enabled = p.enabled, onClick = p.onClick),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(p.label to p.icon, transitionSpec = { fade }, label = "pl") { (label, icon) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (icon != null) {
                                Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(Space.s))
                            }
                            Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.fillMaxHeight56() = this.height(56.dp)
