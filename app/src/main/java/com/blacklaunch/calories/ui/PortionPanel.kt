package com.blacklaunch.calories.ui

import com.blacklaunch.calories.domain.Limits
import com.blacklaunch.calories.domain.Sanity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blacklaunch.calories.R
import com.blacklaunch.calories.data.FoodItem
import com.blacklaunch.calories.domain.Health
import com.blacklaunch.calories.domain.Portion
import com.blacklaunch.calories.domain.PortionUnit
import com.blacklaunch.calories.domain.QTY_CHOICES
import com.blacklaunch.calories.domain.Size
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space
import kotlin.math.roundToInt

private fun gramsFor(item: FoodItem, unit: PortionUnit): Double = when (unit) {
    PortionUnit.GRAMS -> 100.0
    PortionUnit.PACKAGE -> item.packageGrams ?: item.unitGrams
    PortionUnit.PIECE -> if (item.unit == PortionUnit.PIECE) item.unitGrams else item.pieceGrams ?: item.unitGrams
    else -> item.unitGrams
}

/** Штука, яку задав сам користувач (не з бази): однакові пластинки — без S/M/L. */
private fun customPiece(item: FoodItem) = item.unit != PortionUnit.PIECE && item.pieceGrams != null

private fun portionOf(item: FoodItem, unit: PortionUnit, qty: Double, size: Size): Portion {
    val s = if (unit.sized) size else Size.M
    return Portion(unit, qty, s, gramsFor(item, unit) * qty * s.k)
}

/**
 * Перемикання одиниці. Грами → штуки: перераховуємо вагу в кількість (200 г при штуці 50 г = 4 шт),
 * інакше — 1 одиниця.
 */
private fun switchUnit(item: FoodItem, p: Portion, u: PortionUnit): Portion {
    if (u == PortionUnit.GRAMS) return Portion(PortionUnit.GRAMS, p.grams / 100.0, Size.M, p.grams.roundToInt().toDouble())
    if (p.unit == PortionUnit.GRAMS && u != PortionUnit.PACKAGE) {
        val q = (Math.round(p.grams / gramsFor(item, u) * 2) / 2.0).coerceIn(0.5, Limits.MAX_QTY)
        return portionOf(item, u, q, Size.M)
    }
    return portionOf(item, u, 1.0, Size.M)
}

@Composable
fun PortionPanel(vm: AppViewModel, state: PanelState) {
    val item = state.item
    val p = state.portion
    val n = item.per100.scale(p.grams / 100.0)

    // Доступні одиниці: людська одиниця продукту, своя «штука», упаковка, 100 г.
    val units = buildList {
        if (item.unit != PortionUnit.GRAMS && item.unit != PortionUnit.PACKAGE) add(item.unit)
        if (customPiece(item)) add(PortionUnit.PIECE)
        if (item.packageGrams != null || item.unit == PortionUnit.PACKAGE) add(PortionUnit.PACKAGE)
        add(PortionUnit.GRAMS)
    }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Space.s)
            .shadow(16.dp, RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(Palette.Card)
            .padding(Space.screen),
    ) {
        // Заголовок: картинка, назва, калорійність порції.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box {
                FoodImage(item.imageKey, item.emoji, 64.dp)
                if (item.warn) WarnBadge(Modifier.align(Alignment.TopEnd))
            }
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HealthDot(item.health, size = 8.dp)
                    Spacer(Modifier.width(Space.xs))
                    Label(
                        stringResource(
                            when (item.health) {
                                Health.GREEN -> R.string.health_green
                                Health.YELLOW -> R.string.health_yellow
                                Health.RED -> R.string.health_red
                            },
                        ) + if (item.warn) " · " + stringResource(R.string.warn_diet) else "",
                        size = androidx.compose.ui.unit.TextUnit.Unspecified,
                    )
                }
            }
            Spacer(Modifier.width(Space.s))
            Column(horizontalAlignment = Alignment.End) {
                Text(fmt(animatedInt(n.kcal)), style = MaterialTheme.typography.headlineMedium)
                Label(stringResource(R.string.kcal))
            }
        }

        Spacer(Modifier.height(Space.l))
        // Перемикач: людська одиниця | упаковка | грами. Кожна — свій окремий вигляд.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Line).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            units.forEach { u ->
                val sel = p.unit == u
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .then(if (sel) Modifier.shadow(3.dp, RoundedCornerShape(14.dp)) else Modifier)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) Palette.Card else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { if (!sel) vm.setPortion(switchUnit(item, p, u)) },
                    contentAlignment = Alignment.Center,
                ) { Text(unitName(u), style = MaterialTheme.typography.labelLarge, maxLines = 1) }
            }
        }

        Spacer(Modifier.height(Space.l))
        // Фіксована висота — при перемиканні нічого не стрибає.
        Box(Modifier.fillMaxWidth().height(172.dp)) {
            if (p.unit != PortionUnit.GRAMS) {
                Column(Modifier.fillMaxWidth()) {
                    // − кількість +
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        StepButton("−", enabled = p.qty > 0.5) { vm.setPortion(portionOf(item, p.unit, (p.qty - 0.5).coerceAtLeast(0.5), p.size)) }
                        Column(Modifier.width(140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(qtyText(p.qty), style = MaterialTheme.typography.displayMedium)
                            Label(stringResource(R.string.approx_grams, fmtG(p.grams)))
                        }
                        StepButton("+", enabled = p.qty < Limits.MAX_QTY) { vm.setPortion(portionOf(item, p.unit, (p.qty + 0.5).coerceAtMost(Limits.MAX_QTY), p.size)) }
                    }
                    Spacer(Modifier.height(Space.l))
                    if (p.unit.sized && !(p.unit == PortionUnit.PIECE && customPiece(item))) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.fillMaxWidth()) {
                            Size.entries.forEach { sz ->
                                Chip(
                                    stringResource(
                                        when (sz) {
                                            Size.S -> R.string.size_s
                                            Size.M -> R.string.size_m
                                            Size.L -> R.string.size_l
                                        },
                                    ),
                                    selected = p.size == sz,
                                    sub = stringResource(R.string.grams_short, fmtG(gramsFor(item, p.unit) * sz.k)),
                                    onClick = { vm.setPortion(portionOf(item, p.unit, p.qty, sz)) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if (p.unit == PortionUnit.PACKAGE && item.packageGrams != null && item.unit != PortionUnit.PIECE) {
                        PackPieces(vm.piecesInPack(item).takeIf { item.pieceGrams != null } ?: 0) { vm.setPiecesInPack(it) }
                    } else if (p.unit == PortionUnit.PIECE && customPiece(item)) {
                        val n = vm.piecesInPack(item)
                        Text(
                            stringResource(R.string.piece_info, fmtG(item.pieceGrams!!)) + if (n > 0) " · " + stringResource(R.string.piece_in_pack, n) else "",
                            style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        val hint = unitHint(p.unit)
                        if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth()) {
                        Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.Bottom) {
                            Text(fmt(p.grams), style = MaterialTheme.typography.displayMedium)
                            Text(" " + stringResource(R.string.g), style = MaterialTheme.typography.titleMedium.copy(color = Palette.InkSoft), modifier = Modifier.padding(bottom = 6.dp))
                        }
                        // «Ця вага = 1 штука» — для тих, хто зважив одну пластинку/шматок.
                        if (item.unit != PortionUnit.PIECE && p.grams > 0) {
                            Text(
                                stringResource(R.string.piece_save),
                                style = MaterialTheme.typography.labelMedium.copy(color = Palette.SageDeep),
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Palette.MintSoft)
                                    .clickable { vm.savePieceFromGrams() }
                                    .padding(horizontal = Space.m, vertical = Space.s),
                            )
                        }
                    }
                    val maxG = maxOf(500.0, gramsFor(item, units.first()) * 3.2).let { ((it / 50).roundToInt() * 50).toFloat() }
                    Slider(
                        value = p.grams.toFloat().coerceIn(0f, maxG),
                        onValueChange = { g ->
                            val step = if (maxG > 1000) 10f else 5f
                            val v = ((g / step).roundToInt() * step).toDouble()
                            vm.setPortion(Portion(PortionUnit.GRAMS, v / 100.0, Size.M, v))
                        },
                        valueRange = 0f..maxG,
                        colors = SliderDefaults.colors(
                            thumbColor = Palette.SageDeep,
                            activeTrackColor = Palette.Sage,
                            inactiveTrackColor = Palette.Line,
                        ),
                    )
                    Spacer(Modifier.height(Space.s))
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.fillMaxWidth()) {
                        listOf(50.0, 100.0, 150.0, 200.0, 300.0).forEach { g ->
                            Chip(
                                stringResource(R.string.grams_short, fmt(g)),
                                selected = p.grams == g,
                                onClick = { vm.setPortion(Portion(PortionUnit.GRAMS, g / 100.0, Size.M, g)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Захист від явних помилок: попередження або заборона.
        val sanity = Limits.check(item.category, p.grams, n.kcal, n.salt)
        if (sanity != Sanity.OK) {
            Spacer(Modifier.height(Space.s))
            Text(
                stringResource(if (sanity == Sanity.BLOCK) R.string.limit_block else R.string.limit_warn),
                style = MaterialTheme.typography.labelMedium.copy(color = if (sanity == Sanity.BLOCK) Palette.Coral else Palette.Fat),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (sanity == Sanity.BLOCK) Palette.CoralSoft else Palette.HoneySoft)
                    .padding(horizontal = Space.m, vertical = Space.s),
            )
        }

        Spacer(Modifier.height(Space.m))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.l)) {
            PanelMacro(stringResource(R.string.protein), n.protein, Palette.Protein, Modifier.weight(1f))
            PanelMacro(stringResource(R.string.fat), n.fat, Palette.Fat, Modifier.weight(1f))
            PanelMacro(stringResource(R.string.carbs), n.carbs, Palette.Carbs, Modifier.weight(1f))
            PanelMacro(stringResource(R.string.sugar), n.sugar, Palette.Coral, Modifier.weight(1f))
        }
    }
}

/** «У пачці, шт: 2 3 4 … 30» — один тап, і з'являється вкладка «Шт». */
@Composable
private fun PackPieces(selected: Int, onPick: (Int) -> Unit) {
    val state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = (selected - 4).coerceAtLeast(0))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(stringResource(R.string.pack_pieces))
        Spacer(Modifier.width(Space.s))
        androidx.compose.foundation.lazy.LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(29) { i ->
                val n = i + 2
                val sel = n == selected
                Box(
                    Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (sel) Palette.SageDeep else Palette.CardSoft)
                        .clickable { onPick(n) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(n.toString(), style = MaterialTheme.typography.labelLarge, color = if (sel) androidx.compose.ui.graphics.Color.White else Palette.Ink)
                }
            }
        }
    }
}

@Composable
private fun PanelMacro(name: String, v: Double, color: androidx.compose.ui.graphics.Color, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(12.dp).clip(RoundedCornerShape(2.dp)).background(color))
            Spacer(Modifier.width(Space.xs))
            Label(name)
        }
        Text(stringResource(R.string.grams_short, fmtG(v)), style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(60.dp)
            .shadow(4.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .background(Palette.Card)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.headlineMedium.copy(color = if (enabled) Palette.Ink else Palette.Muted))
    }
}
