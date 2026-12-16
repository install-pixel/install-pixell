package com.blacklaunch.intrivo.intake.pack

/**
 * EAN — номер виробника на штрихкоді (однаковий для товару в усьому світі), SKU — ваш внутрішній номер артикулу.
 * Тут — як відрізнити, що відсканували чи вибрали з фото: EAN має сталу довжину (8, 12, 13 чи 14 цифр — EAN-8,
 * UPC-A, EAN-13, ITF-14 / GTIN-14) і контрольну цифру за правилом GS1.
 */
object Ean {
    // Види штрихкодів ML Kit (Barcode.FORMAT_*), які є EAN / GTIN.
    private const val FORMAT_EAN_13 = 32
    private const val FORMAT_EAN_8 = 64
    private const val FORMAT_ITF = 128
    private const val FORMAT_UPC_A = 512
    private const val FORMAT_UPC_E = 1024
    private val EAN_FORMATS = setOf(FORMAT_EAN_13, FORMAT_EAN_8, FORMAT_ITF, FORMAT_UPC_A, FORMAT_UPC_E)

    /** Правильний номер EAN / GTIN: лише цифри потрібної довжини і контрольна цифра сходиться. */
    fun isValid(code: String): Boolean {
        val c = code.trim()
        if (c.length !in setOf(8, 12, 13, 14) || !c.all { it in '0'..'9' }) return false
        val digits = c.map { it - '0' }
        val body = digits.dropLast(1).reversed()
        // Справа наліво: непарні позиції — ×3, парні — ×1.
        val sum = body.withIndex().sumOf { (i, d) -> if (i % 2 == 0) d * 3 else d }
        return (10 - sum % 10) % 10 == digits.last()
    }

    /**
     * Чи це EAN, а не SKU. [format] — вид відсканованого штрихкоду (null — текст з фото чи вписаний): штрихкод EAN
     * з правильною контрольною цифрою — EAN; текст — лише 13 чи 14 цифр з правильною контрольною (8 цифр легко
     * сплутати з SKU, тому їх вважаємо SKU).
     */
    fun looksLikeEan(code: String, format: Int?): Boolean {
        val c = code.trim()
        if (!isValid(c)) return false
        return if (format != null) format in EAN_FORMATS else c.length >= 13
    }
}
