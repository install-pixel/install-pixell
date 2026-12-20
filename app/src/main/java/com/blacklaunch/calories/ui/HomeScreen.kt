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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    val total = entries.total()
    val redKcal = entries.filter { it.health == Health.RED.ordinal }.sumOf { it.kcal }
    val score = DayScore.score(total, settings.kcalGoal, settings.goal, redKcal, settings.sugarLimit)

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
            secondary = SlotAction(stringResource(R.string.tab_barcode_short)) { nav.go(Screen.Add(AddTab.BARCODE)) },
            primary = SlotAction(stringResource(R.string.add), Icons.Filled.Add) { nav.go(Screen.Add()) },
        ),
    )

    val bottom = LocalBottomInset.current
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.xs, bottom = bottom + Space.l),
            verticalArrangement = Arrangement.spacedBy(Space.m),
        ) {
            item(key = "summary") { SummaryCard(settings, total, score) }
            if (settings.helper) item(key = "helper") { HelperBubble(helperText(settings, total, entries)) }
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

        // «Видалено · Повернути» — над нижньою панеллю, нічого не зсуває.
        val deleted = vm.lastDeleted
        LaunchedEffect(deleted) {
            if (deleted != null) {
                delay(4000)
                vm.clearUndo()
            }
        }
        AnimatedVisibility(
            deleted != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottom + Space.s),
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Palette.Ink)
                    .padding(start = Space.l, end = Space.xs, top = Space.xs, bottom = Space.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.deleted), color = Color.White, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.width(Space.s))
                Text(
                    stringResource(R.string.undo),
                    color = Palette.Mint,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable { vm.undoDelete() }.padding(horizontal = Space.m, vertical = Space.s),
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(s: Settings, total: Nutr, score: Float) {
    val goal = s.kcalGoal.coerceAtLeast(1)
    val ratio = (total.kcal / goal).toFloat()
    val gain = s.goal == Goal.GAIN
    val barColor = Palette.calorieBar(ratio, gain)
    val dayColor by animateColorAsState(Palette.dayColor(score), tween(700), label = "day")
    val remaining = goal - total.kcal

    AppCard(
        Modifier
            .fillMaxWidth()
            .shared("summary"),
        padding = 0.dp,
    ) {
        Column(
            Modifier
                .background(Brush.verticalGradient(listOf(dayColor.copy(alpha = 0.22f), Palette.Card)))
                .padding(Space.l),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Лівий верх: з'їдено.
                Column(Modifier.weight(1f)) {
                    Label(stringResource(R.string.eaten))
                    Text(fmt(animatedInt(total.kcal)), style = MaterialTheme.typography.displayLarge)
                    Label(stringResource(R.string.kcal_of, fmt(goal)))
                }
                // Правий верх: кільце із залишком.
                CalorieRing(ratio, barColor, Modifier.size(116.dp).shared("ring")) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val over = remaining < 0
                        Text(
                            fmt(animatedInt(kotlin.math.abs(remaining))),
                            style = MaterialTheme.typography.headlineSmall,
                            color = if (over && !gain) Palette.Coral else Palette.Ink,
                        )
                        Label(stringResource(if (over) R.string.over else R.string.left), size = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(Space.l))
            // Смуга на всю ширину.
            ProgressLine(ratio, barColor, height = 14.dp)
            Spacer(Modifier.height(Space.xs))
            Row {
                Label(stringResource(R.string.percent_of_goal, (ratio * 100).toInt()), modifier = Modifier.weight(1f))
                Label("${fmt(animatedInt(total.kcal))} / ${fmt(goal)}")
            }
            Spacer(Modifier.height(Space.l))
            // Білки / Жири / Вуглеводи — три однакові колонки.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.l)) {
                Macro(stringResource(R.string.protein), total.protein, s.protein, Palette.Protein, Modifier.weight(1f))
                Macro(stringResource(R.string.fat), total.fat, s.fat, Palette.Fat, Modifier.weight(1f))
                Macro(stringResource(if (s.diet.keto) R.string.carbs_keto else R.string.carbs), total.carbs, s.carbs, if (s.diet.keto && total.carbs > s.carbs) Palette.Coral else Palette.Carbs, Modifier.weight(1f))
            }
            Spacer(Modifier.height(Space.m))
            // Солодке — ліміт ВООЗ.
            val sugarRatio = (total.sugar / s.sugarLimit.coerceAtLeast(1)).toFloat()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(stringResource(R.string.sugar), modifier = Modifier.width(88.dp))
                ProgressLine(
                    sugarRatio,
                    if (sugarRatio > 1f) Palette.Coral else if (sugarRatio > 0.8f) Palette.Honey else Palette.Sage,
                    Modifier.weight(1f),
                    height = 6.dp,
                )
                Spacer(Modifier.width(Space.m))
                Label(stringResource(R.string.g_of_g, animatedInt(total.sugar), s.sugarLimit), modifier = Modifier.width(76.dp), style = MaterialTheme.typography.labelMedium.copy(textAlign = androidx.compose.ui.text.style.TextAlign.End))
            }
        }
    }
}

@Composable
private fun Macro(name: String, value: Double, goal: Int, color: Color, modifier: Modifier) {
    Column(modifier) {
        Label(name)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(fmt(animatedInt(value)), style = MaterialTheme.typography.titleLarge)
            Text(" / ${goal} ${stringResource(R.string.g)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 3.dp))
        }
        Spacer(Modifier.height(Space.xs))
        ProgressLine((value / goal.coerceAtLeast(1)).toFloat(), color, height = 6.dp)
    }
}

@Composable
fun HelperBubble(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FoodImage("helper_happy", "🌿", 48.dp, background = Palette.MintSoft)
        Spacer(Modifier.width(Space.m))
        Box(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 18.dp))
                .background(Palette.MintSoft)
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
private fun helperText(s: Settings, total: Nutr, entries: List<Entry>): String {
    val ratio = total.kcal / s.kcalGoal.coerceAtLeast(1)
    val red = entries.filter { it.health == 2 }.sumOf { it.kcal }
    return stringResource(
        when {
            entries.isEmpty() -> R.string.helper_empty
            ratio > 1.05 && s.goal != Goal.GAIN -> R.string.helper_over
            total.sugar > s.sugarLimit -> R.string.helper_sugar
            total.kcal > 0 && red / total.kcal > 0.45 -> R.string.helper_junk
            s.diet.keto && total.carbs > s.carbs -> R.string.helper_keto
            ratio >= 0.85 && ratio <= 1.05 -> R.string.helper_almost
            s.goal == Goal.GAIN && ratio > 1.0 -> R.string.helper_gain_ok
            else -> R.string.helper_good
        },
    )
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
            FoodImage(e.imageKey, e.emoji, 48.dp)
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
