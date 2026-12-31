package com.blacklaunch.qrcodes.screens

import android.content.Context
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.MainActivity
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.ui.ThemeMode
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Знімки основних екранів у кожній темі (і мовах) — для перевірки вигляду без телефону: `./gradlew
 * testDebugUnitTest -Pscreens`, картинки — у `app/build/screens/`. Вигляд оцінюють очі, а чи кожен екран узагалі відкрився — сам тест.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val themes = listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY)

    private fun seed() = runBlocking {
        val dao = QrDatabase.get(context).codes()
        // База спільна з іншими тестами: лишаємо тільки своє.
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.foldersSnapshot().forEach { dao.deleteFolderRow(it.id) }
        com.blacklaunch.qrcodes.label.CollectionStore.refs(context).forEach { com.blacklaunch.qrcodes.label.CollectionStore.delete(context, it.id) }
        val now = System.currentTimeMillis()
        dao.insert(QrCode(content = "login-user-7", name = "Логін", favoriteAt = now, sortOrder = now))
        dao.insert(QrCode(content = "590123412345", name = "Пароль", format = "BARCODE", favoriteAt = now - 1, sortOrder = now - 1))
        dao.insert(QrCode(content = "https://example.com/shop", sortOrder = now - 2))
        dao.insert(QrCode(content = "WIFI:T:WPA;S:Home;P:secret;;", name = "Wi‑Fi дім", sortOrder = now - 3))
        val folder = dao.createFolder("Логування", emptyList(), now - 4)
        dao.insert(QrCode(content = "box-0001", name = "Контейнер", folderId = folder, sortOrder = now - 5))
        dao.insert(QrCode(content = "gate-9911", name = "Ворота", isPrivate = true, favoriteAt = now - 3, sortOrder = now - 1))
        listOf("Контейнер 0001" to "box-0001", "Рампа 4" to "ramp-4").forEachIndexed { i, (title, content) ->
            com.blacklaunch.qrcodes.label.CollectionStore.save(
                context, com.blacklaunch.qrcodes.label.LabelRenderer(),
                com.blacklaunch.qrcodes.label.LabelDesign(com.blacklaunch.qrcodes.label.LabelSize(58f, 40f), listOf(com.blacklaunch.qrcodes.label.Element.Qr(1, 29f, 20f, content, title, 24f))),
                id = 5L + i,
            )
        }
        // Форма з кодом на обкладинці — у вибраному видно її спільний код.
        val form = com.blacklaunch.qrcodes.qr.ScanForm(
            id = "f1", name = "Прийомка",
            fields = listOf(com.blacklaunch.qrcodes.qr.FormField(label = "Склад", type = com.blacklaunch.qrcodes.qr.FieldType.TEXT, value = "A1"), com.blacklaunch.qrcodes.qr.FormField(label = "К-сть", type = com.blacklaunch.qrcodes.qr.FieldType.TEXT, value = "12")),
            cover = true,
        )
        com.blacklaunch.qrcodes.data.FormStore(context).save(form)
        dao.insert(QrCode(content = form.link, name = form.name, format = com.blacklaunch.qrcodes.qr.ScanForm.LINK_FORMAT, favoriteAt = now - 2, sortOrder = now - 6))
    }

    private fun theme(mode: ThemeMode, lang: String) {
        context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putString("theme", mode.name)
            .putString("language", when (lang) { "uk" -> "Ukrainian"; "pl" -> "Polish"; else -> "English" })
            .commit()
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(800)
        captureScreenRoboImage("build/screens/$name.png")
    }

    private fun str(id: Int) = context.getString(id)

    private val broken = mutableListOf<String>()

    /** Екран не відкрився — знімаємо решту, але тест падає (раніше такі збої мовчки губились, і «пройшло» нічого не значило). */
    private fun step(name: String, body: () -> Unit) {
        runCatching(body).onFailure { broken += "${com.blacklaunch.qrcodes.ui.AppStyle.mode} · $name: ${it.message?.lineSequence()?.first()}" }
    }

    private fun back() = runCatching { compose.onAllNodesWithText(str(R.string.help_back)).onLast().performClick() }

    @Test
    fun main() {
        seed()
        for (mode in themes) {
            RuntimeEnvironment.setQualifiers("+uk")
            theme(mode, "uk")
            val t = mode.name.lowercase()
            ActivityScenario.launch(MainActivity::class.java).use {
                shot("${t}_01_favorites")
                // Код на весь екран і форма (з обкладинки у вибраному).
                step("крок 1") {
                    compose.onAllNodesWithText("Логін").onFirst().performClick()
                    shot("${t}_08_fullscreen")
                    androidx.test.espresso.Espresso.pressBack()
                    compose.waitForIdle()
                }
                step("крок 2") {
                    compose.onAllNodesWithText("Прийомка").onFirst().performClick()
                    shot("${t}_09_form")
                    androidx.test.espresso.Espresso.pressBack()
                    compose.waitForIdle()
                }
                step("крок 3") {
                    compose.onNodeWithContentDescription(str(R.string.settings)).performClick()
                    shot("${t}_02_settings")
                    compose.onAllNodesWithText(str(R.string.help)).onFirst().performClick()
                    shot("${t}_03_help")
                    compose.onAllNodesWithText(str(R.string.help_settings_t)).onFirst().performClick()
                    shot("${t}_04_help_settings")
                    back(); back(); back()
                }
                // Перевірка сканера (Enter у кодах) — з головної сторінки Налаштувань.
                step("крок 4") {
                    compose.mainClock.advanceTimeBy(800)
                    compose.onNodeWithContentDescription(str(R.string.settings)).performClick()
                    compose.waitForIdle()
                    compose.onAllNodesWithText(str(R.string.enter_none)).onFirst().performScrollTo()
                    shot("${t}_12_settings_enter")
                    // Рядок «Перевірка сканера» — вище від кнопки «Назад» (інакше дотик влучить у неї).
                    compose.onAllNodesWithText(str(R.string.enter_title)).onFirst().performTouchInput { swipeUp(startY = centerY, endY = centerY - 900f, durationMillis = 400) }
                    compose.mainClock.advanceTimeBy(1200)
                    compose.waitForIdle()
                    compose.onAllNodesWithText(str(R.string.scanner_test)).onFirst().performClick()
                    shot("${t}_11_scanner_test")
                    back()
                    compose.mainClock.advanceTimeBy(800)
                    back()
                    compose.mainClock.advanceTimeBy(800)
                }
                step("крок 5") {
                    compose.onAllNodesWithText(str(R.string.page_create)).onFirst().performClick()
                    shot("${t}_05_create")
                    // Вибір кількох і пошук — у списку під прев'ю.
                    step("крок 6") {
                        compose.onAllNodesWithText("Пароль").onLast().performTouchInput { longClick() }
                        compose.mainClock.advanceTimeBy(800)
                        compose.onAllNodesWithText(str(R.string.menu_deep)).onLast().performClick()
                        compose.mainClock.advanceTimeBy(800)
                        compose.onAllNodesWithText(str(R.string.select_many)).onLast().performClick()
                        shot("${t}_13_select")
                        androidx.test.espresso.Espresso.pressBack()
                        compose.mainClock.advanceTimeBy(800)
                    }
                    compose.onNodeWithContentDescription(str(R.string.mode_choose)).performClick()
                    shot("${t}_06_menu")
                    compose.onAllNodesWithText(str(R.string.menu_ready)).onFirst().performClick()
                    compose.onAllNodesWithText(str(R.string.form_wifi)).onFirst().performClick()
                    shot("${t}_07_wifi")
                    androidx.test.espresso.Espresso.pressBack()
                    compose.mainClock.advanceTimeBy(600)
                }
                // «Мої наклейки» — з «Більше» в меню створення (порожньо — тепле запрошення).
                step("крок 7") {
                    compose.onNodeWithContentDescription(str(R.string.mode_choose)).performClick()
                    compose.waitForIdle()
                    compose.onAllNodesWithText(str(R.string.my_labels)).onFirst().performClick()
                    shot("${t}_10_my_labels")
                }
            }
        }
        org.junit.Assert.assertTrue("Не відкрилось (${broken.size}):\n" + broken.joinToString("\n"), broken.isEmpty())
    }
}
