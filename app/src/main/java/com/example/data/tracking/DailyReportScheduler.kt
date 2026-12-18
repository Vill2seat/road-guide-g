package com.example.data.tracking

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.domain.CalendarDateHelper
import com.example.receiver.DailyReportAlarmReceiver
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object DailyReportScheduler {

    private const val TAG = "DailyReportScheduler"
    const val UNIQUE_DAILY_REPORT_WORK = "road_guide_daily_22_report_work"
    private const val ALARM_REQUEST_CODE = 4222

    private const val PREFS_NAME = "road_guide_prefs"
    private const val KEY_LAST_SCHEDULE_SIG = "daily_report_schedule_sig"

    fun scheduleNextDailyReport(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        forceReschedule: Boolean = false
    ): Long {
        val nextTriggerMs = CalendarDateHelper.nextDailyReportTriggerMillis(
            nowMs = nowMs,
            hourOfDay = 22,
            minute = 0,
            timeZone = timeZone
        )
        val delayMs = (nextTriggerMs - nowMs).coerceAtLeast(1_000L)
        val targetDateKey = CalendarDateHelper.formatDateKey(nextTriggerMs, timeZone)
        val signature = "$targetDateKey|${timeZone.id}"

        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!forceReschedule && prefs.getString(KEY_LAST_SCHEDULE_SIG, null) == signature) {
            return nextTriggerMs
        }

        // 1. WorkManager OneTimeWorkRequest (survives process death & reboot via WorkManager DB)
        runCatching {
            val input = Data.Builder()
                .putString(DailyReportWorker.KEY_TARGET_DATE_KEY, targetDateKey)
                .build()
            val req = OneTimeWorkRequestBuilder<DailyReportWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(input)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_DAILY_REPORT_WORK,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }.onFailure {
            Log.w(TAG, "WorkManager schedule skipped/deferred: ${it.message}")
        }

        // 2. AlarmManager secondary wakeup at 22:00 local time (Doze-aware)
        runCatching {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return@runCatching
            val intent = Intent(context, DailyReportAlarmReceiver::class.java).apply {
                putExtra(DailyReportWorker.KEY_TARGET_DATE_KEY, targetDateKey)
            }
            val pending = PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (alarmManager.canScheduleExactAlarms()) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pending)
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pending)
                }
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTriggerMs, pending)
            }
        }

        prefs.edit().putString(KEY_LAST_SCHEDULE_SIG, signature).apply()
        return nextTriggerMs
    }
}
