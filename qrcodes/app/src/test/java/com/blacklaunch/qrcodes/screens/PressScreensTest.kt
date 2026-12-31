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

    /**
     * Короткий дотик і утримання в кожній темі, для кожного виду (рядок, кнопка, плашка, кругла), у вікні, що гортається:
     * видно, розпливається від пальця до далекого краю, після — ані сліду. Кадри — у build/screens/spill_*.png.
     */
    @Test
    fun everyTouchSpreadsToTheEdges() {
        var mode by androidx.compose.runtime.mutableStateOf(ThemeMode.MIDNIGHT)
        compose.setContent {
            AppStyle.mode = mode
            Oled.palette = Palettes.of(mode)
            QrTheme { com.blacklaunch.qrcodes.ui.SheetTheme {
                Column(Modifier.fillMaxSize().pageBackground().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Column(Modifier.testTag("row")) { MenuRow(Glyph.Folder, "Нова папка", {}) }
                    Column(Modifier.testTag("btn")) { SheetButton("Зберегти в галерею", {}) }
                    Column(Modifier.testTag("chip")) { ChoiceChip("QR-код", false) {} }
                    Column(Modifier.testTag("chosen")) { ChoiceChip("Вибрано", true) {} }
                    Column(Modifier.testTag("round")) { RoundButton(Glyph.Save, "", {}) }
                    repeat(20) { MenuRow(Glyph.Folder, "Рядок $it", {}) }
                }
            } }
        }
        val f = java.io.File("build/tmp/spill.png").apply { parentFile?.mkdirs() }
        fun shot(): android.graphics.Bitmap { captureScreenRoboImage(f.path); return android.graphics.BitmapFactory.decodeFile(f.path) }
        val problems = mutableListOf<String>()
        for (m in listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY)) {
            mode = m
            compose.waitForIdle()
            compose.mainClock.autoAdvance = false
            val film = mutableListOf<android.graphics.Bitmap>()
            for (kind in listOf("row", "btn", "chip", "chosen", "round")) for (hold in listOf(false, true)) {
                val node = compose.onNodeWithTag(kind)
                val r = node.fetchSemanticsNode().boundsInRoot
                val rest = shot()
                /** Різниця зі спокоєм у смузі [from]..[to] ширини. */
                fun diff(now: android.graphics.Bitmap, from: Float, to: Float): Float {
                    var sum = 0L; var n = 0
                    for (x in (r.left + r.width * from).toInt() until (r.left + r.width * to).toInt() step 3) for (y in r.top.toInt() + 6 until r.bottom.toInt() - 6 step 3) {
                        val a = now.getPixel(x, y); val b = rest.getPixel(x, y)
                        sum += kotlin.math.abs(android.graphics.Color.red(a) - android.graphics.Color.red(b)) + kotlin.math.abs(android.graphics.Color.green(a) - android.graphics.Color.green(b)) + kotlin.math.abs(android.graphics.Color.blue(a) - android.graphics.Color.blue(b)); n++
                    }
                    return sum.toFloat() / n
                }
                node.performTouchInput { down(androidx.compose.ui.geometry.Offset(width * 0.15f, height / 2f)); if (!hold) up() }
                val far = mutableListOf<Float>(); val all = mutableListOf<Float>()
                // Утримання: 100 мс чекає сам Compose, рядок — ще 90.
                if (hold) compose.mainClock.advanceTimeBy(if (kind == "row") 190 else 100)
                repeat(8) {
                    compose.mainClock.advanceTimeBy(64)
                    val now = shot()
                    far += diff(now, 0.8f, 0.95f); all += diff(now, 0.05f, 0.95f)
                    if (kind == "row" || kind == "btn") film += android.graphics.Bitmap.createBitmap(now, 0, r.top.toInt() - 6, now.width, r.height.toInt() + 12)
                }
                if (hold) node.performTouchInput { up() }
                compose.mainClock.advanceTimeBy(1500)
                val left = diff(shot(), 0f, 1f)
                println("SPILL $m $kind ${if (hold) "довго" else "швидко"} усе=${all.map { "%.1f".format(java.util.Locale.US, it) }} край=${far.map { "%.1f".format(java.util.Locale.US, it) }} після=$left")
                if (all.max() < 1.5f) problems += "$m $kind hold=$hold: не видно"
                if (far.max() < 1f) problems += "$m $kind hold=$hold: не дійшло до краю"
                if (left > 0.05f) problems += "$m $kind hold=$hold: лишився слід $left"
            }
            val out = android.graphics.Bitmap.createBitmap(film.maxOf { it.width } * 4, film.chunked(8).sumOf { g -> g.maxOf { it.height } }, android.graphics.Bitmap.Config.ARGB_8888)
            val cv = android.graphics.Canvas(out); var y = 0
            film.chunked(8).forEach { g -> g.filterIndexed { i, _ -> i in listOf(0, 1, 3, 5) }.forEachIndexed { i, b -> cv.drawBitmap(b, (i * b.width).toFloat(), y.toFloat(), null) }; y += g.maxOf { it.height } }
            java.io.File("build/screens/spill_${m.name.lowercase()}.png").outputStream().use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
            compose.mainClock.autoAdvance = true
        }
        org.junit.Assert.assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
