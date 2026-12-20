package com.blacklaunch.calories.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blacklaunch.calories.R
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space

private const val STEPS = 4

@Composable
fun OnboardingScreen(vm: AppViewModel, onLanguageChanged: () -> Unit, onDone: () -> Unit) {
    val s by vm.settings.collectAsStateWithLifecycle()
    var step by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = step > 0) { step-- }

    val finish = {
        vm.updateSettings { it.copy(onboarded = true) }
        onDone()
    }
    val next = { if (step < STEPS - 1) step++ else finish() }
    val optional = step >= 2
    val normValid = s.kcalGoal in 800..6000

    ScreenBars(
        Screen.Onboarding,
        Bars(
            title = stringResource(R.string.step_of, step + 1, STEPS),
            back = if (step > 0) ({ step-- }) else null,
            secondary = if (optional) SlotAction(stringResource(R.string.skip)) {
                if (step == 2) vm.updateSettings { it.copy(proteinGoal = 0) }
                next()
            } else null,
            primary = SlotAction(
                stringResource(if (step == STEPS - 1) R.string.start else R.string.next),
                if (step == STEPS - 1) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward,
                enabled = step != 1 || normValid,
            ) { next() },
        ),
    )

    val bottom = LocalBottomInset.current
    Column(Modifier.fillMaxSize()) {
        StepDots(step, Modifier.padding(horizontal = Space.screen))
        AnimatedContent(step, transitionSpec = { fadeIn(tween(260, 60)) togetherWith fadeOut(tween(160)) }, label = "step") { st ->
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(start = Space.screen, end = Space.screen, top = Space.xl, bottom = bottom + Space.l),
                verticalArrangement = Arrangement.spacedBy(Space.m),
            ) {
                when (st) {
                    0 -> {
                        HelperBubble(stringResource(R.string.onb_hello))
                        Spacer(Modifier.height(Space.s))
                        Text(stringResource(R.string.onb_title), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.onb_sub), style = MaterialTheme.typography.bodyLarge.copy(color = Palette.InkSoft))
                        SectionTitle(stringResource(R.string.language))
                        LanguagePicker(s.lang) { l ->
                            vm.updateSettings { it.copy(lang = l) }
                            onLanguageChanged()
                        }
                    }
                    1 -> {
                        Text(stringResource(R.string.onb_norm_title), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.onb_norm_sub), style = MaterialTheme.typography.bodyMedium.copy(color = Palette.InkSoft))
                        NormForm(s) { n -> vm.updateSettings { n } }
                    }
                    2 -> {
                        Text(stringResource(R.string.onb_protein_title), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.onb_protein_sub), style = MaterialTheme.typography.bodyMedium.copy(color = Palette.InkSoft))
                        ProteinForm(s) { n -> vm.updateSettings { n } }
                    }
                    else -> {
                        Text(stringResource(R.string.onb_diet_title), style = MaterialTheme.typography.headlineMedium)
                        Text(stringResource(R.string.onb_diet_sub), style = MaterialTheme.typography.bodyMedium.copy(color = Palette.InkSoft))
                        DietForm(s) { n -> vm.updateSettings { n } }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepDots(step: Int, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        repeat(STEPS) { i ->
            Box(
                Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(if (i <= step) Palette.Sage else Palette.Line),
            )
        }
    }
}

@Composable
fun LanguagePicker(current: String, onPick: (String) -> Unit) {
    val active = current.ifEmpty { java.util.Locale.getDefault().language }
    Column(verticalArrangement = Arrangement.spacedBy(Space.s)) {
        listOf("uk" to "Українська", "pl" to "Polski", "en" to "English").forEach { (code, name) ->
            ChoiceRow(name, null, active == code) { if (active != code || current.isEmpty()) onPick(code) }
        }
    }
}
