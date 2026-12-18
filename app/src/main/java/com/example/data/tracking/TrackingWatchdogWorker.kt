package com.example.data.tracking

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.domain.DailyReportGenerator
import com.example.service.LocationTrackingService
import java.util.concurrent.TimeUnit

class TrackingWatchdogWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val coordinator = TrackingCoordinator.getInstance(applicationContext)
        coordinator.recoverUnprocessedPointsSync()

        if (coordinator.isAutoTrackingEnabled() &&
            LocationTrackingService.hasLocationPermission(applicationContext)
        ) {
            if (!LocationTrackingService.isRunning.value) {
                LocationTrackingService.startIfPermitted(applicationContext, fromBackground = true)
            } else {
                coordinator.ensureIdleWatchdogRunning()
            }
        }

        DailyReportGenerator.checkAndGenerateMissedReportsIfNeeded(
            context = applicationContext,
            postCatchUpNotification = false
        )
        DailyReportScheduler.scheduleNextDailyReport(applicationContext)
        return Result.success()
    }

    companion object {
        const val UNIQUE_PERIODIC_WATCHDOG = "road_guide_tracking_watchdog_periodic"
        const val UNIQUE_IMMEDIATE_RECOVERY = "road_guide_tracking_immediate_recovery"

        fun schedulePeriodicWatchdog(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<TrackingWatchdogWorker>(
                    45,
                    TimeUnit.MINUTES
                ).build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC_WATCHDOG,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }

        fun enqueueImmediateRecovery(context: Context) {
            runCatching {
                val request = OneTimeWorkRequestBuilder<TrackingWatchdogWorker>()
                    .setInitialDelay(3, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context).enqueueUniqueWork(
                    UNIQUE_IMMEDIATE_RECOVERY,
                    ExistingWorkPolicy.REPLACE,
                    request
                )
            }
        }
    }
}
