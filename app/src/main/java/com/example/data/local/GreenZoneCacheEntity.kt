package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "green_zone_cache")
data class GreenZoneCacheEntity(
    @PrimaryKey val viewportKey: String,
    val centerLat: Double,
    val centerLon: Double,
    val processedOsmJson: String,
    val zonesJson: String,
    val cityBaselineJson: String,
    val osmFetchedAtMs: Long,
    val airFetchedAtMs: Long
)
