package com.blacklaunch.calories.domain

import kotlin.math.roundToInt

/** Поживність: або на 100 г, або абсолютна (для порції / дня). */
data class Nutr(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val fat: Double = 0.0,
    val satFat: Double = 0.0,
    val carbs: Double = 0.0,
    val sugar: Double = 0.0,
    val salt: Double = 0.0,
) {
    fun scale(k: Double) = Nutr(kcal * k, protein * k, fat * k, satFat * k, carbs * k, sugar * k, salt * k)
    operator fun plus(o: Nutr) = Nutr(
        kcal + o.kcal, protein + o.protein, fat + o.fat, satFat + o.satFat,
        carbs + o.carbs, sugar + o.sugar, salt + o.salt,
    )

    /** На скільки ккал відрізняється від 4·Б + 4·В + 9·Ж (0 = збігається). Частка від більшого. */
    fun energyMismatch(): Double {
        val est = 4 * protein + 4 * carbs + 9 * fat
        val top = maxOf(kcal, est)
        if (top < 20) return 0.0
        return kotlin.math.abs(kcal - est) / top
    }
}

enum class Sex { MALE, FEMALE }
enum class Goal { LOSE, MAINTAIN, GAIN }

enum class Activity(val factor: Double) {
    SEDENTARY(1.2), LIGHT(1.375), MODERATE(1.55), ACTIVE(1.725), VERY_ACTIVE(1.9)
}

object Energy {
    /** Базовий обмін за Mifflin–St Jeor, ккал. */
    fun bmr(sex: Sex, age: Int, heightCm: Double, weightKg: Double): Double =
        10 * weightKg + 6.25 * heightCm - 5 * age + if (sex == Sex.MALE) 5 else -161

    /** Добова норма з урахуванням активності й цілі; округлено до 10 ккал. */
    fun dailyGoal(sex: Sex, age: Int, heightCm: Double, weightKg: Double, activity: Activity, goal: Goal): Int {
        val tdee = bmr(sex, age, heightCm, weightKg) * activity.factor
        val k = when (goal) {
            Goal.LOSE -> 0.82      // −15…20 %
            Goal.MAINTAIN -> 1.0
            Goal.GAIN -> 1.12      // +10…15 %
        }
        return ((tdee * k) / 10).roundToInt() * 10
    }

    /** Білок: 1,6 г/кг за відомої ваги, інакше 20 % калорій. */
    fun proteinGoal(kcalGoal: Int, weightKg: Double?): Int =
        if (weightKg != null && weightKg > 0) (weightKg * 1.6).roundToInt()
        else (kcalGoal * 0.20 / 4).roundToInt()

    /** Жири 30 % калорій, вуглеводи — решта (після білка). */
    fun fatGoal(kcalGoal: Int): Int = (kcalGoal * 0.30 / 9).roundToInt()
    fun carbGoal(kcalGoal: Int, protein: Int): Int =
        ((kcalGoal - protein * 4 - fatGoal(kcalGoal) * 9) / 4.0).roundToInt().coerceAtLeast(50)

    /** Ліміт цукрів за ВООЗ: ≤10 % енергії. */
    fun sugarLimit(kcalGoal: Int): Int = (kcalGoal * 0.10 / 4).roundToInt()
}
