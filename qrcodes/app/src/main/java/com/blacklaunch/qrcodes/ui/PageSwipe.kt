package com.blacklaunch.qrcodes.ui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/*
 * Свайп між «Вибране» і «Створити». Правило: сторінка рушає лише від явного руху вбік. На «Створити» список, капсула й
 * кнопки внизу її не рухають зовсім ([holdsPage]) — там гортають угору-вниз і видаляють; свайп діє вгорі, де назви й
 * місце під код. Власний жест, а не жест пейджера: той починав їхати вже після 8 dp і без огляду на кут.
 */

/** Стільки вбік — і це вже не дотик і не гортання списку. */
internal val SIDE_SLOP = 16.dp

/** Стільки палець проходить, перш ніж сторінка рушить (рушає плавно, без стрибка). */
internal val PAGE_START = 32.dp

/** Швидкий змах перегортає сторінку, лише якщо він не коротший за це. */
private val PAGE_FLICK = 56.dp
private val FLICK_SPEED = 400.dp

/** Повільно тягнеш — перегорнеться після цієї частки ширини. */
private const val PAGE_PART = 0.4f

/** Рух убік має бути в стільки разів більший за рух угору-вниз (кут до ~34°). */
private const val SIDE_RATIO = 1.5f

/** Чи палець ліг туди, де сторінки не гортаються (ставить [holdsPage], забирає [swipePages] у тому ж дотику). */
internal class PageHold {
    var held = false
}

internal val LocalPageHold = staticCompositionLocalOf { PageHold() }

/** Звідси сторінки не гортаються. */
internal fun Modifier.holdsPage(hold: PageHold): Modifier = this.pointerInput(hold) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        hold.held = true
    }
}

/**
 * Чекає явного руху вбік: далі за [distance] і в [SIDE_RATIO] разів більше, ніж угору-вниз. [left] — лише вліво.
 * null — палець відпустили або жест уже забрав хтось інший (список почав гортатись).
 */
internal suspend fun AwaitPointerEventScope.awaitSideways(id: PointerId, distance: Float, left: Boolean = false): PointerInputChange? {
    var x = 0f
    var y = 0f
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == id } ?: return null
        if (change.isConsumed || !change.pressed) return null
        x += change.positionChange().x
        y += change.positionChange().y
        if (abs(x) > distance && abs(x) > abs(y) * SIDE_RATIO && (!left || x < 0f)) return change
        // Список над рядком забирає рух уже після нас — видно лише в останньому проході.
        awaitPointerEvent(PointerEventPass.Final)
        if (change.isConsumed) return null
    }
}

/** Рух убік у списку, який нікому не потрібен, — просто ніщо: ні сторінка не йорзає, ні рядок не відкривається. */
internal fun Modifier.ignoreSideways(): Modifier = this.pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val side = awaitSideways(down.id, SIDE_SLOP.toPx()) ?: return@awaitEachGesture
        side.consume()
        horizontalDrag(side.id) { it.consume() }
    }
}

/** Гортає сторінки [pager] явним рухом убік; ставиться на нерухоме місце довкола пейджера (сам він жестів не слухає). */
internal fun Modifier.swipePages(pager: PagerState, hold: PageHold, scope: CoroutineScope, settle: AnimationSpec<Float>): Modifier = this.pointerInput(pager, hold) {
    awaitEachGesture {
        // Спершу забуваємо попередній дотик, тоді дочірні місця кажуть своє — і лише тоді дивимось.
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        hold.held = false
        val down = awaitFirstDown(requireUnconsumed = false)
        val held = hold.held
        if (held) return@awaitEachGesture
        val side = awaitSideways(down.id, SIDE_SLOP.toPx()) ?: return@awaitEachGesture
        side.consume()
        val base = pager.targetPage
        val start = PAGE_START.toPx()
        val velocity = VelocityTracker()
        velocity.addPointerInputChange(side)
        var total = side.position.x - down.position.x
        fun beyond(x: Float) = (abs(x) - start).coerceAtLeast(0f) * sign(x)
        val moves = Channel<Float>(Channel.UNLIMITED)
        var speed = 0f
        var target = base
        scope.launch {
            // Один жест — одна прокрутка: рух за пальцем і м'яке доїжджання з тією самою швидкістю.
            // Рахуємо, ДЕ сторінка має бути, а не на скільки зсунути: за край вона не їде, тож і «повертатися» звідти нема
            // чому. Інакше змах у бік, де сторінки немає, відводив її в протилежний (Д8, MotionTest).
            pager.scroll(MutatePriority.UserInput) {
                val page = (pager.layoutInfo.pageSize + pager.layoutInfo.pageSpacing).toFloat()
                val end = page * (pager.pageCount - 1)
                var at = (pager.currentPage + pager.currentPageOffsetFraction) * page
                fun go(to: Float) { at += scrollBy(to.coerceIn(0f, end) - at) }
                val from = at
                for (finger in moves) go(from - finger)
                // Палець тягнув за край — швидкості туди немає.
                val out = at <= 0f && speed > 0f || at >= end && speed < 0f
                animate(at, target * page, if (out) 0f else -speed, settle) { v, _ -> go(v) }
            }
            if (pager.currentPage != target || pager.currentPageOffsetFraction != 0f) pager.scrollToPage(target)
        }
        try {
            moves.trySend(beyond(total))
            val lifted = horizontalDrag(side.id) { change ->
                total += change.positionChange().x
                velocity.addPointerInputChange(change)
                moves.trySend(beyond(total))
                change.consume()
            }
            if (lifted) {
                val v = velocity.calculateVelocity().x
                val flick = abs(v) > FLICK_SPEED.toPx()
                val turn = when {
                    // Змахнув назад — передумав: сторінка лишається.
                    flick && sign(v) != sign(total) -> false
                    flick -> abs(total) >= PAGE_FLICK.toPx()
                    else -> abs(beyond(total)) > size.width * PAGE_PART
                }
                if (turn) target = (base - sign(total).toInt()).coerceIn(0, pager.pageCount - 1)
                if (beyond(total) != 0f) speed = v
            }
        } finally {
            moves.close()
        }
    }
}
