package com.blacklaunch.intrivo.calc

import com.blacklaunch.intrivo.data.AdviceLine
import com.blacklaunch.intrivo.scan.PackAlt
import com.blacklaunch.intrivo.scan.ScanLine

/**
 * Рядки щойно прочитаної сторінки проти тих, що в PA вже є (з 0.9.9.7). Той самий рядок — лише коли збігаються і лінія, і
 * SKU (чи одне з них не прочитане): інше SKU на тій самій лінії — окремий рядок з позначкою «перевір», а не мовчазний
 * «дубль»; те саме SKU на іншій лінії — просто ще один рядок (вирішує номер лінії, з 0.9.9.8).
 */
object PageMerge {
    /** Рядок PA, який відповідає прочитаному [s]; null — такого ще нема. */
    fun twin(s: ScanLine, have: List<AdviceLine>): AdviceLine? {
        val sameLine = have.filter { s.lineNo > 0 && it.lineNo == s.lineNo }
        return sameLine.firstOrNull { s.sku.isNotEmpty() && it.sku == s.sku }
            // Номер лінії десь не прочитано — досить SKU й кількості (чи кількість теж не прочитана).
            ?: have.firstOrNull { s.sku.isNotEmpty() && it.sku == s.sku && (it.lineNo <= 0 || s.lineNo <= 0) && (it.qty == s.qty || it.qty <= 0 || s.qty <= 0) }
            // Та сама лінія, а SKU не прочитано чи різниться однією цифрою — це той самий рядок, прочитаний по-різному.
            ?: sameLine.firstOrNull { it.sku.isEmpty() || s.sku.isEmpty() || oneDigitOff(s.sku, listOf(it.sku)) != null }
    }

    /**
     * Новий рядок схожий на наявний — людина має глянути: на тій самій лінії інше SKU, або те саме SKU, а лінія десь не
     * прочитана. Обидві лінії прочитані й різні — це два справжні рядки, питати нема чого (з 0.9.9.8).
     */
    fun looksTaken(s: ScanLine, have: List<AdviceLine>): Boolean =
        have.any { (s.lineNo > 0 && it.lineNo == s.lineNo) || (s.sku.isNotEmpty() && it.sku == s.sku && (s.lineNo <= 0 || it.lineNo <= 0)) }

    /** Людина рядка ще не торкалась: не перевіряла, не приймала, не закривала — його можна оновити з нового фото. */
    fun untouched(l: AdviceLine): Boolean = !l.checked && !l.done && !l.skipped && l.received == 0L && l.confirmedAt == null

    /** Рядок [h], оновлений з повторного фото; null — нове фото прочитане гірше, лишаємо як було. */
    fun refresh(h: AdviceLine, s: ScanLine, photoId: Long): AdviceLine? {
        if (!untouched(h)) return null
        val poor = s.suspicious || s.placeholder
        if (poor && !h.flagged && h.qty > 0 && h.sku.isNotEmpty()) return null
        val pack = s.unitsPerBox > 0 && s.boxesPerPallet > 0
        return h.copy(
            lineNo = if (s.lineNo > 0) s.lineNo else h.lineNo,
            sku = s.sku.ifEmpty { h.sku },
            description = s.description.ifEmpty { h.description },
            qty = if (s.qty > 0) s.qty else h.qty,
            unitsPerBox = if (pack) s.unitsPerBox else h.unitsPerBox,
            boxesPerPallet = if (pack) s.boxesPerPallet else h.boxesPerPallet,
            eachesPerPallet = if (pack) s.eachesPerPallet ?: 0 else h.eachesPerPallet,
            configs = if (!pack) h.configs else if (s.alts.isEmpty()) "" else PackAlt.format(s.configs),
            newProduct = h.newProduct || s.newProduct,
            // Два фото прочитали SKU по-різному — хай людина гляне, яке правильне.
            flagged = poor || (h.sku.isNotEmpty() && s.sku.isNotEmpty() && h.sku != s.sku),
            photoId = photoId, boxLeft = s.left, boxTop = s.top, boxRight = s.right, boxBottom = s.bottom,
        )
    }

    /** Прочитаний рядок — як новий рядок PA [advice]. */
    fun line(s: ScanLine, advice: Long, photoId: Long, look: Boolean = false) = AdviceLine(
        adviceId = advice, lineNo = s.lineNo, sku = s.sku, description = s.description, qty = s.qty,
        unitsPerBox = s.unitsPerBox, boxesPerPallet = s.boxesPerPallet, eachesPerPallet = s.eachesPerPallet ?: 0,
        flagged = look || s.suspicious || s.placeholder, newProduct = s.newProduct,
        configs = if (s.alts.isEmpty()) "" else PackAlt.format(s.configs),
        photoId = photoId, boxLeft = s.left, boxTop = s.top, boxRight = s.right, boxBottom = s.bottom,
    )
}
