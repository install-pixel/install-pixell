package com.blacklaunch.qrcodes.screens

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.label.CollectionStore
import com.blacklaunch.qrcodes.label.Element
import com.blacklaunch.qrcodes.label.LabelDesign
import com.blacklaunch.qrcodes.label.LabelRenderer
import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.qr.CodeKind
import com.blacklaunch.qrcodes.qr.ContentAction
import com.blacklaunch.qrcodes.qr.EnterKey
import com.blacklaunch.qrcodes.ui.EnterAfter
import com.blacklaunch.qrcodes.ui.EnterWay
import com.blacklaunch.qrcodes.ui.SymbolCache
import com.blacklaunch.qrcodes.ui.launch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** Дані: копія нічого не губить, QR і штрихкод одного номера живуть поруч, «Повернути» повертає все. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataFixesTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val dao get() = QrDatabase.get(app).codes()

    @Before
    fun clean() = runBlocking {
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.foldersSnapshot().forEach { dao.deleteFolderRow(it.id) }
        CollectionStore.load(app).forEach { CollectionStore.delete(app, it.id) }
    }

    private fun wipePrefs() {
        listOf("enter_after", "settings").forEach { app.getSharedPreferences(it, 0).edit().clear().commit() }
        EnterAfter.load(app)
        EnterWay.load(app)
    }

    private fun <T> waitFor(block: (CompletableDeferred<T>) -> Unit): T {
        val d = CompletableDeferred<T>()
        block(d)
        repeat(200) {
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            if (d.isCompleted) return runBlocking { d.await() }
            Thread.sleep(20)
        }
        error("не дочекались")
    }

    @Test
    fun backupKeepsEverything() = runBlocking {
        wipePrefs()
        val folder = dao.insertFolder(Folder(name = "Склад", sortOrder = 77L))
        dao.insertFolder(Folder(name = "Порожня", sortOrder = 5L))
        val login = dao.insert(QrCode(content = "LOGIN", folderId = folder))
        dao.insert(QrCode(content = "PLAIN"))
        EnterAfter.toggle(app, login)
        EnterWay.choose(app, EnterKey.CRLF)
        val label = CollectionStore.save(app, LabelRenderer(), LabelDesign(LabelSize(58f, 40f), listOf(Element.Qr(1, 29f, 20f, "LOGIN", "LOGIN", 20f))))
        val vm = QrViewModel(app)
        val out = java.io.ByteArrayOutputStream()
        vm.exportTo(out)
        clean()
        wipePrefs()

        assertEquals(2, vm.importFrom(java.io.ByteArrayInputStream(out.toByteArray())))
        val back = dao.snapshot().associateBy { it.content }
        assertTrue("Enter повернувся", EnterAfter.isOn(back.getValue("LOGIN").id))
        assertFalse(EnterAfter.isOn(back.getValue("PLAIN").id))
        assertEquals(EnterKey.CRLF, EnterWay.mode)
        assertEquals(mapOf("Склад" to 77L, "Порожня" to 5L), dao.foldersSnapshot().associate { it.name to it.sortOrder })
        val labels = CollectionStore.load(app)
        assertEquals(listOf(label), labels.map { it.id })
        assertTrue("мініатюра теж", labels[0].thumb.exists())
        // Удруге той самий файл нічого не додає.
        assertEquals(0, vm.importFrom(java.io.ByteArrayInputStream(out.toByteArray())))
        assertEquals(1, CollectionStore.load(app).size)
    }

    @Test
    fun importKeepsOwnEnterChoice() = runBlocking {
        wipePrefs()
        EnterWay.choose(app, EnterKey.LF)
        val file = """{"codes":[],"enterMode":1}"""
        QrViewModel(app).importFrom(java.io.ByteArrayInputStream(file.toByteArray()))
        assertEquals(EnterKey.LF, EnterWay.mode)
    }

    @Test
    fun qrAndBarcodeOfOneNumberLiveTogether() {
        val vm = QrViewModel(app)
        val n = "5901234123457"
        waitFor<Any> { d -> vm.save(n, CodeKind.QR, null) { d.complete(it) } }
        waitFor<Any> { d -> vm.save(n, CodeKind.AUTO, null) { d.complete(it) } }
        // EAN-13 — той самий код, що й «авто» для цього номера: не дубль.
        val third = waitFor<SaveResultBox> { d -> vm.save(n, CodeKind.EAN13, null) { d.complete(SaveResultBox(it.name)) } }
        assertEquals("AlreadySaved", third.name)
        assertEquals(setOf("QR", CodeKind.EAN13.storage), runBlocking { dao.snapshot() }.map { it.format }.toSet())
    }

    private class SaveResultBox(val name: String)

    @Test
    fun batchTellsHowManyAreNew() {
        runBlocking { dao.insert(QrCode(content = "A1", format = CodeKind.QR.storage)) }
        val vm = QrViewModel(app)
        val (codes, created) = waitFor<Pair<List<QrCode>, Int>> { d -> vm.createBatch(listOf("A1", "A2", "A3"), CodeKind.QR, "Серія") { c, n -> d.complete(c to n) } }
        assertEquals(listOf("A1", "A2", "A3"), codes.map { it.content })
        assertEquals(2, created)
    }

    @Test
    fun folderComesBackWithCodes() = runBlocking {
        val id = dao.insertFolder(Folder(name = "Рампа", sortOrder = 3L))
        val codes = (1..1200).map { QrCode(content = "R$it", folderId = id) }.map { it.copy(id = dao.insert(it)) }
        val folder = dao.foldersSnapshot().first { it.id == id }
        dao.deleteFolderWithCodes(id)
        dao.restoreFolder(folder, codes)
        assertEquals(1200, dao.snapshot().count { it.folderId == id })
        dao.ungroup(id)
        dao.restoreFolder(folder, codes)
        assertEquals(1200, dao.snapshot().count { it.folderId == id })
        assertEquals("Рампа", dao.foldersSnapshot().single { it.id == id }.name)
    }

    @Test
    fun oldDatabaseKeepsCodes() = runBlocking {
        app.deleteDatabase("old3.db")
        app.openOrCreateDatabase("old3.db", 0, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `codes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `content` TEXT NOT NULL, `name` TEXT, `favoriteAt` INTEGER, `createdAt` INTEGER NOT NULL, `format` TEXT NOT NULL DEFAULT 'QR', `folderId` INTEGER, `sortOrder` INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_codes_content` ON `codes` (`content`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `folders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL)")
            db.execSQL("INSERT INTO codes (id, content, name, createdAt, format, sortOrder) VALUES (7, '123', 'Мій', 1, 'QR', 9)")
            db.version = 3
        }
        val room = Room.databaseBuilder(app, QrDatabase::class.java, "old3.db").addMigrations(QrDatabase.MIGRATION_3_4).build()
        val d = room.codes()
        assertEquals("Мій", d.byId(7)?.name)
        assertTrue(d.insert(QrCode(content = "123", format = "BARCODE")) > 0)
        assertEquals(-1L, d.insert(QrCode(content = "123", format = "QR")))
        room.close()
    }

    @Test
    fun badWifiDoesNotCrash() {
        launch(app, ContentAction.Wifi("Склад", "пароль123", "WPA", false))
        assertEquals(android.provider.Settings.ACTION_WIFI_SETTINGS, Shadows.shadowOf(app).nextStartedActivity.action)
    }

    @Test
    fun badgeOnlyWhenEnterIsReallyThere() {
        wipePrefs()
        val code = QrCode(id = 900, content = "LOGIN")
        EnterAfter.toggle(app, 900)
        assertTrue(SymbolCache.hasEnter(code))
        EnterWay.choose(app, EnterKey.NONE)
        assertFalse(SymbolCache.hasEnter(code))
        wipePrefs()
    }
}
