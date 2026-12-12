package com.blacklaunch.intrivo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Крок 0: що ML Kit реально читає з фото наклейок і деліверок (ті самі моделі, що в програмі). Не перевірка, а дамп:
 * для кожного фото — поворот, де текст рівний, і кожне слово з місцем (x, y, w, h), плюс штрихкоди. Результат —
 * у files/ocr у програмі (`adb shell run-as com.blacklaunch.intrivo ...`). Фото — асети androidTest (`-PocrPhotos`).
 */
@RunWith(AndroidJUnit4::class)
class OcrDump {
    @Test
    fun dump() {
        val test = InstrumentationRegistry.getInstrumentation().context
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val out = File(app.filesDir, "ocr").apply { deleteRecursively(); mkdirs() }
        val text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val codes = BarcodeScanning.getClient()
        for (name in test.assets.list("").orEmpty().filter { it.endsWith(".jpg") || it.endsWith(".webp") || it.endsWith(".png") }) {
            val raw = test.assets.open(name).use { BitmapFactory.decodeStream(it) } ?: continue
            val k = (3000f / maxOf(raw.width, raw.height)).coerceAtMost(1f)
            val base = if (k < 1f) Bitmap.createScaledBitmap(raw, (raw.width * k).toInt(), (raw.height * k).toInt(), true) else raw
            var best: Triple<Int, com.google.mlkit.vision.text.Text, Bitmap>? = null
            var bestScore = -1.0
            for (deg in intArrayOf(0, 90, 270, 180)) {
                val b = if (deg == 0) base else Bitmap.createBitmap(base, 0, 0, base.width, base.height, Matrix().apply { postRotate(deg.toFloat()) }, true)
                val t = Tasks.await(text.process(InputImage.fromBitmap(b, 0)))
                val lines = t.textBlocks.flatMap { it.lines }
                val level = lines.count { kotlin.math.abs(it.angle) < 20f && it.text.length >= 3 }
                val score = level * 10.0 + t.text.length / 100.0
                if (score > bestScore) { bestScore = score; best = Triple(deg, t, b) }
            }
            val (deg, t, b) = best ?: continue
            val bc = runCatching { Tasks.await(codes.process(InputImage.fromBitmap(b, 0))) }.getOrDefault(emptyList())
            val sb = StringBuilder()
            sb.append("# $name rot=$deg size=${b.width}x${b.height}\n")
            for (c in bc) {
                val r = c.boundingBox
                sb.append("B\t${c.rawValue}\t${c.format}\t${r?.exactCenterX()?.toInt()}\t${r?.exactCenterY()?.toInt()}\n")
            }
            for (blk in t.textBlocks) for (l in blk.lines) {
                val r = l.boundingBox ?: continue
                sb.append("L\t${l.text}\t${r.left}\t${r.top}\t${r.right}\t${r.bottom}\t${"%.1f".format(l.angle)}\n")
                for (e in l.elements) {
                    val q = e.boundingBox ?: continue
                    sb.append("W\t${e.text}\t${q.exactCenterX().toInt()}\t${q.exactCenterY().toInt()}\t${q.width()}\t${q.height()}\n")
                }
            }
            File(out, "$name.txt").writeText(sb.toString())
        }
        text.close(); codes.close()
    }
}
