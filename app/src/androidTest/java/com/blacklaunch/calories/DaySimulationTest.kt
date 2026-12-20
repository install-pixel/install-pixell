package com.blacklaunch.calories

import android.util.Log
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.blacklaunch.calories.data.CatalogDb
import com.blacklaunch.calories.data.Dish
import com.blacklaunch.calories.data.DishItem
import com.blacklaunch.calories.data.FoodItem
import com.blacklaunch.calories.data.Repo
import com.blacklaunch.calories.data.Settings
import com.blacklaunch.calories.data.UserDb
import com.blacklaunch.calories.data.total
import com.blacklaunch.calories.domain.Activity
import com.blacklaunch.calories.domain.DayMoodCalc
import com.blacklaunch.calories.domain.DayScore
import com.blacklaunch.calories.domain.Diet
import com.blacklaunch.calories.domain.Energy
import com.blacklaunch.calories.domain.Goal
import com.blacklaunch.calories.domain.Health
import com.blacklaunch.calories.domain.HelperRules
import com.blacklaunch.calories.domain.Limits
import com.blacklaunch.calories.domain.Portion
import com.blacklaunch.calories.domain.PortionMath
import com.blacklaunch.calories.domain.PortionUnit
import com.blacklaunch.calories.domain.Sanity
import com.blacklaunch.calories.domain.Say
import com.blacklaunch.calories.domain.Sex
import com.blacklaunch.calories.domain.Size
import com.blacklaunch.calories.domain.WaterLimits
import com.blacklaunch.calories.domain.WaterState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

/**
 * Один день вигаданої людини від онбордингу до вечора — на справжній базі продуктів, у пам'яті (дані телефону не чіпає).
 * Звіт — у logcat з тегом DAY.
 */
@RunWith(AndroidJUnit4::class)
class DaySimulationTest {
    private lateinit var user: UserDb
    private lateinit var repo: Repo
    private val lang = "uk"
    private val diet = Diet()
    private val day = LocalDate.of(2026, 12, 21).toEpochDay()
    private val log = StringBuilder()

    private fun t(h: Double): Long = LocalDate.ofEpochDay(day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + (h * 3_600_000).toLong()
    private fun say(line: String) { log.append(line).append('\n') }

    @Before fun setUp() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        user = Room.inMemoryDatabaseBuilder(ctx, UserDb::class.java).build()
        repo = Repo(CatalogDb.open(ctx), user)
    }

    @After fun tearDown() {
        user.close()
        log.lines().forEach { Log.i("DAY", it) }
    }

    private suspend fun find(q: String, key: String? = null): FoodItem {
        val r = repo.search(q, lang, diet)
        val f = if (key != null) r.first { it.imageKey == key } else r.first()
        say("  пошук «$q» → ${r.size} рез., беру «${f.name}» (${f.unit.key} ${f.unitGrams} г, ${f.per100.kcal} ккал/100, ${f.health})")
        return f
    }

    private suspend fun eat(f: FoodItem, p: Portion, at: Double) {
        repo.add(f, p, day, t(at))
        say("  %.2f · %s · %s ×%s = %.0f г · %.0f ккал".format(at, f.name, p.unit.key, p.qty, p.grams, f.per100.kcal * p.grams / 100))
    }

    private suspend fun helper(s: Settings, at: Double): Say {
        val entries = repo.entries(day, flowOf(lang)).first()
        val history = repo.history(200).first()
        val total = entries.total()
        val red = entries.filter { it.health == Health.RED.ordinal }.sumOf { it.kcal }
        val score = DayScore.score(total, s.kcalGoal, s.goal, red, s.sugarLimit)
        val water = repo.water(day).first()
        val r = HelperRules.pick(s, total, entries, history, score, true, t(at), at, water)
        say("  [%.2f] помічниця: %s · з'їдено %.0f/%d ккал · вода %d мл · настрій %s".format(at, r, total.kcal, s.kcalGoal, water, DayMoodCalc.mood(total.kcal / s.kcalGoal, s.goal, score, at)))
        return r
    }

    @Test fun fullDay() = runBlocking {
        // 1. Онбординг: «Олена», 34 р., 168 см, 72 кг, легка активність, хоче схуднути → «Розрахуй мені».
        val kcal = Energy.dailyGoal(Sex.FEMALE, 34, 168.0, 72.0, Activity.LIGHT, Goal.LOSE)
        val s = Settings(onboarded = true, sex = Sex.FEMALE, age = 34, heightCm = 168, weightKg = 72, activity = Activity.LIGHT,
            goal = Goal.LOSE, calculated = true, weightKnown = true, kcalGoal = kcal)
        say("Олена 34/168/72, схуднення: ${s.kcalGoal} ккал, білок ${s.protein} г, жири ${s.fat} г, вуглеводи ${s.carbs} г, цукор ≤${s.sugarLimit} г, вода ${s.waterGoal} мл")
        assertEquals(1620, s.kcalGoal)
        assertEquals(115, s.protein)
        assertEquals(2200, s.waterGoal)
        assertEquals(41, s.sugarLimit)

        // Учора була вечеря — щоб це не був «перший запуск».
        repo.add(find("яблуко", "apple"), Portion(PortionUnit.PIECE, 1.0, Size.M, 180.0), day - 1, t(-4.0))
        assertEquals(Say.MORNING, helper(s, 7.5))

        // 2. Сніданок 8:00 — пошуком.
        say("Сніданок")
        val oat = find("вівсянка", "oatmeal_milk"); eat(oat, PortionMath.defaultPortion(oat), 8.0)
        val banana = find("банан", "banana"); eat(banana, PortionMath.defaultPortion(banana), 8.02)
        val coffee = find("кава чорна", "coffee_black"); eat(coffee, PortionMath.defaultPortion(coffee), 8.05)
        repo.addWater(day, s.glassMl, t(8.1))
        assertEquals(Say.JUST_GREEN, helper(s, 8.15))
        assertEquals(1, HelperRules.meals(repo.entries(day, flowOf(lang)).first()))

        // 3. Перекус 11:00 — сканер: натуральний йогурт (OFF) і кола.
        say("Перекус — сканер")
        val yogurt = repo.byBarcode("5900512350318", lang, diet)
        assertNotNull(yogurt); yogurt!!
        say("  скан 5900512350318 → «${yogurt.name}», категорія ${yogurt.category}, ${yogurt.health}, картинка ${yogurt.imageKey}")
        assertEquals("dairy", yogurt.category)
        assertTrue(yogurt.health != Health.RED)
        assertEquals("yogurt_natural", yogurt.imageKey)
        eat(yogurt, PortionMath.portionOf(yogurt, PortionUnit.GRAMS, 1.5, Size.M), 11.0)
        val cola = repo.byBarcode("5449000000439", lang, diet)!!
        say("  скан кола → «${cola.name}», ${cola.health}")
        assertEquals(Health.RED, cola.health)
        assertNull(repo.byBarcode("0000000000017", lang, diet))
        say("  невідомий код → не знайдено (далі «Фото етикетки» / «Вручну»)")
        repo.addWater(day, 500, t(12.0))

        // 4. Обід 13:30 — «Моя страва» (улюблене): борщ + 2 скибки житнього.
        say("Обід — Моя страва")
        val borsch = find("борщ український", "borscht"); val rye = find("хліб житній", "bread_rye")
        val parts = listOf(borsch to PortionMath.defaultPortion(borsch), rye to PortionMath.portionOf(rye, PortionUnit.SLICE, 2.0, Size.M))
        val items = parts.map { (f, p) ->
            val n = f.per100.scale(p.grams / 100)
            DishItem(dishId = 0, ref = f.ref, name = f.name, imageKey = f.imageKey, emoji = f.emoji, grams = p.grams, kcal = n.kcal, protein = n.protein,
                fat = n.fat, satFat = n.satFat, carbs = n.carbs, sugar = n.sugar, salt = n.salt, health = f.health.ordinal, tags = "", portion = p.encode())
        }
        repo.saveDish(Dish(name = "Мій обід"), items)
        val dish = repo.dishes(flowOf(diet)).first().single().second
        say("  збережено «${dish.name}»: ${dish.unitGrams} г, ${dish.unitKcal.toInt()} ккал; складники: ${items.joinToString { it.portion }}")
        assertEquals(items.sumOf { it.kcal }, dish.unitKcal, 0.5)
        assertEquals("unit=slice;q=2.0;s=M", items[1].portion)   // хліб лишився скибками, не грамами
        eat(dish, PortionMath.defaultPortion(dish), 13.5)
        repo.addWater(day, 250, t(15.0))

        // 5. Перекус 16:00 — тортик → реакція саме на солодке.
        say("Солодке")
        val cake = find("торт", "cake"); eat(cake, PortionMath.defaultPortion(cake), 16.0)
        assertEquals(Say.JUST_SWEET, helper(s, 16.05))

        // 6. Вечеря 19:00.
        say("Вечеря")
        val chicken = find("куряче філе гриль", "chicken_breast_grilled"); eat(chicken, PortionMath.defaultPortion(chicken), 19.0)
        val buck = find("гречка", "buckwheat"); eat(buck, PortionMath.defaultPortion(buck), 19.02)
        val cuc = find("огірок", "cucumber"); eat(cuc, PortionMath.defaultPortion(cuc), 19.03)
        helper(s, 19.1)

        // 7. Підсумок дня.
        val entries = repo.entries(day, flowOf(lang)).first()
        val total = entries.total()
        say("Підсумок: %d записів, %d прийомів їжі, %.0f ккал (залишок %.0f), Б %.0f / Ж %.0f / В %.0f, цукор %.0f г".format(
            entries.size, HelperRules.meals(entries), total.kcal, s.kcalGoal - total.kcal, total.protein, total.fat, total.carbs, total.sugar))
        assertEquals(entries.sumOf { it.kcal }, total.kcal, 0.01)
        assertTrue("день у межах розумного", total.kcal in 1000.0..2600.0)

        // 8. Редагування й «Повернути».
        val e = entries.first { it.name == cake.name }
        repo.delete(e); assertEquals(entries.size - 1, repo.entries(day, flowOf(lang)).first().size)
        repo.restore(e); assertEquals(entries.size, repo.entries(day, flowOf(lang)).first().size)
        val b = entries.first { it.name == banana.name }
        repo.update(b, banana, PortionMath.portionOf(banana, PortionUnit.PIECE, 2.0, Size.M))
        val b2 = repo.entries(day, flowOf(lang)).first().first { it.id == b.id }
        say("  банан 1 → 2 шт: ${b.kcal.toInt()} → ${b2.kcal.toInt()} ккал")
        assertEquals(b.kcal * 2, b2.kcal, 0.5)

        // 9. Нещодавні — для запису за 2 тапи.
        val rec = repo.recents(flowOf(diet), flowOf(lang)).first()
        say("Нещодавні: ${rec.take(5).joinToString { it.item.name + " (" + it.last.unit.key + ")" }}")
        assertTrue(rec.any { it.item.ref == dish.ref })
        assertEquals(PortionUnit.SLICE, rec.first { it.item.ref == cake.ref }.last.unit)

        // 10. Вода: норма, понад норму, межа.
        say("Вода")
        var water = repo.water(day).first()
        while (water < s.waterGoal) { repo.addWater(day, 250, t(20.0)); water = repo.water(day).first() }
        say("  $water мл → ${WaterLimits.state(water, s.waterGoal)}")
        assertEquals(WaterState.DONE, WaterLimits.state(water, s.waterGoal))
        repo.addWater(day, 1500, t(21.0)); water = repo.water(day).first()
        say("  $water мл → ${WaterLimits.state(water, s.waterGoal)}")
        assertEquals(WaterState.MUCH, WaterLimits.state(water, s.waterGoal))
        assertEquals(Say.WATER_MUCH, helper(s, 21.05))
        repo.addWater(day, 2000, t(21.5)); water = repo.water(day).first()
        say("  $water мл; ще 1 л можна? ${WaterLimits.canAdd(water, 1000)}")
        assertFalse(WaterLimits.canAdd(water, 1000))

        // 11. Штуки з ковбаси з OFF: «у пачці 8 шт» → 200 г = 4 шт.
        val salami = find("salami", "salami")
        val sp = salami.copy(pieceGrams = PortionMath.pieceFromPack(salami.packageGrams ?: 100.0, 8))
        val conv = PortionMath.switchUnit(sp, Portion(PortionUnit.GRAMS, 2.0, Size.M, sp.pieceGrams!! * 4), PortionUnit.PIECE)
        say("  салямі: пачка ${salami.packageGrams} г / 8 = ${"%.1f".format(sp.pieceGrams)} г; ${"%.0f".format(conv.grams)} г → ${conv.qty} шт")
        assertEquals(4.0, conv.qty, 0.0)

        // 12. Абсурдні порції.
        assertEquals(Sanity.BLOCK, Limits.check("meat", 10_000.0, 16_500.0, 1.0))
        assertEquals(Sanity.WARN, Limits.check(chicken.category, 2000.0, 3300.0, 1.0))
        say("Ліміти: 10 кг м'яса — заборона, 2 кг — попередження. Готово.")
    }
}
