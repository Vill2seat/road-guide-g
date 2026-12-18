package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.ActivityType
import com.example.data.model.ExposureCategory
import kotlinx.coroutines.flow.Flow

data class RouteSummaryTuple(
    val id: Long,
    val title: String,
    val activityType: ActivityType,
    val startTime: Long,
    val endTime: Long,
    val durationSeconds: Long,
    val distanceMeters: Int,
    val avgSpeedKmh: Float,
    val exposureScore: Int,
    val exposureCategory: ExposureCategory,
    val greenZonePercent: Int,
    val journeyId: String,
    val journeyTitle: String,
    val originLabel: String,
    val destinationLabel: String,
    val segmentUuid: String
)

@Dao
interface RouteDao {
    @Query("SELECT * FROM routes ORDER BY startTime DESC")
    fun getAllRoutes(): Flow<List<RouteEntity>>

    @Query(
        "SELECT id, title, activityType, startTime, endTime, durationSeconds, distanceMeters, " +
            "avgSpeedKmh, exposureScore, exposureCategory, greenZonePercent, journeyId, journeyTitle, " +
            "originLabel, destinationLabel, segmentUuid FROM routes ORDER BY startTime DESC"
    )
    fun getAllRouteSummaries(): Flow<List<RouteSummaryTuple>>

    @Query(
        "SELECT id, title, activityType, startTime, endTime, durationSeconds, distanceMeters, " +
            "avgSpeedKmh, exposureScore, exposureCategory, greenZonePercent, journeyId, journeyTitle, " +
            "originLabel, destinationLabel, segmentUuid FROM routes ORDER BY startTime DESC LIMIT :limit"
    )
    suspend fun getRecentRouteSummariesSync(limit: Int): List<RouteSummaryTuple>

    @Query("SELECT * FROM routes WHERE id = :id LIMIT 1")
    suspend fun getRouteById(id: Long): RouteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoute(route: RouteEntity): Long

    @Update
    suspend fun updateRoute(route: RouteEntity)

    @Query("UPDATE routes SET journeyId = :journeyId, journeyTitle = :journeyTitle WHERE id = :id")
    suspend fun updateRouteJourneyMetadata(id: Long, journeyId: String, journeyTitle: String)

    @Query(
        "UPDATE routes SET title = :title, activityType = :activityType, endTime = :endTime, " +
            "durationSeconds = :durationSeconds, distanceMeters = :distanceMeters, avgSpeedKmh = :avgSpeedKmh, " +
            "exposureScore = :exposureScore, exposureCategory = :exposureCategory, " +
            "dataCompletenessPercent = :dataCompletenessPercent, greenZonePercent = :greenZonePercent, " +
            "roadProximityPercent = :roadProximityPercent, industrialProximityPercent = :industrialProximityPercent, " +
            "factorExplanation = :factorExplanation, destinationLabel = :destinationLabel, " +
            "journeyId = :journeyId, journeyTitle = :journeyTitle WHERE id = :id"
    )
    suspend fun updateRouteMetadata(
        id: Long,
        title: String,
        activityType: ActivityType,
        endTime: Long,
        durationSeconds: Long,
        distanceMeters: Int,
        avgSpeedKmh: Float,
        exposureScore: Int,
        exposureCategory: ExposureCategory,
        dataCompletenessPercent: Int,
        greenZonePercent: Int,
        roadProximityPercent: Int,
        industrialProximityPercent: Int,
        factorExplanation: String,
        destinationLabel: String,
        journeyId: String,
        journeyTitle: String
    )

    @Delete
    suspend fun deleteRoute(route: RouteEntity)

    @Query("DELETE FROM routes WHERE id = :id")
    suspend fun deleteRouteById(id: Long)

    @Query("DELETE FROM routes WHERE startTime < :cutoffEpochMs")
    suspend fun deleteRoutesOlderThan(cutoffEpochMs: Long): Int

    @Query("DELETE FROM routes")
    suspend fun clearAllRoutes()

    @Query("SELECT * FROM routes WHERE startTime >= :startMs AND startTime < :endMs ORDER BY startTime ASC")
    suspend fun getRoutesBetween(startMs: Long, endMs: Long): List<RouteEntity>

    @Query("SELECT * FROM routes ORDER BY startTime DESC")
    suspend fun getAllRoutesSync(): List<RouteEntity>

    @Query("SELECT COUNT(*) FROM routes")
    suspend fun getRouteCount(): Int
}
