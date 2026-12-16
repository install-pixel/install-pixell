package com.blacklaunch.intrivo.intake

import com.blacklaunch.intrivo.intake.pack.BoxSize
import com.blacklaunch.intrivo.intake.pack.Layout
import com.blacklaunch.intrivo.intake.pack.Orient
import com.blacklaunch.intrivo.intake.pack.Packer
import com.blacklaunch.intrivo.intake.pack.Placed
import com.blacklaunch.intrivo.intake.pack.sx
import com.blacklaunch.intrivo.intake.pack.sy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PackingTest {
    private fun count(l: Int, w: Int, overhang: Int = 0) = Packer.auto(BoxSize(l, w), overhang).count

    @Test
    fun knownCounts() {
        // Бланк: 47×40 — 4 на шар.
        assertEquals(4, count(470, 400))
        // Тут проста сітка гірша — змішана розкладка дає більше.
        assertEquals(10, count(350, 250))
        assertEquals(11, count(330, 220))
        assertEquals(14, count(290, 210))
        assertEquals(6, count(450, 270))
        assertEquals(8, count(400, 300))
        assertEquals(1, count(1200, 800))
        assertEquals(0, count(1300, 900))
    }

    @Test
    fun everyVariantIsValid() {
        for (l in 150..700 step 37) for (w in 120..l step 41) for (o in listOf(0, 25)) {
            val box = BoxSize(l, w)
            val r = Packer.auto(box, o)
            assertTrue(r.variants.isNotEmpty())
            for (v in r.variants) {
                assertEquals("$l×$w", r.count, v.size)
                val c = Layout.check(v, box, o)
                assertTrue("$l×$w o=$o $c", c.ok)
                if (!r.usesOverhang) assertEquals(0, c.overhangUsed)
            }
        }
    }

    @Test
    fun overhangOnlyWhenItHelps() {
        // 410×270: у межах палети 8 (сітка 2×... ), зі звисом 25 мм на бік (1250×850) — 9.
        val plain = Packer.auto(BoxSize(410, 270), 0)
        val wide = Packer.auto(BoxSize(410, 270), 25)
        assertTrue(wide.count >= plain.count)
        val same = Packer.auto(BoxSize(470, 400), 25)
        assertEquals(4, same.count)
        assertTrue(!same.usesOverhang)
    }

    @Test
    fun checkFindsProblems() {
        val box = BoxSize(400, 300)
        val boxes = listOf(Placed(0, 0, false), Placed(200, 0, false), Placed(1000, 600, false))
        val c = Layout.check(boxes, box, 0)
        assertEquals(setOf(0, 1), c.overlapping)
        assertEquals(mapOf(2 to 200), c.outside)
        val o = Layout.check(listOf(Placed(-20, 0, false)), box, 25)
        assertTrue(o.ok)
        assertEquals(20, o.overhangUsed)
    }

    @Test
    fun snapAndFill() {
        val box = BoxSize(400, 300)
        val s = Layout.snap(listOf(Placed(0, 0, false), Placed(0, 0, false)), 1, 415, 12, false, box, 0)
        assertEquals(Placed(400, 0, false), s)
        val full = Layout.fill(emptyList(), box, 0)
        assertEquals(8, full.size)
        assertTrue(Layout.check(full, box, 0).ok)
        assertNull(Layout.freeSpot(full, box, 0))
        assertEquals(full, Layout.decode(Layout.encode(full)))
    }

    @Test
    fun smallBoxesStayFast() {
        for ((l, w) in listOf(100 to 60, 73 to 41, 50 to 30, 121 to 97)) {
            val t = System.nanoTime()
            val r = Packer.auto(BoxSize(l, w), 25)
            val ms = (System.nanoTime() - t) / 1_000_000
            assertTrue("$l×$w took $ms ms", ms < 3000)
            assertTrue(r.count >= (1200 / l) * (800 / w))
        }
    }

    @Test
    fun standingBoxFits() {
        // Відео: 1,30 × 0,70 × 0,20 — плиском не влазить, стоячи (основа 0,70 × 0,20, висота 1,30) — так.
        val r = com.blacklaunch.intrivo.intake.pack.Orient.rank(1300, 700, 200, false, 0, 1800, 200, 700_000, 0)
        val best = r.first()
        assertEquals(2, best.orientation.index)
        assertEquals(1300, best.orientation.height)
        assertTrue(best.total > 0)
        // Зі стрілками ↑↑ — лише як вписали: не поміщається.
        val arrows = com.blacklaunch.intrivo.intake.pack.Orient.rank(1300, 700, 200, true, 0, 1800, 200, 700_000, 0)
        assertEquals(1, arrows.size)
        assertEquals(0, arrows.first().total)
        // Бланк 0,47 × 0,40 × 0,40: стоячи (висота 0,47) — 6 на шар × 3 шари = 18 замість 16; зі стрілками — 16.
        val form = com.blacklaunch.intrivo.intake.pack.Orient.rank(470, 400, 400, false, 0, 1800, 2300, 700_000, 0).first()
        assertEquals(18, form.total)
        assertEquals(16, com.blacklaunch.intrivo.intake.pack.Orient.rank(470, 400, 400, true, 0, 1800, 2300, 700_000, 0).first().total)
        // Куб — одне положення.
        assertEquals(1, com.blacklaunch.intrivo.intake.pack.Orient.rank(300, 300, 300, false, 0, 1800, 1000, 700_000, 0).size)
    }

    @Test
    fun mixedAndOneWay() {
        // Відео: 0,30 × 0,50 — змішано (ряд із 4 + ряд із 2) = 6; «усі в один бік» — 4, і всі однаково.
        val box = BoxSize(300, 500)
        assertTrue(Packer.auto(box, 0).count >= 6)
        val one = Packer.auto(box, 0, uniform = true)
        assertEquals(4, one.count)
        for (v in one.variants) assertEquals(1, v.map { it.rotated }.distinct().size)
        assertEquals(4, Packer.grid(box, true).size)
        assertTrue(Layout.check(Packer.grid(box, true), box, 0).ok)
    }

    @Test
    fun lonelyBoxIsFlagged() {
        val box = BoxSize(400, 300)
        // Три прямо в ряд і одна повернута окремо.
        val l = listOf(Placed(0, 0, false), Placed(400, 0, false), Placed(800, 0, false), Placed(0, 300, true))
        assertEquals(setOf(3), Layout.lonely(l, box))
        assertTrue(Layout.lonely(listOf(Placed(0, 0, false)), box).isEmpty())
    }

    @Test
    fun upperBoxNeedsSupport() {
        val box = BoxSize(400, 300)
        val lower = listOf(Placed(0, 0, false), Placed(400, 0, false))
        // Над двома нижніми, посередині — стоїть.
        assertTrue(Layout.unsupported(listOf(Placed(200, 0, false)), lower, box).isEmpty())
        // Над порожнечею — ні.
        assertEquals(setOf(0), Layout.unsupported(listOf(Placed(0, 400, false)), lower, box))
        // Звисає більше ніж наполовину (центр над порожнечею) — перевалиться.
        assertEquals(setOf(0), Layout.unsupported(listOf(Placed(650, 0, false)), lower, box))
        // Дзеркальний другий шар повної розкладки — увесь на опорі.
        val full = Packer.auto(BoxSize(400, 300)).variants.first()
        assertTrue(Layout.unsupported(Layout.mirror(full, box), full, box).isEmpty())
    }

    @Test
    fun bridgeOverGapIsStable() {
        val box = BoxSize(400, 300)
        // Дві нижні з проміжком 100 мм; верхня 400 лежить на обох (75 % площі на опорі) — центр між опорами, стоїть.
        val lower = listOf(Placed(0, 0, false), Placed(500, 0, false))
        assertTrue(Layout.unsupported(listOf(Placed(250, 0, false)), lower, box).isEmpty())
        // Проміжок 200 мм — на опорі лише половина: хитається, не годиться (треба щонайменше 60 %).
        assertEquals(setOf(0), Layout.unsupported(listOf(Placed(300, 0, false)), listOf(Placed(0, 0, false), Placed(600, 0, false)), box))
        // Лише краєм на одній — центр поза опорою, впаде.
        assertEquals(setOf(0), Layout.unsupported(listOf(Placed(-250, 0, false)), listOf(Placed(0, 0, false)), box))
    }

    @Test
    fun mirrorStaysOnTheFirstLayer() {
        val box = BoxSize(400, 300)
        // Перший шар зсунули до правого краю — дзеркало лягає на нього ж, а не з'їжджає вліво.
        val first = listOf(Placed(400, 0, false), Placed(800, 0, false), Placed(400, 300, true))
        val m = Layout.mirror(first, box)
        assertEquals(first.minOf { it.x }, m.minOf { it.x })
        assertEquals(first.maxOf { it.x + if (it.rotated) box.w else box.l }, m.maxOf { it.x + if (it.rotated) box.w else box.l })
    }

    @Test
    fun interlockIsAllOrNothing() {
        // Однакові коробки сіткою: дзеркало — та сама сітка, шви наскрізь — перев'язки немає.
        val box = BoxSize(400, 400)
        val grid = Packer.auto(box).variants.first()
        assertNull(Layout.interlock(grid, box))
        // Будь-яка знайдена перев'язка — справжня: щонайменше 70 % коробок стоять на двох і більше.
        for (l in 200..600 step 53) for (w in 150..l step 47) {
            val b = BoxSize(l, w)
            for (v in Packer.auto(b).variants) {
                val m = Layout.interlock(v, b) ?: continue
                assertTrue("$l×$w", Layout.bond(m, v, b) >= Layout.BOND_MIN)
                assertTrue("$l×$w", Layout.unsupported(m, v, b).isEmpty())
            }
        }
    }

    @Test
    fun simpleLayoutsFirst() {
        // Серед найбільших — спершу найпростіша; «візерунків» понад 3 блоки без потреби не буває першими.
        for (l in 150..700 step 37) for (w in 120..l step 41) {
            val r = Packer.auto(BoxSize(l, w))
            val blocks = r.variants.map { Layout.blocks(it, BoxSize(l, w)) }
            assertEquals("$l×$w", blocks.sorted(), blocks)
        }
    }

    /** Перевірка накладань «розгорткою» знаходить те саме, що й перебір усіх пар. */
    @Test fun overlapSweepMatchesAllPairs() {
        val box = BoxSize(300, 200)
        val rnd = java.util.Random(7)
        repeat(200) {
            val list = List(12) { Placed(rnd.nextInt(1000) - 50, rnd.nextInt(700) - 50, rnd.nextBoolean()) }
            val naive = HashSet<Int>()
            for (i in list.indices) for (j in i + 1 until list.size) {
                val a = list[i]; val b = list[j]
                if (a.x < b.x + b.sx(box) && b.x < a.x + a.sx(box) && a.y < b.y + b.sy(box) && b.y < a.y + a.sy(box)) { naive += i; naive += j }
            }
            assertEquals(naive, Layout.check(list, box, 0).overlapping)
        }
    }

    /** Дрібнота (тисячі в шарі) рахується швидко — сіткою, без довгого перебору. */
    @Test fun tinyBoxesAreFast() {
        val t = System.currentTimeMillis()
        val r = Packer.auto(BoxSize(10, 10))
        assertEquals(9600, r.count)
        assertTrue(System.currentTimeMillis() - t < 2000)
    }

    /** Тягнеш коробку в сусіда — вона впирається й не налазить; через ряд у вільну щілину — переноситься. */
    @Test fun dragStopsAtNeighbours() {
        val box = BoxSize(300, 200)
        val row = listOf(Placed(0, 0, false), Placed(300, 0, false), Placed(600, 0, false))
        // Другу тягнемо праворуч крізь третю — зупиняється впритул (щілини немає, лишається на місці).
        val stuck = Layout.slide(row, 1, row[1], Placed(450, 0, false), box, 0)
        assertEquals(row[1], stuck)
        // Першу тягнемо вниз-праворуч навскіс у другу — по x упирається, по y їде.
        val slid = Layout.slide(row, 0, row[0], Placed(100, 150, false), box, 0)
        assertEquals(Placed(0, 150, false), slid)
        assertTrue(Layout.check(row.toMutableList().also { it[0] = slid }, box, 0).overlapping.isEmpty())
        // Третю переносимо через ряд на вільне місце внизу — можна.
        val jump = Layout.slide(row, 2, row[2], Placed(0, 500, false), box, 0)
        assertEquals(Placed(0, 500, false), jump)
        // За край палети без звису не виїжджає.
        val edge = Layout.slide(row, 2, row[2], Placed(1000, 0, false), box, 0)
        assertEquals(1200, edge.x + edge.sx(box))
        // Випадкові ривки — жодного накладання.
        val rnd = java.util.Random(3)
        var cur = listOf(Placed(0, 0, false), Placed(300, 0, false), Placed(0, 200, false), Placed(300, 200, false), Placed(700, 400, true))
        repeat(2000) {
            val i = rnd.nextInt(cur.size)
            val p = cur[i]
            val to = Layout.snap(cur, i, p.x + rnd.nextInt(301) - 150, p.y + rnd.nextInt(301) - 150, p.rotated, box, 0)
            cur = cur.toMutableList().also { it[i] = Layout.slide(cur, i, p, to, box, 0) }
            val c = Layout.check(cur, box, 0)
            assertTrue(c.overlapping.isEmpty() && c.outside.isEmpty())
        }
    }

    /** «Довгий товар»: рівні 1,99 м — без перемикача не лягають, з ним — уздовж, кінці виступають порівну. */
    @Test fun longItemLiesAlong() {
        val box = BoxSize(1990, 50)
        assertEquals(0, Packer.auto(box, 0).count)
        assertEquals(0, Packer.auto(box, 0, long = false).count)
        val reach = Packer.longReach(box, 0)
        assertEquals(395, reach)
        val r = Packer.auto(box, 0, long = true)
        assertEquals(16, r.count)
        assertTrue(r.usesOverhang)
        val l = r.variants.first()
        // Кінці — порівну з обох боків, упоперек — у межах палети.
        assertTrue(l.all { it.x == -395 && it.x + it.sx(box) == 1595 && it.y >= 0 && it.y + it.sy(box) <= 800 })
        assertTrue(Layout.check(l, box, 0, overX = reach).ok)
        // Без перемикача та сама розкладка — червона (як і було).
        assertEquals(l.size, Layout.check(l, box, 0).outside.size)
        // Поворот упоперек — ні: 0,80 м не перевищувати.
        assertNull(Layout.freeSpot(l, box, 0, preferRotated = true, onlyPreferred = true, overX = reach))
        // Тягнеш — упирається в край виступу, не далі.
        val moved = Layout.slide(l.drop(1), 0, l[1], Placed(-600, l[1].y, false), box, 0, reach)
        assertEquals(-395, moved.x)
    }

    /** Довше за 2,50 м не кладеться навіть як довгий товар; коротше за палету — перемикач нічого не міняє. */
    @Test fun longItemLimits() {
        assertEquals(0, Packer.longReach(BoxSize(2600, 50), 0))
        assertEquals(0, Packer.auto(BoxSize(2600, 50), 0, long = true).count)
        assertEquals(650, Packer.longReach(BoxSize(2500, 50), 0))
        val short = BoxSize(400, 300)
        assertEquals(0, Packer.longReach(short, 0))
        assertEquals(Packer.auto(short, 0), Packer.auto(short, 0, long = true))
        assertEquals(Packer.auto(short, 20), Packer.auto(short, 20, long = true))
    }

    /**
     * Неповний шар — чесно: стоячи «скільки пускає вага» не виграє в лежачих повних шарів. Рівні 1,20 × 0,10 × 0,06,
     * 10 кг, 700 кг: стоячи — неповний шар 70, на боці — 5 повних шарів по 13 = 65 → кладу, а не ставлю.
     */
    @Test fun partialLayerDoesNotWinOverFullLayers() {
        val ranked = Orient.rank(1200, 100, 60, arrows = false, overhang = 0, heightLimitMm = 1800, boxG = 10_000, weightLimitG = 700_000, palletG = 0)
        val first = ranked.first()
        assertTrue(!first.partial)
        assertTrue(first.orientation.index != 2)
        assertEquals(65, first.total)
        // Стоячи лишається на вибір («Перекинути коробки»), лише не найкращим.
        assertTrue(ranked.any { it.orientation.index == 2 && it.partial && it.auto.count > 0 })
        // Повного шару немає ніде — тоді неповний рахується як і раніше (найбільше штук, за рівності — як вписали).
        val heavy = Orient.rank(1200, 100, 60, arrows = false, overhang = 0, heightLimitMm = 1800, boxG = 100_000, weightLimitG = 700_000, palletG = 0)
        assertEquals(7, heavy.first().total)
        assertEquals(0, heavy.first().orientation.index)
    }

    /** Без «Довгого товару» звичайні перевірки — точно ті самі, що були (виступ по довжині = звичайний виступ). */
    @Test fun overXDefaultsToOverhang() {
        val box = BoxSize(300, 200)
        val rnd = java.util.Random(11)
        repeat(300) {
            val l = List(rnd.nextInt(8) + 1) { Placed(rnd.nextInt(1300) - 60, rnd.nextInt(900) - 60, rnd.nextBoolean()) }
            for (oh in listOf(0, 20, 50)) assertEquals(Layout.check(l, box, oh), Layout.check(l, box, oh, overX = oh))
        }
    }
}
