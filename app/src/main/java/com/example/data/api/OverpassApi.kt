package com.example.data.api

import com.example.data.local.SharedMoshi
import com.example.data.model.GeoBoundingBox
import com.example.data.model.GreenZonePolygon
import com.example.data.model.GreenZoneType
import com.example.data.model.LatLonPoint
import com.example.domain.GreenZoneGeometryProcessor
import com.example.domain.OsmUrbanEnvironmentData
import com.example.domain.RawOsmGreenCandidate
import com.example.domain.RawOsmRoad
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.POST
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class OverpassResponse(
    @Json(name = "version") val version: Double? = null,
    @Json(name = "remark") val remark: String? = null,
    @Json(name = "elements") val elements: List<OverpassElement?>? = null
)

@JsonClass(generateAdapter = true)
data class OverpassElement(
    @Json(name = "type") val type: String? = null,
    @Json(name = "id") val id: Long? = null,
    @Json(name = "lat") val lat: Double? = null,
    @Json(name = "lon") val lon: Double? = null,
    @Json(name = "center") val center: OverpassLatLon? = null,
    @Json(name = "geometry") val geometry: List<OverpassLatLon?>? = null,
    @Json(name = "members") val members: List<OverpassMember?>? = null,
    @Json(name = "tags") val tags: Map<String, String>? = null
)

@JsonClass(generateAdapter = true)
data class OverpassLatLon(
    @Json(name = "lat") val lat: Double? = null,
    @Json(name = "lon") val lon: Double? = null
)

@JsonClass(generateAdapter = true)
data class OverpassMember(
    @Json(name = "type") val type: String? = null,
    @Json(name = "ref") val ref: Long? = null,
    @Json(name = "role") val role: String? = null,
    @Json(name = "geometry") val geometry: List<OverpassLatLon?>? = null
)

interface OverpassService {
    @FormUrlEncoded
    @POST("api/interpreter")
    suspend fun query(@Field("data") data: String): Response<ResponseBody>
}

object OverpassClient {
    private const val TAG = "GreenZonesOverpass"

    private const val DEFAULT_RETRY_BACKOFF_MS = 1200L
    private const val DEFAULT_HOST_COOLDOWN_MS = 1800L

    private val DEFAULT_ENDPOINTS = listOf(
        "https://maps.mail.ru/osm/tools/overpass/",
        "https://overpass-api.de/",
        "https://lz4.overpass-api.de/"
    )

    private val overpassResponseAdapter = SharedMoshi.instance.adapter(OverpassResponse::class.java)

    private val httpClient: OkHttpClient = SharedNetworkClient.httpClient(
        connectTimeoutSec = 8L,
        readTimeoutSec = 16L,
        writeTimeoutSec = 10L,
        userAgent = "RoadGuide-Android/1.0 (Kazan GreenZones Overpass)",
        enableDiskCache = false
    )

    private data class EndpointBinding(
        val baseUrl: String,
        val service: OverpassService
    )

    @Volatile
    private var endpoints: List<EndpointBinding> = DEFAULT_ENDPOINTS.map { EndpointBinding(it, buildService(it)) }

    @Volatile
    private var retryBackoffBaseMs: Long = DEFAULT_RETRY_BACKOFF_MS

    @Volatile
    private var minHostIntervalMs: Long = DEFAULT_HOST_COOLDOWN_MS

    private val lastHostRequestMs = ConcurrentHashMap<String, Long>()

    private fun buildService(baseUrl: String): OverpassService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(httpClient)
        .build()
        .create(OverpassService::class.java)

    internal fun overrideBaseUrlsForTesting(primaryUrl: String?, fallbackUrl: String? = primaryUrl) {
        val urls = listOfNotNull(primaryUrl, fallbackUrl)
        if (urls.isNotEmpty()) {
            endpoints = urls.map { EndpointBinding(it, buildService(it)) }
            retryBackoffBaseMs = 0L
            minHostIntervalMs = 0L
            lastHostRequestMs.clear()
        }
    }

    internal fun overrideEndpointsForTesting(urls: List<String>) {
        if (urls.isNotEmpty()) {
            endpoints = urls.map { EndpointBinding(it, buildService(it)) }
            retryBackoffBaseMs = 0L
            minHostIntervalMs = 0L
            lastHostRequestMs.clear()
        }
    }

    internal fun setRetryDelaysForTesting(backoffBaseMs: Long, hostCooldownMs: Long = 0L) {
        retryBackoffBaseMs = backoffBaseMs.coerceAtLeast(0L)
        minHostIntervalMs = hostCooldownMs.coerceAtLeast(0L)
    }

    internal fun resetTestOverrides() {
        endpoints = DEFAULT_ENDPOINTS.map { EndpointBinding(it, buildService(it)) }
        retryBackoffBaseMs = DEFAULT_RETRY_BACKOFF_MS
        minHostIntervalMs = DEFAULT_HOST_COOLDOWN_MS
        lastHostRequestMs.clear()
    }

    /**
     * Builds a compact Overpass QL query strictly bounded to the visible viewport box (~2 km half-span)
     * fetching parks, urban greenery, roads, footways, waterbodies, industrial areas, and urban landuse/buildings.
     * Uses bbox clipping on `out geom($b)` and a capped building center count to avoid overloading public Overpass workers.
     */
    fun buildViewportOverpassQuery(bbox: GeoBoundingBox): String {
        val b = String.format(
            Locale.US,
            "%.5f,%.5f,%.5f,%.5f",
            bbox.south,
            bbox.west,
            bbox.north,
            bbox.east
        )
        return """
            [out:json][timeout:12];
            (
              wr["leisure"~"^(park|garden|nature_reserve|recreation_ground)$"]($b);
              wr["landuse"~"^(forest|grass|recreation_ground|village_green|industrial)$"]($b);
              wr["natural"~"^(wood|water)$"]($b);
              wr["waterway"~"^(riverbank|river|canal)$"]($b);
              way["highway"~"^(motorway|trunk|primary|secondary|tertiary|residential|unclassified|pedestrian|footway)$"]($b);
              way["landuse"~"^(residential|commercial|retail|education|institutional)$"]($b);
            );
            out geom($b);
            way["building"]($b);
            out center qt 80;
        """.trimIndent()
    }

    private fun isRetryableCapacityFailure(err: Throwable?): Boolean = when (err) {
        is ApiHttpStatusException -> err.statusCode in setOf(429, 500, 502, 503, 504)
        is SocketTimeoutException -> true
        is IOException -> err.message?.contains("timed out", ignoreCase = true) == true
        else -> false
    }

    private fun clusterKeyFor(baseUrl: String): String {
        val lower = baseUrl.lowercase(Locale.US)
        return when {
            lower.contains("overpass-api.de") -> "overpass-api.de"
            lower.contains("maps.mail.ru") -> "maps.mail.ru"
            else -> lower
        }
    }

    suspend fun fetchUrbanEnvironment(bbox: GeoBoundingBox): Result<OsmUrbanEnvironmentData> =
        withContext(Dispatchers.IO) {
            val query = buildViewportOverpassQuery(bbox)
            val bboxLabel = String.format(
                Locale.US,
                "bbox=%.4f,%.4f,%.4f,%.4f",
                bbox.south,
                bbox.west,
                bbox.north,
                bbox.east
            )
            var lastError: Throwable? = null
            val activeEndpoints = endpoints
            var prevCluster: String? = null

            for ((idx, binding) in activeEndpoints.withIndex()) {
                val clusterKey = clusterKeyFor(binding.baseUrl)
                val targetUrl = "${binding.baseUrl.trimEnd('/')}/api/interpreter?$bboxLabel"

                // Respect polite per-host cooldown and apply bounded exponential backoff when retrying capacity errors
                val cooldownWaitMs = if (minHostIntervalMs > 0L) {
                    val lastTs = lastHostRequestMs[clusterKey] ?: 0L
                    (minHostIntervalMs - (System.currentTimeMillis() - lastTs)).coerceAtLeast(0L)
                } else {
                    0L
                }
                val sameClusterBackoffMs = if (idx > 0 && retryBackoffBaseMs > 0L &&
                    clusterKey == prevCluster && isRetryableCapacityFailure(lastError)
                ) {
                    retryBackoffBaseMs * (1L shl (idx - 1).coerceAtMost(2))
                } else {
                    0L
                }
                val totalDelayMs = maxOf(cooldownWaitMs, sameClusterBackoffMs)
                if (totalDelayMs > 0L) {
                    delay(totalDelayMs)
                }

                prevCluster = clusterKey
                lastHostRequestMs[clusterKey] = System.currentTimeMillis()

                NetworkDiagnosticLogger.logInfo(
                    tag = TAG,
                    stage = "http_request",
                    url = targetUrl,
                    message = "Querying Overpass mirror ${idx + 1}/${activeEndpoints.size}"
                )

                val parsedResp = try {
                    val rawHttpResp = binding.service.query(query)
                    val decoded = StrictJsonResponseValidator.parseStrictResponse(
                        tag = TAG,
                        requestUrlHint = targetUrl,
                        response = rawHttpResp,
                        allowedStartChars = setOf('{')
                    ) { json ->
                        overpassResponseAdapter.fromJson(json)
                    }

                    val remark = decoded.remark
                    if (!remark.isNullOrBlank() &&
                        (remark.contains("error", ignoreCase = true) ||
                            remark.contains("timed out", ignoreCase = true) ||
                            remark.contains("runtime", ignoreCase = true)) &&
                        decoded.elements.isNullOrEmpty()
                    ) {
                        val remarkEx = IOException("Overpass API remark error: $remark")
                        NetworkDiagnosticLogger.logWarning(
                            tag = TAG,
                            stage = "overpass_remark",
                            url = targetUrl,
                            httpStatus = rawHttpResp.code(),
                            contentType = rawHttpResp.headers()["Content-Type"],
                            bodyPreview = remark,
                            message = "Overpass returned error remark with empty elements",
                            throwable = remarkEx
                        )
                        throw remarkEx
                    }

                    decoded
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    lastError = e
                    NetworkDiagnosticLogger.logWarning(
                        tag = TAG,
                        stage = "endpoint_failed",
                        url = targetUrl,
                        message = "Overpass mirror ${idx + 1} unavailable (${e.javaClass.simpleName}): ${e.message}",
                        throwable = e
                    )
                    null
                } finally {
                    lastHostRequestMs[clusterKey] = System.currentTimeMillis()
                }

                if (parsedResp != null) {
                    return@withContext try {
                        val parsedEnv = parseOverpassResponse(parsedResp)
                        NetworkDiagnosticLogger.logInfo(
                            tag = TAG,
                            stage = "polygon_mapping",
                            url = targetUrl,
                            message = "Parsed ${parsedResp.elements.orEmpty().size} OSM elements -> ${parsedEnv.greenCandidates.size} green candidates, ${parsedEnv.roads.size} roads, ${parsedEnv.waterPolygons.size} water polygons"
                        )
                        Result.success(parsedEnv)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        NetworkDiagnosticLogger.logWarning(
                            tag = TAG,
                            stage = "polygon_mapping",
                            url = targetUrl,
                            message = "Failed mapping Overpass elements to polygons: ${e.message}",
                            throwable = e
                        )
                        Result.failure(e)
                    }
                }
            }

            Result.failure(lastError ?: IOException("Overpass API unavailable across ${activeEndpoints.size} mirrors"))
        }

    internal fun parseOverpassResponse(resp: OverpassResponse): OsmUrbanEnvironmentData {
        val candidates = mutableListOf<RawOsmGreenCandidate>()
        val roads = mutableListOf<RawOsmRoad>()
        val footways = mutableListOf<List<LatLonPoint>>()
        val waterPolys = mutableListOf<GreenZonePolygon>()
        val waterLines = mutableListOf<List<LatLonPoint>>()
        val industrialPolys = mutableListOf<GreenZonePolygon>()
        val urbanLandusePolys = mutableListOf<GreenZonePolygon>()
        val buildingCenters = mutableListOf<LatLonPoint>()

        for (el in resp.elements.orEmpty()) {
            if (el == null) continue
            val tags = el.tags.orEmpty()
            val osmId = "${el.type ?: "el"}_${el.id ?: 0L}"

            if (tags.containsKey("building")) {
                val cLat = el.center?.lat ?: el.lat
                val cLon = el.center?.lon ?: el.lon
                if (cLat != null && cLon != null && cLat.isFinite() && cLon.isFinite()) {
                    buildingCenters.add(LatLonPoint(cLat, cLon))
                }
                continue
            }

            val highway = tags["highway"]
            if (highway != null && el.type == "way") {
                val pts = el.geometry.orEmpty().mapNotNull { g ->
                    val lat = g?.lat
                    val lon = g?.lon
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                        LatLonPoint(lat, lon)
                    } else {
                        null
                    }
                }
                if (pts.size >= 2) {
                    if (highway in setOf("footway", "path", "pedestrian", "cycleway")) {
                        footways.add(pts)
                    } else {
                        roads.add(RawOsmRoad(osmId = osmId, highway = highway, name = tags["name"], points = pts))
                    }
                }
                continue
            }

            val polygons = extractPolygons(el)
            val lines = if (polygons.isEmpty()) extractLines(el) else emptyList()

            val leisure = tags["leisure"]
            val landuse = tags["landuse"]
            val natural = tags["natural"]
            val waterway = tags["waterway"]

            when {
                waterway in setOf("river", "canal") -> {
                    lines.forEach { waterLines.add(it) }
                    polygons.forEach { waterPolys.add(it) }
                }
                natural == "water" || waterway == "riverbank" -> {
                    waterPolys.addAll(polygons)
                }
                landuse == "industrial" -> {
                    industrialPolys.addAll(polygons)
                }
                landuse in setOf("residential", "commercial", "retail", "education", "institutional") -> {
                    urbanLandusePolys.addAll(polygons)
                }
                leisure in setOf("park", "garden", "nature_reserve", "recreation_ground") ||
                    landuse in setOf("forest", "grass", "recreation_ground", "village_green") ||
                    natural == "wood" -> {
                    if (polygons.isNotEmpty()) {
                        val zoneType = classifyZoneType(tags)
                        val summaryTags = listOfNotNull(
                            leisure?.let { "leisure=$it" },
                            landuse?.let { "landuse=$it" },
                            natural?.let { "natural=$it" }
                        ).joinToString(", ")
                        candidates.add(
                            RawOsmGreenCandidate(
                                osmId = osmId,
                                name = tags["name:ru"] ?: tags["name"],
                                type = zoneType,
                                polygons = polygons,
                                osmTagsSummary = summaryTags
                            )
                        )
                    }
                }
            }
        }

        return OsmUrbanEnvironmentData(
            greenCandidates = candidates,
            roads = roads,
            footways = footways,
            waterPolygons = waterPolys,
            waterLines = waterLines,
            industrialPolygons = industrialPolys,
            urbanLandusePolygons = urbanLandusePolys,
            urbanBuildingPoints = buildingCenters
        )
    }

    private fun extractPolygons(el: OverpassElement): List<GreenZonePolygon> {
        if (el.type == "way") {
            val raw = el.geometry.orEmpty().mapNotNull { g ->
                val lat = g?.lat
                val lon = g?.lon
                if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                    LatLonPoint(lat, lon)
                } else {
                    null
                }
            }
            val closed = GreenZoneGeometryProcessor.ensureClosedRing(raw)
            return if (closed.isNotEmpty()) listOf(GreenZonePolygon(closed)) else emptyList()
        }

        if (el.type == "relation") {
            val members = el.members.orEmpty().filterNotNull()
            val outerSegs = mutableListOf<List<LatLonPoint>>()
            val innerSegs = mutableListOf<List<LatLonPoint>>()
            for (m in members) {
                val pts = m.geometry.orEmpty().mapNotNull { g ->
                    val lat = g?.lat
                    val lon = g?.lon
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                        LatLonPoint(lat, lon)
                    } else {
                        null
                    }
                }
                if (pts.size < 2) continue
                if (m.role == "inner") innerSegs.add(pts) else outerSegs.add(pts)
            }
            val outerRings = GreenZoneGeometryProcessor.stitchWaySegments(outerSegs)
            val innerRings = GreenZoneGeometryProcessor.stitchWaySegments(innerSegs)
            return outerRings.map { outer ->
                val matchedHoles = innerRings.filter { hole ->
                    val hc = GreenZoneGeometryProcessor.polygonCentroid(hole)
                    GreenZoneGeometryProcessor.pointInRing(hc.latitude, hc.longitude, outer)
                }
                GreenZonePolygon(outerRing = outer, innerRings = matchedHoles)
            }
        }
        return emptyList()
    }

    private fun extractLines(el: OverpassElement): List<List<LatLonPoint>> {
        if (el.type == "way") {
            val raw = el.geometry.orEmpty().mapNotNull { g ->
                val lat = g?.lat
                val lon = g?.lon
                if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                    LatLonPoint(lat, lon)
                } else {
                    null
                }
            }
            return if (raw.size >= 2) listOf(raw) else emptyList()
        }
        if (el.type == "relation") {
            return el.members.orEmpty().filterNotNull().mapNotNull { m ->
                val pts = m.geometry.orEmpty().mapNotNull { g ->
                    val lat = g?.lat
                    val lon = g?.lon
                    if (lat != null && lon != null && lat.isFinite() && lon.isFinite()) {
                        LatLonPoint(lat, lon)
                    } else {
                        null
                    }
                }
                if (pts.size >= 2) pts else null
            }
        }
        return emptyList()
    }

    private fun classifyZoneType(tags: Map<String, String>): GreenZoneType {
        val leisure = tags["leisure"]
        val landuse = tags["landuse"]
        val natural = tags["natural"]
        val name = (tags["name:ru"] ?: tags["name"]).orEmpty().lowercase()

        return when {
            name.contains("набереж") || name.contains("embankment") -> GreenZoneType.WATERFRONT_EMBANKMENT
            leisure == "garden" || name.contains("сквер") || name.contains("сад") -> GreenZoneType.SQUARE_GARDEN
            landuse == "forest" || natural == "wood" || name.contains("лесопарк") || name.contains("роща") -> GreenZoneType.URBAN_FOREST
            leisure == "park" || leisure == "nature_reserve" || leisure == "recreation_ground" -> GreenZoneType.PARK
            else -> GreenZoneType.MIXED_GREEN_AREA
        }
    }
}
