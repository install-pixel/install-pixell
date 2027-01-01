package com.blacklaunch.qrcodes.ui

import androidx.compose.animation.core.animateDecay
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.overscroll
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity

/*
 * Однакове пружне «гойдання» на краях у всіх вікнах і списках. Система дає його лише тоді, коли вмісту більше,
 * ніж місця; коли все поміщається — край просто стоїть. Тут у такому разі жест іде прямо в той самий системний
 * ефект, тож маленьке вікно гойдається так само, як велике.
 */

/** [verticalScroll] із гойданням і тоді, коли вміст поміщається повністю. */
@Composable
internal fun Modifier.bouncyScroll(state: ScrollState = rememberScrollState()): Modifier {
    // До першого вимірювання maxValue = Int.MAX_VALUE, тож спершу — звичайна прокрутка.
    val fits = state.maxValue == 0
    val dragged = remember { MutableInteractionSource() }
    val pulling by dragged.collectIsDraggedAsState()
    // Краї: у спокої верх чіткий; поки гортаєш чи смикаєш (і вміст гойдається) — плавно тануть.
    val active = edgeActivity(state.isScrollInProgress || pulling)
    return this.fadingEdges(state, active).bounceWhenFits(fits, dragged).verticalScroll(state, enabled = !fits)
}

/**
 * 0…1: наскільки краї мають танути через сам жест (гойдання, прокрутка). Вмикається швидко, вимикається плавно —
 * поки край повертається на місце після гойдання.
 */
@Composable
internal fun edgeActivity(active: Boolean): () -> Float {
    val k = androidx.compose.animation.core.animateFloatAsState(
        if (active) 1f else 0f,
        androidx.compose.animation.core.tween(if (active) 120 else 450),
        label = "edgeActivity",
    )
    return { k.value }
}

/** Для списків: гойдання, коли список поміщається (у самого списку тоді ставте userScrollEnabled = !fits). */
internal val LazyListState.fits: Boolean get() = !canScrollForward && !canScrollBackward

/**
 * Верх сторінки, що від'їжджає разом зі списком [list] (як в Intrivo): тягнеш угору — спершу ховається верх, потім
 * гортаються коди; униз — спершу список до початку, потім верх повертається. Розмір верху сталий — він лише зсувається
 * за пальцем. Ховається тільки коли дозволено ([allowed]: поле з кодом порожнє) і лише поки списку справді бракує місця.
 */
@androidx.compose.runtime.Stable
internal class HeaderLift(list: LazyListState, private val decay: androidx.compose.animation.core.DecayAnimationSpec<Float>) : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    /** Скільки верху сховано, пікселів. */
    var hidden by androidx.compose.runtime.mutableFloatStateOf(0f)
    var full = 0
    var allowed = true

    /** Чи верх хоч трохи сховано (міняється рідко — сторінка не перебудовується на кожен піксель). */
    val lifted by androidx.compose.runtime.derivedStateOf { hidden > 0f }

    /** Список, що зараз на екрані: у кожної папки він свій. */
    var list: LazyListState = list

    private val atTop: Boolean get() = list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset == 0

    /** Палець зсунувся на [dy] (< 0 — угору). Повертає, скільки з цього забрав верх. */
    fun by(dy: Float): Float = when {
        dy < 0f && allowed && list.canScrollForward -> minOf(-dy, full - hidden).coerceAtLeast(0f).let { hidden += it; -it }
        dy > 0f && atTop -> minOf(dy, hidden).let { hidden -= it; it }
        else -> 0f
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
        if (available.y < 0f) Offset(0f, by(available.y)) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
        if (available.y > 0f) Offset(0f, by(available.y)) else Offset.Zero

    /** Список доїхав до початку, а швидкість ще є — верх їде далі з нею ж і плавно гальмує (решта — гойданню краю). */
    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
        if (available.y > 0f && hidden > 0f) Velocity(0f, available.y - glide(available.y, ::by)) else Velocity.Zero

    private var run = 0

    /** Чи зараз їде за інерцією. */
    var gliding = false
        private set

    /** Зупинити інерцію: палець ліг на екран або верх рухає щось інше. */
    fun stop() {
        run++
        gliding = false
    }

    /** Рух за інерцією зі швидкістю [velocity]: [move] зсуває й каже, скільки вдалося. Повертає невитрачену швидкість. */
    suspend fun glide(velocity: Float, move: (Float) -> Float): Float {
        val id = ++run
        var last = 0f
        var left = 0f
        gliding = true
        try {
            androidx.compose.animation.core.AnimationState(0f, velocity).animateDecay(decay) {
                val step = value - last
                last = value
                if (run != id) {
                    cancelAnimation()
                } else if (kotlin.math.abs(step - move(step)) > 0.5f) {
                    // Край: далі їхати нікуди.
                    left = this.velocity
                    cancelAnimation()
                }
            }
        } finally {
            if (run == id) gliding = false
        }
        return left
    }
}

/** Палець ліг, поки верх їде за інерцією, — зупиняємо; цей дотик лише «ловить» сторінку й нічого не відкриває. */
internal fun Modifier.catchGlide(lift: HeaderLift): Modifier = this.pointerInput(lift) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (lift.gliding) down.consume()
        lift.stop()
    }
}

/** Частина екрана, яку піднімає [lift]. */
internal fun Modifier.liftedBy(lift: HeaderLift): Modifier = this
    .then(if (lift.lifted) Modifier.clipToBounds() else Modifier)
    .layout { measurable, constraints ->
        val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
        lift.full = p.height
        val shift = lift.hidden.coerceIn(0f, p.height.toFloat()).toInt()
        layout(p.width, p.height - shift) { p.place(0, -shift) }
    }

/**
 * Жест на нерухомій частині екрана (напр. прев'ю над списком) гортає список [list], а на краях — гойдає його
 * ефектом [effect]: уся сторінка відчувається одним полотном.
 */
@Composable
internal fun Modifier.dragIntoList(list: LazyListState, effect: androidx.compose.foundation.OverscrollEffect?, lift: HeaderLift? = null): Modifier {
    /** Спершу верх, решта — списку; униз — навпаки. */
    fun move(dy: Float): Float {
        val up = if (dy < 0f) lift?.by(dy) ?: 0f else 0f
        val scrolled = -list.dispatchRawDelta(-(dy - up))
        val left = dy - up - scrolled
        return up + scrolled + if (left > 0f) lift?.by(left) ?: 0f else 0f
    }
    val drag = rememberDraggableState { dy ->
        if (effect != null) {
            effect.applyToScroll(Offset(0f, dy), NestedScrollSource.UserInput) { d -> Offset(0f, move(d.y)) }
        } else {
            move(dy)
        }
    }
    return this.draggable(
        drag,
        Orientation.Vertical,
        onDragStopped = { velocity ->
            // Без верху, що від'їжджає, — лише гойдання; з ним — уся сторінка їде далі за інерцією.
            effect?.applyToFling(Velocity(0f, velocity)) { v -> if (lift == null) Velocity.Zero else Velocity(0f, v.y - lift.glide(v.y, ::move)) }
        },
    )
}

/** Коли вміст поміщається ([fits]), вертикальний жест тягне край системним ефектом розтягування. */
@Composable
internal fun Modifier.bounceWhenFits(
    fits: Boolean,
    interaction: MutableInteractionSource? = null,
    /** Ефект самого списку (той, що він малює) — тоді гойдається саме він; null — свій. */
    shared: androidx.compose.foundation.OverscrollEffect? = null,
): Modifier {
    val own = rememberOverscrollEffect()
    val effect = shared ?: own
    val drag = rememberDraggableState { dy ->
        effect?.applyToScroll(Offset(0f, dy), NestedScrollSource.UserInput) { Offset.Zero }
    }
    if (!fits || effect == null) return this
    return this
        .then(if (shared == null) Modifier.overscroll(effect) else Modifier)
        .draggable(
            drag,
            Orientation.Vertical,
            interactionSource = interaction,
            onDragStopped = { velocity -> effect.applyToFling(Velocity(0f, velocity)) { Velocity.Zero } },
        )
}
