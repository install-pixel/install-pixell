package com.blacklaunch.qrcodes.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Плашка друкарської машинки — та сама, що клавіші в клавіатурі (`SurfacePainter.drawTypewriter`, plate):
 * металевий обідок (нікель, вибране — латунь) з лінією світла й фасками, у Noir — подекуди іржа на металі, усередині
 * глянцева кришка (чорний лак / молочна емаль) з тінню від обідка, відблиском вікна й дрібними подряпинами.
 * Кожна плашка трохи інакша (за seed). [milk] — Ivory: бронза й молочна емаль, без іржі.
 */
class TypewriterPlate(private val density: Float, private val milk: Boolean) {
    private fun linear(c: IntArray, at: FloatArray) = LinearGradient(0f, 0f, 0f, 1f, c, at, Shader.TileMode.CLAMP)
    private val mid = floatArrayOf(0f, 0.5f, 1f)

    // Полірований метал — як циліндр під лампою: блік угорі, тінь посередині, відбите світло знизу.
    private val metalRim: Shader = linear(if (milk) COPPER else NICKEL, POLISH)
    private val brassRim: Shader = linear(if (milk) BRASS_LIGHT else BRASS_DARK, POLISH)
    private val rimSide = LinearGradient(0f, 0f, 1f, 1f, intArrayOf(0x40FFFAEB, 0x00000000, 0x59000000), mid, Shader.TileMode.CLAMP)
    private val capFill: Shader = if (milk) linear(intArrayOf(0xFFFFFBF2.toInt(), 0xFFF0E6D2.toInt(), 0xFFF7EFDF.toInt()), floatArrayOf(0f, 0.55f, 1f))
    else linear(intArrayOf(0xFF24211D.toInt(), 0xFF0B0A09.toInt(), 0xFF1A1815.toInt()), floatArrayOf(0f, 0.55f, 1f))
    private val capShadow: Shader = if (milk) LinearGradient(0f, 0f, 0f, 1f, 0x594A3420, 0x004A3420, Shader.TileMode.CLAMP)
    else LinearGradient(0f, 0f, 0f, 1f, 0xB3000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
    private val gloss: Shader = if (milk) RadialGradient(0f, 0f, 1f, intArrayOf(0xB3FFFFFF.toInt(), 0x40FFFFFF, 0x00FFFFFF), mid, Shader.TileMode.CLAMP)
    else RadialGradient(0f, 0f, 1f, intArrayOf(0x33FFF8E6, 0x14FFF8E6, 0x00FFF8E6), mid, Shader.TileMode.CLAMP)
    private val bounce: Shader = if (milk) RadialGradient(0f, 0f, 1f, 0x26FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
    else RadialGradient(0f, 0f, 1f, 0x12FFF0D2, 0x00FFF0D2, Shader.TileMode.CLAMP)
    private val edge = if (milk) 0x80513A22.toInt() else 0xBF000000.toInt()
    private val capEdge = if (milk) 0x996B4A2A.toInt() else 0xD9000000.toInt()

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wearPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val matrix = Matrix()
    private val shape = Path()
    private val capShape = Path()
    private val ring = Path().apply { fillType = Path.FillType.EVEN_ODD }
    private val capRect = RectF()
    private val oval = RectF()

    private class Wear(val rust: FloatArray, val scratches: FloatArray)
    private val wear = HashMap<Int, Wear>()

    private fun wearOf(seed: Int): Wear = wear.getOrPut(seed) {
        val random = Random(seed * 7919 + 17)
        // Старі машинки: приблизно на кожній п'ятій плашці — коротка смужка іржі на нікелі.
        val pits = ArrayList<Float>()
        if (!milk && random.nextInt(5) == 0) {
            val from = random.nextFloat() * 6.2832f
            val span = 0.2f + random.nextFloat() * 0.35f
            val n = (8 + span * 22).toInt()
            for (i in 0 until n) {
                pits += from + span * i / n + (random.nextFloat() - 0.5f) * 0.12f
                pits += random.nextFloat().pow(1.8f)
                pits += 0.18f + random.nextFloat() * 0.42f
                pits += random.nextInt(RUST.size).toFloat()
                pits += 0.35f + random.nextFloat() * 0.45f
            }
        }
        val scratches = FloatArray(SCRATCHES * 5) { i ->
            when (i % 5) {
                0, 1 -> 0.2f + random.nextFloat() * 0.6f
                2 -> random.nextFloat() * 3.1416f
                3 -> 0.15f + random.nextFloat() * 0.25f
                else -> 0.06f + random.nextFloat() * 0.06f
            }
        }
        if (wear.size > 400) wear.clear()
        Wear(pits.toFloatArray(), scratches)
    }

    private fun stretch(shader: Shader, rect: RectF, height: Float = rect.height()) {
        matrix.setScale(rect.width(), height)
        matrix.postTranslate(rect.left, rect.top)
        shader.setLocalMatrix(matrix)
    }

    private fun softEllipse(canvas: Canvas, shader: Shader, cx: Float, cy: Float, rx: Float, ry: Float, alpha: Float) {
        if (rx <= 0f || ry <= 0f) return
        matrix.setScale(rx, ry)
        matrix.postTranslate(cx, cy)
        shader.setLocalMatrix(matrix)
        fill.shader = shader
        fill.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        oval.set(cx - rx, cy - ry, cx + rx, cy + ry)
        canvas.drawOval(oval, fill)
        fill.alpha = 0xFF
        fill.shader = null
    }

    /** Ширина металевого обідка. */
    fun rim(): Float = (if (milk) 2.8f else 2.4f) * density

    fun draw(canvas: Canvas, rect: RectF, radius: Float, chosen: Boolean, seed: Int) {
        val corner = minOf(radius, rect.height() / 2, rect.width() / 2)
        val cx = rect.centerX()
        val lit = 1f
        shape.reset()
        shape.addRoundRect(rect, corner, corner, Path.Direction.CW)
        val metal = if (chosen) brassRim else metalRim
        stretch(metal, rect)
        fill.shader = metal
        fill.alpha = 0xFF
        canvas.drawPath(shape, fill)
        stretch(rimSide, rect)
        fill.shader = rimSide
        canvas.drawPath(shape, fill)
        fill.shader = null

        val rimWidth = rim()
        // Фаски хрому: темна смуга посередині обідка й світла кромка всередині.
        wearPaint.shader = null
        wearPaint.style = Paint.Style.STROKE
        for ((at, width, colour) in BEVELS) {
            wearPaint.strokeWidth = rimWidth * width
            wearPaint.color = colour
            wearPaint.alpha = (Color.alpha(colour) * lit).toInt()
            val inset = rimWidth * at
            oval.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset)
            canvas.drawRoundRect(oval, maxOf(0f, corner - inset), maxOf(0f, corner - inset), wearPaint)
        }
        // Лінія світла вгорі ліворуч.
        wearPaint.strokeCap = Paint.Cap.ROUND
        wearPaint.color = 0xFFFFFCF0.toInt()
        for ((width, alpha) in HIGHLIGHT) {
            wearPaint.strokeWidth = rimWidth * width
            wearPaint.alpha = (255 * alpha * lit).toInt()
            if (rect.width() <= rect.height() * 1.05f) {
                // Кругла кнопка — дуга по обідку (пряма лінія вилазила б за коло).
                val r = corner - rimWidth / 2
                oval.set(cx - r, rect.centerY() - r, cx + r, rect.centerY() + r)
                canvas.drawArc(oval, 194f, 61f, false, wearPaint)
            } else {
                val y = rect.top + rimWidth / 2
                val from = rect.left + corner * 0.9f
                // Не далі за прямий край плашки.
                val to = minOf(from + minOf(rect.width() * 0.25f, corner * 1.2f + 40f * density), rect.right - corner)
                if (to > from) canvas.drawLine(from, y, to, y, wearPaint)
            }
        }

        capRect.set(rect.left + rimWidth, rect.top + rimWidth, rect.right - rimWidth, rect.bottom - rimWidth)
        val capCorner = maxOf(0f, corner - rimWidth)
        val marks = wearOf(seed)

        // Іржа — лише на металі обідка.
        if (marks.rust.isNotEmpty()) {
            ring.reset()
            ring.addRoundRect(rect, corner, corner, Path.Direction.CW)
            ring.addRoundRect(capRect, capCorner, capCorner, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(ring)
            wearPaint.style = Paint.Style.FILL
            val rust = marks.rust
            val straight = maxOf(0f, rect.width() / 2 - corner)
            val straightY = maxOf(0f, rect.height() / 2 - corner)
            var i = 0
            while (i + 4 < rust.size) {
                val a = rust[i]
                val ca = cos(a)
                val sa = sin(a)
                val ox = (ca * rect.width() * 0.8f).coerceIn(-straight, straight)
                val oy = (sa * rect.height() * 0.8f).coerceIn(-straightY, straightY)
                val depth = corner - rimWidth * (0.15f + rust[i + 1] * 0.8f)
                wearPaint.color = RUST[rust[i + 3].toInt()]
                wearPaint.alpha = (255 * rust[i + 4] * lit).toInt()
                canvas.drawCircle(cx + ox + ca * depth, rect.centerY() + oy + sa * depth, rimWidth * rust[i + 2], wearPaint)
                i += 5
            }
            canvas.restore()
        }

        // Зовнішній край обідка.
        wearPaint.style = Paint.Style.STROKE
        wearPaint.strokeWidth = 0.9f * density
        wearPaint.color = edge
        val e = 0.45f * density
        oval.set(rect.left + e, rect.top + e, rect.right - e, rect.bottom - e)
        canvas.drawRoundRect(oval, corner - e, corner - e, wearPaint)

        // Кришка всередині обідка.
        capShape.reset()
        capShape.addRoundRect(capRect, capCorner, capCorner, Path.Direction.CW)
        stretch(capFill, capRect)
        fill.shader = capFill
        canvas.drawPath(capShape, fill)
        canvas.save()
        canvas.clipPath(capShape)
        stretch(capShadow, capRect, minOf(capRect.height() * 0.35f, 28f * density))
        fill.shader = capShadow
        canvas.drawPath(capShape, fill)
        fill.shader = null
        val iw = capRect.width()
        val ih = minOf(capRect.height(), 60f * density)
        softEllipse(canvas, gloss, cx - iw * 0.12f, capRect.top + ih * 0.3f, iw * 0.42f, ih * 0.2f, lit)
        softEllipse(canvas, bounce, cx, capRect.bottom - capRect.height() * 0.02f, iw * 0.45f, ih * 0.18f, lit)
        // Дрібні подряпини в лаку.
        wearPaint.strokeWidth = 0.5f * density
        wearPaint.color = if (milk) 0x998A6A48.toInt() else 0xFFFFFFFF.toInt()
        val sc = marks.scratches
        val scale = minOf(iw, capRect.height(), 48f * density)
        var i = 0
        while (i + 4 < sc.size) {
            val x = capRect.left + sc[i] * iw
            val y = capRect.top + sc[i + 1] * capRect.height()
            val len = sc[i + 3] * scale
            val dx = cos(sc[i + 2]) * len / 2
            val dy = sin(sc[i + 2]) * len / 2
            wearPaint.alpha = (255 * sc[i + 4] * lit).toInt()
            canvas.drawLine(x - dx, y - dy, x + dx, y + dy, wearPaint)
            i += 5
        }
        canvas.restore()
        wearPaint.strokeWidth = 0.7f * density
        wearPaint.color = capEdge
        canvas.drawPath(capShape, wearPaint)
    }

    companion object {
        /** Сім смуг полірованого металу: блік, метал, тінь, глибина, метал, відбите світло, низ. */
        private val POLISH = floatArrayOf(0f, 0.16f, 0.36f, 0.52f, 0.7f, 0.86f, 1f)
        private fun c(vararg v: Long) = IntArray(v.size) { v[it].toInt() }
        /** Ivory: рожева мідь — не коричнева фарба, а метал із блиском. */
        private val COPPER = c(0xFFFFEBD6, 0xFFEFAE7E, 0xFFBF6B3C, 0xFF73351A, 0xFFCC7E4C, 0xFFF6C29A, 0xFFA65A2E)
        private val BRASS_LIGHT = c(0xFFFFF6D8, 0xFFEBC67E, 0xFFB98B3E, 0xFF6E4E1C, 0xFFC99D52, 0xFFF3DA9E, 0xFF9C7334)
        /** Noir: нікель / хром. */
        private val NICKEL = c(0xFFFFFFFF, 0xFFE4E0D6, 0xFF9E998E, 0xFF35322C, 0xFFA8A398, 0xFFECE8DE, 0xFF8A857A)
        private val BRASS_DARK = c(0xFFFFF0C8, 0xFFE3C98C, 0xFFAA8C4E, 0xFF55451F, 0xFFB79A5C, 0xFFEBD49C, 0xFF8E7642)
        private val RUST = intArrayOf(0xFF602E14.toInt(), 0xFF78401E.toInt(), 0xFF3E1E0E.toInt(), 0xFF8A5028.toInt())
        private val HIGHLIGHT = arrayOf(0.7f to 0.22f, 0.3f to 0.7f)
        private val BEVELS = arrayOf(Triple(0.55f, 0.22f, 0x47000000), Triple(0.9f, 0.16f, 0x38FFFFFF))
        private const val SCRATCHES = 3

        private var cache: TypewriterPlate? = null

        /** Одна плашка-художник на тему й щільність екрана. */
        fun of(density: Float, milk: Boolean): TypewriterPlate {
            val c = cache
            if (c != null && c.density == density && c.milk == milk) return c
            return TypewriterPlate(density, milk).also { cache = it }
        }
    }
}
