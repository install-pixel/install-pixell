package com.blacklaunch.intrivo.intake.pack

/*
 * Розкладка однакових коробок на палету (вид зверху). Усе — у міліметрах, цілими числами (без похибок дробів).
 *
 * Авторозкладка шукає найбільшу кількість коробок у шарі трьома способами й бере найкращий:
 *  1. проста сітка — усі коробки однаково (вздовж або впоперек), як у старій програмі;
 *  2. «гільйотинні» розкладки — палета ріжеться прямими розрізами на частини, у кожній — своя сітка
 *     (точний перебір усіх розрізів, динамічне програмування);
 *  3. «млин» (pinwheel) — чотири блоки довкола центру, кожен повернутий по-своєму, і п'ятий у центрі:
 *     так кладуть коробки, коли прямими розрізами не виходить.
 * Різних найкращих розкладок буває кілька — їх можна перебирати («Авто» ще раз).
 */

/** Палета EUR 1200 × 800 мм. */
const val PALLET_L = 1200
const val PALLET_W = 800

/**
 * «Довгий товар» (перемикач у картці): найдовша коробка, яку можна покласти лежачи — уздовж палети, кінці виступають
 * порівну з обох боків. Довша — не кладеться ніяк.
 */
const val LONG_MAX_MM = 2500

/** Розмір коробки в плані: [l] — уздовж палети (вісь X), [w] — упоперек (вісь Y), коли не повернута. */
data class BoxSize(val l: Int, val w: Int) {
    val valid: Boolean get() = l > 0 && w > 0
}

/** Коробка на палеті: лівий нижній кут ([x], [y], мм від кута палети) і чи повернута на 90°. */
data class Placed(val x: Int, val y: Int, val rotated: Boolean)

fun Placed.sx(box: BoxSize): Int = if (rotated) box.w else box.l
fun Placed.sy(box: BoxSize): Int = if (rotated) box.l else box.w

/** Найкращі розкладки для коробки: усі з однаковою (найбільшою) кількістю, перша — найпростіша. */
data class AutoResult(val count: Int, val variants: List<List<Placed>>, val usesOverhang: Boolean)

object Packer {
    /** Межа перебору: для дуже дрібних коробок рахуємо лише прості способи (щоб не думати секундами). */
    private const val DP_BUDGET = 40_000_000L
    private const val PINWHEEL_BUDGET = 25_000_000L

    /**
     * Авторозкладка. [overhang] — дозволений звис з кожного боку (мм). Звис використовується, лише якщо з ним
     * поміщається більше коробок; інакше розкладка — в межах палети.
     */
    fun auto(box: BoxSize, overhang: Int = 0, uniform: Boolean = false, long: Boolean = false): AutoResult {
        if (!box.valid) return AutoResult(0, emptyList(), false)
        // «Довгий товар», довший за палету: кінці виступають по довжині, скільки треба самій коробці; упоперек —
        // як завжди (0,80 м і дозволений виступ). Без звису така коробка не влазить ніяк, тож порівнювати нема з чим.
        val reach = if (long) longReach(box, overhang) else 0
        if (reach > 0) {
            val r = bestIn(box, PALLET_L + 2 * reach, PALLET_W + 2 * overhang, uniform)
            return AutoResult(r.first, r.second.map { centre(it, box) }.distinctLayouts(box), r.first > 0)
        }
        val plain = bestIn(box, PALLET_L, PALLET_W, uniform)
        if (overhang > 0) {
            val wide = bestIn(box, PALLET_L + 2 * overhang, PALLET_W + 2 * overhang, uniform)
            if (wide.first > plain.first) {
                return AutoResult(wide.first, wide.second.map { centre(it, box) }.distinctLayouts(box), true)
            }
        }
        return AutoResult(plain.first, plain.second.map { centre(it, box) }.distinctLayouts(box), false)
    }

    /**
     * «Довгий товар»: на скільки мм з кожного боку по довжині палети мусять виступати кінці коробки, щоб вона лягла
     * уздовж. 0 — не треба (влазить і так, з дозволеним виступом [overhang]) або задовга (понад [LONG_MAX_MM]).
     */
    fun longReach(box: BoxSize, overhang: Int): Int {
        val m = maxOf(box.l, box.w)
        if (m <= PALLET_L + 2 * overhang || m > LONG_MAX_MM) return 0
        return (m - PALLET_L + 1) / 2
    }

    /** Кількість і варіанти розкладки в прямокутнику [areaL] × [areaW] (координати від його кута). */
    internal fun bestIn(box: BoxSize, areaL: Int, areaW: Int, uniform: Boolean = false): Pair<Int, List<List<Placed>>> {
        val found = ArrayList<List<Placed>>()
        // 1. Проста сітка (обидва напрямки).
        val g0 = grid(areaL, areaW, box.l, box.w)
        val g1 = grid(areaL, areaW, box.w, box.l)
        if (uniform) {
            // «Усі коробки в один бік»: лише сітка, обидва напрямки, якщо однаково добрі.
            val best = maxOf(g0, g1)
            if (g0 == best) found += fillGrid(0, 0, areaL, areaW, box, rotated = false)
            if (g1 == best) found += fillGrid(0, 0, areaL, areaW, box, rotated = true)
            return best to found
        }
        // Ряди різних напрямків (4 так + 2 так) — теж кандидати (простіші за «млин»).
        found += rowsPattern(box, areaL, areaW, alongX = true)
        found += rowsPattern(box, areaL, areaW, alongX = false)
        found += fillGrid(0, 0, areaL, areaW, box, rotated = g1 > g0)
        // Дрібнота (сотні в шарі): лише сітка й ряди — «млин» і перебір нічого не дають, а думали б секундами.
        if (areaL.toLong() * areaW / (box.l.toLong() * box.w) > MANY_BOXES) {
            val most = found.maxOf { it.size }
            return most to found.filter { it.size == most }
        }
        // 2. Гільйотина.
        guillotine(box, areaL, areaW)?.let { found += it }
        // 3. Млин.
        pinwheel(box, areaL, areaW)?.let { found += it }
        val best = found.maxOf { it.size }
        // Люди кладуть руками: важить і швидкість. Серед найбільших — спершу найпростіші (менше блоків різного
        // напрямку). Якщо всі найбільші — «візерунок» (понад [SIMPLE_BLOCKS] блоки), а проста розкладка дає лише на
        // одну коробку менше (і шар великий), береться проста.
        val top = found.filter { it.size == best }.sortedBy { Layout.blocks(it, box) }
        if (Layout.blocks(top.first(), box) > SIMPLE_BLOCKS && best >= SLACK_FROM) {
            val simple = found.filter { it.size == best - 1 && Layout.blocks(it, box) <= SIMPLE_BLOCKS }.sortedBy { Layout.blocks(it, box) }
            if (simple.isNotEmpty()) return (best - 1) to simple
        }
        return best to top
    }

    /** Скільки блоків різного напрямку вважається «простою» розкладкою (швидко класти руками). */
    const val SIMPLE_BLOCKS = 3
    /** Від скількох коробок у шарі рахуємо лише сітку й ряди (швидко; візерунки там не потрібні). */
    const val MANY_BOXES = 200
    /** Від якої кількості в шарі можна віддати одну коробку за простоту. */
    const val SLACK_FROM = 12

    /**
     * Найкращий шар із рядів. [alongX] — ряди вздовж палети (кожен ряд — смуга на всю довжину), інакше — уздовж
     * ширини. Два види ряду: коробки «прямо» і «повернуті»; перебираємо, скільки рядів кожного виду. Якщо видів два —
     * у кожному ряду мають бути щонайменше 2 коробки (інакше це та сама «одна коробка збоку»).
     */
    private fun rowsPattern(box: BoxSize, areaL: Int, areaW: Int, alongX: Boolean): List<Placed> {
        // Ряд: (товщина ряду поперек, коробок у ряду, повернута).
        val run = if (alongX) areaL else areaW
        val across = if (alongX) areaW else areaL
        fun along(rotated: Boolean): Int = if (alongX) (if (rotated) box.w else box.l) else (if (rotated) box.l else box.w)
        fun thick(rotated: Boolean): Int = if (alongX) (if (rotated) box.l else box.w) else (if (rotated) box.w else box.l)
        val cA = run / along(false)
        val cB = run / along(true)
        val tA = thick(false)
        val tB = thick(true)
        var best = -1
        var bestA = 0
        var bestB = 0
        for (nA in 0..(if (cA > 0) across / tA else 0)) {
            val nB = if (cB > 0) (across - nA * tA) / tB else 0
            if (nA > 0 && nB > 0 && (cA < 2 || cB < 2)) continue
            val n = nA * cA + nB * cB
            // За рівності — менше різних видів рядів (простіше), потім більше «прямих».
            if (n > best || (n == best && (nB == 0 || nA == 0) && bestA > 0 && bestB > 0)) { best = n; bestA = nA; bestB = nB }
        }
        val out = ArrayList<Placed>()
        var offset = 0
        fun strip(rotated: Boolean, count: Int, rows: Int) {
            repeat(rows) {
                for (k in 0 until count) {
                    val a = k * along(rotated)
                    out += if (alongX) Placed(a, offset, rotated) else Placed(offset, a, rotated)
                }
                offset += thick(rotated)
            }
        }
        strip(false, cA, bestA)
        strip(true, cB, bestB)
        return out
    }

    /** Скільки коробок a×b (без повороту) поміщається сіткою в x×y. */
    private fun grid(x: Int, y: Int, a: Int, b: Int): Int = if (x < a || y < b) 0 else (x / a) * (y / b)

    /** Найкраща сітка (з поворотом чи без) у x×y. */
    private fun bestGrid(x: Int, y: Int, box: BoxSize): Int = maxOf(grid(x, y, box.l, box.w), grid(x, y, box.w, box.l))

    private fun fillGrid(ox: Int, oy: Int, x: Int, y: Int, box: BoxSize, rotated: Boolean): List<Placed> {
        val a = if (rotated) box.w else box.l
        val b = if (rotated) box.l else box.w
        if (x < a || y < b) return emptyList()
        val out = ArrayList<Placed>()
        for (j in 0 until y / b) for (i in 0 until x / a) out += Placed(ox + i * a, oy + j * b, rotated)
        return out
    }

    private fun fillBestGrid(ox: Int, oy: Int, x: Int, y: Int, box: BoxSize): List<Placed> =
        fillGrid(ox, oy, x, y, box, rotated = grid(x, y, box.w, box.l) > grid(x, y, box.l, box.w))

    /** Усі суми i·a + j·b ≤ max (лише в таких місцях має сенс різати чи ставити межу блоку). */
    internal fun normals(a: Int, b: Int, max: Int): IntArray {
        val seen = BooleanArray(max + 1)
        seen[0] = true
        for (v in 0..max) if (seen[v]) {
            if (v + a <= max) seen[v + a] = true
            if (v + b <= max) seen[v + b] = true
        }
        return (0..max).filter { seen[it] }.toIntArray()
    }

    /**
     * Точний перебір гільйотинних розкладок (розрізи на всю ширину частини). g(X, Y) — найбільше коробок у X×Y;
     * розглядається сітка або розріз уздовж чи впоперек у кожному «нормальному» місці.
     */
    private fun guillotine(box: BoxSize, areaL: Int, areaW: Int): List<Placed>? {
        val nx = normals(box.l, box.w, areaL)
        val ny = normals(box.l, box.w, areaW)
        val work = nx.size.toLong() * ny.size * (nx.size + ny.size)
        if (work > DP_BUDGET) return null
        // Індекс найбільшого нормального значення ≤ v.
        val fx = IntArray(areaL + 1)
        run { var k = 0; for (v in 0..areaL) { while (k + 1 < nx.size && nx[k + 1] <= v) k++; fx[v] = k } }
        val fy = IntArray(areaW + 1)
        run { var k = 0; for (v in 0..areaW) { while (k + 1 < ny.size && ny[k + 1] <= v) k++; fy[v] = k } }
        val cols = ny.size
        val best = IntArray(nx.size * cols)
        // Вибір: 0 — сітка; >0 — розріз по X у точці nx[c]; <0 — розріз по Y у точці ny[-c].
        val choice = IntArray(nx.size * cols)
        for (i in nx.indices) for (j in ny.indices) {
            val x = nx[i]
            val y = ny[j]
            var v = bestGrid(x, y, box)
            var ch = 0
            // Розріз по X: ліва частина nx[c] (до половини — решта симетрична), права — x - nx[c].
            var c = 1
            while (c < nx.size && nx[c] * 2 <= x) {
                val s = best[c * cols + j] + best[fx[x - nx[c]] * cols + j]
                if (s > v) { v = s; ch = c }
                c++
            }
            c = 1
            while (c < ny.size && ny[c] * 2 <= y) {
                val s = best[i * cols + c] + best[i * cols + fy[y - ny[c]]]
                if (s > v) { v = s; ch = -c }
                c++
            }
            best[i * cols + j] = v
            choice[i * cols + j] = ch
        }
        val out = ArrayList<Placed>()
        fun build(i: Int, j: Int, ox: Int, oy: Int) {
            val x = nx[i]
            val y = ny[j]
            val ch = choice[i * cols + j]
            when {
                ch == 0 -> out += fillBestGrid(ox, oy, x, y, box)
                ch > 0 -> {
                    build(ch, j, ox, oy)
                    build(fx[x - nx[ch]], j, ox + nx[ch], oy)
                }
                else -> {
                    build(i, -ch, ox, oy)
                    build(i, fy[y - ny[-ch]], ox, oy + ny[-ch])
                }
            }
        }
        build(nx.size - 1, ny.size - 1, 0, 0)
        return out
    }

    /**
     * «Млин»: A — лівий нижній кут, B — правий нижній, C — правий верхній, D — лівий верхній, E — у центрі.
     *   A = [0, xa] × [0, ya],  B = [xa, L] × [0, yb],  C = [xc, L] × [yb, W],  D = [0, xc] × [ya, W],
     *   E = [xa, xc] × [yb, ya]  (xc ≥ xa, ya ≥ yb). Кожен блок — своя сітка.
     */
    private fun pinwheel(box: BoxSize, areaL: Int, areaW: Int): List<Placed>? {
        val nx = normals(box.l, box.w, areaL)
        val ny = normals(box.l, box.w, areaW)
        val work = nx.size.toLong() * nx.size * ny.size * ny.size / 4
        if (work > PINWHEEL_BUDGET) return null
        var best = -1
        var arg = IntArray(4)
        for (a in nx.indices) {
            val xa = nx[a]
            for (c in a until nx.size) {
                val xc = nx[c]
                for (b in ny.indices) {
                    val yb = ny[b]
                    for (d in b until ny.size) {
                        val ya = ny[d]
                        val s = bestGrid(xa, ya, box) + bestGrid(areaL - xa, yb, box) + bestGrid(areaL - xc, areaW - yb, box) +
                            bestGrid(xc, areaW - ya, box) + bestGrid(xc - xa, ya - yb, box)
                        if (s > best) { best = s; arg = intArrayOf(xa, xc, yb, ya) }
                    }
                }
            }
        }
        if (best <= 0) return null
        val (xa, xc, yb, ya) = arg
        // Блоки щільно до своїх кутів палети: A — до лівого нижнього, B — до правого нижнього, C — до правого верхнього,
        // D — до лівого верхнього. Так вільне місце збирається в центрі, а краї рівні.
        val out = ArrayList<Placed>()
        out += fillBestGrid(0, 0, xa, ya, box)
        out += alignRight(fillBestGrid(xa, 0, areaL - xa, yb, box), box, areaL)
        out += alignTop(alignRight(fillBestGrid(xc, yb, areaL - xc, areaW - yb, box), box, areaL), box, areaW)
        out += alignTop(fillBestGrid(0, ya, xc, areaW - ya, box), box, areaW)
        out += fillBestGrid(xa, yb, xc - xa, ya - yb, box)
        return out
    }

    private fun alignRight(list: List<Placed>, box: BoxSize, right: Int): List<Placed> {
        if (list.isEmpty()) return list
        val dx = right - list.maxOf { it.x + it.sx(box) }
        return list.map { it.copy(x = it.x + dx) }
    }

    private fun alignTop(list: List<Placed>, box: BoxSize, top: Int): List<Placed> {
        if (list.isEmpty()) return list
        val dy = top - list.maxOf { it.y + it.sy(box) }
        return list.map { it.copy(y = it.y + dy) }
    }

    /** Увесь шар в один бік (сіткою) — для «Повернути» в режимі «Усі коробки в один бік». */
    fun grid(box: BoxSize, rotated: Boolean): List<Placed> = centre(fillGrid(0, 0, PALLET_L, PALLET_W, box, rotated), box)

    /** Розкладку — по центру палети (вантаж рівномірно, звис — однаковий з обох боків). */
    fun centre(list: List<Placed>, box: BoxSize): List<Placed> {
        if (list.isEmpty()) return list
        val minX = list.minOf { it.x }
        val maxX = list.maxOf { it.x + it.sx(box) }
        val minY = list.minOf { it.y }
        val maxY = list.maxOf { it.y + it.sy(box) }
        val dx = (PALLET_L - (maxX - minX)) / 2 - minX
        val dy = (PALLET_W - (maxY - minY)) / 2 - minY
        return list.map { Placed(it.x + dx, it.y + dy, it.rotated) }
    }

    /** Без однакових (і дзеркальних) варіантів. */
    private fun List<List<Placed>>.distinctLayouts(box: BoxSize): List<List<Placed>> {
        val seen = HashSet<Set<Placed>>()
        val out = ArrayList<List<Placed>>()
        for (l in this) {
            val key = l.toSet()
            val mirrorX = l.map { it.copy(x = PALLET_L - it.x - it.sx(box)) }.toSet()
            val mirrorY = l.map { it.copy(y = PALLET_W - it.y - it.sy(box)) }.toSet()
            val both = l.map { Placed(PALLET_L - it.x - it.sx(box), PALLET_W - it.y - it.sy(box), it.rotated) }.toSet()
            if (key in seen || mirrorX in seen || mirrorY in seen || both in seen) continue
            seen += key
            out += l
        }
        return out
    }
}

/** Що не так з розкладкою (своєю чи авто). */
data class LayoutCheck(
    /** Номери коробок, що накладаються на інші. */
    val overlapping: Set<Int>,
    /** Номери коробок, що виступають більше, ніж дозволено, → на скільки мм понад дозволене. */
    val outside: Map<Int, Int>,
    /** Найбільший звис серед дозволених (мм за край палети), 0 — без звису. */
    val overhangUsed: Int,
    /** «Без поодиноких»: поодинокі коробки впоперек (немає сусіда в тому ж напрямку в ряду). */
    val lonely: Set<Int> = emptySet(),
    /** Коробки без опори знизу (центр не над коробкою шару нижче або спирається менше половини) — впадуть. */
    val unsupported: Set<Int> = emptySet(),
) {
    val ok: Boolean get() = overlapping.isEmpty() && outside.isEmpty() && lonely.isEmpty() && unsupported.isEmpty()
    val bad: Set<Int> get() = overlapping + outside.keys + lonely + unsupported
}

object Layout {
    /** Скільки відсотків площі коробки мусить спиратися на шар нижче (не більше 40 % «у повітрі»). */
    const val SUPPORT_PCT = 60

    /** Поріг «прилипання» до країв і сусідніх коробок під час перетягування. */
    const val SNAP_MM = 30

    /**
     * Перевірка шару. [rows] — без поодиноких коробок; [below] — шар під ним (null — стоїть на палеті): кожна коробка
     * мусить на нього спиратися. [overX] — дозволений виступ по довжині палети («Довгий товар»; типово — як [overhang]).
     */
    fun check(boxes: List<Placed>, box: BoxSize, overhang: Int, rows: Boolean = false, below: List<Placed>? = null, overX: Int = overhang): LayoutCheck {
        val overlapping = HashSet<Int>()
        val outside = HashMap<Int, Int>()
        var used = 0
        for (i in boxes.indices) {
            val p = boxes[i]
            val outX = maxOf(0, -p.x, p.x + p.sx(box) - PALLET_L)
            val outY = maxOf(0, -p.y, p.y + p.sy(box) - PALLET_W)
            val over = maxOf(outX - overX, outY - overhang)
            if (over > 0) outside[i] = over else used = maxOf(used, outX, outY)
        }
        // Накладання — «розгорткою» за x: порівнюємо лише ті, що перекриваються по x (не всі пари — дрібних тисячі).
        val order = boxes.indices.sortedBy { boxes[it].x }
        for (a in order.indices) {
            val i = order[a]
            val p = boxes[i]
            val end = p.x + p.sx(box)
            for (b in a + 1 until order.size) {
                val j = order[b]
                if (boxes[j].x >= end) break
                if (overlap(p, boxes[j], box)) { overlapping += i; overlapping += j }
            }
        }
        return LayoutCheck(
            overlapping, outside, used,
            if (rows) lonely(boxes, box) else emptySet(),
            if (below != null) unsupported(boxes, below, box) else emptySet(),
        )
    }

    /**
     * Фізика: коробка верхнього шару стоїть, якщо її центр — у межах опор під нею (над коробкою або між коробками,
     * на які вона спирається з обох боків, як місток) і спирається вона щонайменше [SUPPORT_PCT] % площі. Половина —
     * це вже межа перекидання (і хитається в дорозі), тому із запасом. Інакше вона перевалиться чи впаде в порожнечу.
     */
    fun unsupported(upper: List<Placed>, lower: List<Placed>, box: BoxSize): Set<Int> {
        val out = HashSet<Int>()
        for (i in upper.indices) {
            val a = upper[i]
            val ax1 = a.x + a.sx(box)
            val ay1 = a.y + a.sy(box)
            val cx = (a.x + ax1) / 2.0
            val cy = (a.y + ay1) / 2.0
            var area = 0L
            // Межі всіх опор (прямокутник, що охоплює місця дотику).
            var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE; var maxX = Int.MIN_VALUE; var maxY = Int.MIN_VALUE
            for (b in lower) {
                val x0 = maxOf(a.x, b.x)
                val y0 = maxOf(a.y, b.y)
                val x1 = minOf(ax1, b.x + b.sx(box))
                val y1 = minOf(ay1, b.y + b.sy(box))
                if (x1 > x0 && y1 > y0) {
                    area += (x1 - x0).toLong() * (y1 - y0)
                    minX = minOf(minX, x0); minY = minOf(minY, y0); maxX = maxOf(maxX, x1); maxY = maxOf(maxY, y1)
                }
            }
            val full = a.sx(box).toLong() * a.sy(box)
            val centreOk = area > 0 && cx >= minX && cx <= maxX && cy >= minY && cy <= maxY
            if (!centreOk || area * 100 < full * SUPPORT_PCT) out += i
        }
        return out
    }

    /**
     * Поодинокі коробки: якщо в шарі є обидва напрямки, кожна коробка має стояти в ряду з іншою такою самою — поруч
     * у тому самому ряду (той самий рядок чи стовпчик, впритул). Ті, що без пари, — «одна коробка збоку».
     */
    fun lonely(boxes: List<Placed>, box: BoxSize, tol: Int = 3): Set<Int> {
        if (boxes.map { it.rotated }.distinct().size < 2) return emptySet()
        val out = HashSet<Int>()
        for (i in boxes.indices) {
            val a = boxes[i]
            val paired = boxes.indices.any { j ->
                if (j == i) return@any false
                val b = boxes[j]
                if (b.rotated != a.rotated) return@any false
                val sameRow = kotlin.math.abs(a.y - b.y) <= tol &&
                    (kotlin.math.abs(b.x - (a.x + a.sx(box))) <= tol || kotlin.math.abs(a.x - (b.x + b.sx(box))) <= tol)
                val sameCol = kotlin.math.abs(a.x - b.x) <= tol &&
                    (kotlin.math.abs(b.y - (a.y + a.sy(box))) <= tol || kotlin.math.abs(a.y - (b.y + b.sy(box))) <= tol)
                sameRow || sameCol
            }
            if (!paired) out += i
        }
        return out
    }

    private fun overlap(a: Placed, b: Placed, box: BoxSize): Boolean =
        a.x < b.x + b.sx(box) && b.x < a.x + a.sx(box) && a.y < b.y + b.sy(box) && b.y < a.y + a.sy(box)

    /**
     * Перетягування: коробка [index] у ([x], [y]) прилипає до країв палети (і меж звису) та до країв сусідніх коробок,
     * якщо близько (до [SNAP_MM]). Далеко за палету витягнути не можна — щонайбільше на пів коробки.
     */
    fun snap(boxes: List<Placed>, index: Int, x: Int, y: Int, rotated: Boolean, box: BoxSize, overhang: Int, snapMm: Int = SNAP_MM, overX: Int = overhang): Placed {
        val me = Placed(x, y, rotated)
        val sx = me.sx(box)
        val sy = me.sy(box)
        val cx = ArrayList<Int>()
        val cy = ArrayList<Int>()
        cx += listOf(0, PALLET_L - sx)
        cy += listOf(0, PALLET_W - sy)
        if (overX > 0) cx += listOf(-overX, PALLET_L + overX - sx)
        if (overhang > 0) cy += listOf(-overhang, PALLET_W + overhang - sy)
        boxes.forEachIndexed { i, o ->
            if (i == index) return@forEachIndexed
            val ox = o.sx(box)
            val oy = o.sy(box)
            cx += listOf(o.x + ox, o.x - sx, o.x, o.x + ox - sx)
            cy += listOf(o.y + oy, o.y - sy, o.y, o.y + oy - sy)
        }
        val nx = cx.minByOrNull { kotlin.math.abs(it - x) }?.takeIf { kotlin.math.abs(it - x) <= snapMm } ?: x
        val ny = cy.minByOrNull { kotlin.math.abs(it - y) }?.takeIf { kotlin.math.abs(it - y) <= snapMm } ?: y
        return Placed(
            nx.coerceIn(-sx / 2, PALLET_L - sx / 2),
            ny.coerceIn(-sy / 2, PALLET_W - sy / 2),
            rotated,
        )
    }

    /**
     * Перетягування як справжньої коробки: з [from] (де вона зараз) до [to] (куди тягне палець, уже з прилипанням).
     * Якщо [to] — вільне правильне місце, коробка стає туди (можна перенести й через інші, у щілину). Інакше вона
     * їде, доки не впреться в сусіда чи край (окремо вздовж x і y — тож ковзає вздовж ряду), і ніколи не налазить.
     * Якщо вона вже стояла неправильно (накладалась чи виступала) — не заважаю, хай витягують.
     */
    fun slide(boxes: List<Placed>, index: Int, from: Placed, to: Placed, box: BoxSize, overhang: Int, overX: Int = overhang): Placed {
        val others = boxes.filterIndexed { i, _ -> i != index }
        if (fitsFree(others, to, box, overhang, overX)) return to
        if (!fitsFree(others, from, box, overhang, overX) || to.rotated != from.rotated) return to
        val sx = from.sx(box); val sy = from.sy(box)
        // Уздовж x: що стоїть у тій самій смузі по y — упор.
        var x = to.x.coerceIn(-overX, PALLET_L + overX - sx)
        for (o in others) {
            if (!(o.y < from.y + sy && from.y < o.y + o.sy(box))) continue
            if (x > from.x && o.x >= from.x + sx) x = minOf(x, o.x - sx)
            if (x < from.x && o.x + o.sx(box) <= from.x) x = maxOf(x, o.x + o.sx(box))
        }
        // Уздовж y — уже з новим x.
        var y = to.y.coerceIn(-overhang, PALLET_W + overhang - sy)
        for (o in others) {
            if (!(o.x < x + sx && x < o.x + o.sx(box))) continue
            if (y > from.y && o.y >= from.y + sy) y = minOf(y, o.y - sy)
            if (y < from.y && o.y + o.sy(box) <= from.y) y = maxOf(y, o.y + o.sy(box))
        }
        val out = Placed(x, y, from.rotated)
        return if (fitsFree(others, out, box, overhang, overX)) out else from
    }

    /** Повернути коробку на 90° навколо її центру (і прилипнути, якщо поруч край). */
    fun rotate(boxes: List<Placed>, index: Int, box: BoxSize, overhang: Int, overX: Int = overhang): Placed {
        val p = boxes[index]
        val cx = p.x + p.sx(box) / 2
        val cy = p.y + p.sy(box) / 2
        val r = Placed(0, 0, !p.rotated)
        return snap(boxes, index, cx - r.sx(box) / 2, cy - r.sy(box) / 2, !p.rotated, box, overhang, overX = overX)
    }

    /**
     * Перше вільне місце для ще однієї коробки: знизу вгору, зліва направо, біля країв і сусідів; спершу в межах
     * палети, потім (якщо дозволено) зі звисом. [preferRotated] — якою стороною пробувати першою. null — не поміщається.
     */
    fun freeSpot(boxes: List<Placed>, box: BoxSize, overhang: Int, preferRotated: Boolean = false, onlyPreferred: Boolean = false, overX: Int = overhang): Placed? {
        // Межі: (по довжині, упоперек) — спершу без виступу, потім з дозволеним.
        for ((lx, ly) in if (overhang > 0 || overX > 0) listOf(0 to 0, overX to overhang) else listOf(0 to 0)) {
            val candidates = spots(boxes, box, lx, ly, if (onlyPreferred) listOf(preferRotated) else listOf(preferRotated, !preferRotated))
            candidates.sortWith(compareBy({ it.y }, { it.x }))
            candidates.firstOrNull { fitsFree(boxes, it, box, ly, lx) }?.let { return it }
        }
        return null
    }

    /**
     * Вільне місце, найближче до ([x], [y]) — не далі за [maxDist] мм (лівий верхній кут коробки). Те саме положення
     * ([rotated]) — першим, інше — лише якщо в тому не влазить. null — поруч місця немає.
     */
    fun nearestFree(boxes: List<Placed>, box: BoxSize, overhang: Int, x: Int, y: Int, rotated: Boolean, maxDist: Int, onlySame: Boolean = false, overX: Int = overhang, accept: (Placed) -> Boolean = { true }): Placed? {
        for (r in if (onlySame) listOf(rotated) else listOf(rotated, !rotated)) {
            var best: Placed? = null
            var bestD = Long.MAX_VALUE
            for (c in spots(boxes, box, overX, overhang, listOf(r))) {
                if (!fitsFree(boxes, c, box, overhang, overX) || !accept(c)) continue
                val d = (c.x - x).toLong() * (c.x - x) + (c.y - y).toLong() * (c.y - y)
                if (d < bestD) { bestD = d; best = c }
            }
            if (best != null && bestD <= maxDist.toLong() * maxDist) return best
        }
        return null
    }

    /**
     * Можливі місця для коробки: кожен край — впритул до краю палети (з дозволеним звисом: [limitX] по довжині,
     * [limitY] упоперек) або до сусідньої коробки з будь-якого боку (і ліворуч / вище від неї — щоб знайти щілину,
     * обмежену справа чи знизу).
     */
    private fun spots(boxes: List<Placed>, box: BoxSize, limitX: Int, limitY: Int, rotations: List<Boolean>): ArrayList<Placed> {
        val out = ArrayList<Placed>()
        for (r in rotations) {
            val probe = Placed(0, 0, r)
            val w = probe.sx(box); val h = probe.sy(box)
            val xs = (listOf(-limitX, PALLET_L + limitX - w) + boxes.flatMap { listOf(it.x, it.x + it.sx(box), it.x - w, it.x + it.sx(box) - w) }).distinct()
            val ys = (listOf(-limitY, PALLET_W + limitY - h) + boxes.flatMap { listOf(it.y, it.y + it.sy(box), it.y - h, it.y + it.sy(box) - h) }).distinct()
            for (x in xs) for (y in ys) out += Placed(x, y, r)
        }
        return out
    }

    /** Чи стане коробка [c] сюди: у межах палети з виступом ([limit] упоперек, [limitX] по довжині) і ні на що не налазить. */
    private fun fitsFree(boxes: List<Placed>, c: Placed, box: BoxSize, limit: Int, limitX: Int = limit): Boolean =
        c.x >= -limitX && c.y >= -limit && c.x + c.sx(box) <= PALLET_L + limitX && c.y + c.sy(box) <= PALLET_W + limit &&
            boxes.none { overlap(it, c, box) }

    /** Доповнити вільне місце: додавати коробки, поки поміщаються (пробуємо обидва напрямки, беремо кращий). */
    fun fill(boxes: List<Placed>, box: BoxSize, overhang: Int, only: Boolean? = null, overX: Int = overhang): List<Placed> =
        (if (only != null) listOf(only) else listOf(false, true)).map { prefer ->
            val out = boxes.toMutableList()
            var guard = 0
            while (guard++ < 400) out += freeSpot(out, box, overhang, prefer, onlyPreferred = only != null, overX = overX) ?: break
            out
        }.maxBy { it.size }

    /**
     * Дзеркально (поворот шару на 180°) — для другого шару, щоб шви не збігались. Повертається в межах самого шару,
     * а не палети: зсунули перший шар до краю — другий лягає точно на нього, а не з'їжджає до протилежного краю.
     */
    fun mirror(boxes: List<Placed>, box: BoxSize): List<Placed> {
        if (boxes.isEmpty()) return boxes
        val x0 = boxes.minOf { it.x }; val x1 = boxes.maxOf { it.x + it.sx(box) }
        val y0 = boxes.minOf { it.y }; val y1 = boxes.maxOf { it.y + it.sy(box) }
        return boxes.map { Placed(x0 + x1 - it.x - it.sx(box), y0 + y1 - it.y - it.sy(box), it.rotated) }
    }

    /** Віддзеркалити лише зліва направо (у межах шару). */
    fun flipX(boxes: List<Placed>, box: BoxSize): List<Placed> {
        if (boxes.isEmpty()) return boxes
        val x0 = boxes.minOf { it.x }; val x1 = boxes.maxOf { it.x + it.sx(box) }
        return boxes.map { it.copy(x = x0 + x1 - it.x - it.sx(box)) }
    }

    /** Віддзеркалити лише згори донизу (у межах шару). */
    fun flipY(boxes: List<Placed>, box: BoxSize): List<Placed> {
        if (boxes.isEmpty()) return boxes
        val y0 = boxes.minOf { it.y }; val y1 = boxes.maxOf { it.y + it.sy(box) }
        return boxes.map { it.copy(y = y0 + y1 - it.y - it.sy(box)) }
    }

    /**
     * Наскільки шар [upper] перев'язаний із [lower]: частка коробок, що стоять щонайменше на двох коробках унизу
     * (кожна опора — не менше [BOND_MIN_TOUCH_PCT] % площі, і жодна одна не несе понад [BOND_MAX_ONE_PCT] %). Коробка точно над коробкою — шов наскрізь, не перев'язка.
     */
    fun bond(upper: List<Placed>, lower: List<Placed>, box: BoxSize): Double {
        if (upper.isEmpty()) return 0.0
        var tied = 0
        for (a in upper) {
            val full = a.sx(box).toLong() * a.sy(box)
            var n = 0
            var most = 0L
            for (b in lower) {
                val w = minOf(a.x + a.sx(box), b.x + b.sx(box)) - maxOf(a.x, b.x)
                val h = minOf(a.y + a.sy(box), b.y + b.sy(box)) - maxOf(a.y, b.y)
                if (w > 0 && h > 0) {
                    val area = w.toLong() * h
                    if (area * 100 >= full * BOND_MIN_TOUCH_PCT) n++
                    most = maxOf(most, area)
                }
            }
            // Майже вся на одній коробці (зсув на кілька сантиметрів) — шов фактично наскрізь, це не перев'язка.
            if (n >= 2 && most * 100 <= full * BOND_MAX_ONE_PCT) tied++
        }
        return tied.toDouble() / upper.size
    }

    /** Перев'язка «справжня», лише коли так стоїть щонайменше стільки коробок (частка). Менше — це напівперев'язка. */
    const val BOND_MIN = 0.7
    const val BOND_MIN_TOUCH_PCT = 10
    /** Скільки площі коробки може нести одна коробка під нею, щоб це ще вважалось перев'язкою. */
    const val BOND_MAX_ONE_PCT = 80

    /** Скільки блоків коробок одного напрямку (сусіди впритул, так само повернуті) — міра «візерунковості» шару. */
    fun blocks(boxes: List<Placed>, box: BoxSize, tol: Int = 2): Int {
        val n = boxes.size
        if (n == 0) return 0
        val parent = IntArray(n) { it }
        fun find(i: Int): Int { var k = i; while (parent[k] != k) { parent[k] = parent[parent[k]]; k = parent[k] }; return k }
        for (i in 0 until n) for (j in i + 1 until n) {
            val a = boxes[i]; val b = boxes[j]
            if (a.rotated != b.rotated) continue
            val ax1 = a.x + a.sx(box); val ay1 = a.y + a.sy(box); val bx1 = b.x + b.sx(box); val by1 = b.y + b.sy(box)
            val touchX = (kotlin.math.abs(ax1 - b.x) <= tol || kotlin.math.abs(bx1 - a.x) <= tol) && minOf(ay1, by1) - maxOf(a.y, b.y) > tol
            val touchY = (kotlin.math.abs(ay1 - b.y) <= tol || kotlin.math.abs(by1 - a.y) <= tol) && minOf(ax1, bx1) - maxOf(a.x, b.x) > tol
            if (touchX || touchY) parent[find(i)] = find(j)
        }
        return (0 until n).map { find(it) }.distinct().size
    }

    /**
     * Найкращий другий шар для перев'язки: дзеркало першого (180°) чи віддзеркалення в один бік — те, де найбільше
     * коробок перев'язано, кожна коробка має опору (і шар 3 — на шарі 2). null — справжньої перев'язки тут немає.
     */
    fun interlock(first: List<Placed>, box: BoxSize): List<Placed>? {
        if (first.isEmpty()) return null
        val key = first.toSet()
        return listOf(mirror(first, box), flipX(first, box), flipY(first, box))
            .filter { it.toSet() != key }
            .filter { unsupported(it, first, box).isEmpty() && unsupported(first, it, box).isEmpty() }
            .map { it to minOf(bond(it, first, box), bond(first, it, box)) }
            .filter { it.second >= BOND_MIN }
            .maxByOrNull { it.second }?.first
    }

    /** Розкладка в рядок для бази: «x,y,r;x,y,r…» (мм, r — 1 якщо повернута). */
    fun encode(boxes: List<Placed>): String = boxes.joinToString(";") { "${it.x},${it.y},${if (it.rotated) 1 else 0}" }

    fun decode(s: String?): List<Placed> = s.orEmpty().split(';').mapNotNull { part ->
        val f = part.split(',')
        if (f.size != 3) return@mapNotNull null
        val x = f[0].toIntOrNull() ?: return@mapNotNull null
        val y = f[1].toIntOrNull() ?: return@mapNotNull null
        Placed(x, y, f[2] == "1")
    }
}

/**
 * Положення коробки на палеті: яка зі сторін — вертикальна. Розміри як вписали: [l], [w], [h].
 *  0 — як вписали (висота вгору), 1 — на боці (вгору ширина), 2 — стоячи (вгору довжина).
 * Правило бланку: висота картону — за тим, як він стоїть на палеті, якщо на ньому немає стрілок ↑↑.
 */
data class Orientation(val index: Int, val plan: BoxSize, val height: Int)

/** Варіант положення з розкладкою й підсумком (скільки коробок на палеті). */
data class OrientedResult(
    val orientation: Orientation,
    val auto: AutoResult,
    val total: Int,
    /** Не набирається навіть одного повного шару (вага) — на палеті лише частина шару. */
    val partial: Boolean = false,
)

object Orient {
    /**
     * Як коробка стоїть — за самою коробкою, а не за тим, як вписали: найкоротша сторона вгору — плиском (0),
     * середня — на боці (1), найдовша — стоячи (2). [base1], [base2] — основа, [height] — висота.
     */
    fun kind(base1: Int, base2: Int, height: Int): Int = when {
        height <= minOf(base1, base2) -> 0
        height >= maxOf(base1, base2) -> 2
        else -> 1
    }

    fun of(l: Int, w: Int, h: Int, index: Int): Orientation = when (index) {
        1 -> Orientation(1, BoxSize(l, h), w)
        2 -> Orientation(2, BoxSize(w, h), l)
        else -> Orientation(0, BoxSize(l, w), h)
    }

    /**
     * Усі дозволені положення ([arrows] — лише як вписали), найкраще першим: найбільше коробок на палеті (з
     * урахуванням висоти й ваги); за рівності — як вписали. Положення, у яких не поміщається жодна, — у кінці.
     * Неповний шар (вага не пускає навіть одного повного) — чесно: він рахується, лише коли жодне положення не дає
     * повного шару. Інакше стоячи «скільки пускає вага» вигравало б у лежачих повних шарів, хоч лежачим неповного
     * верхнього шару не докладають — і неповний шар стоячи перекинеться.
     * [long] — «Довгий товар»: коробка, довша за палету, лягає вздовж з виступом по довжині (до [LONG_MAX_MM]).
     */
    fun rank(
        l: Int, w: Int, h: Int,
        arrows: Boolean,
        overhang: Int,
        heightLimitMm: Int,
        boxG: Long?,
        weightLimitG: Long,
        palletG: Long,
        uniform: Boolean = false,
        long: Boolean = false,
    ): List<OrientedResult> {
        val indices = if (arrows) listOf(0) else listOf(0, 1, 2)
        val seen = HashSet<Pair<Set<Int>, Int>>()
        val all = indices.mapNotNull { i ->
            val o = of(l, w, h, i)
            // Однакові положення (куб, дві однакові сторони) — один раз.
            if (!seen.add(setOf(o.plan.l, o.plan.w) to o.height)) return@mapNotNull null
            val auto = Packer.auto(o.plan, overhang, uniform, long)
            val st = if (auto.count > 0 && boxG != null) Stacking.stack(auto.count, o.height, boxG, heightLimitMm, weightLimitG, palletG) else null
            val total = when {
                auto.count == 0 -> 0
                boxG != null -> st?.boxes ?: 0
                else -> auto.count * ((heightLimitMm - PALLET_HEIGHT_MM).coerceAtLeast(0) / o.height)
            }
            OrientedResult(o, auto, total, partial = st?.partial == true)
        }
        val anyFull = all.any { it.total > 0 && !it.partial }
        // Групи: повні шари (чи неповні, якщо повних немає ніде) → неповні, коли десь є повні → не влазить жодна.
        fun group(r: OrientedResult) = when { r.total == 0 -> 2; anyFull && r.partial -> 1; else -> 0 }
        return all.sortedWith(compareBy<OrientedResult> { group(it) }.thenByDescending { it.total }.thenBy { it.orientation.index })
    }
}
