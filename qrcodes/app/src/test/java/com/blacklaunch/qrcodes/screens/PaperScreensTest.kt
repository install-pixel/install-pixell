package com.blacklaunch.qrcodes.screens

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.FormStore
import com.blacklaunch.qrcodes.data.Plan
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.data.Selection
import com.blacklaunch.qrcodes.label.LabelRenderer
import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.qr.FieldType
import com.blacklaunch.qrcodes.qr.FormField
import com.blacklaunch.qrcodes.qr.ScanForm
import com.blacklaunch.qrcodes.share.GiveActions
import com.blacklaunch.qrcodes.share.GiveBody
import com.blacklaunch.qrcodes.share.PaperBody
import com.blacklaunch.qrcodes.share.PaperStack
import com.blacklaunch.qrcodes.share.paperPages
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.EnterAfter
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.ThemeMode
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.Palettes
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import com.blacklaunch.qrcodes.ui.theme.pageBackground
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** «QR для друку» від кодів до кодів: база → намальована наклейка → прочитаний із неї QR → порожня база. І знімки вікна. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "uk-w411dp-h891dp-xhdpi")
class PaperScreensTest {
    @get:Rule val compose = createComposeRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val dao get() = QrDatabase.get(app).codes()
    private val vm by lazy { QrViewModel(app) }
    private val form = ScanForm(
        "f-1", "Прийомка",
        listOf(FormField("Логін", FieldType.TEXT, value = "user"), FormField("Комірка", FieldType.CHOICE, options = listOf("A1", "B2")), FormField("Дата", FieldType.DATE, datePattern = "dd.MM.yyyy", prefix = "D")),
        separator = 1, remember = true, lastValues = listOf("user", "A1", ""), lastEnabled = listOf(true, false, true),
    )

    @Before
    fun clean(): Unit = runBlocking {
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.foldersSnapshot().forEach { dao.deleteFolderRow(it.id) }
        FormStore(app).write(emptyList())
    }

    private suspend fun fill(n: Int): Long {
        val folder = dao.insertFolder(Folder(name = "Склад Львів"))
        val ids = (1..n).map { dao.insert(QrCode(content = "PALETA-%04d-${it * 7919 % 10007}".format(it), name = if (it % 2 == 0) "Паля $it" else null, folderId = folder, sortOrder = 1000L - it, format = if (it % 5 == 0) "BARCODE:CODE128" else "QR")) }
        EnterAfter.addAll(app, listOf(ids[0]))
        dao.insert(QrCode(content = "SECRET", name = "Таємне", folderId = folder, isPrivate = true))
        FormStore(app).save(form)
        dao.insert(QrCode(content = form.link, name = form.name, format = ScanForm.LINK_FORMAT, folderId = folder, sortOrder = 1))
        return folder
    }

    private fun read(b: Bitmap): List<String> {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        return listOf(QRCodeReader().decode(BinaryBitmap(GlobalHistogramBinarizer(RGBLuminanceSource(b.width, b.height, px))), mapOf(DecodeHintType.PURE_BARCODE to true)).text)
    }

    @Test
    fun fromPaperToAnotherPhone() = runBlocking {
        val folder = fill(60)
        val before = dao.snapshot().filter { !it.isPrivate }.sortedByDescending { it.sortOrder }.map { Triple(it.content, it.name, it.format) }
        val contents = vm.paper(Selection.InFolder(folder))
        assertEquals("Склад Львів", contents.heading)
        assertEquals(listOf(60, 1), listOf(contents.codes, contents.forms))
        for (size in listOf(LabelSize(150f, 100f), LabelSize(58f, 40f), LabelSize(210f, 297f), LabelSize.forScreen(1080, 2400))) {
            val made = paperPages(app, contents, size)!!
            println("${size.widthMm}x${size.heightMm}: QR ${made.codes}, сторінок ${made.pages.size}, стиснено ${contents.data.size}")
            val stack = PaperStack()
            var whole: ByteArray? = null
            made.pages.forEachIndexed { i, page ->
                val picture = LabelRenderer.create(app).renderBitmap(app, page)
                if (i == 0) java.io.File("build/screens").apply { mkdirs() }.resolve("paper_${size.widthMm.toInt()}x${size.heightMm.toInt()}.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
                // Кожен QR — окремо, як його й сканує людина; крупно — тестовий читач простіший за справжній.
                page.elements.filterIsInstance<com.blacklaunch.qrcodes.label.Element.Qr>().flatMap { q ->
                    val r = q.side / 2 + 1.5f
                    val k = 1000f / (2 * r)
                    val b = Bitmap.createBitmap(1000, 1000, Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(b).apply { translate(-(q.cx - r) * k, -(q.cy - r) * k) }
                    LabelRenderer.create(app).draw(canvas, k, page, com.blacklaunch.qrcodes.label.LabelPalette.Print)
                    read(b)
                }.forEach { t -> (stack.add(t) as? PaperStack.Step.Whole)?.let { whole = it.data } }
            }
            org.junit.Assert.assertArrayEquals("$size", contents.data, whole)
        }

        clean()
        val file = vm.fromPaper(contents.data)!!
        val about = vm.peek(file)!!
        assertEquals(listOf(true, 60, 1, 0), listOf(about.gift, about.codes, about.forms, about.labels))
        val added = vm.importFrom(file, "Отримане")!!
        assertEquals(listOf(60, 1), listOf(added.codes, added.forms))
        val after = dao.snapshot().sortedByDescending { it.sortOrder }
        assertEquals(before, after.map { Triple(it.content, it.name, it.format) })
        assertFalse(after.any { it.content == "SECRET" || it.isPrivate })
        assertEquals("Склад Львів", dao.foldersSnapshot().single().name)
        assertEquals(listOf(after[0].id), after.filter { EnterAfter.isOn(it.id) }.map { it.id })
        assertEquals(form.copy(lastValues = emptyList(), lastEnabled = emptyList()), FormStore(app).load().single())
        // Ще раз той самий папір — без дублікатів.
        assertEquals(0, vm.importFrom(vm.fromPaper(contents.data)!!, "Отримане")!!.total)
        assertNull(vm.fromPaper(ByteArray(40) { 7 }))
    }

    @Test
    fun passwordIsNotPrintedInPlainText() = runBlocking {
        val id = dao.insert(QrCode(content = "my-password"))
        val c = vm.paper(Selection.Codes(listOf(id)))
        val texts = paperPages(app, c, LabelSize.DEFAULT)!!.pages.single().elements.filterIsInstance<com.blacklaunch.qrcodes.label.Element.Text>().map { it.text }
        assertTrue("$texts", texts.none { "password" in it })
    }

    private fun shoot(themes: List<ThemeMode>, font: Float, prefix: String) {
        val contents = runBlocking { vm.paper(Selection.InFolder(fill(60))) }
        fun made(s: LabelSize) = s to paperPages(app, contents, s)
        val windows: List<Pair<String, @Composable () -> Unit>> = listOf(
            "zebra" to { PaperBody(made(LabelSize.DEFAULT), 2, {}, {}, {}, {}) },
            "a4" to { PaperBody(made(LabelSize(210f, 297f)), 0, {}, {}, {}, {}) },
            "narrow" to { PaperBody(made(LabelSize(100f, 50f)), 0, {}, {}, {}, {}) },
            "toomuch" to { PaperBody(LabelSize(50f, 30f) to null, 0, {}, {}, {}, {}) },
            "give" to { GiveBody(Plan(12, 1, 2, 3, listOf("Логін", "Контейнер", "Прийомка", "PALETA-001")), true, {}, GiveActions()) },
        )
        var mode by mutableStateOf(themes.first())
        var window by mutableStateOf(0)
        compose.setContent {
            AppStyle.mode = mode
            Oled.palette = Palettes.of(mode)
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, font)) {
                QrTheme { SheetTheme { Box(Modifier.fillMaxSize().pageBackground()); key(mode, window) { windows[window].second() } } }
            }
        }
        for (m in themes) for (i in windows.indices) {
            mode = m
            window = i
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1000)
            captureScreenRoboImage("build/screens/$prefix${m.name.lowercase()}_${windows[i].first}.png")
        }
    }

    @Test
    fun windows() = shoot(listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY), 1f, "paper_")

    @Test
    @Config(qualifiers = "uk-w360dp-h740dp-xhdpi")
    fun bigFont() = shoot(listOf(ThemeMode.NORTHERN), 1.5f, "paperbig_")
}
