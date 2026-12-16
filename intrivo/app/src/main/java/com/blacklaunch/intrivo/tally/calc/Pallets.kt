package com.blacklaunch.intrivo.tally.calc

/*
 * Розрахунок палет — як «Швидкий калькулятор» складу: скільки одиниць прийшло, скільки в коробці, скільки коробок
 * на палеті → скільки палет, з них повних і що на неповній. Чистий Kotlin, з тестами.
 */

/** Коробок на палеті: одним числом або «у ряду × рядів». */
data class PalletInput(
    val qty: Long,
    val unitsPerBox: Long,
    val boxesPerPallet: Long,
)

data class PalletResult(
    /** Повних коробок разом. */
    val boxes: Long,
    /** Одиниць, що не склали повної коробки (розсипом). */
    val looseUnits: Long,
    val fullPallets: Long,
    /** Коробок на неповній палеті. */
    val partialBoxes: Long,
    /** Одиниць на неповній палеті разом (коробки + розсип). */
    val partialUnits: Long,
    val unitsPerFullPallet: Long,
    val boxesPerPallet: Long,
) {
    val hasPartial: Boolean get() = partialBoxes > 0 || looseUnits > 0
    val totalPallets: Long get() = fullPallets + if (hasPartial) 1 else 0
}

object Pallets {
    /** Найбільше значення поля (захист від дурака). */
    const val MAX = 99_999_999L

    /** Заглушка нового продукту в преадвайсі (1P–9999B–1E) — не справжня упаковка. */
    const val PLACEHOLDER = 9999L

    fun calc(input: PalletInput): PalletResult? {
        val (qty, upb, bpp) = input
        if (qty <= 0 || upb <= 0 || bpp <= 0) return null
        val boxes = qty / upb
        val loose = qty % upb
        val full = boxes / bpp
        val partialBoxes = boxes % bpp
        return PalletResult(
            boxes = boxes,
            looseUnits = loose,
            fullPallets = full,
            partialBoxes = partialBoxes,
            partialUnits = partialBoxes * upb + loose,
            unitsPerFullPallet = bpp * upb,
            boxesPerPallet = bpp,
        )
    }

    /** Формат упаковки з преадвайсу: коробок на палеті й одиниць у коробці. */
    data class PackConfig(val boxesPerPallet: Long, val unitsPerBox: Long) {
        /** Заглушка нового продукту — пропонуємо вписати справжню упаковку. */
        val placeholder: Boolean get() = boxesPerPallet == PLACEHOLDER || unitsPerBox == PLACEHOLDER

        fun text(): String = "1P-${boxesPerPallet}B-${unitsPerBox}E"
    }

    private val FULL = Regex("""(\d+)\s*P\s*[-–—_ ]?\s*(\d+)\s*B\s*[-–—_ ]?\s*(\d+)\s*E""", RegexOption.IGNORE_CASE)
    private val SHORT = Regex("""(\d+)\s*B\s*[-–—_ ]?\s*(\d+)\s*E""", RegexOption.IGNORE_CASE)

    /**
     * «1P-32B-15E» (як у колонці Pack Config), «32B-15E», з пробілами чи довгими рисками. OCR часто плутає O і 0 —
     * виправляємо. null — не розпізнано.
     */
    fun parseConfig(text: String): PackConfig? {
        val t = text.replace('O', '0').replace('o', '0')
        FULL.find(t)?.let { m ->
            val pallets = m.groupValues[1].toLongOrNull() ?: return null
            val b = m.groupValues[2].toLongOrNull() ?: return null
            val e = m.groupValues[3].toLongOrNull() ?: return null
            if (pallets != 1L || b <= 0 || e <= 0 || b > MAX || e > MAX) return null
            return PackConfig(b, e)
        }
        SHORT.find(t)?.let { m ->
            val b = m.groupValues[1].toLongOrNull() ?: return null
            val e = m.groupValues[2].toLongOrNull() ?: return null
            if (b <= 0 || e <= 0 || b > MAX || e > MAX) return null
            return PackConfig(b, e)
        }
        return null
    }
}
