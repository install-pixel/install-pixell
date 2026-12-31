package com.blacklaunch.qrcodes.screens

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ActivityScenario
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.Plan
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.label.LabelScreen
import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.label.SizeDialog
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.qr.EnterKey
import com.blacklaunch.qrcodes.qr.FieldType
import com.blacklaunch.qrcodes.qr.FormField
import com.blacklaunch.qrcodes.qr.ScanForm
import com.blacklaunch.qrcodes.share.GiveActions
import com.blacklaunch.qrcodes.share.GiveBody
import com.blacklaunch.qrcodes.share.NearbyBody
import com.blacklaunch.qrcodes.share.NearbyState
import com.blacklaunch.qrcodes.share.Trouble
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.BackBar
import com.blacklaunch.qrcodes.ui.BatchDialog
import com.blacklaunch.qrcodes.ui.ChoiceChip
import com.blacklaunch.qrcodes.ui.CreatePage
import com.blacklaunch.qrcodes.ui.EnterChoice
import com.blacklaunch.qrcodes.ui.EqualWidthRow
import com.blacklaunch.qrcodes.ui.FormEditorDialog
import com.blacklaunch.qrcodes.ui.FormKind
import com.blacklaunch.qrcodes.ui.Glyph
import com.blacklaunch.qrcodes.ui.InputMode
import com.blacklaunch.qrcodes.ui.KindPicker
import com.blacklaunch.qrcodes.ui.OptionsDialog
import com.blacklaunch.qrcodes.ui.PayloadForm
import com.blacklaunch.qrcodes.ui.RoundButton
import com.blacklaunch.qrcodes.ui.SavedListActions
import com.blacklaunch.qrcodes.ui.ScanFormScreen
import com.blacklaunch.qrcodes.ui.ScannerTest
import com.blacklaunch.qrcodes.ui.SheetButton
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.ThemeMode
import com.blacklaunch.qrcodes.ui.Tone
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.Palettes
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import com.blacklaunch.qrcodes.ui.theme.pageBackground
import com.blacklaunch.qrcodes.label.Chip
import com.blacklaunch.qrcodes.label.Tool
import com.blacklaunch.qrcodes.ui.ChoiceRow
import com.blacklaunch.qrcodes.ui.MenuRow
import com.blacklaunch.qrcodes.ui.SettingRow
import com.blacklaunch.qrcodes.ui.SwitchRow
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * «Нічого не стрибає» (RULES.md, К1, К2, С1–С3, Т3). Не знімки «для очей», а виміри: тест сам торкається кожного вибору в
 * кожному вікні й порівнює, чи все довкола лишилось на місці. Нове вікно з вибором — додати в [windows].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "uk-w411dp-h891dp-xhdpi")
class SteadyTest {
    @get:Rule val compose = createEmptyComposeRule()

    private data class Look(val lang: String, val theme: ThemeMode, val font: Float = 1f, val width: Int = 411) {
        override fun toString() = "$lang/${theme.name.lowercase()}/шрифт $font/$width dp"
    }

    private val langs = listOf("uk", "pl", "en")
    private val themes = listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY)

    /** Шрифт теми міняє ширину літер, тож для розкладки досить однієї теми на шрифт: Exo 2 і Cousine. */
    private val looks = langs.flatMap { listOf(Look(it, ThemeMode.MIDNIGHT), Look(it, ThemeMode.IVORY), Look(it, ThemeMode.IVORY, 1.5f, 360)) }

    @After fun reset() = RuntimeEnvironment.setFontScale(1f)

    private fun <T> on(look: Look, content: @Composable () -> Unit, body: () -> T): T {
        RuntimeEnvironment.setQualifiers("+${look.lang}-w${look.width}dp")
        RuntimeEnvironment.setFontScale(look.font)
        AppStyle.mode = look.theme
        Oled.palette = Palettes.of(look.theme)
        return ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { it.setContent { QrTheme { SheetTheme { Box(Modifier.fillMaxSize().pageBackground()) { content() } } } } }
            settle()
            body()
        }
    }

    private fun settle() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1200)
        compose.waitForIdle()
    }

    private fun walk(n: SemanticsNode, into: MutableList<SemanticsNode>) {
        into += n
        n.children.forEach { walk(it, into) }
    }

    private fun nodes(merged: Boolean = true): List<SemanticsNode> =
        compose.onAllNodes(isRoot(), useUnmergedTree = !merged).fetchSemanticsNodes(atLeastOneRootRequired = false).flatMap { r -> mutableListOf<SemanticsNode>().also { walk(r, it) } }

    private fun SemanticsNode.words(): String =
        (config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()).joinToString(" ")

    private class Spot(val rect: Rect, val clickable: Boolean, val words: String)

    private fun spots(): Map<Int, Spot> = nodes().associate {
        it.id to Spot(Rect(it.positionInRoot, it.size.toSize()), SemanticsActions.OnClick in it.config, it.words())
    }

    /** Що зрушилось чи змінило розмір: кнопки — будь-які; тексти — ті, що не змінили слів. */
    private fun moved(before: Map<Int, Spot>, after: Map<Int, Spot>): List<String> = after.mapNotNull { (id, a) ->
        val b = before[id] ?: return@mapNotNull null
        if (!a.clickable && (a.words.isEmpty() || a.words != b.words)) return@mapNotNull null
        val d = maxOf(abs(a.rect.left - b.rect.left), abs(a.rect.top - b.rect.top), abs(a.rect.right - b.rect.right), abs(a.rect.bottom - b.rect.bottom))
        if (d > 1.5f) "«${b.words}» → «${a.words}»: ${b.rect} → ${a.rect}" else null
    }

    // ---------- Вікна з вибором ----------

    private val form = ScanForm(
        id = "steady", name = "Прийомка",
        fields = listOf(
            FormField("Склад", FieldType.TEXT, value = "A1"),
            FormField("Код", FieldType.SCAN),
            FormField("К-сть", FieldType.NUMBER, value = "9"),
            FormField("Стан", FieldType.CHOICE, options = listOf("OK", "Пошкоджено")),
            FormField("Дата", FieldType.DATE, dateEditable = true),
        ),
    )

    private val windows: List<Pair<String, @Composable () -> Unit>> = listOf(
        "Створити" to {
            var kind by remember { mutableStateOf(CodeKind.QR) }
            Create(TextFieldValue(""), kind) { kind = it }
        },
        "Wi‑Fi" to { PayloadForm(FormKind.Wifi, {}) { _, _ -> } },
        "Серія" to { BatchDialog(false, CodeKind.QR, {}) { _, _ -> } },
        "Вид коду" to {
            var kind by remember { mutableStateOf(CodeKind.AUTO) }
            KindPicker(kind, {}) { kind = it }
        },
        "Спосіб Enter" to {
            var mode by remember { mutableIntStateOf(EnterKey.NONE) }
            Column(Modifier.padding(16.dp)) { EnterChoice(mode) { mode = it } }
        },
        "Перевірка сканера" to {
            var mode by remember { mutableIntStateOf(EnterKey.NONE) }
            ScannerTest(mode, Modifier.padding(16.dp)) { mode = it }
        },
        "Вибір переходу" to {
            OptionsDialog("Після поля", listOf(1 to "Enter", 2 to "Tab", 3 to "↓"), 1, {}, times = 1, timesFor = { it != 1 }, hint = { if (it == 3) "Стрілка вниз переводить курсор на рядок нижче, у наступне поле форми термінала." else null }) { _, _ -> }
        },
        "Розмір наклейки" to { SizeDialog(LabelSize(150f, 100f), {}) {} },
        "Наклейка" to { LabelScreen(listOf(QrCode(id = 1, content = "PALETA-001", name = "Палета")), emptyList(), {}, {}) },
        "Форма" to { ScanFormScreen(form, emptyList(), {}, {}, {}, {}) },
        "Редактор форми" to { FormEditorDialog(form, {}) {} },
        "Поділитися" to { GiveBody(Plan(12, 1, 2, 3, listOf("Логін", "Контейнер")), true, {}, GiveActions()) },
    )

    @Composable
    private fun Create(input: TextFieldValue, kind: CodeKind, selection: Int? = null, onKind: (CodeKind) -> Unit = {}) = CreatePage(
        input = input, onInputChange = {}, mode = InputMode.Manual, onModeClick = {}, onSave = {},
        saved = listOf(QrCode(id = 1, content = "K-1", name = "Перший")), folders = listOf(Folder(id = 1, name = "Папка 1", sortOrder = 1)),
        listActions = SavedListActions({}, {}, {}, {}, {}, { _, _ -> }, { _, _ -> }), focusRequester = remember { FocusRequester() },
        format = kind, onFormatChange = onKind, selectionCount = selection,
    )

    /** Торкаємось по черзі кожного вибору й перемикача в кожному вікні: решта має стояти. */
    @Test
    fun choosingMovesNothing() {
        val wrong = mutableListOf<String>()
        var touched = 0
        for (look in looks) for ((name, window) in windows) on(look, window) {
            fun choices() = nodes().filter { SemanticsActions.OnClick in it.config && (SemanticsProperties.Selected in it.config || SemanticsProperties.ToggleableState in it.config) }.map { it.id }
            for (id in choices()) {
                val node = nodes().firstOrNull { it.id == id } ?: continue
                val label = node.words()
                val before = spots()
                compose.runOnUiThread { node.config[SemanticsActions.OnClick].action?.invoke() }
                settle()
                touched++
                moved(before, spots()).forEach { wrong += "$look · $name · дотик «$label»: $it" }
            }
        }
        assertTrue("тест нічого не торкався", touched > 200)
        assertTrue("Зрушилось від вибору (${wrong.size}):\n" + wrong.take(25).joinToString("\n"), wrong.isEmpty())
    }

    /** Порожньо, готовий код, помилка: усе стоїть на місці. (Довгий текст поле розсовує — до чотирьох рядків, це навмисно.) */
    @Test
    fun typingMovesNothing() {
        for (look in looks) {
            var input by mutableStateOf(TextFieldValue(""))
            var kind by mutableStateOf(CodeKind.QR)
            on(look, { Create(input, kind) { kind = it } }) {
                val before = spots()
                for ((text, k) in listOf("ABC-1" to CodeKind.QR, "Ж" to CodeKind.AUTO, "" to CodeKind.EAN8, "96385074" to CodeKind.EAN8)) {
                    compose.runOnIdle { input = TextFieldValue(text); kind = k }
                    settle()
                    // Підказка всередині капсули й «Очистити» міняються — це вміст поля, не розкладка.
                    val bad = moved(before, spots())
                    assertTrue("$look · «$text» $k:\n" + bad.joinToString("\n"), bad.isEmpty())
                }
            }
        }
    }

    /** «Скасувати» під час передавання не тікає з-під пальця, коли з'являється «Ще раз»; панель вибору — від кількості. */
    @Test
    fun statusMovesNothing() {
        for (look in looks) {
            var state by mutableStateOf<NearbyState>(NearbyState.Searching)
            on(look, { NearbyBody(state, "Glyph", {}, sending = true) {} }) {
                val before = spots()
                for (s in listOf(NearbyState.Moving(0.4f), NearbyState.Failed(Trouble.NotFound))) {
                    compose.runOnIdle { state = s }
                    settle()
                    assertEquals("$look · $s", emptyList<String>(), moved(before, spots()))
                }
            }
            var count by mutableIntStateOf(0)
            on(look, { Create(TextFieldValue(""), CodeKind.QR, count) }) {
                val before = spots()
                for (n in listOf(1, 12, 345)) {
                    compose.runOnIdle { count = n }
                    settle()
                    assertEquals("$look · вибрано $n", emptyList<String>(), moved(before, spots()))
                }
            }
        }
    }

    // ---------- Самі кнопки ----------

    /** Кнопка — того самого розміру в кожній мові, темі, зі шрифтом будь-якої величини, у кожному стані й під пальцем. */
    @Test
    fun oneSizeForEveryLanguageThemeFontAndState() {
        val sizes = mutableMapOf<String, MutableMap<String, String>>()
        val texts = listOf(R.string.cancel, R.string.save, R.string.help_back, R.string.apply, R.string.folder_delete_confirm, R.string.near_again)
        for (lang in langs) for (theme in themes) for (font in listOf(1f, 1.5f)) for (state in listOf(true, false)) {
            val look = Look(lang, theme, font)
            on(look, {
                val c = androidx.compose.ui.platform.LocalContext.current
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EqualWidthRow {
                        Box(Modifier.testTag("вибір1")) { ChoiceChip(c.getString(R.string.format_qr), state, Modifier.fillMaxWidth()) {} }
                        Box(Modifier.testTag("вибір2")) { ChoiceChip(c.getString(R.string.format_barcode), !state, Modifier.fillMaxWidth()) {} }
                        Box(Modifier.testTag("вибір3")) { ChoiceChip(if (state) "QR ▾" else "Data Matrix ▾", false, Modifier.fillMaxWidth()) {} }
                    }
                    texts.forEachIndexed { i, t -> Row(Modifier.testTag("кнопка$i")) { SheetButton(c.getString(t), {}, tone = if (state) Tone.Neutral else Tone.Confirm, enabled = state) } }
                    Row(Modifier.testTag("компактна")) { SheetButton(c.getString(R.string.select_all), {}, compact = true, enabled = state) }
                    Row(Modifier.testTag("кругла")) { RoundButton(Glyph.Save, "", {}, enabled = state) }
                    Row(Modifier.testTag("назад")) { BackBar({}) }
                }
            }) {
                val tags = listOf("вибір1", "вибір2", "вибір3") + texts.indices.map { "кнопка$it" } + listOf("компактна", "кругла", "назад")
                fun note(what: String) = tags.forEach { tag ->
                    val r = compose.onNodeWithTag(tag).fetchSemanticsNode()
                    val key = if (tag.startsWith("вибір")) "вибір" else if (tag.startsWith("кнопка")) "кнопка" else tag
                    sizes.getOrPut(key) { mutableMapOf() }.putIfAbsent("${r.size.width}×${r.size.height}", "$look $tag $what")
                }
                note(if (state) "вибрано" else "ні")
                compose.mainClock.autoAdvance = false
                compose.onNodeWithTag("вибір1").performTouchInput { down(center) }
                compose.mainClock.advanceTimeBy(300)
                note("під пальцем")
                compose.onNodeWithTag("вибір1").performTouchInput { up() }
                compose.mainClock.autoAdvance = true
            }
        }
        val many = sizes.filterValues { it.size > 1 }
        assertTrue("Кнопка буває різного розміру:\n" + many.entries.joinToString("\n") { (k, v) -> "$k: $v" }, many.isEmpty())
    }

    /** Напис на кожній кнопці видно цілком і не дрібніше 11 dp — три мови, вузький екран, великий шрифт. */
    @Test
    fun everyButtonTextFits() {
        val wrong = mutableSetOf<String>()
        var seen = 0
        for (look in looks + langs.map { Look(it, ThemeMode.IVORY, 1f, 360) }) for ((name, window) in windows) on(look, window) {
            val all = mutableListOf<Pair<SemanticsNode, Boolean>>()
            fun go(n: SemanticsNode, inside: Boolean) {
                // Ціле вікно теж «натискається» (дотик повз — закрити): кнопка — лише те, що заввишки з кнопку.
                val here = inside || (SemanticsActions.OnClick in n.config && n.size.height < 100 * n.layoutInfo.density.density)
                all += n to here
                n.children.forEach { go(it, here) }
            }
            compose.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach { go(it, false) }
            for ((n, button) in all) {
                if (!button || SemanticsActions.SetText in n.config) continue
                val get = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: continue
                val r = mutableListOf<TextLayoutResult>().also { list -> compose.runOnUiThread { get(list) } }.firstOrNull() ?: continue
                seen++
                val px = with(r.layoutInput.density) { r.layoutInput.style.fontSize.toPx() }
                val cut = r.multiParagraph.didExceedMaxLines || (0 until r.lineCount).any { r.isLineEllipsized(it) || r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 1.5f }
                // Слово посеред рядка не рветься: рядок закінчується на межі слова.
                val text = r.layoutInput.text
                val torn = (0 until r.lineCount - 1).any { l -> r.getLineEnd(l).let { it in 1 until text.length && text[it - 1].isLetter() && text[it].isLetter() } }
                if (torn) wrong += "$look · $name: «${n.words()}» розірвано"
                if (cut) wrong += "$look · $name: «${n.words()}» обрізано"
                if (px < with(r.layoutInput.density) { 10.9.dp.toPx() }) wrong += "$look · $name: «${n.words()}» задрібно"
            }
        }
        assertTrue("тест не бачить написів", seen > 300)
        assertTrue("Написи (${wrong.size}):\n" + wrong.take(30).joinToString("\n"), wrong.isEmpty())
    }

    // ---------- Дотик ----------

    private fun picture(): android.graphics.Bitmap {
        val f = java.io.File("build/tmp/steady.png").apply { parentFile?.mkdirs() }
        captureScreenRoboImage(f.path)
        return android.graphics.BitmapFactory.decodeFile(f.path)
    }

    /** Скільки точок у прямокутнику [r] помітно різняться. */
    private fun differs(a: android.graphics.Bitmap, b: android.graphics.Bitmap, r: Rect): Int {
        var n = 0
        for (y in r.top.toInt() until r.bottom.toInt() step 3) for (x in r.left.toInt() until r.right.toInt() step 3) {
            val p = a.getPixel(x, y)
            val q = b.getPixel(x, y)
            if (abs(android.graphics.Color.red(p) - android.graphics.Color.red(q)) + abs(android.graphics.Color.green(p) - android.graphics.Color.green(q)) + abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(q)) > 12) n++
        }
        return n
    }

    /**
     * Кожен вид кнопки в кожній темі: під пальцем — видно відповідь, після — точнісінько такий, як до дотику. Стереже дві
     * вади, що поверталися: вигляд (іній, «вибране»), який з'являвся лише після першого дотику, і «відтиск», що не гаснув.
     */
    @Test
    fun touchAnswersAndLeavesNoTrace() {
        val wrong = mutableListOf<String>()
        for (theme in themes) on(Look("uk", theme), {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.testTag("вибір")) { ChoiceChip("QR-код", false, Modifier.fillMaxWidth()) {} }
                Row(Modifier.testTag("вибраний")) { ChoiceChip("Штрихкод", true, Modifier.fillMaxWidth()) {} }
                Row(Modifier.testTag("кнопка")) { SheetButton("Назад", {}) }
                Row(Modifier.testTag("кругла")) { RoundButton(Glyph.Save, "", {}) }
                Row(Modifier.testTag("інструмент")) { Tool(Glyph.Copy, "Копія") {} }
                Row(Modifier.testTag("формат")) { Chip("150×100", false, sub = "посилка") {} }
                Row(Modifier.testTag("рядок-вибір")) { SettingRow("Після поля", "Enter") {} }
                Row(Modifier.testTag("рядок меню")) { MenuRow(Glyph.Folder, "Нова папка", {}) }
                Row(Modifier.testTag("рядок із ✓")) { ChoiceRow("Return (CR)", "Для більшості", false) {} }
                Row(Modifier.testTag("перемикач")) { SwitchRow("Рядок стану", true) {} }
            }
        }) {
            compose.mainClock.autoAdvance = false
            for (tag in listOf("вибір", "вибраний", "кнопка", "кругла", "інструмент", "формат", "рядок-вибір", "рядок меню", "рядок із ✓", "перемикач")) {
                val node = compose.onNodeWithTag(tag)
                val area = node.fetchSemanticsNode().boundsInRoot
                val rest = picture()
                node.performTouchInput { down(center) }
                compose.mainClock.advanceTimeBy(600)
                if (differs(rest, picture(), area) < 20) wrong += "$theme · $tag: під пальцем нічого не видно"
                node.performTouchInput { up() }
                compose.mainClock.advanceTimeBy(2500)
                val left = differs(rest, picture(), area)
                if (left > 5) wrong += "$theme · $tag: після дотику вигляд інший ($left точок)"
            }
            compose.mainClock.autoAdvance = true
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Галочки в кнопці-виборі немає, тож матеріал теми мусить показати вибране сам — і на вузькій кнопці, і на всю ширину. */
    @Test
    fun chosenIsVisibleWithoutTick() {
        val wrong = mutableListOf<String>()
        for (theme in themes) {
            var on by mutableStateOf(false)
            on(Look("uk", theme), {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (w in listOf(112, 180, 250, 300, 379)) Row(Modifier.testTag("w$w")) { ChoiceChip("Варіант", on, Modifier.width(w.dp)) {} }
                    Row(Modifier.testTag("формат")) { Chip("150×100", on, sub = "посилка") {} }
                }
            }) {
                val before = picture()
                compose.runOnIdle { on = true }
                settle()
                val after = picture()
                captureScreenRoboImage("build/screens/chosen_${theme.name.lowercase()}.png")
                for (tag in listOf("w112", "w180", "w250", "w300", "w379", "формат")) {
                    val area = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                    val part = differs(before, after, area) * 9f / (area.width * area.height)
                    println("chosen $theme $tag ${"%.3f".format(part)}")
                    if (part < 0.10f) wrong += "$theme · $tag: вибране майже не відрізнити (${"%.1f".format(part * 100)} %)"
                }
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Недоступна кнопка тьмяніє, а не зникає (К4): її видно на тлі, і вона не така, як доступна. */
    @Test
    fun disabledIsDimNotGone() {
        val wrong = mutableListOf<String>()
        for (theme in themes) {
            var stage by mutableIntStateOf(0)
            on(Look("uk", theme), {
                val live = stage == 1
                val hide = if (stage == 2) Modifier.alpha(0f) else Modifier
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.testTag("кнопка").then(hide)) { SheetButton("Поділитися", {}, enabled = live) }
                    Row(Modifier.testTag("кругла").then(hide)) { RoundButton(Glyph.Save, "", {}, enabled = live) }
                    Row(Modifier.testTag("інструмент").then(hide)) { Tool(Glyph.Copy, "Копія", enabled = live) {} }
                    Row(Modifier.testTag("видалити").then(hide)) { Tool(Glyph.Delete, "Видалити", enabled = live, danger = true) {} }
                }
            }) {
                val shots = (0..2).map { n ->
                    compose.runOnIdle { stage = n }
                    settle()
                    if (n == 0) captureScreenRoboImage("build/screens/disabled_${theme.name.lowercase()}.png")
                    picture()
                }
                for (tag in listOf("кнопка", "кругла", "інструмент", "видалити")) {
                    val area = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                    if (differs(shots[0], shots[2], area) < 60) wrong += "$theme · $tag: недоступної не видно зовсім (${differs(shots[0], shots[2], area)})"
                    if (differs(shots[0], shots[1], area) < 60) wrong += "$theme · $tag: недоступна така сама, як доступна"
                }
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
