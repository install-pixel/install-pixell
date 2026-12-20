package com.blacklaunch.calories.domain

/** Стан води за день. Більше норми — не шкода, але є розумна межа. */
enum class WaterState { BELOW, DONE, MUCH }

object WaterLimits {
    /** Понад стільки за день не записуємо: майже напевно помилкові тапи (і небезпечно для здоров'я). */
    const val DAY_MAX = 6000

    /** «Вже забагато»: півтори норми, але не раніше 3,5 л. */
    fun muchFrom(goal: Int): Int = maxOf(goal * 3 / 2, 3500)

    fun state(ml: Int, goal: Int): WaterState = when {
        ml > muchFrom(goal) -> WaterState.MUCH
        ml >= goal -> WaterState.DONE
        else -> WaterState.BELOW
    }

    fun canAdd(current: Int, add: Int): Boolean = current + add <= DAY_MAX
}
