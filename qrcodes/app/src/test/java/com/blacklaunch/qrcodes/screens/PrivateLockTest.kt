package com.blacklaunch.qrcodes.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.MainActivity
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.ui.PrivateLock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Приватне відкрите, лише поки воно на екрані. Android 10 — тут запит PIN є окремим екраном, тож його видно тестові,
 * і програма на цей час згортається (найважчий випадок для правила «згорнули — закрито»).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w411dp-h891dp-xxhdpi")
class PrivateLockTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun seed(): Unit = runBlocking {
        shadowOf(context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).setIsDeviceSecure(true)
        val dao = QrDatabase.get(context).codes()
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.insert(QrCode(content = "secret-1", name = NAME, isPrivate = true, favoriteAt = 1))
        dao.insert(QrCode(content = "secret-2", name = OTHER, isPrivate = true, favoriteAt = 2))
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1000)
        compose.waitForIdle()
    }

    /** Код на весь екран — окреме вікно з його назвою. */
    private fun opened(name: String = NAME) = compose.onAllNodes(hasText(name) and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty()

    private fun ActivityScenario<MainActivity>.asked(): Intent? {
        var intent: Intent? = null
        onActivity { intent = shadowOf(it).nextStartedActivityForResult?.intent }
        return intent
    }

    private fun tap(name: String = NAME) {
        compose.onAllNodesWithText(name).onFirst().performClick()
        settle()
    }

    /** Дотик → запит PIN → «так»: програма на час запиту згортається, як на справжньому телефоні. */
    private fun ActivityScenario<MainActivity>.unlock(name: String = NAME) {
        tap(name)
        val ask = asked()
        assertNotNull("мав спитати відбиток чи PIN", ask)
        moveToState(Lifecycle.State.CREATED)
        onActivity { shadowOf(it).receiveResult(ask, Activity.RESULT_OK, null) }
        moveToState(Lifecycle.State.RESUMED)
        settle()
        assertEquals("після «так» код мав відкритись", true, opened(name))
    }

    private fun run(test: ActivityScenario<MainActivity>.() -> Unit) = ActivityScenario.launch(MainActivity::class.java).use {
        settle()
        it.test()
    }

    @Test
    fun closedCodeAsksAgainAtOnce() = run {
        unlock()
        androidx.test.espresso.Espresso.pressBack()
        settle()
        assertEquals(false, opened())
        // Одразу, без «ще хвилину відкрито»: і цей самий, і будь-який інший приватний.
        unlock(OTHER)
        androidx.test.espresso.Espresso.pressBack()
        settle()
        unlock()
    }

    @Test
    fun leavingTheAppLocks() = run {
        unlock()
        moveToState(Lifecycle.State.CREATED)
        moveToState(Lifecycle.State.RESUMED)
        settle()
        assertEquals(false, opened())
        unlock()
    }

    @Test
    fun untouchedCodeHidesItself() = run {
        unlock()
        compose.mainClock.advanceTimeBy(PrivateLock.IDLE_MS / 2)
        settle()
        assertEquals("ще рано ховати", true, opened())
        compose.mainClock.advanceTimeBy(PrivateLock.IDLE_MS)
        settle()
        assertEquals(false, opened())
        assertNull(asked())
    }

    private companion object {
        const val NAME = "Сейф"
        const val OTHER = "Домофон"
    }
}
