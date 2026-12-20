package com.blacklaunch.calories.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelParserTest {
    /** Рядки однієї висоти: y — номер рядка, x — колонка. */
    private fun l(text: String, row: Int, col: Int = 0) = OcrLine(text, col * 400, row * 50, col * 400 + 300, row * 50 + 40)

    @Test
    fun polishInline() {
        val v = LabelParser.parse(
            listOf(
                l("Wartość odżywcza w 100 g", 0),
                l("Wartość energetyczna 1046 kJ / 250 kcal", 1),
                l("Tłuszcz 10 g", 2),
                l("w tym kwasy tłuszczowe nasycone 3,5 g", 3),
                l("Węglowodany 30,0 g", 4),
                l("w tym cukry 5,2 g", 5),
                l("Białko 8 g", 6),
                l("Sól 0,75 g", 7),
            ),
        )
        assertEquals(250.0, v.kcal!!, 0.01)
        assertEquals(10.0, v.fat!!, 0.01)
        assertEquals(3.5, v.satFat!!, 0.01)
        assertEquals(30.0, v.carbs!!, 0.01)
        assertEquals(5.2, v.sugar!!, 0.01)
        assertEquals(8.0, v.protein!!, 0.01)
        assertEquals(0.75, v.salt!!, 0.01)
        assertFalse(v.suspicious)
    }

    @Test
    fun polishColumnsTakesPer100() {
        // Назви — колонка 0, «w 100 g» — колонка 1, «w porcji» — колонка 2.
        val v = LabelParser.parse(
            listOf(
                l("w 100 g", 0, 1), l("w porcji 30 g", 0, 2),
                l("Wartość energetyczna", 1), l("1590 kJ", 1, 1), l("477 kJ", 1, 2),
                l("379 kcal", 2, 1), l("114 kcal", 2, 2),
                l("Tłuszcz", 3), l("8,1 g", 3, 1), l("2,4 g", 3, 2),
                l("w tym kwasy tłuszczowe nasycone", 4), l("1,2 g", 4, 1), l("0,4 g", 4, 2),
                l("Węglowodany", 5), l("64 g", 5, 1), l("19 g", 5, 2),
                l("w tym cukry", 6), l("21 g", 6, 1), l("6,3 g", 6, 2),
                l("Białko", 7), l("9,0 g", 7, 1), l("2,7 g", 7, 2),
                l("Sól", 8), l("0,6 g", 8, 1), l("0,18 g", 8, 2),
            ),
        )
        assertEquals(379.0, v.kcal!!, 0.01)
        assertEquals(8.1, v.fat!!, 0.01)
        assertEquals(1.2, v.satFat!!, 0.01)
        assertEquals(64.0, v.carbs!!, 0.01)
        assertEquals(21.0, v.sugar!!, 0.01)
        assertEquals(9.0, v.protein!!, 0.01)
        assertEquals(0.6, v.salt!!, 0.01)
    }

    @Test
    fun englishKjOnlyAndPercentSkipped() {
        val v = LabelParser.parse(
            listOf(
                l("Energy 1500 kJ", 0),
                l("Fat 12 g 17%", 1),
                l("of which saturates 2 g", 2),
                l("Carbohydrate 50 g", 3),
                l("Protein 6 g", 4),
            ),
        )
        assertEquals(359.0, v.kcal!!, 0.5)
        assertEquals(12.0, v.fat!!, 0.01)
        assertEquals(2.0, v.satFat!!, 0.01)
        assertEquals(50.0, v.carbs!!, 0.01)
        assertEquals(6.0, v.protein!!, 0.01)
        assertNull(v.salt)
    }

    @Test
    fun suspiciousWhenKcalMismatch() {
        val v = LabelValues(kcal = 100.0, protein = 20.0, fat = 20.0, carbs = 20.0)
        assertTrue(v.suspicious)
    }
}
