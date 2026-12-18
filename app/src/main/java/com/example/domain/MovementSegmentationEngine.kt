package com.example.domain

import com.example.data.model.ActivityConfidence
import com.example.data.model.ActivityType
import com.example.data.model.MotionState
import com.example.data.model.RoutePoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class CompletedMovementSegment(
    val points: List<RoutePoint>,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSeconds: Long,
    val distanceMeters: Int,
    val avgSpeedKmh: Float,
    val activityType: ActivityType,
    val confidence: ActivityConfidence = ActivityConfidence.HIGH
)

data class StationaryStaySnapshot(
    val latitude: Double,
    val longitude: Double,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSeconds: Long
)

data class MovementIngestResult(
    val completedSegments: List<CompletedMovementSegment>,
    val checkpointSegment: CompletedMovementSegment?,
    val activePoints: List<RoutePoint>,
    val activeDistanceMeters: Int,
    val activeElapsedSeconds: Long,
    val activeActivityType: ActivityType,
    val activeAvgSpeedKmh: Float,
    val activeConfidence: ActivityConfidence = ActivityConfidence.HIGH,
    val activeMotionState: MotionState = MotionState.MOVING,
    val activeStationaryStay: StationaryStaySnapshot? = null,
    val completedStationaryStay: StationaryStaySnapshot? = null
)

data class ClassificationDetails(
    val activityType: ActivityType,
    val confidence: ActivityConfidence,
    val midTripStopCount: Int,
    val p75SpeedKmh: Float,
    val p85SpeedKmh: Float,
    val avgSpeedKmh: Float,
    val maxAccelMps2: Float
)

/**
 * Multi-feature movement segmentation and activity classification engine.
 *
 * - Distinguishes WALK, RUN, BIKE, CAR, TRANSIT (bus/public transport with repeated stop-and-go
 *   cycles & lower cruise-to-average ratio), and transitional STATIONARY waiting stops.
 * - Filters poor-accuracy GPS fixes and isolated teleportation outliers.
 * - Uses hysteresis/multi-fix confirmation to split multimodal journeys (e.g. Walk -> Wait -> Bus -> Walk)
 *   without fragmenting long walks on brief pauses or flipping on single noisy fixes.
 * - Tracks continuous stationary stays (>= 5 min) cleanly via StationaryStaySnapshot without ever
 *   fabricating fake movement segments.
 */
class MovementSegmentationEngine {

    private enum class ModeFamily {
        FOOT,
        BIKE,
        VEHICLE
    }

    private data class PostTripStopWait(
        val previousActivity: ActivityType,
        val stopPoint: RoutePoint,
        val stopStartMs: Long,
        var lastStationaryMs: Long
    )

    private val points = mutableListOf<RoutePoint>()
    private var startTimeMs: Long? = null
    private var lastMovingTimeMs: Long = 0L
    private var lastFixTimeMs: Long = 0L
    private var distanceMeters: Int = 0
    private var maxSpreadFromStartMeters: Double = 0.0
    private var hasConfirmedMovement: Boolean = false
    private var stationaryAnchor: RoutePoint? = null
    private var stationarySinceMs: Long? = null
    private var lastStationaryFixMs: Long? = null
    private var lastCheckpointDistance: Int = 0
    private var lastCheckpointTimeMs: Long = 0L
    private var currentActivity: ActivityType = ActivityType.WALK
    private var currentConfidence: ActivityConfidence = ActivityConfidence.LOW_UNCERTAIN
    private var currentMotionState: MotionState = MotionState.STATIONARY

    private var continuousStayAnchor: RoutePoint? = null
    private var continuousStayStartMs: Long? = null
    private var continuousStayLastMs: Long? = null
    private var pendingCompletedStay: StationaryStaySnapshot? = null

    private val transitionBuffer = mutableListOf<RoutePoint>()
    private var transitionTargetFamily: ModeFamily? = null
    private var postTripStopWait: PostTripStopWait? = null
    private var pendingOutlierPoint: RoutePoint? = null
    private var pendingVehicleStopPoint: RoutePoint? = null

    fun hasActiveMovement(): Boolean = points.isNotEmpty() && startTimeMs != null

    fun ingest(rawPoint: RoutePoint): MovementIngestResult {
        val completed = mutableListOf<CompletedMovementSegment>()
        var checkpoint: CompletedMovementSegment? = null

        // 0. Validate coordinates and reject severely degraded GPS fixes
        if (!isValidCoordinates(rawPoint)) {
            return buildResult(completed, checkpoint = null)
        }
        if (points.isNotEmpty() && rawPoint.accuracyMeters > MAX_ACCEPTABLE_ACCURACY_METERS) {
            return buildResult(completed, checkpoint = null)
        }
        if (points.isEmpty() && rawPoint.accuracyMeters > MAX_INITIAL_ACCURACY_METERS) {
            return buildResult(completed, checkpoint = null)
        }

        val ts = max(rawPoint.timestamp, lastFixTimeMs)
        val point = if (ts != rawPoint.timestamp) rawPoint.copy(timestamp = ts) else rawPoint
        lastFixTimeMs = ts

        // Expire stale post-trip wait anchor if more than MAX_TRANSIT_WAIT_MS elapsed
        postTripStopWait?.let { wait ->
            if (ts - wait.stopStartMs > MAX_TRANSIT_WAIT_MS) {
                postTripStopWait = null
            }
        }

        // 1. If GPS went completely silent for >= 15 min between fixes, close any prior trip at lastMovingTimeMs
        val currentStart = startTimeMs
        if (currentStart != null && points.isNotEmpty() && ts - lastMovingTimeMs >= GPS_GAP_SPLIT_MS) {
            if (hasConfirmedMovement) {
                finalizeCurrentSegmentInternal()?.let { completed.add(it) }
            } else {
                resetInternal()
            }
            if (ts - (postTripStopWait?.stopStartMs ?: 0L) > MAX_TRANSIT_WAIT_MS) {
                postTripStopWait = null
            }
        }

        if (points.isEmpty()) {
            beginFreshCandidate(point)
            return buildResult(completed, checkpoint = null)
        }

        val lastReference = transitionBuffer.lastOrNull() ?: points.last()
        val distFromRef = haversineMeters(
            lastReference.latitude,
            lastReference.longitude,
            point.latitude,
            point.longitude
        )
        val dtRefSec = ((ts - lastReference.timestamp) / 1000.0).coerceAtLeast(0.0)
        val impliedRefSpeedKmh = if (dtRefSec >= 1.0 && distFromRef >= 1.0) {
            ((distFromRef / 1000.0) / (dtRefSec / 3600.0)).toFloat()
        } else {
            0f
        }

        // 2. Single-fix GPS jump / teleportation outlier filter
        val outlier = pendingOutlierPoint
        if (outlier != null) {
            val distToLastNormal = haversineMeters(
                lastReference.latitude, lastReference.longitude, point.latitude, point.longitude
            )
            val distToOutlier = haversineMeters(
                outlier.latitude, outlier.longitude, point.latitude, point.longitude
            )
            pendingOutlierPoint = null
            if (distToLastNormal <= distToOutlier && distToLastNormal <= 120.0) {
                // Previous jump snapped right back -> discard corrupted spike, proceed normally with this point
            } else {
                // Next fix corroborated the new position -> process cleanly
            }
        } else if (dtRefSec in 0.5..30.0 && (
                impliedRefSpeedKmh > MAX_PLAUSIBLE_URBAN_SPEED_KMH ||
                    (points.size >= 2 && distFromRef > 180.0 && impliedRefSpeedKmh > 75f && point.speedKmh < 12f)
                )
        ) {
            pendingOutlierPoint = point
            return buildResult(completed, checkpoint = null)
        }

        val effectiveSpeedKmh = computeEffectiveSpeed(point, impliedRefSpeedKmh)
        val pointWithSpeed = if (point.speedKmh <= 0.3f && effectiveSpeedKmh > 0.3f) {
            point.copy(speedKmh = effectiveSpeedKmh)
        } else {
            point
        }

        val anchor = stationaryAnchor ?: lastReference
        val distFromAnchor = haversineMeters(
            anchor.latitude,
            anchor.longitude,
            pointWithSpeed.latitude,
            pointWithSpeed.longitude
        )

        val isStationaryFix = distFromAnchor <= STATIONARY_RADIUS_METERS &&
            effectiveSpeedKmh < STATIONARY_SPEED_THRESHOLD_KMH

        if (isStationaryFix) {
            currentMotionState = MotionState.STATIONARY
            lastStationaryFixMs = ts
            postTripStopWait?.let { it.lastStationaryMs = ts }

            // If we were tentatively buffering a transition when stopping, reset tentative buffer
            if (transitionBuffer.isNotEmpty()) {
                // Only keep if already close to confirmation; otherwise clear single-glitch buffer
                if (transitionBuffer.size == 1) {
                    transitionBuffer.clear()
                    transitionTargetFamily = null
                }
            }

            if (stationarySinceMs == null) {
                stationarySinceMs = if (hasConfirmedMovement) lastMovingTimeMs else ts
            }
            if (continuousStayStartMs == null) {
                continuousStayAnchor = anchor
                continuousStayStartMs = stationarySinceMs ?: ts
            } else {
                val stayAnchor = continuousStayAnchor ?: anchor
                if (haversineMeters(stayAnchor.latitude, stayAnchor.longitude, pointWithSpeed.latitude, pointWithSpeed.longitude) > STATIONARY_RADIUS_METERS * 1.8) {
                    continuousStayAnchor = anchor
                    continuousStayStartMs = stationarySinceMs ?: ts
                }
            }
            continuousStayLastMs = ts

            if (hasConfirmedMovement && familyOf(currentActivity) == ModeFamily.VEHICLE) {
                pendingVehicleStopPoint = pointWithSpeed.copy(speedKmh = 0f)
            }
            val dwellMs = ts - (stationarySinceMs ?: ts)
            if (dwellMs >= STATIONARY_STOP_TIMEOUT_MS) {
                if (hasConfirmedMovement && isPersistable()) {
                    val prevAnchor = anchor
                    val prevStopStart = lastMovingTimeMs
                    pendingVehicleStopPoint = null
                    finalizeCurrentSegmentInternal()?.let { seg ->
                        completed.add(seg)
                        postTripStopWait = PostTripStopWait(
                            previousActivity = seg.activityType,
                            stopPoint = prevAnchor,
                            stopStartMs = prevStopStart,
                            lastStationaryMs = ts
                        )
                    }
                } else {
                    resetInternal()
                }
                beginFreshCandidate(pointWithSpeed, stationary = true)
            }
            return buildResult(completed, checkpoint = null)
        }

        // Reject micro-jitter before trip starts or tiny < 5m wobbles while tracking
        val isRealStep = distFromRef >= MIN_STEP_METERS &&
            (effectiveSpeedKmh >= STATIONARY_SPEED_THRESHOLD_KMH || distFromAnchor >= STATIONARY_RADIUS_METERS || distFromRef >= 25.0)

        if (!isRealStep) {
            return buildResult(completed, checkpoint = null)
        }

        currentMotionState = MotionState.MOVING

        // Check if active confirmed trip needs multimodal transition evaluation
        if (hasConfirmedMovement && isPersistable()) {
            val activeFamily = familyOf(currentActivity)
            val fixFamily = familyOf(classifySpeed(effectiveSpeedKmh))

            if (fixFamily != activeFamily) {
                // Potential mode transition (e.g. WALK -> BUS, BUS -> WALK, WALK -> BIKE)
                if (transitionTargetFamily != fixFamily) {
                    transitionBuffer.clear()
                    transitionTargetFamily = fixFamily
                }
                transitionBuffer.add(pointWithSpeed)

                if (isTransitionConfirmed(activeFamily, fixFamily, transitionBuffer, lastReference)) {
                    // Snapshot transition buffer BEFORE finalizeCurrentSegmentInternal() resets internal fields!
                    val bufferedPoints = transitionBuffer.toList()
                    val prevWaitStart = if (stationarySinceMs != null) lastMovingTimeMs else null
                    val prevWaitEndRef = lastStationaryFixMs ?: bufferedPoints.first().timestamp
                    val anchorAtStop = stationaryAnchor ?: points.last()

                    val finalizedPrev = finalizeCurrentSegmentInternal()
                    if (finalizedPrev != null) {
                        completed.add(finalizedPrev)
                        // Emit explicit STATIONARY ("Ожидание") stop segment if user paused >= 60s before switching mode
                        if (prevWaitStart != null) {
                            val waitEnd = prevWaitEndRef.coerceIn(prevWaitStart, bufferedPoints.first().timestamp)
                            val waitMs = waitEnd - prevWaitStart
                            if (waitMs in MIN_WAIT_SEGMENT_MS..MAX_TRANSIT_WAIT_MS) {
                                completed.add(
                                    buildWaitingSegment(
                                        stopPoint = anchorAtStop,
                                        startMs = prevWaitStart,
                                        endMs = waitEnd
                                    )
                                )
                            }
                        }
                    }

                    transitionBuffer.clear()
                    transitionTargetFamily = null
                    stationarySinceMs = null
                    lastStationaryFixMs = null
                    postTripStopWait = null // Already handled transitional wait above

                    // Seed the fresh segment cleanly with buffered points starting from the mode switch
                    startSegmentFromPoints(bufferedPoints, anchorPoint = bufferedPoints.first())
                    checkpoint = maybeEmitCheckpoint(ts)
                    return buildResult(completed, checkpoint)
                }

                // Wait for more fixes before confirming transition — don't pollute active points yet
                currentConfidence = ActivityConfidence.LOW_UNCERTAIN
                currentMotionState = MotionState.UNCERTAIN
                return buildResult(completed, checkpoint = null)
            } else if (transitionBuffer.isNotEmpty()) {
                // Speed returned to the active family before confirming switch!
                // Absorb valid buffered points back into active segment (preserves bus traffic stops & absorbs walk-pace blips)
                val recovered = transitionBuffer.toList()
                transitionBuffer.clear()
                transitionTargetFamily = null
                stationarySinceMs = null
                lastStationaryFixMs = null
                stationaryAnchor = pointWithSpeed
                pendingVehicleStopPoint?.let { stopPt ->
                    appendMovingPoint(stopPt)
                    pendingVehicleStopPoint = null
                }
                for (pt in recovered) {
                    appendMovingPoint(pt)
                }
                appendMovingPoint(pointWithSpeed)
                updateClassification()
                checkpoint = maybeEmitCheckpoint(ts)
                return buildResult(completed, checkpoint)
            }
        }

        // Normal continuation in current mode
        stationarySinceMs = null
        lastStationaryFixMs = null
        stationaryAnchor = pointWithSpeed

        if (hasConfirmedMovement && familyOf(currentActivity) == ModeFamily.VEHICLE) {
            pendingVehicleStopPoint?.let { stopPt ->
                appendMovingPoint(stopPt)
                pendingVehicleStopPoint = null
            }
        } else {
            pendingVehicleStopPoint = null
        }

        // Before movement was confirmed, if first fix was stationary-at-rest and gap > 5 min, reset start anchor cleanly
        if (!hasConfirmedMovement && (ts - (startTimeMs ?: ts)) >= STATIONARY_STOP_TIMEOUT_MS) {
            val prevAnchorPt = points.last()
            val adjustedTs = (ts - 1000L).coerceAtLeast(prevAnchorPt.timestamp)
            points.clear()
            points.add(prevAnchorPt.copy(timestamp = adjustedTs))
            startTimeMs = adjustedTs
        }

        appendMovingPoint(pointWithSpeed)

        // Check if we had a post-trip stop wait (< 30 min) and just confirmed a mode transition / vehicular trip
        if (hasConfirmedMovement && isPersistable()) {
            postTripStopWait?.let { wait ->
                val newFamily = familyOf(currentActivity)
                val oldFamily = familyOf(wait.previousActivity)
                val isMultimodalTransfer = (newFamily != oldFamily) ||
                    newFamily == ModeFamily.VEHICLE ||
                    wait.previousActivity == ActivityType.TRANSIT
                val waitEnd = wait.lastStationaryMs.coerceIn(wait.stopStartMs, startTimeMs ?: ts)
                val waitMs = waitEnd - wait.stopStartMs
                if (isMultimodalTransfer && waitMs in MIN_WAIT_SEGMENT_MS..MAX_TRANSIT_WAIT_MS) {
                    completed.add(
                        buildWaitingSegment(
                            stopPoint = wait.stopPoint,
                            startMs = wait.stopStartMs,
                            endMs = waitEnd
                        )
                    )
                }
                postTripStopWait = null
            }
        }

        updateClassification()
        checkpoint = maybeEmitCheckpoint(ts)
        return buildResult(completed, checkpoint)
    }

    private fun appendMovingPoint(pt: RoutePoint) {
        val last = points.lastOrNull()
        val dist = if (last != null) {
            haversineMeters(last.latitude, last.longitude, pt.latitude, pt.longitude)
        } else {
            0.0
        }
        points.add(pt)
        distanceMeters += dist.roundToInt()
        lastMovingTimeMs = max(lastMovingTimeMs, pt.timestamp)

        val originPt = points.first()
        val spread = haversineMeters(originPt.latitude, originPt.longitude, pt.latitude, pt.longitude)
        if (spread > maxSpreadFromStartMeters) {
            maxSpreadFromStartMeters = spread
        }
        if (distanceMeters >= MIN_CONFIRM_MOVEMENT_METERS ||
            maxSpreadFromStartMeters >= STATIONARY_RADIUS_METERS ||
            dist >= 25.0
        ) {
            hasConfirmedMovement = true
            val stayStart = continuousStayStartMs
            val stayEnd = continuousStayLastMs
            val stayAnchor = continuousStayAnchor
            if (stayStart != null && stayEnd != null && stayAnchor != null) {
                val stayDurMs = (stayEnd - stayStart).coerceAtLeast(0L)
                if (stayDurMs >= STATIONARY_STOP_TIMEOUT_MS) {
                    pendingCompletedStay = StationaryStaySnapshot(
                        latitude = stayAnchor.latitude,
                        longitude = stayAnchor.longitude,
                        startTimeMs = stayStart,
                        endTimeMs = stayEnd,
                        durationSeconds = (stayDurMs / 1000L).coerceAtLeast(1L)
                    )
                }
                continuousStayAnchor = null
                continuousStayStartMs = null
                continuousStayLastMs = null
            }
        }
    }

    private fun startSegmentFromPoints(seedPoints: List<RoutePoint>, anchorPoint: RoutePoint) {
        points.clear()
        val first = seedPoints.first()
        points.add(first)
        startTimeMs = first.timestamp
        lastMovingTimeMs = first.timestamp
        distanceMeters = 0
        maxSpreadFromStartMeters = 0.0
        hasConfirmedMovement = false
        stationaryAnchor = anchorPoint
        stationarySinceMs = null
        lastStationaryFixMs = null
        lastCheckpointDistance = 0
        lastCheckpointTimeMs = first.timestamp
        for (i in 1 until seedPoints.size) {
            appendMovingPoint(seedPoints[i])
            stationaryAnchor = seedPoints[i]
        }
        updateClassification()
    }

    private fun updateClassification() {
        val durSec = ((lastMovingTimeMs - (startTimeMs ?: lastMovingTimeMs)) / 1000L).coerceAtLeast(1L)
        val details = classifyActivityWithConfidence(points, distanceMeters, durSec)
        currentActivity = details.activityType
        currentConfidence = details.confidence
        currentMotionState = if (details.confidence == ActivityConfidence.LOW_UNCERTAIN && points.size < 3) {
            MotionState.UNCERTAIN
        } else {
            MotionState.MOVING
        }
    }

    private fun maybeEmitCheckpoint(ts: Long): CompletedMovementSegment? {
        val distSinceCheckpoint = distanceMeters - lastCheckpointDistance
        val timeSinceCheckpoint = ts - lastCheckpointTimeMs
        if (isPersistable() &&
            (distSinceCheckpoint >= CHECKPOINT_DISTANCE_STEP_METERS || timeSinceCheckpoint >= CHECKPOINT_TIME_STEP_MS)
        ) {
            lastCheckpointDistance = distanceMeters
            lastCheckpointTimeMs = ts
            return buildSnapshotSegment()
        }
        return null
    }

    private fun isTransitionConfirmed(
        activeFamily: ModeFamily,
        targetFamily: ModeFamily,
        buffer: List<RoutePoint>,
        priorPoint: RoutePoint
    ): Boolean {
        if (buffer.isEmpty()) return false
        var bufDist = 0.0
        for (i in 1 until buffer.size) {
            bufDist += haversineMeters(
                buffer[i - 1].latitude,
                buffer[i - 1].longitude,
                buffer[i].latitude,
                buffer[i].longitude
            )
        }
        // Include step from prior point only if buffer has >= 2 fixes so 1 spike never triggers
        val firstStepDist = if (buffer.size >= 2) {
            haversineMeters(priorPoint.latitude, priorPoint.longitude, buffer.first().latitude, buffer.first().longitude)
        } else {
            0.0
        }
        val totalDisp = bufDist + firstStepDist
        val durMs = (buffer.last().timestamp - buffer.first().timestamp).coerceAtLeast(0L)

        return when {
            activeFamily == ModeFamily.FOOT && targetFamily == ModeFamily.VEHICLE -> {
                (buffer.size >= 2 && totalDisp >= 120.0 && durMs >= 30_000L) ||
                    (buffer.size >= 3 && totalDisp >= 90.0 && durMs >= 10_000L)
            }
            activeFamily == ModeFamily.FOOT && targetFamily == ModeFamily.BIKE -> {
                (buffer.size >= 2 && totalDisp >= 90.0 && durMs >= 30_000L) ||
                    (buffer.size >= 3 && totalDisp >= 70.0 && durMs >= 15_000L)
            }
            activeFamily == ModeFamily.BIKE && targetFamily == ModeFamily.VEHICLE -> {
                buffer.size >= 3 && totalDisp >= 180.0 && durMs >= 20_000L
            }
            activeFamily == ModeFamily.VEHICLE && targetFamily == ModeFamily.FOOT -> {
                // Vehicle -> Walking: guard carefully against slow traffic / bus stops
                val allFootLike = buffer.all { it.speedKmh < 12.5f }
                allFootLike && (
                    (buffer.size >= 2 && bufDist >= 60.0 && durMs >= 45_000L) ||
                        (buffer.size >= 3 && bufDist >= 45.0 && durMs >= 20_000L)
                    )
            }
            activeFamily == ModeFamily.VEHICLE && targetFamily == ModeFamily.BIKE -> {
                buffer.size >= 4 && bufDist >= 150.0 && durMs >= 45_000L
            }
            activeFamily == ModeFamily.BIKE && targetFamily == ModeFamily.FOOT -> {
                buffer.all { it.speedKmh < 11.0f } && (
                    (buffer.size >= 2 && bufDist >= 60.0 && durMs >= 45_000L) ||
                        (buffer.size >= 3 && bufDist >= 45.0 && durMs >= 20_000L)
                    )
            }
            else -> false
        }
    }

    /**
     * Checks if an active moving trip has gone silent (no GPS fixes) past the stationary timeout.
     */
    fun checkIdleTimeout(nowMs: Long): CompletedMovementSegment? {
        if (points.isEmpty() || startTimeMs == null) return null
        val idleRefMs = stationarySinceMs ?: lastMovingTimeMs
        if (nowMs - idleRefMs >= STATIONARY_STOP_TIMEOUT_MS) {
            return if (hasConfirmedMovement && isPersistable()) {
                finalizeCurrentSegmentInternal()
            } else {
                resetInternal()
                null
            }
        }
        return null
    }

    /**
     * Flushes & resets any ongoing valid segment (e.g. user paused tracking or app stopping).
     */
    fun finalizeActiveSegment(): CompletedMovementSegment? {
        return finalizeCurrentSegmentInternal()
    }

    fun reset() {
        resetInternal()
        postTripStopWait = null
        pendingOutlierPoint = null
        continuousStayAnchor = null
        continuousStayStartMs = null
        continuousStayLastMs = null
        pendingCompletedStay = null
    }

    fun currentStaySnapshot(): StationaryStaySnapshot? {
        val anchor = continuousStayAnchor ?: return null
        val start = continuousStayStartMs ?: return null
        val end = continuousStayLastMs ?: return null
        val durMs = end - start
        if (durMs < STATIONARY_STOP_TIMEOUT_MS) return null
        return StationaryStaySnapshot(
            latitude = anchor.latitude,
            longitude = anchor.longitude,
            startTimeMs = start,
            endTimeMs = end,
            durationSeconds = (durMs / 1000L).coerceAtLeast(1L)
        )
    }

    fun currentActiveSnapshot(): CompletedMovementSegment? {
        return if (isPersistable()) buildSnapshotSegment() else null
    }

    private fun beginFreshCandidate(point: RoutePoint, stationary: Boolean = false) {
        points.clear()
        points.add(point)
        startTimeMs = point.timestamp
        lastMovingTimeMs = point.timestamp
        distanceMeters = 0
        maxSpreadFromStartMeters = 0.0
        hasConfirmedMovement = false
        stationaryAnchor = point
        val isSlow = stationary || point.speedKmh < STATIONARY_SPEED_THRESHOLD_KMH
        stationarySinceMs = if (isSlow) point.timestamp else null
        lastStationaryFixMs = if (isSlow) point.timestamp else null
        if (isSlow && continuousStayStartMs == null) {
            continuousStayAnchor = point
            continuousStayStartMs = point.timestamp
            continuousStayLastMs = point.timestamp
        }
        lastCheckpointDistance = 0
        lastCheckpointTimeMs = point.timestamp
        currentActivity = classifySpeed(point.speedKmh)
        currentConfidence = ActivityConfidence.LOW_UNCERTAIN
        currentMotionState = if (isSlow) MotionState.STATIONARY else MotionState.UNCERTAIN
        transitionBuffer.clear()
        transitionTargetFamily = null
        pendingVehicleStopPoint = null
    }

    private fun finalizeCurrentSegmentInternal(): CompletedMovementSegment? {
        val segment = if (isPersistable()) buildSnapshotSegment() else null
        resetInternal()
        return segment
    }

    private fun resetInternal() {
        points.clear()
        startTimeMs = null
        lastMovingTimeMs = 0L
        distanceMeters = 0
        maxSpreadFromStartMeters = 0.0
        hasConfirmedMovement = false
        stationaryAnchor = null
        stationarySinceMs = null
        lastStationaryFixMs = null
        lastCheckpointDistance = 0
        lastCheckpointTimeMs = 0L
        currentActivity = ActivityType.WALK
        currentConfidence = ActivityConfidence.LOW_UNCERTAIN
        currentMotionState = MotionState.STATIONARY
        transitionBuffer.clear()
        transitionTargetFamily = null
        pendingVehicleStopPoint = null
    }

    private fun isPersistable(): Boolean {
        if (!hasConfirmedMovement) return false
        if (points.size < 2) return false
        if (distanceMeters < MIN_VALID_DISTANCE_METERS) return false
        return maxSpreadFromStartMeters >= MIN_VALID_SPREAD_METERS || distanceMeters >= 200
    }

    private fun buildSnapshotSegment(): CompletedMovementSegment {
        val sTime = startTimeMs ?: points.first().timestamp
        val eTime = max(lastMovingTimeMs, sTime)
        val durationSec = ((eTime - sTime) / 1000L).coerceAtLeast(1L)
        val avgSpeed = computeAvgSpeedKmh(distanceMeters, durationSec)
        val details = classifyActivityWithConfidence(points, distanceMeters, durationSec)
        return CompletedMovementSegment(
            points = points.toList(),
            startTimeMs = sTime,
            endTimeMs = eTime,
            durationSeconds = durationSec,
            distanceMeters = distanceMeters,
            avgSpeedKmh = avgSpeed,
            activityType = details.activityType,
            confidence = details.confidence
        )
    }

    private fun buildWaitingSegment(
        stopPoint: RoutePoint,
        startMs: Long,
        endMs: Long
    ): CompletedMovementSegment {
        val safeEnd = max(endMs, startMs + MIN_WAIT_SEGMENT_MS)
        val durationSec = ((safeEnd - startMs) / 1000L).coerceAtLeast(1L)
        val p1 = stopPoint.copy(timestamp = startMs, speedKmh = 0f)
        val p2 = stopPoint.copy(timestamp = safeEnd, speedKmh = 0f)
        return CompletedMovementSegment(
            points = listOf(p1, p2),
            startTimeMs = startMs,
            endTimeMs = safeEnd,
            durationSeconds = durationSec,
            distanceMeters = 0,
            avgSpeedKmh = 0f,
            activityType = ActivityType.STATIONARY,
            confidence = ActivityConfidence.HIGH
        )
    }

    private fun buildResult(
        completed: List<CompletedMovementSegment>,
        checkpoint: CompletedMovementSegment?
    ): MovementIngestResult {
        val sTime = startTimeMs
        val elapsedSec = if (hasConfirmedMovement && sTime != null) {
            ((lastMovingTimeMs - sTime) / 1000L).coerceAtLeast(0L)
        } else {
            0L
        }
        val avgSpeed = computeAvgSpeedKmh(distanceMeters, elapsedSec.coerceAtLeast(1L))
        val completedStay = pendingCompletedStay
        pendingCompletedStay = null
        return MovementIngestResult(
            completedSegments = completed,
            checkpointSegment = checkpoint,
            activePoints = if (hasConfirmedMovement || points.size <= 1) points.toList() else emptyList(),
            activeDistanceMeters = if (hasConfirmedMovement) distanceMeters else 0,
            activeElapsedSeconds = elapsedSec,
            activeActivityType = currentActivity,
            activeAvgSpeedKmh = avgSpeed,
            activeConfidence = currentConfidence,
            activeMotionState = currentMotionState,
            activeStationaryStay = currentStaySnapshot(),
            completedStationaryStay = completedStay
        )
    }

    private fun isValidCoordinates(point: RoutePoint): Boolean {
        return !point.latitude.isNaN() &&
            !point.longitude.isNaN() &&
            point.latitude in -90.0..90.0 &&
            point.longitude in -180.0..180.0
    }

    private fun computeEffectiveSpeed(point: RoutePoint, impliedSpeedKmh: Float): Float {
        return when {
            point.speedKmh > 0.3f && (impliedSpeedKmh <= 0.3f || point.accuracyMeters <= 35f) -> point.speedKmh
            impliedSpeedKmh > 0.3f -> impliedSpeedKmh
            point.speedKmh > 0.3f -> point.speedKmh
            else -> 0f
        }
    }

    private fun familyOf(type: ActivityType): ModeFamily = when (type) {
        ActivityType.WALK, ActivityType.RUN, ActivityType.STATIONARY -> ModeFamily.FOOT
        ActivityType.BIKE -> ModeFamily.BIKE
        ActivityType.CAR, ActivityType.TRANSIT -> ModeFamily.VEHICLE
    }

    companion object {
        const val MIN_STEP_METERS = 5.0
        const val MIN_CONFIRM_MOVEMENT_METERS = 30
        const val MIN_VALID_DISTANCE_METERS = 80
        const val MIN_VALID_SPREAD_METERS = 25.0
        const val STATIONARY_RADIUS_METERS = 35.0
        const val STATIONARY_SPEED_THRESHOLD_KMH = 1.2f
        const val STATIONARY_STOP_TIMEOUT_MS = 5 * 60_000L
        const val GPS_GAP_SPLIT_MS = 15 * 60_000L
        const val CHECKPOINT_DISTANCE_STEP_METERS = 150
        const val CHECKPOINT_TIME_STEP_MS = 60_000L

        const val MAX_ACCEPTABLE_ACCURACY_METERS = 80f
        const val MAX_INITIAL_ACCURACY_METERS = 120f
        const val MAX_PLAUSIBLE_URBAN_SPEED_KMH = 160f
        const val MIN_WAIT_SEGMENT_MS = 60_000L
        const val MAX_TRANSIT_WAIT_MS = 30 * 60_000L

        fun computeAvgSpeedKmh(distanceMeters: Int, durationSeconds: Long): Float {
            if (distanceMeters <= 0 || durationSeconds <= 0L) return 0f
            return ((distanceMeters / 1000.0) / (durationSeconds / 3600.0)).toFloat()
        }

        fun classifyActivity(
            points: List<RoutePoint>,
            distanceMeters: Int,
            durationSeconds: Long
        ): ActivityType {
            return classifyActivityWithConfidence(points, distanceMeters, durationSeconds).activityType
        }

        fun classifyActivityWithConfidence(
            points: List<RoutePoint>,
            distanceMeters: Int,
            durationSeconds: Long
        ): ClassificationDetails {
            val avgSpeedKmh = computeAvgSpeedKmh(distanceMeters, durationSeconds)
            if (points.isEmpty()) {
                return ClassificationDetails(
                    activityType = classifySpeed(avgSpeedKmh),
                    confidence = ActivityConfidence.LOW_UNCERTAIN,
                    midTripStopCount = 0,
                    p75SpeedKmh = avgSpeedKmh,
                    p85SpeedKmh = avgSpeedKmh,
                    avgSpeedKmh = avgSpeedKmh,
                    maxAccelMps2 = 0f
                )
            }

            val reliablePoints = points.filter { it.accuracyMeters <= MAX_ACCEPTABLE_ACCURACY_METERS }
                .ifEmpty { points }

            // Build per-point speeds (preferring explicit speedKmh, else implied step speed)
            val stepSpeeds = DoubleArray(reliablePoints.size)
            for (i in reliablePoints.indices) {
                val pt = reliablePoints[i]
                var sp = pt.speedKmh.toDouble()
                if (sp <= 0.3 && i > 0) {
                    val prev = reliablePoints[i - 1]
                    val dtSec = ((pt.timestamp - prev.timestamp) / 1000.0)
                    if (dtSec >= 1.0) {
                        val d = haversineMeters(prev.latitude, prev.longitude, pt.latitude, pt.longitude)
                        sp = (d / 1000.0) / (dtSec / 3600.0)
                    }
                }
                stepSpeeds[i] = sp.coerceIn(0.0, MAX_PLAUSIBLE_URBAN_SPEED_KMH.toDouble())
            }

            // Compute acceleration profile |dv/dt| in m/s^2
            var maxAccelMps2 = 0f
            for (i in 1 until reliablePoints.size) {
                val dtSec = ((reliablePoints[i].timestamp - reliablePoints[i - 1].timestamp) / 1000.0)
                if (dtSec in 1.0..120.0) {
                    val dvMps = abs(stepSpeeds[i] - stepSpeeds[i - 1]) / 3.6
                    val accel = (dvMps / dtSec).toFloat()
                    if (accel > maxAccelMps2) maxAccelMps2 = accel
                }
            }

            // Count mid-trip stops (characteristic bus stops): cruising >= 18 km/h -> dwell <= 4.5 km/h -> cruising >= 16 km/h
            var hasStartedCruising = false
            var inMidTripStop = false
            var midTripStopCount = 0
            var slowFixCount = 0
            for (sp in stepSpeeds) {
                if (sp <= 4.5) {
                    slowFixCount++
                    if (hasStartedCruising) {
                        inMidTripStop = true
                    }
                } else if (sp >= 18.0) {
                    if (inMidTripStop) {
                        midTripStopCount++
                        inMidTripStop = false
                    }
                    hasStartedCruising = true
                } else if (inMidTripStop && sp >= 16.0) {
                    midTripStopCount++
                    inMidTripStop = false
                }
            }
            val stopRatio = slowFixCount.toFloat() / reliablePoints.size.coerceAtLeast(1)

            val movingSpeeds = stepSpeeds.filter { it >= 1.5 }.map { it.toFloat() }.sorted()
            if (movingSpeeds.isEmpty() && avgSpeedKmh < 1.5f) {
                return ClassificationDetails(
                    activityType = ActivityType.WALK,
                    confidence = ActivityConfidence.LOW_UNCERTAIN,
                    midTripStopCount = 0,
                    p75SpeedKmh = avgSpeedKmh,
                    p85SpeedKmh = avgSpeedKmh,
                    avgSpeedKmh = avgSpeedKmh,
                    maxAccelMps2 = maxAccelMps2
                )
            }

            val medianSpeed = percentile(movingSpeeds, 0.50, avgSpeedKmh)
            val p75Speed = percentile(movingSpeeds, 0.75, avgSpeedKmh)
            val p85Speed = percentile(movingSpeeds, 0.85, p75Speed)
            val p90Speed = percentile(movingSpeeds, 0.90, p85Speed)

            val isVehicular = p75Speed >= 28.0f ||
                (p85Speed >= 29.0f && midTripStopCount >= 2) ||
                (avgSpeedKmh >= 24.0f && p85Speed >= 28.0f)

            val detectedType = when {
                isVehicular -> {
                    val busStopPattern = midTripStopCount >= 2 && p90Speed <= 68f && avgSpeedKmh <= 35f
                    val singleStopTransitPattern = midTripStopCount >= 1 &&
                        p85Speed in 26f..58f &&
                        avgSpeedKmh in 11f..30.5f &&
                        (p85Speed / avgSpeedKmh.coerceAtLeast(1f)) >= 1.35f &&
                        maxAccelMps2 <= 2.4f
                    val denseStopTransitPattern = reliablePoints.size >= 8 &&
                        stopRatio >= 0.25f &&
                        p85Speed in 25f..58f &&
                        avgSpeedKmh <= 30f

                    if (busStopPattern || singleStopTransitPattern || denseStopTransitPattern) {
                        ActivityType.TRANSIT
                    } else {
                        ActivityType.CAR
                    }
                }
                p75Speed >= 14.0f -> ActivityType.BIKE
                p75Speed >= 7.5f && (medianSpeed >= 7.2f || avgSpeedKmh >= 6.5f) -> ActivityType.RUN
                else -> ActivityType.WALK
            }

            val confidence = when {
                reliablePoints.size < 3 -> ActivityConfidence.LOW_UNCERTAIN
                detectedType == ActivityType.TRANSIT || detectedType == ActivityType.CAR -> ActivityConfidence.HIGH
                else -> ActivityConfidence.HIGH
            }

            return ClassificationDetails(
                activityType = detectedType,
                confidence = confidence,
                midTripStopCount = midTripStopCount,
                p75SpeedKmh = p75Speed,
                p85SpeedKmh = p85Speed,
                avgSpeedKmh = avgSpeedKmh,
                maxAccelMps2 = maxAccelMps2
            )
        }

        private fun percentile(sorted: List<Float>, q: Double, fallback: Float): Float {
            if (sorted.isEmpty()) return fallback
            val idx = ((sorted.size - 1) * q).roundToInt().coerceIn(0, sorted.lastIndex)
            return sorted[idx]
        }

        fun classifySpeed(speedKmh: Float): ActivityType = when {
            speedKmh < 7.5f -> ActivityType.WALK
            speedKmh < 14.0f -> ActivityType.RUN
            speedKmh < 28.0f -> ActivityType.BIKE
            else -> ActivityType.CAR
        }

        fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val r = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2.0) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2.0)
            return 2 * r * atan2(sqrt(a), sqrt(1 - a))
        }
    }
}
