package com.blacklaunch.calories.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.blacklaunch.calories.R
import com.blacklaunch.calories.data.Settings
import com.blacklaunch.calories.domain.Activity
import com.blacklaunch.calories.domain.Energy
import com.blacklaunch.calories.domain.Goal
import com.blacklaunch.calories.domain.Sex
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space

/** Сегментований перемикач на всю ширину, сегменти однакові. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Palette.CardSoft)
            .padding(Space.xs),
        horizontalArrangement = Arrangement.spacedBy(Space.xs),
    ) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (sel) Palette.Card else Color.Transparent)
                    .clickable { onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(o, style = MaterialTheme.typography.labelMedium, color = if (sel) Palette.Ink else Palette.InkSoft, maxLines = 1, textAlign = TextAlign.Center)
            }
        }
    }
}

/** Рядок вибору з радіо-кружечком: назва + пояснення. */
@Composable
fun ChoiceRow(title: String, sub: String?, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Palette.MintSoft else Palette.Card)
            .clickable(onClick = onClick)
            .padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(Space.m))
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (selected) Palette.SageDeep else Palette.Line),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(if (selected) 8.dp else 16.dp).clip(CircleShape).background(if (selected) Color.White else Palette.Card))
        }
    }
}

@Composable
fun ToggleRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Card)
            .clickable { onChange(!checked) }
            .padding(horizontal = Space.l, vertical = Space.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.width(Space.m))
        Switch(
            checked, onChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Palette.Sage, checkedThumbColor = Color.White,
                uncheckedTrackColor = Palette.Line, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

// ---------- Норма калорій ----------

@Composable
fun NormForm(s: Settings, onChange: (Settings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Segmented(
            listOf(stringResource(R.string.norm_manual), stringResource(R.string.norm_calc)),
            if (s.calculated) 1 else 0,
            { onChange(recalc(s.copy(calculated = it == 1))) },
        )
        AnimatedContent(s.calculated, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "norm") { calc ->
            if (!calc) ManualNorm(s, onChange) else CalcNorm(s, onChange)
        }
    }
}

@Composable
private fun ManualNorm(s: Settings, onChange: (Settings) -> Unit) {
    var text by remember { mutableStateOf(s.kcalGoal.toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Field(
            text,
            { v ->
                text = v
                v.toDoubleOrNull()?.toInt()?.takeIf { it in 800..6000 }?.let { onChange(s.copy(kcalGoal = it)) }
            },
            Modifier.fillMaxWidth(),
            placeholder = "2000",
            number = true,
            big = true,
            suffix = stringResource(R.string.kcal_per_day),
            error = text.toDoubleOrNull()?.toInt()?.let { it !in 800..6000 } ?: true,
        )
        GoalPicker(s) { onChange(it) }
        Text(stringResource(R.string.norm_manual_hint), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun GoalPicker(s: Settings, onChange: (Settings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        Label(stringResource(R.string.goal))
        Segmented(
            listOf(stringResource(R.string.goal_lose), stringResource(R.string.goal_maintain), stringResource(R.string.goal_gain)),
            s.goal.ordinal,
            { onChange(recalc(s.copy(goal = Goal.entries[it]))) },
        )
    }
}

fun recalc(s: Settings): Settings = if (!s.calculated) s else s.copy(
    kcalGoal = Energy.dailyGoal(s.sex, s.age, s.heightCm.toDouble(), s.weightKg.toDouble(), s.activity, s.goal),
    weightKnown = true,
)

@Composable
private fun CalcNorm(s: Settings, onChange: (Settings) -> Unit) {
    var age by remember { mutableStateOf(s.age.toString()) }
    var height by remember { mutableStateOf(s.heightCm.toString()) }
    var weight by remember { mutableStateOf(s.weightKg.toString()) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Segmented(
            listOf(stringResource(R.string.sex_female), stringResource(R.string.sex_male)),
            if (s.sex == Sex.FEMALE) 0 else 1,
            { onChange(recalc(s.copy(sex = if (it == 0) Sex.FEMALE else Sex.MALE))) },
        )
        // Три однакові колонки: вік, зріст, вага.
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            MacroField(stringResource(R.string.age), age, stringResource(R.string.years), Modifier.weight(1f), error = age.toIntOrNull() !in 14..100) { v ->
                age = v; v.toDoubleOrNull()?.toInt()?.takeIf { it in 14..100 }?.let { onChange(recalc(s.copy(age = it))) }
            }
            MacroField(stringResource(R.string.height), height, stringResource(R.string.cm), Modifier.weight(1f), error = height.toDoubleOrNull()?.toInt() !in 120..230) { v ->
                height = v; v.toDoubleOrNull()?.toInt()?.takeIf { it in 120..230 }?.let { onChange(recalc(s.copy(heightCm = it))) }
            }
            MacroField(stringResource(R.string.weight), weight, stringResource(R.string.kg), Modifier.weight(1f), error = weight.toDoubleOrNull()?.toInt() !in 35..250) { v ->
                weight = v; v.toDoubleOrNull()?.toInt()?.takeIf { it in 35..250 }?.let { onChange(recalc(s.copy(weightKg = it))) }
            }
        }
        Label(stringResource(R.string.activity))
        Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
            Activity.entries.forEach { a ->
                val (t, sub) = when (a) {
                    Activity.SEDENTARY -> R.string.act_sedentary to R.string.act_sedentary_sub
                    Activity.LIGHT -> R.string.act_light to R.string.act_light_sub
                    Activity.MODERATE -> R.string.act_moderate to R.string.act_moderate_sub
                    Activity.ACTIVE -> R.string.act_active to R.string.act_active_sub
                    Activity.VERY_ACTIVE -> R.string.act_very to R.string.act_very_sub
                }
                ChoiceRow(stringResource(t), stringResource(sub), s.activity == a) { onChange(recalc(s.copy(activity = a))) }
            }
        }
        GoalPicker(s, onChange)
        // Лише результат: автоматика рахує сама, своя цифра — у режимі «Впишу сам».
        AppCard(Modifier.fillMaxWidth(), color = Palette.MintSoft) {
            Label(stringResource(R.string.your_norm))
            Text(
                stringResource(R.string.kcal_value, fmt(animatedInt(s.kcalGoal.toDouble()))),
                style = MaterialTheme.typography.displayMedium,
            )
            Text(stringResource(R.string.norm_auto_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

// ---------- Білок ----------

@Composable
fun ProteinForm(s: Settings, onChange: (Settings) -> Unit) {
    val auto = Energy.proteinGoal(s.kcalGoal, if (s.weightKnown) s.weightKg.toDouble() else null)
    var text by remember { mutableStateOf(if (s.proteinGoal > 0) s.proteinGoal.toString() else "") }
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        Field(
            text,
            { v -> text = v; onChange(s.copy(proteinGoal = v.toDoubleOrNull()?.toInt()?.coerceIn(0, 400) ?: 0)) },
            Modifier.fillMaxWidth(),
            placeholder = auto.toString(),
            number = true,
            big = true,
            suffix = stringResource(R.string.g_per_day),
        )
        Text(
            stringResource(if (s.weightKnown) R.string.protein_hint_weight else R.string.protein_hint_kcal, auto),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

// ---------- Дієта й небажане ----------

val AVOID_TAGS = listOf("spicy", "tomato", "citrus", "chocolate", "alcohol", "hotdrink", "redfood")

@Composable
fun avoidName(tag: String) = stringResource(
    when (tag) {
        "spicy" -> R.string.avoid_spicy
        "tomato" -> R.string.avoid_tomato
        "citrus" -> R.string.avoid_citrus
        "chocolate" -> R.string.avoid_chocolate
        "alcohol" -> R.string.avoid_alcohol
        "hotdrink" -> R.string.avoid_hotdrink
        else -> R.string.avoid_redfood
    },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DietForm(s: Settings, onChange: (Settings) -> Unit) {
    val d = s.diet
    var words by remember { mutableStateOf(d.avoidWords.joinToString(", ")) }
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        ToggleRow(stringResource(R.string.diet_vegetarian), null, d.vegetarian) { onChange(s.copy(diet = d.copy(vegetarian = it))) }
        ToggleRow(stringResource(R.string.diet_vegan), null, d.vegan) { onChange(s.copy(diet = d.copy(vegan = it))) }
        ToggleRow(stringResource(R.string.diet_keto), stringResource(R.string.diet_keto_sub, s.ketoCarbs), d.keto) { onChange(s.copy(diet = d.copy(keto = it))) }
        ToggleRow(stringResource(R.string.diet_gf), null, d.glutenFree) { onChange(s.copy(diet = d.copy(glutenFree = it))) }
        ToggleRow(stringResource(R.string.diet_lf), null, d.lactoseFree) { onChange(s.copy(diet = d.copy(lactoseFree = it))) }
        ToggleRow(stringResource(R.string.strict_sugar), stringResource(R.string.strict_sugar_sub), d.strictSugar) { onChange(s.copy(diet = d.copy(strictSugar = it))) }
        SectionTitle(stringResource(R.string.avoid_title))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s), verticalArrangement = Arrangement.spacedBy(Space.s)) {
            AVOID_TAGS.forEach { t ->
                Chip(avoidName(t), t in d.avoidTags, onClick = {
                    onChange(s.copy(diet = d.copy(avoidTags = if (t in d.avoidTags) d.avoidTags - t else d.avoidTags + t)))
                })
            }
        }
        Spacer(Modifier.height(Space.xs))
        Field(
            words,
            { v -> words = v; onChange(s.copy(diet = d.copy(avoidWords = v.split(',').map { it.trim() }.filter { it.isNotEmpty() }))) },
            Modifier.fillMaxWidth(),
            placeholder = stringResource(R.string.avoid_words_hint),
        )
        Text(stringResource(R.string.not_medical), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = Space.s))
    }
}

/** Вода: увімкнути, норма (авто з ваги або вручну), скільки додає один тап. */
@Composable
fun WaterForm(s: Settings, onChange: (Settings) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.m)) {
        ToggleRow(stringResource(R.string.water_toggle), stringResource(R.string.water_toggle_sub), s.waterOn) { onChange(s.copy(waterOn = it)) }
        if (s.waterOn) {
            Label(stringResource(R.string.water_goal))
            Segmented(
                listOf(stringResource(R.string.water_auto, waterAmount(s.autoWater)), stringResource(R.string.water_manual)),
                if (s.waterGoalMl > 0) 1 else 0,
                { onChange(s.copy(waterGoalMl = if (it == 1) s.waterGoal else 0)) },
            )
            if (s.waterGoalMl > 0) {
                var text by remember { mutableStateOf(s.waterGoalMl.toString()) }
                Field(
                    text,
                    { v ->
                        text = v
                        v.toIntOrNull()?.takeIf { it in 500..6000 }?.let { onChange(s.copy(waterGoalMl = it)) }
                    },
                    Modifier.fillMaxWidth(),
                    placeholder = "2000",
                    number = true,
                    suffix = stringResource(R.string.water_ml, "").trim(),
                    error = text.toIntOrNull()?.let { it !in 500..6000 } ?: true,
                )
            } else {
                Text(stringResource(R.string.water_auto_hint), style = MaterialTheme.typography.bodySmall)
            }
            Label(stringResource(R.string.water_glass_size))
            val sizes = listOf(200, 250, 300, 330, 500)
            Segmented(sizes.map { fmt(it) }, sizes.indexOf(s.glassMl).coerceAtLeast(0), { onChange(s.copy(glassMl = sizes[it])) })
        }
    }
}
