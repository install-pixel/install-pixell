package com.blacklaunch.intrivo.intake.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CardDao {
    @Query("SELECT * FROM cards ORDER BY createdAt DESC, id DESC")
    fun all(): Flow<List<ProductCard>>

    @Query("SELECT * FROM cards ORDER BY createdAt DESC, id DESC")
    suspend fun snapshot(): List<ProductCard>

    @Insert
    suspend fun insert(card: ProductCard): Long

    @Update
    suspend fun update(card: ProductCard)

    @Delete
    suspend fun delete(card: ProductCard)
}
