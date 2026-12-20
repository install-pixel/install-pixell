package com.blacklaunch.calories.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.calories.R
import com.blacklaunch.calories.data.Categories
import com.blacklaunch.calories.data.FoodItem
import com.blacklaunch.calories.data.total
import com.blacklaunch.calories.domain.Goal
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space

/** Вкладки додавання — за частотою використання. */
enum class AddTab { RECENT, CATEGORIES, DISHES, BARCODE, LABEL, MANUAL }

@Composable
fun AddScreen(vm: AppViewModel, screen: Screen.Add) {
    val nav = LocalNav.current
    var tab by rememberSaveable { mutableStateOf(screen.tab) }
    var manual by rememberSaveable(stateSaver = ManualForm.Saver) { mutableStateOf(ManualForm()) }
    /** Штрих-код, який несемо зі сканера на фото етикетки. */
    var labelCode by rememberSaveable { mutableStateOf("") }

    val done = stringResource(R.string.done)
    val addManual = stringResource(R.string.add)
    val manualValid = manual.valid
    ScreenBars(
        screen,
        Bars(
            title = stringResource(R.string.add_food),
            back = { nav.back() },
            tertiary = if (tab != AddTab.BARCODE) SlotAction(stringResource(R.string.tab_barcode_short), AppIcons.Barcode) { tab = AddTab.BARCODE } else null,
            primary = if (tab == AddTab.MANUAL && vm.searchQuery.isBlank())
                SlotAction(addManual, Icons.Filled.Add, enabled = manualValid) {
                    if (manual.fromLabel) {
                        // З етикетки — на 100 г: зберегти й відкрити панель, щоб вибрати, скільки з'їв.
                        vm.addLabelFood(manual)
                        manual = ManualForm()
                        labelCode = ""
                        tab = AddTab.RECENT
                    } else {
                        vm.addManual(manual.name, manual.kcal!!, manual.grams, manual.p, manual.f, manual.c, manual.code)
                        manual = ManualForm()
                        nav.back()
                    }
                }
            else SlotAction(done, Icons.Filled.Check) { vm.search(""); nav.back() },
        ),
    )

    Column(Modifier.fillMaxSize()) {
        MiniSummary(vm, Modifier.padding(horizontal = Space.screen))
        Spacer(Modifier.height(Space.m))
        FoodBrowser(
            vm = vm,
            tabs = AddTab.entries,
            tab = tab,
            onTab = { tab = it },
            onPick = { item, origin, portion -> vm.openAdd(item, portion, origin) },
            manual = manual,
            onManual = { manual = it },
            onManualCode = { code -> manual = manual.copy(code = code); tab = AddTab.MANUAL },
            labelCode = labelCode,
            onLabelCode = { code -> labelCode = code; tab = AddTab.LABEL },
            onLabel = { v -> manual = ManualForm.fromLabel(v, labelCode); tab = AddTab.MANUAL },
        )
    }
}

/** Мала зведена картка: «перетікає» з великої на головному екрані. */
@Composable
fun MiniSummary(vm: AppViewModel, modifier: Modifier = Modifier) {
    val s by vm.settings.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val total = entries.total()
    val ratio = (total.kcal / s.kcalGoal.coerceAtLeast(1)).toFloat()
    val left = s.kcalGoal - total.kcal
    AppCard(modifier.fillMaxWidth().shared("summary"), padding = Space.m) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalorieRing(ratio, Palette.calorieBar(ratio, s.goal == Goal.GAIN), Modifier.size(44.dp).shared("ring"), stroke = 6.dp)
            Spacer(Modifier.width(Space.m))
            Column(Modifier.weight(1f)) {
                Label(stringResource(if (left >= 0) R.string.left_today else R.string.over_today))
                Text(
                    stringResource(R.string.kcal_value, fmt(animatedInt(kotlin.math.abs(left)))),
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Label(stringResource(R.string.eaten))
                Text(fmt(animatedInt(total.kcal)), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/**
 * Переглядач продуктів: пошук + вкладки. Використовується і на екрані «Додати»,
 * і в редакторі «Моєї страви» (там — менше вкладок).
 */
@Composable
fun FoodBrowser(
    vm: AppViewModel,
    tabs: List<AddTab>,
    tab: AddTab,
    onTab: (AddTab) -> Unit,
    onPick: (FoodItem, String, com.blacklaunch.calories.domain.Portion?) -> Unit,
    manual: ManualForm = ManualForm(),
    onManual: (ManualForm) -> Unit = {},
    /** Невідомий штрих-код → «Вручну» з цим кодом; null — вкладки «Вручну» немає. */
    onManualCode: ((String) -> Unit)? = null,
    labelCode: String = "",
    onLabelCode: ((String) -> Unit)? = null,
    /** Цифри з етикетки; null — вкладки «Етикетка» тут немає. */
    onLabel: ((com.blacklaunch.calories.domain.LabelValues) -> Unit)? = null,
    forDish: Boolean = false,
) {
    val nav = LocalNav.current
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = category != null && vm.panel == null) { category = null }

    Column(Modifier.fillMaxSize()) {
        SearchField(vm.searchQuery, vm::search, Modifier.padding(horizontal = Space.screen))
        Spacer(Modifier.height(Space.m))
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Space.screen),
            horizontalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            tabs.forEach { t ->
                Chip(tabName(t), selected = t == tab && vm.searchQuery.isBlank(), onClick = { vm.search(""); onTab(t) })
            }
        }
        Spacer(Modifier.height(Space.s))

        val mode = if (vm.searchQuery.isNotBlank()) "search" else tab.name + (if (tab == AddTab.CATEGORIES) category ?: "" else "")
        AnimatedContent(mode, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) }, label = "browser", modifier = Modifier.weight(1f)) { m ->
            when {
                m == "search" -> FoodGrid(vm.searchResults, empty = stringResource(R.string.nothing_found), onPick = { onPick(it, "s", null) })
                tab == AddTab.RECENT -> {
                    val recents by vm.recents.collectAsStateWithLifecycle()
                    FoodGrid(
                        recents.map { it.item },
                        empty = stringResource(R.string.recent_empty),
                        onPick = { item -> onPick(item, "r", if (forDish) null else recents.firstOrNull { it.item.ref == item.ref }?.last) },
                    )
                }
                tab == AddTab.CATEGORIES && category == null -> CategoryGrid { category = it; vm.openCategory(it) }
                tab == AddTab.CATEGORIES -> FoodGrid(
                    vm.categoryItems,
                    header = { CategoryHeader(category!!) { category = null } },
                    onPick = { onPick(it, "c", null) },
                )
                tab == AddTab.DISHES -> {
                    val dishes by vm.dishes.collectAsStateWithLifecycle()
                    FoodGrid(
                        dishes.map { it.second },
                        empty = stringResource(R.string.dishes_empty),
                        leading = { NewDishTile { nav.go(Screen.DishEditor(0)) } },
                        onPick = { onPick(it, "d", null) },
                        onLongPick = { item -> nav.go(Screen.DishEditor(item.ref.removePrefix("d:").toLong())) },
                    )
                }
                tab == AddTab.BARCODE -> BarcodeTab(vm, onFound = { onPick(it, "b", null) }, onManual = onManualCode, onLabel = onLabelCode)
                tab == AddTab.LABEL -> if (onLabel != null) LabelTab(labelCode, onLabel) else SoonCard("🏷️", stringResource(R.string.label_soon))
                else -> ManualTab(manual, onManual)
            }
        }
    }
}

@Composable
fun tabName(t: AddTab) = stringResource(
    when (t) {
        AddTab.RECENT -> R.string.tab_recent
        AddTab.CATEGORIES -> R.string.tab_categories
        AddTab.DISHES -> R.string.tab_dishes
        AddTab.BARCODE -> R.string.tab_barcode
        AddTab.LABEL -> R.string.tab_label
        AddTab.MANUAL -> R.string.tab_manual
    },
)

@Composable
private fun SearchField(value: String, onValue: (String) -> Unit, modifier: Modifier) {
    Field(
        value, onValue, modifier.fillMaxWidth(),
        placeholder = stringResource(R.string.search_hint),
        leading = { Icon(Icons.Filled.Search, null, tint = Palette.Muted, modifier = Modifier.size(22.dp)) },
        trailing = {
            // Місце під «очистити» є завжди — поле не змінює розмір.
            Box(
                Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(enabled = value.isNotEmpty()) { onValue("") },
                contentAlignment = Alignment.Center,
            ) {
                if (value.isNotEmpty()) Icon(Icons.Filled.Close, stringResource(R.string.clear), tint = Palette.InkSoft, modifier = Modifier.size(20.dp))
            }
        },
    )
}

@Composable
fun FoodGrid(
    items: List<FoodItem>,
    empty: String = "",
    header: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    onPick: (FoodItem) -> Unit,
    onLongPick: ((FoodItem) -> Unit)? = null,
) {
    val bottom = LocalBottomInset.current
    LazyVerticalGrid(
        GridCells.Fixed(3),
        contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.s, bottom = bottom + Space.l),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.m),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (header != null) item(span = { GridItemSpan(maxLineSpan) }) { header() }
        if (leading != null) item { leading() }
        if (items.isEmpty() && empty.isNotEmpty() && leading == null) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    empty,
                    style = MaterialTheme.typography.bodyMedium.copy(color = Palette.InkSoft),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = Space.xxl, horizontal = Space.l),
                )
            }
        }
        items(items, key = { it.ref }) { item ->
            FoodTile(
                name = item.name,
                imageKey = item.imageKey,
                emoji = item.emoji,
                caption = stringResource(R.string.kcal_value, fmt(item.unitKcal)) + " · " + unitShort(item),
                health = item.health,
                warn = item.warn,
                onClick = { onPick(item) },
                onLongClick = onLongPick?.let { { it(item) } },
            )
        }
    }
}

@Composable
private fun unitShort(item: FoodItem): String =
    if (item.unit == com.blacklaunch.calories.domain.PortionUnit.GRAMS) stringResource(R.string.grams_short, "100")
    else stringResource(R.string.grams_short, fmtG(item.unitGrams))

@Composable
private fun CategoryGrid(onPick: (String) -> Unit) {
    val bottom = LocalBottomInset.current
    LazyVerticalGrid(
        GridCells.Fixed(3),
        contentPadding = PaddingValues(start = Space.screen, end = Space.screen, top = Space.s, bottom = bottom + Space.l),
        horizontalArrangement = Arrangement.spacedBy(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.m),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(Categories.all) { cat ->
            Column(
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .background(Palette.Card)
                    .clickable { onPick(cat) }
                    .padding(vertical = Space.l, horizontal = Space.s),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                FoodImage("cat_$cat", Categories.emoji(cat), 64.dp, background = Palette.MintSoft)
                Spacer(Modifier.height(Space.s))
                Text(
                    categoryName(cat),
                    style = MaterialTheme.typography.labelMedium,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    minLines = 2,
                )
            }
        }
    }
}

@Composable
private fun CategoryHeader(cat: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack).padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, tint = Palette.Ink)
        Spacer(Modifier.width(Space.xs))
        Text(categoryName(cat), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun NewDishTile(onClick: () -> Unit) {
    Column(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Palette.MintSoft)
            .clickable(onClick = onClick)
            .padding(top = Space.m, start = Space.s, end = Space.s, bottom = Space.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).clip(RoundedCornerShape(32.dp)).background(Palette.Card), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Add, null, tint = Palette.SageDeep, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(Space.s))
        Text(stringResource(R.string.new_dish), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2, minLines = 2)
        Spacer(Modifier.height(Space.xs))
        Text(" ", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun SoonCard(emoji: String, text: String) {
    Column(
        Modifier.fillMaxWidth().padding(Space.screen),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppCard(Modifier.fillMaxWidth()) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(emoji, fontSize = 48.sp)
                Spacer(Modifier.height(Space.m))
                Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            }
        }
    }
}

// ---------- Вручну ----------

data class ManualForm(
    val name: String = "",
    val kcalText: String = "",
    val gramsText: String = "",
    val pText: String = "",
    val fText: String = "",
    val cText: String = "",
    /** Штрих-код, якого не знайшли: збережеться з продуктом, наступного разу знайдеться. */
    val code: String = "",
    val sugarText: String = "",
    val sfText: String = "",
    val saltText: String = "",
    /** Цифри з етикетки — на 100 г; після «Додати» відкривається панель порції. */
    val fromLabel: Boolean = false,
) {
    val kcal get() = kcalText.toDoubleOrNull()
    val grams get() = gramsText.toDoubleOrNull()
    val p get() = pText.toDoubleOrNull()
    val f get() = fText.toDoubleOrNull()
    val c get() = cText.toDoubleOrNull()
    val valid get() = name.isNotBlank() && (kcal ?: 0.0) > 0
    val sugar get() = sugarText.toDoubleOrNull()
    val sf get() = sfText.toDoubleOrNull()
    val salt get() = saltText.toDoubleOrNull()
    val suspicious get() = com.blacklaunch.calories.domain.LabelValues(kcal, p, f, null, c).suspicious

    companion object {
        val Saver = androidx.compose.runtime.saveable.listSaver<ManualForm, String>(
            save = { listOf(it.name, it.kcalText, it.gramsText, it.pText, it.fText, it.cText, it.code, it.sugarText, it.sfText, it.saltText, if (it.fromLabel) "1" else "") },
            restore = { ManualForm(it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7], it[8], it[9], it[10] == "1") },
        )

        private fun t(v: Double?) = v?.let { if (it % 1.0 == 0.0) it.toInt().toString() else "%.1f".format(java.util.Locale.ROOT, it) } ?: ""

        fun fromLabel(v: com.blacklaunch.calories.domain.LabelValues, code: String) = ManualForm(
            kcalText = v.kcal?.let { Math.round(it).toString() } ?: "", gramsText = "100",
            pText = t(v.protein), fText = t(v.fat), cText = t(v.carbs), code = code,
            sugarText = t(v.sugar), sfText = t(v.satFat), saltText = t(v.salt), fromLabel = true,
        )
    }
}

@Composable
private fun ManualTab(form: ManualForm, onChange: (ManualForm) -> Unit) {
    val bottom = LocalBottomInset.current
    val g = stringResource(R.string.g)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, top = Space.s, bottom = bottom + Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        if (form.code.isNotEmpty()) Label(stringResource(R.string.manual_code, form.code))
        Field(form.name, { onChange(form.copy(name = it)) }, Modifier.fillMaxWidth(), placeholder = stringResource(R.string.manual_name))
        if (form.fromLabel) {
            Label(stringResource(R.string.label_from), color = Palette.SageDeep)
            if (form.suspicious) Label(stringResource(R.string.label_suspicious), color = Palette.Coral)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            Field(form.kcalText, { onChange(form.copy(kcalText = it)) }, Modifier.weight(1f), placeholder = "0", number = true, suffix = stringResource(R.string.kcal))
            if (!form.fromLabel) Field(form.gramsText, { onChange(form.copy(gramsText = it)) }, Modifier.weight(1f), placeholder = stringResource(R.string.manual_grams), number = true, suffix = g)
        }
        if (!form.fromLabel) Label(stringResource(R.string.manual_optional))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            MacroField(stringResource(R.string.protein), form.pText, g, Modifier.weight(1f)) { onChange(form.copy(pText = it)) }
            MacroField(stringResource(R.string.fat), form.fText, g, Modifier.weight(1f)) { onChange(form.copy(fText = it)) }
            MacroField(stringResource(R.string.carbs), form.cText, g, Modifier.weight(1f)) { onChange(form.copy(cText = it)) }
        }
        if (form.fromLabel) Row(horizontalArrangement = Arrangement.spacedBy(Space.m)) {
            MacroField(stringResource(R.string.sugar), form.sugarText, g, Modifier.weight(1f)) { onChange(form.copy(sugarText = it)) }
            MacroField(stringResource(R.string.sat_fat), form.sfText, g, Modifier.weight(1f)) { onChange(form.copy(sfText = it)) }
            MacroField(stringResource(R.string.salt), form.saltText, g, Modifier.weight(1f)) { onChange(form.copy(saltText = it)) }
        }
        Text(stringResource(if (form.fromLabel) R.string.label_manual_hint else R.string.manual_hint), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun MacroField(label: String, value: String, suffix: String, modifier: Modifier, error: Boolean = false, onValue: (String) -> Unit) {
    Column(modifier) {
        Label(label, modifier = Modifier.padding(start = Space.xs, bottom = Space.xs))
        Field(value, onValue, Modifier.fillMaxWidth(), placeholder = "0", number = true, suffix = suffix, error = error)
    }
}
