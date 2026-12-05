package com.blacklaunch.qrcodes.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.Banner
import com.blacklaunch.qrcodes.ui.ChoiceChip
import com.blacklaunch.qrcodes.ui.Glyph
import com.blacklaunch.qrcodes.ui.MenuRow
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

/** Сповіщення «Видалено / Повернути» посеред проявлення і в спокої: ореол довкола не обрізається кутами. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h520dp-xxhdpi")
class NoticeScreensTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun notice() {
        var mode by mutableStateOf(ThemeMode.MIDNIGHT)
        var text by mutableStateOf<String?>(null)
        compose.setContent {
            AppStyle.mode = mode
            Oled.palette = Palettes.of(mode)
            QrTheme {
                Box(Modifier.fillMaxSize().pageBackground()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        ChoiceChip("QR-код", true) {}
                        MenuRow(Glyph.Folder, "Нова папка", {})
                        MenuRow(Glyph.Delete, "Видалити", {})
                        com.blacklaunch.qrcodes.ui.DropTargetPill("Прибрати з вибраного", false, {})
                        com.blacklaunch.qrcodes.ui.DropTargetPill("Прибрати з вибраного", true, {})
                    }
                    Banner(text, action = "Повернути")
                }
            }
        }
        for (m in listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY)) {
            mode = m
            text = null
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            text = "Видалено"
            for (f in 1..12) {
                compose.mainClock.advanceTimeByFrame()
                if (f == 6) captureScreenRoboImage("build/screens/notice_${m.name.lowercase()}_a.png")
            }
            compose.mainClock.advanceTimeBy(600)
            captureScreenRoboImage("build/screens/notice_${m.name.lowercase()}_b.png")
            compose.mainClock.autoAdvance = true
        }
    }
}
