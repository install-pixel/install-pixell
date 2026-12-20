package com.blacklaunch.calories.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.blacklaunch.calories.R
import com.blacklaunch.calories.domain.Portion
import com.blacklaunch.calories.domain.PortionUnit
import com.blacklaunch.calories.domain.Size

@Composable
fun unitName(u: PortionUnit): String = stringResource(
    when (u) {
        PortionUnit.PIECE -> R.string.unit_piece
        PortionUnit.SLICE -> R.string.unit_slice
        PortionUnit.PLATE -> R.string.unit_plate
        PortionUnit.BOWL -> R.string.unit_bowl
        PortionUnit.HANDFUL -> R.string.unit_handful
        PortionUnit.GLASS -> R.string.unit_glass
        PortionUnit.CUP -> R.string.unit_cup
        PortionUnit.SPOON -> R.string.unit_spoon
        PortionUnit.PORTION -> R.string.unit_portion
        PortionUnit.PACKAGE -> R.string.unit_package
        PortionUnit.GRAMS -> R.string.unit_grams
    },
)

/** Підказка розміру для одиниці: «як долоня» тощо. */
@Composable
fun unitHint(u: PortionUnit): String? = when (u) {
    PortionUnit.PIECE -> stringResource(R.string.hint_piece)
    PortionUnit.SLICE -> stringResource(R.string.hint_slice)
    PortionUnit.PLATE -> stringResource(R.string.hint_plate)
    PortionUnit.BOWL -> stringResource(R.string.hint_bowl)
    PortionUnit.HANDFUL -> stringResource(R.string.hint_handful)
    PortionUnit.GLASS -> stringResource(R.string.hint_glass)
    PortionUnit.CUP -> stringResource(R.string.hint_cup)
    PortionUnit.SPOON -> stringResource(R.string.hint_spoon)
    PortionUnit.PORTION -> stringResource(R.string.hint_portion)
    else -> null
}

fun qtyText(q: Double): String = when {
    q == 0.5 -> "½"
    q % 1.0 == 0.0 -> q.toInt().toString()
    q % 1.0 == 0.5 -> "${q.toInt()}½"
    else -> String.format("%.1f", q)
}

/** Підпис порції без відмінювання: «Тарілка L ×1½ · 420 г». */
@Composable
fun portionLabel(p: Portion): String {
    val g = stringResource(R.string.grams_short, fmtG(p.grams))
    if (p.unit == PortionUnit.GRAMS) return g
    val sb = StringBuilder(unitName(p.unit))
    if (p.unit.sized && p.size != Size.M) sb.append(' ').append(p.size.name)
    if (p.qty != 1.0) sb.append(" ×").append(qtyText(p.qty))
    sb.append(" · ").append(g)
    return sb.toString()
}

@Composable
fun categoryName(cat: String): String = stringResource(
    when (cat) {
        "fruit" -> R.string.cat_fruit
        "veg" -> R.string.cat_veg
        "meat" -> R.string.cat_meat
        "sides" -> R.string.cat_sides
        "bread" -> R.string.cat_bread
        "dairy" -> R.string.cat_dairy
        "salad" -> R.string.cat_salad
        "soup" -> R.string.cat_soup
        "dish" -> R.string.cat_dish
        "sweets" -> R.string.cat_sweets
        "drinks" -> R.string.cat_drinks
        "snacks" -> R.string.cat_snacks
        "extras" -> R.string.cat_extras
        else -> R.string.cat_other
    },
)

/** «250 мл» до літра, далі «1,5 л». */
@Composable
fun waterAmount(ml: Int): String =
    if (ml < 1000) stringResource(R.string.water_ml, fmt(ml))
    else stringResource(R.string.water_l, java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }.format(ml / 1000.0))
