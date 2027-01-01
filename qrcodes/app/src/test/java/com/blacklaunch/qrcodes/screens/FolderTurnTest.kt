package com.blacklaunch.qrcodes.screens

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.input.TextFieldValue
import androidx.core.view.drawToBitmap
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.CreatePage
import com.blacklaunch.qrcodes.ui.InputMode
import com.blacklaunch.qrcodes.ui.SavedListActions
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.ThemeMode
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.Palettes
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Папка відкривається й закривається перегортанням (RULES.md, С7): два списки не просвічують один крізь одного. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "uk-w411dp-h891dp-xhdpi")
class FolderTurnTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var openFolder by mutableStateOf<Long?>(null)
    private var folders by mutableStateOf(emptyList<Folder>())
    private var visible = emptyList<Long>()

    private fun show(count: Int = 5, theme: ThemeMode = ThemeMode.IVORY) {
        AppStyle.mode = theme
        Oled.palette = Palettes.of(theme)
        folders = (1..count).map { Folder(id = it.toLong(), name = "Папка $it", sortOrder = 1000L - it) }
        val codes = (1..count * 4).map { QrCode(id = it.toLong(), content = "K-$it", name = "Код $it", folderId = ((it - 1) / 4 + 1).toLong()) }
        rule.setContent {
            QrTheme {
                SheetTheme {
                    Box(Modifier.fillMaxSize().background(Oled.palette.page)) {
                        CreatePage(
                            input = TextFieldValue(""), onInputChange = {}, mode = InputMode.Manual, onModeClick = {}, onSave = {},
                            saved = codes, folders = folders,
                            listActions = SavedListActions({}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }, onVisible = { l -> visible = l.map { it.id } }),
                            focusRequester = FocusRequester(), format = CodeKind.QR, onFormatChange = {},
                            openFolderId = openFolder, onOpenFolder = { openFolder = it },
                        )
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun shot(): Bitmap {
        lateinit var b: Bitmap
        rule.runOnUiThread { b = rule.activity.window.decorView.drawToBitmap() }
        return b
    }

    /** Найтемніше, що є в рядках списку (назви, значки): посеред «одне тане, інше проступає» блідне все разом. */
    private fun darkest(b: Bitmap, top: Int, bottom: Int): Int {
        var min = 255
        for (y in top until bottom step 2) for (x in 0 until b.width) {
            val p = b.getPixel(x, y)
            min = minOf(min, ((p shr 16 and 255) * 3 + (p shr 8 and 255) * 6 + (p and 255)) / 10)
        }
        return min
    }

    /** Кадри переходу через 32 мс, поки все не стане. */
    private fun frames(name: String, start: () -> Unit): List<Bitmap> {
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { start() }
        val out = (0..14).map { rule.mainClock.advanceTimeBy(32); shot() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        File("build/screens/folder").mkdirs()
        out.forEachIndexed { i, b -> File("build/screens/folder/$name-%02d.png".format(i)).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return out
    }

    @Test
    fun rowsNeverShowThroughEachOther() {
        show()
        val d = rule.density.density
        val top = (rule.onNodeWithText("Папка 1").getUnclippedBoundsInRoot().top.value * d).toInt()
        val bottom = (rule.onNodeWithText("Папка 4").getUnclippedBoundsInRoot().bottom.value * d).toInt()
        val rest = darkest(shot(), top, bottom)
        listOf<Pair<String, Long?>>("open" to 3L, "close" to null).forEach { (name, to) ->
            val ink = frames(name) { openFolder = to }.map { darkest(it, top, bottom) }
            assertTrue("$name: рядки блідли посеред переходу — у спокої $rest, по кадрах $ink", ink.all { it <= rest + 25 })
        }
    }

    /** Рядки стоять на тих самих місцях у списку й у папці. */
    @Test
    fun rowsKeepTheirPlaces() {
        show()
        val root = rule.onNodeWithText("Папка 1").getUnclippedBoundsInRoot().top
        rule.onNodeWithText("Папка 1").performClick()
        rule.waitForIdle()
        assertEquals(root.value, rule.onNodeWithText("Код 1").getUnclippedBoundsInRoot().top.value, 0.6f)
        assertEquals(listOf(1L, 2L, 3L, 4L), visible)
    }

    /** Вийшов із папки — список там, де його залишив. */
    @Test
    fun listKeepsItsPlaceWhileInFolder() {
        show(30)
        repeat(3) {
            rule.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(centerX, height * 0.75f), androidx.compose.ui.geometry.Offset(centerX, height * 0.5f), 1500) }
            rule.waitForIdle()
        }
        val name = (8..30).first { n -> runCatching { rule.onNodeWithText("Папка $n").assertIsDisplayed() }.isSuccess }.let { "Папка ${it + 1}" }
        val before = rule.onNodeWithText(name).getUnclippedBoundsInRoot().top
        rule.onNodeWithText(name).performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Назад").performClick()
        rule.waitForIdle()
        assertEquals(null, openFolder)
        assertEquals(before.value, rule.onNodeWithText(name).getUnclippedBoundsInRoot().top.value, 1f)
    }

    /** Швидко відкрив і закрив, не дочекавшись кінця: нічого не падає, лишається загальний список. */
    @Test
    fun quickOpenAndCloseEndsOnTheList() {
        show()
        rule.mainClock.autoAdvance = false
        listOf(2L, null, 4L, null).forEach { rule.runOnUiThread { openFolder = it }; rule.mainClock.advanceTimeBy(90) }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.onNodeWithText("Папка 1").assertIsDisplayed()
        rule.onNodeWithText("Код 13").assertDoesNotExist()
        rule.onNodeWithText("Назад").assertDoesNotExist()
    }

    /** Видалив відкриту папку — вертаємось до списку, і наступна папка відкривається. */
    @Test
    fun deletedFolderLeadsBackToTheList() {
        show()
        rule.runOnIdle { openFolder = 2 }
        rule.waitForIdle()
        rule.runOnIdle { folders = folders.filter { it.id != 2L } }
        rule.waitForIdle()
        assertEquals(null, openFolder)
        rule.onNodeWithText("Папка 1").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Код 1").assertIsDisplayed()
    }
}
