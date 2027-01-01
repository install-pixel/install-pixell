package com.blacklaunch.qrcodes.screens

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import com.blacklaunch.qrcodes.scan.CameraStage
import com.blacklaunch.qrcodes.scan.PHOTO_FRAME_TAG
import com.blacklaunch.qrcodes.scan.frameCut
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.ThemeMode
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.Palettes
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import com.blacklaunch.qrcodes.ui.theme.pageBackground
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/** Камера (RULES.md, В9): картинка не визирає з-під кнопок, а рамка фото — рівно те, що буде на знімку. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "uk-w411dp-h891dp-xhdpi")
class CameraFrameTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val themes = listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY)
    private var working by mutableStateOf(false)
    private var inset = Offset.Zero

    @After fun reset() = RuntimeEnvironment.setFontScale(1f)

    /** Замість камери — яскраво-зелена картинка: де вона визирає, там і видно. */
    private fun stage(theme: ThemeMode, wide: Boolean = true, body: (Bitmap) -> Unit) {
        AppStyle.mode = theme
        Oled.palette = Palettes.of(theme)
        working = false
        ActivityScenario.launch(ComponentActivity::class.java).use { scene ->
            scene.onActivity {
                it.setContent {
                    QrTheme { SheetTheme { Box(Modifier.fillMaxSize().pageBackground()) {
                        CameraStage(wide, if (wide) "Вмісти текст у рамку й сфотографуй" else "Наведи рамку на код", emptyList(), "Шукаю текст…", working, !working, false, {}, {}, {}, {}, { i -> inset = i }) { m -> Box(m.background(Color.Green)) }
                    } } }
                }
            }
            compose.waitForIdle()
            lateinit var shot: Bitmap
            scene.onActivity { shot = it.window.decorView.drawToBitmap() }
            body(shot)
        }
    }

    private fun green(c: Int) = android.graphics.Color.green(c) - maxOf(android.graphics.Color.red(c), android.graphics.Color.blue(c)) > 40

    /** Сама рамка — по лінії, яку бачить людина. */
    private fun lined(): Rect = frame().let { f -> Rect(f.left + f.width * inset.x, f.top + f.height * inset.y, f.right - f.width * inset.x, f.bottom - f.height * inset.y) }

    private fun frame(): Rect = compose.onNodeWithTag(PHOTO_FRAME_TAG).fetchSemanticsNode().boundsInRoot

    @Test
    fun cameraNeverShowsOutsideItsFrame() {
        for (theme in themes) for (wide in listOf(true, false)) stage(theme, wide) { shot ->
            captureScreenRoboImage("build/screens/camera_${if (wide) "photo" else "scan"}_${theme.name.lowercase()}.png")
            // Рамка й смужка танення довкола неї (18 dp) — далі лише тло.
            val live = lined().inflate(18 * shot.width / 411f + 1)
            var seen = 0
            for (y in 0 until shot.height step 2) for (x in 0 until shot.width step 4) if (green(shot.getPixel(x, y))) {
                seen++
                assertTrue("$theme, велике=$wide: камеру видно поза рамкою ($x, $y) з ${shot.width}×${shot.height}", live.contains(Offset(x.toFloat(), y.toFloat())))
            }
            assertTrue("$theme: картинку видно", seen > 1000)
        }
    }

    /** Усередині — картинка без притемнення, на межі — світла лінія, на краю — вже тло теми. */
    @Test
    fun photoEdgeIsClear() {
        for (theme in themes) for (wide in listOf(true, false)) stage(theme, wide) { shot ->
            val f = frame()
            if (wide) assertEquals("кадр 3:4, як у камери", 0.75f, f.width / f.height, 0.01f)
            else assertEquals("квадрат", 1f, lined().width / lined().height, 0.01f)
            val cut = frameCut(f.width.toInt(), f.height.toInt(), inset)
            val y = f.center.y.toInt()
            val line = f.left.toInt() + cut.left
            assertEquals("$theme: одразу за лінією — чиста картинка", Color.Green.toArgb(), shot.getPixel(line + 10, y))
            val c = shot.getPixel(line, y)
            assertTrue("$theme: межу видно", android.graphics.Color.red(c) > 200 && android.graphics.Color.blue(c) > 200)
            assertTrue("$theme: край розтанув", !green(shot.getPixel(f.left.toInt() + 1, y)))
        }
    }

    /** Розпізнавання, велика літера, малий екран: рамка стоїть і не налазить на кнопки. */
    @Test
    fun frameStands() {
        for ((w, h, font) in listOf(Triple(411, 891, 1f), Triple(360, 640, 1f), Triple(360, 640, 1.5f))) {
            RuntimeEnvironment.setQualifiers("+w${w}dp-h${h}dp")
            RuntimeEnvironment.setFontScale(font)
            stage(ThemeMode.MIDNIGHT) { shot ->
                val before = frame()
                captureScreenRoboImage("build/screens/camera_photo_${w}x${h}_$font.png")
                assertTrue("$w×$h, шрифт $font: рамка завбільшки ${before.width} з ${shot.width}", before.width > shot.width * 0.5f)
                working = true
                compose.waitForIdle()
                assertEquals("$w×$h, шрифт $font", before, frame())
            }
        }
    }

    /** Код поза квадратом не читається, а з кількох у ньому — той, що ближче до середини. */
    @Test
    fun onlyCodesInsideAreRead() {
        val view = androidx.compose.ui.unit.IntSize(1000, 2000)
        val square = Offset(0.2f, 0.35f) // 200..800 × 700..1300
        val codes = listOf(Offset(500f, 600f), Offset(300f, 800f), Offset(520f, 1010f), null, Offset(850f, 1000f))
        assertEquals(listOf(2, 1), com.blacklaunch.qrcodes.scan.inFrame(codes, view, square))
        assertEquals("екран ще не відміряний — нічого", emptyList<Int>(), com.blacklaunch.qrcodes.scan.inFrame(codes, androidx.compose.ui.unit.IntSize.Zero, square))
    }

    @Test
    fun cutFollowsTheFrame() {
        val upright = frameCut(1440, 1920, Offset(0.05f, 0.04f))
        assertEquals(72, upright.left); assertEquals(76, upright.top)
        assertEquals(1440 - 72, upright.right); assertEquals(1920 - 76, upright.bottom)
        val turned = frameCut(1920, 1440, Offset(0.05f, 0.04f))
        assertTrue("набік — ті самі поля", abs(turned.left - 76) <= 1 && abs(turned.top - 72) <= 1)
    }
}
