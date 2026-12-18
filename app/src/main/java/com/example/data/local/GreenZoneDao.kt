package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class GreenZoneCacheMeta(
    val viewportKey: String,
    val centerLat: Double,
    val centerLon: Double,
    val osmFetchedAtMs: Long,
    val airFetchedAtMs: Long
)

@Dao
interface GreenZoneDao {
    @Query("SELECT * FROM green_zone_cache ORDER BY airFetchedAtMs DESC")
    fun observeAllCachedViewports(): Flow<List<GreenZoneCacheEntity>>

    @Query("SELECT * FROM green_zone_cache WHERE viewportKey = :key LIMIT 1")
    suspend fun getByKey(key: String): GreenZoneCacheEntity?

    @Query("SELECT * FROM green_zone_cache ORDER BY airFetchedAtMs DESC")
    suspend fun getAllSnapshots(): List<GreenZoneCacheEntity>

    @Query(
        "SELECT viewportKey, centerLat, centerLon, osmFetchedAtMs, airFetchedAtMs " +
            "FROM green_zone_cache ORDER BY airFetchedAtMs DESC"
    )
    suspend fun getAllCacheMeta(): List<GreenZoneCacheMeta>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCache(entry: GreenZoneCacheEntity)

    @Query("DELETE FROM green_zone_cache WHERE osmFetchedAtMs < :cutoffMs")
    suspend fun pruneExpiredOsmGeometry(cutoffMs: Long)
}
