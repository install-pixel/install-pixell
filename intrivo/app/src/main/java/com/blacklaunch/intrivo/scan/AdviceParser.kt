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
data class OcrWord(val text: String, val cx: Float, val cy: Float, val w: Float, val h: Float)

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
    /** Де рядок на фото (пікселі, як слова OCR): ліво, верх, право, низ. Усе 0 — невідомо. */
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
    private val EACHES = Regex("""^(\d{1,8})E$""", RegexOption.IGNORE_CASE)

    /** Кількість: OCR інколи читає «E» як «F». */
    private val QTY = Regex("""^(\d{1,8})[EF]$""", RegexOption.IGNORE_CASE)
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
    private val NUMBER = Regex("""Pre\s*-?\s*Advi[cs]e\D{0,8}?(\d{6,14})""", RegexOption.IGNORE_CASE)
    private val WEIGHT = Regex("""(\d[\d\s.,]{0,12}\d|\d)\s*kg""", RegexOption.IGNORE_CASE)
    private val PAGE = Regex("""page\s*(\d{1,3})\s*(?:/|of|z|з|із)\s*(\d{1,3})""", RegexOption.IGNORE_CASE)

    /** Слово в ряду: текст і з якого символу ряду починається. */
    private class Token(val word: OcrWord, val x: Float, val start: Int) {
        val end: Int get() = start + word.text.length
    }

    private class Row(val tokens: List<Token>, val text: String, val y: Float)


    /**
     * [angle] — нахил тексту на фото (градуси, за годинниковою стрілкою), як його дає ML Kit: перед тим як ділити
     * слова на ряди, повертаємо їх назад, щоб трохи криве фото не змішувало сусідні рядки таблиці.
     */
    fun parse(words: List<OcrWord>, codes: List<OcrCode> = emptyList(), angle: Float = 0f): AdviceScan {
        val rows = rows(words.filter { it.text.isNotBlank() }, angle)
        val all = rows.joinToString("\n") { it.text }
        val h = words.map { it.h }.sorted().let { if (it.isEmpty()) 1f else it[it.size / 2] }

        val lines = mergeAlts(rows.mapNotNull { line(it, rows, h) }, h)
        val skus = lines.map { it.sku }.filter { it.isNotEmpty() }.toSet()
        val digitCodes = codes.map { it.copy(value = it.value.trim()) }.filter { SKU.matches(it.value) }

        // Без підпису «Pre Advice» номер шукаємо лише на сторінці з таблицею (з 0.9.1): на фото наклейки чи товару
        // штрихкод — це EAN товару, а не PA (так з'являлись картки «PA 045242368303»).
        val table = lines.isNotEmpty()
        val number = NUMBER.find(all)?.groupValues?.get(1)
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
        // Висота — як у самих слів на фото (рамка рядка теж у цих координатах, без вирівнювання нахилу).
        // Заголовок таблиці / легенда («SKU … Description … New product») — не позначка рядка (0.9.3).
        val marks = rows.filter { NEW_PRODUCT.containsMatchIn(it.text) && !HEADER_WORDS.containsMatchIn(it.text) }
            .map { r -> r.tokens.filter { it.word.text.uppercase().startsWith("NEW") }.ifEmpty { r.tokens }.map { it.word.cy }.average().toFloat() }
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
        val h = words.map { it.h }.sorted()[words.size / 2].coerceAtLeast(1f)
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
                Token(p.w, p.x, sb.length).also { sb.append(p.w.text) }
            }
            Row(tokens, sb.toString(), g.map { it.y }.average().toFloat())
        }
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

    private fun qtyOf(t: Token) = QTY.find(digits(t.word.text.trimEnd('.', ',')).replace(" ", ""))?.groupValues?.get(1)?.toLongOrNull()

    private fun line(row: Row, rows: List<Row>, h: Float): ScanLine? {
        // Для пошуку формату — копія тексту ряду з виправленими O→0 (довжина та сама, тож позиції збігаються).
        val norm = row.text.map { if (it == 'O' || it == 'o') '0' else it }.joinToString("")
        val m = CONFIG.find(norm) ?: return null
        val boxes = m.groupValues[2].toLongOrNull() ?: return null
        val units = m.groupValues[3].toLongOrNull() ?: return null
        if (boxes <= 0 || units <= 0) return null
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
        val qty = qtyToken?.let(::qtyOf) ?: 0
        val per = after.firstNotNullOfOrNull(::eaches)

        val left = (if (qtyToken != null && qtyToken in before) before.takeWhile { it !== qtyToken } else before)
            .filterNot { SKU_P.matches(digits(it.word.text.dropLast(1)) + it.word.text.takeLast(1)) }
        val skuIdx = left.indexOfFirst { SKU.matches(digits(it.word.text)) }
        val sku = if (skuIdx >= 0) digits(left[skuIdx].word.text) else ""
        var rest = if (skuIdx >= 0) left.drop(skuIdx + 1) else left
        val lineNo = rest.firstOrNull()?.takeIf { LINE_NO.matches(digits(it.word.text)) }?.let { digits(it.word.text).toIntOrNull() } ?: 0
        if (lineNo > 0) rest = rest.drop(1)
        val description = rest.joinToString(" ") { it.word.text }.trim().take(80)
        // Межі рядка на фото — щоб підсвітити його на знімку.
        val ws = row.tokens.map { it.word } + listOfNotNull(qtyToken?.word)
        return ScanLine(
            lineNo, sku, description, qty, units, boxes, per,
            left = ws.minOf { it.cx - it.w / 2 }, top = ws.minOf { it.cy - it.h / 2 },
            right = ws.maxOf { it.cx + it.w / 2 }, bottom = ws.maxOf { it.cy + it.h / 2 },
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
