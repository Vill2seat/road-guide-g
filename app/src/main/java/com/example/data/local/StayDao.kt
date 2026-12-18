package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StayDao {
    @Query("SELECT * FROM stays ORDER BY startTime DESC")
    fun getAllStays(): Flow<List<StayEntity>>

    @Query("SELECT * FROM stays WHERE dateKey = :dateKey ORDER BY startTime ASC")
    suspend fun getStaysByDateKey(dateKey: String): List<StayEntity>

    @Query("SELECT * FROM stays WHERE startTime < :endMs AND endTime >= :startMs ORDER BY startTime ASC")
    suspend fun getStaysOverlapping(startMs: Long, endMs: Long): List<StayEntity>

    @Query("SELECT * FROM stays WHERE isActive = 1 ORDER BY startTime DESC LIMIT 1")
    suspend fun getActiveStay(): StayEntity?

    @Query("SELECT * FROM stays ORDER BY startTime DESC LIMIT 200")
    suspend fun getRecentStaysSync(): List<StayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStay(stay: StayEntity): Long

    @Update
    suspend fun updateStay(stay: StayEntity)

    @Query("UPDATE stays SET isActive = 0 WHERE isActive = 1")
    suspend fun closeAllActiveStays()

    @Query("DELETE FROM stays WHERE endTime < :cutoffEpochMs")
    suspend fun deleteStaysOlderThan(cutoffEpochMs: Long): Int

    @Query("DELETE FROM stays")
    suspend fun clearAll()
}
