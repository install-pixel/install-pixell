package com.blacklaunch.calories.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Один запит до Open Food Facts за штрих-кодом — лише за згодою користувача.
 * Надсилаємо тільки сам код; правила перевірки ті самі, що й у tools/build_catalog.py.
 */
object OffOnline {
    sealed interface Result {
        data class Found(val food: UserFood) : Result
        data object NotFound : Result
        /** Немає мережі, сервер не відповів або дані биті. */
        data object Failed : Result
    }

    private const val FIELDS = "product_name,product_name_pl,product_name_en,product_name_uk,generic_name,brands," +
        "nutriments,quantity,product_quantity,serving_quantity,nutriscore_grade,nova_group,categories_tags," +
        "labels_tags,ingredients_analysis_tags"

    suspend fun fetch(code: String, lang: String): Result = withContext(Dispatchers.IO) {
        val json = runCatching { get("https://world.openfoodfacts.org/api/v2/product/$code.json?fields=$FIELDS") }
            .getOrNull() ?: return@withContext Result.Failed
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return@withContext Result.Failed
        if (root.optInt("status") != 1) return@withContext Result.NotFound
        val p = root.optJSONObject("product") ?: return@withContext Result.NotFound
        parse(code, p, lang)?.let { Result.Found(it) } ?: Result.NotFound
    }

    private fun get(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 8000
            c.readTimeout = 8000
            c.setRequestProperty("User-Agent", "Calories-Android/0.1")
            if (c.responseCode == 404) "{\"status\":0}"
            else if (c.responseCode != 200) null
            else c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun JSONObject.str(k: String): String? = optString(k, "").trim().takeIf { it.isNotEmpty() && it != "null" }

    private fun JSONObject.num(k: String): Double? {
        if (!has(k) || isNull(k)) return null
        val v = opt(k)
        val d = when (v) {
            is Number -> v.toDouble()
            is String -> v.replace(',', '.').trim().toDoubleOrNull()
            else -> null
        }
        return d?.takeIf { it.isFinite() }
    }

    private fun JSONObject.tags(k: String): Set<String> {
        val a = optJSONArray(k) ?: return emptySet()
        return (0 until a.length()).map { a.optString(it) }.toSet()
    }

    private fun parse(code: String, p: JSONObject, lang: String): UserFood? {
        val name = (p.str("product_name_$lang") ?: p.str("product_name") ?: p.str("product_name_pl")
            ?: p.str("product_name_en") ?: p.str("generic_name"))?.take(120) ?: return null
        if (name.length < 2) return null
        val n = p.optJSONObject("nutriments") ?: return null
        val kcal = n.num("energy-kcal_100g") ?: n.num("energy_100g")?.div(4.184) ?: return null
        val prot = n.num("proteins_100g")
        val fat = n.num("fat_100g")
        val sf = n.num("saturated-fat_100g")
        val carbs = n.num("carbohydrates_100g")
        val sugar = n.num("sugars_100g")
        val salt = n.num("salt_100g")
        val vals = listOfNotNull(prot, fat, carbs, salt)
        if (kcal !in 0.0..900.0 || vals.any { it < 0 } || vals.sum() > 105) return null
        if (sugar != null && carbs != null && sugar > carbs + 1) return null
        if (sf != null && fat != null && sf > fat + 1) return null

        val cats = p.tags("categories_tags")
        val cat = category(cats)
        var pkg = p.num("product_quantity") ?: gramsOf(p.str("quantity"))
        if (pkg != null && pkg !in 1.0..10000.0) pkg = null
        var serving = p.num("serving_quantity")
        if (serving != null && serving !in 1.0..2000.0) serving = null
        val (unit, ug) = when {
            serving != null -> "portion" to serving
            pkg != null && pkg <= 300 -> "package" to pkg
            else -> "grams" to 100.0
        }
        val ns = p.str("nutriscore_grade")?.lowercase()?.takeIf { it in setOf("a", "b", "c", "d", "e") }
        val nova = p.num("nova_group")?.toInt()?.takeIf { it in 1..4 }
        val brand = p.str("brands")?.split(',')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        return UserFood(
            code = code, name = name, brand = brand, category = cat, kcal = Math.round(kcal * 10) / 10.0,
            protein = prot, fat = fat, satFat = sf, carbs = carbs, sugar = sugar, salt = salt,
            unit = unit, unitGrams = ug, packageGrams = pkg, nutriscore = ns, nova = nova,
            tags = tags(p, cats, cat),
        )
    }

    private val QTY = Regex("""([\d.,]+)\s*(kg|g|ml|cl|l)\b""", RegexOption.IGNORE_CASE)

    private fun gramsOf(text: String?): Double? {
        val m = QTY.find(text ?: return null) ?: return null
        val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return v * when (m.groupValues[2].lowercase()) { "kg" -> 1000.0; "cl" -> 10.0; "l" -> 1000.0; else -> 1.0 }
    }

    // Категорії OFF → наші; порядок важливий (як у build_catalog.py).
    private val CAT_RULES = listOf(
        "drinks" to listOf("en:beverages", "en:waters", "en:sodas", "en:juices", "en:alcoholic-beverages", "en:coffees", "en:teas", "en:plant-based-milks"),
        "sweets" to listOf("en:sweet-snacks", "en:chocolates", "en:confectioneries", "en:biscuits-and-cakes", "en:candies",
            "en:desserts", "en:ice-creams", "en:sweet-spreads", "en:jams", "en:honeys", "en:biscuits", "en:cakes"),
        "snacks" to listOf("en:salty-snacks", "en:chips", "en:crisps", "en:nuts", "en:appetizers", "en:crackers", "en:seeds"),
        "soup" to listOf("en:soups"),
        "dish" to listOf("en:meals", "en:prepared-meals", "en:pizzas", "en:dumplings", "en:pierogi", "en:sandwiches"),
        "salad" to listOf("en:salads"),
        "extras" to listOf("en:sauces", "en:condiments", "en:fats", "en:vegetable-oils", "en:butters", "en:mayonnaises", "en:ketchup"),
        "meat" to listOf("en:meats", "en:fishes", "en:seafood", "en:sausages", "en:hams", "en:poultries", "en:meat-based-products"),
        "dairy" to listOf("en:dairies", "en:cheeses", "en:yogurts", "en:milks", "en:eggs", "en:fermented-milk-products"),
        "bread" to listOf("en:breads", "en:viennoiseries", "en:bakery-products"),
        "sides" to listOf("en:pastas", "en:rices", "en:breakfast-cereals", "en:cereal-grains", "en:groats", "en:potatoes", "en:flours"),
        "fruit" to listOf("en:fruits", "en:dried-fruits", "en:fruits-based-foods"),
        "veg" to listOf("en:vegetables", "en:vegetables-based-foods", "en:legumes", "en:canned-vegetables", "en:pickles"),
    )

    private fun category(cats: Set<String>): String =
        CAT_RULES.firstOrNull { (_, keys) -> keys.any { it in cats } }?.first ?: "other"

    private fun tags(p: JSONObject, cats: Set<String>, cat: String): String {
        val an = p.tags("ingredients_analysis_tags")
        val lab = p.tags("labels_tags")
        val t = sortedSetOf<String>()
        if ("en:non-vegan" in an) t += "nonvegan"
        if ("en:non-vegetarian" in an) t += "nonveg"
        if ("en:vegan" in an || "en:vegan" in lab) t += "vegan"
        if ("en:gluten-free" in lab || "en:no-gluten" in lab) t += "gf"
        if ("en:no-lactose" in lab || "en:lactose-free" in lab) t += "lf"
        if (cat == "dairy" || "en:dairies" in cats) { t += "dairy"; t += "lactose" }
        if (cat == "bread" || "en:pastas" in cats || "en:biscuits" in cats) t += "gluten"
        if ("en:chocolates" in cats) t += "chocolate"
        if ("en:alcoholic-beverages" in cats) t += "alcohol"
        if ("en:meats" in cats || "en:sausages" in cats) t += "meat"
        if ("en:fishes" in cats || "en:seafood" in cats) t += "fish"
        if ("en:tomatoes" in cats || "en:ketchup" in cats) t += "tomato"
        if ("en:citrus" in cats || "en:oranges" in cats || "en:lemons" in cats) t += "citrus"
        return t.joinToString(",")
    }
}
