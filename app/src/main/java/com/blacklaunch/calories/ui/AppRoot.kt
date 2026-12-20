package com.blacklaunch.calories.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.blacklaunch.calories.R
import com.blacklaunch.calories.ui.theme.Palette
import com.blacklaunch.calories.ui.theme.Space

sealed interface Screen {
    data object Onboarding : Screen
    data object Home : Screen
    data class Add(val tab: AddTab = AddTab.RECENT) : Screen
    data object Settings : Screen
    data object About : Screen
    data class DishEditor(val id: Long) : Screen
}

/** Висота нижньої панелі — щоб списки не ховались під нею. */
val LocalBottomInset = staticCompositionLocalOf { 0.dp }

class Nav(start: Screen) {
    val stack = mutableStateListOf(start)
    val current: Screen get() = stack.last()
    fun go(s: Screen) { stack.add(s) }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    fun reset(s: Screen) { stack.clear(); stack.add(s) }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("nav") }

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppRoot(onLanguageChanged: () -> Unit, vm: AppViewModel = viewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val nav = remember { Nav(if (settings.onboarded) Screen.Home else Screen.Onboarding) }
    val host = remember { BarHost() }
    val density = LocalDensity.current
    var bottomPx by remember { mutableIntStateOf(0) }
    val bottomDp: Dp = with(density) { bottomPx.toDp() }
    val panel = vm.panel
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Панель порції відкрилась — ховаємо клавіатуру після пошуку, інакше вона закриває «Додати».
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    androidx.compose.runtime.LaunchedEffect(panel != null) {
        if (panel != null) { keyboard?.hide(); focus.clearFocus() }
    }

    host.current = nav.current

    BackHandler(enabled = panel != null || nav.stack.size > 1) {
        if (panel != null) vm.closePanel() else nav.back()
    }

    // Коли відкрита панель порції — слоти внизу належать їй (ті самі місця).
    val cancel = stringResource(R.string.cancel)
    val panelBars = panel?.let { p ->
        val kcal = fmt(p.item.per100.kcal * p.portion.grams / 100.0)
        val label = when (p.mode) {
            PanelMode.ADD -> stringResource(R.string.add_kcal, kcal)
            PanelMode.EDIT -> stringResource(R.string.save_kcal, kcal)
            PanelMode.DISH_ADD, PanelMode.DISH_EDIT -> stringResource(R.string.to_dish_kcal, kcal)
        }
        host.bars.copy(
            secondary = SlotAction(cancel, AppIcons.Close, onClick = vm::closePanel),
            tertiary = null,
            primary = SlotAction(label, enabled = p.portion.grams > 0 && com.blacklaunch.calories.domain.Limits.check(p.item.category, p.portion.grams, p.item.per100.kcal * p.portion.grams / 100.0, p.item.per100.salt * p.portion.grams / 100.0) != com.blacklaunch.calories.domain.Sanity.BLOCK) {
                vm.confirmPanel()?.let { (state, part) -> vm.dishDraft.apply(state, part) }
            },
        )
    }
    val bars = panelBars ?: host.bars

    CompositionLocalProvider(LocalBarHost provides host, LocalNav provides nav, LocalBottomInset provides bottomDp) {
        SharedTransitionLayout(Modifier.fillMaxSize().background(Palette.Cream)) {
            CompositionLocalProvider(LocalShared provides this) {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        TopBar(bars)
                        AnimatedContent(
                            targetState = nav.current,
                            transitionSpec = { fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(180)) },
                            label = "screens",
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { screen ->
                            CompositionLocalProvider(LocalAnim provides this) {
                                when (screen) {
                                    Screen.Onboarding -> OnboardingScreen(vm, onLanguageChanged) { nav.reset(Screen.Home) }
                                    Screen.Home -> HomeScreen(vm)
                                    is Screen.Add -> AddScreen(vm, screen)
                                    Screen.Settings -> SettingsScreen(vm, onLanguageChanged)
                                    Screen.About -> AboutScreen(vm)
                                    is Screen.DishEditor -> DishEditorScreen(vm, screen)
                                }
                            }
                        }
                    }

                    // Затемнення під панеллю порції.
                    AnimatedVisibility(panel != null, enter = fadeIn(tween(200)), exit = fadeOut(tween(200))) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Color(0x5526352C))
                                .clickable(remember { MutableInteractionSource() }, null) { vm.closePanel() },
                        )
                    }

                    AnimatedVisibility(
                        visible = panel != null,
                        enter = slideInVertically(tween(300)) { it / 3 } + fadeIn(tween(220)),
                        exit = slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .imePadding()
                            .padding(bottom = bottomDp),
                    ) {
                        CompositionLocalProvider(LocalAnim provides this) {
                            // Утримуємо останній стан, поки панель зникає.
                            val last = remember { mutableListOf<PanelState>() }
                            panel?.let { last.clear(); last.add(it) }
                            last.firstOrNull()?.let { PortionPanel(vm, it) }
                        }
                    }

                    // Вода — лише на головному, поверх списку, над лівим слотом.
                    WaterButton(
                        glassMl = settings.glassMl,
                        visible = settings.waterOn && nav.current == Screen.Home && panel == null,
                        bottom = bottomDp + Space.s,
                        onAdd = { ml ->
                            if (!vm.addWater(ml)) android.widget.Toast.makeText(ctx, ctx.getString(R.string.water_max), android.widget.Toast.LENGTH_LONG).show()
                        },
                    )

                    UndoBar(
                        vm,
                        visible = panel == null,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottomDp + Space.s),
                    )

                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Palette.Cream.copy(alpha = 0f), Palette.Cream, Palette.Cream), startY = 0f))
                            .onSizeChanged { bottomPx = it.height },
                    ) {
                        BottomBar(bars)
                    }
                }
            }
        }
    }
}
