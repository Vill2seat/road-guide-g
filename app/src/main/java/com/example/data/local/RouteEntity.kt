package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.ActivityType
import com.example.data.model.ExposureCategory
import com.example.data.model.RoutePoint
import com.example.data.model.RouteSegment

@Entity(tableName = "routes")
data class RouteEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val activityType: ActivityType,
    val startTime: Long,
    val endTime: Long,
    val durationSeconds: Long,
    val distanceMeters: Int,
    val avgSpeedKmh: Float,
    val exposureScore: Int,
    val exposureCategory: ExposureCategory,
    val dataCompletenessPercent: Int,
    val pm25Avg: Float,
    val pm10Avg: Float,
    val no2Avg: Float,
    val o3Avg: Float,
    val so2Avg: Float = 0f,
    val coAvg: Float = 0f,
    val temperatureAvg: Float,
    val humidityAvg: Int,
    val greenZonePercent: Int,
    val roadProximityPercent: Int,
    val industrialProximityPercent: Int,
    val factorExplanation: String,
    val recommendations: List<String>,
    val points: List<RoutePoint>,
    val segments: List<RouteSegment>,
    val journeyId: String = "",
    val journeyTitle: String = "",
    val originLabel: String = "",
    val destinationLabel: String = "",
    val segmentUuid: String = ""
) {
    fun toSummaryTuple(): RouteSummaryTuple = RouteSummaryTuple(
        id = id,
        title = title,
        activityType = activityType,
        startTime = startTime,
        endTime = endTime,
        durationSeconds = durationSeconds,
        distanceMeters = distanceMeters,
        avgSpeedKmh = avgSpeedKmh,
        exposureScore = exposureScore,
        exposureCategory = exposureCategory,
        greenZonePercent = greenZonePercent,
        journeyId = journeyId,
        journeyTitle = journeyTitle,
        originLabel = originLabel,
        destinationLabel = destinationLabel,
        segmentUuid = segmentUuid
    )
}

