package com.blacklaunch.qrcodes.label

import com.blacklaunch.qrcodes.qr.QrMatrix
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * Розкладка «QR для друку» на наклейці чи аркуші [size]: QR якомога більший, під ним — що це і «Скануй у Glyph». На
 * великому аркуші — кілька поряд. Усе в мм.
 */
class PaperSheet(private val size: LabelSize) {
    private val w = size.widthMm
    private val h = size.heightMm
    private val margin = (min(w, h) * 0.055f).coerceIn(1.7f, 5f)
    private val letters = (min(w, h) * 0.055f).coerceIn(2.2f, 5f)
    private val small = (letters * 0.85f).coerceAtLeast(2f)
    private val gap = margin * 1.6f
    private val textArea = margin + (letters + small) * 1.3f

    val side: Float = min(MAX_SIDE, min(w - 2 * margin, h - 2 * margin - textArea)).coerceAtLeast(1f)

    /** Скільки клітинок на сторону QR: межа камери, а на малій наклейці — друку. */
    val modules: Int = min(MAX_MODULES, floor(side / MIN_MODULE_MM).toInt())

    private val cols = fit(w, side)
    private val rows = fit(h, side + textArea)
    val perPage: Int get() = cols * rows

    private fun fit(total: Float, cell: Float) = floor((total - 2 * margin + gap) / (cell + gap)).toInt().coerceAtLeast(1)

    /** Сторінки для друку. [heading] — що це, [hint] — підпис частини з цим номером, [width] — ширина тексту за висотою літер. */
    fun pages(parts: List<String>, heading: String, hint: (Int) -> String, width: (String, Float) -> Float): List<LabelDesign> =
        parts.withIndex().chunked(perPage).map { page ->
            val c = min(cols, page.size)
            val r = ceil(page.size / c.toFloat()).toInt()
            val cell = side + textArea
            val left = (w - c * side - (c - 1) * gap) / 2f
            val top = (h - r * cell - (r - 1) * gap) / 2f
            LabelDesign(
                size,
                page.flatMapIndexed { i, (n, text) ->
                    val cx = left + (i % c) * (side + gap) + side / 2f
                    val y = top + (i / c) * (cell + gap)
                    // Біле поле довкола — щонайменше 4 клітинки: рідкий QR (мало кодів) для цього трохи менший.
                    val n4 = QrMatrix.encode(text)?.size ?: modules
                    val own = min(side, margin * n4 / QrMatrix.QUIET_ZONE)
                    val line = y + (side + own) / 2f + margin + letters * 0.65f
                    listOf(
                        Element.Qr(i * 3 + 1, cx, y + side / 2f, text, "", own, caption = false),
                        line(i * 3 + 2, cx, line, heading, letters, width),
                        line(i * 3 + 3, cx, line + (letters + small) * 0.65f, hint(n), small, width),
                    )
                },
            )
        }

    /** Рядок під QR: задовгий — спершу дрібніший, потім обрізаний. */
    private fun line(id: Int, cx: Float, cy: Float, text: String, letters: Float, width: (String, Float) -> Float): Element.Text {
        val max = min(w - 2 * margin, side + gap * 0.8f)
        val fit = (letters * min(1f, max / width(text, letters).coerceAtLeast(0.1f))).coerceAtLeast(min(letters, 2f))
        var shown = text
        while (shown.length > 1 && width(shown, fit) > max) shown = shown.dropLast(if (shown.endsWith("…")) 2 else 1).trimEnd() + "…"
        return Element.Text(id, cx, cy, shown, fit)
    }

    companion object {
        /**
         * Густіші QR камера читає ненадійно: у кадрі 1600×1200 рука тримає 97 клітинок майже завжди, 117 — вже ні
         * (замір на OnePlus 6, 26.12.2026: нахил, розмиття, шум). 89 — із запасом; це 532 байти стисненого.
         */
        const val MAX_MODULES = 89

        /** Дрібнішу клітинку принтер наклейок (203 dpi) друкує нерівно. */
        const val MIN_MODULE_MM = 0.4f

        /** Більший код довелося б фотографувати здалеку. */
        const val MAX_SIDE = 85f
    }
}
