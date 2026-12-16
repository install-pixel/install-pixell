package com.blacklaunch.intrivo.intake.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blacklaunch.intrivo.intake.pack.BoxSize
import com.blacklaunch.intrivo.intake.pack.LayoutCheck
import com.blacklaunch.intrivo.intake.pack.PALLET_L
import com.blacklaunch.intrivo.intake.pack.PALLET_W
import com.blacklaunch.intrivo.intake.pack.Placed
import com.blacklaunch.intrivo.intake.pack.sx
import com.blacklaunch.intrivo.intake.pack.sy
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlin.math.roundToInt

/** Поле довкола палети на малюнку (мм): видно звис і коробку, витягнуту за край. */
private const val MARGIN_MM = 70

/** Дошки настилу палети EUR (уздовж довгого боку): ширини, мм. */
private val BOARDS = intArrayOf(145, 100, 145, 100, 145)

/** На скільки градусів крутнути двома пальцями, щоб коробка повернулась. */
private const val TWIST_DEG = 40f

/** Співвідношення сторін малюнка палети — однакове скрізь (редактор, картка в історії). */
const val PALLET_ASPECT = (PALLET_L + 2f * MARGIN_MM) / (PALLET_W + 2f * MARGIN_MM)

/** Висота смуги «кошика» під палетою в редакторі (мм у масштабі малюнка). */
private const val TRAY_MM = 190

/** Співвідношення сторін у редакторі — з кошиком (і для 3D там же, щоб вікно не стрибало). */
const val PALLET_EDIT_ASPECT = (PALLET_L + 2f * MARGIN_MM) / (PALLET_W + 2f * MARGIN_MM + TRAY_MM)

/**
 * Палета зверху в правильних пропорціях з коробками шару. [editable]: дотик — вибрати коробку, тягнути — пересунути
 * (прилипає до країв і сусідів), подвійний дотик — повернути. Коробки, що накладаються чи виступають більше, ніж
 * дозволено, — червоні. Усі кольори — з токенів теми ([Oled]), тож світлі теми потім міняють лише токени.
 */
@Composable
fun PalletView(
    layout: List<Placed>,
    box: BoxSize?,
    overhang: Int,
    check: LayoutCheck?,
    modifier: Modifier = Modifier,
    selected: Int? = null,
    editable: Boolean = false,
    /** Маленька мініатюра (у списку історії): без підписів, тонші лінії. */
    thumbnail: Boolean = false,
    onSelect: (Int?) -> Unit = {},
    onMove: (index: Int, x: Int, y: Int) -> Unit = { _, _, _ -> },
    onRotate: (Int) -> Unit = {},
    /** Поворот двома пальцями під час перетягування (без перевірок — перевірка, коли відпустять). */
    onTwist: (Int) -> Unit = onRotate,
    /** Коробку відпустили після перетягування: [from] — де вона стояла до того (щоб повернути, якщо тут не можна). */
    onDragEnd: (index: Int, from: Placed) -> Unit = { _, _ -> },
    /** Кошик під палетою (редактор): скільки коробок відкладено; null — без кошика. */
    tray: Int? = null,
    trayLabel: String = "",
    /** Коробку перетягнули в кошик. */
    onPark: (Int) -> Unit = {},
    /** Дотик по кошику — повернути одну коробку на палету. */
    onUnpark: () -> Unit = {},
    /** Силует шару під цим (пунктиром) — видно, куди ставити, щоб коробка мала опору. */
    ghost: List<Placed>? = null,
    /** Праворуч від кошика — «Усе в кошик» (очистити шар, але нічого не загубити). */
    clearLabel: String = "",
    onClearAll: () -> Unit = {},
    /**
     * Збирання в 3D: висота коробки [boxH] і кут камери ([yaw], [pitch]). Вид зверху (pitch 90°, yaw 0°) — звичайна
     * палета зверху (2D); покрутили — той самий шар об'ємно, і коробки так само тягаються пальцем.
     */
    boxH: Int? = null,
    yaw: Float = 0f,
    pitch: Float = 90f,
    /**
     * «Довгий товар»: на скільки кінці коробок виступають по довжині (мм з кожного боку). Малюнок тоді віддаляється,
     * щоб їх було видно (палета менша, посередині); 0 — звичайний масштаб.
     */
    reachX: Int = 0,
) {
    val haptics = LocalHaptics.current
    val scale = remember { mutableFloatStateOf(1f) }
    val widthPx = remember { mutableFloatStateOf(1f) }
    val currentLayout by rememberUpdatedState(layout)
    val currentBox by rememberUpdatedState(box)
    val select by rememberUpdatedState(onSelect)
    val move by rememberUpdatedState(onMove)
    val rotate by rememberUpdatedState(onRotate)
    val twistTurn by rememberUpdatedState(onTwist)
    val dragEnd by rememberUpdatedState(onDragEnd)
    // Контури олівцем — один раз на розмір (а не щокадру, поки тягнеш).

    val reach by rememberUpdatedState(reachX)
    // Вид зверху (2D): масштаб [view2d] і де кут палети на малюнку. Без «Довгого товару» — як завжди (поле MARGIN_MM).
    fun view2d(): Triple<Float, Float, Float> = flatView(widthPx.floatValue, reach)
    fun toMm(p: Offset): Offset {
        val (k, ox, oy) = view2d()
        return Offset((p.x - ox) / k, (p.y - oy) / k)
    }

    // 3D: шар, який збираєш (над шаром 1 — другий), і камера — з тих самих розмірів, що й малюнок.
    val layerNo = if (ghost != null) 1 else 0
    // Збирання шару — завжди один малюнок (3D): вид зверху — це та сама сцена з камерою згори, тож коли крутиш,
    // нічого не перемальовується іншим способом. 2D — лише мініатюри (історія, картка).
    val is3d = boxH != null && boxH > 0
    val view3d by rememberUpdatedState(is3d)
    val camYaw by rememberUpdatedState(yaw)
    val camPitch by rememberUpdatedState(pitch)
    val camBoxH by rememberUpdatedState(boxH ?: 0)
    fun cam(): com.blacklaunch.intrivo.intake.ui.Camera {
        val w = widthPx.floatValue
        return editCamera(w, (PALLET_W + 2 * MARGIN_MM) * (w / (PALLET_L + 2f * MARGIN_MM)), camYaw, camPitch, layerTop(layerNo, camBoxH), reach)
    }

    fun hit(p: Offset): Int? {
        val b = currentBox ?: return null
        if (view3d) return hitEdit(cam(), p, currentLayout, b, camBoxH, layerNo)
        val mm = toMm(p)
        // Зверху — остання намальована; трохи більша зона дотику (пальцем у вузьку коробку важко влучити).
        val pad = 6
        for (i in currentLayout.indices.reversed()) {
            val q = currentLayout[i]
            if (mm.x >= q.x - pad && mm.x <= q.x + q.sx(b) + pad && mm.y >= q.y - pad && mm.y <= q.y + q.sy(b) + pad) return i
        }
        return null
    }

    val currentSelected by rememberUpdatedState(selected)
    val park by rememberUpdatedState(onPark)
    val unpark by rememberUpdatedState(onUnpark)
    val clearAll by rememberUpdatedState(onClearAll)
    /** Частка ширини під кошик; праворуч — кнопка «Усе в кошик». */
    val trayShare = 0.66f
    val hasTray = tray != null
    // Коробку тягнуть над кошиком — кошик підсвічується.
    val overTray = remember { androidx.compose.runtime.mutableStateOf(false) }
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    // Підписи кошика — шрифтом теми, по центру, рівними рядками; переноси лише між словами.
    val trayStyle = androidx.compose.material3.LocalTextStyle.current.copy(
        fontSize = 13.sp,
        lineHeight = 16.sp,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        lineBreak = androidx.compose.ui.text.style.LineBreak.Heading,
        hyphens = androidx.compose.ui.text.style.Hyphens.None,
    )
    /** Чи точка (px) — у смузі кошика. */
    fun inTray(p: Offset): Boolean {
        if (!hasTray) return false
        val k = scale.floatValue
        return p.y > (PALLET_W + 2 * MARGIN_MM) * k
    }
    // Поки крутять двома пальцями — коробка видимо повертається за пальцями (кут, яка коробка).
    val twistAngle = remember { mutableFloatStateOf(0f) }
    val twistIndex = remember { androidx.compose.runtime.mutableIntStateOf(-1) }
    val gestures = if (!editable) Modifier else Modifier.pointerInput(Unit) {
        var lastTapAt = 0L
        var lastTapIndex = -1
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val index = hit(down.position)
            if (index != null) {
                haptics.tap()
                select(index)
                down.consume()
            }
            // Яку коробку тягнемо і звідки (після повороту двома пальцями — та, яку крутили, з нового місця).
            var dragIndex = index
            var start = index?.let { currentLayout.getOrNull(it) }
            val origin = start
            // Як усе стояло до цього дотику — щоб після повороту двома пальцями теж повернути назад, якщо там не можна.
            val before = currentLayout
            val slop = viewConfiguration.touchSlop
            var acc = Offset.Zero
            var dragging = false
            var twoFingers = false
            var twist = 0f
            var handedOff = false
            // 3D: де на верху шару палець і за яке місце коробки взяли (щоб коробка не стрибала під палець).
            var pos = down.position
            fun grabOf(p: Offset, st: Placed?): Offset? =
                if (!view3d || st == null) null else planeAt(cam(), p, camBoxH, layerNo)?.let { Offset(it.x - st.x, it.y - st.y) }
            var grab = grabOf(down.position, start)
            fun emit() {
                val i = dragIndex ?: return
                val st = start ?: return
                if (view3d) {
                    val pt = planeAt(cam(), pos, camBoxH, layerNo) ?: return
                    val g = grab ?: return
                    move(i, (pt.x - g.x).roundToInt(), (pt.y - g.y).roundToInt())
                    return
                }
                val k = view2d().first
                move(i, (st.x + acc.x / k).roundToInt(), (st.y + acc.y / k).roundToInt())
            }
            var lastTarget: Int? = null
            // Щойно крутили двома пальцями — коли лишиться один палець, почати тягнути заново з нового місця.
            var afterTwist = false
            while (true) {
                val event = awaitPointerEvent()
                val pressed = event.changes.filter { it.pressed }
                if (pressed.isEmpty()) break
                if (pressed.size >= 2) {
                    // Два пальці — крутнути: кожні ~90° повороту пальцями повертають коробку на 90°.
                    // Яку крутити: під першим пальцем, під другим або вибрану.
                    val target = index ?: pressed.firstNotNullOfOrNull { hit(it.position) } ?: currentSelected
                    if (target == null) { handedOff = true; break }
                    if (!twoFingers) select(target)
                    twoFingers = true
                    lastTarget = target
                    afterTwist = true
                    twist += event.calculateRotation()
                    if (kotlin.math.abs(twist) >= TWIST_DEG) {
                        haptics.tick()
                        twistTurn(target)
                        twist -= kotlin.math.sign(twist) * 90f
                    }
                    twistIndex.intValue = target
                    twistAngle.floatValue = twist
                    event.changes.forEach { it.consume() }
                    continue
                }
                val c = pressed.first()
                if (afterTwist) {
                    afterTwist = false
                    // Після повороту один палець лишився — далі тягнемо цю коробку з того місця, де вона тепер
                    // (без стрибка: рахуємо рух від цієї миті).
                    dragIndex = lastTarget
                    start = lastTarget?.let { currentLayout.getOrNull(it) }
                    acc = Offset.Zero
                    pos = c.position
                    grab = grabOf(c.position, start)
                    dragging = true
                    twistAngle.floatValue = 0f
                    twistIndex.intValue = -1
                    c.consume()
                    continue
                }
                if (dragIndex == null) {
                    // Повз коробки: рух — це прокрутка сторінки, віддаємо її.
                    if ((c.position - down.position).getDistance() > slop) { handedOff = true; break }
                    continue
                }
                acc += c.positionChange()
                pos = c.position
                c.consume()
                if (!dragging && acc.getDistance() > slop) dragging = true
                if (dragging) {
                    val over = inTray(c.position)
                    if (over != overTray.value) { overTray.value = over; if (over) haptics.tick() }
                    if (!over) emit()
                }
            }
            twistAngle.floatValue = 0f
            twistIndex.intValue = -1
            val dropped = overTray.value
            overTray.value = false
            if (dragging && dropped && dragIndex != null) {
                // Відпустили над кошиком — коробку відкладено.
                park(dragIndex!!)
                lastTapAt = 0L
                return@awaitEachGesture
            }
            if (twoFingers || dragging) {
                // Звичайне перетягування (без повороту) — VM перевірить, чи там можна стояти.
                // Крутили двома пальцями — так само: не можна там — назад (як стояла до дотику, зокрема не повернута).
                val di = dragIndex ?: lastTarget
                val from = di?.let { before.getOrNull(it) }
                if (di != null && from != null) dragEnd(di, from)
                lastTapAt = 0L
                return@awaitEachGesture
            }
            if (index == null) {
                // Дотик по кошику — повернути коробку; повз коробки (не прокрутка) — зняти вибір.
                if (!handedOff) {
                    if (inTray(down.position)) {
                        haptics.tap()
                        if (down.position.x > size.width * trayShare) clearAll() else unpark()
                    } else {
                        select(null)
                    }
                }
                return@awaitEachGesture
            }
            // Дотик без руху: другий швидкий дотик по тій самій — повернути.
            val now = down.uptimeMillis
            if (now - lastTapAt < 320 && lastTapIndex == index) {
                rotate(index)
                lastTapAt = 0L
            } else {
                lastTapAt = now
                lastTapIndex = index
            }
        }
    }

    Canvas(
        modifier
            .fillMaxWidth()
            .aspectRatio(if (hasTray) PALLET_EDIT_ASPECT else PALLET_ASPECT)
            .onSizeChanged { scale.floatValue = it.width / (PALLET_L + 2f * MARGIN_MM); widthPx.floatValue = it.width.toFloat() }
            .then(gestures),
    ) {
        val s = size.width / (PALLET_L + 2f * MARGIN_MM)
        fun px(mm: Int): Float = (mm + MARGIN_MM) * s
        val line = if (thumbnail) 0.7f else 1f
        // Кольори — лише з палітри теми: дерево — тло сторінки, ледь зсунуте до кольору тексту (темне на темних темах,
        // світле на світлих), канти — колір тексту з прозорістю.
        val tone = Oled.palette

        // --- Кошик під палетою ---
        if (tray != null) {
            val top = (PALLET_W + 2 * MARGIN_MM) * s + 4.dp.toPx()
            val tl = Offset(px(-MARGIN_MM) + 6.dp.toPx(), top)
            val sz = Size(size.width * trayShare - 12.dp.toPx(), size.height - top - 4.dp.toPx())
            val hot = overTray.value
            // «Усе в кошик» — праворуч, окремою кнопкою.
            run {
                val ctl = Offset(size.width * trayShare, top)
                val csz = Size(size.width * (1 - trayShare) - 6.dp.toPx(), sz.height)
                val cInk = Oled.TextSecondary.copy(alpha = 0.85f)
                translate(ctl.x, ctl.y) {
                    drawRoundRect(Oled.Surface, Offset.Zero, csz, CornerRadius(12.dp.toPx()))
                    drawRoundRect(Oled.Glint, Offset.Zero, csz, CornerRadius(12.dp.toPx()), style = Stroke(1.dp.toPx()))
                }
                val cm = measurer.measure(clearLabel, trayStyle.copy(color = cInk), constraints = androidx.compose.ui.unit.Constraints(maxWidth = (csz.width - 16.dp.toPx()).toInt().coerceAtLeast(1)))
                drawText(cm, topLeft = Offset(ctl.x + (csz.width - cm.size.width) / 2, ctl.y + (csz.height - cm.size.height) / 2))
            }
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
            val ink = if (hot) Oled.TextPrimary else Oled.TextSecondary.copy(alpha = if (tray > 0) 0.9f else 0.5f)
            if (hot) drawRoundRect(tone.press, tl, sz, CornerRadius(12.dp.toPx()))
            drawRoundRect(ink, tl, sz, CornerRadius(12.dp.toPx()), style = Stroke(1.dp.toPx(), pathEffect = dash))
            val m = measurer.measure(trayLabel, trayStyle.copy(color = ink), constraints = androidx.compose.ui.unit.Constraints(maxWidth = (sz.width - 24.dp.toPx()).toInt().coerceAtLeast(1)))
            drawText(m, topLeft = Offset(tl.x + (sz.width - m.size.width) / 2, tl.y + (sz.height - m.size.height) / 2))
        }

        fun draw2d() {
            // Масштаб і кут палети: з «Довгим товаром» — віддалено, щоб було видно кінці коробок за палетою.
            val (sd, ox, oy) = flatView(size.width, reachX)
            fun X(mm: Float): Float = ox + mm * sd
            fun Y(mm: Float): Float = oy + mm * sd
            // --- Палета зверху, як справжня EUR (і як у 3D): у проміжках настилу видно поперечні дошки, а між ними —
            // нижні дошки. Знизу вгору: нижні (найтемніші), поперечні, настил (найсвітліший, з волокнами й цвяхами).
            val rows = floatArrayOf(0f, PALLET_W / 2f - 72.5f, PALLET_W - 100f)
            val rowW = floatArrayOf(100f, 145f, 100f)
            val cols = floatArrayOf(0f, PALLET_L / 2f - 72.5f, PALLET_L - 145f)
            fun part(x: Float, y: Float, w: Float, h: Float, depth: Int, seed: Int) {
                val tl = Offset(X(x), Y(y))
                val sz = Size(w * sd, h * sd)
                val fill = lerp(tone.page, tone.text, when (depth) { 0 -> 0.03f; 1 -> 0.06f; else -> 0.1f })
                if (depth == 2) {
                    drawRoundRect(Brush.verticalGradient(0f to lerp(tone.page, tone.text, 0.11f), 1f to lerp(tone.page, tone.text, 0.05f), startY = tl.y, endY = tl.y + sz.height), tl, sz, CornerRadius(2.dp.toPx()))
                } else {
                    drawRoundRect(fill, tl, sz, CornerRadius(2.dp.toPx()))
                }
                drawRoundRect(tone.text.copy(alpha = when (depth) { 0 -> 0.08f; 1 -> 0.13f; else -> 0.25f }), tl, sz, CornerRadius(2.dp.toPx()), style = Stroke(1.dp.toPx() * line))
            }
            for (i in 0..2) part(0f, rows[i], PALLET_L.toFloat(), rowW[i], 0, 210 + i)
            for (i in 0..2) part(cols[i], 0f, 145f, PALLET_W.toFloat(), 1, 220 + i)
            val gap = (PALLET_W - BOARDS.sum()) / (BOARDS.size - 1f)
            var y = 0f
            BOARDS.forEachIndexed { i, w ->
                part(0f, y, PALLET_L.toFloat(), w.toFloat(), 2, 200 + i)
                if (!thumbnail) {
                    // Волокна дерева — кілька ледь помітних рисок уздовж дошки.
                    val grain = tone.text.copy(alpha = 0.05f)
                    for (k in 1..2) {
                        val gy = Y(y + w * k / 3f)
                        val x0 = X(40f + 90f * ((i + k) % 3))
                        drawLine(grain, Offset(x0, gy), Offset(x0 + 380f * sd, gy + (k - 1.5f)), 1.dp.toPx())
                    }
                    // Цвяхи — там, де під настилом поперечні дошки.
                    val nail = tone.text.copy(alpha = 0.19f)
                    for (c in cols) for (k in listOf(0.3f, 0.7f)) {
                        drawCircle(nail, 1.4.dp.toPx(), Offset(X(c + 72.5f), Y(y + w * k)))
                    }
                }
                y += w + gap
            }

            // --- Межа звису (з «Довгим товаром» — по довжині до кінців коробок) ---
            val oxh = maxOf(overhang, reachX)
            if (oxh > 0) {
                val tl = Offset(X(-oxh.toFloat()), Y(-overhang.toFloat()))
                val sz = Size((PALLET_L + 2 * oxh) * sd, (PALLET_W + 2 * overhang) * sd)
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                drawRoundRect(Oled.TextSecondary.copy(alpha = 0.55f), tl, sz, CornerRadius(4.dp.toPx()), style = Stroke(1.dp.toPx() * line, pathEffect = dash))
            }

            // --- Коробки ---
            val b = box ?: return
            // Силует нижнього шару — пунктиром під коробками.
            if (ghost != null) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                val c = tone.text.copy(alpha = 0.42f)
                ghost.forEach { p ->
                    val tl = Offset(X(p.x.toFloat()) + 3f, Y(p.y.toFloat()) + 3f)
                    val sz = Size(p.sx(b) * sd - 6f, p.sy(b) * sd - 6f)
                    drawRoundRect(c.copy(alpha = c.alpha * 0.25f), tl, sz, CornerRadius(3.dp.toPx()))
                    drawRoundRect(c, tl, sz, CornerRadius(3.dp.toPx()), style = Stroke(1.2.dp.toPx(), pathEffect = dash))
                }
            }
            val bad = check?.bad.orEmpty()
            // Вибрана — останньою, поверх інших (видно, на що вона налазить).
            val order = layout.indices.sortedBy { if (it == selected) 1 else 0 }
            order.forEach { i ->
                val p = layout[i]
                val tl = Offset(X(p.x.toFloat()), Y(p.y.toFloat()))
                val inset = if (thumbnail) 0.5f else 1.2f
                val sz = Size(p.sx(b) * sd - 2 * inset, p.sy(b) * sd - 2 * inset)
                val at = tl + Offset(inset, inset)
                val isBad = i in bad
                val isSel = i == selected
                val angle = if (i == twistIndex.intValue) twistAngle.floatValue else 0f
                rotate(angle, pivot = at + Offset(sz.width / 2, sz.height / 2)) {
                    drawGlassBox(at, sz, isSel, isBad, line)
                    // Вибрана серед червоних — ще й яскравий світлий кант довкола: видно, яку тягнеш.
                    if (isSel && isBad) {
                        val g = 2.5.dp.toPx()
                        drawRoundRect(SelectedInk, at - Offset(g, g), Size(sz.width + 2 * g, sz.height + 2 * g), CornerRadius(6.dp.toPx()), style = Stroke(1.8.dp.toPx()))
                    }
                }
            }
        }

        // --- Збирання: одна сцена для всіх кутів (зверху — та сама 3D-сцена, лише камера згори). ---
        if (is3d && box != null) {
            val camera = editCamera(size.width, (PALLET_W + 2 * MARGIN_MM) * s, yaw, pitch, layerTop(layerNo, boxH ?: 1), reachX)
            clipRect(0f, 0f, size.width, (PALLET_W + 2 * MARGIN_MM) * s) {
                drawEditScene(camera, layout, ghost, box, boxH ?: 1, layerNo, check?.bad.orEmpty(), selected, overhang, twistIndex.intValue, twistAngle.floatValue, overX = maxOf(overhang, reachX))
            }
            return@Canvas
        }
        draw2d()
    }
}

/**
 * Вид зверху: масштаб (px на мм) і де на малюнку кут палети (x, y) для полотна шириною [width]. Висота області палети —
 * завжди як без виступу (поле [MARGIN_MM]); «Довгий товар» ([reachX] > 0) — поле по довжині ширше, палета менша й
 * посередині. [reachX] = 0 — точно як раніше: (mm + MARGIN_MM) × масштаб.
 */
private fun flatView(width: Float, reachX: Int): Triple<Float, Float, Float> {
    val base = width / (PALLET_L + 2f * MARGIN_MM)
    if (reachX <= 0) return Triple(base, MARGIN_MM * base, MARGIN_MM * base)
    val k = width / (PALLET_L + 2f * (MARGIN_MM + reachX))
    val areaH = (PALLET_W + 2f * MARGIN_MM) * base
    return Triple(k, (MARGIN_MM + reachX) * k, (areaH - PALLET_W * k) / 2f)
}

/**
 * Коробка — поверхнею й кантом теми (як кнопки): Midnight — чорне скло зі світлим кантом, Northern — молочне скло,
 * Noir / Ivory — емаль клавіші з металевим обідком. Вибрана — яскравіший кант теми; неправильна — червоний.
 */
private fun DrawScope.drawGlassBox(at: Offset, sz: Size, selected: Boolean, bad: Boolean, line: Float) {
    val r = CornerRadius(4.dp.toPx())
    val tone = Oled.palette
    translate(at.x, at.y) {
        drawRoundRect(tone.surface, Offset.Zero, sz, r)
        if (selected) drawRoundRect(Brush.radialGradient(listOf(tone.press.copy(alpha = (tone.press.alpha * 2f).coerceAtMost(1f)), Color.Transparent), center = Offset(sz.width / 2, sz.height / 2), radius = maxOf(sz.width, sz.height) / 1.4f), Offset.Zero, sz, r)
        if (bad) drawRoundRect(Oled.Danger.copy(alpha = 0.16f), Offset.Zero, sz, r)
        val edge: Brush = when {
            bad -> androidx.compose.ui.graphics.SolidColor(Oled.Danger)
            selected -> if (tone.light || tone.feel == com.blacklaunch.intrivo.ui.theme.Feel.KEY) tone.glintBright else androidx.compose.ui.graphics.SolidColor(tone.selectedInk)
            else -> tone.glint
        }
        drawRoundRect(edge, Offset.Zero, sz, r, style = Stroke((if (selected || bad) 1.6.dp.toPx() else 1.dp.toPx()) * line))
    }
}
