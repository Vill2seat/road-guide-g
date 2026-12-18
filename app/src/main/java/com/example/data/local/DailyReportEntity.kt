package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "daily_reports")
data class DailyReportEntity(
    @PrimaryKey
    val dateKey: String, // YYYY-MM-DD local calendar day
    val generatedAtMs: Long,
    val lastUpdatedAtMs: Long,
    val walkingMinutes: Int,
    val runningMinutes: Int,
    val cyclingMinutes: Int,
    val drivingMinutes: Int,
    val transitMinutes: Int,
    val stayMinutes: Int,
    val tripCount: Int,
    val totalDistanceMeters: Int,
    val summaryText: String,
    val journeysJson: String,
    val staysJson: String,
    val notified: Boolean = false
)
