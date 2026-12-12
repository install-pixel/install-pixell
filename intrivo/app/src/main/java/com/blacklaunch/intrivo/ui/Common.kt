package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import java.text.DecimalFormatSymbols

/** Кома чи крапка — як заведено в мові телефону (у нас: uk, pl — кома; en — крапка). */
fun decimalComma(): Boolean = DecimalFormatSymbols.getInstance().decimalSeparator == ','

/** Кружечок: порожній або з галочкою (рядок прийнято). */
@Composable
internal fun CheckCircle(on: Boolean) {
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .pencilFrame(13.dp, seed = 31, alpha = if (on) 0.9f else 0.45f, ink = if (on) SelectedInk else SheetInk),
        contentAlignment = Alignment.Center,
    ) {
        if (on) GlyphIcon(Glyph.Save, null, tint = SelectedInk, size = 16.dp)
    }
}
