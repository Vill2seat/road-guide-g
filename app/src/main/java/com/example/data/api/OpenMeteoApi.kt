package com.example.data.api

import com.example.data.local.SharedMoshi
import com.example.data.model.AirDataOrigin
import com.example.data.model.AirGridSample
import com.example.data.model.AirQualityData
import com.example.data.model.HourlyAirPoint
import com.example.data.model.StationAirReading
import com.example.data.model.WeatherData
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import com.squareup.moshi.Types
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@JsonClass(generateAdapter = true)
data class AirQualityResponse(
    @Json(name = "latitude") val latitude: Double? = null,
    @Json(name = "longitude") val longitude: Double? = null,
    @Json(name = "utc_offset_seconds") val utcOffsetSeconds: Int? = null,
    @Json(name = "timezone") val timezone: String? = null,
    @Json(name = "timezone_abbreviation") val timezoneAbbreviation: String? = null,
    @Json(name = "current") val current: AirQualityCurrent?,
    @Json(name = "hourly") val hourly: AirQualityHourly? = null
)

@JsonClass(generateAdapter = true)
data class AirQualityCurrent(
    @Json(name = "time") val time: String?,
    @Json(name = "pm10") val pm10: Float?,
    @Json(name = "pm2_5") val pm25: Float?,
    @Json(name = "nitrogen_dioxide") val no2: Float?,
    @Json(name = "ozone") val o3: Float?,
    @Json(name = "sulphur_dioxide") val so2: Float?,
    @Json(name = "carbon_monoxide") val co: Float?,
    @Json(name = "european_aqi") val europeanAqi: Int?,
    @Json(name = "us_aqi") val usAqi: Int?
)

@JsonClass(generateAdapter = true)
data class AirQualityHourly(
    @Json(name = "time") val time: List<String>? = null,
    @Json(name = "pm2_5") val pm25: List<Float?>? = null,
    @Json(name = "pm10") val pm10: List<Float?>? = null,
    @Json(name = "european_aqi") val europeanAqi: List<Int?>? = null
)

@JsonClass(generateAdapter = true)
data class SensorCommunityEntry(
    @Json(name = "id") val id: Long? = null,
    @Json(name = "timestamp") val timestamp: String? = null,
    @Json(name = "location") val location: SensorCommunityLocation? = null,
    @Json(name = "sensordatavalues") val sensorDataValues: List<SensorCommunityValue>? = null
)

@JsonClass(generateAdapter = true)
data class SensorCommunityLocation(
    @Json(name = "id") val id: Long? = null,
    @Json(name = "latitude") val latitude: String? = null,
    @Json(name = "longitude") val longitude: String? = null,
    @Json(name = "indoor") val indoor: Int? = 0,
    @Json(name = "country") val country: String? = null
)

@JsonClass(generateAdapter = true)
data class SensorCommunityValue(
    @Json(name = "value_type") val valueType: String? = null,
    @Json(name = "value") val value: String? = null
)

@JsonClass(generateAdapter = true)
data class WeatherResponse(
    @Json(name = "current") val current: WeatherCurrent?,
    @Json(name = "hourly") val hourly: WeatherHourly? = null,
    @Json(name = "daily") val daily: WeatherDaily? = null
)

@JsonClass(generateAdapter = true)
data class WeatherCurrent(
    @Json(name = "time") val time: String?,
    @Json(name = "temperature_2m") val temperature: Float?,
    @Json(name = "apparent_temperature") val apparentTemperature: Float? = null,
    @Json(name = "relative_humidity_2m") val humidity: Int?,
    @Json(name = "cloud_cover") val cloudCover: Int? = null,
    @Json(name = "surface_pressure") val surfacePressure: Float? = null,
    @Json(name = "precipitation") val precipitation: Float?,
    @Json(name = "wind_speed_10m") val windSpeed: Float?,
    @Json(name = "wind_gusts_10m") val windGusts: Float? = null,
    @Json(name = "wind_direction_10m") val windDirection: Int?,
    @Json(name = "weather_code") val weatherCode: Int?,
    @Json(name = "uv_index") val uvIndex: Float? = null
)

@JsonClass(generateAdapter = true)
data class WeatherHourly(
    @Json(name = "time") val time: List<String>? = null,
    @Json(name = "precipitation_probability") val precipitationProbability: List<Int?>? = null,
    @Json(name = "precipitation") val precipitation: List<Float?>? = null,
    @Json(name = "uv_index") val uvIndex: List<Float?>? = null
)

@JsonClass(generateAdapter = true)
data class WeatherDaily(
    @Json(name = "sunrise") val sunrise: List<String>? = null,
    @Json(name = "sunset") val sunset: List<String>? = null,
    @Json(name = "uv_index_max") val uvIndexMax: List<Float?>? = null,
    @Json(name = "precipitation_probability_max") val precipitationProbabilityMax: List<Int?>? = null
)

interface OpenMeteoAirService {
    @GET("v1/air-quality")
    suspend fun getAirQuality(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "pm10,pm2_5,carbon_monoxide,nitrogen_dioxide,sulphur_dioxide,ozone,european_aqi,us_aqi",
        @Query("hourly") hourly: String = "pm2_5,pm10,european_aqi",
        @Query("timezone") timezone: String = "auto",
        @Query("forecast_days") forecastDays: Int = 1
    ): Response<ResponseBody>

    @GET("v1/air-quality")
    suspend fun getAirQualityBatch(
        @Query("latitude") latitudesCsv: String,
        @Query("longitude") longitudesCsv: String,
        @Query("current") current: String = "pm10,pm2_5,nitrogen_dioxide,european_aqi,us_aqi",
        @Query("timezone") timezone: String = "auto"
    ): Response<ResponseBody>
}

interface SensorCommunityService {
    @GET("airrohr/v1/filter/area={lat},{lon},{radiusKm}")
    suspend fun getNearbyStations(
        @Path("lat") lat: Double,
        @Path("lon") lon: Double,
        @Path("radiusKm") radiusKm: Int = 20
    ): Response<ResponseBody>
}

interface OpenMeteoWeatherService {
    @GET("v1/forecast")
    suspend fun getWeather(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") current: String = "temperature_2m,apparent_temperature,relative_humidity_2m,cloud_cover,surface_pressure,precipitation,wind_speed_10m,wind_gusts_10m,wind_direction_10m,weather_code,uv_index",
        @Query("hourly") hourly: String = "precipitation_probability,precipitation,uv_index",
        @Query("daily") daily: String = "sunrise,sunset,uv_index_max,precipitation_probability_max",
        @Query("timezone") timezone: String = "auto",
        @Query("forecast_hours") forecastHours: Int = 12,
        @Query("forecast_days") forecastDays: Int = 1
    ): Response<ResponseBody>
}

object ApiClient {
    private const val TAG = "RoadGuideAirWeatherApi"

    private val airResponseAdapter = SharedMoshi.instance.adapter(AirQualityResponse::class.java)
    private val airBatchAdapter = SharedMoshi.instance.adapter<List<AirQualityResponse>>(
        Types.newParameterizedType(List::class.java, AirQualityResponse::class.java)
    )
    private val sensorListAdapter = SharedMoshi.instance.adapter<List<SensorCommunityEntry>>(
        Types.newParameterizedType(List::class.java, SensorCommunityEntry::class.java)
    )
    private val weatherResponseAdapter = SharedMoshi.instance.adapter(WeatherResponse::class.java)

    private val okHttpClient = SharedNetworkClient.httpClient(
        connectTimeoutSec = 10L,
        readTimeoutSec = 10L,
        userAgent = "RoadGuide-Android/1.0 (eco-tracker)"
    )

    @Volatile
    private var airBaseUrl = "https://air-quality-api.open-meteo.com/"

    @Volatile
    private var weatherBaseUrl = "https://api.open-meteo.com/"

    @Volatile
    private var sensorBaseUrl = "https://data.sensor.community/"

    @Volatile
    private var nowMillisProvider: () -> Long = { System.currentTimeMillis() }

    private data class CachedWeather(val data: WeatherData, val cachedAtMs: Long)
    private val weatherCache = LinkedHashMap<String, CachedWeather>()
    private val weatherCacheGeneration = AtomicLong(0L)
    private const val WEATHER_CACHE_TTL_MS = 15 * 60 * 1000L

    @Volatile
    var airService: OpenMeteoAirService = createService(airBaseUrl)

    @Volatile
    var weatherService: OpenMeteoWeatherService = createService(weatherBaseUrl)

    @Volatile
    var sensorService: SensorCommunityService = createService(sensorBaseUrl)

    private inline fun <reified T> createService(baseUrl: String): T {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(okHttpClient)
            .build()
            .create(T::class.java)
    }

    fun overrideBaseUrlsForTesting(
        airUrl: String? = null,
        weatherUrl: String? = null,
        sensorUrl: String? = null,
        clockMillis: (() -> Long)? = null
    ) {
        if (airUrl != null) {
            airBaseUrl = airUrl
            airService = createService(airUrl)
        }
        if (weatherUrl != null) {
            weatherBaseUrl = weatherUrl
            weatherService = createService(weatherUrl)
        }
        if (sensorUrl != null) {
            sensorBaseUrl = sensorUrl
            sensorService = createService(sensorUrl)
        }
        if (clockMillis != null) {
            nowMillisProvider = clockMillis
        }
    }

    fun resetTestOverrides() {
        weatherCacheGeneration.incrementAndGet()
        synchronized(weatherCache) {
            weatherCache.clear()
        }
        airBaseUrl = "https://air-quality-api.open-meteo.com/"
        weatherBaseUrl = "https://api.open-meteo.com/"
        sensorBaseUrl = "https://data.sensor.community/"
        nowMillisProvider = { System.currentTimeMillis() }
        airService = createService(airBaseUrl)
        weatherService = createService(weatherBaseUrl)
        sensorService = createService(sensorBaseUrl)
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return r * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }

    internal fun parseOpenMeteoEpochMs(isoLocal: String?, utcOffsetSeconds: Int): Long {
        if (isoLocal.isNullOrBlank()) return 0L
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)
            val sign = if (utcOffsetSeconds >= 0) "+" else "-"
            val absSec = kotlin.math.abs(utcOffsetSeconds)
            val hh = absSec / 3600
            val mm = (absSec % 3600) / 60
            sdf.timeZone = TimeZone.getTimeZone(String.format(Locale.US, "GMT%s%02d:%02d", sign, hh, mm))
            sdf.parse(isoLocal)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    internal fun parseSensorUtcEpochMs(utcTimestamp: String?): Long {
        if (utcTimestamp.isNullOrBlank()) return 0L
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
            sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse(utcTimestamp)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    internal fun formatEpochWithOffset(epochMs: Long, utcOffsetSeconds: Int): String {
        if (epochMs <= 0L) return ""
        val sign = if (utcOffsetSeconds >= 0) "+" else "-"
        val absSec = kotlin.math.abs(utcOffsetSeconds)
        val hh = absSec / 3600
        val mm = (absSec % 3600) / 60
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone(String.format(Locale.US, "GMT%s%02d:%02d", sign, hh, mm))
        return sdf.format(Date(epochMs))
    }

    /**
     * Fetches real Sensor.Community physical PM2.5/PM10 stations around (lat, lon).
     * Never throws; returns empty list if offline or no stations available.
     */
    suspend fun fetchNearbyPhysicalStations(
        lat: Double,
        lon: Double,
        radiusKm: Int = 20,
        displayUtcOffsetSeconds: Int = 10800
    ): List<StationAirReading> = withContext(Dispatchers.IO) {
        try {
            val nowMs = nowMillisProvider()
            val rawSensorResp = sensorService.getNearbyStations(lat, lon, radiusKm)
            val entries = StrictJsonResponseValidator.parseStrictResponse(
                tag = TAG,
                requestUrlHint = "${sensorBaseUrl}airrohr/v1/filter/area=$lat,$lon,$radiusKm",
                response = rawSensorResp,
                allowedStartChars = setOf('[')
            ) { json ->
                sensorListAdapter.fromJson(json)
            }
            val groupedByLocation = LinkedHashMap<String, MutableList<SensorCommunityEntry>>()
            for (entry in entries) {
                val loc = entry.location ?: continue
                if ((loc.indoor ?: 0) != 0) continue
                val locId = loc.id?.toString() ?: continue
                groupedByLocation.getOrPut(locId) { mutableListOf() }.add(entry)
            }

            groupedByLocation.mapNotNull { (stationId, list) ->
                val firstLoc = list.firstOrNull()?.location ?: return@mapNotNull null
                val sLat = firstLoc.latitude?.toDoubleOrNull() ?: return@mapNotNull null
                val sLon = firstLoc.longitude?.toDoubleOrNull() ?: return@mapNotNull null

                var pm10: Float? = null
                var pm25: Float? = null
                var latestTimestamp: String? = null
                var latestEpoch = 0L

                for (entry in list) {
                    val values = entry.sensorDataValues.orEmpty()
                    val p1 = values.firstOrNull { it.valueType == "P1" }?.value?.toFloatOrNull()
                    val p2 = values.firstOrNull { it.valueType == "P2" }?.value?.toFloatOrNull()
                    if (p1 != null || p2 != null) {
                        val ep = parseSensorUtcEpochMs(entry.timestamp)
                        if (ep >= latestEpoch) {
                            latestEpoch = ep
                            latestTimestamp = entry.timestamp
                            if (p1 != null) pm10 = p1
                            if (p2 != null) pm25 = p2
                        }
                    }
                }

                if (pm25 == null && pm10 == null) return@mapNotNull null
                val ageMins = if (latestEpoch > 0L) ((nowMs - latestEpoch) / 60_000L).toInt().coerceAtLeast(0) else 999
                val isStale = latestEpoch <= 0L || ageMins > 60
                val distKm = haversineKm(lat, lon, sLat, sLon)

                StationAirReading(
                    stationId = stationId,
                    latitude = sLat,
                    longitude = sLon,
                    distanceKm = (distKm * 100.0).roundToInt() / 100.0,
                    pm25 = pm25,
                    pm10 = pm10,
                    timestampFormatted = if (latestEpoch > 0L) {
                        formatEpochWithOffset(latestEpoch, displayUtcOffsetSeconds)
                    } else {
                        latestTimestamp ?: ""
                    },
                    fetchedAtEpochMs = nowMs,
                    measurementEpochMs = latestEpoch,
                    ageMinutes = ageMins,
                    isStale = isStale
                )
            }.sortedBy { it.distanceKm }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            emptyList()
        }
    }

    /**
     * Fetches real live modelled air quality data from Open-Meteo & CAMS Ensemble models,
     * plus real nearby Sensor.Community station readings when available (kept strictly separate).
     * Returns failure on network error without substituting fake numbers.
     */
    suspend fun fetchRealAirQuality(lat: Double, lon: Double): Result<AirQualityData> = withContext(Dispatchers.IO) {
        try {
            coroutineScope {
                val nowMs = nowMillisProvider()
                val airDeferred = async {
                    val raw = airService.getAirQuality(lat, lon)
                    StrictJsonResponseValidator.parseStrictResponse(
                        tag = TAG,
                        requestUrlHint = "${airBaseUrl}v1/air-quality",
                        response = raw,
                        allowedStartChars = setOf('{')
                    ) { json ->
                        airResponseAdapter.fromJson(json)
                    }
                }
                val stationsDeferred = async {
                    fetchNearbyPhysicalStations(lat, lon, radiusKm = 20, displayUtcOffsetSeconds = 10800)
                }

                val response = airDeferred.await()
                val cur = response.current
                    ?: return@coroutineScope Result.failure(Exception("Empty air quality dataset from Open-Meteo"))

                val offsetSec = response.utcOffsetSeconds ?: 0
                val measEpoch = parseOpenMeteoEpochMs(cur.time, offsetSec)
                val ageMins = if (measEpoch > 0L) ((nowMs - measEpoch) / 60_000L).toInt().coerceAtLeast(0) else null
                val isStale = ageMins != null && ageMins > 180

                val hasAnyMetric = cur.pm25 != null || cur.pm10 != null || cur.no2 != null ||
                    cur.o3 != null || cur.so2 != null || cur.co != null ||
                    cur.europeanAqi != null || cur.usAqi != null
                if (!hasAnyMetric) {
                    return@coroutineScope Result.failure(Exception("No air quality metrics returned for location"))
                }

                val formattedTime = cur.time?.replace("T", " ")
                    ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(nowMs))

                val srcLat = response.latitude
                val srcLon = response.longitude
                val gridDistKm = if (srcLat != null && srcLon != null) {
                    (haversineKm(lat, lon, srcLat, srcLon) * 100.0).roundToInt() / 100.0
                } else {
                    null
                }

                val tzDisplay = listOfNotNull(
                    response.timezone,
                    response.timezoneAbbreviation?.let { "($it)" }
                ).joinToString(" ").trim()

                // Re-query or re-format stations using returned timezone offset when available
                val stations = stationsDeferred.await().map { st ->
                    if (offsetSec != 10800 && st.measurementEpochMs > 0L) {
                        st.copy(timestampFormatted = formatEpochWithOffset(st.measurementEpochMs, offsetSec))
                    } else {
                        st
                    }
                }

                // Extract future hourly CAMS forecast (explicitly separated from current data)
                val hourlyTimes = response.hourly?.time.orEmpty()
                val hourlyAqi = response.hourly?.europeanAqi.orEmpty()
                val hourlyPm25 = response.hourly?.pm25.orEmpty()
                val hourlyPm10 = response.hourly?.pm10.orEmpty()
                val forecastPoints = hourlyTimes.indices.mapNotNull { idx ->
                    val raw = hourlyTimes.getOrNull(idx) ?: return@mapNotNull null
                    val ep = parseOpenMeteoEpochMs(raw, offsetSec)
                    if (measEpoch > 0L && ep <= measEpoch) return@mapNotNull null
                    HourlyAirPoint(
                        timeLabel = raw.substringAfter("T", raw).take(5),
                        epochMillis = ep,
                        europeanAqi = hourlyAqi.getOrNull(idx),
                        pm25 = hourlyPm25.getOrNull(idx),
                        pm10 = hourlyPm10.getOrNull(idx)
                    )
                }.take(8)

                val data = AirQualityData(
                    pm25 = cur.pm25,
                    pm10 = cur.pm10,
                    no2 = cur.no2,
                    o3 = cur.o3,
                    so2 = cur.so2,
                    co = cur.co,
                    europeanAqi = cur.europeanAqi,
                    usAqi = cur.usAqi,
                    timestampFormatted = formattedTime,
                    sourceAttribution = "Open-Meteo & CAMS European Ensemble",
                    isOnline = true,
                    queriedLat = lat,
                    queriedLon = lon,
                    sourceLat = srcLat,
                    sourceLon = srcLon,
                    distanceToSourceKm = gridDistKm,
                    timezoneLabel = tzDisplay,
                    utcOffsetSeconds = offsetSec,
                    measurementEpochMs = measEpoch,
                    fetchedAtEpochMs = nowMs,
                    ageMinutes = ageMins,
                    isStale = isStale,
                    dataOrigin = AirDataOrigin.MODELLED_CAMS,
                    nearbyStation = stations.firstOrNull(),
                    allNearbyStations = stations,
                    hourlyForecast = forecastPoints
                )
                Result.success(data)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    /**
     * Fetches a batch of real CAMS grid cells for multiple coordinates in a single HTTP request.
     * Used both for spatial map air quality visualization and route segment air profiling.
     */
    suspend fun fetchAirQualityBatch(
        points: List<Pair<Double, Double>>
    ): Result<List<AirGridSample>> = withContext(Dispatchers.IO) {
        if (points.isEmpty()) return@withContext Result.success(emptyList())
        try {
            val nowMs = nowMillisProvider()
            val responses = if (points.size == 1) {
                val raw = airService.getAirQuality(
                    latitude = points[0].first,
                    longitude = points[0].second
                )
                listOf(
                    StrictJsonResponseValidator.parseStrictResponse(
                        tag = TAG,
                        requestUrlHint = "${airBaseUrl}v1/air-quality",
                        response = raw,
                        allowedStartChars = setOf('{')
                    ) { json ->
                        airResponseAdapter.fromJson(json)
                    }
                )
            } else {
                val latCsv = points.joinToString(",") { String.format(Locale.US, "%.5f", it.first) }
                val lonCsv = points.joinToString(",") { String.format(Locale.US, "%.5f", it.second) }
                val rawBatch = airService.getAirQualityBatch(latCsv, lonCsv)
                StrictJsonResponseValidator.parseStrictResponse(
                    tag = TAG,
                    requestUrlHint = "${airBaseUrl}v1/air-quality",
                    response = rawBatch,
                    allowedStartChars = setOf('[')
                ) { json ->
                    airBatchAdapter.fromJson(json)
                }
            }

            val samples = responses.mapIndexedNotNull { idx, resp ->
                val cur = resp.current ?: return@mapIndexedNotNull null
                val reqPt = points.getOrElse(idx) { points.first() }
                val sLat = resp.latitude ?: reqPt.first
                val sLon = resp.longitude ?: reqPt.second
                val offsetSec = resp.utcOffsetSeconds ?: 0
                val measEpoch = parseOpenMeteoEpochMs(cur.time, offsetSec)
                val ageMins = if (measEpoch > 0L) ((nowMs - measEpoch) / 60_000L).toInt().coerceAtLeast(0) else null
                val isStale = ageMins != null && ageMins > 180
                val distKm = (haversineKm(reqPt.first, reqPt.second, sLat, sLon) * 100.0).roundToInt() / 100.0
                AirGridSample(
                    latitude = sLat,
                    longitude = sLon,
                    distanceKm = distKm,
                    europeanAqi = cur.europeanAqi,
                    usAqi = cur.usAqi,
                    pm25 = cur.pm25,
                    pm10 = cur.pm10,
                    no2 = cur.no2,
                    origin = AirDataOrigin.MODELLED_CAMS,
                    stationId = null,
                    timestampFormatted = cur.time?.replace("T", " ") ?: "",
                    isStale = isStale
                )
            }
            Result.success(samples)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    /**
     * Fetches real live weather, wind gusts, precipitation forecast & UV telemetry from Open-Meteo Forecast API
     * with coordinate-keyed 5-minute TTL caching to avoid redundant polling requests.
     */
    suspend fun fetchRealWeather(
        lat: Double,
        lon: Double,
        forceRefresh: Boolean = false
    ): Result<WeatherData> = withContext(Dispatchers.IO) {
        val nowMs = nowMillisProvider()
        val requestGeneration = weatherCacheGeneration.get()
        val key = String.format(Locale.US, "%.2f,%.2f", lat, lon)
        if (!forceRefresh) {
            val cached = synchronized(weatherCache) {
                weatherCache[key]?.takeIf { (nowMs - it.cachedAtMs) < WEATHER_CACHE_TTL_MS }?.data
            }
            if (cached != null) return@withContext Result.success(cached)
        }
        try {
            val rawWeather = weatherService.getWeather(lat, lon)
            val response = StrictJsonResponseValidator.parseStrictResponse(
                tag = TAG,
                requestUrlHint = "${weatherBaseUrl}v1/forecast",
                response = rawWeather,
                allowedStartChars = setOf('{')
            ) { json ->
                weatherResponseAdapter.fromJson(json)
            }
            val cur = response.current ?: return@withContext Result.failure(Exception("Empty weather dataset from Open-Meteo"))
            val tempC = cur.temperature ?: return@withContext Result.failure(Exception("Missing temperature telemetry"))
            val code = cur.weatherCode ?: 0
            val formattedTime = cur.time?.replace("T", " ") ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

            val hourlyTimes = response.hourly?.time ?: emptyList()
            val hourlyPrecip = response.hourly?.precipitation ?: emptyList()
            val hourlyProb = response.hourly?.precipitationProbability ?: emptyList()
            val hourlyUv = response.hourly?.uvIndex ?: emptyList()

            val forecastItems = hourlyTimes.indices.take(8).mapNotNull { idx ->
                val rawTime = hourlyTimes.getOrNull(idx) ?: return@mapNotNull null
                val hhmm = rawTime.substringAfter("T", rawTime).take(5)
                val mm = hourlyPrecip.getOrNull(idx) ?: 0f
                val prob = hourlyProb.getOrNull(idx)
                com.example.data.model.HourlyRainPoint(
                    timeLabel = hhmm,
                    precipitationMm = mm,
                    probabilityPercent = prob
                )
            }

            val currentProb = hourlyProb.firstOrNull()
                ?: response.daily?.precipitationProbabilityMax?.firstOrNull()
            val currentUv = cur.uvIndex ?: hourlyUv.firstOrNull()
            val sunriseRaw = response.daily?.sunrise?.firstOrNull()?.substringAfter("T", "")?.take(5)?.ifBlank { null }
            val sunsetRaw = response.daily?.sunset?.firstOrNull()?.substringAfter("T", "")?.take(5)?.ifBlank { null }

            val data = WeatherData(
                temperatureC = tempC,
                humidityPercent = cur.humidity ?: 0,
                windSpeedKmh = cur.windSpeed ?: 0.0f,
                windDirectionDeg = cur.windDirection ?: 0,
                precipitationMm = cur.precipitation ?: 0f,
                weatherDescription = getWeatherDescriptionEn(code),
                timestampFormatted = formattedTime,
                apparentTemperatureC = cur.apparentTemperature,
                cloudCoverPercent = cur.cloudCover,
                windGustsKmh = cur.windGusts,
                surfacePressureHpa = cur.surfacePressure,
                precipitationProbabilityPercent = currentProb,
                uvIndex = currentUv,
                uvIndexMax = response.daily?.uvIndexMax?.firstOrNull(),
                sunriseFormatted = sunriseRaw,
                sunsetFormatted = sunsetRaw,
                rainForecastItems = forecastItems
            )
            synchronized(weatherCache) {
                if (requestGeneration == weatherCacheGeneration.get()) {
                    if (weatherCache.size >= 30) {
                        weatherCache.keys.firstOrNull()?.let { weatherCache.remove(it) }
                    }
                    weatherCache[key] = CachedWeather(data, nowMillisProvider())
                }
            }
            Result.success(data)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    private fun getWeatherDescriptionEn(code: Int): String {
        return when (code) {
            0 -> "Clear sky"
            1, 2 -> "Mainly clear"
            3 -> "Overcast"
            45, 48 -> "Foggy"
            51, 53, 55 -> "Drizzle"
            61, 63 -> "Moderate rain"
            65 -> "Heavy rain"
            71, 73, 75 -> "Snowfall"
            80, 81, 82 -> "Rain showers"
            95, 96, 99 -> "Thunderstorm"
            else -> "Fair"
        }
    }
}
