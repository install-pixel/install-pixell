package com.blacklaunch.intrivo.scan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
import kotlin.math.abs
import kotlin.coroutines.resumeWithException

/**
 * Читає фото преадвайсу: ML Kit (вбудована модель, без мережі) розпізнає текст і штрихкоди, [AdviceParser] складає
 * з них таблицю. Аркуш часто сфотографований боком — повертаємо фото на всі чотири боки й беремо той, де таблицю
 * видно рівно. Фото зберігається вже рівним і стиснутим (сторінку видно, а пам'ять не росте), а рядки — з місцем на
 * ньому (частки 0..1), щоб підсвітити.
 */
object AdviceReader {
    /** Найбільший бік фото для розпізнавання: досить для дрібного шрифту таблиці й не з'їдає пам'ять. */
    private const val MAX_SIDE = 3000

    /** Збережене фото: найбільший бік і якість JPEG (таблицю добре видно, ≈ 300–600 КБ). */
    private const val KEEP_SIDE = 2200
    private const val KEEP_QUALITY = 80

    /**
     * Прочитати фото: преадвайс, а якщо таблиці преадвайсу нема — наклейку палети, деліверку чи TAG ([DocParser]).
     * Фото однаково збережене рівним.
     */
    suspend fun readAny(file: File): Reading = withContext(Dispatchers.Default) {
        val advice = read(file, docs = true)
        Reading(advice.first, advice.second)
    }

    /** Результат: преадвайс (null — не він) і інші документи на фото. */
    data class Reading(val advice: AdviceScan?, val docs: List<DocScan>)

    /** Прочитати й переписати [file] рівним стиснутим фото. null — таблиці не знайшли (фото однаково збережене). */
    suspend fun read(file: File): AdviceScan? = read(file, docs = false).first

    private suspend fun read(file: File, docs: Boolean): Pair<AdviceScan?, List<DocScan>> = withContext(Dispatchers.Default) {
        val bitmap = load(file) ?: return@withContext null to emptyList()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val barcodes = BarcodeScanning.getClient()
        val kept = mutableListOf<Bitmap>()
        try {
            // Пробуємо 4 повороти. Цифри беремо з найкращого прочитання (ML Kit читає й текст боком, іноді навіть
            // краще), а фото зберігаємо рівним (текст не боком) і рамки рядків для підсвітки беремо з рівного.
            var best: Pair<Bitmap, AdviceScan>? = null
            var bestLevel: Pair<Bitmap, AdviceScan>? = null
            val angles = HashMap<Bitmap, Float>()
            // Інші документи: поворот, де прочитано найбільше рядків (на рівному фото — краще).
            var bestDoc: Triple<Bitmap, Text, Int>? = null
            for (degrees in intArrayOf(0, 90, 270, 180)) {
                val turned = if (degrees == 0) bitmap else rotate(bitmap, degrees.toFloat())
                val text = recognizer.process(InputImage.fromBitmap(turned, 0)).await()
                val angle = angle(text)
                val scan = AdviceParser.parse(words(text), angle = angle)
                val level = abs(angle) < LEVEL_ANGLE
                angles[turned] = angle
                if (best == null || scan.score > best.second.score) best = turned to scan
                if (level && (bestLevel == null || scan.score > bestLevel.second.score)) bestLevel = turned to scan
                if (docs && scan.lines.isEmpty()) {
                    val ws = words(text)
                    val score = (if (DocParser.kind(ws) != null) 1000 else 0) + (if (level) 500 else 0) + text.text.length / 10
                    if (bestDoc == null || score > bestDoc.third) bestDoc = Triple(turned, text, score)
                }
                if (turned !== bitmap) kept.add(turned)
                val unused = kept.filter { it !== best?.first && it !== bestLevel?.first && it !== bestDoc?.first }
                unused.forEach { it.recycle() }
                kept.removeAll(unused)
                if (level && scan.lines.isNotEmpty() && scan.number != null) break
            }
            val top = best ?: return@withContext null to emptyList()
            var scan = top.second
            val doc = bestDoc
            if (docs && scan.lines.isEmpty() && scan.number == null && doc != null) {
                val image = InputImage.fromBitmap(doc.first, 0)
                val codes = runCatching { barcodes.process(image).await() }.getOrNull().orEmpty().mapNotNull { b ->
                    val v = b.rawValue?.trim() ?: return@mapNotNull null
                    val r = b.boundingBox ?: return@mapNotNull null
                    OcrCodeAt(v, r.exactCenterX(), r.exactCenterY())
                }
                val w = doc.first.width.toFloat()
                val h = doc.first.height.toFloat()
                // Рамки рядків — частками фото (0..1), як у преадвайсі: фото збережене зменшеним, частки ті самі.
                val found = DocParser.parse(words(doc.second), codes, angle(doc.second)).map { d ->
                    d.copy(rows = d.rows.map { r -> r.copy(left = r.left / w, top = r.top / h, right = r.right / w, bottom = r.bottom / h) })
                }
                save(doc.first, file)
                return@withContext null to found
            }
            if (scan.lines.isNotEmpty() || scan.number != null) {
                // Штрихкоди: номер PA (найвищий) і SKU, щоб виправити помилки тексту.
                val image = InputImage.fromBitmap(top.first, 0)
                val codes = runCatching { barcodes.process(image).await() }.getOrNull().orEmpty().mapNotNull { b ->
                    val v = b.rawValue?.trim() ?: return@mapNotNull null
                    OcrCode(v, b.boundingBox?.exactCenterY() ?: 0f)
                }
                if (codes.isNotEmpty()) {
                    val text = recognizer.process(image).await()
                    scan = AdviceParser.parse(words(text), codes, angle(text))
                }
            }
            val shown = bestLevel ?: top
            // З 0.9.4.3 фото зберігається вирівняним (повернутим на нахил тексту), а рамки ліній — у тих самих
            // вирівняних координатах: рамка лягає рівно на всю лінію, а не косим прямокутником, вищим за лінію.
            val tilt = angles[shown.first] ?: 0f
            val frame = save(shown.first, file, tilt)
            if (scan.lines.isEmpty() && scan.number == null) return@withContext null to emptyList()
            val boxes = if (shown === top) scan.lines else shown.second.lines
            scan.copy(lines = scan.lines.mapIndexed { i, l ->
                val box = boxes.firstOrNull { l.lineNo != 0 && it.lineNo == l.lineNo }
                    ?: boxes.firstOrNull { l.sku.isNotEmpty() && it.sku == l.sku }
                    ?: boxes.getOrNull(i)?.takeIf { boxes.size == scan.lines.size }
                if (box == null || box.right <= box.left) l.copy(left = 0f, top = 0f, right = 0f, bottom = 0f)
                else l.copy(
                    left = (box.left - frame.left) / frame.width(), top = (box.top - frame.top) / frame.height(),
                    right = (box.right - frame.left) / frame.width(), bottom = (box.bottom - frame.top) / frame.height(),
                )
            }) to emptyList()
        } finally {
            recognizer.close()
            barcodes.close()
            kept.forEach { it.recycle() }
            bitmap.recycle()
        }
    }

    private const val LEVEL_ANGLE = 20f

    /**
     * Читання не вдалося (з 0.9.1): фото однаково зберігаємо рівним і стиснутим, а не сирим 12 Мп — інакше кожен
     * перегляд такого фото з'їдав би пам'ять.
     */
    suspend fun shrink(file: File) = withContext(Dispatchers.Default) {
        runCatching {
            val b = load(file, KEEP_SIDE) ?: return@runCatching
            try { save(b, file) } finally { b.recycle() }
        }
    }

    private fun rotate(b: Bitmap, degrees: Float): Bitmap =
        Bitmap.createBitmap(b, 0, 0, b.width, b.height, Matrix().apply { postRotate(degrees) }, true)

    /**
     * Рівне фото — у той самий файл, зменшене й стиснуте (EXIF більше не потрібен: пікселі вже стоять як треба).
     * [tilt] — нахил тексту (як у ML Kit): фото повертаємо назад, кути заливаємо білим. Повертає межі збереженого
     * фото у вирівняних координатах розбору (x' = x·cos + y·sin, y' = −x·sin + y·cos), у пікселях [b].
     */
    private fun save(b: Bitmap, file: File, tilt: Float = 0f): RectF {
        val k = (KEEP_SIDE.toFloat() / maxOf(b.width, b.height)).coerceAtMost(1f)
        val small = if (k < 1f) Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true) else b
        val turn = Matrix().apply { setRotate(-tilt) }
        val bounds = RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()).also { turn.mapRect(it) }
        val out = if (abs(tilt) < MIN_TILT) small else runCatching {
            val m = Matrix().apply { setScale(k, k); postRotate(-tilt); postTranslate(-bounds.left * k, -bounds.top * k) }
            Bitmap.createBitmap((bounds.width() * k).toInt().coerceAtLeast(1), (bounds.height() * k).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888).also { o ->
                Canvas(o).apply { drawColor(Color.WHITE); drawBitmap(b, m, Paint(Paint.FILTER_BITMAP_FLAG)) }
            }
        }.getOrDefault(small)
        runCatching { file.outputStream().use { out.compress(Bitmap.CompressFormat.JPEG, KEEP_QUALITY, it) } }
        if (out !== small && out !== b) out.recycle()
        if (small !== b) small.recycle()
        return if (out === small) RectF(0f, 0f, b.width.toFloat(), b.height.toFloat()) else bounds
    }

    /** Менший нахил не вирівнюємо (рамка й так рівна, а зайве повертання — зайва пам'ять і м'якше фото). */
    private const val MIN_TILT = 0.5f

    private fun words(text: Text): List<OcrWord> = text.textBlocks.flatMap { b ->
        b.lines.flatMap { l ->
            l.elements.mapNotNull { e ->
                val r = e.boundingBox ?: return@mapNotNull null
                OcrWord(e.text, r.exactCenterX(), r.exactCenterY(), r.width().toFloat(), r.height().toFloat(), l.angle, l.text.length)
            }
        }
    }

    /** Нахил тексту — середній (медіана) по довгих рядках. */
    private fun angle(text: Text): Float {
        val a = text.textBlocks.flatMap { it.lines }.filter { it.text.length >= 4 }.map { it.angle }.sorted()
        return if (a.isEmpty()) 0f else a[a.size / 2]
    }

    /** Фото — у пам'ять, зменшене й повернуте так, як його знімали (EXIF). */
    private fun load(file: File, maxSide: Int = MAX_SIDE): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val raw = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val degrees = when (runCatching { ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }.getOrDefault(1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val scale = (maxSide.toFloat() / maxOf(raw.width, raw.height)).coerceAtMost(1f)
        if (degrees == 0f && scale == 1f) return raw
        val m = Matrix().apply { postRotate(degrees); postScale(scale, scale) }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
    addOnSuccessListener { c.resume(it) }
    addOnFailureListener { c.resumeWithException(it) }
}
