package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DailyReportDao {
    @Query("SELECT * FROM daily_reports ORDER BY dateKey DESC")
    fun getAllReports(): Flow<List<DailyReportEntity>>

    @Query("SELECT * FROM daily_reports ORDER BY dateKey DESC")
    suspend fun getAllReportsSync(): List<DailyReportEntity>

    @Query("SELECT * FROM daily_reports WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getReportByDateKey(dateKey: String): DailyReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReport(report: DailyReportEntity)

    @Query("UPDATE daily_reports SET notified = 1 WHERE dateKey = :dateKey")
    suspend fun markNotified(dateKey: String)

    @Query("DELETE FROM daily_reports")
    suspend fun clearAll()
}
