package com.blacklaunch.qrcodes.screens

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.ui.CreatePage
import com.blacklaunch.qrcodes.ui.InputMode
import com.blacklaunch.qrcodes.ui.SavedListActions
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Порожнє поле з кодом від'їжджає вгору разом зі списком і повертається; з кодом — стоїть на місці. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HeaderLiftTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var input by mutableStateOf(TextFieldValue(""))
    private var openFolder by mutableStateOf<Long?>(null)

    private fun show(count: Int) = rule.setContent {
        QrTheme {
            SheetTheme {
                CreatePage(
                    input = input, onInputChange = { input = it }, mode = InputMode.Manual, onModeClick = {}, onSave = {},
                    saved = (1..count).map { QrCode(id = it.toLong(), content = "K-$it", folderId = it.toLong()) },
                    folders = (1..count).map { Folder(id = it.toLong(), name = "Папка $it", sortOrder = 1000L - it) },
                    listActions = SavedListActions({}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }), focusRequester = FocusRequester(), format = CodeKind.QR, onFormatChange = {},
                    openFolderId = openFolder, onOpenFolder = { openFolder = it },
                )
            }
        }
    }

    private fun top(): Dp = rule.onNodeWithText("Папка 1").getUnclippedBoundsInRoot().top

    /** Палець по списку: [part] висоти екрана (< 0 — угору), повільно, без розгону. */
    private fun drag(part: Float) {
        rule.onRoot().performTouchInput {
            val from = if (part < 0) height * 0.75f else height * 0.55f
            swipe(androidx.compose.ui.geometry.Offset(centerX, from), androidx.compose.ui.geometry.Offset(centerX, from + height * part), 1500)
        }
        rule.waitForIdle()
    }

    @Test
    fun emptyFieldLiftsAndComesBack() {
        show(30)
        val start = top()
        drag(-0.1f)
        val lifted = top()
        assertTrue("верх мав піднятись: $start → $lifted", lifted < start)
        repeat(3) { drag(0.3f) }
        assertEquals(start.value, top().value, 1f)
    }

    @Test
    fun fieldComesBackWhenTyping() {
        show(30)
        val start = top()
        drag(-0.1f)
        assertTrue(top() < start)
        rule.runOnIdle { input = TextFieldValue("ABC-1") }
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(1000)
        assertTrue(rule.onNodeWithText("Папка 1").getUnclippedBoundsInRoot().top > start - androidx.compose.ui.unit.Dp(40f))
    }

    /** Швидкий короткий змах: палець пройшов [dp], відпустив на швидкості. */
    private fun flick(from: Float, dp: Float) {
        rule.onRoot().performTouchInput {
            val y = height * from
            swipe(androidx.compose.ui.geometry.Offset(centerX, y), androidx.compose.ui.geometry.Offset(centerX, y + dp * density), 80)
        }
        rule.waitForIdle()
    }

    /** Відпустив палець на ходу — верх їде далі за інерцією, а не завмирає там, де відпустили. */
    @Test
    fun fieldGlidesBackAfterFlick() {
        show(30)
        val start = top()
        repeat(2) { drag(-0.2f) }
        repeat(8) { if (top() > Dp(0f) && start.value - top().value > 150f) return@repeat; drag(-0.05f) }
        assertTrue("верх мав сховатись", start.value - top().value > 150f)
        // Слабкий змах: палець пройшов 60 — верх їде помітно далі. Звичайний (на відео Вадима ~3800 dp/с) — до кінця.
        val hidden = top().value
        flick(0.5f, 60f)
        assertTrue("мало їхати далі за палець: $hidden → ${top()}", top().value - hidden > 90f)
        flick(0.5f, 120f)
        assertEquals("одного змаху має вистачити", start.value, top().value, 2f)
    }

    /** Те саме, коли список прогорнуто: доїхав до початку — і верх повертається тим самим рухом. */
    @Test
    fun listAndFieldComeBackInOneFlick() {
        show(30)
        val start = top()
        repeat(2) { drag(-0.3f) }
        flick(0.4f, 250f)
        assertEquals(start.value, top().value, 2f)
    }

    /** За саме місце під код: змах угору ховає його з інерцією, униз — повертає. */
    @Test
    fun fieldItselfGlides() {
        show(30)
        val start = top()
        flick(0.25f, -70f)
        assertTrue("мало від'їхати далі, ніж пройшов палець: $start → ${top()}", start.value - top().value > 90f)
    }

    /** Дотик під час інерції лише зупиняє: нічого не відкривається, і наступний дотик працює. */
    @Test
    fun touchCatchesTheGlide() {
        show(30)
        val start = top()
        repeat(2) { drag(-0.2f) }
        rule.mainClock.autoAdvance = false
        rule.onRoot().performTouchInput { swipe(androidx.compose.ui.geometry.Offset(centerX, height * 0.5f), androidx.compose.ui.geometry.Offset(centerX, height * 0.5f + 60f * density), 80) }
        rule.mainClock.advanceTimeBy(48)
        rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(centerX, height * 0.7f)) }
        rule.mainClock.advanceTimeBy(32)
        val caught = top()
        rule.mainClock.advanceTimeBy(300)
        assertEquals("палець на екрані — нічого не їде", caught.value, top().value, 1f)
        rule.onRoot().performTouchInput { up() }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        assertEquals("ловлячи, нічого не відкрили", null, openFolder)
        assertTrue(top() <= start)
        rule.onNodeWithText("Папка 5").performClick()
        rule.waitForIdle()
        assertEquals(5L, openFolder)
    }

    @Test
    fun shortListStaysPut() {
        show(2)
        val start = top()
        drag(-0.2f)
        assertEquals(start.value, top().value, 1f)
    }

    /** Верх сховано, відкрили папку з одним кодом (вміщається, гортати нічого) — тягнеш униз, і поле повертається. */
    @Test
    fun fieldComesBackInShortFolder() {
        show(30)
        repeat(3) { drag(-0.3f) }
        rule.runOnIdle { openFolder = 1 }
        rule.waitForIdle()
        val lifted = top()
        repeat(3) { drag(0.3f) }
        assertTrue("поле мало повернутись: $lifted → ${top()}", top() > lifted + androidx.compose.ui.unit.Dp(100f))
    }
}
