package com.blacklaunch.intrivo.scan

import com.blacklaunch.intrivo.calc.Pallets
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/*
 * Розбір фото преадвайсу: слова, які розпізнав ML Kit (текст і де він на фото), — у номер PA, вагу, сторінку й
 * рядки таблиці (SKU, опис, кількість, формат упаковки, одиниць на палеті). Чистий Kotlin, з тестами.
 *
 * Як шукаємо рядок таблиці: «якір» — формат упаковки «1P-32B-15E». Ліворуч від нього в тому ж ряду — кількість
 * («59E»), ще лівіше — SKU, номер рядка й опис; праворуч — «Eaches per Pallet» («480E»), ним і перевіряємо:
 * коробки × одиниці мають дати саме стільки.
 */

/** Слово з фото: текст, центр і розмір (у пікселях фото, яке вже стоїть рівно). */
data class OcrWord(
    val text: String, val cx: Float, val cy: Float, val w: Float, val h: Float,
    /** Нахил рядка ML Kit, у якому слово (градуси); NaN — невідомо. З нього рахуємо вигин аркуша. */
    val tilt: Float = Float.NaN,
    /** Скільки літер у тому рядку ML Kit — довші рядки дають точніший нахил. */
    val lineLen: Int = 0,
)

/** Штрихкод з фото: значення й висота центру. */
data class OcrCode(val value: String, val cy: Float)

data class ScanLine(
    /** Номер рядка в преадвайсі (10, 20, 30…); 0 — не прочитався. */
    val lineNo: Int,
    val sku: String,
    val description: String,
    /** Кількість за преадвайсом; 0 — не прочиталась. */
    val qty: Long,
    val unitsPerBox: Long,
    val boxesPerPallet: Long,
    /** «Eaches per Pallet» з преадвайсу — для перевірки; null — не прочиталось. */
    val eachesPerPallet: Long?,
    /**
     * Де рядок на фото: ліво, верх, право, низ — у пікселях фото, повернутого на нахил тексту (`angle` розбору; з
     * 0.9.4.3 AdviceReader так фото й зберігає). Усе 0 — невідомо.
     */
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
    /** Інші pack-config того самого рядка (рядок під ним без свого SKU, напр. запасний «1P-99999B-1E»). */
    val alts: List<PackAlt> = emptyList(),
    /** Те саме SKU прочитано ще на іншому рядку з іншим описом (з 0.8) — мабуть, SKU прочитано не так. */
    val twin: Boolean = false,
    /** «NEW PRODUCT» у стовпчику «New product» (з 0.9): товару ще нема в базі — картку заповнюють в INTAKE. */
    val newProduct: Boolean = false,
) {
    /** Усі варіанти упаковки: основний першим. */
    val configs: List<PackAlt> get() = listOf(PackAlt(boxesPerPallet, unitsPerBox, eachesPerPallet ?: 0)) + alts

    /** Заглушка нового продукту (9999) — упаковку треба вписати самому. */
    val placeholder: Boolean get() = unitsPerBox >= PackAlt.PLACEHOLDER_MIN || boxesPerPallet >= PackAlt.PLACEHOLDER_MIN

    /** Камера щось прочитала не так: коробки × одиниці ≠ одиниць на палеті, або кількості немає. */
    val suspicious: Boolean
        get() = twin || qty <= 0 || (!placeholder && eachesPerPallet != null && eachesPerPallet != unitsPerBox * boxesPerPallet)
}

/** Варіант упаковки рядка: коробок на палеті, одиниць у коробці, одиниць на палеті (0 — не прочиталось). */
data class PackAlt(val boxes: Long, val units: Long, val eaches: Long) {
    val placeholder: Boolean get() = boxes >= PLACEHOLDER_MIN || units >= PLACEHOLDER_MIN

    companion object {
        /** «9999», «99999» — заглушки нового продукту чи запасного формату. */
        const val PLACEHOLDER_MIN = 9999L

        /** «40,30,1200;99999,1,99999» — як зберігаємо в базі. */
        fun format(list: List<PackAlt>): String = list.joinToString(";") { "${it.boxes},${it.units},${it.eaches}" }

        fun parse(text: String): List<PackAlt> = text.split(';').mapNotNull { part ->
            val n = part.split(',').map { it.trim().toLongOrNull() ?: return@mapNotNull null }
            if (n.size == 3 && n[0] > 0 && n[1] > 0) PackAlt(n[0], n[1], n[2]) else null
        }
    }
}

data class AdviceScan(
    val number: String?,
    val weightKg: Double?,
    val page: Int?,
    val pages: Int?,
    val lines: List<ScanLine>,
) {
    /** Наскільки фото схоже на преадвайс (щоб вибрати, як його повернути). */
    val score: Int get() = lines.size * 10 + (if (number != null) 5 else 0) + (if (weightKg != null) 2 else 0) + (if (page != null) 1 else 0)
}

object AdviceParser {
    private val CONFIG = Regex("""(\d{1,3})\s*P\s*[-–—_~]?\s*(\d{1,6})\s*B\s*[-–—_~]?\s*(\d{1,6})\s*E""", RegexOption.IGNORE_CASE)
    /** «1P-18-5000E»: «B» прочитано як «8» (з 0.9.4.3) — приймаємо, лише якщо сходиться з «Eaches per Pallet». */
    private val CONFIG8 = Regex("""(\d{1,3})\s*P\s*[-–—_~]?\s*(\d{1,5})8\s*[-–—_~]\s*(\d{1,6})\s*E""", RegexOption.IGNORE_CASE)

    /** Формати упаковки в тексті ряду: звичайні й з «8» замість «B» (лише там, де звичайного нема). */
    private fun configs(norm: String): List<Pair<MatchResult, Boolean>> {
        val plain = CONFIG.findAll(norm).toList()
        val eight = CONFIG8.findAll(norm).filter { e -> plain.none { it.range.first <= e.range.last && e.range.first <= it.range.last } }
        return (plain.map { it to false } + eight.map { it to true }).sortedBy { it.first.range.first }
    }
    private val EACHES = Regex("""^(\d{1,8})E$""", RegexOption.IGNORE_CASE)

    /** Кількість: OCR інколи читає «E» як «F». */
    private val QTY = Regex("""^(\d{1,8})[EF]$""", RegexOption.IGNORE_CASE)
    /** Кількість без «E» (з'їла сіра заливка рядка): лише в одному місці — одразу перед SKU-P, див. [line]. */
    private val BARE_QTY = Regex("""^\d{1,6}$""")
    private val SKU_P = Regex("""^\d{6,14}P$""", RegexOption.IGNORE_CASE)
    private val SKU = Regex("""^\d{6,14}$""")
    private val LINE_NO = Regex("""^\d{1,4}$""")
    private val HEADER_WORDS = Regex("""\bSKU\b|Description|Eaches""", RegexOption.IGNORE_CASE)
    private val NEW_PRODUCT = Regex("""NEW\s*PRODU[CG]T""", RegexOption.IGNORE_CASE)
    /**
     * Номер PA без підпису «Pre Advice» — 10 цифр (з 0.9.1 без прив'язки до «470…»: початок може змінитись). Штрихкод
     * товару (EAN 13 / UPC 12 цифр) номером PA не стає.
     */
    private val PA_LIKE = Regex("""(?<!\d)(\d{10})(?!\d)""")
    private val PA_DIGITS = Regex("""^\d{10}$""")
    private const val HEAD_ROWS = 4
    /** «Pre Advice 470041 0084»: OCR буває рве номер пробілом (з 0.9.4.3) — склеюємо. */
    private val NUMBER = Regex("""Pre\s*-?\s*Advi[cs]e\D{0,8}?(\d{6,14}(?: \d{2,8})?)""", RegexOption.IGNORE_CASE)
    /** SKU з літерами (пакування: «BOX09H», «BEUTEL2») — лише першим словом лінії, і літери, і цифри. */
    private val SKU_ALNUM = Regex("""^(?=.*\d)(?=.*[A-Z])[A-Z0-9]{4,14}$""")
    private val WEIGHT = Regex("""(\d[\d\s.,]{0,12}\d|\d)\s*kg""", RegexOption.IGNORE_CASE)
    private val PAGE = Regex("""page\s*(\d{1,3})\s*(?:/|of|z|з|із)\s*(\d{1,3})""", RegexOption.IGNORE_CASE)

    /** Слово в ряду: текст і з якого символу ряду починається. */
    private class Token(val word: OcrWord, val x: Float, val start: Int, val y: Float = word.cy, val side: Boolean = false) {
        val end: Int get() = start + word.text.length
        /** Ширина й висота слова вздовж тексту: на фото боком рамка ML Kit — навпаки. */
        val tw: Float get() = if (side) word.h else word.w
        val th: Float get() = if (side) word.w else word.h
    }

    /** Текст на фото майже боком (≈ 90°): ширина й висота рамок слів міняються місцями. */
    private fun side(angle: Float) = abs(sin(Math.toRadians(angle.toDouble()))) > 0.7

    /** Медіана висоти тексту (вздовж рядка, а не рамки на фото). */
    private fun textHeight(words: List<OcrWord>, angle: Float): Float {
        val sw = side(angle)
        return words.map { if (sw) it.w else it.h }.sorted().let { if (it.isEmpty()) 1f else it[it.size / 2] }.coerceAtLeast(1f)
    }

    private class Row(val tokens: List<Token>, val text: String, val y: Float)


    /**
     * [angle] — нахил тексту на фото (градуси, за годинниковою стрілкою), як його дає ML Kit: перед тим як ділити
     * слова на ряди, повертаємо їх назад, щоб трохи криве фото не змішувало сусідні рядки таблиці.
     */
    fun parse(words: List<OcrWord>, codes: List<OcrCode> = emptyList(), angle: Float = 0f): AdviceScan {
        val rows = rows(words.filter { it.text.isNotBlank() }, angle)
        val all = rows.joinToString("\n") { it.text }
        val h = textHeight(words, angle)

        val bands = bands(words.filter { it.text.isNotBlank() }, rows, angle, h)
        val lines = mergeAlts(bands.mapNotNull { line(it, bands, h) }, h)
        val skus = lines.map { it.sku }.filter { it.isNotEmpty() }.toSet()
        val digitCodes = codes.map { it.copy(value = it.value.trim()) }.filter { SKU.matches(it.value) }

        // Без підпису «Pre Advice» номер шукаємо лише на сторінці з таблицею (з 0.9.1): на фото наклейки чи товару
        // штрихкод — це EAN товару, а не PA (так з'являлись картки «PA 045242368303»).
        val table = lines.isNotEmpty()
        val number = NUMBER.find(all)?.groupValues?.get(1)?.replace(" ", "")?.takeIf { it.length <= 14 }
            ?: digitCodes.filter { table && PA_DIGITS.matches(it.value) && it.value !in skus }.minByOrNull { it.cy }?.value
            // Підпис «Pre Advice» обрізаний на фото («…e 4700419345», з 0.8): номер PA — 10 цифр у шапці, не SKU.
            ?: rows.take(HEAD_ROWS).flatMap { r -> PA_LIKE.findAll(r.text).map { it.groupValues[1] } }.firstOrNull { table && it !in skus }
        val weight = WEIGHT.find(all)?.groupValues?.get(1)?.let(::weight)
        val page = PAGE.find(all)
        return AdviceScan(
            number = number,
            weightKg = weight,
            page = page?.groupValues?.get(1)?.toIntOrNull(),
            pages = page?.groupValues?.get(2)?.toIntOrNull(),
            // Штрихкоди читаються надійніше за текст: SKU, у якому OCR помилився на цифру-дві, — виправляємо.
            lines = newProducts(twins(lines.map { l -> l.copy(sku = fixSku(l.sku, digitCodes.map { it.value }, number)) }), rows, h),
        )
    }

    /** «NEW PRODUCT» у межах рядка таблиці (від його верху до низу, з запасом пів рядка тексту). */
    private fun newProducts(lines: List<ScanLine>, rows: List<Row>, h: Float): List<ScanLine> {
        // Висота — вирівняна (без нахилу), як і рамка рядка (з 0.9.4.3).
        // Заголовок таблиці / легенда («SKU … Description … New product») — не позначка рядка (0.9.3).
        val marks = rows.filter { NEW_PRODUCT.containsMatchIn(it.text) && !HEADER_WORDS.containsMatchIn(it.text) }
            .map { r -> r.tokens.filter { it.word.text.uppercase().startsWith("NEW") }.ifEmpty { r.tokens }.map { it.y }.average().toFloat() }
        if (marks.isEmpty()) return lines
        // Кожна позначка — лише одному, найближчому рядку (до 0.9.3 позначка між рядками ставила обидва).
        fun gap(l: ScanLine, y: Float) = when { y < l.top -> l.top - y; y > l.bottom -> y - l.bottom; else -> 0f }
        val marked = marks.mapNotNull { y ->
            lines.withIndex().filter { (_, l) -> l.bottom > l.top && gap(l, y) <= h / 2 }
                .minByOrNull { (_, l) -> gap(l, y) * 1000 + kotlin.math.abs((l.top + l.bottom) / 2 - y) }?.index
        }.toSet()
        return lines.mapIndexed { i, l -> if (i in marked) l.copy(newProduct = true) else l }
    }

    /** Однакове SKU на кількох рядках з різними описами — позначаємо «перевір» (з 0.8). */
    fun twins(lines: List<ScanLine>): List<ScanLine> {
        val bad = lines.filter { it.sku.isNotEmpty() }.groupBy { it.sku }
            .filter { (_, g) -> g.size > 1 && g.map { it.description.trim().lowercase() }.distinct().size > 1 }.keys
        return lines.map { if (it.sku in bad) it.copy(twin = true) else it }
    }

    /** Слова — у ряди: спершу вирівнюємо нахил, потім групуємо за висотою (ряд — у межах пів рядка тексту). */
    private fun rows(words: List<OcrWord>, angle: Float): List<Row> {
        if (words.isEmpty()) return emptyList()
        val a = Math.toRadians(angle.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        data class P(val w: OcrWord, val x: Float, val y: Float)
        val pts = words.map { P(it, it.cx * c + it.cy * s, -it.cx * s + it.cy * c) }.sortedBy { it.y }
        val h = textHeight(words, angle)
        val tol = h * 0.55f
        val groups = mutableListOf<MutableList<P>>()
        for (p in pts) {
            val last = groups.lastOrNull()
            if (last != null && abs(last.map { it.y }.average().toFloat() - p.y) <= tol) last += p else groups += mutableListOf(p)
        }
        return groups.map { g ->
            val sorted = g.sortedBy { it.x }
            val sb = StringBuilder()
            val tokens = sorted.map { p ->
                if (sb.isNotEmpty()) sb.append(' ')
                Token(p.w, p.x, sb.length, p.y, side(angle)).also { sb.append(p.w.text) }
            }
            Row(tokens, sb.toString(), g.map { it.y }.average().toFloat())
        }
    }

    /**
     * Лінії таблиці (з 0.9.4.3). Клітинки однієї лінії стоять на різній висоті (кількість нижче за формат, SKU — під
     * штрихкодом), тож групування «по висоті з допуском пів рядка» рвало лінію на шматки: рамка лягала на пів лінії,
     * SKU чи кількість губились або бралися з сусідньої. Тепер «якір» лінії — формат упаковки, а лінія — усе від трохи
     * вище якоря до трохи вище наступного. Другий формат одразу під якорем (запасний «1P-99999B-1E») — окрема коротка
     * смуга лише з його слів, її приєднує [mergeAlts].
     */
    private fun bands(words: List<OcrWord>, rows: List<Row>, angle: Float, h: Float): List<Row> {
        val a = Math.toRadians(angle.toDouble())
        val c = cos(a).toFloat()
        val s = sin(a).toFloat()
        fun ry(w: OcrWord) = -w.cx * s + w.cy * c
        fun rx(w: OcrWord) = w.cx * c + w.cy * s
        // Вигнутий аркуш: місцевий нахил рядків змінюється вздовж лінії. Нахил (після вирівнювання) як функцію x —
        // квадратною параболою за рядками ML Kit, а зсув по висоті — її інтеграл: на ньому лінії «випрямляються».
        val bend = bend(words, angle, ::rx)
        fun by(w: OcrWord) = ry(w) - bend(rx(w))
        // Якорі: висота слів самого формату (у ряду може бути й два формати, якщо лінії злиплись).
        val anchors = rows.flatMap { r ->
            val norm = r.text.map { if (it == 'O' || it == 'o') '0' else it }.joinToString("")
            configs(norm).map { it.first }.mapNotNull { m ->
                val ts = r.tokens.filter { it.end > m.range.first && it.start <= m.range.last }
                if (ts.isEmpty()) null else ts.map { by(it.word) }.average().toFloat()
            }.toList()
        }.sorted().distinctBy { (it / (h * 0.5f)).toInt() }
        if (anchors.isEmpty()) return emptyList()
        // Запасний формат — менше ніж 3 рядки тексту під попереднім якорем.
        val alt = anchors.mapIndexed { i, y -> i > 0 && y - anchors[i - 1] < h * 3f }
        val mains = anchors.filterIndexed { i, _ -> !alt[i] }
        val pitch = mains.zipWithNext { x, y -> y - x }.sorted().let { if (it.isEmpty()) h * 7f else it[it.size / 2] }
        val up = h * 1.2f
        val down = maxOf(pitch - up, h * 2f)
        val groups = anchors.map { mutableListOf<OcrWord>() }
        for (w in words) {
            val y = by(w)
            val near = anchors.indices.filter { alt[it] && abs(anchors[it] - y) <= h * 0.6f }.minByOrNull { abs(anchors[it] - y) }
            if (near != null) { groups[near] += w; continue }
            val k = mains.indices.lastOrNull { mains[it] - up <= y } ?: continue
            if (y > mains[k] + down) continue
            groups[anchors.indexOf(mains[k])] += w
        }
        return groups.mapIndexedNotNull { i, g ->
            if (g.isEmpty()) return@mapIndexedNotNull null
            val sb = StringBuilder()
            val tokens = g.sortedBy { rx(it) }.map { w ->
                if (sb.isNotEmpty()) sb.append(' ')
                Token(w, rx(w), sb.length, ry(w), side(angle)).also { sb.append(w.text) }
            }
            Row(tokens, sb.toString(), anchors[i])
        }
    }

    /**
     * Зсув по висоті через вигин аркуша: f(x) = ∫ tg(нахил(x) − [angle]) dx, нахил — парабола за рядками ML Kit
     * (від 6 літер, вага — довжина). Мало рядків чи майже рівно — 0.
     */
    private fun bend(words: List<OcrWord>, angle: Float, rx: (OcrWord) -> Float): (Float) -> Float {
        val pts = words.filter { !it.tilt.isNaN() && it.lineLen >= 6 }
            .map { Triple(rx(it).toDouble(), Math.tan(Math.toRadians((wrap(it.tilt - angle)).toDouble())), it.lineLen.toDouble()) }
            .filter { abs(it.second) < 0.35 }
        if (pts.size < 12) return { 0f }
        val x0 = pts.minOf { it.first }
        val span = (pts.maxOf { it.first } - x0).coerceAtLeast(1.0)
        // Найменші квадрати для t = a + b·u + c·u², u = (x − x0) / span.
        val m = Array(3) { DoubleArray(3) }
        val v = DoubleArray(3)
        for ((x, t, wgt) in pts) {
            val u = (x - x0) / span
            val f = doubleArrayOf(1.0, u, u * u)
            for (i in 0..2) { v[i] += wgt * f[i] * t; for (j in 0..2) m[i][j] += wgt * f[i] * f[j] }
        }
        val k = solve3(m, v) ?: return { 0f }
        if (abs(k[1]) + abs(k[2]) < 0.01) return { 0f }
        return { x ->
            val u = ((x - x0) / span).coerceIn(-0.2, 1.2)
            (span * (k[0] * u + k[1] * u * u / 2 + k[2] * u * u * u / 3)).toFloat()
        }
    }

    /** Кут у межах −180..180. */
    private fun wrap(a: Float): Float { var x = a % 360f; if (x > 180f) x -= 360f; if (x < -180f) x += 360f; return x }

    private fun solve3(m: Array<DoubleArray>, v: DoubleArray): DoubleArray? {
        fun det(a: Array<DoubleArray>) = a[0][0] * (a[1][1] * a[2][2] - a[1][2] * a[2][1]) -
            a[0][1] * (a[1][0] * a[2][2] - a[1][2] * a[2][0]) + a[0][2] * (a[1][0] * a[2][1] - a[1][1] * a[2][0])
        val d = det(m)
        if (abs(d) < 1e-12) return null
        return DoubleArray(3) { col -> det(Array(3) { r -> DoubleArray(3) { c -> if (c == col) v[r] else m[r][c] } }) / d }
    }

    /** OCR плутає O і 0, l/I і 1 — у числах виправляємо (у словах не чіпаємо). */
    private fun digits(t: String): String = t.map {
        when (it) {
            'O', 'o', 'D', 'Q' -> '0'
            'l', 'I', '|', 'i' -> '1'
            'B' -> '8'
            'S' -> '5'
            'Z' -> '2'
            else -> it
        }
    }.joinToString("")

    /** «|6E»: риска перед числом — межа клітинки таблиці, а не «1» (з 0.9.4.3). */
    private fun isSkuP(t: Token) = SKU_P.matches(digits(t.word.text.dropLast(1)) + t.word.text.takeLast(1))

    private fun qtyOf(t: Token) = QTY.find(digits(t.word.text.trim('|', '[', ']', '!').trimEnd('.', ',', '/', ':', ';')).replace(" ", ""))?.groupValues?.get(1)?.toLongOrNull()

    private fun line(row: Row, rows: List<Row>, h: Float): ScanLine? {
        // Для пошуку формату — копія тексту ряду з виправленими O→0 (довжина та сама, тож позиції збігаються).
        val norm = row.text.map { if (it == 'O' || it == 'o') '0' else it }.joinToString("")
        val (m, eight) = configs(norm).firstOrNull() ?: return null
        val boxes0 = m.groupValues[2].toLongOrNull() ?: return null
        val units0 = m.groupValues[3].toLongOrNull() ?: return null
        if (boxes0 <= 0 || units0 <= 0) return null
        val before = row.tokens.filter { it.end <= m.range.first }
        val after = row.tokens.filter { it.start > m.range.last }

        fun eaches(t: Token) = EACHES.find(digits(t.word.text.trimEnd('.', ',')).replace(" ", ""))?.groupValues?.get(1)?.toLongOrNull()
        var qtyToken = before.lastOrNull { qtyOf(it) != null }
        // У клітинці «Qty Due» число часто надруковане трохи нижче (чи вище) за решту рядка — шукаємо його в сусідніх
        // рядах, під тією ж колонкою: між SKU і форматом упаковки.
        if (qtyToken == null) {
            val configX = row.tokens.firstOrNull { it.end > m.range.first }?.x ?: Float.MAX_VALUE
            val skuX = row.tokens.firstOrNull { SKU.matches(digits(it.word.text)) }?.x ?: Float.MIN_VALUE
            qtyToken = rows.filter { it !== row && abs(it.y - row.y) <= h * 2.2f && CONFIG.find(it.text) == null }
                .sortedBy { abs(it.y - row.y) }
                .firstNotNullOfOrNull { r -> r.tokens.lastOrNull { it.x > skuX && it.x < configX && qtyOf(it) != null } }
        }
        // Сіра заливка рядка «з'їдає» літеру E («25E» → «25», з 0.9.6.1): голе число одразу перед SKU-P, після опису
        // (слово перед ним — з літерами), — теж кількість.
        var bareQty: Long? = null
        if (qtyToken == null) {
            val core = before.filterNot { isSkuP(it) }
            val last = core.lastOrNull()
            val skuAt = core.indexOfFirst { SKU.matches(digits(it.word.text)) }
            val at = core.size - 1
            val prev = core.getOrNull(at - 1)?.word?.text.orEmpty()
            val bare = last?.word?.text?.trim('|', '[', ']', '!', '.', ',')
            if (bare != null && BARE_QTY.matches(bare) && skuAt >= 0 && at >= skuAt + 2 && prev.any { it.isLetter() }) {
                qtyToken = last
                bareQty = bare.toLongOrNull()
            }
        }
        val qty = bareQty ?: qtyToken?.let(::qtyOf) ?: 0
        // «40E8960E»: кількість у форматі злиплась з «Eaches per Pallet» в одне слово — решта слова після формату.
        val glued = row.tokens.firstOrNull { it.start <= m.range.last && it.end > m.range.last + 1 }
            ?.let { t -> EACHES.find(digits(t.word.text.substring(m.range.last + 1 - t.start).trimEnd('.', ',')))?.groupValues?.get(1)?.toLongOrNull() }
        val per = glued ?: after.firstNotNullOfOrNull(::eaches)
        if (eight && per != boxes0 * units0) return null
        // «1P-300B-125E = 3750E»: одна цифра формату прочитана не так, а «Eaches per Pallet» її підказує (з 0.9.4.3).
        var boxes = boxes0
        var units = units0
        if (per != null && per > 0 && boxes * units != per && boxes < PackAlt.PLACEHOLDER_MIN && units < PackAlt.PLACEHOLDER_MIN) {
            // Множник 1 нічого не підказує (36 × 1 і «38E» — помилитись могла й сама сума), тоді лишаємо «перевір».
            if (units > 1 && per % units == 0L && oneDigitOff(boxes, per / units)) boxes = per / units
            else if (boxes > 1 && per % boxes == 0L && oneDigitOff(units, per / boxes)) units = per / boxes
        }

        var joinedSku: String? = null
        val left = (if (qtyToken != null && qtyToken in before) before.takeWhile { it !== qtyToken } else before)
            .filterNot(::isSkuP)
        var skuIdx = left.indexOfFirst { SKU.matches(digits(it.word.text)) }
        // SKU розірване пробілом («493250 1963», з 0.9.6.1): шматки — цифри, що разом дають SKU з колонки Pack Config
        // («4932501963P» у тому ж ряду). Склеюємо лише тоді, коли збігається повністю.
        val skuP = before.firstOrNull(::isSkuP)?.let { digits(it.word.text.dropLast(1)) }
        val found = left.getOrNull(skuIdx)?.let { digits(it.word.text) }
        if (skuP != null && found != skuP && left.size >= 2) {
            // Перші два слова — шматки SKU (у будь-якому порядку: на повернутому фото ML Kit буває міняє їх місцями).
            val a = left[0].word.text
            val b = left[1].word.text
            if (a.all { it.isDigit() } && b.all { it.isDigit() } && (a + b == skuP || b + a == skuP)) { joinedSku = skuP; skuIdx = 1 }
        }
        val alnum = skuIdx < 0 && left.firstOrNull()?.word?.text?.let { SKU_ALNUM.matches(it) } == true
        if (alnum) skuIdx = 0
        val sku = when { joinedSku != null -> joinedSku; alnum -> left[0].word.text; skuIdx >= 0 -> digits(left[skuIdx].word.text); else -> "" }
        var rest = if (skuIdx >= 0) left.drop(skuIdx + 1) else left
        val lineNo = rest.firstOrNull()?.takeIf { LINE_NO.matches(digits(it.word.text)) }?.let { digits(it.word.text).toIntOrNull() } ?: 0
        if (lineNo > 0) rest = rest.drop(1)
        val description = rest.joinToString(" ") { it.word.text }.trim().take(80)
        // Рамка лінії (з 0.9.4.3) — у вирівняних координатах (без нахилу фото; фото й зберігається вирівняним), від
        // першого слова лінії до «Eaches per Pallet» (стовпчики правіше — уже не таблиця рядка й лише кривили рамку).
        val perToken = after.firstOrNull { eaches(it) != null } ?: row.tokens.lastOrNull { it.start <= m.range.last }
        val endX = perToken?.x ?: Float.MAX_VALUE
        val ws = (row.tokens.filter { it.x <= endX } + listOfNotNull(qtyToken)).distinct()
        return ScanLine(
            lineNo, sku, description, qty, units, boxes, per,
            left = ws.minOf { it.x - it.tw / 2 }, top = ws.minOf { it.y - it.th / 2 },
            right = ws.maxOf { it.x + it.tw / 2 }, bottom = ws.maxOf { it.y + it.th / 2 },
        )
    }

    /**
     * Рядок преадвайсу — це SKU (штрихкод зліва), а не pack-config: буває, що під основним форматом стоїть ще один
     * (запасний «1P-99999B-1E»). Ряд без SKU, без номера рядка й опису, одразу під рядком з SKU — це варіант того
     * самого рядка, а не новий рядок. Кількість, якої бракувало, беремо з нього; основним лишається справжній
     * формат (не заглушка).
     */
    private fun mergeAlts(lines: List<ScanLine>, h: Float): List<ScanLine> {
        val out = mutableListOf<ScanLine>()
        for (l in lines) {
            val prev = out.lastOrNull()
            val bare = l.sku.isEmpty() && l.lineNo == 0 && l.description.isBlank()
            val near = prev != null && (l.top - prev.bottom) <= h * 3f && l.top >= prev.top
            if (prev == null || !bare || !near || prev.sku.isEmpty()) { out += l; continue }
            val alt = PackAlt(l.boxesPerPallet, l.unitsPerBox, l.eachesPerPallet ?: 0)
            val main = PackAlt(prev.boxesPerPallet, prev.unitsPerBox, prev.eachesPerPallet ?: 0)
            val merged = if (main.placeholder && !alt.placeholder) {
                prev.copy(boxesPerPallet = alt.boxes, unitsPerBox = alt.units, eachesPerPallet = l.eachesPerPallet, alts = listOf(main) + prev.alts)
            } else {
                prev.copy(alts = prev.alts + alt)
            }
            out[out.lastIndex] = merged.copy(
                qty = if (prev.qty > 0) prev.qty else l.qty,
                right = maxOf(prev.right, l.right), bottom = maxOf(prev.bottom, l.bottom),
            )
        }
        return out
    }

    /** Числа відрізняються однією цифрою: зайва, пропущена чи інша («300» і «30», «125» і «126»). */
    private fun oneDigitOff(a: Long, b: Long): Boolean {
        val x = a.toString(); val y = b.toString()
        if (x == y || abs(x.length - y.length) > 1) return false
        if (x.length == y.length) return x.zip(y).count { (p, q) -> p != q } == 1
        val (long, short) = if (x.length > y.length) x to y else y to x
        return long.indices.any { long.removeRange(it, it + 1) == short }
    }

    /** «1089.686» → 1089.686; «1 089,686» → 1089.686. Останній розділювач — десятковий. */
    private fun weight(t: String): Double? {
        val s = t.replace(" ", "")
        val i = s.lastIndexOfAny(charArrayOf('.', ','))
        val plain = if (i < 0) s else s.substring(0, i).filter { it.isDigit() } + "." + s.substring(i + 1).filter { it.isDigit() }
        return plain.toDoubleOrNull()?.takeIf { it > 0 && it < 1_000_000 }
    }

    private fun fixSku(sku: String, codes: List<String>, number: String?): String {
        if (sku.isEmpty() || sku in codes) return sku
        val near = codes.filter { it != number && it.length == sku.length && it.zip(sku).count { (a, b) -> a != b } <= 2 }
        return near.singleOrNull() ?: sku
    }
}
