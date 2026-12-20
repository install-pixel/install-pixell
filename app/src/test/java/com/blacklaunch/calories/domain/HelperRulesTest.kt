package com.blacklaunch.calories.domain

import com.blacklaunch.calories.data.Entry
import com.blacklaunch.calories.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Фраза помічниці має відповідати тому, що людина справді їла. */
class HelperRulesTest {
    private val s = Settings(kcalGoal = 2000)   // ліміт цукру 50 г
    private val h = 3_600_000L
    private val day0 = 1_000L * h               // «сьогодні 00:00»

    /** Запис: значення — на всю порцію [g] грамів. */
    private fun e(at: Double, g: Double, kcal: Double, sugar: Double = 0.0, fat: Double = 0.0, satFat: Double = 0.0, salt: Double = 0.0, health: Health = Health.GREEN) =
        Entry(day = 0, time = day0 + (at * h).toLong(), ref = "c:1", name = "x", imageKey = null, emoji = "", grams = g, portion = "",
            kcal = kcal, protein = 0.0, fat = fat, satFat = satFat, carbs = 0.0, sugar = sugar, salt = salt, health = health.ordinal, tags = "")

    private fun salami(at: Double) = e(at, 50.0, 210.0, fat = 17.0, satFat = 7.0, salt = 2.0, health = Health.RED)
    private fun gouda(at: Double) = e(at, 30.0, 107.0, fat = 8.4, satFat = 5.4, salt = 0.5, health = Health.RED)
    private fun cake(at: Double) = e(at, 100.0, 380.0, sugar = 32.0, fat = 18.0, satFat = 9.0, health = Health.RED)
    private fun apple(at: Double) = e(at, 180.0, 94.0, sugar = 18.0)

    private fun say(entries: List<Entry>, now: Double, history: List<Entry> = entries, settings: Settings = s, today: Boolean = true): Say {
        val total = entries.fold(Nutr()) { a, x -> a + Nutr(x.kcal, x.protein, x.fat, x.satFat, x.carbs, x.sugar, x.salt) }
        val red = entries.filter { it.health == Health.RED.ordinal }.sumOf { it.kcal }
        val score = DayScore.score(total, settings.kcalGoal, settings.goal, red, settings.sugarLimit)
        return HelperRules.pick(settings, total, entries, history, score, today, day0 + (now * h).toLong(), now)
    }

    @Test fun salamiAndCheese_noSweetJokes() {
        // Випадок з телефону: салямі + гауда — це не «день смаколиків» і не цукор.
        val day = listOf(apple(8.0), salami(9.0), gouda(9.1))
        val r = say(day, 11.0)
        assertNotEquals(Say.SWEET_DAY, r)
        assertNotEquals(Say.SUGAR, r)
        assertEquals(Say.FATTY_DAY, r)
        assertEquals(Say.JUST_FATTY, say(day, 9.2))
    }

    @Test fun cakes_sweetDay() {
        assertEquals(Say.JUST_SWEET, say(listOf(apple(8.0), cake(10.0)), 10.1))
        // Два тістечка = 64 г цукру → жарт саме про цукор.
        assertEquals(Say.SUGAR, say(listOf(apple(8.0), cake(10.0), cake(14.0)), 15.0))
        // Два печива (по 12 г цукру) — цукор у нормі, але день солодкий.
        val cookie = { at: Double -> e(at, 50.0, 240.0, sugar = 12.0, fat = 11.0, satFat = 6.0, health = Health.RED) }
        assertEquals(Say.SWEET_DAY, say(listOf(apple(8.0), cookie(10.0), cookie(14.0)), 15.0))
    }

    @Test fun sugarJoke_onlyFromSweets() {
        // 4 яблука = 72 г цукру, понад ліміт, але це фрукти — жартів про цукор нема.
        val fruit = listOf(apple(8.0), apple(10.0), apple(12.0), apple(14.0))
        assertNotEquals(Say.SUGAR, say(fruit, 15.0))
        // Солодощі з цукром 64 г → жарт про цукор доречний.
        val candy = listOf(e(9.0, 100.0, 400.0, sugar = 32.0, health = Health.RED), e(13.0, 100.0, 400.0, sugar = 32.0, health = Health.RED))
        assertEquals(Say.SUGAR, say(candy, 15.0))
    }

    @Test fun justAteGreen_praise() {
        assertEquals(Say.JUST_GREEN, say(listOf(apple(9.0)), 9.1))
    }

    @Test fun emptyDay_byTime() {
        val yesterday = listOf(e(-4.0, 100.0, 300.0))
        assertEquals(Say.MORNING, say(emptyList(), 8.0, yesterday))
        assertEquals(Say.EMPTY_NOON, say(emptyList(), 12.5, yesterday))
        assertEquals(Say.EMPTY_LATE, say(emptyList(), 16.0, yesterday))
        assertEquals(Say.FIRST, say(emptyList(), 9.0, emptyList()))
        assertEquals(Say.BACK_LONG, say(emptyList(), 9.0, listOf(e(-30.0, 100.0, 300.0))))
    }

    @Test fun longPause_gap() {
        assertEquals(Say.GAP, say(listOf(apple(8.0)), 15.0))
    }

    @Test fun bigBreakfast_isNotFrequentSnacking() {
        // Сніданок з 7 продуктів за 10 хвилин — один прийом їжі.
        val breakfast = (0 until 7).map { e(8.0 + it * 0.02, 50.0, 60.0, health = Health.YELLOW) }
        assertEquals(1, HelperRules.meals(breakfast))
        assertNotEquals(Say.FREQUENT, say(breakfast, 10.0))
        val grazing = (0 until 6).map { e(8.0 + it * 1.0, 50.0, 120.0, health = Health.YELLOW) }
        assertEquals(6, HelperRules.meals(grazing))
        assertEquals(Say.FREQUENT, say(grazing, 13.5))
    }

    @Test fun overAndLow() {
        assertEquals(Say.OVER, say(listOf(e(9.0, 500.0, 1200.0), e(13.0, 500.0, 1100.0)), 16.0))
        assertEquals(Say.LOW, say(listOf(e(13.0, 100.0, 150.0)), 18.0))
    }

    @Test fun almost_notLateAtNight() {
        val day = listOf(e(9.0, 300.0, 600.0), e(13.0, 300.0, 700.0), e(18.0, 200.0, 450.0))
        assertEquals(Say.ALMOST, say(day, 19.0))
        assertEquals(Say.GOOD, say(day, 22.5))
    }

    @Test fun pastDays() {
        assertEquals(Say.PAST_EMPTY, say(emptyList(), 24.0, listOf(apple(-30.0)), today = false))
        assertEquals(Say.PAST_LOW, say(listOf(apple(9.0)), 24.0, today = false))
    }
}
