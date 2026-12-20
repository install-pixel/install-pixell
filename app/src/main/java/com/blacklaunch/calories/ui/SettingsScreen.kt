package com.blacklaunch.calories.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.calories.R
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space

@Composable
fun SettingsScreen(vm: AppViewModel, onLanguageChanged: () -> Unit) {
    val nav = LocalNav.current
    val s by vm.settings.collectAsStateWithLifecycle()
    ScreenBars(
        Screen.Settings,
        Bars(
            title = stringResource(R.string.settings),
            back = { nav.back() },
            primary = SlotAction(stringResource(R.string.done), Icons.Filled.Check) { nav.back() },
        ),
    )
    val bottom = LocalBottomInset.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, bottom = bottom + Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        SectionTitle(stringResource(R.string.set_norm))
        NormForm(s) { n -> vm.updateSettings { n } }
        SectionTitle(stringResource(R.string.set_protein))
        ProteinForm(s) { n -> vm.updateSettings { n } }
        SectionTitle(stringResource(R.string.set_diet))
        DietForm(s) { n -> vm.updateSettings { n } }
        SectionTitle(stringResource(R.string.water))
        WaterForm(s) { n -> vm.updateSettings { n } }
        SectionTitle(stringResource(R.string.set_other))
        ToggleRow(stringResource(R.string.helper_toggle), stringResource(R.string.helper_toggle_sub), s.helper) { v -> vm.updateSettings { it.copy(helper = v) } }
        ToggleRow(stringResource(R.string.off_online_toggle), stringResource(R.string.off_online_sub), s.offOnline) { v -> vm.updateSettings { it.copy(offOnline = v) } }
        SectionTitle(stringResource(R.string.language))
        LanguagePicker(s.lang) { l -> vm.updateSettings { it.copy(lang = l) }; onLanguageChanged() }
        Spacer(Modifier.height(Space.s))
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { nav.go(Screen.About) }
                .padding(horizontal = Space.l, vertical = Space.l),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.about), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Palette.InkSoft)
        }
    }
}

@Composable
fun AboutScreen(vm: AppViewModel) {
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val version = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: ""
    ScreenBars(
        Screen.About,
        Bars(
            title = stringResource(R.string.about),
            back = { nav.back() },
            primary = SlotAction(stringResource(R.string.done), Icons.Filled.Check) { nav.back() },
        ),
    )
    val bottom = LocalBottomInset.current
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Space.screen, end = Space.screen, top = Space.s, bottom = bottom + Space.l),
        verticalArrangement = Arrangement.spacedBy(Space.m),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FoodImage("helper_happy", "🌿", 64.dp, background = Palette.MintSoft)
            Spacer(Modifier.width(Space.l))
            Column {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.version, version), style = MaterialTheme.typography.bodySmall)
            }
        }
        AppCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.about_off_title), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.xs))
            Text(stringResource(R.string.about_off, fmt(vm.offCount)), style = MaterialTheme.typography.bodyMedium)
        }
        AppCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.about_data_title), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.xs))
            Text(stringResource(R.string.about_data), style = MaterialTheme.typography.bodyMedium)
        }
        AppCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.about_credits_title), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(Space.xs))
            Text(stringResource(R.string.about_credits), style = MaterialTheme.typography.bodyMedium)
        }
        Text(stringResource(R.string.not_medical), style = MaterialTheme.typography.bodySmall)
    }
}
