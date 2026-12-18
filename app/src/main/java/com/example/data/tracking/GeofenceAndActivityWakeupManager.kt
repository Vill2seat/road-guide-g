package com.example.data.tracking

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.receiver.GeofenceAndActivityWakeupReceiver
import com.example.service.LocationTrackingService
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.DetectedActivity
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices

/**
 * Hardware-backed stationary exit Geofence + ActivityTransition wakeups so stationary periods
 * can safely back off GPS polling to 90s while waking immediately when the user departs.
 */
class GeofenceAndActivityWakeupManager(private val context: Context) {

    @Volatile
    private var stationaryGeofenceRegistered = false

    @Volatile
    private var lastAnchorLat: Double = Double.NaN

    @Volatile
    private var lastAnchorLon: Double = Double.NaN

    @Volatile
    private var activityTransitionsRegistered = false

    private fun geofencePendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceAndActivityWakeupReceiver::class.java).apply {
            action = GeofenceAndActivityWakeupReceiver.ACTION_STATIONARY_GEOFENCE_EXIT
        }
        val mutability = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, REQ_GEOFENCE, intent, mutability)
    }

    private fun activityTransitionPendingIntent(): PendingIntent {
        val intent = Intent(context, GeofenceAndActivityWakeupReceiver::class.java).apply {
            action = GeofenceAndActivityWakeupReceiver.ACTION_ACTIVITY_TRANSITION
        }
        val mutability = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, REQ_ACTIVITY, intent, mutability)
    }

    @SuppressLint("MissingPermission")
    fun registerStationaryGeofence(latitude: Double, longitude: Double) {
        if (!hasFineLocationPermission() || !LocationTrackingService.hasBackgroundLocationPermission(context)) return
        if (stationaryGeofenceRegistered &&
            !lastAnchorLat.isNaN() &&
            !lastAnchorLon.isNaN() &&
            kotlin.math.abs(lastAnchorLat - latitude) < 0.0004 &&
            kotlin.math.abs(lastAnchorLon - longitude) < 0.0004
        ) {
            return
        }

        runCatching {
            val client = LocationServices.getGeofencingClient(context)
            val geofence = Geofence.Builder()
                .setRequestId(STATIONARY_GEOFENCE_ID)
                .setCircularRegion(latitude, longitude, 100f)
                .setExpirationDuration(Geofence.NEVER_EXPIRE)
                .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_EXIT)
                .setNotificationResponsiveness(15_000)
                .build()

            val request = GeofencingRequest.Builder()
                .setInitialTrigger(0)
                .addGeofence(geofence)
                .build()

            client.addGeofences(request, geofencePendingIntent())
                .addOnSuccessListener {
                    stationaryGeofenceRegistered = true
                    lastAnchorLat = latitude
                    lastAnchorLon = longitude
                }
                .addOnFailureListener { err ->
                    Log.d(TAG, "Stationary geofence registration skipped: ${err.message}")
                }
        }.onFailure { err ->
            Log.d(TAG, "Geofencing unavailable: ${err.message}")
        }
    }

    fun clearStationaryGeofence() {
        if (!stationaryGeofenceRegistered) return
        stationaryGeofenceRegistered = false
        lastAnchorLat = Double.NaN
        lastAnchorLon = Double.NaN
        runCatching {
            LocationServices.getGeofencingClient(context)
                .removeGeofences(listOf(STATIONARY_GEOFENCE_ID))
        }
    }

    @SuppressLint("MissingPermission")
    fun ensureActivityTransitionUpdatesRegistered() {
        if (activityTransitionsRegistered) return
        if (!hasActivityRecognitionPermission()) return

        runCatching {
            val transitions = listOf(
                DetectedActivity.IN_VEHICLE,
                DetectedActivity.ON_BICYCLE,
                DetectedActivity.ON_FOOT,
                DetectedActivity.WALKING,
                DetectedActivity.RUNNING
            ).map { activity ->
                ActivityTransition.Builder()
                    .setActivityType(activity)
                    .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                    .build()
            }
            val request = ActivityTransitionRequest(transitions)
            ActivityRecognition.getClient(context)
                .requestActivityTransitionUpdates(request, activityTransitionPendingIntent())
                .addOnSuccessListener {
                    activityTransitionsRegistered = true
                }
                .addOnFailureListener { err ->
                    Log.d(TAG, "Activity transition registration skipped: ${err.message}")
                }
        }.onFailure { err ->
            Log.d(TAG, "ActivityRecognition unavailable: ${err.message}")
        }
    }

    fun refreshRegistrationsIfPermitted(lastLat: Double?, lastLon: Double?, isStationary: Boolean) {
        ensureActivityTransitionUpdatesRegistered()
        if (isStationary && lastLat != null && lastLon != null) {
            registerStationaryGeofence(lastLat, lastLon)
        }
    }

    @SuppressLint("MissingPermission")
    fun clearAll() {
        clearStationaryGeofence()
        if (activityTransitionsRegistered && hasActivityRecognitionPermission()) {
            activityTransitionsRegistered = false
            runCatching {
                ActivityRecognition.getClient(context)
                    .removeActivityTransitionUpdates(activityTransitionPendingIntent())
            }
        }
    }

    private fun hasFineLocationPermission(): Boolean {
        return LocationTrackingService.hasLocationPermission(context) &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasActivityRecognitionPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACTIVITY_RECOGNITION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        private const val TAG = "WakeupManager"
        private const val STATIONARY_GEOFENCE_ID = "road_guide_stationary_anchor"
        private const val REQ_GEOFENCE = 4301
        private const val REQ_ACTIVITY = 4302
    }
}
