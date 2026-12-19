package com.blacklaunch.intrivo.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontWeight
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
    var howOpen by remember { mutableStateOf(false) }
    val comma = decimalComma()
    BackHandler { onClose() }
    val backdrop = backdropAmount(badgesOpen)
    Box(Modifier.fillMaxSize().blockTouches().pageBackground()) {
        Column(Modifier.fillMaxSize().backdrop(backdrop).screenTop()) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = CALC_TOP, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.rating_title), color = Oled.TextPrimary, fontSize = 22.sp, modifier = Modifier.weight(1f))
                // Як рахуються бали — під «i» (з 1.0): довге пояснення не з'їдає місце в досягнень і рекордів.
                val haptics = LocalHaptics.current
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .background(if (howOpen) Oled.Accent.copy(alpha = 0.18f) else Oled.RowFill)
                        .border(1.dp, (if (howOpen) Oled.Accent else Oled.TextSecondary).copy(alpha = 0.5f), CircleShape)
                        .clickable(onClickLabel = stringResource(R.string.rating_how_open)) { haptics.tap(); howOpen = !howOpen },
                    contentAlignment = Alignment.Center,
                ) { Text("i", color = if (howOpen) Oled.Accent else Oled.TextSecondary, fontSize = 18.sp, fontWeight = FontWeight.SemiBold) }
            }
            androidx.compose.animation.AnimatedVisibility(howOpen) {
                Text(
                    stringResource(R.string.rating_how), color = Oled.TextSecondary, fontSize = 13.sp, lineHeight = 17.sp,
                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
                )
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

/**
 * Досягнення (з 0.9.6 — медалі): у кожній категорії 6 сходинок — бронза, срібло, золото, смарагд, сапфір, діамант;
 * на медалі — значок категорії, під нею — ціль. Отримана — кольорова, ні — бліда, лише контур. Дотик — опис у
 * рамці вгорі: місце під неї відведене наперед, тож нічого не зсувається (нічого не смикається).
 */
@Composable
private fun AchievementsDialog(r: RatingState, onDismiss: () -> Unit) {
    val comma = decimalComma()
    val haptics = LocalHaptics.current
    var picked by remember { mutableStateOf<Pair<Badge, Int>?>(null) }
    SheetDialog(onDismissRequest = onDismiss, title = stringResource(R.string.achievements_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.CenterStart) {
                val p = picked
                if (p == null) Text(stringResource(R.string.badge_pick), color = Oled.TextSecondary, fontSize = 14.sp, lineHeight = 18.sp)
                else {
                    val (b, i) = p
                    val step = b.steps[i]
                    val got = r.totals.getValue(b) >= step
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            stringResource(TIERS[i]) + " · " + badgeName(b) + " · " + stringResource(R.string.badge_goal, n(step.toLong(), comma)),
                            color = if (got) Oled.TextPrimary else Oled.TextSecondary, fontSize = 15.sp, maxLines = 1,
                        )
                        Text(
                            (if (i == b.steps.lastIndex) badgeTop(b) + " · " else "") + badgeDesc(b) + if (got) " · " + stringResource(R.string.badge_got) else "",
                            color = Oled.TextSecondary, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 2,
                        )
                    }
                }
            }
            Column(Modifier.bouncyScroll(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Badge.entries.forEach { b ->
                    val have = r.totals.getValue(b)
                    val open = Rating.stepsOpen(b, have)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(badgeName(b), color = Oled.TextPrimary, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            Text(n(have.toLong(), comma), color = Oled.TextPrimary, fontSize = 16.sp)
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            b.steps.forEachIndexed { i, step ->
                                val on = i < open
                                val chosen = picked == b to i
                                Column(
                                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { haptics.tap(); picked = if (chosen) null else b to i }.padding(2.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Medal(b, i, on, chosen)
                                    Text(short(step), color = if (on) Oled.TextPrimary else Oled.TextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Колір сходинки: бронза → діамант. */
private val TIER_COLORS = listOf(
    androidx.compose.ui.graphics.Color(0xFFC98A4B),
    androidx.compose.ui.graphics.Color(0xFFB8C0C8),
    androidx.compose.ui.graphics.Color(0xFFE8B931),
    androidx.compose.ui.graphics.Color(0xFF3CB878),
    androidx.compose.ui.graphics.Color(0xFF4A86E8),
    androidx.compose.ui.graphics.Color(0xFFB06AF0),
)

private val TIERS = listOf(R.string.tier_1, R.string.tier_2, R.string.tier_3, R.string.tier_4, R.string.tier_5, R.string.tier_6)

private fun badgeGlyph(b: Badge): Glyph = when (b) {
    Badge.NEW -> Glyph.Magic
    Badge.SKU -> Glyph.Barcode
    Badge.PA -> Glyph.Template
    Badge.CONTAINER -> Glyph.Box
    Badge.PALLET -> Glyph.Pallet
    Badge.DAYS -> Glyph.Clock
    Badge.CLEAN -> Glyph.Heart
}

/** Медаль: стрічка вгорі, зубчастий обідок, усередині — значок категорії; сходинка — колір. */
@Composable
private fun Medal(b: Badge, tier: Int, on: Boolean, chosen: Boolean) {
    val color = TIER_COLORS[tier]
    // Ще не отримана — контур її кольору, бліде: видно, що попереду (бронза, срібло, золото…).
    val dim = color.copy(alpha = 0.42f)
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val c = androidx.compose.ui.geometry.Offset(w / 2, w * 0.56f)
            val rad = w * 0.36f
            // Стрічка — дві смуги навскіс над медаллю.
            val ribbon = if (on) color.copy(alpha = 0.55f) else dim
            drawLine(ribbon, androidx.compose.ui.geometry.Offset(w * 0.30f, 0f), androidx.compose.ui.geometry.Offset(w * 0.46f, w * 0.26f), w * 0.11f)
            drawLine(ribbon, androidx.compose.ui.geometry.Offset(w * 0.70f, 0f), androidx.compose.ui.geometry.Offset(w * 0.54f, w * 0.26f), w * 0.11f)
            // Зубчастий обідок: 12 зубців.
            val teeth = 12
            val path = androidx.compose.ui.graphics.Path()
            for (k in 0 until teeth * 2) {
                val a = Math.PI * k / teeth - Math.PI / 2
                val rr = if (k % 2 == 0) rad else rad * 0.86f
                val x = c.x + (rr * kotlin.math.cos(a)).toFloat()
                val y = c.y + (rr * kotlin.math.sin(a)).toFloat()
                if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            if (on) {
                drawPath(path, androidx.compose.ui.graphics.Brush.radialGradient(listOf(color.copy(alpha = 0.95f), color.copy(alpha = 0.55f)), c, rad))
                drawCircle(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.35f), rad * 0.66f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.025f))
            } else {
                drawPath(path, dim, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.03f))
            }
            if (chosen) drawCircle(Oled.TextPrimary.copy(alpha = 0.8f), rad + w * 0.06f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.03f))
        }
        GlyphIcon(
            badgeGlyph(b), null,
            tint = if (on) androidx.compose.ui.graphics.Color(0xFF1A1A1A) else color.copy(alpha = 0.6f),
            size = 20.dp, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** 1000 → «1k», 10000 → «10k» — щоб влізло в кружечок. */
private fun short(v: Int): String = if (v >= 1000 && v % 1000 == 0) "${v / 1000}k" else v.toString()
