package com.blacklaunch.intrivo.intake.ui

import com.blacklaunch.intrivo.ui.*
import com.blacklaunch.intrivo.ui.theme.*

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.blacklaunch.intrivo.intake.pack.BoxSize
import com.blacklaunch.intrivo.intake.pack.PALLET_HEIGHT_MM
import com.blacklaunch.intrivo.intake.pack.PALLET_L
import com.blacklaunch.intrivo.intake.pack.PALLET_W
import com.blacklaunch.intrivo.intake.pack.Placed
import com.blacklaunch.intrivo.intake.pack.sx
import com.blacklaunch.intrivo.intake.pack.sy
import com.blacklaunch.intrivo.ui.theme.Oled
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Початковий вигляд — класичний «три чверті»: довгий бік зліва, видно верх. */
private const val DEFAULT_YAW = 38f
private const val DEFAULT_PITCH = 30f

/** Швидкість обертання: градусів на піксель руху пальця (повільно, щоб точно керувати). */
private const val YAW_PER_PX = 0.18f
private const val PITCH_PER_PX = 0.14f

/** Товщина прокладки на малюнку (мм; справжня тонша — так її видно). */
private const val SHEET_MM = 12
private const val SHEET_LAYER = -2

/** Коробка в просторі (мм): від (x0, y0, z0) до (x1, y1, z1); [layer] — номер шару. */
internal class Cuboid(val x0: Float, val y0: Float, val z0: Float, val x1: Float, val y1: Float, val z1: Float, val layer: Int)

/**
 * Палета EUR 1200 × 800 × 150 з деталей, як справжня: 3 нижні дошки (уздовж), 9 шашок, 3 поперечні дошки і
 * 5 дощок настилу зверху з проміжками. Шар −1 — «це палета».
 */
private val PALLET_PARTS: List<Cuboid> = buildList {
    val l = PALLET_L.toFloat()
    val w = PALLET_W.toFloat()
    // Висоти (разом 150 мм): низ 0–22, шашки 22–100, поперечні 100–122, настил 122–150.
    // Нижні дошки — уздовж, під рядами шашок.
    val rows = floatArrayOf(0f, w / 2 - 72.5f, w - 100f)
    val rowW = floatArrayOf(100f, 145f, 100f)
    for (i in 0..2) add(Cuboid(0f, rows[i], 0f, l, rows[i] + rowW[i], 22f, -1))
    // Шашки: 3 × 3.
    val cols = floatArrayOf(0f, l / 2 - 72.5f, l - 145f)
    for (c in cols) for (i in 0..2) add(Cuboid(c, rows[i], 22f, c + 145f, rows[i] + rowW[i], 100f, -1))
    // Поперечні дошки — над шашками, на всю ширину.
    for (c in cols) add(Cuboid(c, 0f, 100f, c + 145f, w, 122f, -1))
    // Настил: 5 дощок уздовж (145, 100, 145, 100, 145) з рівними проміжками.
    val boards = floatArrayOf(145f, 100f, 145f, 100f, 145f)
    val gap = (w - boards.sum()) / (boards.size - 1)
    var y = 0f
    for (b in boards) { add(Cuboid(0f, y, 122f, l, y + b, PALLET_HEIGHT_MM.toFloat(), -1)); y += b + gap }
}

/** Пунктирний каркас межі висоти над палетою. */
private fun DrawScope.drawLimitFrame(cam: Camera, top: Float) {
    val l = PALLET_L.toFloat()
    val w = PALLET_W.toFloat()
    val z0 = PALLET_HEIGHT_MM.toFloat()
    val c = Oled.TextPrimary.copy(alpha = 0.2f)
    val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx()))
    val pts = listOf(0f to 0f, l to 0f, l to w, 0f to w)
    for (i in 0..3) {
        val (x, y) = pts[i]
        val (x2, y2) = pts[(i + 1) % 4]
        drawLine(c, cam.project(x, y, top), cam.project(x2, y2, top), 1.dp.toPx(), pathEffect = dash)
        drawLine(c, cam.project(x, y, z0), cam.project(x, y, top), 1.dp.toPx(), pathEffect = dash)
    }
}

/** Грані коробки: індекси вершин (проти годинникової, якщо дивитись ззовні) і нормаль. */
private val FACES = listOf(
    intArrayOf(4, 5, 6, 7) to floatArrayOf(0f, 0f, 1f), // верх
    intArrayOf(0, 1, 5, 4) to floatArrayOf(0f, -1f, 0f), // перед (y0)
    intArrayOf(2, 3, 7, 6) to floatArrayOf(0f, 1f, 0f), // зад (y1)
    intArrayOf(0, 3, 7, 4) to floatArrayOf(-1f, 0f, 0f), // ліво (x0)
    intArrayOf(1, 2, 6, 5) to floatArrayOf(1f, 0f, 0f), // право (x1)
    intArrayOf(0, 1, 2, 3) to floatArrayOf(0f, 0f, -1f), // низ
)

/**
 * Уся палета в об'ємі: дерев'яна основа (15 см) і всі шари коробок. Лише перегляд: тягни пальцем — крутити навколо
 * й нахиляти, подвійний дотик — як було. Повних шарів [layers]; якщо [extra] > 0 — ще неповний шар з перших [extra]
 * коробок розкладки. Кольори — з токенів теми.
 */
@Composable
fun Pallet3D(
    layout: List<Placed>,
    box: BoxSize?,
    boxH: Int?,
    layers: Int,
    extra: Int,
    modifier: Modifier = Modifier,
    layout2: List<Placed>? = null,
    /** Підсвітити шари: 0 — непарні (шар 1), 1 — парні (шар 2); інші тьмяніші. null — усі однаково. */
    highlight: Int? = null,
    aspect: Float = PALLET_ASPECT,
    /** Ліміт висоти (мм, разом з палетою): від нього масштаб — палета не «дихає», коли міняються коробки. */
    heightLimit: Int = 1800,
    /** Прокладки: номери шарів, під якими лежить лист (шари без перев'язки). Порожньо — без прокладок. */
    sheets: List<Int> = emptyList(),
    /** Хто крутить: джойстик у куті (типово, див. [Turn]) чи палець по малюнку. */
    joystick: Boolean = Turn.joystick,
    /** «Довгий товар»: на скільки кінці коробок виступають по довжині (мм з кожного боку) — кадр ширший; 0 — як завжди. */
    reachX: Int = 0,
) {
    val yaw = remember { mutableFloatStateOf(DEFAULT_YAW) }
    val pitch = remember { mutableFloatStateOf(DEFAULT_PITCH) }
    val haptics = LocalHaptics.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val table = remember { Turntable(scope, { yaw.floatValue to pitch.floatValue }, { y, p -> yaw.floatValue = y; pitch.floatValue = p }, FULL_PITCH_MIN, FULL_PITCH_STOPS) }
    fun home() = table.home(DEFAULT_YAW, DEFAULT_PITCH)
    val cuboids = remember(layout, layout2, box, boxH, layers, extra, sheets) {
        val out = ArrayList<Cuboid>()
        if (box != null && boxH != null && boxH > 0) {
            fun base(k: Int) = (PALLET_HEIGHT_MM + k * boxH + SHEET_MM * sheets.count { it in 1..k }).toFloat()
            // Прокладка — тонкий лист на весь шар під ним (видно, де її класти).
            if (layout.isNotEmpty()) for (s in sheets) if (s in 1 until layers + (if (extra > 0) 1 else 0)) {
                val x0 = layout.minOf { it.x }.toFloat(); val x1 = layout.maxOf { it.x + it.sx(box) }.toFloat()
                val y0 = (PALLET_W - layout.maxOf { it.y + it.sy(box) }).toFloat(); val y1 = (PALLET_W - layout.minOf { it.y }).toFloat()
                val z = base(s) - SHEET_MM
                out += Cuboid(x0, y0, z, x1, y1, z + SHEET_MM, SHEET_LAYER)
            }
            fun layer(k: Int, list: List<Placed>) {
                val z0 = base(k)
                // y дзеркально: у виді зверху (2D) y іде вниз екрана, а в просторі з віссю z угору — від глядача;
                // так 3D і вид зверху показують ту саму розкладку, а не її дзеркало.
                list.forEach { p -> out += Cuboid(p.x.toFloat(), (PALLET_W - p.y - p.sy(box)).toFloat(), z0, (p.x + p.sx(box)).toFloat(), (PALLET_W - p.y).toFloat(), z0 + boxH, k) }
            }
            // Шари чергуються: непарні — перший шар, парні — другий (якщо він свій).
            fun of(k: Int) = if (k % 2 == 1 && layout2 != null) layout2 else layout
            for (k in 0 until layers) layer(k, of(k))
            if (extra > 0) layer(layers, of(layers).take(extra))
        }
        out
    }
    androidx.compose.foundation.layout.Box(modifier.fillMaxWidth()) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .then(
                if (joystick) Modifier else Modifier.pointerInput(Unit) {
                    // «Береш і крутиш»: палець управо — передній бік їде вправо; униз — палета нахиляється до тебе
                    // (видно більше верху).
                    detectDragGestures { change, drag ->
                        change.consume()
                        yaw.floatValue = (yaw.floatValue + drag.x * YAW_PER_PX) % 360f
                        pitch.floatValue = (pitch.floatValue + drag.y * PITCH_PER_PX).coerceIn(FULL_PITCH_MIN, 90f)
                    }
                },
            )
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    haptics.tap()
                    home()
                })
            },
    ) {
        val top = cuboids.maxOfOrNull { it.z1 } ?: PALLET_HEIGHT_MM.toFloat()
        // Масштаб і положення — від ліміту висоти (не від коробок): палета стоїть на місці й одного розміру,
        // хоч би якою була висота стосу.
        val total = maxOf(top, heightLimit.toFloat(), PALLET_HEIGHT_MM + 400f)
        val cx = PALLET_L / 2f
        val cy = PALLET_W / 2f
        val cz = total / 2f
        // «Довгий товар» — кінці за палетою теж мають влізти в кадр.
        val hx = cx + maxOf(0, reachX)
        val radius = sqrt(hx * hx + cy * cy + cz * cz)
        val scale = minOf(size.width, size.height) / (2f * radius) * 0.98f
        val th = Math.toRadians(yaw.floatValue.toDouble())
        val ph = Math.toRadians(pitch.floatValue.toDouble())
        val ct = cos(th).toFloat()
        val st = sin(th).toFloat()
        val cp = cos(ph).toFloat()
        val sp = sin(ph).toFloat()
        // Масштаб — сталий (палета не «дихає», поки крутиш), а положення — за справжніми межами зображення:
        // палета завжди рівно посередині вікна, і зверху, і знизу.
        // Легка перспектива (камера на відстані ~3,2 радіуса): дальнє трохи менше — як бачить око.
        val dist = radius * 3.2f
        // Центр кадру — сталий центр обʼєму палети (не рамка зображення, яка на кутах стрибає): крутиться рівно,
        // як на подіумі.
        val probe = Camera(ct, st, cp, sp, cx, cy, cz, scale, Offset.Zero, dist)
        val c0 = probe.project(cx, cy, cz)
        val mid = Offset(size.width / 2f - c0.x, size.height / 2f - c0.y)
        val camera = Camera(ct, st, cp, sp, cx, cy, cz, scale, mid, dist)
        // Межа висоти — ледь помітний пунктирний «каркас»: видно, скільки ще місця вгорі.
        drawLimitFrame(camera, heightLimit.toFloat())
        // Палета з деталей (як справжня EUR) і коробки — разом, у точному порядку (що за чим стоїть, див. drawOrder).
        val all = PALLET_PARTS + cuboids
        val thin = cuboids.size > 600
        drawOrder(all, camera).forEach {
            val c = all[it]
            if (c.layer == SHEET_LAYER) drawCuboid(camera, c, pallet = false, sheet = true)
            else if (c.layer < 0) drawCuboid(camera, c, pallet = true)
            else {
                val dim = highlight != null && c.layer % 2 != highlight
                drawCuboid(camera, c, pallet = false, thin = thin, dim = dim, glass = !dim)
            }
        }
    }
    // Джойстик у куті: палець по малюнку більше нічого не крутить — сторінка гортається, як усюди.
    if (joystick) {
        Joystick(
            androidx.compose.ui.res.stringResource(com.blacklaunch.intrivo.R.string.ik_joystick_desc),
            onTurn = { dy, dpi -> table.turn(dy, dpi) },
            onTap = { home() },
            onRelease = { vy, vp -> table.release(vy, vp) },
            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(8.dp),
            size = 84.dp,
        )
    }
    }
}

/** Наскільки темніють боки коробки в тіні (від освітлення грані). */
private const val GLASS_SHADE = 0.55f

/** Найнижчий нахил у перегляді всієї палети (градусів; 90 — зверху). */
private const val FULL_PITCH_MIN = 0f
/** Зручні нахили, до яких докручується перегляд: збоку, трохи згори, навскіс, зверху. */
private val FULL_PITCH_STOPS = floatArrayOf(0f, 20f, 40f, 65f, 90f)

/** Плавно (≈ пів секунди, мʼяко) повернути камеру з ([fromYaw], [fromPitch]) до цілі — коротшим шляхом. */
internal suspend fun glide(
    fromYaw: Float, fromPitch: Float, toYaw: Float, toPitch: Float,
    ms: Int = 520, easing: androidx.compose.animation.core.Easing = androidx.compose.animation.core.FastOutSlowInEasing,
    set: (Float, Float) -> Unit,
) {
    val dy = ((toYaw - fromYaw) % 360f + 540f) % 360f - 180f
    androidx.compose.animation.core.animate(0f, 1f, animationSpec = androidx.compose.animation.core.tween(ms, easing = easing)) { t, _ ->
        set(fromYaw + dy * t, fromPitch + (toPitch - fromPitch) * t)
    }
}

/**
 * Куди докрутити, коли відпустили джойстик: туди, куди палета й так їхала (з запасом за швидкістю), — до найближчого
 * зручного кута: поворот кратний 45° (рівно довгим чи коротким боком до тебе або рівно на ріг; зверху — кратний 90°),
 * нахил — до найближчого з [pitchStops]. Без кривих зупинок і погойдувань.
 */
internal fun snapView(yaw: Float, pitch: Float, vYaw: Float, vPitch: Float, pitchStops: FloatArray): Pair<Float, Float> {
    val py = yaw + vYaw * SNAP_AHEAD_S
    val pp = pitch + vPitch * SNAP_AHEAD_S
    val tp = pitchStops.minBy { kotlin.math.abs(it - pp) }
    val step = if (tp >= 89f) 90f else 45f
    val ty = kotlin.math.round(py / step) * step
    return ty to tp
}

/** На скільки секунд уперед «докочується» палета від швидкості, коли відпустили ручку. */
private const val SNAP_AHEAD_S = 0.25f

/** Обертання камери: джойстик крутить, відпустив — плавно докручує до зручного кута; дотик — додому. */
internal class Turntable(
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val get: () -> Pair<Float, Float>,
    private val set: (Float, Float) -> Unit,
    private val minPitch: Float,
    private val pitchStops: FloatArray,
) {
    private var job: kotlinx.coroutines.Job? = null

    fun turn(dYaw: Float, dPitch: Float) {
        job?.cancel(); job = null
        val (y, p) = get()
        set(((y + dYaw) % 360f + 360f) % 360f, (p + dPitch).coerceIn(minPitch, 90f))
    }

    fun release(vYaw: Float, vPitch: Float) {
        val (y, p) = get()
        val (ty, tp) = snapView(y, p, vYaw, vPitch, pitchStops)
        go(ty, tp, 460, androidx.compose.animation.core.LinearOutSlowInEasing)
    }

    fun home(yaw: Float, pitch: Float) = go(yaw, pitch, 520, androidx.compose.animation.core.FastOutSlowInEasing)

    private fun go(ty: Float, tp: Float, ms: Int, easing: androidx.compose.animation.core.Easing) {
        job?.cancel()
        val (y, p) = get()
        job = scope.launch { glide(y, p, ty, tp.coerceIn(minPitch, 90f), ms, easing) { a, b -> set(a, b) } }
    }
}

/** Як крутити палету в перегляді: джойстиком (типово) чи пальцем по малюнку — у Налаштуваннях. */
object Turn {
    var joystick by androidx.compose.runtime.mutableStateOf(true)
}

/** Камера: поворот навколо вертикалі ([ct], [st]), нахил ([cp], [sp]) і легка перспектива з відстані [dist]. */
internal class Camera(
    val ct: Float, val st: Float, val cp: Float, val sp: Float,
    val cx: Float, val cy: Float, val cz: Float,
    val scale: Float, val mid: Offset, val dist: Float,
) {
    fun project(x: Float, y: Float, z: Float): Offset {
        val dx = x - cx
        val dy = y - cy
        val dz = z - cz
        val x1 = dx * ct - dy * st
        val y1 = dx * st + dy * ct
        val up = dz * cp + y1 * sp
        val depth = y1 * cp - dz * sp
        val f = dist / (dist + depth)
        return Offset(mid.x + x1 * scale * f, mid.y - up * scale * f)
    }

    /**
     * Зворотне до [project]: де на горизонтальній площині висоти [z] (мм) точка екрана [p]. null — площина з цього
     * боку не видна (дивимось збоку надто низько).
     */
    fun unproject(p: Offset, z: Float): Offset? {
        val u = (p.x - mid.x) / scale
        val v = -(p.y - mid.y) / scale
        val dz = z - cz
        val den = v * cp - dist * sp
        if (kotlin.math.abs(den) < 1e-3f) return null
        val y1 = (dist * dz * cp + v * dz * sp - v * dist) / den
        val f = dist / (dist + y1 * cp - dz * sp)
        if (f <= 0f) return null
        val x1 = u / f
        val dx = x1 * ct + y1 * st
        val dy = -x1 * st + y1 * ct
        return Offset(cx + dx, cy + dy)
    }

    /** Глибина точки: більше — далі від глядача. */
    fun depth(x: Float, y: Float, z: Float): Float = ((x - cx) * st + (y - cy) * ct) * cp - (z - cz) * sp

    /** Де глядач у світових координатах (мм). */
    val viewer: FloatArray = floatArrayOf(cx - st * cp * dist, cy - ct * cp * dist, cz + sp * dist)

    /** Чи видно грань: глядач з того боку площини грані, куди дивиться нормаль ([axis] 0/1/2, [sign] ±1). */
    fun sees(axis: Int, plane: Float, sign: Float): Boolean = (viewer[axis] - plane) * sign > 0f

    /** Наскільки грань освітлена (світло зверху-зліва-спереду), 0…1. */
    fun light(nx: Float, ny: Float, nz: Float): Float {
        val n1x = nx * ct - ny * st
        return (0.55f + 0.45f * nz + 0.18f * -n1x).coerceIn(0f, 1f)
    }
}

private fun DrawScope.drawCuboid(
    cam: Camera, c: Cuboid, pallet: Boolean, thin: Boolean = false, dim: Boolean = false, sheet: Boolean = false,
    bad: Boolean = false, chosen: Boolean = false, glass: Boolean = false,
    /** Поворот коробки навколо вертикалі через її центр, градуси (поки крутять двома пальцями). */
    turn: Float = 0f,
    /** Заокруглення кутів граней, px (коробки збирання — як кнопки теми). */
    round: Float = 0f,
) {
    // Вершини у світі (мм): за потреби повернуті навколо центру коробки.
    val wx = FloatArray(8); val wy = FloatArray(8); val wz = FloatArray(8)
    val mx = (c.x0 + c.x1) / 2f; val my = (c.y0 + c.y1) / 2f
    val tr = Math.toRadians(turn.toDouble()); val tc = cos(tr).toFloat(); val ts = sin(tr).toFloat()
    for (i in 0 until 8) {
        val x = if (i == 0 || i == 3 || i == 4 || i == 7) c.x0 else c.x1
        val y = if (i == 0 || i == 1 || i == 4 || i == 5) c.y0 else c.y1
        wx[i] = if (turn == 0f) x else mx + (x - mx) * tc - (y - my) * ts
        wy[i] = if (turn == 0f) y else my + (x - mx) * ts + (y - my) * tc
        wz[i] = if (i < 4) c.z0 else c.z1
    }
    val v = Array(8) { cam.project(wx[it], wy[it], wz[it]) }
    val stroke = Stroke((if (thin) 0.5f else if (pallet) 1f else if (glass) 1f else 0.9f).dp.toPx())
    val eye = cam.viewer
    for ((idx, n0) in FACES) {
        val nx = if (turn == 0f) n0[0] else n0[0] * tc - n0[1] * ts
        val ny = if (turn == 0f) n0[1] else n0[0] * ts + n0[1] * tc
        val nz = n0[2]
        // Видимість — за положенням глядача (з перспективою): з якого боку площини грані він.
        val k = idx[0]
        if ((eye[0] - wx[k]) * nx + (eye[1] - wy[k]) * ny + (eye[2] - wz[k]) * nz <= 0f) continue
        val pts = List(4) { v[idx[it]] }
        val path = if (round > 0f) roundedPath(pts, round) else Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (j in 1..3) lineTo(pts[j].x, pts[j].y)
            close()
        }
        val l = cam.light(nx, ny, nz)
        // Кольори — з палітри теми: грань — тло сторінки, зсунуте до кольору тексту (освітлена — більше, на світлих
        // темах — навпаки, тінь темніша); коробки — ще й з відтінком канту теми (латунь, крижана блакить).
        val tone = Oled.palette
        val lit = if (tone.light) 1f - l else l
        // Коробка збирання — з того самого матеріалу, що кнопки теми (поверхня й кант): верх — як плитка, боки — та
        // сама поверхня, лише в тіні. Вид зверху — це просто 3D зверху, тож між 2D і 3D нічого не перемальовується.
        if (glass) {
            val b = path.getBounds()
            val top = nz > 0f
            inset(b.left, b.top, size.width - b.right, size.height - b.bottom) {
                val local = Path().apply { addPath(path, Offset(-b.left, -b.top)) }
                drawPath(local, tone.surface)
                if (!top) drawPath(local, (if (tone.light) tone.text else tone.page).copy(alpha = (1f - l) * GLASS_SHADE))
                if (chosen) drawPath(local, Brush.radialGradient(listOf(tone.press.copy(alpha = (tone.press.alpha * 2f).coerceAtMost(1f)), Color.Transparent), center = Offset(size.width / 2, size.height / 2), radius = maxOf(size.width, size.height) / 1.4f))
                if (bad) drawPath(local, Oled.Danger.copy(alpha = 0.16f))
                val edge: Brush = when {
                    bad -> SolidColor(Oled.Danger)
                    chosen -> if (tone.light || tone.feel == com.blacklaunch.intrivo.ui.theme.Feel.KEY) tone.glintBright else SolidColor(tone.selectedInk)
                    else -> tone.glint
                }
                drawPath(local, edge, style = if (bad || chosen) Stroke(1.6.dp.toPx()) else stroke)
            }
            continue
        }
        val fill = when {
            // Прокладка — кольору канту теми (латунь, блакить), щоб її було видно між шарами.
            sheet -> lerp(tone.page, tone.accent, 0.55f + 0.25f * lit)
            bad -> lerp(lerp(tone.page, Oled.Danger, 0.35f), tone.text, 0.05f + 0.1f * lit)
            chosen -> lerp(lerp(tone.page, tone.accent, 0.35f), tone.text, 0.08f + 0.18f * lit)
            pallet -> lerp(tone.page, tone.text, 0.05f + 0.07f * lit)
            dim -> lerp(tone.page, tone.text, 0.03f + 0.06f * lit)
            else -> lerp(lerp(tone.page, tone.accent, 0.08f), tone.text, 0.06f + 0.16f * lit)
        }
        drawPath(path, fill)
        val edge = when {
            bad -> Oled.Danger
            chosen -> tone.accent
            else -> tone.text.copy(alpha = if (pallet) 0.25f else if (dim) 0.15f else 0.4f)
        }
        drawPath(path, edge, style = if (bad || chosen) Stroke(1.6.dp.toPx()) else stroke)
    }
}

/** Чотирикутник із заокругленими кутами (радіус [r] px, не більше половини сторони) — як плитка, під будь-яким кутом. */
private fun roundedPath(p: List<Offset>, r: Float): Path = Path().apply {
    val n = p.size
    for (i in 0 until n) {
        val cur = p[i]; val prev = p[(i + n - 1) % n]; val next = p[(i + 1) % n]
        val d1 = (prev - cur).getDistance(); val d2 = (next - cur).getDistance()
        val rr = minOf(r, d1 / 2f, d2 / 2f)
        val a = if (d1 > 0f) cur + (prev - cur) * (rr / d1) else cur
        val b = if (d2 > 0f) cur + (next - cur) * (rr / d2) else cur
        if (i == 0) moveTo(a.x, a.y) else lineTo(a.x, a.y)
        // Квадратична дуга через кут — як кубічна (контрольні точки на 2/3 до кута).
        val c1 = a + (cur - a) * (2f / 3f); val c2 = b + (cur - b) * (2f / 3f)
        cubicTo(c1.x, c1.y, c2.x, c2.y, b.x, b.y)
    }
    close()
}

/**
 * Порядок малювання коробок (індекси): спершу ті, що позаду. Для двох коробок, що на екрані перекриваються, беремо
 * вісь, уздовж якої вони розділені (коробки не перетинаються, тож така є): та, що з дальнього від глядача боку
 * площини розділу, закрити іншу не може — її малюємо раніше. Далі — топологічне сортування (за рівності — за глибиною).
 */
private fun drawOrder(c: List<Cuboid>, cam: Camera): IntArray {
    val n = c.size
    if (n == 0) return IntArray(0)
    val view = cam.viewer
    // Рамки на екрані — перевіряти лише пари, що можуть перекриватися.
    val minX = FloatArray(n); val maxX = FloatArray(n); val minY = FloatArray(n); val maxY = FloatArray(n)
    val depth = FloatArray(n)
    for (i in 0 until n) {
        val b = c[i]
        var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (k in 0 until 8) {
            val p = cam.project(if (k and 1 == 0) b.x0 else b.x1, if (k and 2 == 0) b.y0 else b.y1, if (k and 4 == 0) b.z0 else b.z1)
            if (p.x < x0) x0 = p.x
            if (p.x > x1) x1 = p.x
            if (p.y < y0) y0 = p.y
            if (p.y > y1) y1 = p.y
        }
        minX[i] = x0; maxX[i] = x1; minY[i] = y0; maxY[i] = y1
        depth[i] = cam.depth((b.x0 + b.x1) / 2f, (b.y0 + b.y1) / 2f, (b.z0 + b.z1) / 2f)
    }
    val eps = 0.5f
    val after = Array(n) { ArrayList<Int>(4) }
    val incoming = IntArray(n)
    fun edge(first: Int, second: Int) { after[first] += second; incoming[second]++ }
    for (i in 0 until n) for (j in i + 1 until n) {
        if (maxX[i] <= minX[j] + 0.5f || maxX[j] <= minX[i] + 0.5f || maxY[i] <= minY[j] + 0.5f || maxY[j] <= minY[i] + 0.5f) continue
        val a = c[i]; val b = c[j]
        // Вісь розділу і з якого боку глядач.
        val rel = when {
            // Площина розділу і з якого боку від неї глядач: та коробка, що з дальнього боку, — раніше.
            a.z1 <= b.z0 + eps -> if (view[2] > a.z1) 1 else -1
            b.z1 <= a.z0 + eps -> if (view[2] > b.z1) -1 else 1
            a.x1 <= b.x0 + eps -> if (view[0] > a.x1) 1 else -1
            b.x1 <= a.x0 + eps -> if (view[0] > b.x1) -1 else 1
            a.y1 <= b.y0 + eps -> if (view[1] > a.y1) 1 else -1
            b.y1 <= a.y0 + eps -> if (view[1] > b.y1) -1 else 1
            else -> if (depth[i] >= depth[j]) 1 else -1
        }
        if (rel > 0) edge(i, j) else edge(j, i)
    }
    // Kahn: серед готових — найдальша першою; якщо раптом цикл — беремо найдальшу з решти.
    val done = BooleanArray(n)
    val ready = java.util.PriorityQueue<Int>(compareByDescending { depth[it] })
    for (i in 0 until n) if (incoming[i] == 0) ready += i
    val out = IntArray(n)
    var k = 0
    while (k < n) {
        val next = ready.poll() ?: (0 until n).filter { !done[it] }.maxBy { depth[it] }
        if (done[next]) continue
        done[next] = true
        out[k++] = next
        for (m in after[next]) if (--incoming[m] == 0 && !done[m]) ready += m
    }
    return out
}


/** Скільки «повітря» над палетою в кадрі збирання (мм): щоб кадр не «дихав», коли міняються коробки. */
private const val EDIT_SPACE_MM = 700f

/**
 * Камера для збирання шару в 3D (вид зверху — [pitch] 90°, [yaw] 0° — збігається з виглядом зверху в 2D). Кадр
 * [w] × [h] пікселів; масштаб сталий — палета не змінює розміру, поки крутиш.
 */
internal fun editCamera(w: Float, h: Float, yaw: Float, pitch: Float, zTop: Float = PALLET_HEIGHT_MM + 500f, reachX: Int = 0): Camera {
    val total = PALLET_HEIGHT_MM + EDIT_SPACE_MM
    val cx = PALLET_L / 2f
    val cy = PALLET_W / 2f
    val cz = total / 2f
    val radius = sqrt(cx * cx + cy * cy + cz * cz)
    val t = editBlend(yaw, pitch)
    // Перспектива — лише коли нахилили: зверху камера «нескінченно далеко», тож верх шару й настил одного масштабу,
    // як на кресленні (вид зверху = 2D). Нахиляєш — камера плавно підходить до звичайної відстані.
    val dist = radius * 6f / maxOf(t, 0.02f)
    val th = Math.toRadians(yaw.toDouble())
    val ph = Math.toRadians(pitch.toDouble())
    val ct = cos(th).toFloat(); val st = sin(th).toFloat(); val cp = cos(ph).toFloat(); val sp = sin(ph).toFloat()
    // Центр — сталий (центр палети), по висоті — від настилу (зверху, як у 2D) до середини шару, плавно.
    val deck = PALLET_HEIGHT_MM.toFloat()
    val cz2 = deck + ((PALLET_HEIGHT_MM + zTop) / 2f - deck) * t
    // Масштаб — скільки треба саме для цього нахилу (неперервно, без стрибків): зверху палета на всю ширину, нахиляєш —
    // плавно віддаляється, щоб влізла висота. Поворот навколо не змінює масштабу (беремо найгірший поворот), а біля
    // виду зверху — лише поточний, щоб 2D було на всю ширину.
    val here = editFit(w, h, zTop, dist, cx, cy, cz, cz2, yaw, pitch, reachX)
    var worst = here
    var k = 0f
    while (k < 360f) { worst = minOf(worst, editFit(w, h, zTop, dist, cx, cy, cz, cz2, k, pitch, reachX)); k += 15f }
    val fit = here + (worst - here) * t
    val probe = Camera(ct, st, cp, sp, cx, cy, cz, fit, Offset.Zero, dist)
    val c = probe.project(cx, cy, cz2)
    return Camera(ct, st, cp, sp, cx, cy, cz, fit, Offset(w / 2f - c.x, h / 2f - c.y), dist)
}

/** Наскільки камера вже відійшла від виду зверху: 0 — зверху (як 2D), 1 — повністю 3D (плавно, smoothstep). */
internal fun editBlend(yaw: Float, pitch: Float): Float {
    val off = maxOf((90f - pitch) / EDIT_BLEND_PITCH, editYawOff(yaw) / EDIT_BLEND_YAW).coerceIn(0f, 1f)
    return off * off * (3f - 2f * off)
}

/** На скільки градусів [yaw] від 0 (у будь-який бік). */
private fun editYawOff(yaw: Float): Float { val y = ((yaw % 360f) + 360f) % 360f; return minOf(y, 360f - y) }

/** Поля навколо палети у виді зверху, мм — як у [PalletView]. */
internal const val EDIT_MARGIN_MM = 70f
/** За скільки градусів від виду зверху масштаб повністю переходить у 3D. */
private const val EDIT_BLEND_PITCH = 30f
private const val EDIT_BLEND_YAW = 45f

/** Найбільший масштаб, за якого палета з полями й шар до [zTop] уміщаються в [w] × [h] під цим кутом (центр — [cz2]). */
private fun editFit(w: Float, h: Float, zTop: Float, dist: Float, cx: Float, cy: Float, cz: Float, cz2: Float, yaw: Float, pitch: Float, reachX: Int = 0): Float {
    val th = Math.toRadians(yaw.toDouble()); val ph = Math.toRadians(pitch.toDouble())
    val cam = Camera(cos(th).toFloat(), sin(th).toFloat(), cos(ph).toFloat(), sin(ph).toFloat(), cx, cy, cz, 1f, Offset.Zero, dist)
    val c = cam.project(cx, cy, cz2)
    val m = EDIT_MARGIN_MM
    // «Довгий товар» — по довжині ще й кінці коробок за палетою.
    val mx = m + maxOf(0, reachX)
    var halfW = 1f; var halfH = 1f
    for (i in 0 until 8) {
        val p = cam.project(if (i and 1 == 0) -mx else PALLET_L + mx, if (i and 2 == 0) -m else PALLET_W + m, if (i and 4 == 0) 0f else zTop)
        halfW = maxOf(halfW, kotlin.math.abs(p.x - c.x)); halfH = maxOf(halfH, kotlin.math.abs(p.y - c.y))
    }
    return minOf(w / 2f / halfW, h / 2f / halfH)
}

/** Висота верху шару [layer] (0 — перший), мм від підлоги. */
internal fun layerTop(layer: Int, boxH: Int): Float = (PALLET_HEIGHT_MM + (layer + 1) * boxH).toFloat()

/** Палета й шар у 3D для збирання: [under] — шар нижче (тьмяно), [layer] — номер шару, який збираєш. */
internal fun DrawScope.drawEditScene(
    cam: Camera,
    layout: List<Placed>,
    under: List<Placed>?,
    box: BoxSize,
    boxH: Int,
    layer: Int,
    bad: Set<Int>,
    selected: Int?,
    /** Межа звису (мм за край палети), пунктиром на рівні настилу; 0 — не малювати. */
    overhang: Int = 0,
    /** Яку коробку зараз крутять двома пальцями і на скільки градусів (за екраном, як у 2D). */
    twistIndex: Int = -1,
    twistAngle: Float = 0f,
    /** Межа звису по довжині палети («Довгий товар» — до кінців коробок); типово — як [overhang]. */
    overX: Int = overhang,
) {
    // Проміжок між сусідніми коробками — ледь помітний, як шви між плитками (≈1 px з кожного боку).
    val seam = 1.2f / cam.scale
    val round = 4.dp.toPx()
    val boxes = ArrayList<Cuboid>()
    val flags = ArrayList<Int>() // 0 — звичайна, 1 — тьмяна (шар нижче), 2 — погана, 3 — вибрана
    fun add(list: List<Placed>, k: Int, flag: (Int) -> Int) {
        val z0 = (PALLET_HEIGHT_MM + k * boxH).toFloat()
        list.forEachIndexed { i, p ->
            boxes += Cuboid(p.x + seam, PALLET_W - p.y - p.sy(box) + seam, z0, p.x + p.sx(box) - seam, PALLET_W - p.y - seam, z0 + boxH, k)
            flags += flag(i)
        }
    }
    if (under != null && layer > 0) add(under, layer - 1) { 1 }
    add(layout, layer) { i -> when (i) { in bad -> 2; selected -> 3; else -> 0 } }
    val all = PALLET_PARTS + boxes
    // Вибрана — у звичайному порядку (що ближче, те зверху), лише інакше підсвічена: інші коробки не зникають.
    val chosenIdx = if (selected != null && selected in layout.indices) PALLET_PARTS.size + boxes.size - layout.size + selected else -1
    // Межа звису — під усім (на рівні настилу, за краєм палети).
    if (overhang > 0 || overX > 0) {
        val o = overhang.toFloat()
        val ox = overX.toFloat()
        val z = PALLET_HEIGHT_MM.toFloat()
        val ring = listOf(cam.project(-ox, -o, z), cam.project(PALLET_L + ox, -o, z), cam.project(PALLET_L + ox, PALLET_W + o, z), cam.project(-ox, PALLET_W + o, z))
        val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
        drawPath(roundedPath(ring, round), Oled.TextSecondary.copy(alpha = 0.55f), style = Stroke(1.dp.toPx(), pathEffect = dash))
    }
    val twisted = if (twistIndex in layout.indices) PALLET_PARTS.size + boxes.size - layout.size + twistIndex else -1
    drawOrder(all, cam).forEach { idx ->
        val c = all[idx]
        // Екран (y донизу) і світ (y догори) дзеркальні — поворот за годинниковою на екрані = проти у світі.
        val turn = if (idx == twisted) -twistAngle else 0f
        if (idx < PALLET_PARTS.size) drawCuboid(cam, c, pallet = true)
        else when (flags[idx - PALLET_PARTS.size]) {
            1 -> drawCuboid(cam, c, pallet = false, dim = true, round = round)
            2 -> drawCuboid(cam, c, pallet = false, bad = true, chosen = idx == chosenIdx, glass = true, turn = turn, round = round)
            3 -> drawCuboid(cam, c, pallet = false, chosen = true, glass = true, turn = turn, round = round)
            else -> drawCuboid(cam, c, pallet = false, glass = true, turn = turn, round = round)
        }
    }
}

/** Котра коробка шару під пальцем [p] у 3D. Повертає номер у [layout] або null. */
internal fun hitEdit(cam: Camera, p: Offset, layout: List<Placed>, box: BoxSize, boxH: Int, layer: Int): Int? {
    // Коробку можна взяти за будь-яку видиму грань (верх чи бік): точка всередині її обрису на екрані
    // (опукла оболонка 8 вершин, трохи ширша — пальцем у вузьку важко влучити); з кількох — найближча до тебе.
    val z0 = (PALLET_HEIGHT_MM + layer * boxH).toFloat()
    val z1 = z0 + boxH
    val grow = 6f
    var best: Int? = null
    var bestDepth = Float.MAX_VALUE
    for (i in layout.indices) {
        val q = layout[i]
        val x0 = q.x - grow; val x1 = q.x + q.sx(box) + grow
        val y0 = PALLET_W - q.y - q.sy(box) - grow; val y1 = PALLET_W - q.y + grow
        val pts = ArrayList<Offset>(8)
        for (k in 0 until 8) pts += cam.project(if (k and 1 == 0) x0 else x1, if (k and 2 == 0) y0 else y1, if (k and 4 == 0) z0 else z1)
        if (inHull(p, hull(pts))) {
            val d = cam.depth((x0 + x1) / 2f, (y0 + y1) / 2f, z1)
            if (d < bestDepth) { bestDepth = d; best = i }
        }
    }
    return best
}

/** Опукла оболонка точок (монотонний ланцюг), проти годинникової. */
private fun hull(points: List<Offset>): List<Offset> {
    val pts = points.sortedWith(compareBy({ it.x }, { it.y }))
    if (pts.size < 3) return pts
    fun cross(o: Offset, a: Offset, b: Offset) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    val lower = ArrayList<Offset>()
    for (p in pts) { while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), p) <= 0f) lower.removeAt(lower.size - 1); lower += p }
    val upper = ArrayList<Offset>()
    for (p in pts.reversed()) { while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), p) <= 0f) upper.removeAt(upper.size - 1); upper += p }
    return lower.dropLast(1) + upper.dropLast(1)
}

private fun inHull(p: Offset, h: List<Offset>): Boolean {
    if (h.size < 3) return false
    var sign = 0
    for (i in h.indices) {
        val a = h[i]; val b = h[(i + 1) % h.size]
        val c = (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)
        val s = if (c > 0f) 1 else if (c < 0f) -1 else 0
        if (s != 0) { if (sign == 0) sign = s else if (s != sign) return false }
    }
    return true
}

/** Точка на верху шару під пальцем, у координатах розкладки (мм, y — як у виді зверху). */
internal fun planeAt(cam: Camera, p: Offset, boxH: Int, layer: Int): Offset? =
    cam.unproject(p, layerTop(layer, boxH))?.let { Offset(it.x, PALLET_W - it.y) }
