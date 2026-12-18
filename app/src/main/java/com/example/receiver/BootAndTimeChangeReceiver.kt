package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.tracking.DailyReportScheduler
import com.example.data.tracking.TrackingCoordinator
import com.example.data.tracking.TrackingWatchdogWorker
import com.example.service.LocationTrackingService

class BootAndTimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                DailyReportScheduler.scheduleNextDailyReport(context, forceReschedule = true)
                TrackingWatchdogWorker.schedulePeriodicWatchdog(context)
                TrackingWatchdogWorker.enqueueImmediateRecovery(context)
                if (TrackingCoordinator.getInstance(context).isAutoTrackingEnabled() &&
                    LocationTrackingService.hasLocationPermission(context)
                ) {
                    LocationTrackingService.startIfPermitted(context, fromBackground = true)
                }
            }

            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED -> {
                DailyReportScheduler.scheduleNextDailyReport(context, forceReschedule = true)
            }
        }
    }
}
