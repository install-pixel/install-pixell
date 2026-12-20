package com.blacklaunch.calories.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Каталог продуктів — лише для читання, готова база з assets (будує tools/build_catalog.py):
 * source = 0 — вбудована база типових продуктів і страв (USDA + середні значення),
 * source = 1 — Open Food Facts (Польща/Україна, ODbL).
 * Значення поживності — на 100 г (100 мл). null = невідомо.
 */
@Entity(
    tableName = "food",
    indices = [Index("code"), Index("category")],
)
data class Food(
    @PrimaryKey val id: Long,
    val source: Int,
    val code: String?,
    val key: String?,
    val namePl: String,
    val nameEn: String?,
    val nameUk: String?,
    val brand: String?,
    val category: String,
    val kcal: Double,
    val protein: Double?,
    val fat: Double?,
    val satFat: Double?,
    val carbs: Double?,
    val sugar: Double?,
    val salt: Double?,
    val unit: String?,
    val unitGrams: Double?,
    val packageGrams: Double?,
    val nutriscore: String?,
    val nova: Int?,
    val tags: String,
    val health: Int?,
    val emoji: String?,
    val search: String,
    val sort: Int,
)

@Dao
interface FoodDao {
    @Query("SELECT * FROM food WHERE id = :id")
    suspend fun byId(id: Long): Food?

    @Query("SELECT * FROM food WHERE id IN (:ids)")
    suspend fun byIds(ids: List<Long>): List<Food>

    @Query("SELECT * FROM food WHERE code = :code LIMIT 1")
    suspend fun byCode(code: String): Food?

    @Query("SELECT * FROM food WHERE source = 0 AND category = :category ORDER BY sort")
    suspend fun builtinByCategory(category: String): List<Food>

    @Query("SELECT * FROM food WHERE search LIKE '%' || :q || '%' ORDER BY source, sort, length(namePl) LIMIT :limit")
    suspend fun search(q: String, limit: Int): List<Food>

    @Query("SELECT COUNT(*) FROM food WHERE source = 1")
    suspend fun offCount(): Int
}

@Database(entities = [Food::class], version = CatalogDb.VERSION, exportSchema = true)
abstract class CatalogDb : RoomDatabase() {
    abstract fun foods(): FoodDao

    companion object {
        /** Збільшувати разом із новою базою в assets: стара копія на телефоні просто замінюється. */
        const val VERSION = 3

        fun open(context: Context): CatalogDb =
            Room.databaseBuilder(context, CatalogDb::class.java, "catalog.db")
                .createFromAsset("catalog.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
