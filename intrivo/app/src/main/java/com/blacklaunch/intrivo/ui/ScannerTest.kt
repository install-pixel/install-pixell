package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.codes.QrMatrix
import com.blacklaunch.intrivo.codes.Terminal
import com.blacklaunch.intrivo.ui.theme.Oled

/** Способи Enter у тому порядку, як їх показуємо: назва й підпис. «Сам» — останній. */
private val ENTER_WAYS = listOf(
    Terminal.ENTER_CR to R.string.enter_way_1,
    Terminal.ENTER_LF to R.string.enter_way_2,
    Terminal.ENTER_CRLF to R.string.enter_way_3,
    Terminal.ENTER_NUM to R.string.enter_way_4,
)

/** Вибір Enter у Налаштуваннях: чотири способи й «Тисну сам». */
@Composable
fun EnterChoice(mode: Int, onChoose: (Int) -> Unit) {
    Column {
        ENTER_WAYS.forEachIndexed { i, (m, desc) ->
            ChoiceRow(stringResource(R.string.enter_way_n, i + 1), stringResource(desc), selected = mode == m) { onChoose(m) }
        }
        ChoiceRow(stringResource(R.string.enter_none), stringResource(R.string.enter_none_desc), selected = mode == Terminal.ENTER_NONE) { onChoose(Terminal.ENTER_NONE) }
    }
}

/**
 * Перевірка сканера: на кожен спосіб Enter — малий QR «1234» + Enter. Скануєш у поле термінала, де Enter нічого не
 * збереже (наприклад, SKU на екрані запиту), і дивишся, чи курсор перейшов чи з'явилась відповідь. Спрацював —
 * «Вибрати цей». Стрілки перевіряти не треба: їх уже перевірено формою в Гліфі (Спосіб 1).
 */
@Composable
fun ScannerTest(mode: Int, modifier: Modifier = Modifier, onChoose: (Int) -> Unit) {
    Column(modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        WindowHint(stringResource(R.string.scanner_test_hint))
        ENTER_WAYS.forEachIndexed { i, (m, desc) ->
            val matrix = remember(m) { QrMatrix.encode("1234" + Terminal.enterOf(m)) }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(TEST_QR_DP.dp).background(Color.White, RoundedCornerShape(10.dp)).padding(8.dp)) {
                    if (matrix != null) QrCanvas(matrix)
                }
                Column(Modifier.weight(1f).padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.enter_way_n, i + 1), color = Oled.TextPrimary, fontSize = 18.sp)
                    Text(stringResource(desc), color = Oled.TextSecondary, fontSize = 14.sp)
                    ChoiceChip(stringResource(if (mode == m) R.string.enter_chosen else R.string.enter_choose), selected = mode == m) { onChoose(m) }
                }
            }
        }
        ChoiceRow(stringResource(R.string.enter_none), stringResource(R.string.enter_none_desc), selected = mode == Terminal.ENTER_NONE) { onChoose(Terminal.ENTER_NONE) }
    }
}

private const val TEST_QR_DP = 130
