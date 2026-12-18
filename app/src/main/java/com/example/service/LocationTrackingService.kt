package com.example.service

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.tracking.DailyReportNotifications
import com.example.data.tracking.TrackingCoordinator
import com.example.data.tracking.TrackingWatchdogWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LocationTrackingService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        DailyReportNotifications.ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_TRACKING) {
            val coordinator = TrackingCoordinator.getInstance(applicationContext)
            coordinator.flushPendingMovementSegmentBlocking()
            coordinator.flushBufferedPointsBlocking()
            stopForegroundCompat()
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        val coordinator = TrackingCoordinator.getInstance(applicationContext)
        if (!coordinator.isAutoTrackingEnabled() || !hasLocationPermission(this)) {
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        val promoted = promoteToForeground()
        if (!promoted) {
            _isRunning.value = false
            stopSelf()
            return START_NOT_STICKY
        }

        _isRunning.value = true
        coordinator.startRealGpsTracking()
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val coordinator = TrackingCoordinator.getInstance(applicationContext)
        coordinator.flushBufferedPointsBlocking()
        if (coordinator.isAutoTrackingEnabled() && hasLocationPermission(applicationContext)) {
            TrackingWatchdogWorker.enqueueImmediateRecovery(applicationContext)
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        val coordinator = TrackingCoordinator.getInstance(applicationContext)
        coordinator.flushBufferedPointsBlocking()
        if (coordinator.isAutoTrackingEnabled() && hasLocationPermission(applicationContext)) {
            TrackingWatchdogWorker.enqueueImmediateRecovery(applicationContext)
        } else {
            coordinator.locationTracker.stopGps()
        }
        super.onDestroy()
    }

    private fun promoteToForeground(): Boolean {
        val notification = DailyReportNotifications.buildTrackingForegroundNotification(this)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    DailyReportNotifications.TRACKING_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(DailyReportNotifications.TRACKING_NOTIFICATION_ID, notification)
            }
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "Cannot start location foreground service without runtime permission", se)
            false
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "Foreground service start blocked by background restriction", e)
                false
            } else {
                Log.e(TAG, "Failed to promote LocationTrackingService to foreground", e)
                false
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun stopForegroundCompat() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                stopForeground(true)
            }
        }
    }

    companion object {
        private const val TAG = "LocationTrackingService"
        const val ACTION_START_TRACKING = "com.example.action.START_LOCATION_TRACKING"
        const val ACTION_STOP_TRACKING = "com.example.action.STOP_LOCATION_TRACKING"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun hasLocationPermission(context: Context): Boolean {
            val fine = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            val coarse = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            return fine || coarse
        }

        fun hasBackgroundLocationPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                hasLocationPermission(context)
            }
        }

        fun startIfPermitted(context: Context, fromBackground: Boolean = false): Boolean {
            val coordinator = TrackingCoordinator.getInstance(context)
            if (!coordinator.isAutoTrackingEnabled() || !hasLocationPermission(context)) {
                return false
            }
            if (fromBackground &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                !hasBackgroundLocationPermission(context)
            ) {
                Log.d(TAG, "Skipping background FGS start on Android 14+ without ACCESS_BACKGROUND_LOCATION")
                return false
            }
            val intent = Intent(context, LocationTrackingService::class.java).apply {
                action = ACTION_START_TRACKING
            }
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Exception) {
                Log.w(TAG, "Deferred service start due to OS restriction: ${e.message}")
                false
            }
        }

        fun stopService(context: Context) {
            runCatching {
                context.stopService(Intent(context, LocationTrackingService::class.java))
            }
            _isRunning.value = false
        }
    }
}
