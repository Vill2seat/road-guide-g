package com.example.data.repository

import com.example.data.api.ApiClient
import com.example.data.model.AirDataOrigin
import com.example.data.model.AirGridSample
import com.example.data.model.AirQualityData
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.RouteAirProfileUiState
import com.example.data.model.RouteAirSegmentProfile
import com.example.data.model.RoutePoint
import com.example.data.model.StationAirReading
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Coordinates real Open-Meteo (CAMS modelled) and Sensor.Community (physical station) air quality data
 * with coordinate-keyed caching, map-move throttling, spatial grid aggregation, and route segment profiling.
 */
object AirQualityRepository {

    private const val POINT_CACHE_TTL_MS = 15 * 60 * 1000L
    private const val GRID_CACHE_TTL_MS = 15 * 60 * 1000L
    private const val MAP_MOVE_MIN_KM = 1.5
    private const val MAP_MOVE_MIN_INTERVAL_MS = 1200L

    private data class CachedPoint(
        val data: AirQualityData,
        val cachedAtMs: Long
    )

    private data class CachedGrid(
        val samples: List<AirGridSample>,
        val cachedAtMs: Long
    )

    private val pointCache = LinkedHashMap<String, CachedPoint>()
    private val gridCache = LinkedHashMap<String, CachedGrid>()
    private val routeProfileCache = LinkedHashMap<String, Pair<RouteAirProfileUiState.Success, Long>>()
    private val cacheMutex = Mutex()

    @Volatile
    private var lastMapFetchLat: Double? = null

    @Volatile
    private var lastMapFetchLon: Double? = null

    @Volatile
    private var lastMapFetchTimeMs: Long = 0L

    @Volatile
    private var nowProvider: () -> Long = { System.currentTimeMillis() }

    fun setClockForTesting(clock: () -> Long) {
        nowProvider = clock
    }

    fun clearCacheForTesting() {
        pointCache.clear()
        gridCache.clear()
        routeProfileCache.clear()
        lastMapFetchLat = null
        lastMapFetchLon = null
        lastMapFetchTimeMs = 0L
        nowProvider = { System.currentTimeMillis() }
    }

    private fun quantizeKey(lat: Double, lon: Double, precisionDeg: Double): String {
        val qLat = (lat / precisionDeg).roundToInt() * precisionDeg
        val qLon = (lon / precisionDeg).roundToInt() * precisionDeg
        return String.format(Locale.US, "%.3f,%.3f", qLat, qLon)
    }

    /**
     * Checks whether a map camera pan moved far enough (>= 1.5 km) and waited past cooldown (>= 1.2 s)
     * to justify requesting/refreshing area air quality telemetry.
     */
    fun shouldRefreshForMapMove(lat: Double, lon: Double): Boolean {
        val prevLat = lastMapFetchLat
        val prevLon = lastMapFetchLon
        val now = nowProvider()
        if (prevLat == null || prevLon == null) return true
        val movedKm = ApiClient.haversineKm(prevLat, prevLon, lat, lon)
        if (movedKm < MAP_MOVE_MIN_KM) return false
        return (now - lastMapFetchTimeMs) >= MAP_MOVE_MIN_INTERVAL_MS
    }

    fun markMapFetched(lat: Double, lon: Double) {
        lastMapFetchLat = lat
        lastMapFetchLon = lon
        lastMapFetchTimeMs = nowProvider()
    }

    /**
     * Fetches air quality for specific coordinates using coordinate-keyed TTL cache
     * so repeated pans or modal opens do not issue redundant network requests.
     */
    suspend fun getAirQualityForPoint(
        lat: Double,
        lon: Double,
        forceRefresh: Boolean = false
    ): Result<AirQualityData> {
        val now = nowProvider()
        val key = quantizeKey(lat, lon, precisionDeg = 0.02)

        if (!forceRefresh) {
            val hit = cacheMutex.withLock {
                pointCache[key]?.takeIf { (now - it.cachedAtMs) < POINT_CACHE_TTL_MS }
            }
            if (hit != null) {
                // Recompute freshness age against current clock & queried coordinates without mixing cell data
                val ageMins = if (hit.data.measurementEpochMs > 0L) {
                    ((now - hit.data.measurementEpochMs) / 60_000L).toInt().coerceAtLeast(0)
                } else {
                    hit.data.ageMinutes
                }
                val stale = ageMins != null && ageMins > 180
                val srcDist = if (hit.data.sourceLat != null && hit.data.sourceLon != null) {
                    (ApiClient.haversineKm(lat, lon, hit.data.sourceLat, hit.data.sourceLon) * 100.0).roundToInt() / 100.0
                } else {
                    hit.data.distanceToSourceKm
                }
                return Result.success(
                    hit.data.copy(
                        queriedLat = lat,
                        queriedLon = lon,
                        distanceToSourceKm = srcDist,
                        ageMinutes = ageMins,
                        isStale = stale
                    )
                )
            }
        }

        val res = ApiClient.fetchRealAirQuality(lat, lon)
        res.onSuccess { data ->
            cacheMutex.withLock {
                if (pointCache.size >= 40) {
                    val oldestKey = pointCache.keys.firstOrNull()
                    if (oldestKey != null) pointCache.remove(oldestKey)
                }
                pointCache[key] = CachedPoint(data, nowProvider())
            }
        }
        return res
    }

    /**
     * Fetches real spatial air quality samples for the visible map area:
     * 1. Deduplicated CAMS grid cells around (centerLat, centerLon) via a single batched Open-Meteo call.
     * 2. Actual Sensor.Community hardware PM2.5/PM10 stations within 20 km.
     * Never fabricates artificial heatmap rings if sources are offline or unavailable.
     */
    suspend fun getSpatialMapOverlay(
        centerLat: Double,
        centerLon: Double,
        knownStations: List<StationAirReading> = emptyList(),
        forceRefresh: Boolean = false
    ): Result<List<AirGridSample>> {
        val now = nowProvider()
        val key = quantizeKey(centerLat, centerLon, precisionDeg = 0.04)

        if (!forceRefresh) {
            val hit = cacheMutex.withLock {
                gridCache[key]?.takeIf { (now - it.cachedAtMs) < GRID_CACHE_TTL_MS }
            }
            if (hit != null) {
                return Result.success(hit.samples)
            }
        }

        // Sample 5 coordinates spaced by ~0.09° (~10 km CAMS grid spacing) covering Kazan districts
        val stepLat = 0.09
        val stepLon = 0.12
        val queryPts = listOf(
            centerLat to centerLon,
            (centerLat + stepLat) to centerLon,
            (centerLat - stepLat) to centerLon,
            centerLat to (centerLon + stepLon),
            centerLat to (centerLon - stepLon)
        )

        val batchRes = ApiClient.fetchAirQualityBatch(queryPts)
        if (batchRes.isFailure) {
            return Result.failure(batchRes.exceptionOrNull() ?: Exception("Map air grid unavailable"))
        }

        val rawCams = batchRes.getOrThrow()
        // Deduplicate by returned CAMS grid cell coordinates so we only render real distinct CAMS cells
        val uniqueCams = LinkedHashMap<String, AirGridSample>()
        for (sample in rawCams) {
            val cellKey = String.format(Locale.US, "%.2f,%.2f", sample.latitude, sample.longitude)
            uniqueCams.putIfAbsent(cellKey, sample)
        }

        val stations = knownStations.ifEmpty {
            ApiClient.fetchNearbyPhysicalStations(centerLat, centerLon, radiusKm = 20)
        }
        val stationSamples = stations.map { st ->
            AirGridSample(
                latitude = st.latitude,
                longitude = st.longitude,
                distanceKm = st.distanceKm,
                europeanAqi = null,
                usAqi = null,
                pm25 = st.pm25,
                pm10 = st.pm10,
                no2 = null,
                origin = AirDataOrigin.MEASURED_STATION,
                stationId = st.stationId,
                timestampFormatted = st.timestampFormatted,
                isStale = st.isStale
            )
        }

        val combined = uniqueCams.values.toList() + stationSamples
        cacheMutex.withLock {
            if (gridCache.size >= 24) {
                val oldest = gridCache.keys.firstOrNull()
                if (oldest != null) gridCache.remove(oldest)
            }
            gridCache[key] = CachedGrid(combined, nowProvider())
        }
        return Result.success(combined)
    }

    /**
     * Splits a built route into 2..5 real distance segments, queries real CAMS air quality
     * at each segment midpoint in one batch HTTP call, and matches nearby physical Sensor.Community
     * stations within 5 km if available. Does not modify EnvironmentalEngine formulas.
     */
    suspend fun getRouteAirProfile(
        route: EcoAlternativeRoute,
        nearbyStations: List<StationAirReading> = emptyList()
    ): RouteAirProfileUiState {
        val pts = route.points
        if (pts.size < 2) {
            return RouteAirProfileUiState.Error("Route has insufficient geometry for air profiling")
        }

        val now = nowProvider()
        val cacheKey = "${route.id}_${route.distanceMeters}_${pts.first().latitude}_${pts.last().longitude}"
        val cached = cacheMutex.withLock {
            routeProfileCache[cacheKey]?.takeIf { (now - it.second) < POINT_CACHE_TTL_MS }?.first
        }
        if (cached != null) return cached

        val totalKm = (route.distanceMeters / 1000f).coerceAtLeast(0.1f)
        val segmentCount = when {
            totalKm < 1.2f -> 2
            totalKm < 3.5f -> 3
            totalKm < 7.0f -> 4
            else -> 5
        }

        data class SegmentSlice(
            val idx: Int,
            val startKm: Float,
            val endKm: Float,
            val midLat: Double,
            val midLon: Double
        )

        val slices = (0 until segmentCount).map { i ->
            val startFrac = i.toFloat() / segmentCount
            val endFrac = (i + 1).toFloat() / segmentCount
            val midFrac = (startFrac + endFrac) / 2f
            val ptIdx = (midFrac * (pts.size - 1)).roundToInt().coerceIn(0, pts.lastIndex)
            val midPt: RoutePoint = pts[ptIdx]
            SegmentSlice(
                idx = i + 1,
                startKm = ((totalKm * startFrac) * 10f).roundToInt() / 10f,
                endKm = ((totalKm * endFrac) * 10f).roundToInt() / 10f,
                midLat = midPt.latitude,
                midLon = midPt.longitude
            )
        }

        val midCoords = slices.map { it.midLat to it.midLon }
        val batchRes = ApiClient.fetchAirQualityBatch(midCoords)
        if (batchRes.isFailure) {
            return RouteAirProfileUiState.Error(
                batchRes.exceptionOrNull()?.localizedMessage ?: "Unable to fetch air quality along route"
            )
        }

        val samples = batchRes.getOrThrow()
        val stationsPool = nearbyStations.ifEmpty {
            val mid = slices[slices.size / 2]
            ApiClient.fetchNearbyPhysicalStations(mid.midLat, mid.midLon, radiusKm = 20)
        }

        val segments = slices.mapIndexed { i, slice ->
            val sample = samples.getOrNull(i)
            val matchedStation = stationsPool
                .map { st ->
                    val d = ApiClient.haversineKm(slice.midLat, slice.midLon, st.latitude, st.longitude)
                    st.copy(distanceKm = (d * 100.0).roundToInt() / 100.0)
                }
                .filter { it.distanceKm <= 5.0 }
                .minByOrNull { it.distanceKm }

            RouteAirSegmentProfile(
                segmentIndex = slice.idx,
                startKm = slice.startKm,
                endKm = slice.endKm,
                midLat = slice.midLat,
                midLon = slice.midLon,
                gridLat = sample?.latitude,
                gridLon = sample?.longitude,
                distanceToGridKm = sample?.distanceKm,
                europeanAqi = sample?.europeanAqi,
                pm25 = sample?.pm25,
                pm10 = sample?.pm10,
                no2 = sample?.no2,
                origin = AirDataOrigin.MODELLED_CAMS,
                nearbyStation = matchedStation,
                isAvailable = sample != null && (sample.europeanAqi != null || sample.pm25 != null),
                isStale = sample?.isStale ?: false,
                timestampFormatted = sample?.timestampFormatted ?: ""
            )
        }

        val aqis = segments.mapNotNull { it.europeanAqi }
        val avgAqi = if (aqis.isNotEmpty()) aqis.average().roundToInt() else null
        val maxAqi = aqis.maxOrNull()
        val updatedLabel = segments.firstOrNull { it.timestampFormatted.isNotBlank() }?.timestampFormatted ?: ""

        val success = RouteAirProfileUiState.Success(
            segments = segments,
            avgAqi = avgAqi,
            maxAqi = maxAqi,
            updatedAtLabel = updatedLabel
        )
        cacheMutex.withLock {
            routeProfileCache[cacheKey] = success to nowProvider()
        }
        return success
    }
}
