package com.blacklaunch.calories.domain

import java.text.Normalizer
import kotlin.math.abs

/** Рядок розпізнаного тексту з рамкою (пікселі знімка). */
data class OcrLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cy get() = (top + bottom) / 2
    val h get() = (bottom - top).coerceAtLeast(1)
}

/** Значення з етикетки на 100 г / 100 мл; null — не знайшли. */
data class LabelValues(
    val kcal: Double? = null,
    val protein: Double? = null,
    val fat: Double? = null,
    val satFat: Double? = null,
    val carbs: Double? = null,
    val sugar: Double? = null,
    val salt: Double? = null,
) {
    val found get() = listOfNotNull(kcal, protein, fat, carbs).size
    /** Калорійність не сходиться з Б/Ж/В — варто перевірити цифри. */
    val suspicious: Boolean
        get() {
            val k = kcal ?: return false
            val p = protein ?: return false
            val f = fat ?: return false
            val c = carbs ?: return false
            val est = 4 * p + 4 * c + 9 * f
            val top = maxOf(k, est)
            return top > 40 && abs(k - est) / top > 0.3
        }
}

/**
 * Таблиця поживності з тексту ML Kit. Таблиці часто розпадаються на колонки: назва — в одному блоці,
 * числа — в іншому. Тому шукаємо число в тому самому рядку, а якщо нема — праворуч на тій самій висоті
 * (найближча колонка — «на 100 г»). Мови: PL, EN, DE, UK (кирилиця) — ключі без діакритики.
 */
object LabelParser {
    private enum class K { FAT, SAT, CARBS, SUGAR, PROTEIN, SALT }

    private val KEYS: List<Pair<K, Regex>> = listOf(
        // Порядок важливий: «w tym kwasy tłuszczowe nasycone» — насичені, а не жири.
        K.SAT to Regex("nasycon|saturat|gesattigt|davon gesatt|насичен|kwasy tl"),
        K.SUGAR to Regex("cukr|sugar|zucker|цукр|сахар"),
        K.FAT to Regex("tluszcz|\\bfat\\b|\\bfats\\b|\\bfett\\b|жир"),
        K.CARBS to Regex("weglowodan|carbohydrat|kohlenhydrat|вуглевод|углевод"),
        K.PROTEIN to Regex("bialk|protein|eiweiss|білк|белк|бiлк"),
        K.SALT to Regex("\\bsol\\b|\\bsalt\\b|\\bsalz\\b|\\bсіль\\b|\\bсоль\\b|\\bciль\\b"),
    )

    private val NUM = Regex("""(?<![\d.,])(<\s*)?(\d{1,4}(?:[.,]\d{1,2})?)(?![\d])""")
    private val KCAL = Regex("""(\d{1,4}(?:[.,]\d)?)\s*(?:kcal|ккал|kcai|kca1)""")
    private val KJ = Regex("""(\d{2,5}(?:[.,]\d)?)\s*(?:kj|кдж)""")

    fun norm(s: String): String =
        Normalizer.normalize(s.lowercase().replace('ł', 'l'), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    fun parse(raw: List<OcrLine>): LabelValues {
        val lines = raw.map { it.copy(text = norm(it.text)) }
        val got = mutableMapOf<K, Double>()
        for (line in lines) {
            val k = KEYS.firstOrNull { it.second.containsMatchIn(line.text) }?.first ?: continue
            if (k in got) continue
            val v = valueFor(line, lines, k) ?: continue
            got[k] = v
        }
        return LabelValues(
            kcal = kcal(lines),
            protein = got[K.PROTEIN], fat = got[K.FAT], satFat = got[K.SAT],
            carbs = got[K.CARBS], sugar = got[K.SUGAR], salt = got[K.SALT],
        )
    }

    private fun plausible(k: K, v: Double) = when (k) {
        K.SALT -> v <= 30
        else -> v <= 100
    }

    /** Число після ключового слова в тому ж рядку; інакше — найближчий рядок праворуч на тій самій висоті. */
    private fun valueFor(line: OcrLine, all: List<OcrLine>, k: K): Double? {
        val keyEnd = KEYS.first { it.first == k }.second.find(line.text)!!.range.last + 1
        firstNumber(line.text.substring(keyEnd))?.takeIf { plausible(k, it) }?.let { return it }
        val band = line.h * 0.6
        return all.asSequence()
            .filter { it !== line && it.left >= line.left + line.h && abs(it.cy - line.cy) <= band }
            .filter { o -> KEYS.none { it.second.containsMatchIn(o.text) } }
            .sortedBy { it.left }
            .mapNotNull { firstNumber(it.text) }
            .firstOrNull { plausible(k, it) }
    }

    private fun firstNumber(s: String): Double? {
        // Відсотки (% RWS / GDA) — не грами.
        for (m in NUM.findAll(s)) {
            val after = s.substring(m.range.last + 1).trimStart()
            if (after.startsWith("%")) continue
            val v = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: continue
            return v
        }
        return null
    }

    private fun kcal(lines: List<OcrLine>): Double? {
        // Перший «… kcal» на етикетці — це колонка на 100 г (порція йде правіше або нижче).
        val withKcal = lines.mapNotNull { l -> KCAL.find(l.text)?.let { l to it } }
        withKcal.minWithOrNull(compareBy({ it.first.top / (it.first.h * 2) }, { it.first.left }))?.let { (_, m) ->
            m.groupValues[1].replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..900.0 }?.let { return it }
        }
        // Лише кДж — перерахуємо.
        val kj = lines.firstNotNullOfOrNull { l -> KJ.find(l.text)?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull() }
        return kj?.div(4.184)?.takeIf { it in 0.0..900.0 }?.let { Math.round(it).toDouble() }
    }
}
