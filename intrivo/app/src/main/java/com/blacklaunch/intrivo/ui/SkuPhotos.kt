package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.DeliveryState
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Docs
import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.data.AdvicePhoto
import com.blacklaunch.intrivo.data.DocLine
import com.blacklaunch.intrivo.ui.theme.Oled

/** Одне фото стрічки SKU: що за фото, де на ньому рядок і що там прочитано. */
data class Shot(val photo: AdvicePhoto, val mark: Mark?, val caption: String)

/** Рамка рядка наклейки / деліверки (з невеликим запасом). */
private fun DocLine.mark(): Mark? {
    if (boxRight <= boxLeft || boxBottom <= boxTop) return null
    val h = boxBottom - boxTop
    return Mark(boxLeft, (boxTop - h * 0.3f).coerceAtLeast(0f), boxRight, (boxBottom + h * 0.3f).coerceAtMost(1f))
}

/**
 * Усі фото, де є це SKU (з 0.7): сторінка преадвайсу з рядком — першою, далі кожна наклейка з ним (за номером палети)
 * і кожна деліверка. Непрочитана кількість — так і підписано, без червоного.
 */
@Composable
fun skuShots(state: DeliveryState, line: AdviceLine, sku: String): List<Shot> {
    val comma = decimalComma()
    val unit = stringResource(R.string.bd_unit)
    val pa = state.advices.firstOrNull { it.id == line.adviceId }?.number.orEmpty()
    val pages = state.photos.filter { it.adviceId == line.adviceId }
    val own = (pages + state.others).firstOrNull { it.id == line.photoId } ?: pages.firstOrNull()
    val out = mutableListOf<Shot>()
    // PA з документів: «фото рядка» — це сама наклейка чи деліверка; її покаже список нижче (з підписом), двічі не треба.
    val ownIsDoc = own != null && own !in pages && sku.isNotEmpty() && state.docs.any { it.photoId == own.id && it.sku == sku }
    if (own != null && !ownIsDoc) out += Shot(own, line.mark().takeIf { own.id == line.photoId }, stringResource(R.string.shot_advice))
    if (sku.isNotEmpty()) {
        val numbers = Docs.pallets(state.docs)
        val byId = state.others.associateBy { it.id }
        val rows = state.docs
            .filter { it.sku == sku && (it.kind == Docs.LABEL || it.kind == Docs.NOTE) && (pa.isEmpty() || it.pa.isEmpty() || it.pa == pa) }
            .distinctBy { listOf(it.photoId, it.kind, it.hu, it.pos, it.qty) }
            .sortedWith(compareBy({ it.kind }, { numbers[it.hu] ?: 999 }, { it.at }))
        for (r in rows) {
            val photo = byId[r.photoId] ?: continue
            val qty = if (r.qty > 0) "${n(r.qty, comma)} $unit" else stringResource(R.string.shot_unread)
            val caption = if (r.kind == Docs.LABEL) {
                val no = numbers[r.hu]
                if (no != null) stringResource(R.string.shot_label_no, no, qty) else stringResource(R.string.shot_label, qty)
            } else {
                if (r.dn.isNotEmpty()) stringResource(R.string.shot_note_dn, r.dn, qty) else stringResource(R.string.shot_note, qty)
            }
            out += Shot(photo, r.mark(), caption)
        }
    }
    return out
}

/** Стрічка фото на екрані SKU: гортаєш вліво-вправо, під фото — що на ньому; дотик — на весь екран. */
@Composable
fun ShotStrip(shots: List<Shot>, onOpen: (Int) -> Unit) {
    if (shots.isEmpty()) {
        PhotoBand(null, null, height = 120.dp) {}
        return
    }
    val pager = rememberPagerState { shots.size }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalPager(pager, Modifier.fillMaxWidth(), pageSpacing = 8.dp) { i ->
            PhotoBand(shots[i].photo, shots[i].mark, height = 190.dp) { onOpen(i) }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(shots[pager.currentPage].caption, color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
            if (shots.size > 1) Text(
                stringResource(R.string.shot_n, pager.currentPage + 1, shots.size),
                color = Oled.TextSecondary, fontSize = 15.sp,
            )
        }
    }
}
