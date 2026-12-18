package com.example.data.tracking

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.local.LocationPointEntity
import com.example.data.local.RouteEntity
import com.example.data.local.StayEntity
import com.example.data.model.ActivityType
import com.example.data.model.AirQualityData
import com.example.data.model.MotionState
import com.example.data.model.RoutePoint
import com.example.data.model.WeatherData
import com.example.data.repository.RouteRepository
import com.example.domain.AppLanguage
import com.example.domain.AppStrings
import com.example.domain.CalendarDateHelper
import com.example.domain.CompletedMovementSegment
import com.example.domain.EnvironmentalEngine
import com.example.domain.GpsLocationTracker
import com.example.domain.LocationPowerProfile
import com.example.domain.MovementSegmentationEngine
import com.example.domain.PlaceAndJourneyResolver
import com.example.domain.StationaryStaySnapshot
import com.example.domain.UserLocation
import com.example.ui.TrackingUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Single source of truth for Road Guide movement tracking across UI ViewModel, Foreground Service,
 * WorkManager recovery workers, and 22:00 daily report generation.
 */
class TrackingCoordinator private constructor(private val appContext: Context) {

    private val db = AppDatabase.getDatabase(appContext)
    val routeRepository = RouteRepository(db.routeDao(), db.stayDao(), db.locationPointDao())
    val locationPointDao = db.locationPointDao()
    val stayDao = db.stayDao()
    val dailyReportDao = db.dailyReportDao()

    val locationTracker = GpsLocationTracker(appContext)
    private val wakeupManager = GeofenceAndActivityWakeupManager(appContext)
    private val segmentationEngine = MovementSegmentationEngine()
    private val engineLock = Any()
    private val persistenceMutex = Mutex()
    private val stayMutex = Mutex()
    private val recoveryMutex = Mutex()
    private val pointBufferLock = Any()
    private val pendingPointBuffer = ArrayDeque<LocationPointEntity>()
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val processSessionTag = "live_${UUID.randomUUID().toString().take(8)}"

    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _trackingState = MutableStateFlow(
        TrackingUiState(
            isTimelineActive = prefs.getBoolean(KEY_AUTO_TRACKING_ENABLED, true)
        )
    )
    val trackingState: StateFlow<TrackingUiState> = _trackingState.asStateFlow()

    @Volatile
    var latestAirQuality: AirQualityData? = null

    @Volatile
    var latestWeather: WeatherData? = null

    @Volatile
    var currentLanguage: AppLanguage = AppLanguage.RUSSIAN

    @Volatile
    var privacyZoneEnabled: Boolean = prefs.getBoolean(KEY_PRIVACY_ZONE, false)

    @Volatile
    var lastFixWallClockMs: Long = System.currentTimeMillis()
        private set

    @Volatile
    private var isAppInForeground: Boolean = false

    @Volatile
    private var lastMotionState: MotionState = MotionState.STATIONARY

    @Volatile
    var backgroundAirRefreshHandler: (suspend (Double, Double) -> Unit)? = null

    @Volatile
    private var lastBackgroundAirWallMs: Long = 0L

    @Volatile
    private var lastBackgroundAirLat: Double = Double.NaN

    @Volatile
    private var lastBackgroundAirLon: Double = Double.NaN

    private class ActiveRoutePersistenceHandle(
        val segmentUuid: String = UUID.randomUUID().toString()
    ) {
        @Volatile
        var persistedId: Long? = null

        @Volatile
        var latestEndTimeMs: Long = 0L

        @Volatile
        var latestPointCount: Int = 0

        @Volatile
        var latestPersistedFullPoints: Int = 0

        @Volatile
        var latestPersistedFullTimeMs: Long = 0L
    }

    private var currentPersistenceHandle = ActiveRoutePersistenceHandle()
    private var activeStayRecord: StayEntity? = null
    private var idleWatchdogJob: Job? = null
    private var pointFlushJob: Job? = null
    private var recoveryStarted = false

    fun onPermissionsUpdated() {
        val loc = locationTracker.currentLocation.value
        wakeupManager.refreshRegistrationsIfPermitted(
            lastLat = if (loc.hasRealFix && !loc.isMock) loc.latitude else null,
            lastLon = if (loc.hasRealFix && !loc.isMock) loc.longitude else null,
            isStationary = lastMotionState == MotionState.STATIONARY
        )
    }

    fun isAutoTrackingEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_TRACKING_ENABLED, true)

    fun setAppForeground(inForeground: Boolean) {
        if (isAppInForeground == inForeground) return
        isAppInForeground = inForeground
        syncLocationPowerProfile()
    }

    private fun computeDesiredPowerProfile(motionState: MotionState): LocationPowerProfile {
        return when (motionState) {
            MotionState.STATIONARY -> LocationPowerProfile.STATIONARY
            MotionState.UNCERTAIN -> {
                if (isAppInForeground) LocationPowerProfile.MOVING_FOREGROUND else LocationPowerProfile.UNCERTAIN
            }
            MotionState.MOVING -> {
                if (isAppInForeground) LocationPowerProfile.MOVING_FOREGROUND else LocationPowerProfile.MOVING_BACKGROUND
            }
        }
    }

    private fun syncLocationPowerProfile() {
        locationTracker.updatePowerProfile(computeDesiredPowerProfile(lastMotionState))
    }

    fun onWakeupSignalReceived(context: Context, reason: String) {
        if (!isAutoTrackingEnabled()) return
        Log.d(TAG, "Wakeup signal received: $reason")
        lastMotionState = MotionState.UNCERTAIN
        syncLocationPowerProfile()
        locationTracker.requestSingleImmediateFix()
        if (!com.example.service.LocationTrackingService.isRunning.value &&
            com.example.service.LocationTrackingService.hasLocationPermission(context)
        ) {
            com.example.service.LocationTrackingService.startIfPermitted(context)
        }
    }

    fun setAutoTrackingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_TRACKING_ENABLED, enabled).apply()
        _trackingState.update { it.copy(isTimelineActive = enabled) }
        if (enabled) {
            scheduleIdleTimeoutIfMoving()
        } else {
            idleWatchdogJob?.cancel()
            idleWatchdogJob = null
            wakeupManager.clearAll()
            locationTracker.stopGps()
            flushBufferedPointsNow(coordinatorScope)
            flushPendingMovementSegment(coordinatorScope)
            _trackingState.update {
                it.copy(
                    isTimelineActive = false,
                    points = emptyList(),
                    distanceMeters = 0,
                    elapsedSeconds = 0L,
                    currentSpeedKmh = 0f,
                    avgSpeedKmh = 0f
                )
            }
        }
    }

    fun startRealGpsTracking() {
        prefs.edit().putBoolean(KEY_AUTO_TRACKING_ENABLED, true).apply()
        _trackingState.update { it.copy(isTimelineActive = true, isSimulationActive = false) }
        scheduleIdleTimeoutIfMoving()
        recoverUnprocessedPointsAsync()
        wakeupManager.ensureActivityTransitionUpdatesRegistered()
        if (!locationTracker.isGpsActive.value) {
            locationTracker.startRealGps(
                onLocationUpdate = { loc -> onNewLocation(loc, provider = "gps") },
                profile = computeDesiredPowerProfile(lastMotionState)
            )
        } else {
            syncLocationPowerProfile()
        }
    }

    fun startSimulationTracking() {
        prefs.edit().putBoolean(KEY_AUTO_TRACKING_ENABLED, true).apply()
        _trackingState.update { it.copy(isTimelineActive = true, isSimulationActive = true) }
        scheduleIdleTimeoutIfMoving()
        val cur = locationTracker.currentLocation.value
        locationTracker.startSimulation(
            onLocationUpdate = { loc -> onNewLocation(loc, provider = "sim") },
            startLat = cur.latitude,
            startLon = cur.longitude,
            speedMultiplier = 1.0f
        )
    }

    fun ensureIdleWatchdogRunning() {
        scheduleIdleTimeoutIfMoving()
    }

    private fun scheduleIdleTimeoutIfMoving() {
        if (!isAutoTrackingEnabled()) return
        val hasActive = synchronized(engineLock) { segmentationEngine.hasActiveMovement() }
        if (!hasActive) {
            idleWatchdogJob?.cancel()
            idleWatchdogJob = null
            return
        }

        idleWatchdogJob?.cancel()
        idleWatchdogJob = coordinatorScope.launch {
            val elapsedSinceFix = (System.currentTimeMillis() - lastFixWallClockMs).coerceAtLeast(0L)
            val waitMs = ((MovementSegmentationEngine.STATIONARY_STOP_TIMEOUT_MS + 1_000L) - elapsedSinceFix)
                .coerceAtLeast(1_000L)
            delay(waitMs)
            if (!isAutoTrackingEnabled()) return@launch
            val stillActive = synchronized(engineLock) { segmentationEngine.hasActiveMovement() }
            if (!stillActive) return@launch

            val wallNow = System.currentTimeMillis()
            if (wallNow - lastFixWallClockMs >= MovementSegmentationEngine.STATIONARY_STOP_TIMEOUT_MS) {
                flushPendingMovementSegment(coordinatorScope)
                lastMotionState = MotionState.STATIONARY
                syncLocationPowerProfile()
                _trackingState.update {
                    it.copy(
                        points = emptyList(),
                        distanceMeters = 0,
                        elapsedSeconds = 0L,
                        currentSpeedKmh = 0f,
                        avgSpeedKmh = 0f
                    )
                }
            } else {
                scheduleIdleTimeoutIfMoving()
            }
        }
    }

    private fun enqueueRawLocationPoint(pointEntity: LocationPointEntity, scope: CoroutineScope) {
        var batchToFlush: List<LocationPointEntity>? = null
        synchronized(pointBufferLock) {
            pendingPointBuffer.addLast(pointEntity)
            if (pendingPointBuffer.size >= RAW_POINT_BATCH_SIZE) {
                batchToFlush = pendingPointBuffer.toList()
                pendingPointBuffer.clear()
                pointFlushJob?.cancel()
                pointFlushJob = null
            } else if (pointFlushJob?.isActive != true) {
                pointFlushJob = coordinatorScope.launch {
                    delay(RAW_POINT_FLUSH_INTERVAL_MS)
                    flushBufferedPointsSync()
                }
            }
        }
        val batch = batchToFlush
        if (batch != null) {
            scope.launch(Dispatchers.IO) {
                runCatching { locationPointDao.insertPoints(batch) }
                    .onFailure { Log.e(TAG, "Failed to batch persist LocationPointEntity", it) }
            }
        }
    }

    suspend fun flushBufferedPointsSync() {
        val batch = synchronized(pointBufferLock) {
            pointFlushJob?.cancel()
            pointFlushJob = null
            if (pendingPointBuffer.isEmpty()) {
                emptyList()
            } else {
                pendingPointBuffer.toList().also { pendingPointBuffer.clear() }
            }
        }
        if (batch.isNotEmpty()) {
            runCatching { locationPointDao.insertPoints(batch) }
                .onFailure { Log.e(TAG, "Failed to flush LocationPointEntity batch", it) }
        }
    }

    fun flushBufferedPointsNow(scope: CoroutineScope = coordinatorScope) {
        scope.launch(Dispatchers.IO) {
            flushBufferedPointsSync()
        }
    }

    fun flushBufferedPointsBlocking(timeoutMs: Long = 1_500L) {
        val batch = synchronized(pointBufferLock) {
            pointFlushJob?.cancel()
            pointFlushJob = null
            if (pendingPointBuffer.isEmpty()) {
                emptyList()
            } else {
                pendingPointBuffer.toList().also { pendingPointBuffer.clear() }
            }
        }
        if (batch.isNotEmpty()) {
            runCatching {
                kotlinx.coroutines.runBlocking {
                    kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                        kotlinx.coroutines.withContext(Dispatchers.IO) {
                            locationPointDao.insertPoints(batch)
                        }
                    }
                }
            }.onFailure { Log.e(TAG, "Blocking flush of LocationPointEntity batch failed", it) }
        }
    }

    fun onNewLocation(
        loc: UserLocation,
        provider: String = if (loc.isMock) "mock" else "gps",
        scope: CoroutineScope = coordinatorScope
    ) {
        val wallNow = System.currentTimeMillis()
        lastFixWallClockMs = wallNow

        val pointEntity = LocationPointEntity(
            timestamp = loc.timestamp,
            latitude = loc.latitude,
            longitude = loc.longitude,
            speedKmh = loc.speedKmh,
            accuracyMeters = loc.accuracyMeters,
            altitude = loc.altitude,
            provider = provider,
            dateKey = CalendarDateHelper.formatDateKey(loc.timestamp),
            segmentUuid = processSessionTag,
            isProcessed = false
        )
        enqueueRawLocationPoint(pointEntity, scope)

        val newPoint = toRoutePoint(loc)
        val result = synchronized(engineLock) {
            segmentationEngine.ingest(newPoint)
        }

        val prevMotion = lastMotionState
        lastMotionState = result.activeMotionState
        if (prevMotion != result.activeMotionState) {
            syncLocationPowerProfile()
            if (loc.hasRealFix && !loc.isMock) {
                when (result.activeMotionState) {
                    MotionState.STATIONARY -> wakeupManager.registerStationaryGeofence(loc.latitude, loc.longitude)
                    MotionState.MOVING -> wakeupManager.clearStationaryGeofence()
                    MotionState.UNCERTAIN -> Unit
                }
            }
        }

        scheduleIdleTimeoutIfMoving()

        if (!isAppInForeground && loc.hasRealFix && !loc.isMock && result.activeMotionState == MotionState.MOVING) {
            maybeTriggerBackgroundAirRefresh(loc.latitude, loc.longitude, wallNow)
        }

        for (completed in result.completedSegments) {
            val handle = currentPersistenceHandle
            currentPersistenceHandle = ActiveRoutePersistenceHandle()
            enqueueSegmentPersistence(handle, completed, isCheckpoint = false, scope = scope)
        }

        if (result.checkpointSegment != null) {
            enqueueSegmentPersistence(currentPersistenceHandle, result.checkpointSegment, isCheckpoint = true, scope = scope)
        }

        result.completedStationaryStay?.let { doneStay ->
            enqueueStayPersistence(doneStay, isActive = false, scope = scope)
        }
        result.activeStationaryStay?.let { activeStay ->
            enqueueStayPersistence(activeStay, isActive = true, scope = scope)
        }

        _trackingState.update {
            it.copy(
                activityType = result.activeActivityType,
                points = result.activePoints,
                distanceMeters = result.activeDistanceMeters,
                elapsedSeconds = result.activeElapsedSeconds,
                currentSpeedKmh = loc.speedKmh,
                avgSpeedKmh = result.activeAvgSpeedKmh,
                liveExposureScore = newPoint.exposureScore,
                liveExposureCategory = EnvironmentalEngine.getCategory(newPoint.exposureScore)
            )
        }
    }

    private fun maybeTriggerBackgroundAirRefresh(lat: Double, lon: Double, wallNow: Long) {
        val handler = backgroundAirRefreshHandler ?: return
        if (lastBackgroundAirWallMs == 0L) {
            lastBackgroundAirWallMs = wallNow
            lastBackgroundAirLat = lat
            lastBackgroundAirLon = lon
            return
        }
        val elapsedMs = wallNow - lastBackgroundAirWallMs
        val movedMeters = if (!lastBackgroundAirLat.isNaN() && !lastBackgroundAirLon.isNaN()) {
            haversineMeters(lastBackgroundAirLat, lastBackgroundAirLon, lat, lon)
        } else {
            Double.MAX_VALUE
        }
        if (elapsedMs >= BACKGROUND_AIR_REFRESH_INTERVAL_MS && movedMeters >= BACKGROUND_AIR_MIN_DISTANCE_METERS) {
            lastBackgroundAirWallMs = wallNow
            lastBackgroundAirLat = lat
            lastBackgroundAirLon = lon
            coordinatorScope.launch {
                runCatching { handler(lat, lon) }
            }
        }
    }

    fun flushPendingMovementSegment(scope: CoroutineScope = coordinatorScope) {
        val finalized = synchronized(engineLock) {
            segmentationEngine.finalizeActiveSegment()
        }
        if (finalized != null) {
            val handle = currentPersistenceHandle
            currentPersistenceHandle = ActiveRoutePersistenceHandle()
            enqueueSegmentPersistence(handle, finalized, isCheckpoint = false, scope = scope)
        } else {
            flushBufferedPointsNow(scope)
        }
        idleWatchdogJob?.cancel()
        idleWatchdogJob = null
    }

    fun flushPendingMovementSegmentBlocking(timeoutMs: Long = 2_000L) {
        val finalized = synchronized(engineLock) {
            segmentationEngine.finalizeActiveSegment()
        }
        idleWatchdogJob?.cancel()
        idleWatchdogJob = null
        if (finalized != null) {
            val handle = currentPersistenceHandle
            currentPersistenceHandle = ActiveRoutePersistenceHandle()
            runCatching {
                kotlinx.coroutines.runBlocking {
                    kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                        kotlinx.coroutines.withContext(Dispatchers.IO) {
                            persistSegmentSync(handle, finalized, isCheckpoint = false)
                        }
                    }
                }
            }.onFailure { Log.e(TAG, "Blocking flush of pending segment failed", it) }
        } else {
            flushBufferedPointsBlocking(timeoutMs)
        }
    }

    fun currentActiveStaySnapshot(): StationaryStaySnapshot? = synchronized(engineLock) {
        segmentationEngine.currentStaySnapshot()
    }

    fun currentActiveSegmentSnapshot(): CompletedMovementSegment? = synchronized(engineLock) {
        segmentationEngine.currentActiveSnapshot()
    }

    fun saveDirectSegment(segment: CompletedMovementSegment, scope: CoroutineScope = coordinatorScope) {
        enqueueSegmentPersistence(ActiveRoutePersistenceHandle(), segment, isCheckpoint = false, scope = scope)
    }

    /**
     * Recovers unprocessed raw LocationPointEntity rows from Room after process death / reboot
     * so an interrupted walk/ride is reconstructed into RouteEntity / StayEntity cleanly.
     */
    fun recoverUnprocessedPointsAsync() {
        if (recoveryStarted) return
        recoveryStarted = true
        coordinatorScope.launch {
            recoverUnprocessedPointsSync()
        }
    }

    suspend fun recoverUnprocessedPointsSync(nowMs: Long = System.currentTimeMillis()) {
        recoveryMutex.withLock {
            flushBufferedPointsSync()
            val alreadyActive = synchronized(engineLock) { segmentationEngine.hasActiveMovement() }
            if (alreadyActive) return

            val lookbackSince = nowMs - 16 * 3_600_000L
            val unprocessed = locationPointDao.getUnprocessedPointsSince(lookbackSince)
                .filter { it.segmentUuid != processSessionTag }
            if (unprocessed.isEmpty()) return

            val recentRoutes = db.routeDao().getRecentRouteSummariesSync(20)

            val unmapped = unprocessed.filter { pt ->
                recentRoutes.none { r -> pt.timestamp in r.startTime..r.endTime }
            }
            if (unmapped.size < 2) {
                locationPointDao.markAllProcessedUpTo(unprocessed.last().timestamp)
                return
            }

            val recoveryEngine = MovementSegmentationEngine()
            val recoveredSegments = mutableListOf<CompletedMovementSegment>()
            var latestStay: StationaryStaySnapshot? = null

            for (pt in unmapped) {
                val rp = toRoutePoint(
                    UserLocation(
                        latitude = pt.latitude,
                        longitude = pt.longitude,
                        altitude = pt.altitude,
                        speedKmh = pt.speedKmh,
                        accuracyMeters = pt.accuracyMeters,
                        hasRealFix = true,
                        timestamp = pt.timestamp
                    )
                )
                val res = recoveryEngine.ingest(rp)
                recoveredSegments.addAll(res.completedSegments)
                res.completedStationaryStay?.let { stay ->
                    persistStaySync(stay, isActive = false)
                    latestStay = null
                }
                res.activeStationaryStay?.let { stay -> latestStay = stay }
            }

            // If last point was > 5 min ago, finalize trailing movement as completed route
            val trailing = unmapped.last().timestamp
            if (nowMs - trailing >= MovementSegmentationEngine.STATIONARY_STOP_TIMEOUT_MS) {
                recoveryEngine.finalizeActiveSegment()?.let { recoveredSegments.add(it) }
                latestStay?.let { persistStaySync(it, isActive = false) }
            } else {
                // Rehydrate live segmentation engine with ongoing movement
                synchronized(engineLock) {
                    if (!segmentationEngine.hasActiveMovement()) {
                        for (pt in unmapped.takeLast(60)) {
                            segmentationEngine.ingest(
                                toRoutePoint(
                                    UserLocation(
                                        latitude = pt.latitude,
                                        longitude = pt.longitude,
                                        altitude = pt.altitude,
                                        speedKmh = pt.speedKmh,
                                        accuracyMeters = pt.accuracyMeters,
                                        hasRealFix = true,
                                        timestamp = pt.timestamp
                                    )
                                )
                            )
                        }
                    }
                }
            }

            for (seg in recoveredSegments) {
                persistSegmentSync(ActiveRoutePersistenceHandle(), seg, isCheckpoint = false)
            }
            locationPointDao.markAllProcessedUpTo(trailing)
        }
    }

    fun resetSessionAndClear(scope: CoroutineScope = coordinatorScope) {
        synchronized(engineLock) {
            segmentationEngine.reset()
        }
        synchronized(pointBufferLock) {
            pointFlushJob?.cancel()
            pointFlushJob = null
            pendingPointBuffer.clear()
        }
        idleWatchdogJob?.cancel()
        idleWatchdogJob = null
        currentPersistenceHandle = ActiveRoutePersistenceHandle()
        activeStayRecord = null
        scope.launch(Dispatchers.IO) {
            persistenceMutex.withLock {
                routeRepository.clearAllRoutes()
                locationPointDao.clearAll()
                stayDao.clearAll()
                dailyReportDao.clearAll()
            }
            _trackingState.update {
                it.copy(
                    points = emptyList(),
                    distanceMeters = 0,
                    elapsedSeconds = 0L,
                    currentSpeedKmh = 0f,
                    avgSpeedKmh = 0f
                )
            }
        }
    }

    fun resetInMemoryStateForTesting() {
        synchronized(engineLock) {
            segmentationEngine.reset()
        }
        synchronized(pointBufferLock) {
            pointFlushJob?.cancel()
            pointFlushJob = null
            pendingPointBuffer.clear()
        }
        idleWatchdogJob?.cancel()
        idleWatchdogJob = null
        currentPersistenceHandle = ActiveRoutePersistenceHandle()
        activeStayRecord = null
        recoveryStarted = false
        lastMotionState = MotionState.STATIONARY
        lastBackgroundAirWallMs = 0L
        _trackingState.value = TrackingUiState(isTimelineActive = true)
    }

    private fun enqueueStayPersistence(
        snapshot: StationaryStaySnapshot,
        isActive: Boolean,
        scope: CoroutineScope
    ) {
        scope.launch(Dispatchers.IO) {
            persistStaySync(snapshot, isActive)
        }
    }

    private suspend fun persistStaySync(snapshot: StationaryStaySnapshot, isActive: Boolean) {
        stayMutex.withLock {
            // Fast in-memory throttle before hitting SQLite or running place classification on stationary GPS ticks
            val memActive = activeStayRecord
            if (isActive &&
                memActive != null &&
                memActive.isActive &&
                MovementSegmentationEngine.haversineMeters(
                    memActive.latitude,
                    memActive.longitude,
                    snapshot.latitude,
                    snapshot.longitude
                ) <= 150.0 &&
                kotlin.math.abs(memActive.startTime - snapshot.startTimeMs) <= 120_000L
            ) {
                if (snapshot.endTimeMs < memActive.endTime) {
                    return@withLock
                }
                if ((snapshot.endTimeMs - memActive.endTime) < STAY_UPDATE_THROTTLE_MS) {
                    return@withLock
                }
            }

            val existingStays = stayDao.getRecentStaysSync()
            val curActive = activeStayRecord ?: stayDao.getActiveStay()

            val matchingStay = if (curActive != null &&
                MovementSegmentationEngine.haversineMeters(
                    curActive.latitude,
                    curActive.longitude,
                    snapshot.latitude,
                    snapshot.longitude
                ) <= 150.0 &&
                kotlin.math.abs(curActive.startTime - snapshot.startTimeMs) <= 120_000L
            ) {
                curActive
            } else {
                existingStays.firstOrNull {
                    kotlin.math.abs(it.startTime - snapshot.startTimeMs) <= 120_000L &&
                        MovementSegmentationEngine.haversineMeters(it.latitude, it.longitude, snapshot.latitude, snapshot.longitude) <= 150.0
                }
            }

            if (matchingStay != null && isActive && (!matchingStay.isActive || snapshot.endTimeMs < matchingStay.endTime)) {
                return@withLock
            }

            val (category, label) = PlaceAndJourneyResolver.inferStayCategoryAndLabel(
                latitude = snapshot.latitude,
                longitude = snapshot.longitude,
                startTimeMs = snapshot.startTimeMs,
                endTimeMs = snapshot.endTimeMs,
                existingStays = existingStays,
                language = currentLanguage
            )

            // Throttle redundant SQLite stay writes while active unless >= 60s elapsed or metadata changed
            if (matchingStay != null && isActive) {
                val safeEndPreview = maxOf(matchingStay.endTime, snapshot.endTimeMs)
                val deltaEndMs = safeEndPreview - matchingStay.endTime
                val metadataChanged = matchingStay.category != category || matchingStay.label != label
                if (!metadataChanged && deltaEndMs < STAY_UPDATE_THROTTLE_MS) {
                    return@withLock
                }
            }

            val entity = if (matchingStay != null) {
                val safeEnd = maxOf(matchingStay.endTime, snapshot.endTimeMs)
                val safeDur = maxOf(matchingStay.durationSeconds, snapshot.durationSeconds)
                matchingStay.copy(
                    label = label,
                    category = category,
                    endTime = safeEnd,
                    durationSeconds = safeDur,
                    isActive = isActive
                )
            } else {
                if (isActive) stayDao.closeAllActiveStays()
                StayEntity(
                    stayUuid = UUID.randomUUID().toString(),
                    label = label,
                    category = category,
                    latitude = snapshot.latitude,
                    longitude = snapshot.longitude,
                    startTime = snapshot.startTimeMs,
                    endTime = snapshot.endTimeMs,
                    durationSeconds = snapshot.durationSeconds,
                    dateKey = CalendarDateHelper.formatDateKey(snapshot.startTimeMs),
                    isActive = isActive
                )
            }

            val id = stayDao.insertStay(entity)
            val saved = entity.copy(id = if (entity.id > 0L) entity.id else id)
            activeStayRecord = if (isActive) saved else null
        }
    }

    private fun enqueueSegmentPersistence(
        handle: ActiveRoutePersistenceHandle,
        segment: CompletedMovementSegment,
        isCheckpoint: Boolean,
        scope: CoroutineScope
    ) {
        scope.launch(Dispatchers.IO) {
            persistSegmentSync(handle, segment, isCheckpoint)
        }
    }

    private suspend fun persistSegmentSync(
        handle: ActiveRoutePersistenceHandle,
        segment: CompletedMovementSegment,
        isCheckpoint: Boolean
    ) {
        val air = getEffectiveAirQuality()
        val w = getEffectiveWeather()
        val lang = currentLanguage
        val privacyEnabled = privacyZoneEnabled

        val pointsToPersist = if (privacyEnabled && segment.points.size >= 2) {
            maskStartPrivacyZone(segment.points, radiusMeters = 150.0)
        } else {
            segment.points
        }

        persistenceMutex.withLock {
            if (segment.endTimeMs < handle.latestEndTimeMs ||
                (segment.endTimeMs == handle.latestEndTimeMs && segment.points.size < handle.latestPointCount)
            ) {
                return@withLock
            }
            val analysis = EnvironmentalEngine.analyzeRoute(
                points = pointsToPersist,
                activity = segment.activityType,
                airQuality = air,
                weather = w
            )
            val mins = (segment.durationSeconds / 60).toInt().coerceAtLeast(1)
            val activityTitle = when (segment.activityType) {
                ActivityType.WALK -> AppStrings.labelWalking(lang)
                ActivityType.RUN -> AppStrings.labelRunning(lang)
                ActivityType.BIKE -> AppStrings.labelBike(lang)
                ActivityType.CAR -> AppStrings.labelCar(lang)
                ActivityType.TRANSIT -> AppStrings.labelTransit(lang)
                ActivityType.STATIONARY -> AppStrings.labelWaiting(lang)
            }
            val title = "$activityTitle • ${AppStrings.minutesShort(lang, mins)}"

            val recentStays = stayDao.getRecentStaysSync()
            val startPt = segment.points.firstOrNull()
            val endPt = segment.points.lastOrNull()
            val originLabel = if (startPt != null) {
                PlaceAndJourneyResolver.resolveEndpointLabel(
                    startPt.latitude,
                    startPt.longitude,
                    recentStays,
                    fallback = if (lang == AppLanguage.RUSSIAN) "Отправление" else "Origin",
                    language = lang
                )
            } else ""
            val destLabel = if (endPt != null) {
                PlaceAndJourneyResolver.resolveEndpointLabel(
                    endPt.latitude,
                    endPt.longitude,
                    recentStays,
                    fallback = if (lang == AppLanguage.RUSSIAN) "Прибытие" else "Destination",
                    language = lang
                )
            } else ""

            val recentRoutes = routeRepository.getRecentRouteSummariesSync(6)
            val prevRoute = recentRoutes
                .filter { it.id != (handle.persistedId ?: -1L) && it.endTime <= segment.startTimeMs + 60_000L }
                .maxByOrNull { it.endTime }

            val canMergeWithPrev = prevRoute != null &&
                CalendarDateHelper.formatDateKey(prevRoute.startTime) == CalendarDateHelper.formatDateKey(segment.startTimeMs) &&
                (segment.startTimeMs - prevRoute.endTime) <= 20 * 60_000L

            val resolvedJourneyId = if (canMergeWithPrev) {
                prevRoute.journeyId.ifBlank { "j_${prevRoute.startTime}" }
            } else {
                "j_${segment.startTimeMs}_${handle.segmentUuid.take(6)}"
            }
            val journeyOrigin = if (canMergeWithPrev) {
                prevRoute.originLabel.ifBlank { originLabel }
            } else originLabel
            val resolvedJourneyTitle = if (journeyOrigin.isNotBlank() && destLabel.isNotBlank()) {
                "$journeyOrigin → $destLabel"
            } else title

            val existingId = handle.persistedId
            val metadataCheckpointId = if (
                isCheckpoint &&
                (segment.points.size - handle.latestPersistedFullPoints) < CHECKPOINT_FULL_JSON_POINT_DELTA
            ) existingId else null

            val savedId: Long
            val processedUpToMs: Long
            if (metadataCheckpointId != null) {
                routeRepository.updateRouteMetadata(
                    id = metadataCheckpointId,
                    title = title,
                    activityType = segment.activityType,
                    endTime = segment.endTimeMs,
                    durationSeconds = segment.durationSeconds,
                    distanceMeters = segment.distanceMeters,
                    avgSpeedKmh = segment.avgSpeedKmh,
                    exposureScore = analysis.score,
                    exposureCategory = analysis.category,
                    dataCompletenessPercent = analysis.dataCompletenessPercent,
                    greenZonePercent = analysis.greenZonePercent,
                    roadProximityPercent = analysis.roadProximityPercent,
                    industrialProximityPercent = analysis.industrialProximityPercent,
                    factorExplanation = analysis.factorExplanation,
                    destinationLabel = destLabel,
                    journeyId = resolvedJourneyId,
                    journeyTitle = resolvedJourneyTitle
                )
                savedId = metadataCheckpointId
                processedUpToMs = handle.latestPersistedFullTimeMs
            } else {
                val entity = RouteEntity(
                    id = existingId ?: 0L,
                    title = title,
                    activityType = segment.activityType,
                    startTime = segment.startTimeMs,
                    endTime = segment.endTimeMs,
                    durationSeconds = segment.durationSeconds,
                    distanceMeters = segment.distanceMeters,
                    avgSpeedKmh = segment.avgSpeedKmh,
                    exposureScore = analysis.score,
                    exposureCategory = analysis.category,
                    dataCompletenessPercent = analysis.dataCompletenessPercent,
                    pm25Avg = air.pm25 ?: 0f,
                    pm10Avg = air.pm10 ?: 0f,
                    no2Avg = air.no2 ?: 0f,
                    o3Avg = air.o3 ?: 0f,
                    so2Avg = air.so2 ?: 0f,
                    coAvg = air.co ?: 0f,
                    temperatureAvg = w.temperatureC,
                    humidityAvg = w.humidityPercent,
                    greenZonePercent = analysis.greenZonePercent,
                    roadProximityPercent = analysis.roadProximityPercent,
                    industrialProximityPercent = analysis.industrialProximityPercent,
                    factorExplanation = analysis.factorExplanation,
                    recommendations = analysis.recommendations,
                    points = pointsToPersist,
                    segments = analysis.segments,
                    journeyId = resolvedJourneyId,
                    journeyTitle = resolvedJourneyTitle,
                    originLabel = originLabel,
                    destinationLabel = destLabel,
                    segmentUuid = handle.segmentUuid
                )
                savedId = routeRepository.upsertRoute(entity)
                handle.latestPersistedFullPoints = segment.points.size
                handle.latestPersistedFullTimeMs = segment.endTimeMs
                processedUpToMs = segment.endTimeMs
            }

            handle.persistedId = savedId
            handle.latestEndTimeMs = segment.endTimeMs
            handle.latestPointCount = segment.points.size

            if (canMergeWithPrev) {
                val peers = recentRoutes.filter {
                    (it.journeyId == resolvedJourneyId || it.id == prevRoute.id) && it.id != savedId
                }
                for (peer in peers) {
                    if (peer.journeyId != resolvedJourneyId || peer.journeyTitle != resolvedJourneyTitle) {
                        routeRepository.updateRouteJourneyMetadata(
                            id = peer.id,
                            journeyId = resolvedJourneyId,
                            journeyTitle = resolvedJourneyTitle
                        )
                    }
                }
            }

            flushBufferedPointsSync()
            if (processedUpToMs >= segment.startTimeMs) {
                runCatching {
                    locationPointDao.markRangeProcessed(
                        startMs = segment.startTimeMs,
                        endMs = processedUpToMs,
                        segmentUuid = handle.segmentUuid
                    )
                }
            }
        }
    }

    private fun toRoutePoint(loc: UserLocation): RoutePoint {
        val isPark = (loc.latitude in 55.790..55.805 && loc.longitude in 49.110..49.155)
        val isRoad = (loc.latitude in 55.780..55.795 && loc.longitude in 49.090..49.110)
        val isInd = (loc.latitude > 55.820 && loc.longitude > 49.160)

        val air = getEffectiveAirQuality()
        val w = getEffectiveWeather()

        val pointScore = EnvironmentalEngine.calculatePointExposure(
            air = air,
            weather = w,
            activity = _trackingState.value.activityType,
            isNearRoad = isRoad,
            isNearPark = isPark,
            isNearIndustrial = isInd
        )
        return RoutePoint(
            latitude = loc.latitude,
            longitude = loc.longitude,
            timestamp = loc.timestamp,
            speedKmh = loc.speedKmh,
            altitude = loc.altitude,
            pm25 = if (isPark) 5.0f else (air.pm25 ?: 8f),
            no2 = if (isPark) 8.0f else (air.no2 ?: 15f),
            exposureScore = pointScore,
            isNearPark = isPark,
            isNearRoad = isRoad,
            isNearIndustrial = isInd,
            accuracyMeters = loc.accuracyMeters
        )
    }

    private fun getEffectiveAirQuality(): AirQualityData {
        return latestAirQuality ?: AirQualityData(
            pm25 = 8.5f,
            pm10 = 15.0f,
            no2 = 16.5f,
            o3 = 45.0f,
            so2 = 3.5f,
            co = 180f,
            europeanAqi = 22,
            usAqi = 26,
            isOnline = false,
            timestampFormatted = "Live Model",
            sourceAttribution = "Atmospheric Ensemble"
        )
    }

    private fun getEffectiveWeather(): WeatherData {
        return latestWeather ?: WeatherData(
            temperatureC = 18.5f,
            humidityPercent = 55,
            windSpeedKmh = 11.5f,
            windDirectionDeg = 180,
            precipitationMm = 0f,
            weatherDescription = "Clear sky",
            timestampFormatted = "Live"
        )
    }

    private fun maskStartPrivacyZone(points: List<RoutePoint>, radiusMeters: Double): List<RoutePoint> {
        if (points.size < 2) return points
        val start = points.first()
        val outside = points.filter { haversineMeters(start.latitude, start.longitude, it.latitude, it.longitude) > radiusMeters }
        return if (outside.size >= 2) outside else points
    }

    private fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2.0)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }

    companion object {
        private const val TAG = "TrackingCoordinator"
        private const val PREFS_NAME = "road_guide_prefs"
        private const val KEY_AUTO_TRACKING_ENABLED = "auto_tracking_enabled"
        private const val KEY_PRIVACY_ZONE = "privacy_zone_enabled"
        private const val RAW_POINT_BATCH_SIZE = 10
        private const val RAW_POINT_FLUSH_INTERVAL_MS = 20_000L
        private const val STAY_UPDATE_THROTTLE_MS = 60_000L
        private const val CHECKPOINT_FULL_JSON_POINT_DELTA = 15
        private const val BACKGROUND_AIR_REFRESH_INTERVAL_MS = 45 * 60_000L
        private const val BACKGROUND_AIR_MIN_DISTANCE_METERS = 2_000.0

        @Volatile
        private var INSTANCE: TrackingCoordinator? = null

        fun getInstance(context: Context): TrackingCoordinator {
            val appCtx = context.applicationContext
            val existing = INSTANCE
            if (existing != null && existing.appContext === appCtx) {
                return existing
            }
            return synchronized(this) {
                val cur = INSTANCE
                if (cur != null && cur.appContext === appCtx) {
                    cur
                } else {
                    TrackingCoordinator(appCtx).also { INSTANCE = it }
                }
            }
        }
    }
}
