package com.blacklaunch.qrcodes

import androidx.compose.ui.geometry.Offset
import com.blacklaunch.qrcodes.label.Ink
import com.blacklaunch.qrcodes.label.InkStroke
import com.blacklaunch.qrcodes.label.MmRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InkTest {
    private val n = 101
    private val xs = FloatArray(n) { it * 0.5f }
    private val ys = FloatArray(n)

    @Test
    fun strokeStartsAndEndsThin() {
        val w = Ink.widths(xs, ys, null, 1f)
        assertEquals(Ink.TIP, w.first(), 1e-4f)
        assertEquals(Ink.TIP, w.last(), 1e-4f)
        assertEquals(1f, w[n / 2], 1e-4f)
        // Розходиться плавно, без стрибків.
        for (i in 1 until n) assertTrue(kotlin.math.abs(w[i] - w[i - 1]) < 0.15f)
    }

    @Test
    fun fasterIsThinner() {
        assertTrue(Ink.targetFactor(0f) > Ink.targetFactor(0.3f))
        assertEquals(Ink.FAST_FACTOR, Ink.targetFactor(5f), 1e-4f)
    }

    @Test
    fun shortStrokeIsTaperedButNotEmpty() {
        val w = Ink.widths(floatArrayOf(0f, 0.5f, 1f), floatArrayOf(0f, 0f, 0f), listOf(1f, 1f, 1f), 1f)
        assertTrue(w.all { it > 0f && it <= 1f })
    }

    @Test
    fun inkFlowsAroundCodes() {
        // Горизонтальна лінія через код посередині: розпадається на два шматки, жодна точка не лягає на код (із запасом).
        val pts = (0..100).map { Offset(it.toFloat(), 50f) }
        val stroke = InkStroke(pts, List(pts.size) { 1f }, 0.5f)
        val code = MmRect(40f, 40f, 60f, 60f)
        val out = Ink.clipAround(listOf(stroke), listOf(code), pad = { 1.5f })
        assertEquals(2, out.size)
        assertTrue(out.all { st -> st.points.none { code.contains(it.x, it.y, 1.5f) } })
        assertTrue(out.all { it.pen == 0.5f && it.factors.size == it.points.size })
        // Без кодів — без змін.
        assertEquals(listOf(stroke), Ink.clipAround(listOf(stroke), emptyList(), pad = { 1.5f }))
    }

    @Test
    fun inkStaysInsidePrintArea() {
        // Лінія від краю до краю наклейки 100 мм: біля країв (поле 1,5 мм + пів пера) чорнило обрізається — і малюнок
        // завжди вміщується, а не «немає вільного місця».
        val pts = (0..100).map { Offset(it.toFloat(), 50f) }
        val stroke = InkStroke(pts, emptyList(), 1f)
        val out = Ink.clipAround(listOf(stroke), emptyList(), pad = { 0f }, area = MmRect(0f, 0f, 100f, 100f)) { 2f }
        assertEquals(1, out.size)
        assertTrue(out[0].points.all { it.x in 2f..98f })
    }
}
