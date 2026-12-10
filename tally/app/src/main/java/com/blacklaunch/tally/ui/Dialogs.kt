package com.blacklaunch.tally.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.tally.R
import com.blacklaunch.tally.TallyViewModel
import com.blacklaunch.tally.calc.Display
import com.blacklaunch.tally.data.TapeEntry
import com.blacklaunch.tally.settings.AppLanguage
import com.blacklaunch.tally.settings.AppSettings
import com.blacklaunch.tally.ui.theme.Oled

/** Рядок вибору: назва, пояснення і галочка, якщо вибрано (вибране — галочкою, не кольором). */
@Composable
fun ChoiceRow(title: String, subtitle: String?, selected: Boolean, tag: String? = null, onClick: () -> Unit) {
    val haptics = LocalHaptics.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { haptics.tap(); onClick() }
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = if (selected) Oled.TextPrimary else Oled.TextSecondary, fontSize = 17.sp)
                // Темна чи світла — маленькою позначкою поруч із назвою.
                if (tag != null) Text(
                    tag,
                    color = Oled.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .border(1.dp, Oled.TextSecondary.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                )
            }
            if (subtitle != null) Text(subtitle, color = Oled.TextSecondary, fontSize = 14.sp)
        }
        GlyphIcon(Glyph.Save, null, tint = SelectedInk.copy(alpha = if (selected) 1f else 0f))
    }
}

/** Меню рядка стрічки (довге натискання) — виїжджає знизу, до пальця. */
@Composable
fun EntryMenu(
    entry: TapeEntry,
    comma: Boolean,
    warehouse: Boolean,
    onDismiss: () -> Unit,
    onInsert: () -> Unit,
    onRepeat: () -> Unit,
    onOpenPallet: () -> Unit,
    onCopy: () -> Unit,
    onLabel: () -> Unit,
    onSelect: () -> Unit,
    onDelete: () -> Unit,
) {
    val pallet = entry.kind == TapeEntry.KIND_PALLET
    val delivery = entry.kind == TapeEntry.KIND_DELIVERY
    val title = when {
        entry.label.isNotEmpty() -> entry.label
        pallet || delivery -> stringResource(R.string.tape_pallet_result, entry.result)
        else -> "= " + Display.number(entry.result, comma)
    }
    SheetDialog(onDismissRequest = onDismiss, title = title, menu = true) {
        when {
            pallet -> if (warehouse) MenuRow(Glyph.Pallet, stringResource(R.string.menu_open_pallet), onOpenPallet)
            delivery -> MenuRow(Glyph.Folder, stringResource(R.string.menu_open_delivery), onOpenPallet)
            else -> {
                MenuRow(Glyph.Plus, stringResource(R.string.menu_insert), onInsert)
                MenuRow(Glyph.Edit, stringResource(R.string.menu_repeat), onRepeat)
            }
        }
        MenuRow(Glyph.Copy, stringResource(R.string.menu_copy), onCopy)
        MenuRow(Glyph.TextT, stringResource(if (entry.label.isEmpty()) R.string.menu_label else R.string.menu_label_edit), onLabel)
        MenuRow(Glyph.Template, stringResource(R.string.menu_select), onSelect)
        MenuRow(Glyph.Delete, stringResource(R.string.delete), onDelete, tone = Tone.Danger)
    }
}

/** Підпис рядка: коротко, що це було («PA 4700410084», «брак», «рампа 3»). */
@Composable
fun LabelDialog(current: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.label_title),
        buttons = {
            SheetButton(stringResource(R.string.help_back), onDismiss)
            SheetButton(stringResource(R.string.done), { onDone(text) }, tone = Tone.Confirm)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetTextField(
                value = text,
                onValueChange = { text = it.take(TallyViewModel.MAX_LABEL) },
                placeholder = stringResource(R.string.label_hint),
                focusRequester = focus,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone(text) }),
            )
            WindowHint(stringResource(R.string.label_desc))
        }
    }
}

/** Сторінки вікна Налаштувань. */
private sealed interface SettingsPage {
    data object Main : SettingsPage
    data object Help : SettingsPage
    data class Topic(val topic: HelpTopic) : SettingsPage
}

private val SettingsPage.depth: Int get() = when (this) {
    SettingsPage.Main -> 0
    SettingsPage.Help -> 1
    is SettingsPage.Topic -> 2
}

private fun SettingsPage.up(): SettingsPage = when (this) {
    is SettingsPage.Topic -> SettingsPage.Help
    else -> SettingsPage.Main
}

/** Теми довідки: назва й докладний текст. */
private enum class HelpTopic(val title: Int, val body: Int, val glyph: Glyph) {
    Tape(R.string.help_tape_t, R.string.help_tape, Glyph.Clock),
    Chains(R.string.help_chains_t, R.string.help_chains, Glyph.Template),
    Percent(R.string.help_percent_t, R.string.help_percent, Glyph.Magic),
    Pallets(R.string.help_pallets_t, R.string.help_pallets, Glyph.Pallet),
    Delivery(R.string.help_delivery_t, R.string.help_delivery, Glyph.Photo),
}

/**
 * Налаштування: довідка, тема (чотири, як в EdgeGlyph), мова (як у телефоні або одна з трьох), екран (рядок
 * стану, вібрація клавіш). Тема міняється одразу; мова — після короткого перезапуску екрана.
 */
@Composable
fun SettingsDialog(
    keyHaptics: Boolean,
    onKeyHaptics: (Boolean) -> Unit,
    warehouse: Boolean,
    onWarehouse: (Boolean) -> Unit,
    vatRate: Int,
    onVatRate: (Int) -> Unit,
    photosBytes: () -> Long,
    onStorageChanged: () -> Unit,
    onDismiss: () -> Unit,
    onLanguageChanged: () -> Unit,
) {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var language by remember { mutableStateOf(settings.language) }
    var page by remember { mutableStateOf<SettingsPage>(SettingsPage.Main) }
    var pageForward by remember { mutableStateOf(true) }
    val current = page
    val back: @Composable () -> Unit = when (current) {
        SettingsPage.Main -> { { SheetButton(stringResource(R.string.help_back), onDismiss) } }
        else -> { { SheetButton(stringResource(R.string.help_back), { page = current.up() }) } }
    }
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(
            when (current) {
                SettingsPage.Main -> R.string.settings
                SettingsPage.Help -> R.string.help
                is SettingsPage.Topic -> current.topic.title
            },
        ),
        buttons = back,
        tall = true,
    ) {
        androidx.activity.compose.BackHandler(enabled = current != SettingsPage.Main) { page = current.up() }
        AnimatedContent(
            targetState = current,
            transitionSpec = {
                pageForward = targetState.depth > initialState.depth
                (androidx.compose.animation.EnterTransition.None togetherWith androidx.compose.animation.ExitTransition.KeepUntilTransitionsFinished)
                    .using(null)
            },
            label = "settingsPage",
        ) { shown ->
            val turn = pageTurn { pageForward }
            when (shown) {
                SettingsPage.Main -> Column(Modifier.fillMaxSize().then(turn).bouncyScroll()) {
                    MenuRow(Glyph.More, stringResource(R.string.help), { page = SettingsPage.Help })
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.settings_style), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(bottom = 4.dp))
                    // Чотири теми, як в EdgeGlyph: дві колекції (назва й настрій), у кожній — темна й світла.
                    listOf(
                        R.string.collection_poise to listOf(ThemeMode.MIDNIGHT to R.string.style_glass_dark_desc, ThemeMode.NORTHERN to R.string.style_glass_light_desc),
                        R.string.collection_chronicle to listOf(ThemeMode.NOIR to R.string.style_tw_dark_desc, ThemeMode.IVORY to R.string.style_tw_light_desc),
                    ).forEach { (collection, modes) ->
                        val (name, mood) = stringResource(collection).split(" — ", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                        Column(Modifier.padding(start = 8.dp, top = 12.dp, bottom = 2.dp)) {
                            Text(name, color = Oled.TextPrimary, fontSize = 20.sp)
                            if (mood.isNotEmpty()) Text(mood, color = Oled.TextSecondary, fontSize = 14.sp)
                        }
                        Column(
                            Modifier
                                .padding(start = 10.dp)
                                .drawBehind {
                                    drawLine(Oled.TextSecondary.copy(alpha = 0.35f), androidx.compose.ui.geometry.Offset(0f, 8.dp.toPx()), androidx.compose.ui.geometry.Offset(0f, size.height - 8.dp.toPx()), 1.dp.toPx())
                                }
                                .padding(start = 6.dp),
                        ) {
                            modes.forEach { (mode, desc) ->
                                val (tag, text) = stringResource(desc).split(": ", limit = 2).let { if (it.size == 2) it[0] to it[1] else null to it[0] }
                                ChoiceRow(themeName(mode), text, selected = AppStyle.mode == mode, tag = tag) {
                                    AppStyle.mode = mode
                                    settings.themeMode = mode
                                }
                            }
                        }
                    }
                    Text(stringResource(R.string.settings_language), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    AppLanguage.entries.forEach { lang ->
                        // Назви мов — кожна своєю мовою, щоб її легко знайти з будь-якої.
                        val title = when (lang) {
                            AppLanguage.System -> stringResource(R.string.lang_system)
                            AppLanguage.Ukrainian -> "Українська"
                            AppLanguage.Polish -> "Polski"
                            AppLanguage.English -> "English"
                        }
                        ChoiceRow(title, null, selected = language == lang) {
                            if (language != lang) {
                                language = lang
                                settings.language = lang
                                onLanguageChanged()
                            }
                        }
                    }
                    Text(stringResource(R.string.settings_screen), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwitchRow(stringResource(R.string.status_hide_title), StatusBar.hidden, subtitle = stringResource(R.string.status_hide_desc)) {
                            StatusBar.hidden = it
                            settings.hideStatusBar = it
                        }
                        SwitchRow(stringResource(R.string.key_haptics_title), keyHaptics, subtitle = stringResource(R.string.key_haptics_desc)) {
                            onKeyHaptics(it)
                        }
                    }
                    Text(stringResource(R.string.settings_calc), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    Column(Modifier.padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwitchRow(stringResource(R.string.warehouse_title), warehouse, subtitle = stringResource(R.string.warehouse_desc)) { onWarehouse(it) }
                    }
                    Text(stringResource(R.string.vat_title), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp))
                    EqualRow(Modifier.padding(horizontal = 8.dp)) {
                        com.blacklaunch.tally.settings.AppSettings.VAT_CHOICES.forEach { r ->
                            ChoiceChip(if (r == 0) stringResource(R.string.vat_off) else "$r %", selected = vatRate == r) { onVatRate(r) }
                        }
                    }
                    if (warehouse) {
                        Text(stringResource(R.string.settings_storage), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                        var historyDays by remember { mutableStateOf(settings.historyDays) }
                        var photoDays by remember { mutableStateOf(settings.photoDays) }
                        Text(stringResource(R.string.storage_history), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
                        EqualRow(Modifier.padding(horizontal = 8.dp)) {
                            com.blacklaunch.tally.settings.AppSettings.HISTORY_CHOICES.forEach { d ->
                                ChoiceChip(androidx.compose.ui.res.pluralStringResource(R.plurals.days_n, d, d), selected = historyDays == d) {
                                    historyDays = d; settings.historyDays = d
                                    if (photoDays > d) { photoDays = d; settings.photoDays = d }
                                    onStorageChanged()
                                }
                            }
                        }
                        Text(stringResource(R.string.storage_photos), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, top = 12.dp, bottom = 6.dp))
                        EqualRow(Modifier.padding(horizontal = 8.dp)) {
                            com.blacklaunch.tally.settings.AppSettings.PHOTO_CHOICES.forEach { d ->
                                ChoiceChip(androidx.compose.ui.res.pluralStringResource(R.plurals.days_n, d, d), selected = photoDays == d) {
                                    photoDays = d; settings.photoDays = d
                                    if (historyDays < d) { historyDays = d.coerceAtLeast(30); settings.historyDays = historyDays }
                                    onStorageChanged()
                                }
                            }
                        }
                        val mb = remember(photoDays, historyDays) { photosBytes() / 1_048_576.0 }
                        WindowHint(stringResource(R.string.storage_used, String.format(java.util.Locale.getDefault(), "%.1f", mb)))
                    }
                    WindowHint(stringResource(R.string.settings_hint))
                }
                SettingsPage.Help -> Column(Modifier.fillMaxSize().then(turn).bouncyScroll()) {
                    HelpTopic.entries.forEach { t -> MenuRow(t.glyph, stringResource(t.title), { page = SettingsPage.Topic(t) }) }
                }
                is SettingsPage.Topic -> Text(
                    stringResource(shown.topic.body),
                    color = Oled.TextPrimary.copy(alpha = 0.9f),
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    modifier = Modifier.fillMaxSize().then(turn).bouncyScroll(),
                )
            }
        }
    }
}

/** Назва теми — як в EdgeGlyph (однакова всіма мовами). */
@Composable
private fun themeName(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.MIDNIGHT -> R.string.style_glass_dark
        ThemeMode.NORTHERN -> R.string.style_glass_light
        ThemeMode.NOIR -> R.string.style_tw_dark
        ThemeMode.IVORY -> R.string.style_tw_light
    },
)
