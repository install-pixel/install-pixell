package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.CheckStatus
import com.blacklaunch.intrivo.calc.LineCheck
import com.blacklaunch.intrivo.ui.theme.Oled

/** «Преадвайс 30 · Наклейки 80 (палети 1, 2) · Деліверка 80 · Прийнято 0» — що каже кожне джерело. */
@Composable
fun checkSources(c: LineCheck, comma: Boolean): String {
    // Усі джерела кажуть те саме — коротко (з 0.9.9.3): «566 · сходиться ✓ · 5 палет»; розписуємо лише різне.
    val docs = listOfNotNull(c.labels, c.note)
    if (c.line.qty > 0 && docs.isNotEmpty() && docs.all { it == c.line.qty }) return buildList {
        add(n(c.line.qty, comma))
        add(stringResource(R.string.chk_agree))
        if (c.pallets.isNotEmpty()) add(pluralStringResource(R.plurals.pallets_n, c.pallets.size, c.pallets.size.toString()))
        if (c.line.received > 0) add(stringResource(R.string.chk_received, n(c.line.received, comma)))
    }.joinToString(" · ")
    return checkSourcesFull(c, comma)
}

/** Що каже кожне джерело — повністю. */
@Composable
fun checkSourcesFull(c: LineCheck, comma: Boolean): String = buildList {
    add(stringResource(R.string.chk_advice, n(c.line.qty, comma)))
    c.labels?.let { add(if (c.pallets.isEmpty()) stringResource(R.string.chk_labels_plain, n(it, comma)) else stringResource(R.string.chk_labels, n(it, comma), c.pallets.joinToString(", "))) }
    c.note?.let { add(stringResource(R.string.chk_note, n(it, comma))) }
    if (c.line.received > 0) add(stringResource(R.string.chk_received, n(c.line.received, comma)))
}.joinToString(" · ")

/** Що помічниця думає про рядок (null — сходиться, казати нема чого). */
@Composable
fun checkText(c: LineCheck, comma: Boolean): String? {
    val l = c.likely?.let { n(it, comma) }
    return when (c.status) {
        // Звідки число: деліверка й наклейки однакові — «скоріш за все»; лише одне джерело — так і кажемо (з 0.9.5).
        CheckStatus.ZERO -> when {
            l == null -> stringResource(R.string.chk_zero)
            c.note == c.likely && c.labels == c.likely -> stringResource(R.string.chk_zero_likely, l)
            c.note != null && c.labels != null && c.note != c.labels -> stringResource(R.string.chk_diff)
            c.note == c.likely -> stringResource(R.string.chk_zero_note_only, l)
            else -> stringResource(R.string.chk_zero_labels_only, l)
        }
        CheckStatus.DIFF -> when {
            l == null -> stringResource(R.string.chk_diff)
            listOfNotNull(c.line.qty, c.note, c.labels).count { it == c.likely } >= 2 -> stringResource(R.string.chk_diff_two, l)
            c.note == c.likely -> stringResource(R.string.chk_diff_note, l)
            else -> stringResource(R.string.chk_diff_labels, l)
        }
        CheckStatus.NOT_IN_NOTE -> c.notePosSku?.let { stringResource(R.string.chk_not_in_note_pos, c.line.lineNo, it) } ?: stringResource(R.string.chk_not_in_note)
        CheckStatus.SKIPPED -> stringResource(R.string.chk_skipped)
        else -> null
    }
}

/**
 * Пояснення й дії під рядком: «Взяти 80» (кількість, у якій сходяться документи), «Не приїхало» / «Повернути», «Фото».
 * Нічого не обов'язкове — можна пропустити.
 */
@Composable
fun CheckNote(c: LineCheck, comma: Boolean, onTake: (Long) -> Unit, onSkip: (Boolean) -> Unit, onPhotos: (() -> Unit)?, modifier: Modifier = Modifier) {
    val text = checkText(c, comma) ?: return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text, color = if (c.needsLook) Oled.Danger else Oled.TextSecondary, fontSize = 14.sp, lineHeight = 19.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val likely = c.likely
            if (c.needsLook && likely != null && likely != c.line.qty) ChoiceChip(stringResource(R.string.chk_take, n(likely, comma)), selected = false) { onTake(likely) }
            if (c.status == CheckStatus.NOT_IN_NOTE && c.line.received <= 0) ChoiceChip(stringResource(R.string.chk_skip), selected = false) { onSkip(true) }
            if (c.status == CheckStatus.SKIPPED) ChoiceChip(stringResource(R.string.chk_unskip), selected = false) { onSkip(false) }
            if (onPhotos != null) ChoiceChip(stringResource(R.string.chk_photos), selected = false) { onPhotos() }
        }
    }
}

/** Порядок у звірці: спершу ті, на які треба глянути, далі решта (за номером лінії). */
fun List<LineCheck>.lookFirst(): List<LineCheck> = sortedWith(compareBy({ !it.needsLook }, { it.status == CheckStatus.SKIPPED }, { it.line.lineNo }, { it.line.id }))

