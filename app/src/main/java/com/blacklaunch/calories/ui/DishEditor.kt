package com.blacklaunch.calories.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blacklaunch.calories.R
import com.blacklaunch.calories.domain.Nutr
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space

/** Чернетка «Моєї страви» — живе у ViewModel, щоб панель порції могла додавати компоненти. */
class DishDraft {
    var id by mutableStateOf(-1L)
    var name by mutableStateOf("")
    val parts = mutableStateListOf<DishPart>()

    fun reset(id: Long, name: String, parts: List<DishPart>) {
        this.id = id
        this.name = name
        this.parts.clear()
        this.parts.addAll(parts)
    }

    fun apply(state: PanelState, part: DishPart) {
        if (state.mode == PanelMode.DISH_EDIT && state.index in parts.indices) parts[state.index] = part
        else parts.add(part)
    }

    val total: Nutr get() = parts.fold(Nutr()) { a, p -> a + p.item.per100.scale(p.portion.grams / 100.0) }
    val grams: Double get() = parts.sumOf { it.portion.grams }
}

@Composable
fun DishEditorScreen(vm: AppViewModel, screen: Screen.DishEditor) {
    val nav = LocalNav.current
    val draft = vm.dishDraft
    var picking by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(AddTab.CATEGORIES) }

    LaunchedEffect(screen.id) {
        if (draft.id != screen.id) {
            val loaded = if (screen.id > 0) vm.loadDish(screen.id) else null
            draft.reset(screen.id, loaded?.first?.name ?: "", loaded?.second ?: emptyList())
        }
    }

    val valid = draft.name.isNotBlank() && draft.parts.isNotEmpty()
    ScreenBars(
        screen,
        Bars(
            title = stringResource(if (screen.id > 0) R.string.edit_dish else R.string.new_dish),
            back = { if (picking) picking = false else { draft.id = -1; nav.back() } },
            right = if (screen.id > 0) SlotAction(stringResource(R.string.delete), Icons.Filled.Delete) {
                vm.deleteDish(screen.id); draft.id = -1; nav.back()
            } else null,
            tertiary = SlotAction(
                stringResource(if (picking) R.string.to_list else R.string.add_part),
                if (picking) AppIcons.ListIcon else AppIcons.Plus,
            ) { picking = !picking },
            primary = SlotAction(stringResource(R.string.save_dish), Icons.Filled.Check, enabled = valid) {
                vm.saveDish(screen.id, draft.name, draft.parts.toList())
                draft.id = -1
                nav.back()
            },
        ),
    )

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = Space.screen)) {
            Field(draft.name, { draft.name = it }, Modifier.fillMaxWidth(), placeholder = stringResource(R.string.dish_name))
            Spacer(Modifier.height(Space.m))
            val t = draft.total
            AppCard(Modifier.fillMaxWidth(), padding = Space.m) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Label(stringResource(R.string.dish_total))
                        Text(stringResource(R.string.kcal_value, fmt(animatedInt(t.kcal))), style = MaterialTheme.typography.titleLarge)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Label(stringResource(R.string.dish_weight))
                        Text(stringResource(R.string.grams_short, fmt(draft.grams)), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
        Spacer(Modifier.height(Space.m))
        if (picking) {
            FoodBrowser(
                vm = vm,
                tabs = listOf(AddTab.CATEGORIES, AddTab.RECENT, AddTab.BARCODE),
                tab = tab,
                onTab = { tab = it },
                onPick = { item, origin, _ -> vm.openAdd(item, null, origin, forDish = true) },
                forDish = true,
            )
        } else {
            val bottom = LocalBottomInset.current
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = Space.screen, end = Space.screen, bottom = bottom + Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.s),
            ) {
                if (draft.parts.isEmpty()) {
                    Text(
                        stringResource(R.string.dish_empty),
                        style = MaterialTheme.typography.bodyMedium.copy(color = Palette.InkSoft),
                        modifier = Modifier.padding(vertical = Space.xl),
                    )
                }
                draft.parts.forEachIndexed { i, part ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Palette.Card)
                            .clickable { vm.openDishPart(i, part) }
                            .padding(horizontal = Space.m, vertical = Space.s),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FoodImage(part.item.imageKey, part.item.emoji, 44.dp)
                        Spacer(Modifier.width(Space.m))
                        Column(Modifier.weight(1f)) {
                            Text(part.item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(portionLabel(part.portion), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        Text(fmt(part.item.per100.kcal * part.portion.grams / 100), style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.width(Space.s))
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).clickable { draft.parts.removeAt(i) },
                            contentAlignment = Alignment.Center,
                        ) { Icon(Icons.Filled.Close, stringResource(R.string.delete), tint = Palette.Muted, modifier = Modifier.size(18.dp)) }
                    }
                }
            }
        }
    }
}
