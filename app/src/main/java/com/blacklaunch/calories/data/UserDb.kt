package com.blacklaunch.calories.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Продукт користувача: вручну, з етикетки (OCR) або знайдений онлайн за штрих-кодом. На 100 г. */
@Entity(tableName = "user_food", indices = [Index("code")])
data class UserFood(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String? = null,
    val name: String,
    val brand: String? = null,
    val category: String = "other",
    val kcal: Double,
    val protein: Double? = null,
    val fat: Double? = null,
    val satFat: Double? = null,
    val carbs: Double? = null,
    val sugar: Double? = null,
    val salt: Double? = null,
    val unit: String = "portion",
    val unitGrams: Double = 100.0,
    val packageGrams: Double? = null,
    val nutriscore: String? = null,
    val nova: Int? = null,
    val tags: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

/** «Моя страва» — набір компонентів з граматурою. */
@Entity(tableName = "dish")
data class Dish(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "🍽️",
    val createdAt: Long = System.currentTimeMillis(),
)

/** Компонент страви: знімок поживності на момент додавання (абсолютні значення на [grams]). */
@Entity(tableName = "dish_item", indices = [Index("dishId")])
data class DishItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dishId: Long,
    val ref: String,
    val name: String,
    val imageKey: String?,
    val emoji: String,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val satFat: Double,
    val carbs: Double,
    val sugar: Double,
    val salt: Double,
    val health: Int,
    val tags: String,
    /** Як користувач задав кількість: «unit=piece;q=2;s=M» (порожньо — старі записи, лише грами). */
    @ColumnInfo(defaultValue = "") val portion: String = "",
)

/**
 * Запис у щоденнику. Зберігає знімок значень, щоб історія не змінювалась, якщо продукт пізніше виправлять.
 * [ref]: «c:<id>» каталог, «u:<id>» продукт користувача, «d:<id>» моя страва.
 * [portion]: «unit=piece;q=1.5;s=1.0» — для підпису порції в потрібній мові.
 */
@Entity(tableName = "entry", indices = [Index("day"), Index("ref")])
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val time: Long,
    val ref: String,
    val name: String,
    val imageKey: String?,
    val emoji: String,
    val grams: Double,
    val portion: String,
    val kcal: Double,
    val protein: Double,
    val fat: Double,
    val satFat: Double,
    val carbs: Double,
    val sugar: Double,
    val salt: Double,
    val health: Int,
    val tags: String,
)

/** Випита вода: окремий запис на кожне додавання (щоб «Повернути» прибирало саме його). */
@Entity(tableName = "water", indices = [Index("day")])
data class Water(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: Long,
    val time: Long,
    val ml: Int,
)

@Dao
interface UserDao {
    @Query("SELECT COALESCE(SUM(ml), 0) FROM water WHERE day = :day")
    fun waterDay(day: Long): Flow<Int>

    @Insert
    suspend fun insert(w: Water): Long

    @Query("DELETE FROM water WHERE id = :id")
    suspend fun deleteWater(id: Long)

    @Query("SELECT * FROM entry WHERE day = :day ORDER BY time")
    fun entries(day: Long): Flow<List<Entry>>

    @Query("SELECT * FROM entry ORDER BY time DESC LIMIT :limit")
    fun lastEntries(limit: Int): Flow<List<Entry>>

    @Insert
    suspend fun insert(e: Entry): Long

    @Update
    suspend fun update(e: Entry)

    @Delete
    suspend fun delete(e: Entry)

    @Query("SELECT * FROM user_food WHERE id = :id")
    suspend fun userFood(id: Long): UserFood?

    @Query("SELECT * FROM user_food WHERE code = :code ORDER BY id DESC LIMIT 1")
    suspend fun userFoodByCode(code: String): UserFood?

    @Query("SELECT * FROM user_food WHERE lower(name) LIKE '%' || :q || '%' OR lower(brand) LIKE '%' || :q || '%' LIMIT 30")
    suspend fun searchUserFoods(q: String): List<UserFood>

    @Insert
    suspend fun insert(f: UserFood): Long

    @Query("SELECT * FROM dish ORDER BY name")
    fun dishes(): Flow<List<Dish>>

    @Query("SELECT * FROM dish WHERE id = :id")
    suspend fun dish(id: Long): Dish?

    @Query("SELECT * FROM dish_item WHERE dishId = :dishId ORDER BY id")
    suspend fun dishItems(dishId: Long): List<DishItem>

    @Query("SELECT * FROM dish_item ORDER BY dishId, id")
    fun allDishItems(): Flow<List<DishItem>>

    @Insert
    suspend fun insert(d: Dish): Long

    @Update
    suspend fun update(d: Dish)

    @Insert
    suspend fun insertItems(items: List<DishItem>)

    @Query("DELETE FROM dish_item WHERE dishId = :dishId")
    suspend fun clearItems(dishId: Long)

    @Query("DELETE FROM dish WHERE id = :id")
    suspend fun deleteDish(id: Long)

    @Transaction
    suspend fun saveDish(dish: Dish, items: List<DishItem>): Long {
        val id = if (dish.id == 0L) insert(dish) else dish.id.also { update(dish); clearItems(it) }
        insertItems(items.map { it.copy(id = 0, dishId = id) })
        return id
    }

    /** «Повернути»: та сама страва з тим самим id і складниками. */
    @Transaction
    suspend fun restoreDish(dish: Dish, items: List<DishItem>) {
        insert(dish)
        insertItems(items)
    }

    @Transaction
    suspend fun removeDish(id: Long) {
        clearItems(id)
        deleteDish(id)
    }
}

@Database(
    entities = [UserFood::class, Dish::class, DishItem::class, Entry::class, Water::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class UserDb : RoomDatabase() {
    abstract fun dao(): UserDao

    companion object {
        fun open(context: Context): UserDb =
            Room.databaseBuilder(context, UserDb::class.java, "user.db").build()
    }
}
