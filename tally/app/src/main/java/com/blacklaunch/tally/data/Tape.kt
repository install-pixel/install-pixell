package com.blacklaunch.tally.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Рядок стрічки: один розрахунок («=») або розрахунок палет. [chain] — ланцюжок: рядки, що рахувались один від
 * одного, мають однаковий номер (так паралельні розрахунки не змішуються). [label] — підпис («PA 4700410084»).
 */
@Entity(tableName = "tape")
data class TapeEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val chain: Long,
    val kind: Int = KIND_CALC,
    /** Вираз внутрішнім записом (для палет — порожньо). */
    val expr: String,
    /** Результат внутрішнім записом (для палет — загальна кількість палет). */
    val result: String,
    val label: String = "",
    /** Палети: «кількість;од. у коробці;коробок на палеті;у ряду;рядів» (ряд і рядів — 0, якщо вписано одним числом). */
    val data: String = "",
) {
    companion object {
        const val KIND_CALC = 0
        const val KIND_PALLET = 1
        /** Підсумок закритої доставки: data — «PA;рядків;палет;коробок;кг;id доставки», label — назва доставки. */
        const val KIND_DELIVERY = 2
    }
}

@Dao
interface TapeDao {
    @Query("SELECT * FROM tape ORDER BY createdAt ASC, id ASC")
    fun all(): Flow<List<TapeEntry>>

    @Insert
    suspend fun insert(entry: TapeEntry): Long

    @Update
    suspend fun update(entry: TapeEntry)

    @Delete
    suspend fun delete(entries: List<TapeEntry>)

    /** Старіші за [before] — прибираємо (стрічка не росте безкінечно). */
    @Query("DELETE FROM tape WHERE createdAt < :before")
    suspend fun deleteOlderThan(before: Long)
}

/**
 * Версія 2 — доставки: преадвайси, їхні рядки й фото, довідник ваги SKU (нові таблиці, стрічка без змін).
 * Версія 3 — назва, рампа й час доставки; у рядку — «ряд × рядів», де він на фото, коли підтверджено (нові стовпці
 * з типовими значеннями).
 */
@Database(
    entities = [TapeEntry::class, Delivery::class, Advice::class, AdviceLine::class, AdvicePhoto::class, SkuWeight::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class TapeDatabase : RoomDatabase() {
    abstract fun tape(): TapeDao
    abstract fun delivery(): DeliveryDao

    companion object {
        @Volatile private var instance: TapeDatabase? = null

        fun get(context: Context): TapeDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TapeDatabase::class.java, "tally.db").build().also { instance = it }
        }
    }
}
