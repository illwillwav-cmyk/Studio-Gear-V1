package com.example.data.database

import androidx.room.*
import com.example.data.model.CheckoutLog
import com.example.data.model.GearItem
import kotlinx.coroutines.flow.Flow

@Dao
interface GearDao {
    @Query("SELECT * FROM gear_items ORDER BY category ASC, name ASC")
    fun getAllGearItems(): Flow<List<GearItem>>

    @Query("SELECT * FROM gear_items WHERE id = :id LIMIT 1")
    suspend fun getGearItemById(id: Int): GearItem?

    @Query("SELECT * FROM gear_items WHERE category = :category ORDER BY name ASC")
    fun getGearItemsByCategory(category: String): Flow<List<GearItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGearItem(item: GearItem): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGearItems(items: List<GearItem>)

    @Delete
    suspend fun deleteGearItem(item: GearItem)

    @Query("DELETE FROM gear_items")
    suspend fun deleteAllGear()

    @Query("SELECT * FROM checkout_logs ORDER BY timestamp DESC")
    fun getAllLogs(): Flow<List<CheckoutLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: CheckoutLog)

    @Query("DELETE FROM checkout_logs")
    suspend fun deleteAllLogs()
}
