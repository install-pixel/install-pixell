package com.blacklaunch.intrivo.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * База Intrivo: доставки, преадвайси, рядки, фото й довідник ваги. Версія 2 (1→2: як приймаємо — «Розкласти» / «Уже на палетах»). Кожна зміна схеми — нова версія з явною
 * міграцією; схема — у `app/schemas`.
 */
@Database(
    entities = [Delivery::class, Advice::class, AdviceLine::class, AdvicePhoto::class, SkuWeight::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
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
