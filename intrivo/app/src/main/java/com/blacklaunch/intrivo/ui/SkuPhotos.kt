package com.blacklaunch.intrivo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight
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
data class Shot(val photo: AdvicePhoto, val mark: Mark?, val caption: String, val pallet: Int? = null)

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
            out += Shot(photo, r.mark(), caption, if (r.kind == Docs.LABEL) numbers[r.hu] else null)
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
            Box {
                PhotoBand(shots[i].photo, shots[i].mark, height = 190.dp) { onOpen(i) }
                shots[i].pallet?.let { PalletBadge(it, Modifier.align(Alignment.TopStart).padding(8.dp)) }
            }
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

/** Номер палети з наклейки (порядок, у якому знімали наклейки) — для фото (з 0.8). */
fun palletOf(state: DeliveryState?, p: AdvicePhoto): Int? {
    state ?: return null
    val hu = state.docs.firstOrNull { it.photoId == p.id && it.kind == Docs.LABEL && it.hu.isNotEmpty() }?.hu ?: return null
    return Docs.pallets(state.docs)[hu]
}

/** Що на фото (з 0.8): «Палета 5», «Деліверка 900109245 · стор. 2/3». null — не наклейка й не деліверка. */
@Composable
fun photoLabel(state: DeliveryState?, p: AdvicePhoto): String? {
    state ?: return null
    val rows = state.docs.filter { it.photoId == p.id }
    if (rows.any { it.kind == Docs.LABEL }) {
        return palletOf(state, p)?.let { stringResource(R.string.photo_pallet, it) } ?: stringResource(R.string.adv_tag_label)
    }
    val note = rows.firstOrNull { it.kind == Docs.NOTE } ?: return null
    val name = if (note.dn.isNotEmpty()) stringResource(R.string.photo_note, note.dn) else stringResource(R.string.adv_tag_note)
    return if (note.page > 0) name + " · " + (if (note.pages > 0) stringResource(R.string.photo_note_page, note.page, note.pages) else stringResource(R.string.photo_note_page1, note.page)) else name
}

/** Великий номер палети в куті фото — як маркером на палеті. */
@Composable
fun PalletBadge(no: Int, modifier: Modifier = Modifier, size: androidx.compose.ui.unit.Dp = 40.dp) {
    Box(
        modifier.size(size).background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(no.toString(), color = androidx.compose.ui.graphics.Color.White, fontSize = (size.value * 0.45f).sp, fontWeight = FontWeight.Bold)
    }
}
