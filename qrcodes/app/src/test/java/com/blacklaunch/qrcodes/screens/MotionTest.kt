package com.blacklaunch.qrcodes.screens

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.MainActivity
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.ui.AppStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

/**
 * Рух (RULES.md, Д8): на кожному екрані проводимо пальцем на всі боки — коротко й довго, швидко й повільно — і дивимось
 * КОЖЕН кадр, а не лише те, де все стало. Ніщо не їде проти пальця й не стрибає після того, як уже стояло.
 * Новий екран — додати в [places].
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "uk-w411dp-h891dp-xhdpi")
class MotionTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val dao get() = QrDatabase.get(context).codes()
    private val density = 2f

    private fun seed(many: Boolean): Unit = runBlocking {
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.foldersSnapshot().forEach { dao.deleteFolderRow(it.id) }
        val folder = dao.insertFolder(Folder(name = FOLDER, sortOrder = 100))
        dao.insert(QrCode(content = "in-1", name = "Полиця", sortOrder = 1, folderId = folder))
        for (i in 1..if (many) 30 else 2) {
            dao.insert(QrCode(content = "c-$i", name = "Код $i", sortOrder = 50L - i))
            dao.insert(QrCode(content = "f-$i", name = "Вибраний $i", sortOrder = 10L, favoriteAt = i.toLong()))
        }
    }

    private fun tap(text: String) {
        compose.onAllNodesWithText(text).onLast().performClick()
        settle()
    }

    private fun tap(id: Int) = tap(context.getString(id))

    private val places: List<Pair<String, () -> Unit>> = listOf(
        "Вибране" to {},
        "Створити" to { tap(R.string.page_create) },
        "Папка" to { tap(R.string.page_create); tap(FOLDER) },
        "Код на весь екран" to { tap("Вибраний 1") },
        "Налаштування" to { compose.onNodeWithContentDescription(context.getString(R.string.settings)).performClick(); settle() },
    )

    private fun settle() {
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.waitForIdle()
    }

    private fun words(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }

    /** Де зараз кожен напис (dp). */
    private fun spots(): Map<String, Offset> {
        val out = HashMap<String, Offset>()
        compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEachIndexed { r, root ->
            fun go(n: SemanticsNode) {
                words(n)?.let { out["$r/${n.id} «${it.take(24)}»"] = n.positionInRoot / density }
                n.children.forEach(::go)
            }
            go(root)
        }
        return out
    }

    private data class Move(val side: String, val dx: Float, val dy: Float, val ms: Int, val hold: Boolean)

    private val moves = listOf("вліво" to Offset(-1f, 0f), "вправо" to Offset(1f, 0f), "вгору" to Offset(0f, -1f), "вниз" to Offset(0f, 1f)).flatMap { (side, d) ->
        listOf(Triple(48f, 64, false), Triple(160f, 128, false), Triple(160f, 480, true)).map { (len, ms, hold) -> Move("$side на ${len.toInt()} dp за $ms мс", d.x * len, d.y * len, ms, hold) }
    }

    /** Один жест, кадр за кадром. Повертає, що пішло не так. */
    private fun watch(from: Offset, move: Move): List<String> {
        val wrong = LinkedHashSet<String>()
        val start = spots()
        val theme = AppStyle.mode
        val root = compose.onAllNodes(isRoot()).onLast()
        compose.mainClock.autoAdvance = false
        val across = move.dx != 0f
        fun along(o: Offset) = if (across) o.x else o.y
        val finger = if (across) move.dx else move.dy
        // Стояло кілька кадрів — стрибнуло — знову стоїть. Швидкий старт (далі їде) і останній крок інерції — не стрибок.
        val last = ArrayDeque(List(STILL + 2) { start })
        fun look(moving: Boolean) {
            val now = spots()
            for ((name, at) in now) {
                val first = start[name]
                if (first != null) {
                    val gone = along(at) - along(first)
                    if (gone * finger < 0 && abs(gone) > if (moving) 1f else SOFT) wrong += "$name їде проти пальця"
                }
                if (moving) continue
                val was = last.map { it[name]?.let(::along) ?: Float.NaN }
                val b = was[STILL]
                val c = was.last()
                if (was.take(STILL).all { abs(it - b) < 0.5f } && abs(c - b) > 4f && abs(along(at) - c) < 0.5f) wrong += "$name стояло й стрибнуло на ${(c - b).toInt()} dp"
            }
            last.removeFirst()
            last.addLast(now)
        }
        val steps = move.ms / 16
        root.performTouchInput { down(from * density) }
        repeat(steps) {
            root.performTouchInput { moveBy(Offset(move.dx, move.dy) / steps.toFloat() * density, 16) }
            look(true)
        }
        if (move.hold) repeat(12) { root.performTouchInput { advanceEventTime(16); move() }; look(true) }
        root.performTouchInput { up() }
        repeat(70) { compose.mainClock.advanceTimeBy(16); look(false) }
        settle()
        // Жест виявився дотиком і вибрав іншу тему: шрифт інший, написи перескладались — це не рух.
        return if (AppStyle.mode == theme) wrong.toList() else emptyList()
    }

    private fun check(many: Boolean) {
        val wrong = mutableListOf<String>()
        var gestures = 0
        for ((place, open) in places) {
            var scene: ActivityScenario<MainActivity>? = null
            var start: Map<String, Offset> = emptyMap()
            for (from in listOf(Offset(200f, 250f), Offset(200f, 600f))) for (move in moves) {
                // Після жесту екран інший (перегорнулось, видалилось, відкрилось) — починаємо наново з того самого місця.
                if (scene == null || spots() != start) {
                    scene?.close()
                    seed(many)
                    scene = ActivityScenario.launch(MainActivity::class.java)
                    settle()
                    open()
                    start = spots()
                }
                gestures++
                watch(from, move).take(2).forEach { wrong += "$place (${if (many) "багато" else "мало"}), з $from ${move.side}: $it" }
            }
            scene?.close()
        }
        assertTrue("жестів замало: $gestures", gestures >= 90)
        assertTrue("Рух не такий (${wrong.size}):\n" + wrong.take(40).joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun nothingMovesAgainstTheFinger() = check(many = false)

    @Test
    fun longListsMoveWithTheFinger() = check(many = true)

    private companion object {
        const val FOLDER = "Склад"

        /** Пружина після відпускання може ледь перейти своє місце (рядок після недотягнутого видалення — 4 dp). */
        const val SOFT = 6f

        /** Стільки кадрів поспіль не рухалось — отже, вже стояло. */
        const val STILL = 3
    }
}
