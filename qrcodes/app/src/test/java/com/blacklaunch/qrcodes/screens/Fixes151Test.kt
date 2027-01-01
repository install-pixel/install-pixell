package com.blacklaunch.qrcodes.screens

import android.content.Context
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.MainActivity
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.settings.AppSettings
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Вади, знайдені повним проходом 01.01.2027. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class Fixes151Test {
    @get:Rule val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Закрив пошук жестом «Назад» — поле лишалось у роботі, і клавіатура вискакувала знову. */
    @Test
    fun backFromSearchLeavesTheField() {
        AppSettings(context).tourShown = true
        com.blacklaunch.qrcodes.ui.Helper.tourShown = true
        ActivityScenario.launch(MainActivity::class.java).use { scene ->
            compose.onNodeWithText(context.getString(R.string.page_create)).performClick()
            compose.waitForIdle()
            compose.onNodeWithContentDescription(context.getString(R.string.search)).performClick()
            compose.mainClock.advanceTimeBy(1000)
            compose.waitForIdle()
            fun inField() = compose.onAllNodes(hasSetTextAction() and isFocused()).fetchSemanticsNodes().isNotEmpty()
            assertTrue("пошук одразу готовий до письма", inField())
            scene.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            compose.waitForIdle()
            compose.onNodeWithText(context.getString(R.string.input_hint)).assertExists()
            assertTrue("після «Назад» поле вільне", !inField())
        }
    }
}
