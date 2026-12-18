package com.example.data.tracking

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.domain.CalendarDateHelper
import com.example.domain.DailyReportGenerator
import java.util.Calendar
import java.util.TimeZone

class DailyReportWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val tz = TimeZone.getDefault()
        val nowMs = System.currentTimeMillis()
        val targetDateKey = inputData.getString(KEY_TARGET_DATE_KEY)
            ?: resolveReportDateKey(nowMs, tz)

        return try {
            DailyReportGenerator.generateOrUpdateReportForDate(
                context = applicationContext,
                dateKey = targetDateKey,
                timeZone = tz,
                nowMs = nowMs,
                postNotification = true
            )
            DailyReportGenerator.checkAndGenerateMissedReportsIfNeeded(
                context = applicationContext,
                nowMs = nowMs,
                timeZone = tz,
                postCatchUpNotification = false
            )
            DailyReportScheduler.scheduleNextDailyReport(applicationContext)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun resolveReportDateKey(nowMs: Long, tz: TimeZone): String {
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMs }
        // If triggered shortly after midnight catch-up, report yesterday; otherwise report today
        if (cal.get(Calendar.HOUR_OF_DAY) < 6) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return CalendarDateHelper.formatDateKey(cal.timeInMillis, tz)
    }

    companion object {
        const val KEY_TARGET_DATE_KEY = "target_date_key"
    }
}
