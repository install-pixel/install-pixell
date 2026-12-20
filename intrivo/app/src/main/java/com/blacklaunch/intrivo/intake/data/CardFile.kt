package com.blacklaunch.intrivo.intake.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Файл карток INTAKE (JSON): той самий формат і для резервної копії (усі картки), і для однієї картки, якою
 * поділились (`cards` з одним елементом). Імпорт додає лише нові — картка, яка вже є (той самий SKU, час
 * створення й розкладка), не дублюється. Поля, яких немає у файлі старішої версії, — типові.
 */
object CardFile {
    const val APP = "INTAKE"
    const val VERSION = 1

    fun write(cards: List<ProductCard>): String {
        val arr = JSONArray()
        cards.forEach { arr.put(toJson(it)) }
        return JSONObject().put("app", APP).put("version", VERSION).put("cards", arr).toString(2)
    }

    /** Картки з файлу (без id — нові записи); null — це не файл INTAKE або він пошкоджений. */
    fun read(text: String): List<ProductCard>? {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (root.optString("app") != APP) return null
        val arr = root.optJSONArray("cards") ?: return null
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { runCatching { fromJson(it) }.getOrNull() } }
    }

    /** Та сама картка (щоб не додати двічі). */
    fun same(a: ProductCard, b: ProductCard): Boolean =
        a.createdAt == b.createdAt && a.sku == b.sku && a.layout == b.layout && a.layout2 == b.layout2

    private fun toJson(c: ProductCard): JSONObject = JSONObject()
        .put("createdAt", c.createdAt).put("sku", c.sku)
        .put("boxL", c.boxL).put("boxW", c.boxW).put("boxH", c.boxH).put("boxG", c.boxG).put("unitsPerBox", c.unitsPerBox)
        .put("unitL", c.unitL ?: JSONObject.NULL).put("unitW", c.unitW ?: JSONObject.NULL).put("unitH", c.unitH ?: JSONObject.NULL).put("unitG", c.unitG ?: JSONObject.NULL)
        .put("heightLimit", c.heightLimit).put("weightLimitG", c.weightLimitG).put("palletG", c.palletG).put("overhang", c.overhang).put("adr", c.adr).put("inner", c.inner).put("ean", c.ean ?: JSONObject.NULL).put("longItem", c.longItem).put("arrows", c.arrows)
        .put("layout", c.layout).put("customLayout", c.customLayout)
        .put("perLayer", c.perLayer).put("layers", c.layers).put("boxes", c.boxes).put("partial", c.partial)
        .put("heightMm", c.heightMm).put("weightG", c.weightG).put("limitedByWeight", c.limitedByWeight).put("layersByHeight", c.layersByHeight)
        .put("layout2", c.layout2 ?: JSONObject.NULL).put("perLayer2", c.perLayer2)

    private fun JSONObject.intOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else getInt(k)
    private fun JSONObject.longOrNull(k: String): Long? = if (isNull(k) || !has(k)) null else getLong(k)

    private fun fromJson(o: JSONObject) = ProductCard(
        createdAt = o.getLong("createdAt"), sku = o.optString("sku"),
        boxL = o.getInt("boxL"), boxW = o.getInt("boxW"), boxH = o.getInt("boxH"), boxG = o.getLong("boxG"), unitsPerBox = o.optInt("unitsPerBox", 1),
        unitL = o.intOrNull("unitL"), unitW = o.intOrNull("unitW"), unitH = o.intOrNull("unitH"), unitG = o.longOrNull("unitG"),
        heightLimit = o.getInt("heightLimit"), weightLimitG = o.getLong("weightLimitG"), palletG = o.optLong("palletG", 0), overhang = o.optInt("overhang", 0), adr = o.optBoolean("adr", false), inner = o.optBoolean("inner", false), ean = o.optString("ean", "").takeIf { it.isNotBlank() && !o.isNull("ean") }, longItem = o.optBoolean("longItem", false), arrows = o.optBoolean("arrows", false),
        layout = o.getString("layout"), customLayout = o.optBoolean("customLayout", false),
        perLayer = o.getInt("perLayer"), layers = o.getInt("layers"), boxes = o.getInt("boxes"), partial = o.optBoolean("partial", false),
        heightMm = o.getInt("heightMm"), weightG = o.getLong("weightG"), limitedByWeight = o.optBoolean("limitedByWeight", false), layersByHeight = o.optInt("layersByHeight", 0),
        layout2 = if (o.isNull("layout2") || !o.has("layout2")) null else o.getString("layout2"), perLayer2 = o.optInt("perLayer2", 0),
    )
}
