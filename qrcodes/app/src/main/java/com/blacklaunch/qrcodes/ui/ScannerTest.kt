package com.blacklaunch.qrcodes.ui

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
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.qr.EnterKey
import com.blacklaunch.qrcodes.qr.Symbol
import com.blacklaunch.qrcodes.ui.theme.Oled

/** Способи Enter у тому порядку, як їх показуємо (як в Intrivo): спосіб і підпис. «Тисну сам» — окремо, останнім. */
private val ENTER_WAYS = listOf(
    Triple(EnterKey.CR, R.string.enter_name_1, R.string.enter_way_1),
    Triple(EnterKey.LF, R.string.enter_name_2, R.string.enter_way_2),
    Triple(EnterKey.CRLF, R.string.enter_name_3, R.string.enter_way_3),
    Triple(EnterKey.NUM, R.string.enter_name_4, R.string.enter_way_4),
)

/** Вибір Enter у Налаштуваннях: чотири способи й «Тисну сам». */
@Composable
fun EnterChoice(mode: Int, onChoose: (Int) -> Unit) {
    Column {
        ENTER_WAYS.forEach { (m, name, desc) ->
            ChoiceRow(stringResource(name), stringResource(desc), selected = mode == m) { onChoose(m) }
        }
        ChoiceRow(stringResource(R.string.enter_none), stringResource(R.string.enter_none_desc), selected = mode == EnterKey.NONE) { onChoose(EnterKey.NONE) }
    }
}

/**
 * Перевірка сканера: на кожен спосіб — малий QR «1234» + Enter. Скануєш у поле, де Enter нічого не збереже, і
 * дивишся, чи курсор перейшов або з'явилась відповідь. Спрацював — «Вибрати цей». Пояснення — згори, перед кодами.
 */
@Composable
fun ScannerTest(mode: Int, modifier: Modifier = Modifier, onChoose: (Int) -> Unit) {
    Column(modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Що робити — перед кодами: інакше пояснення ховалося під ними.
        WindowHint(stringResource(R.string.scanner_test_hint))
        ENTER_WAYS.forEachIndexed { i, (m, name, desc) ->
            val symbol = remember(m) { Symbol.encode(TEST_TEXT + EnterKey.of(m), CodeKind.QR) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CodeImage(symbol, Modifier.size(TEST_QR_DP.dp), seed = 40 + i, radius = 10.dp)
                Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(name), color = Oled.TextPrimary, fontSize = 18.sp)
                    Text(stringResource(desc), color = Oled.TextSecondary, fontSize = 14.sp)
                    ChoiceChip(stringResource(if (mode == m) R.string.enter_chosen else R.string.enter_choose), selected = mode == m, Modifier.fillMaxWidth()) { onChoose(m) }
                }
            }
        }
        ChoiceRow(stringResource(R.string.enter_none), stringResource(R.string.enter_none_desc), selected = mode == EnterKey.NONE) { onChoose(EnterKey.NONE) }
    }
}

private const val TEST_TEXT = "1234"
private const val TEST_QR_DP = 130
