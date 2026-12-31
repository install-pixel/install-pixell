package com.blacklaunch.qrcodes.screens

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.MainActivity
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Сторінки гортаються лише явним рухом убік і не зі списку «Створити»; видалення свайпом живе. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PageSwipeTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dao get() = QrDatabase.get(context).codes()

    @Before
    fun seed(): Unit = runBlocking {
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.foldersSnapshot().forEach { dao.deleteFolderRow(it.id) }
        dao.insertFolder(Folder(name = FOLDER, sortOrder = 10))
        dao.insert(QrCode(content = "a-1", name = CODE, sortOrder = 5))
        dao.insert(QrCode(content = "f-1", name = FAV, sortOrder = 1, favoriteAt = 1))
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }

    /** Лівий край «Створити»: 0 — вона на екрані, ширина екрана — на екрані «Вибране». */
    private fun createLeft() = compose.onNodeWithText(context.getString(R.string.preview_hint)).getUnclippedBoundsInRoot().left.value
    private fun onCreate() = createLeft() < 200f
    private fun yOf(text: String) = compose.onAllNodesWithText(text).onLast().getUnclippedBoundsInRoot().let { (it.top + it.bottom).value / 2 }
    private fun dialogs() = compose.onAllNodes(isDialog()).fetchSemanticsNodes().size

    private fun swipe(x: Float, y: Float, dx: Float, dy: Float = 0f, ms: Long = 160, hold: Boolean = false, during: () -> Unit = {}) {
        val steps = (ms / 16).toInt()
        compose.onRoot().performTouchInput { down(Offset(x * density, y * density)) }
        repeat(steps) { compose.onRoot().performTouchInput { moveBy(Offset(dx / steps * density, dy / steps * density), 16) } }
        compose.waitForIdle()
        during()
        // Постояв перед тим, як відпустити, — швидкості немає.
        if (hold) compose.onRoot().performTouchInput { advanceEventTime(400); move() }
        compose.onRoot().performTouchInput { up() }
        settle()
    }

    private fun run(create: Boolean, test: () -> Unit) = ActivityScenario.launch(MainActivity::class.java).use {
        settle()
        if (create) {
            compose.onNodeWithText(context.getString(R.string.page_create)).performClick()
            settle()
        }
        assertEquals(create, onCreate())
        test()
    }

    @Test
    fun listNeverTurnsThePage() = run(create = true) {
        val still = createLeft()
        for (row in listOf(FOLDER, CODE)) swipe(60f, yOf(row), 300f) { assertEquals("сторінка не йорзає", still, createLeft(), 0.5f) }
        // Капсула з текстом — так само.
        swipe(100f, 860f, 280f) { assertEquals(still, createLeft(), 0.5f) }
        assertTrue(onCreate())
        assertEquals("рядок не відкрився", 0, dialogs())
    }

    @Test
    fun placeForTheCodeTurnsThePage() = run(create = true) {
        swipe(60f, yOf(context.getString(R.string.preview_hint)), 200f)
        assertTrue("мало перейти у вибране", !onCreate())
    }

    @Test
    fun namesTurnThePage() = run(create = true) {
        swipe(60f, yOf(context.getString(R.string.page_create)), 200f)
        assertTrue(!onCreate())
    }

    @Test
    fun favoritesIgnoreSmallMoves() = run(create = false) {
        val still = createLeft()
        val y = yOf(FAV) - 60f
        swipe(120f, y, -28f, hold = true) { assertEquals("ще рано рушати", still, createLeft(), 0.5f) }
        assertEquals("код не відкрився", 0, dialogs())
        // Навскіс — це не «вбік».
        swipe(300f, 600f, -90f, dy = 90f)
        assertTrue(!onCreate())
        // Повільно й недалеко — повертається.
        swipe(300f, 600f, -120f, ms = 600, hold = true)
        assertEquals(still, createLeft(), 0.5f)
    }

    @Test
    fun favoritesTurnOnClearSwipe() = run(create = false) {
        // Одним жестом: між окремими подіями годинник тесту біжить, і швидкість губиться.
        fun flick(dx: Float) {
            compose.onRoot().performTouchInput { swipe(Offset(300f * density, 600f * density), Offset((300f + dx) * density, 600f * density), 96) }
            settle()
        }
        flick(-40f)
        assertTrue("куций змах — ще не перехід", !onCreate())
        flick(-90f)
        assertTrue("явний змах перегортає", onCreate())
        // Стала рівно там, де стає від дотику до назви.
        val swiped = createLeft()
        for (name in listOf(R.string.page_favorites, R.string.page_create)) {
            compose.onNodeWithText(context.getString(name)).performClick()
            settle()
        }
        assertEquals(createLeft(), swiped, 0.5f)
    }

    @Test
    fun favoritesTurnOnSlowLongDrag() = run(create = false) {
        swipe(380f, 600f, -260f, ms = 800, hold = true)
        assertTrue(onCreate())
    }

    @Test
    fun codeStillDeletesBySwipe() = run(create = true) {
        swipe(380f, yOf(CODE), -300f, ms = 320)
        settle()
        assertEquals(listOf(FAV), runBlocking { dao.snapshot() }.map { it.name })
    }

    private companion object {
        const val FOLDER = "Склад"
        const val CODE = "Рампа"
        const val FAV = "Ворота"
    }
}
