package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.tracking.TrackingCoordinator
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent

class GeofenceAndActivityWakeupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val coordinator = TrackingCoordinator.getInstance(context)
        if (!coordinator.isAutoTrackingEnabled()) return

        when (action) {
            ACTION_STATIONARY_GEOFENCE_EXIT -> {
                val event = GeofencingEvent.fromIntent(intent)
                if (event != null && !event.hasError() && event.geofenceTransition == Geofence.GEOFENCE_TRANSITION_EXIT) {
                    coordinator.onWakeupSignalReceived(context, reason = "geofence_exit")
                }
            }
            ACTION_ACTIVITY_TRANSITION -> {
                if (ActivityTransitionResult.hasResult(intent)) {
                    val res = ActivityTransitionResult.extractResult(intent) ?: return
                    val moved = res.transitionEvents.any { ev ->
                        ev.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER &&
                            ev.activityType != DetectedActivity.STILL
                    }
                    if (moved) {
                        coordinator.onWakeupSignalReceived(context, reason = "activity_transition")
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_STATIONARY_GEOFENCE_EXIT = "com.example.action.STATIONARY_GEOFENCE_EXIT"
        const val ACTION_ACTIVITY_TRANSITION = "com.example.action.ACTIVITY_TRANSITION_WAKEUP"
    }
}
