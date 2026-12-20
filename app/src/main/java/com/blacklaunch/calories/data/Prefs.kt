package com.blacklaunch.calories.data

import android.content.Context
import com.blacklaunch.calories.domain.Activity
import com.blacklaunch.calories.domain.Diet
import com.blacklaunch.calories.domain.Energy
import com.blacklaunch.calories.domain.Goal
import com.blacklaunch.calories.domain.Sex
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Налаштування користувача. */
data class Settings(
    val onboarded: Boolean = false,
    /** "" — мова системи; інакше uk / pl / en. */
    val lang: String = "",
    val kcalGoal: Int = 2000,
    val goal: Goal = Goal.MAINTAIN,
    val calculated: Boolean = false,
    val sex: Sex = Sex.FEMALE,
    val age: Int = 30,
    val heightCm: Int = 170,
    val weightKg: Int = 70,
    val activity: Activity = Activity.LIGHT,
    /** 0 — автоматично. */
    val proteinGoal: Int = 0,
    val weightKnown: Boolean = false,
    val diet: Diet = Diet(),
    val ketoCarbs: Int = 30,
    val helper: Boolean = true,
    /** Шукати невідомий штрих-код в Open Food Facts без окремого питання. */
    val offOnline: Boolean = false,
    /** Трекер води: кнопка на головному й обідок біля калорій. */
    val waterOn: Boolean = true,
    /** Норма води, мл; 0 — автоматично (вага × 30 мл). */
    val waterGoalMl: Int = 0,
    /** Що додає один тап по кнопці води. */
    val glassMl: Int = 250,
) {
    val waterGoal: Int get() = if (waterGoalMl > 0) waterGoalMl else autoWater
    val autoWater: Int get() = ((weightKg * 30 + 50) / 100 * 100).coerceIn(1500, 4000)
    val protein: Int get() = if (proteinGoal > 0) proteinGoal else Energy.proteinGoal(kcalGoal, if (weightKnown) weightKg.toDouble() else null)
    val fat: Int get() = Energy.fatGoal(kcalGoal)
    val carbs: Int get() = if (diet.keto) ketoCarbs else Energy.carbGoal(kcalGoal, protein)
    val sugarLimit: Int get() = Energy.sugarLimit(kcalGoal)
}

/** Сховище налаштувань (SharedPreferences: мову треба читати синхронно ще до створення екрана). */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(load())
    val settings: StateFlow<Settings> = state.asStateFlow()

    /** Вага штуки для продукту (ключ — ref), задана користувачем. */
    fun pieceGrams(ref: String): Double? = sp.getFloat("piece:$ref", 0f).takeIf { it > 0f }?.toDouble()
    fun piecesInPack(ref: String): Int = sp.getInt("pieceN:$ref", 0)
    fun setPiece(ref: String, grams: Double, inPack: Int) {
        sp.edit().putFloat("piece:$ref", grams.toFloat()).putInt("pieceN:$ref", inPack).apply()
    }

    fun update(f: (Settings) -> Settings) {
        val s = f(state.value)
        save(s)
        state.value = s
    }

    private fun load(): Settings = Settings(
        onboarded = sp.getBoolean("onboarded", false),
        lang = sp.getString("lang", "") ?: "",
        kcalGoal = sp.getInt("kcalGoal", 2000),
        goal = enumOr(sp.getString("goal", null), Goal.MAINTAIN),
        calculated = sp.getBoolean("calculated", false),
        sex = enumOr(sp.getString("sex", null), Sex.FEMALE),
        age = sp.getInt("age", 30),
        heightCm = sp.getInt("height", 170),
        weightKg = sp.getInt("weight", 70),
        activity = enumOr(sp.getString("activity", null), Activity.LIGHT),
        proteinGoal = sp.getInt("protein", 0),
        weightKnown = sp.getBoolean("weightKnown", false),
        diet = Diet(
            vegetarian = sp.getBoolean("veg", false),
            vegan = sp.getBoolean("vegan", false),
            keto = sp.getBoolean("keto", false),
            glutenFree = sp.getBoolean("gf", false),
            lactoseFree = sp.getBoolean("lf", false),
            strictSugar = sp.getBoolean("strictSugar", false),
            avoidTags = sp.getStringSet("avoidTags", emptySet()) ?: emptySet(),
            avoidWords = (sp.getString("avoidWords", "") ?: "").split(',').map { it.trim() }.filter { it.isNotEmpty() },
        ),
        ketoCarbs = sp.getInt("ketoCarbs", 30),
        helper = sp.getBoolean("helper", true),
        offOnline = sp.getBoolean("offOnline", false),
        waterOn = sp.getBoolean("waterOn", true),
        waterGoalMl = sp.getInt("waterGoal", 0),
        glassMl = sp.getInt("glass", 250),
    )

    private fun save(s: Settings) {
        sp.edit()
            .putBoolean("onboarded", s.onboarded)
            .putString("lang", s.lang)
            .putInt("kcalGoal", s.kcalGoal)
            .putString("goal", s.goal.name)
            .putBoolean("calculated", s.calculated)
            .putString("sex", s.sex.name)
            .putInt("age", s.age)
            .putInt("height", s.heightCm)
            .putInt("weight", s.weightKg)
            .putString("activity", s.activity.name)
            .putInt("protein", s.proteinGoal)
            .putBoolean("weightKnown", s.weightKnown)
            .putBoolean("veg", s.diet.vegetarian)
            .putBoolean("vegan", s.diet.vegan)
            .putBoolean("keto", s.diet.keto)
            .putBoolean("gf", s.diet.glutenFree)
            .putBoolean("lf", s.diet.lactoseFree)
            .putBoolean("strictSugar", s.diet.strictSugar)
            .putStringSet("avoidTags", s.diet.avoidTags)
            .putString("avoidWords", s.diet.avoidWords.joinToString(","))
            .putInt("ketoCarbs", s.ketoCarbs)
            .putBoolean("helper", s.helper)
            .putBoolean("offOnline", s.offOnline)
            .putBoolean("waterOn", s.waterOn)
            .putInt("waterGoal", s.waterGoalMl)
            .putInt("glass", s.glassMl)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(v: String?, def: E): E =
        runCatching { enumValueOf<E>(v ?: "") }.getOrDefault(def)

    companion object {
        /** Мова для attachBaseContext — до створення Application-об'єктів. */
        fun langOf(context: Context): String =
            context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("lang", "") ?: ""
    }
}
