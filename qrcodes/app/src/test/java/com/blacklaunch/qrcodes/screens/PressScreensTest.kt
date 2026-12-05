package com.blacklaunch.qrcodes.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.ChoiceChip
import com.blacklaunch.qrcodes.ui.Glyph
import com.blacklaunch.qrcodes.ui.MenuRow
import com.blacklaunch.qrcodes.ui.RoundButton
import com.blacklaunch.qrcodes.ui.SheetButton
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

/** Натиснутий стан кнопок у кожній темі: палець тримаємо на кнопці й знімаємо (верхній ряд — у спокої, нижній — натиснуто). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h500dp-xxhdpi")
class PressScreensTest {
    @get:Rule val compose = createComposeRule()

    /** Натискання теми доходить до екранів програми (раніше обгортка SheetTheme тихо підміняла його стандартною «хвилею»). */
    @Test
    fun themePressReachesApp() {
        var seen: androidx.compose.foundation.Indication? = null
        compose.setContent {
            QrTheme { com.blacklaunch.qrcodes.ui.SheetTheme(enabled = false) { seen = androidx.compose.foundation.LocalIndication.current } }
        }
        compose.waitForIdle()
        org.junit.Assert.assertSame(com.blacklaunch.qrcodes.ui.theme.SoftPress, seen)
    }

    @Test
    fun pressed() {
        var mode by androidx.compose.runtime.mutableStateOf(ThemeMode.MIDNIGHT)
        compose.setContent {
            AppStyle.mode = mode
            Oled.palette = Palettes.of(mode)
            // Та сама обгортка, що й у справжній програмі (MainActivity): QrTheme → SheetTheme.
            QrTheme { com.blacklaunch.qrcodes.ui.SheetTheme(enabled = false) {
                Column(Modifier.fillMaxSize().pageBackground().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (tag in listOf("rest", "down")) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.testTag("$tag-round")) { RoundButton(Glyph.Save, "", {}) }
                            Column(Modifier.testTag("$tag-btn")) { SheetButton("Назад", {}) }
                            Column(Modifier.testTag("$tag-chip")) { ChoiceChip("QR-код", false) {} }
                            ChoiceChip("Вибрано", true) {}
                        }
                        Column(Modifier.testTag("$tag-row")) { MenuRow(Glyph.Folder, "Нова папка", {}) }
                    }
                }
            } }
        }
        for (m in listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY)) {
            mode = m
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            listOf("down-round", "down-btn", "down-chip", "down-row").forEachIndexed { i, t ->
                compose.onNodeWithTag(t).performTouchInput { down(i, center) }
            }
            compose.mainClock.advanceTimeBy(260)
            captureScreenRoboImage("build/screens/press_${m.name.lowercase()}.png")
            listOf("down-round", "down-btn", "down-chip", "down-row").forEachIndexed { i, t ->
                compose.onNodeWithTag(t).performTouchInput { up(i) }
            }
            compose.mainClock.advanceTimeBy(1000)
            compose.mainClock.autoAdvance = true
        }
    }
}
