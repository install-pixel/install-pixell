package com.blacklaunch.qrcodes.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.ui.theme.Feel
import com.blacklaunch.qrcodes.ui.theme.Oled
import kotlinx.coroutines.delay

/**
 * Штамп «ЗБЕРЕЖЕНО» — маленька радість досьє (THEMES.md 15.8): коли код збережено в темі Chronicle, на мить, як
 * у справі агента, з глухим ударом опускається чорнильний штамп і тихо тане. [hit] — лічильник збережень (новий — штамп).
 * В інших темах — нічого (там своє сповіщення вгорі).
 */
@Composable
fun SavedStamp(hit: Int) {
    if (hit == 0 || Oled.palette.feel != Feel.KEY) return
    val k = remember(hit) { Animatable(0f) }
    val fade = remember(hit) { Animatable(1f) }
    LaunchedEffect(hit) {
        // Удар: штамп падає згори (більший), коротко й важко.
        k.animateTo(1f, tween(STAMP_DOWN_MS, easing = FastOutSlowInEasing))
        delay(STAMP_HOLD_MS)
        fade.animateTo(0f, tween(STAMP_FADE_MS))
    }
    // Чорнило: темно-червоне на світлому архіві, вицвіле червоне — на нічному.
    val ink = if (Oled.palette.light) Color(0xFF9E2B1F) else Color(0xFFD0574A)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .graphicsLayer {
                    val s = 1.5f - 0.5f * k.value
                    scaleX = s
                    scaleY = s
                    rotationZ = -9f
                    alpha = k.value * fade.value * 0.85f
                }
                .border(3.dp, ink, RoundedCornerShape(6.dp))
                .padding(horizontal = 18.dp, vertical = 6.dp),
        ) {
            Text(
                stringResource(R.string.stamp_saved),
                color = ink,
                fontSize = 30.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 4.sp,
            )
        }
    }
}

private const val STAMP_DOWN_MS = 160
private const val STAMP_HOLD_MS = 650L
private const val STAMP_FADE_MS = 450
