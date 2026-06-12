package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "gear_items")
data class GearItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val manufacturer: String = "",
    val category: String, // e.g., Microphones, Compressors, EQs, Guitar Pedals, Cables, Rack Gear, Synths, Pianos, Keyboards
    val location: String, // Studio B, Studio C, Studio D, Closet, Warehouse, Buzz Room, Iso Hallway, Lobby, Live Room
    val status: String = "Checked In", // Checked In, Checked Out
    val checkedOutTo: String? = null,
    val checkedOutAt: Long? = null,
    val itemNumber: String = "",
    val serialNumber: String = "",
    val acquiredFrom: String = "",
    val priceToSell: String = "",
    val notes: String = "",
    val lastUpdated: Long = System.currentTimeMillis()
)
