package com.example.data.repository

import com.example.data.database.GearDao
import com.example.data.model.CheckoutLog
import com.example.data.model.GearItem
import kotlinx.coroutines.flow.Flow

class GearRepository(private val gearDao: GearDao) {

    val allGearItems: Flow<List<GearItem>> = gearDao.getAllGearItems()
    val allLogs: Flow<List<CheckoutLog>> = gearDao.getAllLogs()

    suspend fun getGearItemById(id: Int): GearItem? {
        return gearDao.getGearItemById(id)
    }

    fun getGearItemsByCategory(category: String): Flow<List<GearItem>> {
        return gearDao.getGearItemsByCategory(category)
    }

    suspend fun insertGearItem(item: GearItem): Long {
        return gearDao.insertGearItem(item)
    }

    suspend fun insertGearItems(items: List<GearItem>) {
        gearDao.insertGearItems(items)
    }

    suspend fun deleteGearItem(item: GearItem) {
        gearDao.deleteGearItem(item)
    }

    suspend fun deleteAllGear() {
        gearDao.deleteAllGear()
    }

    suspend fun clearAllGearAndInsertDefaults(defaultItems: List<GearItem>) {
        gearDao.deleteAllGear()
        gearDao.deleteAllLogs()
        gearDao.insertGearItems(defaultItems)
    }

    suspend fun insertLog(log: CheckoutLog) {
        gearDao.insertLog(log)
    }

    suspend fun clearLogs() {
        gearDao.deleteAllLogs()
    }
}
