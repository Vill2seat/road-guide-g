package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "stays",
    indices = [
        Index(value = ["dateKey"]),
        Index(value = ["startTime"]),
        Index(value = ["stayUuid"], unique = true)
    ]
)
data class StayEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val stayUuid: String,
    val label: String,
    val category: String, // HOME, WORK, PLACE
    val latitude: Double,
    val longitude: Double,
    val startTime: Long,
    val endTime: Long,
    val durationSeconds: Long,
    val dateKey: String,
    val isActive: Boolean = true
)
