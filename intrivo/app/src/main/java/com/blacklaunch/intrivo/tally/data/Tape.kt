package com.blacklaunch.intrivo.tally.data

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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
 * Версія 4 — доставку перенесено в загальну складську програму: її таблиці й підсумки в стрічці прибрано.
 * Версія 2 — доставки: преадвайси, їхні рядки й фото, довідник ваги SKU (нові таблиці, стрічка без змін).
 * Версія 3 — назва, рампа й час доставки; у рядку — «ряд × рядів», де він на фото, коли підтверджено (нові стовпці
 * з типовими значеннями).
 */
@Database(
    entities = [TapeEntry::class],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class TapeDatabase : RoomDatabase() {
    abstract fun tape(): TapeDao

    companion object {
        /** 3 → 4: таблиці доставки й підсумки доставок у стрічці (kind = 2) — геть; розрахунки й палети лишаються. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf("advice_line", "advice_photo", "advice", "delivery", "sku_weight").forEach { db.execSQL("DROP TABLE IF EXISTS `$it`") }
                db.execSQL("DELETE FROM tape WHERE kind = 2")
            }
        }

        @Volatile private var instance: TapeDatabase? = null

        fun get(context: Context): TapeDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, TapeDatabase::class.java, "tally_tape.db")
                .addMigrations(MIGRATION_3_4)
                .build().also { instance = it }
        }
    }
}
