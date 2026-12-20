package com.blacklaunch.intrivo.intake.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [ProductCard::class], version = 6, exportSchema = true)
abstract class CardDatabase : RoomDatabase() {
    abstract fun cards(): CardDao

    companion object {
        /** 1 → 2: другий шар зі своєю розкладкою. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN layout2 TEXT")
                db.execSQL("ALTER TABLE cards ADD COLUMN perLayer2 INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** 2 → 3: позначка inner box (старі картки — «ні»). */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN inner INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** 3 → 4: EAN (номер виробника) у картці. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN ean TEXT")
            }
        }

        /** 4 → 5: позначка «Довгий товар» (старі картки — «ні»). */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN longItem INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** 5 → 6: стрілки ↑↑ у картці (старі картки — «ні»), щоб пробна розкладка знала, чи можна перекидати. */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN arrows INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile private var instance: CardDatabase? = null

        fun get(context: Context): CardDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, CardDatabase::class.java, "intake_cards.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6).build().also { instance = it }
        }
    }
}
