package com.example.domain

import com.example.data.model.ActivityType
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class DailyJourneySegmentSummary(
    val activityType: String,
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMinutes: Int,
    val distanceMeters: Int
)

@JsonClass(generateAdapter = true)
data class DailyJourneySummary(
    val journeyId: String,
    val title: String,
    val originLabel: String,
    val destinationLabel: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMinutes: Int,
    val distanceMeters: Int,
    val segments: List<DailyJourneySegmentSummary>
)

@JsonClass(generateAdapter = true)
data class DailyStaySummary(
    val stayUuid: String,
    val label: String,
    val category: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationMinutes: Int,
    val latitude: Double,
    val longitude: Double
)

fun ActivityType.toShortDisplayRu(): String = when (this) {
    ActivityType.WALK -> "Пешком"
    ActivityType.RUN -> "Бег"
    ActivityType.BIKE -> "Велосипед"
    ActivityType.CAR -> "Авто"
    ActivityType.TRANSIT -> "Транспорт"
    ActivityType.STATIONARY -> "Ожидание"
}
