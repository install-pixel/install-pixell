package com.blacklaunch.qrcodes.screens

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.Contents
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.Plan
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.share.GiveActions
import com.blacklaunch.qrcodes.share.GiveBody
import com.blacklaunch.qrcodes.share.GotDialog
import com.blacklaunch.qrcodes.share.Invite
import com.blacklaunch.qrcodes.share.NearbyBody
import com.blacklaunch.qrcodes.share.NearbyState
import com.blacklaunch.qrcodes.share.Trouble
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.BatchDialog
import com.blacklaunch.qrcodes.ui.FolderMenu
import com.blacklaunch.qrcodes.ui.FormKind
import com.blacklaunch.qrcodes.ui.ItemMenu
import com.blacklaunch.qrcodes.ui.PayloadForm
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.ThemeMode
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.Palettes
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import com.blacklaunch.qrcodes.ui.theme.pageBackground
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Вікна 1.47 (обмін, «Приватний», меню коду, поля з підписами) у чотирьох темах; ще раз — зі шрифтом 1,5. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "uk-w411dp-h891dp-xhdpi")
class Screens147Test {
    @get:Rule val compose = createComposeRule()

    private val code = QrCode(id = 1, content = "secret", name = "Пароль складу", folderId = 5, isPrivate = true)

    @Composable
    private fun Menu(c: QrCode) = ItemMenu(
        code = c, onDismiss = {}, onFavorite = {}, onRename = {}, onContent = {}, onShare = {}, onCopy = {}, onDelete = {},
        onToFolder = {}, onFromFolder = {}, onSelect = {}, enter = true,
    )

    private val windows: List<Pair<String, @Composable () -> Unit>> = listOf(
        "menu" to { Menu(code.copy(isPrivate = false)) },
        "deep" to { Menu(code) },
        "folder" to { FolderMenu(Folder(5, "Логування"), {}, {}, {}, {}, {}, {}) },
        "batch" to { BatchDialog(false, CodeKind.QR, {}) { _, _ -> } },
        "wifi" to { PayloadForm(FormKind.Wifi, {}) { _, _ -> } },
        "give" to { GiveBody(Plan(12, 1, 2, 3, listOf("Логін", "Контейнер", "Прийомка", "PALETA-001")), true, {}, GiveActions()) },
        "give_all" to { GiveBody(Plan(12, 1, 2, 3, listOf("Логін", "Контейнер", "Прийомка", "PALETA-001")), true, {}, GiveActions(), all = true) },
        "wait" to { NearbyBody(NearbyState.Waiting(Invite.create(193).text), "Прийняти", {}) {} },
        "move" to { NearbyBody(NearbyState.Moving(0.42f), "Поділитися", {}, sending = true) {} },
        "fail" to { NearbyBody(NearbyState.Failed(Trouble.NotFound), "Поділитися", {}, sending = true) {} },
        "got" to { GotDialog(Contents(true, 12, 1, 2, listOf("Логін", "Контейнер", "Прийомка")), {}, {}) },
    )

    private fun shoot(themes: List<ThemeMode>, font: Float, prefix: String) {
        var mode by mutableStateOf(themes.first())
        var window by mutableStateOf(0)
        compose.setContent {
            AppStyle.mode = mode
            Oled.palette = Palettes.of(mode)
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, font)) {
                QrTheme {
                    SheetTheme {
                        Box(Modifier.fillMaxSize().pageBackground())
                        key(mode, window) { windows[window].second() }
                    }
                }
            }
        }
        val more = ApplicationProvider.getApplicationContext<Context>().getString(R.string.menu_deep)
        for (m in themes) for (i in windows.indices) {
            mode = m
            window = i
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1000)
            if (windows[i].first == "deep") {
                compose.onAllNodesWithText(more, useUnmergedTree = true).onLast().performClick()
                compose.mainClock.advanceTimeBy(1000)
            }
            captureScreenRoboImage("build/screens/$prefix${m.name.lowercase()}_${windows[i].first}.png")
        }
    }

    @Test
    fun windows() = shoot(listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY), 1f, "w147_")

    @Test
    @Config(qualifiers = "uk-w360dp-h740dp-xhdpi")
    fun bigFont() = shoot(listOf(ThemeMode.NORTHERN), 1.5f, "w147big_")
}
