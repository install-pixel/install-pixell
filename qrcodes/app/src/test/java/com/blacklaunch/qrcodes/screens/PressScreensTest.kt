package com.blacklaunch.qrcodes.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
            QrTheme { com.blacklaunch.qrcodes.ui.SheetTheme { seen = androidx.compose.foundation.LocalIndication.current } }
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
            QrTheme { com.blacklaunch.qrcodes.ui.SheetTheme {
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

    /** Рядок списку: початок гортання його не торкає, утримання й короткий дотик — видно, після — чисто (усі теми). */
    @Test
    fun rowAnswersOnlyToRealPress() {
        var mode by androidx.compose.runtime.mutableStateOf(ThemeMode.NOIR)
        compose.setContent {
            AppStyle.mode = mode
            Oled.palette = Palettes.of(mode)
            QrTheme { com.blacklaunch.qrcodes.ui.SheetTheme {
                Column(Modifier.fillMaxSize().pageBackground().verticalScroll(rememberScrollState())) {
                    repeat(20) { Column(Modifier.testTag("r$it")) { MenuRow(Glyph.Folder, "Рядок $it", {}) } }
                }
            } }
        }
        /** Наскільки рядок [r] відрізняється від спокою (сума різниць кольору по його тлу). */
        fun look(): Int {
            val f = java.io.File("build/tmp/row_press.png").apply { parentFile?.mkdirs() }
            captureScreenRoboImage(f.path)
            val b = android.graphics.BitmapFactory.decodeFile(f.path)
            val y = compose.onNodeWithTag("r4").fetchSemanticsNode().boundsInRoot.center.y.toInt()
            // Тло рядка правіше від тексту, без пальця й стрілки; беремо кілька точок.
            return (55..85 step 5).sumOf { x -> b.getPixel(b.width * x / 100, y).let { c -> android.graphics.Color.red(c) + android.graphics.Color.green(c) + android.graphics.Color.blue(c) } }
        }
        for (m in listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY)) {
            mode = m
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            val rest = look()
            fun lit() = kotlin.math.abs(look() - rest) > 20
            val row = compose.onNodeWithTag("r4")

            // Палець ліг і за 160 мс поїхав — це гортання: рядок не спалахує ні до, ні після.
            row.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(160)
            org.junit.Assert.assertFalse("$m: спалах до гортання", lit())
            row.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, -60f)) }
            compose.mainClock.advanceTimeBy(100)
            org.junit.Assert.assertFalse("$m: спалах під час гортання", lit())
            row.performTouchInput { moveBy(androidx.compose.ui.geometry.Offset(0f, 60f)); up() }
            compose.mainClock.advanceTimeBy(1500)

            // Тримають — рядок світиться; відпустили — гасне без сліду.
            row.performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(500)
            org.junit.Assert.assertTrue("$m: утримання не видно", lit())
            row.performTouchInput { up() }
            compose.mainClock.advanceTimeBy(1000)
            org.junit.Assert.assertFalse("$m: лишився відтиск", lit())

            // Короткий дотик.
            row.performTouchInput { down(center); up() }
            compose.mainClock.advanceTimeBy(90)
            org.junit.Assert.assertTrue("$m: дотику не видно", lit())
            compose.mainClock.advanceTimeBy(1000)
            compose.mainClock.autoAdvance = true
        }
    }
}
