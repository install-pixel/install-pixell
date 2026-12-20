package com.blacklaunch.calories.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import com.blacklaunch.calories.domain.DayMood
import com.blacklaunch.calories.domain.DayMoodCalc
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.calories.R
import com.blacklaunch.calories.data.Entry
import com.blacklaunch.calories.data.Settings
import com.blacklaunch.calories.data.total
import com.blacklaunch.calories.domain.DayScore
import com.blacklaunch.calories.domain.Goal
import com.blacklaunch.calories.domain.Health
import com.blacklaunch.calories.domain.Nutr
import com.blacklaunch.calories.domain.Portion
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HomeScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val day by vm.day.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val water by vm.water.collectAsStateWithLifecycle()
    val total = entries.total()
    val redKcal = entries.filter { it.health == Health.RED.ordinal }.sumOf { it.kcal }
    val score = DayScore.score(total, settings.kcalGoal, settings.goal, redKcal, settings.sugarLimit)
    val now = rememberNow()
    val hour = if (day == vm.today) now.hour + now.minute / 60.0 else 24.0

    val title = when (day) {
        vm.today -> stringResource(R.string.today)
        vm.today - 1 -> stringResource(R.string.yesterday)
        else -> LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    }
    ScreenBars(
        Screen.Home,
        Bars(
            title = title,
            dayNav = DayNav(onPrev = vm::prevDay, onNext = if (day < vm.today) vm::nextDay else null),
            right = SlotAction(stringResource(R.string.settings), Icons.Filled.Settings) { nav.go(Screen.Settings) },
            // Сканер завжди справа (як і на екрані «Додати»), страви — зліва.
            secondary = SlotAction(stringResource(R.string.tab_dishes), AppIcons.Bowl) { nav.go(Screen.Add(AddTab.DISHES)) },
            tertiary = SlotAction(stringResource(R.string.tab_barcode_short), AppIcons.Barcode) { nav.go(Screen.Add(AddTab.BARCODE)) },
            primary = SlotAction(stringResource(R.string.add), Icons.Filled.Add) { nav.go(Screen.Add()) },
        ),
    )

    val bottom = LocalBottomInset.current
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            // Під кнопкою води — запас, щоб останній запис не ховався.
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = bottom + Space.l + if (settings.waterOn) 60.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            item(key = "summary") { SummaryCard(settings, total, score, hour, water) }
            if (settings.helper) item(key = "helper") {
                HelperBubble(stringResource(Helper.pick(settings, total, entries, history, score, day == vm.today, now.atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli(), hour, water)))
            }
            item(key = "title") {
                Row(Modifier.fillMaxWidth().padding(top = Space.s), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.eaten_list), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(
                        stringResource(R.string.items_count, entries.size),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (entries.isEmpty()) item(key = "empty") { EmptyDay() }
            items(entries, key = { it.id }) { e ->
                EntryRow(e, onClick = { vm.openEdit(e) }, onDelete = { vm.delete(e) }, modifier = Modifier.animateItem())
            }
        }
    }
}

@Composable
private fun SummaryCard(s: Settings, total: Nutr, score: Float, hour: Double, water: Int) {
    val goal = s.kcalGoal.coerceAtLeast(1)
    val ratio = (total.kcal / goal).toFloat()
    val gain = s.goal == Goal.GAIN
    val mood = DayMoodCalc.mood(ratio.toDouble(), s.goal, score, hour)
    val m = Palette.mood(mood)
    val ca by animateColorAsState(m.a, tween(700), label = "ma")
    val cb by animateColorAsState(m.b, tween(700), label = "mb")
    val cc by animateColorAsState(m.c, tween(700), label = "mc")
    val ink by animateColorAsState(m.ink, tween(700), label = "mi")
    val remaining = goal - total.kcal
    val shape = RoundedCornerShape(28.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .shared("summary")
            .shadow(14.dp, shape, ambientColor = cc, spotColor = cc)
            .clip(shape)
            .background(Brush.linearGradient(listOf(ca, cb, cc)))
            .drawBehind {
                // Глянцевий відблиск угорі ліворуч і маленький блік праворуч.
                drawOval(
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent), center = Offset(size.width * 0.25f, 0f), radius = size.width * 0.45f),
                    topLeft = Offset(-size.width * 0.2f, -size.height * 0.35f), size = Size(size.width * 0.9f, size.height * 0.7f),
                )
                drawLine(Color.White.copy(alpha = 0.6f), Offset(size.width - 70.dp.toPx(), 26.dp.toPx()), Offset(size.width - 34.dp.toPx(), 14.dp.toPx()), strokeWidth = 9.dp.toPx(), cap = StrokeCap.Round)
                drawRect(Color.White.copy(alpha = 0.55f), size = Size(size.width, 1.5.dp.toPx()))
            }
            .padding(Space.l + 4.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Кільце із залишком: біла дуга на кольоровому.
                // Обідок води — тонке синє коло довкола кільця калорій.
                Box(Modifier.size(if (s.waterOn) 148.dp else 132.dp), contentAlignment = Alignment.Center) {
                    if (s.waterOn) {
                        CalorieRing((water.toFloat() / s.waterGoal.coerceAtLeast(1)), Palette.Water, Modifier.fillMaxSize(), stroke = 5.dp, track = Color.White.copy(alpha = 0.35f))
                    }
                    CalorieRing(ratio, Color.White, Modifier.size(if (s.waterOn) 128.dp else 132.dp).shared("ring"), stroke = 14.dp, track = Color.White.copy(alpha = 0.3f)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            val over = remaining < 0
                            Text(fmt(animatedInt(kotlin.math.abs(remaining))), style = MaterialTheme.typography.headlineMedium, color = ink)
                            Label(stringResource(if (over) R.string.over else R.string.left), size = 12.sp, color = ink.copy(alpha = 0.75f))
                        }
                    }
                }
                Spacer(Modifier.width(Space.l + 2.dp))
                Column(Modifier.weight(1f)) {
                    Label(stringResource(R.string.eaten), color = ink.copy(alpha = 0.75f))
                    Text(fmt(animatedInt(total.kcal)), style = MaterialTheme.typography.displayLarge, color = ink)
                    Label(stringResource(R.string.kcal_of, fmt(goal)), color = ink.copy(alpha = 0.75f))
                    Spacer(Modifier.height(Space.s))
                    AnimatedContent(mood, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "mood") { md ->
                        Text(
                            stringResource(
                                when (md) {
                                    DayMood.GOOD -> R.string.mood_good
                                    DayMood.LOW -> R.string.mood_low
                                    DayMood.WARN -> R.string.mood_warn
                                    DayMood.OVER -> if (gain) R.string.mood_warn else R.string.mood_over
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                            color = ink,
                            maxLines = 1,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.6f)).padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    if (s.waterOn) {
                        Spacer(Modifier.height(Space.xs + 2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(AppIcons.Drop, null, tint = Palette.Water, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            val ws = com.blacklaunch.calories.domain.WaterLimits.state(water, s.waterGoal)
                            Label(
                                stringResource(R.string.water_of, waterAmount(water), waterAmount(s.waterGoal)) + if (ws == com.blacklaunch.calories.domain.WaterState.DONE) " ✓" else "",
                                color = if (ws == com.blacklaunch.calories.domain.WaterState.MUCH) Palette.Coral else ink,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(Space.l))
            // Білки / Жири / Вуглеводи — три однакові напівпрозорі плашки.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Macro(stringResource(R.string.protein), total.protein, s.protein, Palette.Protein, Modifier.weight(1f))
                Macro(stringResource(R.string.fat), total.fat, s.fat, Palette.Fat, Modifier.weight(1f))
                Macro(stringResource(if (s.diet.keto) R.string.carbs_keto else R.string.carbs), total.carbs, s.carbs, if (s.diet.keto && total.carbs > s.carbs) Palette.Coral else Palette.Carbs, Modifier.weight(1f))
            }
            Spacer(Modifier.height(Space.s))
            // Солодке — ліміт ВООЗ.
            val sugarRatio = (total.sugar / s.sugarLimit.coerceAtLeast(1)).toFloat()
            Row(
                Modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.7f)).padding(horizontal = Space.m, vertical = Space.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Label(stringResource(R.string.sugar), color = Palette.Ink, modifier = Modifier.width(72.dp))
                ProgressLine(
                    sugarRatio,
                    if (sugarRatio > 1f) Palette.Coral else if (sugarRatio > 0.8f) Palette.Honey else Palette.Sage,
                    Modifier.weight(1f),
                    height = 8.dp,
                )
                Spacer(Modifier.width(Space.m))
                Label(stringResource(R.string.g_of_g, animatedInt(total.sugar), s.sugarLimit), color = Palette.Ink, modifier = Modifier.width(76.dp), style = MaterialTheme.typography.labelMedium.copy(textAlign = androidx.compose.ui.text.style.TextAlign.End))
            }
        }
    }
}

@Composable
private fun Macro(name: String, value: Double, goal: Int, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.7f)).padding(horizontal = 10.dp, vertical = Space.s)) {
        Label(name, color = color)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(fmt(animatedInt(value)), style = MaterialTheme.typography.titleLarge)
            Text(" / ${goal} ${stringResource(R.string.g)}", style = MaterialTheme.typography.bodySmall, maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
        }
        Spacer(Modifier.height(Space.xs))
        ProgressLine((value / goal.coerceAtLeast(1)).toFloat(), color, height = 5.dp, track = color.copy(alpha = 0.15f))
    }
}

@Composable
fun HelperBubble(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(Palette.HelperTop, Palette.HelperBottom))),
            contentAlignment = Alignment.Center,
        ) { FoodImage("helper_happy", "🌿", 40.dp, background = Color.Transparent) }
        Spacer(Modifier.width(Space.m))
        Box(
            Modifier
                .weight(1f)
                .shadow(4.dp, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp), ambientColor = Color(0x22745A2A), spotColor = Color(0x22745A2A))
                .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp))
                .background(Palette.Card)
                .heightIn(min = 48.dp)
                .padding(horizontal = Space.l, vertical = Space.m),
            contentAlignment = Alignment.CenterStart,
        ) {
            AnimatedContent(text, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "helper") {
                Text(it, style = MaterialTheme.typography.bodyMedium, minLines = 2)
            }
        }
    }
}

@Composable
private fun EmptyDay() {
    Column(Modifier.fillMaxWidth().padding(vertical = Space.xxl), horizontalAlignment = Alignment.CenterHorizontally) {
        FoodImage("empty_plate", "🍽️", 88.dp, background = Palette.CardSoft)
        Spacer(Modifier.height(Space.m))
        Text(stringResource(R.string.empty_day), style = MaterialTheme.typography.bodyMedium.copy(color = Palette.InkSoft))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryRow(e: Entry, onClick: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = {
        if (it != SwipeToDismissBoxValue.Settled) onDelete()
        it != SwipeToDismissBoxValue.Settled
    })
    SwipeToDismissBox(
        state,
        modifier = modifier,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).background(Palette.CoralSoft).padding(horizontal = Space.xl),
                contentAlignment = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) { Icon(Icons.Filled.Delete, null, tint = Palette.Coral) }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(Palette.Card)
                .clickable(onClick = onClick)
                .padding(horizontal = Space.m, vertical = Space.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FoodImage(e.imageKey ?: remember(e.name) { com.blacklaunch.calories.domain.ImageGuess.guess(e.name) }, e.emoji, 48.dp)
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Text(e.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(portionLabel(Portion.decode(e.portion, e.grams)), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Spacer(Modifier.width(Space.s))
            Column(horizontalAlignment = Alignment.End) {
                Text(fmt(e.kcal), style = MaterialTheme.typography.titleMedium)
                Label(stringResource(R.string.kcal), size = 11.sp)
            }
            Spacer(Modifier.width(Space.m))
            Box(Modifier.size(8.dp, 32.dp).clip(CircleShape).background(Palette.health(Health.entries[e.health.coerceIn(0, 2)])))
        }
    }
}
