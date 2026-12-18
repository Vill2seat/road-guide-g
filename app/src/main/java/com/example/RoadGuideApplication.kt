package com.example

import android.app.Application
import com.example.data.api.SharedNetworkClient
import com.example.data.tracking.DailyReportNotifications
import com.example.data.tracking.DailyReportScheduler
import com.example.data.tracking.TrackingCoordinator
import com.example.data.tracking.TrackingWatchdogWorker
import com.example.domain.DailyReportGenerator
import com.example.service.LocationTrackingService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class RoadGuideApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        SharedNetworkClient.init(this)
        DailyReportNotifications.ensureChannels(this)
        DailyReportScheduler.scheduleNextDailyReport(this)
        TrackingWatchdogWorker.schedulePeriodicWatchdog(this)

        val coordinator = TrackingCoordinator.getInstance(this)
        coordinator.recoverUnprocessedPointsAsync()

        appScope.launch {
            runCatching {
                DailyReportGenerator.checkAndGenerateMissedReportsIfNeeded(
                    context = applicationContext,
                    postCatchUpNotification = false
                )
            }
        }

        if (coordinator.isAutoTrackingEnabled() &&
            LocationTrackingService.hasLocationPermission(this)
        ) {
            LocationTrackingService.startIfPermitted(this)
        }
    }
}
