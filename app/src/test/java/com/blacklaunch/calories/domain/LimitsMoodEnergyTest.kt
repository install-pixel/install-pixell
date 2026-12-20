package com.blacklaunch.calories.domain

import com.blacklaunch.calories.data.Settings
import org.junit.Assert.assertEquals
import org.junit.Test

class LimitsMoodEnergyTest {
    @Test fun portionLimits() {
        assertEquals(Sanity.OK, Limits.check("meat", 300.0, 500.0, 2.0))
        assertEquals(Sanity.WARN, Limits.check("meat", 2000.0, 2200.0, 3.0))   // 2 кг м'яса — перепитати
        assertEquals(Sanity.BLOCK, Limits.check("meat", 10_000.0, 9000.0, 5.0)) // 10 кг — помилка
        assertEquals(Sanity.OK, Limits.check("drinks", 2000.0, 0.0, 0.0))
        assertEquals(Sanity.WARN, Limits.check("extras", 300.0, 2600.0, 0.0))   // 300 г олії
        assertEquals(Sanity.BLOCK, Limits.check("soup", 500.0, 300.0, 40.0))    // 40 г солі
    }

    @Test fun dayMood() {
        assertEquals(DayMood.GOOD, DayMoodCalc.mood(0.1, Goal.MAINTAIN, 0f, 9.0))   // зранку не лякаємо
        assertEquals(DayMood.LOW, DayMoodCalc.mood(0.2, Goal.MAINTAIN, 0f, 18.0))
        assertEquals(DayMood.OVER, DayMoodCalc.mood(1.15, Goal.MAINTAIN, 0f, 20.0))
        assertEquals(DayMood.GOOD, DayMoodCalc.mood(1.15, Goal.GAIN, 0f, 20.0))     // набір — понад норму нормально
        assertEquals(DayMood.WARN, DayMoodCalc.mood(0.6, Goal.MAINTAIN, 0.6f, 15.0)) // багато шкідливого
    }

    @Test fun energyGoals() {
        // Чоловік 30 р., 180 см, 80 кг: BMR = 800 + 1125 − 150 + 5 = 1780.
        assertEquals(1780.0, Energy.bmr(Sex.MALE, 30, 180.0, 80.0), 0.01)
        assertEquals(2450, Energy.dailyGoal(Sex.MALE, 30, 180.0, 80.0, Activity.LIGHT, Goal.MAINTAIN))
        assertEquals(50, Energy.sugarLimit(2000))
        assertEquals(128, Energy.proteinGoal(2000, 80.0))
        assertEquals(100, Energy.proteinGoal(2000, null))
    }

    @Test fun waterNorm() {
        assertEquals(2100, Settings(weightKg = 70).waterGoal)
        assertEquals(1500, Settings(weightKg = 40).waterGoal)   // не менше 1,5 л
        assertEquals(4000, Settings(weightKg = 160).waterGoal)  // не більше 4 л
        assertEquals(2500, Settings(weightKg = 70, waterGoalMl = 2500).waterGoal)
    }
}
