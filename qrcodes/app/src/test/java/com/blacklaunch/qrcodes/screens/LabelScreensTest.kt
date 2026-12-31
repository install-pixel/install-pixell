package com.blacklaunch.qrcodes.screens

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.label.DraftStore
import com.blacklaunch.qrcodes.label.Element
import com.blacklaunch.qrcodes.label.LabelDesign
import com.blacklaunch.qrcodes.label.LabelScreen
import com.blacklaunch.qrcodes.label.Scenes
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Екран наклейки: знімки станів (і перевірка, що «Змінити → Фон» справді вибирає тло). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "uk-w411dp-h891dp-xxhdpi")
class LabelScreensTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(800)
        // Напівпрозорі шари, що з'явились після дотику, малюються з другого кадру — перший знімок лише «розігріває».
        repeat(2) { captureScreenRoboImage("build/screens/$name.png") }
    }

    @Test
    fun sceneBackground() {
        // Як у користувача: на наклейці лише фон (сцена), кодів немає — і нічого не вибрано.
        val draft = Scenes.apply(Scenes.all[0], LabelDesign(), listOf(Element.Qr(1, 50f, 50f, "x", "x", 20f))).let { it.copy(elements = emptyList()) }
        DraftStore(context).save(draft.copy(elements = listOf(Element.Qr(1, 20f, 20f, "x", "x", 12f))))
        compose.setContent { QrTheme { LabelScreen(listOf(QrCode(content = "x")), emptyList(), {}, {}) } }
        shot("label_01_scene")
        // Прибрати єдиний код — лишається сам фон, нічого не вибрано (як на відео користувача).
        compose.onAllNodesWithText(context.getString(R.string.delete)).onLast().performClick()
        shot("label_02_edit")
        compose.onAllNodesWithText(context.getString(R.string.label_background)).onLast().performClick()
        shot("label_03_bg_selected")
        // Розмір наклейки: готові формати з підписами й положення (альбомна / книжкова).
        compose.onAllNodesWithText("150×100", substring = true).onFirst().performClick()
        shot("label_04_size")
    }
}
