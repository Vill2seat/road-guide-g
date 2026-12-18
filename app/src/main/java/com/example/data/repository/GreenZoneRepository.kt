package com.example.data.repository

import com.example.data.api.ApiClient
import com.example.data.api.NetworkDiagnosticLogger
import com.example.data.api.NonJsonResponseException
import com.example.data.api.OverpassClient
import com.example.data.api.StrictJsonParseException
import com.example.data.local.GreenZoneCacheEntity
import com.example.data.local.GreenZoneDao
import com.example.data.local.SharedMoshi
import com.example.data.model.AirDataOrigin
import com.example.data.model.AirGridSample
import com.example.data.model.AirQualityData
import com.example.data.model.CityAirBaseline
import com.example.data.model.DataReliability
import com.example.data.model.GeoBoundingBox
import com.example.data.model.GreenZone
import com.example.data.model.GreenZonesUiState
import com.example.data.model.WeatherData
import com.example.domain.GreenZoneEvaluator
import com.example.domain.GreenZoneGeometryProcessor
import com.example.domain.ProcessedUrbanGreenZone
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Coordinates OSM Overpass geometry retrieval, Room persistence, urban-area filtering,
 * city-wide ecological baseline calculation, and offline cache fallback for Green Zones.
 */
class GreenZoneRepository(private val dao: GreenZoneDao) {

    private val processedListAdapter = SharedMoshi.instance.adapter<List<ProcessedUrbanGreenZone>>(
        Types.newParameterizedType(List::class.java, ProcessedUrbanGreenZone::class.java)
    )
    private val greenZoneListAdapter = SharedMoshi.instance.adapter<List<GreenZone>>(
        Types.newParameterizedType(List::class.java, GreenZone::class.java)
    )
    private val baselineAdapter = SharedMoshi.instance.adapter(CityAirBaseline::class.java)

    private val fetchMutex = Mutex()
    private val memoryCache = LinkedHashMap<String, CachedViewportMemory>()

    private data class CachedViewportMemory(
        val zones: List<GreenZone>,
        val processedOsm: List<ProcessedUrbanGreenZone>,
        val baseline: CityAirBaseline,
        val osmFetchedAtMs: Long,
        val airFetchedAtMs: Long
    )

    @Volatile
    private var lastQueriedLat: Double? = null

    @Volatile
    private var lastQueriedLon: Double? = null

    @Volatile
    private var nowProvider: () -> Long = { System.currentTimeMillis() }

    internal fun setClockForTesting(clock: () -> Long) {
        nowProvider = clock
    }

    internal fun clearMemoryForTesting() {
        memoryCache.clear()
        lastQueriedLat = null
        lastQueriedLon = null
    }

    fun viewportKeyFor(lat: Double, lon: Double): String {
        val qLat = (lat / VIEWPORT_CELL_DEG).roundToInt() * VIEWPORT_CELL_DEG
        val qLon = (lon / VIEWPORT_CELL_LON_DEG).roundToInt() * VIEWPORT_CELL_LON_DEG
        return String.format(Locale.US, "%.3f_%.3f", qLat, qLon)
    }

    fun buildCappedViewportBbox(centerLat: Double, centerLon: Double): GeoBoundingBox {
        return GeoBoundingBox(
            south = centerLat - BBOX_HALF_LAT_DEG,
            west = centerLon - BBOX_HALF_LON_DEG,
            north = centerLat + BBOX_HALF_LAT_DEG,
            east = centerLon + BBOX_HALF_LON_DEG
        )
    }

    fun shouldFetchForCameraMove(centerLat: Double, centerLon: Double, zoom: Double): Boolean {
        if (zoom < MIN_GREEN_ZONE_ZOOM) return false
        val prevLat = lastQueriedLat ?: return true
        val prevLon = lastQueriedLon ?: return true
        if (viewportKeyFor(prevLat, prevLon) == viewportKeyFor(centerLat, centerLon)) {
            return false
        }
        val distMeters = GreenZoneGeometryProcessor.haversineMeters(prevLat, prevLon, centerLat, centerLon)
        return distMeters >= MIN_PAN_RELOAD_METERS
    }

    suspend fun loadGreenZonesForArea(
        centerLat: Double,
        centerLon: Double,
        knownAirGrid: List<AirGridSample>,
        referenceAirData: AirQualityData?,
        weather: WeatherData?,
        forceRefresh: Boolean = false
    ): GreenZonesUiState = withContext(Dispatchers.IO) {
        fetchMutex.withLock {
            val nowMs = nowProvider()
            val key = viewportKeyFor(centerLat, centerLon)
            lastQueriedLat = centerLat
            lastQueriedLon = centerLon

            // 1. Check in-memory cache first if both geometry and air telemetry are fresh
            if (!forceRefresh) {
                memoryCache[key]?.let { mem ->
                    val osmFresh = (nowMs - mem.osmFetchedAtMs) < OSM_GEOMETRY_TTL_MS
                    val airFresh = (nowMs - mem.airFetchedAtMs) < AIR_EVALUATION_TTL_MS
                    if (osmFresh && airFresh && mem.baseline.hasSufficientData) {
                        return@withLock GreenZonesUiState.Ready(
                            zones = mem.zones,
                            cityBaseline = mem.baseline,
                            isFromOfflineCache = mem.baseline.isFromOfflineCache
                        )
                    }
                }
            }

            // 2. Check Room persistent cache for existing OSM geometry and offline snapshots
            val dbEntry = dao.getByKey(key) ?: findNearestCachedEntry(centerLat, centerLon)
            val dbOsmFresh = dbEntry != null && (nowMs - dbEntry.osmFetchedAtMs) < OSM_GEOMETRY_TTL_MS
            val dbAirFresh = dbEntry != null && (nowMs - dbEntry.airFetchedAtMs) < AIR_EVALUATION_TTL_MS

            if (!forceRefresh && dbEntry != null && dbOsmFresh && dbAirFresh) {
                val decoded = decodeCacheEntry(dbEntry, markOffline = false)
                if (decoded != null && decoded.baseline.hasSufficientData) {
                    memoryCache[key] = decoded
                    return@withLock GreenZonesUiState.Ready(
                        zones = decoded.zones,
                        cityBaseline = decoded.baseline,
                        isFromOfflineCache = false
                    )
                }
            }

            // 3. Reuse fresh OSM geometry if available, otherwise fetch Overpass for visible area only
            var osmFetchTime = dbEntry?.osmFetchedAtMs ?: nowMs
            var osmError: Throwable? = null
            var processedOsm: List<ProcessedUrbanGreenZone>? = if (!forceRefresh && dbEntry != null && dbOsmFresh) {
                decodeProcessedList(dbEntry.processedOsmJson)
            } else {
                null
            }

            if (processedOsm == null) {
                val bbox = buildCappedViewportBbox(centerLat, centerLon)
                val overpassRes = OverpassClient.fetchUrbanEnvironment(bbox)
                overpassRes.fold(
                    onSuccess = { rawOsm ->
                        processedOsm = GreenZoneGeometryProcessor.processOsmEnvironment(rawOsm)
                        osmFetchTime = nowMs
                    },
                    onFailure = { err ->
                        osmError = err
                    }
                )
            }

            // If OSM network failed, fall back cleanly to any stored in-memory or Room snapshot for offline operation
            if (processedOsm == null) {
                val memFallback = memoryCache[key]?.takeIf { it.baseline.hasSufficientData }
                val fallbackEntry = if (memFallback == null) dbEntry ?: findNearestCachedEntry(centerLat, centerLon) else null
                val fallback = memFallback?.let {
                    it.copy(
                        baseline = it.baseline.copy(isFromOfflineCache = true),
                        zones = it.zones.map { z -> markZoneOffline(z) }
                    )
                } ?: fallbackEntry?.let { decodeCacheEntry(it, markOffline = true) }

                return@withLock if (fallback != null && fallback.baseline.hasSufficientData) {
                    NetworkDiagnosticLogger.logInfo(
                        tag = "GreenZoneRepository",
                        stage = "cache_fallback",
                        url = "viewport:$key",
                        message = "OSM fetch failed; serving ${fallback.zones.size} cached Green Zones"
                    )
                    GreenZonesUiState.Ready(
                        zones = fallback.zones,
                        cityBaseline = fallback.baseline,
                        isFromOfflineCache = true,
                        statusNote = "Офлайн-режим: показаны кэшированные зоны"
                    )
                } else {
                    val userMessage = formatUserFriendlyLoadError(osmError)
                    NetworkDiagnosticLogger.logWarning(
                        tag = "GreenZoneRepository",
                        stage = "load_failed_no_cache",
                        url = "viewport:$key",
                        message = "No cache available after OSM error: ${osmError?.message}",
                        throwable = osmError
                    )
                    GreenZonesUiState.Error(message = userMessage)
                }
            }

            val urbanCandidates = processedOsm.orEmpty()

            // 4. Gather real ecological data (city grid + candidate zone centroids + Sensor.Community)
            val airGrid = collectRealAirGrid(
                centerLat = centerLat,
                centerLon = centerLon,
                candidates = urbanCandidates,
                knownAirGrid = knownAirGrid
            )
            val freshRefAir = referenceAirData ?: ApiClient.fetchRealAirQuality(centerLat, centerLon).getOrNull()
            val stations = freshRefAir?.allNearbyStations
                ?: ApiClient.fetchNearbyPhysicalStations(centerLat, centerLon, radiusKm = 20)

            val cityBaseline = GreenZoneEvaluator.computeCityAirBaseline(
                gridSamples = airGrid,
                stations = stations,
                referenceAirData = freshRefAir,
                nowEpochMs = nowMs,
                isOfflineCache = false
            )

            // Strictly disallow confirming zones if ecological data are missing/unavailable
            if (!cityBaseline.hasSufficientData) {
                val memFallback = memoryCache[key]?.takeIf { it.baseline.hasSufficientData }
                val fallbackEntry = if (memFallback == null) dbEntry ?: findNearestCachedEntry(centerLat, centerLon) else null
                val fallback = memFallback?.let {
                    it.copy(
                        baseline = it.baseline.copy(isFromOfflineCache = true),
                        zones = it.zones.map { z -> markZoneOffline(z) }
                    )
                } ?: fallbackEntry?.let { decodeCacheEntry(it, markOffline = true) }
                return@withLock if (fallback != null && fallback.baseline.hasSufficientData) {
                    GreenZonesUiState.Ready(
                        zones = fallback.zones,
                        cityBaseline = fallback.baseline,
                        isFromOfflineCache = true,
                        statusNote = "Нет свежей телеметрии — показан сохранённый кэш"
                    )
                } else {
                    GreenZonesUiState.InsufficientData(
                        reason = "Недостаточно достоверных данных о качестве воздуха для подтверждения зелёных зон",
                        cachedZonesFallback = emptyList(),
                        cityBaseline = cityBaseline
                    )
                }
            }

            // 5. Evaluate urban green zones against real city pollution average
            val evaluatedZones = GreenZoneEvaluator.evaluateGreenZones(
                candidates = urbanCandidates,
                baseline = cityBaseline,
                gridSamples = airGrid,
                stations = stations,
                referenceAirData = freshRefAir,
                weather = weather
            )

            // Persist into Room & LRU memory cache
            val cacheRecord = CachedViewportMemory(
                zones = evaluatedZones,
                processedOsm = urbanCandidates,
                baseline = cityBaseline,
                osmFetchedAtMs = osmFetchTime,
                airFetchedAtMs = nowMs
            )
            if (memoryCache.size >= 16) {
                memoryCache.keys.firstOrNull()?.let { memoryCache.remove(it) }
            }
            memoryCache[key] = cacheRecord

            try {
                dao.upsertCache(
                    GreenZoneCacheEntity(
                        viewportKey = key,
                        centerLat = centerLat,
                        centerLon = centerLon,
                        processedOsmJson = processedListAdapter.toJson(urbanCandidates),
                        zonesJson = greenZoneListAdapter.toJson(evaluatedZones),
                        cityBaselineJson = baselineAdapter.toJson(cityBaseline),
                        osmFetchedAtMs = osmFetchTime,
                        airFetchedAtMs = nowMs
                    )
                )
            } catch (e: Exception) {
                if (e is CancellationException) throw e
            }

            GreenZonesUiState.Ready(
                zones = evaluatedZones,
                cityBaseline = cityBaseline,
                isFromOfflineCache = false
            )
        }
    }

    private suspend fun collectRealAirGrid(
        centerLat: Double,
        centerLon: Double,
        candidates: List<ProcessedUrbanGreenZone>,
        knownAirGrid: List<AirGridSample>
    ): List<AirGridSample> {
        val candidateSamples = candidates
            .filter { it.isInsideUrbanEnvironment && !it.isExcludedIndustrial }
            .take(5)
            .map { it.center.latitude to it.center.longitude }

        val districtOffsets = listOf(
            centerLat to centerLon,
            (centerLat + 0.05) to centerLon,
            (centerLat - 0.05) to centerLon,
            centerLat to (centerLon + 0.07),
            centerLat to (centerLon - 0.07)
        )
        val combinedCoords = (districtOffsets + candidateSamples)
            .distinctBy { String.format(Locale.US, "%.3f_%.3f", it.first, it.second) }

        val freshLocalCams = knownAirGrid.filter { sample ->
            sample.origin == AirDataOrigin.MODELLED_CAMS &&
                !sample.isStale &&
                (sample.europeanAqi != null || sample.pm25 != null) &&
                GreenZoneGeometryProcessor.haversineMeters(
                    centerLat,
                    centerLon,
                    sample.latitude,
                    sample.longitude
                ) <= OFFLINE_CACHE_MATCH_RADIUS_METERS
        }

        val coordsToFetch = if (freshLocalCams.size >= 3) {
            combinedCoords.filter { (qLat, qLon) ->
                freshLocalCams.none { known ->
                    GreenZoneGeometryProcessor.haversineMeters(
                        qLat,
                        qLon,
                        known.latitude,
                        known.longitude
                    ) <= 2500.0
                }
            }
        } else {
            combinedCoords
        }

        if (coordsToFetch.isEmpty()) {
            return knownAirGrid
        }

        val batchResult = ApiClient.fetchAirQualityBatch(coordsToFetch)
        val fetchedCams = batchResult.getOrElse { emptyList() }
        return if (fetchedCams.isNotEmpty()) {
            (fetchedCams + freshLocalCams + knownAirGrid.filter { it.origin != AirDataOrigin.MODELLED_CAMS })
                .distinctBy {
                    String.format(
                        Locale.US,
                        "%s_%.3f_%.3f",
                        it.origin.name,
                        it.latitude,
                        it.longitude
                    )
                }
        } else {
            knownAirGrid
        }
    }

    private suspend fun findNearestCachedEntry(lat: Double, lon: Double): GreenZoneCacheEntity? {
        val allMeta = dao.getAllCacheMeta()
        if (allMeta.isEmpty()) return null
        val bestMeta = allMeta
            .map { meta ->
                meta to GreenZoneGeometryProcessor.haversineMeters(lat, lon, meta.centerLat, meta.centerLon)
            }
            .filter { it.second <= OFFLINE_CACHE_MATCH_RADIUS_METERS }
            .minByOrNull { it.second }
            ?.first ?: return null
        return dao.getByKey(bestMeta.viewportKey)
    }

    private fun decodeProcessedList(json: String): List<ProcessedUrbanGreenZone>? = try {
        processedListAdapter.fromJson(json)
    } catch (_: Exception) {
        null
    }

    private fun decodeCacheEntry(entry: GreenZoneCacheEntity, markOffline: Boolean): CachedViewportMemory? {
        return try {
            val zones = greenZoneListAdapter.fromJson(entry.zonesJson) ?: return null
            val processed = processedListAdapter.fromJson(entry.processedOsmJson) ?: emptyList()
            val rawBaseline = baselineAdapter.fromJson(entry.cityBaselineJson) ?: return null

            val baseline = if (markOffline) {
                rawBaseline.copy(isFromOfflineCache = true)
            } else {
                rawBaseline
            }
            val finalZones = if (markOffline) {
                zones.map { z -> markZoneOffline(z) }
            } else {
                zones
            }

            CachedViewportMemory(
                zones = finalZones,
                processedOsm = processed,
                baseline = baseline,
                osmFetchedAtMs = entry.osmFetchedAtMs,
                airFetchedAtMs = entry.airFetchedAtMs
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun markZoneOffline(z: GreenZone): GreenZone {
        val updatedDesc = if (z.airMetrics.sourceDescription.contains("Офлайн")) {
            z.airMetrics.sourceDescription
        } else {
            "${z.airMetrics.sourceDescription} • Офлайн-кэш"
        }
        return z.copy(
            airMetrics = z.airMetrics.copy(
                reliability = DataReliability.STALE_OR_OFFLINE,
                sourceDescription = updatedDesc
            )
        )
    }

    private fun formatUserFriendlyLoadError(err: Throwable?): String = when (err) {
        is NonJsonResponseException,
        is StrictJsonParseException -> "Сервер карт временно вернул некорректный ответ. Нажмите, чтобы повторить."
        else -> "Не удалось загрузить границы зелёных зон. Проверьте интернет и нажмите, чтобы повторить."
    }

    companion object {
        private const val VIEWPORT_CELL_DEG = 0.032
        private const val VIEWPORT_CELL_LON_DEG = 0.050
        private const val BBOX_HALF_LAT_DEG = 0.018 // ~2.0 km half height (faster Overpass query & fewer 502/504 timeouts)
        private const val BBOX_HALF_LON_DEG = 0.030 // ~1.9 km half width at Kazan latitude
        private const val MIN_PAN_RELOAD_METERS = 1200.0
        private const val MIN_GREEN_ZONE_ZOOM = 11.5
        private const val OFFLINE_CACHE_MATCH_RADIUS_METERS = 8500.0

        private const val OSM_GEOMETRY_TTL_MS = 24 * 60 * 60 * 1000L
        private const val AIR_EVALUATION_TTL_MS = 15 * 60 * 1000L
    }
}
