package com.blacklaunch.calories.domain

import org.junit.Assert.assertEquals
import org.junit.Test

/** Колір продукту: перевіряємо на типових продуктах, чи світлофор каже те, що очікує людина. */
class HealthTest {
    private fun rate(cat: String, kcal: Double, sugar: Double, satFat: Double, salt: Double, tags: Set<String> = emptySet(), ns: String? = null, nova: Int? = null, strict: Boolean = false, override: Int? = null) =
        Rating.rate(cat, Nutr(kcal, 0.0, 0.0, satFat, 0.0, sugar, salt), tags, ns, nova, override, strict)

    @Test fun fruitAndVeg_green() {
        assertEquals(Health.GREEN, rate("fruit", 52.0, 10.0, 0.0, 0.0))      // яблуко
        assertEquals(Health.GREEN, rate("fruit", 89.0, 12.0, 0.1, 0.0))      // банан
        assertEquals(Health.GREEN, rate("veg", 18.0, 2.6, 0.0, 0.0))         // помідор
    }

    @Test fun plainBasics() {
        assertEquals(Health.GREEN, rate("dairy", 60.0, 4.0, 1.0, 0.1))       // натуральний йогурт
        assertEquals(Health.GREEN, rate("meat", 110.0, 0.0, 0.3, 0.2))       // куряча грудка
    }

    @Test fun processed_red() {
        assertEquals(Health.RED, rate("meat", 420.0, 1.0, 14.0, 4.0))        // салямі
        assertEquals(Health.RED, rate("dairy", 356.0, 0.0, 18.0, 1.7))       // гауда
        assertEquals(Health.RED, rate("sweets", 540.0, 50.0, 19.0, 0.2))     // шоколад
        assertEquals(Health.RED, rate("snacks", 536.0, 0.5, 3.0, 1.6))       // чипси
    }

    @Test fun drinks_halfThresholds() {
        assertEquals(Health.RED, rate("drinks", 42.0, 10.6, 0.0, 0.0))            // кола
        assertEquals(Health.YELLOW, rate("drinks", 45.0, 8.4, 0.0, 0.0))          // сік
        assertEquals(Health.GREEN, rate("drinks", 0.0, 0.0, 0.0, 0.0))            // вода
    }

    @Test fun middle_yellow() {
        assertEquals(Health.YELLOW, rate("bread", 250.0, 5.5, 0.5, 1.0))     // хліб: трохи солі й цукру
    }

    @Test fun overridesAndSettings() {
        assertEquals(Health.YELLOW, rate("sweets", 540.0, 50.0, 19.0, 0.2, override = 1))
        assertEquals(Health.RED, rate("fruit", 282.0, 63.0, 0.0, 0.0, tags = setOf("sweetfruit"), strict = true))  // фініки при «строгому цукрі»
        assertEquals(Health.GREEN, rate("other", 120.0, 6.0, 1.0, 0.2, ns = "a"))   // Nutri-Score A тягне вниз
    }

    @Test fun diet_conflicts() {
        assertEquals(true, Rating.conflicts(Diet(vegan = true), "Jogurt", setOf("dairy")))
        assertEquals(false, Rating.conflicts(Diet(vegetarian = true), "Jogurt", setOf("dairy")))
        assertEquals(true, Rating.conflicts(Diet(avoidWords = listOf("кінза")), "Салат з кінзою", emptySet()))
        assertEquals(false, Rating.conflicts(Diet(glutenFree = true), "Chleb", setOf("gluten", "gf")))
        assertEquals(true, Rating.conflicts(Diet(avoidWords = listOf("cebula")), "Śledź z cebulą", emptySet()))
        assertEquals(true, Rating.conflicts(Diet(avoidWords = listOf("помідор")), "Салат з помідорами", emptySet()))
        assertEquals(false, Rating.conflicts(Diet(avoidWords = listOf("сир")), "Курка гриль", emptySet()))
    }
}
