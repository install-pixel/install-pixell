package com.blacklaunch.tally.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Читає фото преадвайсу: ML Kit (вбудована модель, без мережі) розпізнає текст і штрихкоди, [AdviceParser] складає
 * з них таблицю. Аркуш часто сфотографований боком — пробуємо всі чотири повороти й беремо той, де видно таблицю.
 */
object AdviceReader {
    /** Найбільший бік фото для розпізнавання: досить для дрібного шрифту таблиці й не з'їдає пам'ять. */
    private const val MAX_SIDE = 3000

    suspend fun read(file: File): AdviceScan? = withContext(Dispatchers.Default) {
        val bitmap = load(file) ?: return@withContext null
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val barcodes = BarcodeScanning.getClient()
        try {
            var best: Pair<Int, AdviceScan>? = null
            for (rotation in intArrayOf(0, 90, 270, 180)) {
                val text = recognizer.process(InputImage.fromBitmap(bitmap, rotation)).await()
                val scan = AdviceParser.parse(words(text), angle = angle(text))
                if (best == null || scan.score > best.second.score) best = rotation to scan
                // Таблицю й номер знайшли — інші повороти не потрібні.
                if (scan.lines.isNotEmpty() && scan.number != null) break
            }
            val (rotation, scan) = best ?: return@withContext null
            if (scan.lines.isEmpty() && scan.number == null) return@withContext null
            // Штрихкоди — з того самого повороту: номер PA (найвищий) і SKU, щоб виправити помилки тексту.
            val image = InputImage.fromBitmap(bitmap, rotation)
            val codes = runCatching { barcodes.process(image).await() }.getOrNull().orEmpty().mapNotNull { b ->
                val v = b.rawValue?.trim() ?: return@mapNotNull null
                OcrCode(v, b.boundingBox?.exactCenterY() ?: 0f)
            }
            if (codes.isEmpty()) scan else {
                val text = recognizer.process(image).await()
                AdviceParser.parse(words(text), codes, angle(text))
            }
        } finally {
            recognizer.close()
            barcodes.close()
            bitmap.recycle()
        }
    }

    private fun words(text: Text): List<OcrWord> = text.textBlocks.flatMap { b ->
        b.lines.flatMap { l ->
            l.elements.mapNotNull { e ->
                val r = e.boundingBox ?: return@mapNotNull null
                OcrWord(e.text, r.exactCenterX(), r.exactCenterY(), r.width().toFloat(), r.height().toFloat())
            }
        }
    }

    /** Нахил тексту — середній (медіана) по довгих рядках. */
    private fun angle(text: Text): Float {
        val a = text.textBlocks.flatMap { it.lines }.filter { it.text.length >= 4 }.map { it.angle }.sorted()
        return if (a.isEmpty()) 0f else a[a.size / 2]
    }

    /** Фото — у пам'ять, зменшене й повернуте так, як його знімали (EXIF). */
    private fun load(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val degrees = when (runCatching { ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scale = (MAX_SIDE.toFloat() / maxOf(raw.width, raw.height)).coerceAtMost(1f)
        if (degrees == 0f && scale == 1f) return raw
        val m = Matrix().apply { postRotate(degrees); postScale(scale, scale) }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
}
