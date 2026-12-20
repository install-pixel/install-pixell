package com.blacklaunch.intrivo.scan

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/*
 * Розбір інших документів доставки (крок 0 — дампи ML Kit з фото користувача, 12.12):
 *
 * - Наклейка палети (DN label): штрихкод HU ID «900105942-002» (деліверка + номер палети), Delivery Note, таблиця
 *   Pos · Customer Ref (PA) · Cust Mat. Ref (SKU) · Material Description · QTY. На одному фото буває й друга,
 *   обрізана наклейка — її не беремо (рядки без SKU чи кількості відкидаються).
 * - Деліверка (Delivery Note, «Page 1 of 2»): Pos · Item No (SKU), під ним PA · Description · «46 PC» · EAN.
 * - TAG, який друкує термінал після приймання: SKU, QTY, Pack config, Packed on (ONEWAY / CRTN), Receipt id (PA).
 *
 * Чистий Kotlin, з тестами. Нахил вирівнюємо, як у [AdviceParser]: наклейку на палеті завжди знято трохи криво.
 */

enum class DocKind { LABEL, DELIVERY_NOTE, TAG }

/** Рядок документа: позиція, PA, SKU, опис, кількість (0 — не прочиталась). */
data class DocRow(
    val pos: Int,
    val pa: String,
    val sku: String,
    val description: String,
    val qty: Long,
    /** Де рядок на фото (пікселі, як слова OCR): ліво, верх, право, низ. Усе 0 — невідомо. */
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
)

data class DocScan(
    val kind: DocKind,
    /** Номер деліверки (Delivery Note). */
    val deliveryNote: String?,
    /** HU ID наклейки («900105942-002»). */
    val hu: String?,
    val page: Int? = null,
    val pages: Int? = null,
    val rows: List<DocRow>,
    /** TAG: палета (ONEWAY) чи вузик (CRTN). */
    val cart: Boolean = false,
)

/** Штрихкод з місцем (для HU ID і TAG). */
data class OcrCodeAt(val value: String, val cx: Float, val cy: Float)

object DocParser {
    private val HU = Regex("""^(\d{8,10})-(\d{3})$""")
    private val PAGE = Regex("""page\s*(\d{1,3})\s*(?:/|of|z)\s*(\d{1,3})""", RegexOption.IGNORE_CASE)
    private val TAG_SKU = Regex("""(?<!Supplier\s)(?<!Supplier)\bSKU\s*:?\s*([0-9A-Za-z]{4,14})\b""", RegexOption.IGNORE_CASE)
    /** SKU з літерами («BEUTEL2», як у [AdviceParser]). */
    private val SKU_ALNUM = Regex("""^(?=.*\d)(?=.*[A-Z])[A-Z0-9]{4,14}$""")
    private val TAG_QTY = Regex("""\b[QO0]TY\s*:?\s*(\d{1,6})""", RegexOption.IGNORE_CASE)
    private val TAG_RECEIPT = Regex("""Receipt\s*id\s*:?\s*([0-9A-Z]{8,12})""", RegexOption.IGNORE_CASE)
    /** «TAG ID» — OCR читає й «TAG IL», «TAG IC» (з 0.9.4.5). */
    private val TAG_ID = Regex("""TAG\s*I[A-Z1|]?\s*:?\s*(\d{10,20})""", RegexOption.IGNORE_CASE)

    /** Слово: x, y — без нахилу (для рядів і колонок); ox, oy — центр на самому фото (для рамки рядка). */
    private class P(val text: String, val x: Float, val y: Float, val w: Float, val h: Float, val ox: Float = x, val oy: Float = y) {
        val digits: String get() = clean(text)
        val right: Float get() = x + w / 2
    }

    /** Що це за документ (null — не схоже ні на що з відомого). */
    fun kind(words: List<OcrWord>, codes: List<OcrCodeAt> = emptyList()): DocKind? {
        val all = words.joinToString(" ") { it.text }.lowercase()
        return when {
            "tag id" in all || TAG_ID.containsMatchIn(all) || ("receipt id" in all && "pack config" in all) -> DocKind.TAG
            "hu id" in all || "box count" in all || "box c0unt" in all || codes.any { HU.matches(it.value.trim()) } -> DocKind.LABEL
            "delivery note" in all || "dellvery note" in all || "item no" in all -> DocKind.DELIVERY_NOTE
            else -> null
        }
    }

    /** Усі документи на фото (на одному фото буває кілька наклейок). Порожньо — нічого не прочитали. */
    fun parse(words: List<OcrWord>, codes: List<OcrCodeAt> = emptyList(), angle: Float = 0f): List<DocScan> {
        val ws = words.filter { it.text.isNotBlank() }
        return when (kind(ws, codes)) {
            DocKind.TAG -> listOfNotNull(tag(ws, codes, angle))
            DocKind.LABEL -> labels(ws, codes, angle)
            DocKind.DELIVERY_NOTE -> listOfNotNull(deliveryNote(ws, angle))
            null -> emptyList()
        }
    }

    // ——— Спільне ———

    /** Слова — без нахилу (як у [AdviceParser]): x уздовж рядка, y — поперек. */
    private fun level(words: List<OcrWord>, angle: Float): List<P> {
        val a = Math.toRadians(angle.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        return words.map { P(it.text, it.cx * c + it.cy * s, -it.cx * s + it.cy * c, it.w, it.h, it.cx, it.cy) }
    }

    /**
     * OCR плутає O/0, l/1, B/8 тощо — у числах виправляємо. Пробіли й крапки всередині числа прибираємо.
     * «|» на краю слова — лінія клітинки, а не одиниця («|20» — це 20, з 0.9.4.5).
     */
    fun clean(t: String): String = t.trim('|', '[', ']').map {
        when (it) {
            'O', 'o', 'D', 'Q' -> '0'
            'l', 'I', '|', 'i' -> '1'
            'B' -> '8'
            'S', 's' -> '5'
            'Z' -> '2'
            else -> it
        }
    }.joinToString("").filter { it.isDigit() || it.isLetter() }

    private fun isNumber(t: String, len: IntRange) = t.length in len && t.all { it.isDigit() }

    private fun median(v: List<Float>): Float = v.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }

    /** Слова-цифри, розірвані пробілом («49325001 18»), — назад в одне число, якщо вийде SKU / PA на 10 цифр. */
    private fun mergeSplit(ps: List<P>, h: Float): List<P> {
        val out = ps.sortedWith(compareBy({ it.y }, { it.x })).toMutableList()
        var i = 0
        while (i < out.size) {
            val a = out[i]
            val b = out.withIndex().firstOrNull { (j, p) ->
                j != i && abs(p.y - a.y) < h * 0.5f && p.x > a.x && p.x - p.w / 2 - a.right < h * 0.9f
            }
            if (b != null && isNumber(a.digits, 6..9) && isNumber(b.value.digits, 1..4) && (a.digits + b.value.digits).length == 10) {
                val m = P(a.text + b.value.text, (a.x - a.w / 2 + b.value.right) / 2, a.y, b.value.right - (a.x - a.w / 2), a.h, (a.ox + b.value.ox) / 2, a.oy)
                out[i] = m
                out.removeAt(b.index)
            } else {
                i++
            }
        }
        return out
    }

    /**
     * Короткі числа (кількість, позиція), з 0.9.4.5:
     * - «|» на краю — або лінія клітинки, або одиниця: вирішує ширина слова. Ширина цифри — медіана серед чисел фото;
     *   слово вужче за (цифр − ½) ширини цифри — «|» відкидаємо («|20» завширшки у дві цифри — 20), інакше це 1 (120);
     * - число, розірване пробілом («1 20», «1 200»): сусідні слова-числа в одному ряду з проміжком, меншим за цифру, — одне.
     */
    private fun numbers(ps: List<P>, h: Float): List<P> {
        val dw = median(ps.filter { it.text.length in 2..10 && it.text.all(Char::isDigit) }.map { it.w / it.text.length })
        val bar = Regex("""^\|?\d{1,5}\|?$""")
        val out = ps.map { p ->
            if (!bar.matches(p.text) || '|' !in p.text) return@map p
            val core = p.text.trim('|')
            val asOne = p.text.replace('|', '1')
            val t = if (dw > 0f && p.w >= (asOne.length - 0.5f) * dw) asOne else core
            P(t, p.x, p.y, p.w, p.h, p.ox, p.oy)
        }.sortedWith(compareBy({ it.y }, { it.x })).toMutableList()
        if (dw <= 0f) return out
        var i = 0
        while (i < out.size) {
            val a = out[i]
            val b = out.withIndex().firstOrNull { (j, q) ->
                j != i && abs(q.y - a.y) < h * 0.5f && q.x > a.x && q.x - q.w / 2 - a.right in -dw * 0.3f..dw * 0.8f
            }
            if (b != null && a.text.all(Char::isDigit) && b.value.text.all(Char::isDigit) && (a.text + b.value.text).length <= 6) {
                out[i] = P(a.text + b.value.text, (a.x - a.w / 2 + b.value.right) / 2, a.y, b.value.right - (a.x - a.w / 2), a.h, (a.ox + b.value.ox) / 2, a.oy)
                out.removeAt(b.index)
            } else i++
        }
        return out
    }

    /**
     * Позиції деліверки йдуть рівним кроком (10, 20, 30…). Позиція, яку OCR прочитав частково («40» замість «140») чи
     * не прочитав (0), — з сусідніх: лише коли крок видно і прочитане — кінець очікуваного (з 0.9.4.5).
     */
    private fun positions(rows: List<DocRow>): List<DocRow> {
        val sorted = rows.sortedBy { it.top }
        val p = sorted.map { it.pos }
        val step = p.zipWithNext { a, b -> b - a }.filter { it > 0 }.groupingBy { it }.eachCount().filter { it.value >= 2 }.maxByOrNull { it.value }?.key
            ?: return rows
        val fixed = sorted.mapIndexed { i, r ->
            val fromPrev = p.getOrNull(i - 1)?.takeIf { it > 0 }?.plus(step)
            val fromNext = p.getOrNull(i + 1)?.takeIf { it > 0 }?.minus(step)
            val e = when {
                fromPrev != null && fromNext != null -> fromPrev.takeIf { it == fromNext }
                else -> fromPrev ?: fromNext
            } ?: return@mapIndexed r
            if (r.pos == e || e <= 0) r
            else if (r.pos == 0 || e.toString().endsWith(r.pos.toString())) r.copy(pos = e)
            else r
        }
        return rows.map { r -> fixed[sorted.indexOf(r)] }
    }

    /** PA — 10 цифр (4700…, 0180…). */
    /**
     * Число з шапки документа, а не SKU: номер накладної (9 цифр з «9», як у полі накладної) чи дата — «16102026»
     * (ДДММРРРР) або «20261016» (РРРРММДД), рік 2000–2099.
     */
    fun headerNumber(d: String, dn: String? = null): Boolean {
        if (d == dn) return true
        if (d.length == 9 && d.startsWith("9")) return true
        if (d.length != 8) return false
        fun date(dd: Int, mm: Int, yy: Int) = dd in 1..31 && mm in 1..12 && yy in 2000..2099
        val a = d.substring(0, 2).toInt(); val b = d.substring(2, 4).toInt(); val y = d.substring(4).toInt()
        val y2 = d.substring(0, 4).toInt(); val m2 = d.substring(4, 6).toInt(); val d2 = d.substring(6).toInt()
        return date(a, b, y) || date(d2, m2, y2)
    }

    private fun isPa(d: String) = isNumber(d, 10..10) && (d.startsWith("47") || d.startsWith("01"))

    /**
     * PA, яким віримо: що трапились кілька разів; одиничний, на 1–2 цифри відмінний від частого («4700418372» поруч із
     * шістьма «4700413372»), — помилка OCR, його не беремо (він сам підтягнеться до частого в [snapPa]).
     */
    private fun trusted(pas: List<String>): Set<String> {
        val counts = pas.groupingBy { it }.eachCount()
        return counts.keys.filterNot { pa -> counts[pa] == 1 && counts.any { (o, n) -> o != pa && n > 1 && distance(o, pa) <= 2 } }.toSet()
    }

    /** Зіпсований PA («4700418372», «47004133») — до найближчого справжнього з того самого документа. */
    private fun snapPa(d: String, known: Collection<String>): String? {
        if (known.isEmpty()) return null
        if (d in known) return d
        if (!isNumber(d, 6..12)) return null
        val best = known.minByOrNull { distance(it, d) } ?: return null
        return best.takeIf { distance(it, d) <= 3 }
    }

    /** Відстань Левенштейна (короткі рядки). */
    fun distance(a: String, b: String): Int {
        val dp = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = dp[0]
            dp[0] = i
            for (j in 1..b.length) {
                val t = dp[j]
                dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return dp[b.length]
    }

    /** Слова — рядками тексту (ряд — у межах ~пів рядка за висотою), зліва направо. */
    private fun rowsText(ps: List<P>, h: Float): String = ps.sortedBy { it.y }.fold(mutableListOf<MutableList<P>>()) { acc, p ->
        val last = acc.lastOrNull()
        if (last != null && abs(last.map { it.y }.average() - p.y) <= h * 0.6) last += p else acc += mutableListOf(p)
        acc
    }.joinToString("\n") { r -> r.sortedBy { it.x }.joinToString(" ") { it.text } }

    /** Рамка рядка на фото — з усіх його слів (позиція, PA, SKU, опис, кількість). */
    private fun boxed(r: DocRow, words: List<P>): DocRow = if (words.isEmpty()) r else r.copy(
        left = words.minOf { it.ox - it.w / 2 }, top = words.minOf { it.oy - it.h / 2 },
        right = words.maxOf { it.ox + it.w / 2 }, bottom = words.maxOf { it.oy + it.h / 2 },
    )

    // ——— Наклейка палети ———

    private fun labels(words: List<OcrWord>, codes: List<OcrCodeAt>, angle: Float): List<DocScan> {
        val h = median(words.map { it.h }).coerceAtLeast(1f)
        val ps = numbers(mergeSplit(level(words, angle), h), h)
        // Кілька наклейок на фото: кожна починається словом «Consignee» — ділимо фото на смуги за x.
        // «Consignment ID» унизу наклейки — не початок іншої наклейки (з 0.9.4.5: відрізав колонку Pos.).
        val anchors = ps.filter { p ->
            val t = p.text.lowercase()
            t.startsWith("consign") && t.length <= 9 && ps.none { it.text.trim(':').equals("ID", true) && abs(it.y - p.y) < h * 0.6f && it.x > p.x && it.x - p.right < h * 2 }
        }.map { it.x - it.w / 2 }.sorted()
        val bounds = if (anchors.size <= 1) listOf(Float.NEGATIVE_INFINITY) else anchors.fold(mutableListOf<Float>()) { acc, x ->
            if (acc.isEmpty() || x - acc.last() > h * 8) acc += x
            acc
        }
        val found = bounds.mapIndexedNotNull { i, from ->
            val left = if (i == 0) Float.NEGATIVE_INFINITY else from - h * 2
            val right = bounds.getOrNull(i + 1)?.let { it - h * 2 } ?: Float.POSITIVE_INFINITY
            val part = ps.filter { it.x in left..right }
            val partCodes = codes.filter { c ->
                val lv = level(listOf(OcrWord("", c.cx, c.cy, 1f, 1f)), angle).first().x
                lv in left..right
            }
            label(part, partCodes, h)
        }
        // Обрізана сусідня наклейка (без HU ID — штрихкод не влiз у кадр) поруч із цілою — не беремо: її цифри неповні.
        return if (found.any { it.hu != null }) found.filter { it.hu != null } else found.take(1)
    }

    private fun label(ps: List<P>, codes: List<OcrCodeAt>, h: Float): DocScan? {
        val hu = codes.map { it.value.trim() }.firstOrNull { HU.matches(it) }
            ?: ps.map { it.text.replace(" ", "") }.firstOrNull { HU.matches(it) }
        val dnFromHu = hu?.let { HU.find(it)?.groupValues?.get(1) }
        val dn = dnFromHu ?: ps.map { it.digits }.firstOrNull { isNumber(it, 9..9) && it.startsWith("9") }

        val known = trusted(ps.map { it.digits }.filter(::isPa))
        if (known.isEmpty()) return null
        // Колонка PA — середнє x тих, що прочитались цілими; рядки таблиці — за PA (він є в кожному рядку).
        val paX = median(ps.filter { isPa(it.digits) }.map { it.x })
        val colTol = h * 4
        val read = ps.filter { abs(it.x - paX) < colTol }.mapNotNull { p -> snapPa(p.digits, known)?.let { p to it } }
            .sortedBy { it.first.y }
            .fold(mutableListOf<Pair<P, String>>()) { acc, a -> if (acc.isEmpty() || a.first.y - acc.last().first.y > h) acc += a; acc }
        if (read.isEmpty()) return null
        val pitch = read.map { it.first.y }.zipWithNext { a, b -> b - a }.filter { it > h }.let { if (it.isEmpty()) h * 3 else median(it) }
        val anchors = withSkuRows(read, ps, paX, colTol, pitch, h)
        val ys = anchors.map { it.first.y }
        // Колонка QTY: заголовок «QTY» (OCR: «aTY», «OTY») або, якщо не прочитався, «Box count» — вони одна над одною.
        val qtyX = (ps.firstOrNull { it.text.uppercase().let { t -> t.length == 3 && t.endsWith("TY") } }
            ?: ps.firstOrNull { it.text.lowercase() == "box" })?.x ?: Float.NaN
        val top = ys.first() - pitch * 1.2f
        val bottom = ys.last() + pitch * 0.8f
        val skuCands = ps.filter { isSku(it, paX, h) && it.y in top..bottom }
        val skuX = median(skuCands.map { it.x })
        val skus = align(ys, skuCands.filter { abs(it.x - skuX) < colTol }, pitch)
        fun number(q: P) = q.y in top..bottom && isNumber(q.digits, 1..6) && q.x > skuX + h * 4
        val near = ps.filter { q -> number(q) && (qtyX.isNaN() || abs(q.x - qtyX) < h * 3) }
        // Колонка QTY на фото буває похила (перспектива): x уздовж колонки — прямою за тими, що біля заголовка (з 0.9.4.5).
        val colX = column(near, qtyX)
        val qtyCands = if (qtyX.isNaN()) near else ps.filter { q -> number(q) && abs(q.x - colX(q.y)) < h * 2.5f }
        val (qtys, shift) = alignWithShift(ys, qtyCands, pitch)
        // Опис — між SKU і QTY, у тій самій смузі клітинки, що й кількість (обидва — вгорі клітинки).
        val descWords = ps.filter { it.y in top..bottom && it.x > skuX + h * 3 && (qtyX.isNaN() || it.x < colX(it.y) - h * 1.5f) && it !in qtyCands }
        val rows = anchors.mapIndexedNotNull { i, (a, pa) ->
            val sku = skus[i] ?: return@mapIndexedNotNull null
            val posWord = ps.filter { it.x < a.x - a.w / 2 && abs(it.y - a.y) < pitch * 0.45f && isNumber(it.digits, 1..4) }.maxByOrNull { it.x }
            val pos = posWord?.digits?.toIntOrNull() ?: 0
            val descList = descWords.filter { w -> ys.indices.minByOrNull { abs(ys[it] - (w.y + shift)) } == i && abs(ys[i] - (w.y + shift)) < pitch * 0.6f }
            val desc = descList.sortedWith(compareBy({ ((it.y - a.y) / h).toInt() }, { it.x })).joinToString(" ") { it.text }.take(80)
            boxed(DocRow(pos, pa, sku.digits, desc, qtys[i]?.digits?.toLongOrNull() ?: 0), listOfNotNull(a, sku, posWord, qtys[i]) + descList)
        }
        if (rows.isEmpty()) return null
        return DocScan(DocKind.LABEL, dn, hu, rows = rows)
    }

    private fun isSku(p: P, paX: Float, h: Float) = p.x > paX + h && isNumber(p.digits, 8..10) && !isPa(p.digits) && p.digits.startsWith("4")

    /**
     * Рядок, де PA не прочитався, а SKU є (з 0.9.4.5: останній рядок наклейки губився): додаємо рядок за SKU. PA — єдиний
     * на наклейці або той самий, що в сусідів згори й знизу; інакше рядок не вгадуємо.
     */
    private fun withSkuRows(read: List<Pair<P, String>>, ps: List<P>, paX: Float, colTol: Float, pitch: Float, h: Float): List<Pair<P, String>> {
        val ys = read.map { it.first.y }
        val skus = ps.filter { isSku(it, paX, h) && it.y in ys.first() - pitch * 1.6f..ys.last() + pitch * 1.6f }
        if (skus.isEmpty()) return read
        val skuX = median(skus.map { it.x })
        val col = skus.filter { abs(it.x - skuX) < colTol }
        // Зсув SKU відносно PA в рядку (у клітинці SKU буває трохи нижче).
        val off = col.mapNotNull { s -> ys.minByOrNull { abs(it - s.y) }?.let { s.y - it }?.takeIf { abs(it) < pitch * 0.4f } }.let(::median)
        val paW = median(read.map { it.first.w })
        val pas = read.map { it.second }.toSet()
        val added = col.filter { s -> ys.none { abs(it - (s.y - off)) < pitch * 0.5f } }.mapNotNull { s ->
            val y = s.y - off
            val pa = if (pas.size == 1) pas.first() else {
                val up = read.lastOrNull { it.first.y < y }?.second
                val down = read.firstOrNull { it.first.y > y }?.second
                up.takeIf { it != null && it == down }
            } ?: return@mapNotNull null
            P(pa, paX, y, paW, s.h) to pa
        }
        return (read + added).sortedBy { it.first.y }
    }

    /** x колонки на висоті y: пряма за словами колонки (найменші квадрати); менше двох слів — x заголовка. */
    private fun column(ws: List<P>, x0: Float): (Float) -> Float {
        if (ws.size < 2) return { x0 }
        val my = ws.map { it.y }.average(); val mx = ws.map { it.x }.average()
        val d = ws.sumOf { (it.y - my) * (it.y - my) }
        if (d < 1.0) return { mx.toFloat() }
        val k = ws.sumOf { (it.y - my) * (it.x - mx) } / d
        return { y -> (mx + k * (y - my)).toFloat() }
    }

    private fun align(ys: List<Float>, cands: List<P>, pitch: Float): Map<Int, P> = alignWithShift(ys, cands, pitch).first

    /**
     * Колонка — до рядків: у клітинці число буває вгорі, посередині чи внизу, тож шукаємо один зсув для всієї колонки
     * (від −пітча до +пітча), за якого найбільше слів стає точно на рядок; тоді кожному рядку — найближче слово.
     */
    private fun alignWithShift(ys: List<Float>, cands: List<P>, pitch: Float): Pair<Map<Int, P>, Float> {
        if (cands.isEmpty() || ys.isEmpty()) return emptyMap<Int, P>() to 0f
        fun near(y: Float) = ys.indices.minByOrNull { abs(ys[it] - y) }!!
        var best = 0f
        var bestScore = -1.0
        for (k in -20..20) {
            val o = pitch * k / 20f
            val hit = cands.filter { abs(ys[near(it.y + o)] - (it.y + o)) < pitch * 0.25f }.map { near(it.y + o) }
            val score = hit.toSet().size - abs(o) / pitch * 0.01
            if (score > bestScore) { bestScore = score; best = o }
        }
        val out = HashMap<Int, P>()
        for (i in ys.indices) {
            cands.filter { near(it.y + best) == i && abs(ys[i] - (it.y + best)) < pitch * 0.4f }
                .minByOrNull { abs(ys[i] - (it.y + best)) }?.let { out[i] = it }
        }
        return out to best
    }

    // ——— Деліверка ———

    /** «180 PC» одним словом. */
    private val PC_JOINED = Regex("""(\d{1,6})\s*PCS?\.?""", RegexOption.IGNORE_CASE)

    private fun deliveryNote(words: List<OcrWord>, angle: Float): DocScan? {
        val h = median(words.map { it.h }).coerceAtLeast(1f)
        val ps = numbers(mergeSplit(level(words, angle), h), h)
        val text = rowsText(ps, h)
        val page = PAGE.find(text) ?: Regex("""\b(\d{1,2})\s*of\s*(\d{1,2})\b""", RegexOption.IGNORE_CASE).find(text)
        val dn = ps.map { it.digits }.firstOrNull { isNumber(it, 9..9) && it.startsWith("9") }

        val pas = ps.filter { isPa(it.digits) }
        val known = trusted(pas.map { it.digits })
        if (known.isEmpty()) return null
        val paX = median(pas.map { it.x })
        // SKU — у тій самій колонці, що й PA (PA — рядком нижче), але не PA і не EAN (12–13 цифр).
        // Із шапки нічого не беремо (з 0.9.9.3): номер накладної й дата («16102026») стоять у тій самій колонці, що й SKU.
        val skus = ps.filter { abs(it.x - paX) < h * 4 && isNumber(it.digits, 8..10) && !isPa(it.digits) && snapPa(it.digits, known) == null && !headerNumber(it.digits, dn) }
            .sortedBy { it.y }
        if (skus.isEmpty()) return null
        // Один рядок (з 0.9.6.1): кроку нема з чого взяти — рядок накладної = SKU і PA під ним, тож крок ≈ двічі відстань
        // між ними («1191 PC» стоїть на рівні PA, нижче за SKU, і губився з типовим h × 4).
        val single = pas.filter { p -> p.y > skus.first().y && abs(p.x - paX) < h * 4 }.minOfOrNull { it.y - skus.first().y }
            ?.let { maxOf(h * 4, it * 2) } ?: (h * 4)
        val pitch = skus.zipWithNext { a, b -> b.y - a.y }.filter { it > h }.let { if (it.isEmpty()) single else median(it) }
        // «PC» кількості — одразу після числа; «-1 pc» у кінці опису (з 0.9.4.5: «D7490 8x400mm-1 pc» давало 7490) — ні:
        // перед ним не число, а з колонки кількості він лівіше за інші.
        val pcs = ps.filter { it.text.uppercase().let { t -> t == "PC" || t == "PCS" || t == "PC." } }.filter { pc ->
            ps.any { n -> n !== pc && abs(n.y - pc.y) < h * 0.6f && n.right <= pc.x && pc.x - pc.w / 2 - n.right < h * 1.2f && n.text.all { it.isDigit() || it == 'O' } }
        }.let { all -> val far = all.maxOfOrNull { it.x } ?: 0f; all.filter { it.x > far - h * 8 } }

        val rows = skus.map { s ->
            val pa = ps.filter { abs(it.x - paX) < h * 4 && it.y > s.y && it.y - s.y < pitch * 0.8f }
                .mapNotNull { snapPa(it.digits, known) }.firstOrNull() ?: known.first()
            val posWord = ps.filter { it.x < s.x - s.w / 2 && abs(it.y - s.y) < h * 1.2f && isNumber(it.digits, 1..4) }.maxByOrNull { it.x }
            val pos = posWord?.digits?.toIntOrNull() ?: 0
            // «46 PC»: число ліворуч від «PC», найближче до ряду SKU (воно стоїть між SKU і PA).
            // Лише праворуч від SKU: ліворуч — номер позиції (40, 60), його за кількість не беремо (з 0.7.1).
            val qty = pcs.filter { abs(it.y - s.y) < pitch * 0.6f && it.x > s.right }.minByOrNull { abs(it.y - s.y) }?.let { pc ->
                ps.filter { abs(it.y - pc.y) < h * 0.7f && it.x < pc.x && it.x > s.right && isNumber(it.digits, 1..6) }.maxByOrNull { it.x }
            } ?: ps.filter { abs(it.y - s.y) < pitch * 0.6f && it.x > s.right && PC_JOINED.matches(it.text.trim()) }
                .minByOrNull { abs(it.y - s.y) }
                ?.let { w -> P(PC_JOINED.find(w.text.trim())!!.groupValues[1], w.x, w.y, w.w, w.h, w.ox, w.oy) }
            val descList = ps.filter { it.x > s.right + h && abs(it.y - s.y) < h * 1.2f && (qty == null || it.x < qty.x - qty.w) }
            val desc = descList.sortedBy { it.x }.joinToString(" ") { it.text }.take(80)
            boxed(DocRow(pos, pa, s.digits, desc, qty?.digits?.toLongOrNull() ?: 0), listOfNotNull(s, posWord, qty) + descList)
        }
        return DocScan(DocKind.DELIVERY_NOTE, dn, null, page?.groupValues?.get(1)?.toIntOrNull(), page?.groupValues?.get(2)?.toIntOrNull(), positions(rows))
    }

    // ——— TAG ———

    /** SKU з TAG: цифри (з виправленням O/0 тощо) або, якщо з літерами, — як є («BEUTEL2»). Лише літери — обрізане, ні. */
    private fun tagSku(t: String): String? {
        val d = clean(t)
        return when {
            isNumber(d, 6..14) -> d
            SKU_ALNUM.matches(t.uppercase()) -> t.uppercase()
            else -> null
        }
    }

    /**
     * Кількість, коли підпис «Qty:» зім'ятий чи обрізаний: число в колонці значень між рядками «Description» і
     * «Pack config» (з 0.9.4.5, TAG з SKU «BEUTEL2»).
     */
    private fun tagQty(ps: List<P>, h: Float): Long? {
        val desc = ps.firstOrNull { it.text.lowercase().contains("cription") } ?: return null
        val conf = ps.firstOrNull { it.text.lowercase().contains("config") } ?: return null
        if (conf.y - desc.y !in h * 1.2f..h * 5f) return null
        return ps.filter { it.y > desc.y + h * 0.5f && it.y < conf.y - h * 0.5f && it.x > conf.x && isNumber(it.text, 1..6) }
            .minByOrNull { abs(it.y - (desc.y + conf.y) / 2) }?.text?.toLongOrNull()
    }

    private fun tag(words: List<OcrWord>, codes: List<OcrCodeAt>, angle: Float): DocScan? {
        val h = median(words.map { it.h }).coerceAtLeast(1f)
        val ps = level(words, angle)
        // Ряди як текст (дві колонки TAG стоять поруч — регулярки беруть значення одразу після назви поля).
        val text = rowsText(ps, h)
        val sku = TAG_SKU.find(text)?.groupValues?.get(1)?.let(::tagSku)
            ?: codes.map { it.value.trim() }.firstOrNull { isNumber(it, 8..10) || SKU_ALNUM.matches(it) }
        val qty = TAG_QTY.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: tagQty(ps, h) ?: 0
        val pa = TAG_RECEIPT.find(text)?.groupValues?.get(1)?.let(::clean).orEmpty()
        val id = TAG_ID.find(text)?.groupValues?.get(1) ?: codes.map { it.value.trim() }.firstOrNull { isNumber(it, 14..20) }
        if (sku.isNullOrEmpty()) return null
        val cart = text.uppercase().contains("CRTN")
        return DocScan(DocKind.TAG, null, id, rows = listOf(DocRow(0, pa, sku, "", qty)), cart = cart)
    }
}
