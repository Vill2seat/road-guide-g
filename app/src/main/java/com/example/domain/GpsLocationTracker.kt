package com.example.domain

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.HandlerThread
import android.os.Looper
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

enum class LocationPowerProfile {
    MOVING_FOREGROUND,
    MOVING_BACKGROUND,
    UNCERTAIN,
    STATIONARY
}

data class UserLocation(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double = 0.0,
    val speedKmh: Float = 0f,
    val accuracyMeters: Float = 5f,
    val isMock: Boolean = false,
    val hasRealFix: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

class GpsLocationTracker(private val context: Context) {
    private val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private var fusedClient: FusedLocationProviderClient? = try {
        LocationServices.getFusedLocationProviderClient(context)
    } catch (_: Exception) {
        null
    }

    private val _currentLocation = MutableStateFlow(
        UserLocation(
            latitude = 55.796127, // Kazan, Tatarstan center
            longitude = 49.106405,
            isMock = false,
            hasRealFix = false
        )
    )
    val currentLocation: StateFlow<UserLocation> = _currentLocation.asStateFlow()

    private val _isGpsActive = MutableStateFlow(false)
    val isGpsActive: StateFlow<Boolean> = _isGpsActive.asStateFlow()

    private var fusedCallback: LocationCallback? = null
    private var nativeLocationListener: LocationListener? = null
    private var locationThread: HandlerThread? = null
    private var fusedFallbackJob: Job? = null
    private var simulationJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    private var activeProfile: LocationPowerProfile = LocationPowerProfile.MOVING_FOREGROUND

    @Volatile
    private var hasReceivedFusedFix: Boolean = false

    @Volatile
    private var activeUpdateCallback: ((UserLocation) -> Unit)? = null

    private fun ensureLocationLooper(): Looper {
        val existing = locationThread
        if (existing != null && existing.isAlive) {
            return existing.looper
        }
        val created = HandlerThread("RoadGuideLocationThread").apply { start() }
        locationThread = created
        return created.looper
    }

    private fun detachLocationListeners() {
        fusedFallbackJob?.cancel()
        fusedFallbackJob = null
        hasReceivedFusedFix = false
        fusedCallback?.let {
            try { fusedClient?.removeLocationUpdates(it) } catch (_: Exception) {}
            fusedCallback = null
        }
        nativeLocationListener?.let {
            try { locationManager?.removeUpdates(it) } catch (_: Exception) {}
            nativeLocationListener = null
        }
        locationThread?.let { thread ->
            runCatching { thread.quitSafely() }
            locationThread = null
        }
    }

    private fun detachNativeFallbackOnly() {
        nativeLocationListener?.let {
            try { locationManager?.removeUpdates(it) } catch (_: Exception) {}
            nativeLocationListener = null
        }
    }

    internal fun processFusedLocationResult(
        result: LocationResult,
        onLocationUpdate: (UserLocation) -> Unit
    ) {
        val batch = result.locations
            .takeIf { it.isNotEmpty() }
            ?.sortedBy { it.time }
            ?: listOfNotNull(result.lastLocation)
        if (batch.isEmpty()) return

        if (!hasReceivedFusedFix) {
            hasReceivedFusedFix = true
            fusedFallbackJob?.cancel()
            fusedFallbackJob = null
            // Auto-detach native fallback once Fused delivers fixes cleanly
            detachNativeFallbackOnly()
        }
        for (loc in batch) {
            handleNewLocation(loc, onLocationUpdate)
        }
    }

    @SuppressLint("MissingPermission")
    fun startRealGps(
        onLocationUpdate: (UserLocation) -> Unit,
        profile: LocationPowerProfile = LocationPowerProfile.MOVING_FOREGROUND
    ) {
        stopSimulation()
        detachLocationListeners()
        _isGpsActive.value = true
        activeProfile = profile
        activeUpdateCallback = onLocationUpdate

        val looper = ensureLocationLooper()
        var gmsStarted = false

        // 1. Primary: Google Play Services FusedLocationProviderClient on dedicated background Looper
        if (fusedClient != null) {
            try {
                val request = buildFusedRequest(profile)
                val callback = object : LocationCallback() {
                    override fun onLocationResult(result: LocationResult) {
                        processFusedLocationResult(result, onLocationUpdate)
                    }
                }
                fusedCallback = callback
                fusedClient?.requestLocationUpdates(request, callback, looper)
                gmsStarted = true
            } catch (_: SecurityException) {
                _isGpsActive.value = false
                return
            } catch (_: Exception) {
                gmsStarted = false
            }
        }

        // Seed immediate initial fix once without keeping permanent duplicate listeners
        seedBestLastKnownLocation(onLocationUpdate)

        // 2. Fallback: Native Android LocationManager ONLY if Fused failed/unavailable,
        // or if Fused delivers no fixes within 15s (e.g., devices without GMS in Russia).
        if (!gmsStarted) {
            attachNativeLocationManager(profile, onLocationUpdate, looper)
        } else {
            fusedFallbackJob = scope.launch {
                delay(15_000L)
                if (isActive && _isGpsActive.value && !hasReceivedFusedFix && simulationJob == null) {
                    val activeCb = activeUpdateCallback ?: return@launch
                    val targetLooper = ensureLocationLooper()
                    attachNativeLocationManager(activeProfile, activeCb, targetLooper)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun updatePowerProfile(profile: LocationPowerProfile) {
        if (!_isGpsActive.value || simulationJob != null) {
            activeProfile = profile
            return
        }
        if (profile == activeProfile) return
        activeProfile = profile

        val callback = activeUpdateCallback ?: return
        val looper = ensureLocationLooper()

        val currentFused = fusedCallback
        if (fusedClient != null && currentFused != null) {
            try {
                fusedClient?.requestLocationUpdates(buildFusedRequest(profile), currentFused, looper)
            } catch (_: Exception) {
                // Fall through to native if Fused fails
            }
        }
        if (nativeLocationListener != null) {
            detachNativeFallbackOnly()
            attachNativeLocationManager(profile, callback, looper)
        }
    }

    @SuppressLint("MissingPermission")
    fun requestSingleImmediateFix() {
        val callback = activeUpdateCallback ?: return
        val client = fusedClient
        if (client != null) {
            try {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                    .addOnSuccessListener { loc ->
                        if (loc != null) {
                            handleNewLocation(loc, callback)
                        } else {
                            seedBestLastKnownLocation(callback)
                        }
                    }
                    .addOnFailureListener {
                        seedBestLastKnownLocation(callback)
                    }
                return
            } catch (_: Exception) {
                // Fallback below
            }
        }
        seedBestLastKnownLocation(callback)
    }

    private fun buildFusedRequest(profile: LocationPowerProfile): LocationRequest {
        return when (profile) {
            LocationPowerProfile.MOVING_FOREGROUND -> {
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 4_000L)
                    .setMinUpdateIntervalMillis(2_500L)
                    .setMinUpdateDistanceMeters(5f)
                    .setMaxUpdateDelayMillis(0L)
                    .build()
            }
            LocationPowerProfile.MOVING_BACKGROUND -> {
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 8_000L)
                    .setMinUpdateIntervalMillis(5_000L)
                    .setMinUpdateDistanceMeters(10f)
                    .setMaxUpdateDelayMillis(15_000L)
                    .build()
            }
            LocationPowerProfile.UNCERTAIN -> {
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 15_000L)
                    .setMinUpdateIntervalMillis(10_000L)
                    .setMinUpdateDistanceMeters(15f)
                    .setMaxUpdateDelayMillis(0L)
                    .build()
            }
            LocationPowerProfile.STATIONARY -> {
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, 90_000L)
                    .setMinUpdateIntervalMillis(60_000L)
                    .setMinUpdateDistanceMeters(35f)
                    .setMaxUpdateDelayMillis(0L)
                    .build()
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun seedBestLastKnownLocation(onLocationUpdate: (UserLocation) -> Unit) {
        val client = fusedClient
        if (client != null) {
            runCatching {
                client.lastLocation.addOnSuccessListener { loc ->
                    if (loc != null && !_currentLocation.value.hasRealFix) {
                        handleNewLocation(loc, onLocationUpdate)
                    }
                }
            }
        }
        val lm = locationManager ?: return
        runCatching {
            val lastGps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            val lastNet = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            val bestLast = when {
                lastGps != null && lastNet != null -> if (lastGps.time >= lastNet.time) lastGps else lastNet
                lastGps != null -> lastGps
                else -> lastNet
            }
            if (bestLast != null && (!_currentLocation.value.hasRealFix || bestLast.time > _currentLocation.value.timestamp)) {
                handleNewLocation(bestLast, onLocationUpdate)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun attachNativeLocationManager(
        profile: LocationPowerProfile,
        onLocationUpdate: (UserLocation) -> Unit,
        looper: Looper
    ) {
        val lm = locationManager ?: return
        try {
            val listener = object : LocationListener {
                override fun onLocationChanged(loc: Location) {
                    handleNewLocation(loc, onLocationUpdate)
                }
                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
            }
            nativeLocationListener = listener

            val (minTimeMs, minDistMeters, useGps) = when (profile) {
                LocationPowerProfile.MOVING_FOREGROUND -> Triple(4_000L, 5f, true)
                LocationPowerProfile.MOVING_BACKGROUND -> Triple(8_000L, 10f, true)
                LocationPowerProfile.UNCERTAIN -> Triple(15_000L, 15f, false)
                LocationPowerProfile.STATIONARY -> Triple(90_000L, 35f, false)
            }

            val gpsEnabled = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
            val netEnabled = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)

            if (useGps && gpsEnabled) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    minTimeMs,
                    minDistMeters,
                    listener,
                    looper
                )
            } else if (netEnabled) {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    minTimeMs,
                    minDistMeters,
                    listener,
                    looper
                )
            } else if (gpsEnabled) {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    minTimeMs,
                    minDistMeters,
                    listener,
                    looper
                )
            }
        } catch (_: SecurityException) {
            _isGpsActive.value = false
        } catch (_: Exception) {
            // Ignore fallback errors on unsupported environments
        }
    }

    private fun handleNewLocation(loc: Location, onLocationUpdate: (UserLocation) -> Unit) {
        val userLoc = UserLocation(
            latitude = loc.latitude,
            longitude = loc.longitude,
            altitude = loc.altitude,
            speedKmh = (loc.speed * 3.6f).coerceAtLeast(0f),
            accuracyMeters = loc.accuracy,
            isMock = false,
            hasRealFix = true,
            timestamp = loc.time
        )
        _currentLocation.value = userLoc
        _isGpsActive.value = true
        onLocationUpdate(userLoc)
    }

    fun stopGps() {
        activeUpdateCallback = null
        detachLocationListeners()
        stopSimulation()
        _isGpsActive.value = false
    }

    fun startSimulation(
        onLocationUpdate: (UserLocation) -> Unit,
        startLat: Double = 55.796127,
        startLon: Double = 49.106405,
        speedMultiplier: Float = 1.0f
    ) {
        stopGps()
        _isGpsActive.value = true
        simulationJob = scope.launch {
            var curLat = startLat
            var curLon = startLon
            var heading = 45.0
            var step = 0

            while (isActive) {
                delay(2000)
                step++

                if (step % 8 == 0) {
                    heading += Random.nextDouble(-30.0, 30.0)
                }

                val speedKmh = (5.2f * speedMultiplier) + Random.nextFloat() * 1.2f
                val distMeters = (speedKmh / 3.6f) * 2.0

                val dLat = (distMeters * Math.cos(Math.toRadians(heading))) / 111111.0
                val dLon = (distMeters * Math.sin(Math.toRadians(heading))) / (111111.0 * Math.cos(Math.toRadians(curLat)))

                curLat += dLat
                curLon += dLon

                val mockLoc = UserLocation(
                    latitude = curLat,
                    longitude = curLon,
                    altitude = 80.0 + Random.nextDouble(-1.0, 1.0),
                    speedKmh = speedKmh,
                    accuracyMeters = 3.5f,
                    isMock = true,
                    hasRealFix = true,
                    timestamp = System.currentTimeMillis()
                )
                _currentLocation.value = mockLoc
                withContext(Dispatchers.Main.immediate) {
                    onLocationUpdate(mockLoc)
                }
            }
        }
    }

    fun stopSimulation() {
        simulationJob?.cancel()
        simulationJob = null
    }
}
