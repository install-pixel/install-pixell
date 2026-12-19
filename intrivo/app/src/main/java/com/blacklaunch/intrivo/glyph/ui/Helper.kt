package com.blacklaunch.intrivo.glyph.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.ui.theme.Oled

/**
 * Помічниця (HELPER.md з гілки лаунчера): від першої особи, жіночий рід — лише коли діє сама («підняла нагору»), пояснює,
 * що не вийшло («не знайшла»), або підказує. Дію, яку натиснула людина, підтверджує без «хто»: «Видалено», «Скопійовано».
 * [on] — підказки «що далі» під кодом і знайомство при першому запуску (вимикаються в Налаштуваннях);
 * повідомлення про дії людини — завжди.
 */
object Helper {
    /** Підказки — за перемикачем Intrivo (у Glyph свого нема, з 0.9.9). */
    var on: Boolean
        get() = com.blacklaunch.intrivo.ui.Helper.on
        set(value) { com.blacklaunch.intrivo.ui.Helper.on = value }
    /** Тур Glyph усередині Intrivo не показуємо. */
    var tourShown by mutableStateOf(true)
}

/** Одна підказка «що робити далі» — кружечок «?» і сірий текст; зміна тексту — плавно. */
@Composable
fun HelperTip(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
        Text("?", color = Oled.TextPrimary, fontSize = 13.sp, modifier = Modifier.pencilFrame(9.dp, seed = 23, alpha = 0.6f).padding(horizontal = 6.dp))
        Spacer(Modifier.width(8.dp))
        AnimatedContent(text, transitionSpec = { fadeIn(tween(OPEN_MS)) togetherWith fadeOut(tween(CLOSE_MS)) }, label = "tip", modifier = Modifier.weight(1f)) { t ->
            Text(t, color = Oled.TextSecondary, fontSize = 13.sp)
        }
    }
}
