package com.blacklaunch.intrivo.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * База Intrivo: доставки, преадвайси, рядки, фото й довідник ваги. Версія 8 (…; 7→8: «перевірено», дата рядка, SKU з датою; 8→9: новий продукт; 6→7: як прийнято — групи, коробка, вузик; вузики; брак і надлишок; варіанти pack-config). Кожна зміна схеми — нова версія з явною
 * міграцією; схема — у `app/schemas`.
 */
@Database(
    entities = [Delivery::class, Advice::class, AdviceLine::class, AdvicePhoto::class, SkuWeight::class, Receipt::class, DocLine::class, Cart::class, Discrepancy::class, SkuDate::class],
    version = 9,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun delivery(): DeliveryDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "intrivo.db").build().also { instance = it }
        }
    }
}
