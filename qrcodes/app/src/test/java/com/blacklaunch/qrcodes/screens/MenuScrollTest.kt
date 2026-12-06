package com.blacklaunch.qrcodes.screens

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.getOrNull
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.ItemMenu
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.ThemeMode
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.Palettes
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Невеликий екран і великий шрифт у системі (як у тестувальника): довге меню коду не обрізається — до останнього
 * пункту («Видалити») можна догорнути.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi")
class MenuScrollTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun longMenuScrollsToLastItem() {
        AppStyle.mode = ThemeMode.NOIR
        Oled.palette = Palettes.of(ThemeMode.NOIR)
        compose.setContent {
            val d = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, 1.3f),
            ) {
                QrTheme {
                    SheetTheme {
                        ItemMenu(
                            code = QrCode(id = 1, content = "https://example.com", name = "Стрейч", folderId = 5, favoriteAt = 1L),
                            onDismiss = {}, onFavorite = {}, onRename = {}, onContent = {}, onShare = {}, onCopy = {},
                            onDelete = {}, onToFolder = {}, onFromFolder = {}, onSelect = {}, onBrightness = {},
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1000)
        val delete = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().getString(com.blacklaunch.qrcodes.R.string.delete)
        // Гортаємо до кінця (дією прокрутки — жести в окремому вікні діалогу тестовий рушій передає ненадійно).
        val scroller = compose.onNode(androidx.compose.ui.test.hasScrollAction(), useUnmergedTree = true)
        scroller.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 5000f) }
        compose.mainClock.advanceTimeBy(800)
        captureScreenRoboImage("build/screens/menu_big_font.png")
        val back = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().getString(com.blacklaunch.qrcodes.R.string.help_back)
        // Справжні (не обрізані) межі: boundsInRoot обрізає по видимій області й приховав би обрізаний пункт.
        val delNode = compose.onNodeWithText(delete, useUnmergedTree = true).fetchSemanticsNode()
        val btnNode = compose.onNodeWithText(back, useUnmergedTree = true).fetchSemanticsNode()
        val delBottom = delNode.positionInRoot.y + delNode.size.height
        val btnTop = btnNode.positionInRoot.y
        // Останній пункт повністю над рядком кнопок — догорнули, не обрізаний і не під «Назад».
        org.junit.Assert.assertTrue("Delete bottom $delBottom, Back top $btnTop", delBottom <= btnTop)
    }
}
