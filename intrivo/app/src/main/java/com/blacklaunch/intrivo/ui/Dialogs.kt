package com.blacklaunch.intrivo.ui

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
import com.blacklaunch.intrivo.R
import com.blacklaunch.intrivo.settings.AppLanguage
import com.blacklaunch.intrivo.settings.AppSettings
import com.blacklaunch.intrivo.ui.theme.Oled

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

/** Сторінки вікна Налаштувань. */
private sealed interface SettingsPage {
    data object Main : SettingsPage
    data object Help : SettingsPage
    data object Scanner : SettingsPage
    data class Topic(val topic: HelpTopic) : SettingsPage
}

private val SettingsPage.depth: Int get() = when (this) {
    SettingsPage.Main -> 0
    SettingsPage.Help -> 1
    SettingsPage.Scanner -> 1
    is SettingsPage.Topic -> 2
}

private fun SettingsPage.up(): SettingsPage = when (this) {
    is SettingsPage.Topic -> SettingsPage.Help
    else -> SettingsPage.Main
}

/** Теми довідки: назва й докладний текст. */
/** Довідка вся в одному місці (з 0.9.4): приймання, калькулятор (Tally) і «Новий продукт» (INTAKE). [part]: 0 / 1 / 2. */
private enum class HelpTopic(val title: Int, val body: Int, val glyph: Glyph, val part: Int = 0) {
    News(R.string.news_title, R.string.news_body, Glyph.Star),
    Delivery(R.string.help_delivery_t, R.string.help_delivery, Glyph.Photo),
    Codes(R.string.help_codes_t, R.string.help_codes, Glyph.Pallet),
    Tape(R.string.tl_help_tape_t, R.string.tl_help_tape, Glyph.Clock, 1),
    Chains(R.string.tl_help_chains_t, R.string.tl_help_chains, Glyph.Template, 1),
    Percent(R.string.tl_help_percent_t, R.string.tl_help_percent, Glyph.Magic, 1),
    Copy(R.string.tl_help_copy_t, R.string.tl_help_copy, Glyph.Copy, 1),
    Pallets(R.string.tl_help_pallets_t, R.string.tl_help_pallets, Glyph.Pallet, 1),
    Input(R.string.ik_help_input_t, R.string.ik_help_input, Glyph.Box, 2),
    Limits(R.string.ik_help_limits_t, R.string.ik_help_limits, Glyph.Pallet, 2),
    Layout(R.string.ik_help_layout_t, R.string.ik_help_layout, Glyph.Grid, 2),
    Result(R.string.ik_help_result_t, R.string.ik_help_result, Glyph.Template, 2),
    History(R.string.ik_help_history_t, R.string.ik_help_history, Glyph.Clock, 2),
}

/**
 * Налаштування: довідка, тема (чотири, як в EdgeGlyph), мова (як у телефоні або одна з трьох), екран (рядок
 * стану, вібрація клавіш). Тема міняється одразу; мова — після короткого перезапуску екрана.
 */
@Composable
fun SettingsDialog(
    photosBytes: () -> Long,
    onStorageChanged: () -> Unit,
    onDismiss: () -> Unit,
    onLanguageChanged: () -> Unit,
) {
    val context = LocalContext.current
    val settings = remember { AppSettings(context) }
    var language by remember { mutableStateOf(settings.language) }
    var page by remember { mutableStateOf<SettingsPage>(SettingsPage.Main) }
    var enterMode by remember { mutableStateOf(settings.enterMode) }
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
                SettingsPage.Scanner -> R.string.scanner_test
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
                    MenuRow(Glyph.Bookmark, stringResource(R.string.help), { page = SettingsPage.Help })
                    Spacer(Modifier.height(12.dp))
                    // Підпис (з 0.9.6.1 — у загальних): сам підставляється в бланк нового продукту й протокол браку / надлишку.
                    val signerPrefs = androidx.compose.ui.platform.LocalContext.current.let { remember { com.blacklaunch.intrivo.intake.settings.AppSettings(it) } }
                    var signer by remember { mutableStateOf(signerPrefs.signer) }
                    Text(stringResource(R.string.settings_signer), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(bottom = 8.dp))
                    SheetTextField(
                        value = signer,
                        onValueChange = { v ->
                            signer = v.take(60)
                            signerPrefs.signer = signer.trim()
                            com.blacklaunch.intrivo.intake.ui.FormSigner.name = signer.trim()
                        },
                        placeholder = stringResource(R.string.ik_signer_hint),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = androidx.compose.ui.text.input.KeyboardCapitalization.Words, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    )
                    FieldHint(stringResource(R.string.settings_signer_hint), Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(16.dp))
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
                        SwitchRow(stringResource(R.string.helper_title), Helper.on, subtitle = stringResource(R.string.helper_desc)) {
                            Helper.on = it
                            settings.helper = it
                        }
                        // Вібрація клавіш калькулятора (з 0.9.4 — тут, а не в самому калькуляторі).
                        val calcSettings = remember { com.blacklaunch.intrivo.tally.settings.AppSettings(context) }
                        var keyHaptics by remember { mutableStateOf(calcSettings.keyHaptics) }
                        SwitchRow(stringResource(R.string.tl_key_haptics_title), keyHaptics, subtitle = stringResource(R.string.tl_key_haptics_desc)) {
                            keyHaptics = it
                            calcSettings.keyHaptics = it
                        }
                    }
                    Text(stringResource(R.string.settings_terminal), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    var endEnter by remember { mutableStateOf(settings.endEnter) }
                    MenuRow(Glyph.Pallet, stringResource(R.string.scanner_test), { page = SettingsPage.Scanner })
                    // Enter і стрілка — ті, що спрацювали на терміналі (CR, ESC [ B); вибір прибрано (0.6).
                    var login by remember { mutableStateOf(settings.login) }
                    var bright by remember { mutableStateOf(settings.brightCodes) }
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SwitchRow(stringResource(R.string.end_enter_title), endEnter, subtitle = stringResource(R.string.end_enter_desc)) { endEnter = it; settings.endEnter = it }
                        SwitchRow(stringResource(R.string.login_title), login, subtitle = stringResource(R.string.login_desc)) { login = it; settings.login = it }
                        // З 0.9.7: коли показувати й який код.
                        if (login) {
                            var always by remember { mutableStateOf(settings.loginAlways) }
                            var code by remember { mutableStateOf(settings.loginCode) }
                            EqualRow {
                                ChoiceChip(stringResource(R.string.login_first), selected = !always) { always = false; settings.loginAlways = false }
                                ChoiceChip(stringResource(R.string.login_always), selected = always) { always = true; settings.loginAlways = true }
                            }
                            SheetTextField(
                                value = code,
                                onValueChange = { v -> code = v.filter { !it.isWhitespace() }.take(20); settings.loginCode = code },
                                placeholder = com.blacklaunch.intrivo.codes.Terminal.LOGIN,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                            )
                            FieldHint(stringResource(R.string.login_code_hint))
                        }
                        SwitchRow(stringResource(R.string.bright_title), bright, subtitle = stringResource(R.string.bright_desc)) { bright = it; settings.brightCodes = it }
                    }
                    run {
                        Text(stringResource(R.string.settings_storage), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                        var photoDays by remember { mutableStateOf(settings.photoDays) }
                        Text(stringResource(R.string.storage_photos), color = Oled.TextSecondary, fontSize = 15.sp, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
                        EqualRow(Modifier.padding(horizontal = 8.dp)) {
                            com.blacklaunch.intrivo.settings.AppSettings.PHOTO_CHOICES.forEach { d ->
                                ChoiceChip(androidx.compose.ui.res.pluralStringResource(R.plurals.days_n, d, d), selected = photoDays == d) {
                                    photoDays = d; settings.photoDays = d
                                    onStorageChanged()
                                }
                            }
                        }
                        val mb = remember(photoDays) { photosBytes() / 1_048_576.0 }
                        WindowHint(stringResource(R.string.storage_used, String.format(java.util.Locale.getDefault(), "%.1f", mb)))
                    }
                    WindowHint(stringResource(R.string.settings_hint))
                }
                SettingsPage.Scanner -> ScannerTest(enterMode, Modifier.fillMaxSize().then(turn)) { enterMode = it; settings.enterMode = it }
                SettingsPage.Help -> Column(Modifier.fillMaxSize().then(turn).bouncyScroll()) {
                    listOf(R.string.help_part_receiving, R.string.calc_open, R.string.new_product).forEachIndexed { part, title ->
                        Text(stringResource(title), color = Oled.TextPrimary, fontSize = 18.sp, modifier = Modifier.padding(top = if (part == 0) 0.dp else 16.dp, bottom = 4.dp))
                        HelpTopic.entries.filter { it.part == part }.forEach { t -> MenuRow(t.glyph, stringResource(t.title), { page = SettingsPage.Topic(t) }) }
                    }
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

/** Версія програми: код (щоб «Що нового» показати раз) і назва. */
fun appVersion(context: android.content.Context): Pair<Long, String> {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    return androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) to info.versionName.orEmpty()
}

/** «Що нового» (з 0.9.9.8): простими словами, що змінилось проти попередньої версії. Текст — `news_body`, новий на кожну версію. */
@Composable
fun NewsDialog(version: String, onDismiss: () -> Unit) {
    SheetDialog(
        onDismissRequest = onDismiss,
        title = stringResource(R.string.news_title) + " · " + version,
        buttons = { SheetButton(stringResource(R.string.news_ok), onDismiss, tone = Tone.Confirm) },
    ) {
        Text(
            stringResource(R.string.news_body), color = Oled.TextPrimary.copy(alpha = 0.9f), fontSize = 16.sp, lineHeight = 23.sp,
            modifier = Modifier.bouncyScroll(),
        )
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
