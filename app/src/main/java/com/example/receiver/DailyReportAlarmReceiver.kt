package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.tracking.DailyReportWorker
import com.example.domain.CalendarDateHelper

class DailyReportAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val dateKey = intent?.getStringExtra(DailyReportWorker.KEY_TARGET_DATE_KEY)
            ?: CalendarDateHelper.formatDateKey(System.currentTimeMillis())
        runCatching {
            val req = OneTimeWorkRequestBuilder<DailyReportWorker>()
                .setInputData(
                    Data.Builder()
                        .putString(DailyReportWorker.KEY_TARGET_DATE_KEY, dateKey)
                        .build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "road_guide_daily_report_alarm_$dateKey",
                ExistingWorkPolicy.KEEP,
                req
            )
        }
    }
}
