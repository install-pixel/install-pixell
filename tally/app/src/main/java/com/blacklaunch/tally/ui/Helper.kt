package com.blacklaunch.tally.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.tally.ui.theme.Oled

/**
 * Помічниця (HELPER.md з гілки лаунчера, як в EdgeGlyph та INTAKE): програма говорить від першої особи, жіночий рід —
 * «порахувала», «скопіювала». [on] — підказки «що далі» над табло й під полями палет і знайомство (вимикаються в Налаштуваннях);
 * повідомлення про дії — завжди.
 */
object Helper {
    var on by mutableStateOf(true)
    var tourShown by mutableStateOf(false)
}

/** Одна підказка «що робити далі» — кружечок «?» і сірий текст; зміна тексту — плавно. [ink] — колір тексту. */
@Composable
fun HelperTip(text: String, modifier: Modifier = Modifier, ink: Color = Oled.TextSecondary) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
        Text("?", color = Oled.TextPrimary, fontSize = 13.sp, modifier = Modifier.pencilFrame(9.dp, seed = 23, alpha = 0.6f).padding(horizontal = 6.dp))
        Spacer(Modifier.width(8.dp))
        AnimatedContent(text, transitionSpec = { fadeIn(tween(OPEN_MS)) togetherWith fadeOut(tween(CLOSE_MS)) }, label = "tip", modifier = Modifier.weight(1f)) { t ->
            Text(t, color = ink, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}
