package com.blacklaunch.qrcodes.screens

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.blacklaunch.qrcodes.QrViewModel
import com.blacklaunch.qrcodes.data.Added
import com.blacklaunch.qrcodes.data.Folder
import com.blacklaunch.qrcodes.data.FormStore
import com.blacklaunch.qrcodes.data.HIDDEN_TITLE
import com.blacklaunch.qrcodes.data.QrCode
import com.blacklaunch.qrcodes.data.QrDatabase
import com.blacklaunch.qrcodes.data.Selection
import com.blacklaunch.qrcodes.label.CollectionStore
import com.blacklaunch.qrcodes.label.Element
import com.blacklaunch.qrcodes.label.LabelDesign
import com.blacklaunch.qrcodes.label.LabelRenderer
import com.blacklaunch.qrcodes.label.LabelSize
import com.blacklaunch.qrcodes.label.TemplateStore
import com.blacklaunch.qrcodes.qr.FieldType
import com.blacklaunch.qrcodes.qr.FormField
import com.blacklaunch.qrcodes.qr.ScanForm
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream

/** Додати з байтів — як із вибраного файлу; скільки нових кодів і форм (-1 — файл не наш). */
internal suspend fun QrViewModel.take(bytes: ByteArray): Int = takeAll(bytes)?.let { it.codes + it.forms } ?: -1

internal suspend fun QrViewModel.takeAll(bytes: ByteArray): Added? = importFrom(receive(bytes.inputStream())!!, "Отримане")

/** Обмін між Glyph і «Приватний»: приватне не виходить назовні, чуже не змішується з власним і не дублюється. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExchangeTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private val dao get() = QrDatabase.get(app).codes()
    private val vm by lazy { QrViewModel(app) }

    @Before
    fun clean(): Unit = runBlocking {
        dao.snapshot().forEach { dao.delete(it.id) }
        dao.foldersSnapshot().forEach { dao.deleteFolderRow(it.id) }
        CollectionStore.refs(app).forEach { CollectionStore.delete(app, it.id) }
        FormStore(app).write(emptyList())
        TemplateStore(app).let { s -> s.load().forEach { s.remove(it.name) } }
    }

    private suspend fun gift(what: Selection): ByteArray = ByteArrayOutputStream().also { vm.pack(what, it) }.toByteArray()
    private fun text(bytes: ByteArray) = GZIPInputStream(bytes.inputStream()).reader().readText()
    private fun label(content: String, title: String = content, side: Float = 20f) = LabelDesign(LabelSize(58f, 40f), listOf(Element.Qr(1, 29f, 20f, content, title, side)))

    @Test
    fun privateNeverLeaves() = runBlocking {
        val closed = dao.insertFolder(Folder(name = "Паролі", isPrivate = true))
        val open = dao.insertFolder(Folder(name = "Склад"))
        dao.insert(QrCode(content = "SECRET-ONE", name = "Логін", isPrivate = true, folderId = open))
        // Код у приватній папці, на якому чомусь немає своєї позначки, — теж не йде.
        dao.insert(QrCode(content = "SECRET-TWO", folderId = closed))
        dao.insert(QrCode(content = "OPEN-CODE", folderId = open))
        val form = ScanForm("f1", "Вхід", listOf(FormField("Пароль", FieldType.TEXT, value = "xSECRET-ONEx")))
        FormStore(app).save(form)
        dao.insert(QrCode(content = form.link, name = form.name, format = ScanForm.LINK_FORMAT))
        CollectionStore.save(app, LabelRenderer(), label("SECRET-ONE"))
        CollectionStore.save(app, LabelRenderer(), label("OPEN-CODE"), id = 5L)

        val everything = text(gift(Selection.Everything))
        assertFalse(everything, everything.contains("SECRET"))
        assertFalse("назва приватної папки теж лишається тут", everything.contains("Паролі"))
        assertTrue(everything.contains("OPEN-CODE"))
        val plan = vm.plan(Selection.Everything)
        assertEquals(listOf(1, 0, 1, 4), listOf(plan.codes, plan.forms, plan.labels, plan.hidden))

        // Навіть якщо вибрати саме його.
        val ids = dao.snapshot().map { it.id }
        assertFalse(text(gift(Selection.Codes(ids))).contains("SECRET"))
        assertTrue(vm.plan(Selection.InFolder(closed)).isEmpty)

        // Резервна копія без приватних — теж; з приватними — лишаються приватними.
        val plain = ByteArrayOutputStream().also { vm.exportTo(it, withPrivate = false) }.toString("UTF-8")
        assertFalse(plain.contains("SECRET"))
        val full = ByteArrayOutputStream().also { vm.exportTo(it, withPrivate = true) }.toByteArray()
        clean()
        vm.take(full)
        val back = dao.snapshot().associateBy { it.content }
        assertTrue(back.getValue("SECRET-ONE").isPrivate)
        assertTrue(back.getValue("SECRET-TWO").isPrivate)
        assertFalse(back.getValue("OPEN-CODE").isPrivate)
        assertTrue(dao.foldersSnapshot().single { it.name == "Паролі" }.isPrivate)
    }

    @Test
    fun privateFolderSealsWhatComesIn() = runBlocking {
        val closed = dao.insertFolder(Folder(name = "Паролі"))
        val inside = dao.insert(QrCode(content = "A", folderId = closed))
        dao.setFolderPrivate(closed, true)
        assertTrue(dao.byId(inside)!!.isPrivate)
        val moved = dao.insert(QrCode(content = "B"))
        dao.setFolder(listOf(moved), closed)
        assertTrue("переклали — став приватним", dao.byId(moved)!!.isPrivate)
        dao.setFolder(listOf(moved), null)
        assertTrue("вийняли — лишився приватним", dao.byId(moved)!!.isPrivate)
        assertEquals("без назви зміст не видно", HIDDEN_TITLE, dao.byId(moved)!!.title)
        dao.setFolderPrivate(closed, false)
        assertFalse(dao.byId(inside)!!.isPrivate)
    }

    @Test
    fun giftGoesToItsOwnFolder() = runBlocking {
        val folder = dao.insertFolder(Folder(name = "Рампа"))
        dao.insert(QrCode(content = "R1", folderId = folder, favoriteAt = 5L))
        dao.insert(QrCode(content = "R2", folderId = folder))
        dao.insert(QrCode(content = "LOOSE"))
        CollectionStore.save(app, LabelRenderer(), label("R1"), id = 5L)
        val file = gift(Selection.Everything)

        // Інший телефон: своя «Рампа» і один такий самий код.
        clean()
        val own = dao.insertFolder(Folder(name = "Рампа"))
        dao.insert(QrCode(content = "R1", name = "Мій", folderId = own))
        CollectionStore.save(app, LabelRenderer(), label("OTHER"), id = 5L)
        val added = vm.takeAll(file)!!
        assertEquals(Added(codes = 2, forms = 0, labels = 1, already = 1), added)
        val names = dao.foldersSnapshot().associate { it.id to it.name }
        val back = dao.snapshot().associateBy { it.content }
        assertEquals("Рампа 2", names[back.getValue("R2").folderId])
        assertEquals("Отримане", names[back.getValue("LOOSE").folderId])
        assertEquals("свій код — на місці", own, back.getValue("R1").folderId)
        assertEquals("Мій", back.getValue("R1").name)
        assertNull("чуже вибране не переходить", back.getValue("R2").favoriteAt)
        assertEquals("чужа наклейка стала поруч, а не замість", 2, CollectionStore.refs(app).size)

        // Те саме вдруге — нічого нового й жодної порожньої папки.
        assertEquals(0, vm.takeAll(file)!!.total)
        assertEquals(3, dao.foldersSnapshot().size)
        assertEquals(2, CollectionStore.refs(app).size)
    }

    @Test
    fun giftFormKeepsOwnAndForgetsTyped() = runBlocking {
        val mine = ScanForm("same", "Прийомка", listOf(FormField("Поле", FieldType.TEXT, value = "1")), remember = true, lastValues = listOf("TYPED"), lastEnabled = listOf(true))
        FormStore(app).save(mine)
        dao.insert(QrCode(content = mine.link, name = mine.name, format = ScanForm.LINK_FORMAT))
        val file = gift(Selection.Everything)
        assertFalse("введене в форму не передається", text(file).contains("TYPED"))
        // В отримувача та сама форма, але вже змінена ним: стає поруч, його не чіпаємо.
        clean()
        val other = mine.copy(fields = listOf(FormField("Інше", FieldType.TEXT, value = "2")))
        FormStore(app).save(other)
        dao.insert(QrCode(content = other.link, name = other.name, format = ScanForm.LINK_FORMAT))
        assertEquals(1, vm.takeAll(file)!!.forms)
        assertEquals(listOf("Інше", "Поле"), FormStore(app).load().map { it.fields[0].label })
        val links = FormStore(app).load().map { it.link }.toSet()
        assertEquals(links, dao.snapshot().map { it.content }.toSet())
        assertEquals(0, vm.takeAll(file)!!.total)
    }

    @Test
    fun backupTakesNewerLabelAndKeepsTemplates() = runBlocking {
        CollectionStore.save(app, LabelRenderer(), label("L", side = 20f), id = 9L)
        TemplateStore(app).save("Полиця", label("X", side = 20f))
        val old = ByteArrayOutputStream().also { vm.exportTo(it, withPrivate = true) }.toByteArray()
        Thread.sleep(5)
        CollectionStore.save(app, LabelRenderer(), label("L", side = 30f), id = 9L)
        TemplateStore(app).save("Полиця", label("X", side = 30f))
        val new = ByteArrayOutputStream().also { vm.exportTo(it, withPrivate = true) }.toByteArray()

        assertEquals("стара копія новішу наклейку не псує", 0, vm.takeAll(old)!!.labels)
        assertEquals(30f, CollectionStore.refs(app).single().design()!!.elements[0].size)
        assertEquals("шаблон з тією ж назвою, але іншим макетом, — поруч", listOf("Полиця", "Полиця 2"), TemplateStore(app).load().map { it.name })
        vm.takeAll(old)
        assertEquals(2, TemplateStore(app).load().size)

        clean()
        assertEquals(1, vm.takeAll(old)!!.labels)
        assertEquals("новіша замінює", 1, vm.takeAll(new)!!.labels)
        assertEquals(30f, CollectionStore.refs(app).single().design()!!.elements[0].size)
    }

    @Test
    fun brokenFileChangesNothing() = runBlocking {
        dao.insert(QrCode(content = "A"))
        val whole = gift(Selection.Everything)
        clean()
        assertNull(vm.takeAll(whole.copyOf(whole.size / 2)))
        assertNull(vm.takeAll("просто текст".toByteArray()))
        assertNull(vm.takeAll("""{"other":1}""".toByteArray()))
        assertTrue(dao.snapshot().isEmpty())
    }

    @Test
    fun version4GetsPrivateColumns() = runBlocking {
        app.deleteDatabase("old4.db")
        app.openOrCreateDatabase("old4.db", 0, null).use { db ->
            db.execSQL("CREATE TABLE IF NOT EXISTS `codes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `content` TEXT NOT NULL, `name` TEXT, `favoriteAt` INTEGER, `createdAt` INTEGER NOT NULL, `format` TEXT NOT NULL DEFAULT 'QR', `folderId` INTEGER, `sortOrder` INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_codes_content_format` ON `codes` (`content`, `format`)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `folders` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL)")
            db.execSQL("INSERT INTO codes (id, content, createdAt, sortOrder) VALUES (7, '123', 1, 9)")
            db.version = 4
        }
        val room = androidx.room.Room.databaseBuilder(app, QrDatabase::class.java, "old4.db").addMigrations(QrDatabase.MIGRATION_4_5).build()
        assertFalse(room.codes().byId(7)!!.isPrivate)
        room.close()
    }
}
