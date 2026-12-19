package com.blacklaunch.intrivo.glyph.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.glyph.qr.CodeKind
import com.blacklaunch.intrivo.glyph.qr.EnterKey
import com.blacklaunch.intrivo.glyph.qr.Symbol
import com.blacklaunch.intrivo.ui.theme.Oled

/** Способи Enter у тому порядку, як їх показуємо (як в Intrivo): спосіб і підпис. «Тисну сам» — окремо, останнім. */
private val ENTER_WAYS = listOf(
    EnterKey.CR to R.string.gl_enter_way_1,
    EnterKey.LF to R.string.gl_enter_way_2,
    EnterKey.CRLF to R.string.gl_enter_way_3,
    EnterKey.NUM to R.string.gl_enter_way_4,
)

/** Вибір Enter у Налаштуваннях: чотири способи й «Тисну сам». */
@Composable
fun EnterChoice(mode: Int, onChoose: (Int) -> Unit) {
    Column {
        ENTER_WAYS.forEachIndexed { i, (m, desc) ->
            ChoiceRow(stringResource(R.string.gl_enter_way_n, i + 1), stringResource(desc), selected = mode == m) { onChoose(m) }
        }
        ChoiceRow(stringResource(R.string.gl_enter_none), stringResource(R.string.gl_enter_none_desc), selected = mode == EnterKey.NONE) { onChoose(EnterKey.NONE) }
    }
}

/**
 * Перевірка сканера: на кожен спосіб — малий QR «1234» + Enter. Скануєш у поле, де Enter нічого не збереже, і
 * дивишся, чи курсор перейшов або з'явилась відповідь. Спрацював — «Вибрати цей». Підказка — унизу (WindowHint).
 */
@Composable
fun ScannerTest(mode: Int, modifier: Modifier = Modifier, onChoose: (Int) -> Unit) {
    Column(modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ENTER_WAYS.forEachIndexed { i, (m, desc) ->
            val symbol = remember(m) { Symbol.encode(TEST_TEXT + EnterKey.of(m), CodeKind.QR) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CodeImage(symbol, Modifier.size(TEST_QR_DP.dp), seed = 40 + i, radius = 10.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.gl_enter_way_n, i + 1), color = Oled.TextPrimary, fontSize = 18.sp)
                    Text(stringResource(desc), color = Oled.TextSecondary, fontSize = 14.sp)
                    ChoiceChip(stringResource(if (mode == m) R.string.gl_enter_chosen else R.string.gl_enter_choose), selected = mode == m) { onChoose(m) }
                }
            }
        }
        ChoiceRow(stringResource(R.string.gl_enter_none), stringResource(R.string.gl_enter_none_desc), selected = mode == EnterKey.NONE) { onChoose(EnterKey.NONE) }
        WindowHint(stringResource(R.string.gl_scanner_test_hint))
    }
}

private const val TEST_TEXT = "1234"
private const val TEST_QR_DP = 130
