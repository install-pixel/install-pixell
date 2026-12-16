package com.blacklaunch.intrivo.tally.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.ui.theme.Oled

/**
 * Помічниця (HELPER.md з гілки лаунчера, як в EdgeGlyph та INTAKE): про своє говорить від першої особи, жіночий рід —
 * «не знайшла», «зроблю я»; про дії користувача — безособово («Видалено», «Скопійовано»). [on] — підказки «що далі» над табло й під полями палет і знайомство (вимикаються в Налаштуваннях);
 * повідомлення про дії — завжди.
 */
object Helper {
    var on by mutableStateOf(true)
    var tourShown by mutableStateOf(false)
}

/**
 * Одна підказка «що робити далі» — кружечок «?» і сірий текст; зміна тексту — плавно. [ink] — колір тексту.
 * [reserve] — усі тексти, що можуть стати на це місце: місце береться під найдовший, тож зміна підказки
 * (або її зникнення, [text] порожній) нічого на екрані не зсуває.
 */
@Composable
fun HelperTip(text: String, modifier: Modifier = Modifier, ink: Color = Oled.TextSecondary, reserve: List<String> = emptyList()) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Top) {
        Text(
            "?", color = Oled.TextPrimary, fontSize = 13.sp,
            modifier = Modifier.alpha(if (text.isEmpty()) 0f else 1f).pencilFrame(9.dp, seed = 23, alpha = 0.6f).padding(horizontal = 6.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            reserve.forEach { Text(it, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.alpha(0f)) }
            AnimatedContent(text, transitionSpec = { (fadeIn(tween(OPEN_MS)) togetherWith fadeOut(tween(CLOSE_MS))).using(null) }, label = "tip") { t ->
                Text(t, color = ink, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
    }
}
