package com.example.data.api

import com.example.data.local.SharedMoshi
import com.example.data.model.ActivityType
import com.example.data.model.AirQualityData
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.ExposureCategory
import com.example.data.model.NavigationStep
import com.example.data.model.RoutePoint
import com.example.data.model.WeatherData
import com.example.domain.AppLanguage
import com.example.domain.EnvironmentalEngine
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

enum class RouteTravelMode(
    val osrmProfile: String,
    val osrmVehicle: String,
    val activityType: ActivityType
) {
    WALK("routed-foot", "foot", ActivityType.WALK),
    BIKE("routed-bike", "bike", ActivityType.RUN),
    CAR("routed-car", "driving", ActivityType.CAR)
}

data class GeocodedPlace(
    val name: String,
    val subtitle: String,
    val latitude: Double,
    val longitude: Double,
    val isCurrentLocation: Boolean = false
)

// ==================== NOMINATIM DTOs ====================

@JsonClass(generateAdapter = true)
data class NominatimAddress(
    @Json(name = "road") val road: String? = null,
    @Json(name = "house_number") val houseNumber: String? = null,
    @Json(name = "suburb") val suburb: String? = null,
    @Json(name = "city_district") val cityDistrict: String? = null,
    @Json(name = "city") val city: String? = null,
    @Json(name = "town") val town: String? = null,
    @Json(name = "village") val village: String? = null,
    @Json(name = "state") val state: String? = null,
    @Json(name = "amenity") val amenity: String? = null,
    @Json(name = "tourism") val tourism: String? = null,
    @Json(name = "leisure") val leisure: String? = null
)

@JsonClass(generateAdapter = true)
data class NominatimPlaceDto(
    @Json(name = "place_id") val placeId: Long? = null,
    @Json(name = "lat") val lat: String? = null,
    @Json(name = "lon") val lon: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "display_name") val displayName: String? = null,
    @Json(name = "address") val address: NominatimAddress? = null
)

// ==================== PHOTON DTOs ====================

@JsonClass(generateAdapter = true)
data class PhotonResponse(
    @Json(name = "features") val features: List<PhotonFeature>? = null
)

@JsonClass(generateAdapter = true)
data class PhotonFeature(
    @Json(name = "geometry") val geometry: PhotonGeometry? = null,
    @Json(name = "properties") val properties: PhotonProperties? = null
)

@JsonClass(generateAdapter = true)
data class PhotonGeometry(
    @Json(name = "coordinates") val coordinates: List<Double>? = null
)

@JsonClass(generateAdapter = true)
data class PhotonProperties(
    @Json(name = "name") val name: String? = null,
    @Json(name = "street") val street: String? = null,
    @Json(name = "housenumber") val housenumber: String? = null,
    @Json(name = "district") val district: String? = null,
    @Json(name = "city") val city: String? = null,
    @Json(name = "state") val state: String? = null,
    @Json(name = "country") val country: String? = null
)

// ==================== OSRM DTOs ====================

@JsonClass(generateAdapter = true)
data class OsrmRouteResponse(
    @Json(name = "code") val code: String? = null,
    @Json(name = "message") val message: String? = null,
    @Json(name = "routes") val routes: List<OsrmRouteDto>? = null
)

@JsonClass(generateAdapter = true)
data class OsrmRouteDto(
    @Json(name = "distance") val distance: Double? = null,
    @Json(name = "duration") val duration: Double? = null,
    @Json(name = "geometry") val geometry: OsrmGeometryDto? = null,
    @Json(name = "legs") val legs: List<OsrmLegDto>? = null
)

@JsonClass(generateAdapter = true)
data class OsrmGeometryDto(
    @Json(name = "type") val type: String? = null,
    @Json(name = "coordinates") val coordinates: List<List<Double>>? = null
)

@JsonClass(generateAdapter = true)
data class OsrmLegDto(
    @Json(name = "distance") val distance: Double? = null,
    @Json(name = "duration") val duration: Double? = null,
    @Json(name = "summary") val summary: String? = null,
    @Json(name = "steps") val steps: List<OsrmStepDto>? = null
)

@JsonClass(generateAdapter = true)
data class OsrmStepDto(
    @Json(name = "distance") val distance: Double? = null,
    @Json(name = "duration") val duration: Double? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "maneuver") val maneuver: OsrmManeuverDto? = null
)

@JsonClass(generateAdapter = true)
data class OsrmManeuverDto(
    @Json(name = "type") val type: String? = null,
    @Json(name = "modifier") val modifier: String? = null,
    @Json(name = "location") val location: List<Double>? = null
)

// ==================== RETROFIT INTERFACES ====================

interface NominatimService {
    @GET("search")
    suspend fun search(
        @Query("q") query: String,
        @Query("format") format: String = "jsonv2",
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("limit") limit: Int = 8,
        @Query("viewbox") viewbox: String = "48.80,55.98,49.42,55.62",
        @Query("bounded") bounded: Int = 0,
        @Query("countrycodes") countryCodes: String = "ru",
        @Query("accept-language") acceptLanguage: String = "ru,en"
    ): List<NominatimPlaceDto>

    @GET("reverse")
    suspend fun reverse(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double,
        @Query("format") format: String = "jsonv2",
        @Query("zoom") zoom: Int = 18,
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("accept-language") acceptLanguage: String = "ru,en"
    ): NominatimPlaceDto
}

interface PhotonService {
    @GET("api")
    suspend fun search(
        @Query("q") query: String,
        @Query("lat") lat: Double = 55.796127,
        @Query("lon") lon: Double = 49.106405,
        @Query("limit") limit: Int = 8,
        @Query("lang") lang: String = "default"
    ): PhotonResponse

    @GET("reverse")
    suspend fun reverse(
        @Query("lat") lat: Double,
        @Query("lon") lon: Double
    ): PhotonResponse
}

interface OsrmRoutingService {
    @GET("{profile}/route/v1/{vehicle}/{coordinates}")
    suspend fun getRoute(
        @Path("profile") profile: String,
        @Path("vehicle") vehicle: String,
        @Path("coordinates", encoded = true) coordinates: String,
        @Query("overview") overview: String = "full",
        @Query("geometries") geometries: String = "geojson",
        @Query("steps") steps: Boolean = true,
        @Query("alternatives") alternatives: Boolean = true
    ): OsrmRouteResponse
}

interface FallbackOsrmService {
    @GET("route/v1/driving/{coordinates}")
    suspend fun getDrivingRoute(
        @Path("coordinates", encoded = true) coordinates: String,
        @Query("overview") overview: String = "full",
        @Query("geometries") geometries: String = "geojson",
        @Query("steps") steps: Boolean = true,
        @Query("alternatives") alternatives: Boolean = true
    ): OsrmRouteResponse
}

// ==================== CLIENT & PARSER ====================

object RoutingAndGeocodingClient {

    private val moshi get() = SharedMoshi.instance

    private val httpClient: OkHttpClient = SharedNetworkClient.httpClient(
        connectTimeoutSec = 12L,
        readTimeoutSec = 15L,
        userAgent = "RoadGuide-Android/1.0 (Kazan OpenStreetMap Routing)"
    )

    private var nominatimService: NominatimService = buildNominatim("https://nominatim.openstreetmap.org/")
    private var photonService: PhotonService = buildPhoton("https://photon.komoot.io/")
    private var osrmService: OsrmRoutingService = buildOsrm("https://routing.openstreetmap.de/")
    private var fallbackOsrmService: FallbackOsrmService = buildFallbackOsrm("https://router.project-osrm.org/")

    private fun buildNominatim(baseUrl: String): NominatimService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(NominatimService::class.java)

    private fun buildPhoton(baseUrl: String): PhotonService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(PhotonService::class.java)

    private fun buildOsrm(baseUrl: String): OsrmRoutingService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(OsrmRoutingService::class.java)

    private fun buildFallbackOsrm(baseUrl: String): FallbackOsrmService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(httpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(FallbackOsrmService::class.java)

    /**
     * Test hook for pointing HTTP services at a local MockWebServer in JVM unit tests.
     */
    internal fun overrideBaseUrlsForTesting(
        nominatimBaseUrl: String? = null,
        photonBaseUrl: String? = null,
        osrmBaseUrl: String? = null,
        fallbackOsrmBaseUrl: String? = null
    ) {
        nominatimBaseUrl?.let { nominatimService = buildNominatim(it) }
        photonBaseUrl?.let { photonService = buildPhoton(it) }
        osrmBaseUrl?.let { osrmService = buildOsrm(it) }
        fallbackOsrmBaseUrl?.let { fallbackOsrmService = buildFallbackOsrm(it) }
    }

    /**
     * Searches OpenStreetMap places via Nominatim (biased to Kazan), falling back to Photon if needed.
     * Never invents fake addresses or coordinates.
     */
    suspend fun searchPlaces(
        query: String,
        biasLat: Double = 55.796127,
        biasLon: Double = 49.106405,
        language: AppLanguage = AppLanguage.RUSSIAN
    ): Result<List<GeocodedPlace>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext Result.success(emptyList())

        val langHeader = when (language) {
            AppLanguage.RUSSIAN -> "ru,en"
            AppLanguage.GERMAN -> "de,ru,en"
            AppLanguage.FRENCH -> "fr,ru,en"
            AppLanguage.SPANISH -> "es,ru,en"
            AppLanguage.ENGLISH -> "en,ru"
        }

        val deltaLon = 0.35
        val deltaLat = 0.22
        val viewbox = String.format(
            Locale.US,
            "%.4f,%.4f,%.4f,%.4f",
            biasLon - deltaLon,
            biasLat + deltaLat,
            biasLon + deltaLon,
            biasLat - deltaLat
        )

        var lastError: Throwable? = null

        // 1. Primary: Nominatim
        try {
            val dtos = nominatimService.search(
                query = trimmed,
                viewbox = viewbox,
                acceptLanguage = langHeader
            )
            val parsed = dtos.mapNotNull { parseNominatimDto(it) }
            if (parsed.isNotEmpty()) {
                return@withContext Result.success(parsed)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            lastError = e
        }

        // 2. Fallback: Photon Komoot
        try {
            val photonResp = photonService.search(
                query = trimmed,
                lat = biasLat,
                lon = biasLon
            )
            val parsed = parsePhotonResponse(photonResp)
            return@withContext Result.success(parsed)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            lastError = e
        }

        Result.failure(lastError ?: Exception("Geocoding service unavailable"))
    }

    /**
     * Reverse geocodes coordinates tapped on the map into a human-readable street/place label.
     */
    suspend fun reverseGeocode(
        lat: Double,
        lon: Double,
        language: AppLanguage = AppLanguage.RUSSIAN
    ): Result<GeocodedPlace> = withContext(Dispatchers.IO) {
        val langHeader = if (language == AppLanguage.RUSSIAN) "ru,en" else "en,ru"
        var lastError: Throwable? = null

        try {
            val dto = nominatimService.reverse(
                lat = lat,
                lon = lon,
                acceptLanguage = langHeader
            )
            val parsed = parseNominatimDto(dto)
            if (parsed != null) return@withContext Result.success(parsed)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            lastError = e
        }

        try {
            val photonResp = photonService.reverse(lat = lat, lon = lon)
            val first = parsePhotonResponse(photonResp).firstOrNull()
            if (first != null) return@withContext Result.success(first)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            lastError = e
        }

        if (lastError != null) {
            Result.failure(lastError)
        } else {
            Result.success(
                GeocodedPlace(
                    name = String.format(Locale.US, "%.5f, %.5f", lat, lon),
                    subtitle = "OSM Point",
                    latitude = lat,
                    longitude = lon
                )
            )
        }
    }

    /**
     * Queries real road-network routes from FOSSGIS OSRM (routed-foot, routed-bike, routed-car).
     * Returns real GeoJSON geometries and turn-by-turn steps; never generates synthetic straight lines.
     */
    suspend fun fetchRealRoutes(
        originLat: Double,
        originLon: Double,
        destLat: Double,
        destLon: Double,
        mode: RouteTravelMode,
        airQuality: AirQualityData,
        weather: WeatherData,
        language: AppLanguage = AppLanguage.RUSSIAN
    ): Result<List<EcoAlternativeRoute>> = withContext(Dispatchers.IO) {
        val coords = String.format(
            Locale.US,
            "%.6f,%.6f;%.6f,%.6f",
            originLon,
            originLat,
            destLon,
            destLat
        )

        var response: OsrmRouteResponse? = null
        var primaryError: Throwable? = null

        try {
            response = osrmService.getRoute(
                profile = mode.osrmProfile,
                vehicle = mode.osrmVehicle,
                coordinates = coords
            )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            primaryError = e
        }

        if ((response == null || response.code != "Ok" || response.routes.isNullOrEmpty()) && mode == RouteTravelMode.CAR) {
            try {
                response = fallbackOsrmService.getDrivingRoute(coordinates = coords)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                primaryError = primaryError ?: e
            }
        }

        val validResponse = response ?: return@withContext Result.failure(
            primaryError ?: Exception("Unable to reach OSRM routing server")
        )

        if (validResponse.code != "Ok") {
            return@withContext Result.failure(
                Exception(validResponse.message ?: "OSRM error: ${validResponse.code}")
            )
        }

        val osrmRoutes = validResponse.routes.orEmpty()
        if (osrmRoutes.isEmpty()) {
            return@withContext Result.failure(Exception("No route found between selected points"))
        }

        val converted = convertOsrmRoutes(
            osrmRoutes = osrmRoutes,
            mode = mode,
            airQuality = airQuality,
            weather = weather,
            language = language
        )
        if (converted.isEmpty()) {
            return@withContext Result.failure(Exception("OSRM returned empty geometry"))
        }

        Result.success(converted)
    }

    internal fun parseNominatimDto(dto: NominatimPlaceDto): GeocodedPlace? {
        val lat = dto.lat?.toDoubleOrNull() ?: return null
        val lon = dto.lon?.toDoubleOrNull() ?: return null
        val addr = dto.address
        val roadPart = listOfNotNull(addr?.road, addr?.houseNumber).joinToString(" ").trim()
        val primaryName = dto.name?.takeIf { it.isNotBlank() }
            ?: roadPart.takeIf { it.isNotBlank() }
            ?: addr?.amenity
            ?: addr?.tourism
            ?: addr?.leisure
            ?: dto.displayName?.substringBefore(",")?.trim()
            ?: String.format(Locale.US, "%.5f, %.5f", lat, lon)

        val locality = addr?.city ?: addr?.town ?: addr?.village ?: addr?.cityDistrict ?: addr?.suburb
        val subtitle = buildList {
            if (roadPart.isNotBlank() && roadPart != primaryName) add(roadPart)
            addr?.suburb?.takeIf { it.isNotBlank() && it != primaryName }?.let { add(it) }
            locality?.takeIf { it.isNotBlank() && it != primaryName }?.let { add(it) }
        }.distinct().joinToString(", ").ifBlank {
            dto.displayName?.substringAfter(",", "")?.trim().orEmpty()
        }

        return GeocodedPlace(
            name = primaryName,
            subtitle = subtitle,
            latitude = lat,
            longitude = lon
        )
    }

    internal fun parsePhotonResponse(resp: PhotonResponse): List<GeocodedPlace> {
        return resp.features.orEmpty().mapNotNull { feature ->
            val coords = feature.geometry?.coordinates
            if (coords == null || coords.size < 2) return@mapNotNull null
            val lon = coords[0]
            val lat = coords[1]
            val props = feature.properties ?: PhotonProperties()
            val streetLine = listOfNotNull(props.street, props.housenumber).joinToString(" ").trim()
            val name = props.name?.takeIf { it.isNotBlank() }
                ?: streetLine.takeIf { it.isNotBlank() }
                ?: props.city
                ?: String.format(Locale.US, "%.5f, %.5f", lat, lon)

            val subtitle = listOfNotNull(
                streetLine.takeIf { it.isNotBlank() && it != name },
                props.district?.takeIf { it.isNotBlank() },
                props.city?.takeIf { it.isNotBlank() && it != name },
                props.state?.takeIf { it.isNotBlank() }
            ).distinct().joinToString(", ")

            GeocodedPlace(
                name = name,
                subtitle = subtitle,
                latitude = lat,
                longitude = lon
            )
        }
    }

    internal fun convertOsrmRoutes(
        osrmRoutes: List<OsrmRouteDto>,
        mode: RouteTravelMode,
        airQuality: AirQualityData,
        weather: WeatherData,
        language: AppLanguage
    ): List<EcoAlternativeRoute> {
        val now = System.currentTimeMillis()
        val parsed = osrmRoutes.take(3).mapIndexedNotNull { idx, routeDto ->
            val rawCoords = routeDto.geometry?.coordinates.orEmpty()
            if (rawCoords.size < 2) return@mapIndexedNotNull null

            val totalDistMeters = (routeDto.distance ?: 0.0).roundToInt().coerceAtLeast(1)
            val totalDurMinutes = ((routeDto.duration ?: 60.0) / 60.0).roundToInt().coerceAtLeast(1)

            val routePoints = rawCoords.mapIndexedNotNull { ptIdx, pair ->
                if (pair.size < 2) return@mapIndexedNotNull null
                val lon = pair[0]
                val lat = pair[1]
                // Identify Kazan green corridors vs main roads for exposure scoring
                val isPark = isKazanGreenCorridor(lat, lon)
                val isRoad = !isPark && (mode == RouteTravelMode.CAR || isKazanArterialCorridor(lat, lon))

                val ptScore = EnvironmentalEngine.calculatePointExposure(
                    air = airQuality,
                    weather = weather,
                    activity = mode.activityType,
                    isNearRoad = isRoad,
                    isNearPark = isPark,
                    isNearIndustrial = false
                )

                RoutePoint(
                    latitude = lat,
                    longitude = lon,
                    timestamp = now + (ptIdx * 10_000L),
                    speedKmh = when (mode) {
                        RouteTravelMode.WALK -> 4.8f
                        RouteTravelMode.BIKE -> 16f
                        RouteTravelMode.CAR -> 35f
                    },
                    pm25 = airQuality.pm25 ?: 8.5f,
                    no2 = airQuality.no2 ?: 15.0f,
                    exposureScore = ptScore,
                    isNearRoad = isRoad,
                    isNearPark = isPark,
                    isNearIndustrial = false
                )
            }

            if (routePoints.size < 2) return@mapIndexedNotNull null

            val avgScore = routePoints.map { it.exposureScore }.average().roundToInt().coerceIn(0, 100)
            val greenPct = (routePoints.count { it.isNearPark } * 100) / routePoints.size
            val roadPct = (routePoints.count { it.isNearRoad } * 100) / routePoints.size
            val navSteps = extractNavigationSteps(routeDto.legs.orEmpty(), language)

            val routeTitle = when (idx) {
                0 -> when (language) {
                    AppLanguage.RUSSIAN -> "Основной маршрут"
                    AppLanguage.GERMAN -> "Hauptroute"
                    AppLanguage.FRENCH -> "Itinéraire principal"
                    AppLanguage.SPANISH -> "Ruta principal"
                    else -> "Primary Route"
                }
                else -> when (language) {
                    AppLanguage.RUSSIAN -> "Альтернатива ${idx + 1}"
                    AppLanguage.GERMAN -> "Alternative ${idx + 1}"
                    AppLanguage.FRENCH -> "Alternative ${idx + 1}"
                    AppLanguage.SPANISH -> "Alternativa ${idx + 1}"
                    else -> "Alternative ${idx + 1}"
                }
            }

            val legSummary = routeDto.legs?.firstOrNull()?.summary?.takeIf { it.isNotBlank() }
            val modeLabel = when (mode) {
                RouteTravelMode.WALK -> if (language == AppLanguage.RUSSIAN) "Пешком • OSM" else "Walking • OSM"
                RouteTravelMode.BIKE -> if (language == AppLanguage.RUSSIAN) "Велосипед • OSM" else "Cycling • OSM"
                RouteTravelMode.CAR -> if (language == AppLanguage.RUSSIAN) "Авто • OSM" else "Driving • OSM"
            }

            EcoAlternativeRoute(
                id = "osrm_${mode.name.lowercase()}_$idx",
                name = routeTitle,
                routeType = legSummary?.let { "$modeLabel ($it)" } ?: modeLabel,
                isEcoWinner = false,
                distanceMeters = totalDistMeters,
                durationMinutes = totalDurMinutes,
                exposureScore = avgScore,
                exposureCategory = EnvironmentalEngine.getCategory(avgScore),
                greenZonePercent = greenPct,
                roadProximityPercent = roadPct,
                pm25Avg = airQuality.pm25 ?: 8.5f,
                summaryRationale = legSummary ?: modeLabel,
                points = routePoints,
                steps = navSteps
            )
        }

        if (parsed.isEmpty()) return emptyList()
        val bestExposureIdx = parsed.indices.minByOrNull { parsed[it].exposureScore } ?: 0
        return parsed.mapIndexed { idx, r ->
            if (idx == bestExposureIdx) r.copy(isEcoWinner = true) else r
        }
    }

    private fun extractNavigationSteps(
        legs: List<OsrmLegDto>,
        language: AppLanguage
    ): List<NavigationStep> {
        val rawSteps = legs.flatMap { it.steps.orEmpty() }
        return rawSteps.mapNotNull { step ->
            val m = step.maneuver
            val loc = m?.location
            val lat = loc?.getOrNull(1) ?: 0.0
            val lon = loc?.getOrNull(0) ?: 0.0
            val street = step.name?.takeIf { it.isNotBlank() }
            val dist = (step.distance ?: 0.0).roundToInt()
            val (emoji, text) = formatManeuver(
                type = m?.type.orEmpty(),
                modifier = m?.modifier.orEmpty(),
                street = street,
                language = language
            )
            NavigationStep(
                instruction = text,
                distanceMeters = dist,
                iconEmoji = emoji,
                latitude = lat,
                longitude = lon
            )
        }
    }

    private fun formatManeuver(
        type: String,
        modifier: String,
        street: String?,
        language: AppLanguage
    ): Pair<String, String> {
        val isRu = language == AppLanguage.RUSSIAN
        val onStreet = street?.let { if (isRu) " на $it" else " onto $it" }.orEmpty()
        return when (type) {
            "depart" -> "🚶" to (if (isRu) "Начните движение$onStreet" else "Start$onStreet")
            "arrive" -> "🏁" to (if (isRu) "Вы прибыли в пункт назначения" else "You have arrived at your destination")
            "roundabout", "rotary" -> "🔄" to (if (isRu) "Круговое движение$onStreet" else "Enter roundabout$onStreet")
            else -> when {
                modifier.contains("left") -> "↰" to (if (isRu) "Поверните налево$onStreet" else "Turn left$onStreet")
                modifier.contains("right") -> "↱" to (if (isRu) "Поверните направо$onStreet" else "Turn right$onStreet")
                modifier.contains("uturn") -> "↩️" to (if (isRu) "Развернитесь$onStreet" else "Make a U-turn$onStreet")
                else -> "⬆️" to (if (isRu) "Двигайтесь прямо$onStreet" else "Continue straight$onStreet")
            }
        }
    }

    private fun isKazanGreenCorridor(lat: Double, lon: Double): Boolean {
        val blackLake = lat in 55.7915..55.7955 && lon in 49.1135..49.1260
        val gorkyPark = lat in 55.7920..55.8025 && lon in 49.1440..49.1650
        val kabanEmbankment = lat in 55.7680..55.7865 && lon in 49.1160..49.1330
        val kremlinEmbankment = lat in 55.8000..55.8050 && lon in 49.1040..49.1320
        val baumanPedestrian = lat in 55.7870..55.7985 && lon in 49.1050..49.1230
        return blackLake || gorkyPark || kabanEmbankment || kremlinEmbankment || baumanPedestrian
    }

    private fun isKazanArterialCorridor(lat: Double, lon: Double): Boolean {
        val bulak = lat in 55.7830..55.7985 && lon in 49.1010..49.1195
        val pushkin = lat in 55.7825..55.7980 && lon in 49.1185..49.1285
        val visnevskogo = lat in 55.7750..55.7950 && lon in 49.1400..49.1560
        return bulak || pushkin || visnevskogo
    }
}
