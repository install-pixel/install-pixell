package com.blacklaunch.calories.ui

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
    else -> item.unitGrams
}

private fun portionOf(item: FoodItem, unit: PortionUnit, qty: Double, size: Size): Portion {
    val s = if (unit.sized) size else Size.M
    return Portion(unit, qty, s, gramsFor(item, unit) * qty * s.k)
}

@Composable
fun PortionPanel(vm: AppViewModel, state: PanelState) {
    val item = state.item
    val p = state.portion
    val n = item.per100.scale(p.grams / 100.0)

    // Доступні одиниці: людська одиниця продукту, упаковка, 100 г.
    val units = buildList {
        if (item.unit != PortionUnit.GRAMS && item.unit != PortionUnit.PACKAGE) add(item.unit)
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
        // Одиниця.
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
            units.forEach { u ->
                Chip(
                    unitName(u),
                    selected = p.unit == u,
                    sub = stringResource(R.string.grams_short, fmtG(gramsFor(item, u))),
                    onClick = { vm.setPortion(portionOf(item, u, if (u == p.unit) p.qty else 1.0, p.size)) },
                )
            }
        }

        Spacer(Modifier.height(Space.m))
        // Кількість і розмір — рядки фіксованої висоти, навіть якщо прихований розмір.
        Row(horizontalArrangement = Arrangement.spacedBy(Space.s), modifier = Modifier.fillMaxWidth()) {
            QTY_CHOICES.forEach { q ->
                Chip(
                    qtyText(q),
                    selected = p.unit != PortionUnit.GRAMS && p.qty == q,
                    onClick = { vm.setPortion(portionOf(item, if (p.unit == PortionUnit.GRAMS) units.first() else p.unit, q, p.size)) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(Space.s))
        Box(Modifier.height(44.dp)) {
            if (p.unit.sized) {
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
                            onClick = { vm.setPortion(portionOf(item, p.unit, p.qty, sz)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            } else {
                Text(
                    stringResource(R.string.slider_hint),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.CenterStart),
                )
            }
        }

        // Повзунок у грамах.
        val maxG = maxOf(500.0, gramsFor(item, units.first()) * 3.2).let { ((it / 50).roundToInt() * 50).toFloat() }
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(Space.m))
            Text(
                stringResource(R.string.grams_short, fmtG(p.grams)),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.width(64.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )
        }
        // Підказка розміру — місце зарезервоване.
        Box(Modifier.height(20.dp)) {
            val hint = unitHint(p.unit)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall)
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
