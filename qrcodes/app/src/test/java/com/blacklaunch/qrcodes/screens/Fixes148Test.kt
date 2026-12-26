package com.blacklaunch.qrcodes.screens

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.label.TemplateStore
import com.blacklaunch.qrcodes.share.ShareFiles
import com.blacklaunch.qrcodes.ui.Limits
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** Вади, знайдені 26.12.2026 перед фінальною версією: по тесту на кожну. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Fixes148Test {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val dao get() = QrDatabase.get(app).codes()

    @Before
    fun clean(): Unit = runBlocking {
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.foldersSnapshot().forEach { dao.deleteFolderRow(it.id) }
    }

    /** Зіпсований файл із кодом на мільйони знаків підвішував програму («не відповідає»). */
    @Test
    fun monstrousCodeIsSkipped() = runBlocking {
        val file = """{"kind":"gift","codes":[{"content":"${"B".repeat(Limits.CONTENT + 1)}","format":"QR"},{"content":"OK-1","format":"QR"}]}""".toByteArray()
        val vm = QrViewModel(app)
        assertEquals(1, vm.peek(vm.receive(file.inputStream())!!)!!.codes)
        assertEquals(1, vm.take(file))
        assertEquals(listOf("OK-1"), dao.snapshot().map { it.content })
    }

    /** «Повернути» папку двічі поспіль закривало програму. */
    @Test
    fun folderComesBackOnlyOnce() = runBlocking {
        val folder = Folder(id = 7, name = "Склад")
        val code = QrCode(id = 9, content = "A", folderId = 7)
        repeat(2) { dao.restoreFolder(folder, listOf(code)) }
        assertEquals(1, dao.foldersSnapshot().size)
        assertEquals(1, dao.snapshot().size)
    }

    /** Зміна, після якої два рядки стали б однаковими, закривала програму. */
    @Test
    fun clashingUpdateIsIgnored() = runBlocking {
        dao.insert(QrCode(content = "A"))
        val id = dao.insert(QrCode(content = "B"))
        dao.update(dao.byId(id)!!.copy(content = "A"))
        assertEquals("B", dao.byId(id)!!.content)
    }

    /** Поки месенджер читає попередній файл, нове «Поділитися» його не чіпає; старше за годину — прибирається. */
    @Test
    fun sharedFileOutlivesTheNextShare() {
        val now = System.currentTimeMillis()
        val first = File(ShareFiles.newDir(app, now), "Glyph.glyph").apply { writeText("1") }
        val second = ShareFiles.newDir(app, now)
        assertTrue(first.exists())
        assertFalse(second == first.parentFile)
        ShareFiles.newDir(app, now + 2 * 60 * 60 * 1000L)
        assertFalse(first.exists())
    }

    /** Наклейка в кілометр із чужого файлу лишається в межах, які телефон намалює. */
    @Test
    fun labelSizeFromFileIsKeptSane() {
        val d = TemplateStore.designFrom(JSONObject("""{"w":1000000,"h":0,"elements":[]}"""))!!
        assertEquals(LabelSize.MAX_MM, d.size.widthMm)
        assertTrue(d.size.heightMm >= 1f)
    }

    /** Файл .glyph відкривається, хоч би яким типом його назвав месенджер; решта gzip — не наша. */
    @Test
    fun glyphFileOpensUnderAnyType() {
        fun opens(name: String, type: String) = app.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://some.messenger/media/v1.2/$name"), type), 0)
            .any { it.activityInfo.packageName == app.packageName }
        assertTrue(opens("Glyph-2026-12-26.glyph", "application/octet-stream"))
        assertTrue(opens("Glyph-2026-12-26.glyph", "application/gzip"))
        assertFalse(opens("archive.gz", "application/gzip"))
    }
}
