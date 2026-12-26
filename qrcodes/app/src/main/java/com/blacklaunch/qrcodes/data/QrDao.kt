package com.blacklaunch.qrcodes.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface QrDao {
    /** Усі збережені — у своєму порядку (нові й підняті — зверху). */
    @Query("SELECT * FROM codes ORDER BY sortOrder DESC")
    fun all(): Flow<List<QrCode>>

    @Query("SELECT * FROM folders ORDER BY sortOrder DESC")
    fun folders(): Flow<List<Folder>>

    @Query("SELECT * FROM folders")
    suspend fun foldersSnapshot(): List<Folder>

    /** Папка з цим номером уже є («Повернути» двічі) — лишається наявна. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(folder: Folder): Long

    @Query("UPDATE folders SET name = :name WHERE id = :id")
    suspend fun renameFolder(id: Long, name: String)

    @Query("UPDATE folders SET sortOrder = :order WHERE id = :id")
    suspend fun setFolderOrder(id: Long, order: Long)

    @Query("UPDATE codes SET sortOrder = :order WHERE id = :id")
    suspend fun setCodeOrder(id: Long, order: Long)

    @Query("UPDATE codes SET folderId = :folderId WHERE id IN (:ids)")
    suspend fun setFolderPart(ids: List<Long>, folderId: Long?)

    /** Частинами: на Android 8–11 база приймає не більше 999 значень за раз, а серія буває з 1000. */
    @androidx.room.Transaction
    suspend fun setFolder(ids: List<Long>, folderId: Long?) {
        ids.chunked(500).forEach { setFolderPart(it, folderId) }
        seal()
    }

    /**
     * Усе в приватній папці — приватне. Викликається після кожного запису, що міг покласти код у папку. Вийняв код з
     * приватної папки — він лишається приватним, доки позначку не знімуть з нього самого.
     */
    @Query("UPDATE codes SET isPrivate = 1 WHERE isPrivate = 0 AND folderId IN (SELECT id FROM folders WHERE isPrivate = 1)")
    suspend fun seal()

    @Query("UPDATE codes SET isPrivate = :on WHERE id IN (:ids)")
    suspend fun setPrivatePart(ids: List<Long>, on: Boolean)

    @androidx.room.Transaction
    suspend fun setPrivate(ids: List<Long>, on: Boolean) {
        ids.chunked(500).forEach { setPrivatePart(it, on) }
        seal()
    }

    @Query("UPDATE folders SET isPrivate = :on WHERE id = :id")
    suspend fun setFolderFlag(id: Long, on: Boolean)

    @Query("UPDATE codes SET isPrivate = :on WHERE folderId = :id")
    suspend fun setPrivateIn(id: Long, on: Boolean)

    /** Позначка на папку — разом з усім, що в ній. */
    @androidx.room.Transaction
    suspend fun setFolderPrivate(id: Long, on: Boolean) {
        setFolderFlag(id, on)
        setPrivateIn(id, on)
    }

    /** Записати новий код / зміну так, щоб приватна папка одразу зробила його приватним. */
    @androidx.room.Transaction
    suspend fun insertSealed(code: QrCode): Long = insert(code).also { seal() }

    @androidx.room.Transaction
    suspend fun updateSealed(code: QrCode) {
        update(code)
        seal()
    }

    /** «Повернути» папку — ту саму (id, назва, місце) з її кодами; видалені разом із нею теж повертаються. */
    @androidx.room.Transaction
    suspend fun restoreFolder(folder: Folder, codes: List<QrCode>) {
        insertFolder(folder)
        codes.forEach { insert(it) }
        setFolder(codes.map { it.id }, folder.id)
    }

    /** Розпустити папку: коди лишаються, переходять у загальний список. */
    @androidx.room.Transaction
    suspend fun ungroup(folderId: Long) {
        releaseFolder(folderId)
        deleteFolderRow(folderId)
    }

    /** Видалити папку разом з усіма кодами в ній. */
    @androidx.room.Transaction
    suspend fun deleteFolderWithCodes(folderId: Long) {
        deleteCodesIn(folderId)
        deleteFolderRow(folderId)
    }

    @Query("DELETE FROM codes WHERE folderId = :folderId")
    suspend fun deleteCodesIn(folderId: Long)

    @Query("UPDATE codes SET folderId = NULL WHERE folderId = :folderId")
    suspend fun releaseFolder(folderId: Long)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteFolderRow(id: Long)

    /** Нова папка з кодами [ids] на місці [order]. */
    @androidx.room.Transaction
    suspend fun createFolder(name: String, ids: List<Long>, order: Long): Long {
        val id = insertFolder(Folder(name = name, sortOrder = order))
        setFolder(ids, id)
        return id
    }

    /**
     * Новий порядок: [keys] — «f<id>» (папка) чи «c<id>» (код) зверху вниз. Більший sortOrder — вище; верхній
     * отримує «зараз», тож нові коди й далі з'являтимуться над ними.
     */
    @androidx.room.Transaction
    suspend fun reorder(keys: List<String>) {
        val base = System.currentTimeMillis()
        keys.forEachIndexed { i, key ->
            val id = key.drop(1).toLongOrNull() ?: return@forEachIndexed
            if (key.startsWith("f")) setFolderOrder(id, base - i) else setCodeOrder(id, base - i)
        }
    }

    /** Вибрані — у тому порядку, в якому їх додавали. */
    @Query("SELECT * FROM codes WHERE favoriteAt IS NOT NULL ORDER BY favoriteAt ASC")
    fun favorites(): Flow<List<QrCode>>

    @Query("SELECT * FROM codes ORDER BY createdAt ASC")
    suspend fun snapshot(): List<QrCode>

    /** Усі з цим змістом: QR і штрихкод одного номера — різні коди. */
    @Query("SELECT * FROM codes WHERE content = :content")
    suspend fun allByContent(content: String): List<QrCode>

    /** Такий самий код: той самий зміст і той самий вид (авто-штрихкод дорівнює виду, який він вибрав сам). */
    suspend fun same(content: String, kind: com.blacklaunch.qrcodes.qr.CodeKind): QrCode? =
        allByContent(content).firstOrNull { !it.isForm && com.blacklaunch.qrcodes.qr.CodeKind.of(it.format).resolved(content) == kind.resolved(content) }

    /** Рядок-посилання на форму. */
    suspend fun formEntry(link: String): QrCode? = allByContent(link).firstOrNull()

    @Query("SELECT * FROM codes WHERE id = :id")
    suspend fun byId(id: Long): QrCode?

    /** Найнижче місце в папці (щоб новий код став у її кінець). */
    @Query("SELECT MIN(sortOrder) FROM codes WHERE folderId = :folderId")
    suspend fun minOrderIn(folderId: Long): Long?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(code: QrCode): Long

    /** Такий самий код (зміст і вид) уже є окремим рядком — зміна пропускається, а не закриває програму. */
    @Update(onConflict = OnConflictStrategy.IGNORE)
    suspend fun update(code: QrCode)

    @Query("UPDATE codes SET favoriteAt = :at WHERE id = :id")
    suspend fun setFavoriteAt(id: Long, at: Long?)

    /** Новий порядок вибраних: перший у списку — перший на головному. */
    @androidx.room.Transaction
    suspend fun reorderFavorites(ids: List<Long>) {
        val base = System.currentTimeMillis()
        ids.forEachIndexed { i, id -> setFavoriteAt(id, base + i) }
    }

    @Query("DELETE FROM codes WHERE id = :id")
    suspend fun delete(id: Long)
}
