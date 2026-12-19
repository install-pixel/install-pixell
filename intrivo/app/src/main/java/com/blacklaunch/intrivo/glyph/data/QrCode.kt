package com.blacklaunch.intrivo.glyph.data

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Збережений код (QR або штрихкод). [name] — своя назва (наприклад «Пароль Wi‑Fi»): якщо вона є, зміст коду ніде не підписується —
 * лише назва. Немає — підписом слугує сам зміст.
 */
@Entity(tableName = "codes", indices = [Index(value = ["content"], unique = true)])
data class QrCode(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val content: String,
    val name: String? = null,
    /** Коли додано у «Вибране» (порядок на головному екрані); null — не у вибраному. */
    val favoriteAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    /** «QR» або «BARCODE» (див. CodeFormat). Старі записи — QR. */
    @ColumnInfo(defaultValue = "QR") val format: String = "QR",
    /** Папка (id з таблиці folders); null — у загальному списку. */
    val folderId: Long? = null,
    /** Місце в списку: більше — вище (нові — нагорі). Змінюється, коли перетягують. */
    @ColumnInfo(defaultValue = "0") val sortOrder: Long = System.currentTimeMillis(),
) {
    val isFavorite: Boolean get() = favoriteAt != null

    /** Рядок-посилання на форму для сканера (не код). */
    val isForm: Boolean get() = format == com.blacklaunch.intrivo.glyph.qr.ScanForm.LINK_FORMAT

    /** Що показувати й друкувати під кодом. */
    val title: String get() = displayTitle(name, content)
}

/** Своя назва, а якщо її немає — зміст (у один рядок). */
fun displayTitle(name: String?, content: String): String =
    name?.trim()?.takeIf { it.isNotEmpty() } ?: content.trim().replace(Regex("\\s+"), " ")


/** Папка в списку збережених (наприклад «Робота», «Склад»). */
@Entity(tableName = "folders")
data class Folder(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Місце серед кодів і папок верхнього рівня: більше — вище. */
    val sortOrder: Long = System.currentTimeMillis(),
)
