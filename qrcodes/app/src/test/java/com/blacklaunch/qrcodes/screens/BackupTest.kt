package com.blacklaunch.qrcodes.screens

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.qr.ScanForm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Резервна копія: форма після експорту й імпорту лишається формою, порядок — як був; старі зламані записи лагодяться. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun formSurvivesImport() = runBlocking {
        val dao = QrDatabase.get(app).codes()
        val form = ScanForm(id = "fx", name = "Стрейч", fields = emptyList())
        dao.insert(QrCode(content = form.link, name = "Стрейч", format = ScanForm.LINK_FORMAT, favoriteAt = 5L, sortOrder = 42L))
        dao.insert(QrCode(content = "plain", name = "Код", sortOrder = 7L))
        val vm = QrViewModel(app)
        val out = java.io.ByteArrayOutputStream()
        vm.exportTo(out)
        // Чистий телефон: видаляємо все й імпортуємо файл.
        dao.snapshot().forEach { dao.delete(it.id) }
        vm.importFrom(java.io.ByteArrayInputStream(out.toByteArray()))
        val back = dao.snapshot().associateBy { it.content }
        assertTrue("форма лишилась формою", back.getValue(form.link).isForm)
        assertEquals(42L, back.getValue(form.link).sortOrder)
        assertEquals(5L, back.getValue(form.link).favoriteAt)
        assertEquals(false, back.getValue("plain").isForm)
    }

    @Test
    fun brokenFormIsRepairedOnStart() = runBlocking {
        val dao = QrDatabase.get(app).codes()
        val form = ScanForm(id = "fy", name = "Мікс", fields = emptyList())
        // Так зберігав старий імпорт: посилання на форму, але формат QR.
        dao.insert(QrCode(content = form.link, name = "Мікс", format = "QR"))
        QrViewModel(app)
        var fixed = false
        repeat(50) {
            if (!fixed) {
                Thread.sleep(50)
                fixed = dao.snapshot().first { it.content == form.link }.isForm
            }
        }
        assertTrue("зламаний запис знову форма", fixed)
    }
}
