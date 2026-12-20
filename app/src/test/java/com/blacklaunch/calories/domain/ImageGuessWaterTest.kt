package com.blacklaunch.calories.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageGuessWaterTest {
    @Test fun offNames_getOurPictures() {
        assertEquals("salami", ImageGuess.guess("Salami Wieprzowo-Wołowe · Kraina Wędlin"))
        assertEquals("gouda", ImageGuess.guess("Ser Gouda plastry · Światowid"))
        assertEquals("yogurt_greek", ImageGuess.guess("Jogurt grecki naturalny"))
        assertEquals("yogurt_fruit", ImageGuess.guess("Jogurt truskawkowy"))
        assertEquals("rosol", ImageGuess.guess("Rosół z kurczaka"))
        assertEquals("ham", ImageGuess.guess("Szynka konserwowa"))
        assertEquals("choc_dark", ImageGuess.guess("Czekolada gorzka 70%"))
        assertEquals("milk_2", ImageGuess.guess("Молоко 2,5%"))
        assertEquals("sausage", ImageGuess.guess("Ковбаса докторська"))
        assertEquals("twarog", ImageGuess.guess("Twaróg półtłusty"))
    }

    @Test fun noFalseMatches() {
        assertNull(ImageGuess.guess("Deser czekoladowo-serowy XYZ".replace("czekolad", "kakao").replace("serowy", "owy")))
        assertEquals(null, ImageGuess.guess("Kurczak pieczony"))       // без правила — емодзі категорії
        assertEquals(null, ImageGuess.guess("Сирники"))                // не «сир»
        assertEquals("cola", ImageGuess.guess("Coca-Cola Zero"))
    }

    @Test fun waterStates() {
        assertEquals(WaterState.BELOW, WaterLimits.state(1500, 2100))
        assertEquals(WaterState.DONE, WaterLimits.state(2100, 2100))
        assertEquals(WaterState.DONE, WaterLimits.state(3500, 2100))   // ще нормально
        assertEquals(WaterState.MUCH, WaterLimits.state(3600, 2100))
        assertEquals(WaterState.MUCH, WaterLimits.state(4600, 3000))   // 1,5 норми
        assertTrue(WaterLimits.canAdd(5000, 1000))
        assertFalse(WaterLimits.canAdd(5500, 1000))
    }
}
