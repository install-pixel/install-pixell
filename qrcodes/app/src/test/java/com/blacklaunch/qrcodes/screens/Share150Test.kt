package com.blacklaunch.qrcodes.screens

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.R
import com.blacklaunch.qrcodes.data.Contents
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.FormStore
import com.blacklaunch.qrcodes.data.Plan
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.data.Selection
import com.blacklaunch.qrcodes.label.CollectionStore
import com.blacklaunch.qrcodes.label.Element
import com.blacklaunch.qrcodes.label.LabelDesign
import com.blacklaunch.qrcodes.label.LabelRenderer
import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.label.PictureCard
import com.blacklaunch.qrcodes.qr.FieldType
import com.blacklaunch.qrcodes.qr.FormField
import com.blacklaunch.qrcodes.qr.ScanForm
import com.blacklaunch.qrcodes.share.GiveActions
import com.blacklaunch.qrcodes.share.GiveBody
import com.blacklaunch.qrcodes.share.GotDialog
import com.blacklaunch.qrcodes.share.MoveBody
import com.blacklaunch.qrcodes.ui.AppStyle
import com.blacklaunch.qrcodes.ui.ModeMenu
import com.blacklaunch.qrcodes.ui.SettingsDialog
import com.blacklaunch.qrcodes.ui.SheetTheme
import com.blacklaunch.qrcodes.ui.ThemeMode
import com.blacklaunch.qrcodes.ui.theme.Oled
import com.blacklaunch.qrcodes.ui.theme.Palettes
import com.blacklaunch.qrcodes.ui.theme.QrTheme
import com.blacklaunch.qrcodes.ui.theme.pageBackground
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/** 1.50: одне «Поділитися» — картинка й текст будь-кому, решта в інший Glyph; перенесення на новий телефон. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "uk-w411dp-h891dp-xhdpi")
class Share150Test {
    @get:Rule val compose = createComposeRule()
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val dao get() = QrDatabase.get(app).codes()
    private val vm by lazy { QrViewModel(app) }

    @Before
    fun clean(): Unit = runBlocking {
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.foldersSnapshot().forEach { dao.deleteFolderRow(it.id) }
        FormStore(app).write(emptyList())
        CollectionStore.refs(app).forEach { CollectionStore.delete(app, it.id) }
    }

    private fun picture(d: LabelDesign): Bitmap = LabelRenderer.create(app).renderBitmap(app, d)

    /** Звичайний читач, не «наш»: картинку відкриє людина без Glyph. */
    private fun read(b: Bitmap): String {
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val source = RGBLuminanceSource(b.width, b.height, px)
        val hard = mapOf(DecodeHintType.TRY_HARDER to true)
        return runCatching { MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source)), hard).text }
            .getOrElse { MultiFormatReader().decode(BinaryBitmap(GlobalHistogramBinarizer(source)), hard).text }
    }

    private suspend fun folder(): Long {
        val id = dao.insertFolder(Folder(name = "Склад Львів"))
        dao.insert(QrCode(content = "PALETA-001", name = "Паля", folderId = id, sortOrder = 3, favoriteAt = 5))
        dao.insert(QrCode(content = "PALETA-002", folderId = id, sortOrder = 2, format = "BARCODE:CODE128"))
        dao.insert(QrCode(content = "SECRET", name = "Таємне", folderId = id, sortOrder = 1, isPrivate = true))
        return id
    }

    @Test
    fun folderGoesAsReadablePicturesWithoutPrivate() = runBlocking {
        val what = Selection.InFolder(folder())
        val plan = vm.plan(what)
        assertEquals(listOf(2, 1), listOf(plan.pictures, plan.hidden))
        assertEquals("Склад Львів", plan.heading)
        assertEquals(listOf("PALETA-001", "PALETA-002"), vm.pictures(what).map { read(picture(it)) })
        assertEquals("Паля: PALETA-001\nPALETA-002", vm.text(what))
    }

    @Test
    fun denseAndEveryKindOfCodeStaysReadable() {
        val long = "https://example.com/" + "aB3-".repeat(300)
        for ((text, kind) in listOf(long to "QR", "Привіт, складе" to "QR", "5901234123457" to "BARCODE:EAN13", "ABC-1" to "BARCODE:CODE39", "DM-77" to "QR:DATA_MATRIX", "AZ-77" to "QR:AZTEC"))
            assertEquals(kind, text, read(picture(PictureCard.of(text, "Назва", kind)!!)))
    }

    @Test
    fun oneCodeIsPlainText() = runBlocking {
        val id = dao.insert(QrCode(content = "https://example.com", name = "Сайт"))
        val what = Selection.Codes(listOf(id))
        assertEquals("https://example.com", vm.text(what))
        assertEquals("Сайт", vm.plan(what).heading)
    }

    /** Форму відкрили й заповнили — картинка саме з цим, а не порожня. */
    @Test
    fun filledFormGoesAsItIsOnTheScreen() = runBlocking {
        val form = ScanForm("f-1", "Прийомка", listOf(FormField("Логін", FieldType.TEXT, value = "user")), separator = 1, endEnter = false)
        FormStore(app).save(form)
        val id = dao.insert(QrCode(content = form.link, name = form.name, format = ScanForm.LINK_FORMAT))
        assertEquals("user", read(picture(vm.pictures(Selection.Codes(listOf(id))).single())))
        val filled = Selection.Codes(listOf(id), filled = "user2\tA7")
        assertEquals("user2\tA7", read(picture(vm.pictures(filled).single())))
        val plan = vm.plan(filled)
        assertTrue(plan.filled)
        assertFalse(plan.hasText)
    }

    private suspend fun packed(what: Selection) = vm.receive(ByteArrayOutputStream().also { vm.pack(what, it) }.toByteArray().inputStream())!!

    @Test
    fun newPhoneGetsEverythingIncludingPrivate() = runBlocking {
        folder()
        // Прийнятий файл завжди той самий тимчасовий — тож по черзі.
        val open = packed(Selection.Move(false))
        assertEquals(2, vm.peek(open)!!.codes)
        assertFalse(java.util.zip.GZIPInputStream(open.inputStream()).reader().readText().contains("SECRET"))
        val full = packed(Selection.Move(true))
        assertEquals(3, vm.peek(full)!!.codes)
        assertFalse(vm.peek(full)!!.gift)
        clean()
        assertEquals(3, vm.importFrom(full, "Отримане")!!.codes)
        val after = dao.snapshot().associateBy { it.content }
        assertTrue(after.getValue("SECRET").isPrivate)
        assertTrue(after.getValue("PALETA-001").isFavorite)
        assertEquals("Склад Львів", dao.foldersSnapshot().single().name)
    }

    /** Іншій людині приватне й вибране не йде, хоч би що вибрали. */
    @Test
    fun anotherPersonNeverGetsPrivate() = runBlocking {
        folder()
        val text = java.util.zip.GZIPInputStream(packed(Selection.Everything).inputStream()).reader().readText()
        assertFalse(text.contains("SECRET") || text.contains("favoriteAt"))
    }

    /** Наклейку можна передати просто з екрана редагування: у «Мої наклейки» тут вона сама не лягає. */
    @Test
    fun unsavedLabelGoesToAnotherGlyph() = runBlocking {
        val size = LabelSize(100f, 50f)
        val design = LabelDesign(size, listOf(Element.Qr(1, 50f, 25f, "RAMPA-4", "Рампа 4", 30f)))
        val what = Selection.Design(design, listOf(design, design))
        val plan = vm.plan(what)
        assertEquals(listOf(1, 1, 2), listOf(plan.labels, plan.pictures, plan.each))
        assertEquals("RAMPA-4", vm.text(what))
        val file = packed(what)
        assertEquals(0, CollectionStore.refs(app).size)
        assertEquals(1, vm.importFrom(file, "Отримане")!!.labels)
        assertEquals(design, CollectionStore.load(app).single().design)
        // Приватне на наклейці — не йде.
        dao.insert(QrCode(content = "RAMPA-4", isPrivate = true))
        assertTrue(vm.plan(what).isEmpty)
        assertEquals(0, vm.pictures(what, each = true).size)
    }

    @Test
    fun picturesAndOldCopiesOpenInGlyph() {
        fun ours(i: Intent) = app.packageManager.queryIntentActivities(i, 0).any { it.activityInfo.packageName == app.packageName }
        val uri = Uri.parse("content://some.messenger/item/17")
        assertTrue(ours(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/json")))
        assertTrue(ours(Intent(Intent.ACTION_SEND).setType("image/jpeg")))
        assertTrue(ours(Intent(Intent.ACTION_SEND_MULTIPLE).setType("image/*")))
        assertFalse(ours(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/png")))
    }

    private val names = listOf("Паля 1", "Паля 2", "Контейнер", "PALETA-001")

    private fun shoot(themes: List<ThemeMode>, font: Float, prefix: String) {
        val card = PictureCard.of("PALETA-001", "Пароль складу", "QR")!!
        val label = LabelDesign(LabelSize(100f, 50f), listOf(Element.Qr(1, 50f, 25f, "RAMPA-4", "Рампа 4", 30f)))
        java.io.File("build/screens").apply { mkdirs() }
        for ((n, d) in listOf("qr" to card, "bars" to PictureCard.of("5901234123457", "Молоко", "BARCODE:EAN13")!!))
            java.io.File("build/screens/card_$n.png").outputStream().use { picture(d).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val cardLook = picture(card).asImageBitmap()
        val labelLook = picture(label).asImageBitmap()
        val windows: List<Pair<String, @Composable () -> Unit>> = listOf(
            "one" to { GiveBody(Plan(1, 0, 0, 0, listOf("Пароль складу"), "Пароль складу", 1, 0, true), true, {}, GiveActions(), look = cardLook) },
            "form" to { GiveBody(Plan(0, 1, 0, 0, listOf("Прийомка"), "Прийомка", 1, 0, false, filled = true), true, {}, GiveActions(), look = cardLook) },
            "folder" to { GiveBody(Plan(12, 1, 0, 3, names, "Склад Львів", 13, 0, true), true, {}, GiveActions()) },
            "label" to { GiveBody(Plan(0, 0, 1, 0, listOf("Рампа 4"), "Рампа 4", 1, 12, true), true, {}, GiveActions(gallery = {}), look = labelLook) },
            "all" to { GiveBody(Plan(120, 3, 8, 3, names), true, {}, GiveActions(), all = true) },
            "old" to { GiveBody(Plan(12, 0, 0, 0, names, "Склад Львів", 12, 0, true), false, {}, GiveActions()) },
            "move" to { MoveBody(Plan(120, 3, 8, 3, names) to Plan(123, 3, 8, 0, names), true, {}, {}, {}) },
            "receive" to { ModeMenu({}, {}, {}) },
            "settings" to { SettingsDialog({}, {}, {}, {}, {}) },
            "copy" to { GotDialog(Contents(false, 123, 3, 8, names), {}, {}) },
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
            if (windows[i].first == "receive") {
                compose.onAllNodesWithText(app.getString(R.string.receive_title), useUnmergedTree = true).onLast().performClick()
                compose.mainClock.advanceTimeBy(1000)
            }
            if (windows[i].first == "settings") {
                compose.onAllNodesWithText(app.getString(R.string.move_hint), useUnmergedTree = true).onLast().performScrollTo()
                compose.mainClock.advanceTimeBy(1000)
            }
            captureScreenRoboImage("build/screens/$prefix${m.name.lowercase()}_${windows[i].first}.png")
        }
    }

    @Test
    fun windows() = shoot(listOf(ThemeMode.MIDNIGHT, ThemeMode.NORTHERN, ThemeMode.NOIR, ThemeMode.IVORY), 1f, "w150_")

    @Test
    @Config(qualifiers = "uk-w360dp-h740dp-xhdpi")
    fun bigFont() = shoot(listOf(ThemeMode.NORTHERN), 1.15f, "w150big_")

    @Test
    @Config(qualifiers = "pl-w360dp-h740dp-xhdpi")
    fun polish() = shoot(listOf(ThemeMode.IVORY), 1f, "w150pl_")
}
