package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "checkout_logs")
data class CheckoutLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val gearItemId: Int,
    val gearItemName: String,
    val action: String, // "Check Out", "Check In", "Move", "Import"
    val user: String, // Name of the person who checked it out
    val fromLocation: String,
    val toLocation: String,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String? = null
)
