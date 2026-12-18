package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "location_points",
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["dateKey"]),
        Index(value = ["isProcessed"])
    ]
)
data class LocationPointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long,
    val latitude: Double,
    val longitude: Double,
    val speedKmh: Float,
    val accuracyMeters: Float,
    val altitude: Double = 0.0,
    val provider: String = "gps",
    val dateKey: String = "",
    val segmentUuid: String = "",
    val isProcessed: Boolean = false
)
