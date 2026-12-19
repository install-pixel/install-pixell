package com.blacklaunch.intrivo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.calc.Badge
import com.blacklaunch.intrivo.calc.Drop
import com.blacklaunch.intrivo.calc.Part
import com.blacklaunch.intrivo.calc.Rating
import com.blacklaunch.intrivo.calc.RatingState
import com.blacklaunch.intrivo.calc.Record
import com.blacklaunch.intrivo.DeliveryViewModel
import com.blacklaunch.intrivo.ui.theme.Oled
import com.blacklaunch.intrivo.ui.theme.pageBackground
import kotlin.math.floor

/** Бали з однією цифрою після коми — донизу (3,46 → 3,4), щоб число не обганяло рівень. Після 10 — 10,0 і зірки. */
fun scoreText(r: RatingState, comma: Boolean): String {
    val v = floor(minOf(r.score, 10.0) * 10 + RatingState.EPS) / 10
    val s = String.format(java.util.Locale.ROOT, "%.1f", v)
    return if (comma) s.replace('.', ',') else s
}

@Composable
fun rankName(r: RatingState): String = stringResource(
    when (Rating.rank(r.level)) {
        0 -> R.string.rank_0
        1 -> R.string.rank_1
        2 -> R.string.rank_2
        3 -> R.string.rank_3
        4 -> R.string.rank_4
        else -> R.string.rank_5
    },
)

/** «3,4 · Вмілий» (після 10 — зірки). Під назвою на головному. */
@Composable
fun ratingLine(r: RatingState): String =
    stringResource(R.string.rating_short, scoreText(r, decimalComma()), rankName(r)) + if (r.stars > 0) " " + "★".repeat(r.stars) else ""

@Composable
private fun partName(p: Part): String = stringResource(
    when (p) {
        Part.PA -> R.string.part_pa
        Part.SKU -> R.string.part_sku
        Part.NEW -> R.string.part_new
        Part.PALLET -> R.string.part_pallet
        Part.CONTAINER -> R.string.part_container
    },
)

/**
 * Рейтинг (C · 0.9.5): угорі бали й рівень великим, причина зниження; поточний рівень — обсяг за частинами,
 * регулярність і якість, брак / надлишок; рекорди; «Досягнення».
 */
@Composable
fun RatingScreen(r: RatingState, records: List<Pair<DeliveryViewModel.RecordKind, Record?>>, onClose: () -> Unit) {
    var badgesOpen by remember { mutableStateOf(false) }
    val comma = decimalComma()
    BackHandler { onClose() }
    val backdrop = backdropAmount(badgesOpen)
    Box(Modifier.fillMaxSize().blockTouches().pageBackground()) {
        Column(Modifier.fillMaxSize().backdrop(backdrop).screenTop()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = CALC_GAP, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.rating_title), color = Oled.TextPrimary, fontSize = 22.sp, modifier = Modifier.weight(1f))
            }
            Column(Modifier.weight(1f).bouncyScroll().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(scoreText(r, comma), color = Oled.TextPrimary, fontSize = 64.sp)
                    Text(rankName(r), color = Oled.TextPrimary, fontSize = 22.sp)
                    if (r.stars > 0) Text("★".repeat(r.stars), color = Oled.Accent, fontSize = 26.sp)
                    r.drops.forEach { d ->
                        val why = stringResource(
                            when (d.reason) {
                                Drop.IDLE -> R.string.drop_idle
                                Drop.SHORT -> R.string.drop_short
                                Drop.OVER -> R.string.drop_over
                            },
                        )
                        Text(stringResource(R.string.rating_drop, points(d.points, comma), why), color = Oled.Danger, fontSize = 15.sp)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val next = (r.levelsDone + 1).coerceAtMost(10 + Rating.MAX_STARS)
                    Text(stringResource(R.string.rating_level_progress, r.levelsDone, next), color = Oled.TextSecondary, fontSize = 15.sp)
                    Part.entries.forEach { p ->
                        Bar(partName(p), "${n(r.counts.getValue(p).toLong(), comma)} / ${n(p.norm.toLong(), comma)}", r.counts.getValue(p).toFloat() / p.norm)
                    }
                    Bar(stringResource(R.string.rating_quality), "${points(r.quality, comma)} / ${points(Rating.QUALITY_MAX, comma)}", (r.quality / Rating.QUALITY_MAX).toFloat())
                    Text(stringResource(R.string.rating_runs, r.dayRun % Rating.SERIES_LEN, r.cleanRun % Rating.SERIES_LEN), color = Oled.TextSecondary, fontSize = 13.sp)
                    Text(stringResource(R.string.rating_errors, r.shorts, r.overs), color = Oled.TextSecondary, fontSize = 13.sp)
                    Text(stringResource(R.string.rating_how), color = Oled.TextSecondary, fontSize = 13.sp)
                }
                SheetButton(stringResource(R.string.achievements_title), { badgesOpen = true }, modifier = Modifier.fillMaxWidth())
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.records_title), color = Oled.TextSecondary, fontSize = 15.sp)
                    RecordsList(records)
                }
                Spacer(Modifier.height(8.dp))
            }
            ActionBar(onBack = onClose)
        }
    }
    if (badgesOpen) AchievementsDialog(r) { badgesOpen = false }
}

/** «0,05» — бали з двома знаками після коми. */
private fun points(v: Double, comma: Boolean): String {
    val s = String.format(java.util.Locale.ROOT, "%.2f", v).trimEnd('0').let { if (it.endsWith('.')) it + "0" else it }
    return if (comma) s.replace('.', ',') else s
}

@Composable
private fun Bar(title: String, value: String, fraction: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Oled.TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(value, color = Oled.TextSecondary, fontSize = 14.sp)
        }
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Oled.TextSecondary.copy(alpha = 0.18f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(Oled.Accent))
        }
    }
}

@Composable
private fun badgeName(b: Badge): String = when (b) {
    Badge.NEW -> partName(Part.NEW)
    Badge.SKU -> partName(Part.SKU)
    Badge.PA -> partName(Part.PA)
    Badge.CONTAINER -> partName(Part.CONTAINER)
    Badge.PALLET -> partName(Part.PALLET)
    Badge.DAYS -> stringResource(R.string.badge_days)
    Badge.CLEAN -> stringResource(R.string.badge_clean)
}

@Composable
private fun badgeDesc(b: Badge): String = stringResource(
    when (b) {
        Badge.NEW -> R.string.badge_desc_new
        Badge.SKU -> R.string.badge_desc_sku
        Badge.PA -> R.string.badge_desc_pa
        Badge.CONTAINER -> R.string.badge_desc_container
        Badge.PALLET -> R.string.badge_desc_pallet
        Badge.DAYS -> R.string.badge_desc_days
        Badge.CLEAN -> R.string.badge_desc_clean
    },
)

@Composable
private fun badgeTop(b: Badge): String = stringResource(
    when (b) {
        Badge.NEW -> R.string.badge_top_new
        Badge.SKU -> R.string.badge_top_sku
        Badge.PA -> R.string.badge_top_pa
        Badge.CONTAINER -> R.string.badge_top_container
        Badge.PALLET -> R.string.badge_top_pallet
        Badge.DAYS -> R.string.badge_top_days
        Badge.CLEAN -> R.string.badge_top_clean
    },
)

/** Досягнення: за категоріями сходинки; відкрите — світле, закрите — бліде; дотик — що треба зробити. */
@Composable
private fun AchievementsDialog(r: RatingState, onDismiss: () -> Unit) {
    val comma = decimalComma()
    val haptics = LocalHaptics.current
    var picked by remember { mutableStateOf<Pair<Badge, Int>?>(null) }
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.achievements_title)) {
        Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Badge.entries.forEach { b ->
                val have = r.totals.getValue(b)
                val open = Rating.stepsOpen(b, have)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(badgeName(b), color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        Text(n(have.toLong(), comma), color = Oled.TextSecondary, fontSize = 14.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        b.steps.forEachIndexed { i, step ->
                            val on = i < open
                            Box(
                                Modifier
                                    .size(42.dp)
                                    .alpha(if (on) 1f else 0.35f)
                                    .clip(CircleShape)
                                    .pencilFrame(21.dp, seed = b.ordinal * 10 + i, alpha = if (on) 0.9f else 0.5f)
                                    .clickable { haptics.tap(); picked = if (picked == b to i) null else b to i },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(short(step), color = if (on) Oled.Accent else Oled.TextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
                            }
                        }
                    }
                    picked?.takeIf { it.first == b }?.let { (_, i) ->
                        val step = b.steps[i]
                        val top = if (i == b.steps.lastIndex) badgeTop(b) + " · " else ""
                        Text(top + badgeDesc(b) + ": " + stringResource(R.string.badge_goal, n(step.toLong(), comma), n(have.toLong(), comma)), color = Oled.TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** 1000 → «1k», 10000 → «10k» — щоб влізло в кружечок. */
private fun short(v: Int): String = if (v >= 1000 && v % 1000 == 0) "${v / 1000}k" else v.toString()
