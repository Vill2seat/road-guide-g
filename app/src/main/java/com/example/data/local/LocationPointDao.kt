package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface LocationPointDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoint(point: LocationPointEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPoints(points: List<LocationPointEntity>)

    @Query("SELECT * FROM location_points WHERE dateKey = :dateKey ORDER BY timestamp ASC")
    suspend fun getPointsByDateKey(dateKey: String): List<LocationPointEntity>

    @Query("SELECT * FROM location_points WHERE isProcessed = 0 AND timestamp >= :sinceMs ORDER BY timestamp ASC")
    suspend fun getUnprocessedPointsSince(sinceMs: Long): List<LocationPointEntity>

    @Query("SELECT * FROM location_points WHERE timestamp >= :startMs AND timestamp < :endMs ORDER BY timestamp ASC")
    suspend fun getPointsBetween(startMs: Long, endMs: Long): List<LocationPointEntity>

    @Query("UPDATE location_points SET isProcessed = 1, segmentUuid = :segmentUuid WHERE timestamp >= :startMs AND timestamp <= :endMs")
    suspend fun markRangeProcessed(startMs: Long, endMs: Long, segmentUuid: String)

    @Query("UPDATE location_points SET isProcessed = 1 WHERE timestamp <= :upToMs AND isProcessed = 0")
    suspend fun markAllProcessedUpTo(upToMs: Long)

    @Query("SELECT COUNT(*) FROM location_points")
    suspend fun getCount(): Int

    @Query("SELECT COUNT(*) FROM location_points WHERE dateKey = :dateKey")
    suspend fun getCountForDate(dateKey: String): Int

    @Query("DELETE FROM location_points WHERE timestamp < :cutoffEpochMs")
    suspend fun deletePointsOlderThan(cutoffEpochMs: Long): Int

    @Query("DELETE FROM location_points")
    suspend fun clearAll()
}
