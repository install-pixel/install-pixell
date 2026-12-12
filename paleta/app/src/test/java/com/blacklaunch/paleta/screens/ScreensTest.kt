package com.blacklaunch.paleta.screens

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.paleta.MainActivity
import com.blacklaunch.paleta.PaletaViewModel
import com.blacklaunch.paleta.R
import com.blacklaunch.paleta.settings.AppLanguage
import com.blacklaunch.paleta.settings.AppSettings
import com.blacklaunch.paleta.ui.ThemeMode
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit
import org.robolectric.shadows.ShadowLooper

/**
 * Знімки екранів для перевірки вигляду (рваний текст, злиплі кнопки) — без телефона: сторінка «Новий» з даними у
 * кожній темі й мові на вузькому екрані, згорнута, з розгорнутими «Особливостями» і в режимі «Змінити розкладку».
 * Запускається лише зі збірки знімків (-Pscreens=true), звичайні тести її пропускають. Знімки — у build/screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h2200dp-xhdpi")
class ScreensTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun editorScreens() {
        assumeTrue(System.getProperty("screens") == "true")
        val out = File("build/screens").apply { mkdirs() }
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val langs = listOf(AppLanguage.Ukrainian, AppLanguage.Polish, AppLanguage.English)
        for (lang in langs) for (theme in ThemeMode.entries) {
            AppSettings(app).apply {
                language = lang
                themeMode = theme
                tourShown = true
                helper = true
            }
            val scenario = ActivityScenario.launch(MainActivity::class.java)
            var vm: PaletaViewModel? = null
            scenario.onActivity { a ->
                val m = ViewModelProvider(a)[PaletaViewModel::class.java]
                m.clearAll()
                m.sku = "4006381333931"
                m.boxL = "0,40"; m.boxW = "0,30"; m.boxH = "0,25"; m.boxKg = "5,6"; m.units = "12"
                vm = m
            }
            // Розрахунок чекає паузу у введенні (debounce на головному потоці) і рахує у фоні — крутимо час уручну.
            val until = System.currentTimeMillis() + 20_000
            while (vm?.stack == null && System.currentTimeMillis() < until) {
                ShadowLooper.idleMainLooper(200, TimeUnit.MILLISECONDS)
                Thread.sleep(50)
            }
            settle()
            val name = "${lang.name.lowercase()}-${theme.name.lowercase()}"
            shot(scenario, out, "$name-1-new")
            var res = ""
            scenario.onActivity { a -> res = a.getString(R.string.features_title) }
            runCatching { compose.onNodeWithText(res).performClick() }
            settle()
            shot(scenario, out, "$name-2-features")
            scenario.onActivity { a -> res = a.getString(R.string.layout_change) }
            runCatching { compose.onNodeWithText(res).performClick() }
            settle()
            shot(scenario, out, "$name-3-edit")
            // Джойстиком крутнули палету — шар збирається обʼємно.
            scenario.onActivity { a -> res = a.getString(R.string.joystick_desc) }
            runCatching {
                compose.onNodeWithContentDescription(res).performTouchInput { down(center); moveBy(Offset(width * 0.32f, -height * 0.34f)) }
                repeat(16) { compose.mainClock.advanceTimeBy(100); ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS) }
                compose.onNodeWithContentDescription(res).performTouchInput { up() }
            }
            settle()
            shot(scenario, out, "$name-4-build3d")
            scenario.close()
        }
    }

    // Курсор блимає, 3D крутиться — «тиші» не буде ніколи, тож годинник Compose ведемо самі.
    private fun settle() {
        compose.mainClock.autoAdvance = false
        repeat(10) {
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            compose.mainClock.advanceTimeBy(100)
            Thread.sleep(20)
        }
    }

    // Знімок малюємо самі з вікна: captureToImage чекає «тиші», якої при блиманні курсора не буває.
    private fun shot(scenario: ActivityScenario<MainActivity>, dir: File, name: String) {
        scenario.onActivity { a ->
            val v = a.window.decorView
            val bmp = Bitmap.createBitmap(v.width.coerceAtLeast(1), v.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            v.draw(android.graphics.Canvas(bmp))
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
