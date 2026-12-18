package com.example.data.model

import androidx.compose.ui.graphics.Color
import com.example.ui.theme.ExposureHigh
import com.example.ui.theme.ExposureLow
import com.example.ui.theme.ExposureModerate
import com.example.ui.theme.ExposureVeryHigh
import com.squareup.moshi.JsonClass

enum class ActivityType(
    val title: String,
    val iconEmoji: String,
    val inhalationMultiplier: Double
) {
    WALK("Walking", "🚶", 1.2),
    RUN("Running", "🏃", 3.8),
    BIKE("Cycling", "🚲", 2.0),
    CAR("Driving", "🚗", 0.8),
    TRANSIT("Public Transit", "🚌", 1.0),
    STATIONARY("Waiting", "⏱️", 0.9)
}

enum class ActivityConfidence {
    HIGH,
    MEDIUM,
    LOW_UNCERTAIN
}

enum class MotionState {
    STATIONARY,
    MOVING,
    UNCERTAIN
}

enum class ExposureCategory(
    val title: String,
    val badgeColor: Color,
    val description: String
) {
    LOW("Low Exposure", ExposureLow, "Favorable conditions. The route passes through clean, low-emission areas."),
    MODERATE("Moderate Exposure", ExposureModerate, "Acceptable conditions. Some road or urban background concentrations."),
    HIGH("High Exposure", ExposureHigh, "Unfavorable conditions. Elevated traffic emissions or particulate matter."),
    VERY_HIGH("Very High Exposure", ExposureVeryHigh, "Hazardous pollution levels. Minimize outdoor physical exertion.")
}

@JsonClass(generateAdapter = true)
data class RoutePoint(
    val latitude: Double,
    val longitude: Double,
    val timestamp: Long,
    val speedKmh: Float = 0f,
    val altitude: Double = 0.0,
    val pm25: Float = 10f,
    val no2: Float = 16f,
    val exposureScore: Int = 22,
    val isNearRoad: Boolean = false,
    val isNearPark: Boolean = false,
    val isNearIndustrial: Boolean = false,
    val accuracyMeters: Float = 5f
)

@JsonClass(generateAdapter = true)
data class RouteSegment(
    val id: Int,
    val startIndex: Int,
    val endIndex: Int,
    val exposureScore: Int,
    val exposureCategory: ExposureCategory,
    val title: String,
    val description: String,
    val pm25: Float,
    val roadImpactPts: Int,
    val parkMitigationPts: Int
)

enum class AirDataOrigin {
    MODELLED_CAMS,
    MEASURED_STATION,
    FORECAST_CAMS
}

data class HourlyAirPoint(
    val timeLabel: String,
    val epochMillis: Long,
    val europeanAqi: Int?,
    val pm25: Float?,
    val pm10: Float?
)

data class StationAirReading(
    val stationId: String,
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double,
    val pm25: Float?,
    val pm10: Float?,
    val timestampFormatted: String,
    val fetchedAtEpochMs: Long = 0L,
    val measurementEpochMs: Long = 0L,
    val ageMinutes: Int = 0,
    val isStale: Boolean = false,
    val sensorName: String = "Sensor.Community"
)

data class AirGridSample(
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double,
    val europeanAqi: Int?,
    val usAqi: Int? = null,
    val pm25: Float?,
    val pm10: Float?,
    val no2: Float? = null,
    val origin: AirDataOrigin = AirDataOrigin.MODELLED_CAMS,
    val stationId: String? = null,
    val timestampFormatted: String = "",
    val isStale: Boolean = false
)

data class RouteAirSegmentProfile(
    val segmentIndex: Int,
    val startKm: Float,
    val endKm: Float,
    val midLat: Double,
    val midLon: Double,
    val gridLat: Double?,
    val gridLon: Double?,
    val distanceToGridKm: Double?,
    val europeanAqi: Int?,
    val pm25: Float?,
    val pm10: Float?,
    val no2: Float?,
    val origin: AirDataOrigin = AirDataOrigin.MODELLED_CAMS,
    val nearbyStation: StationAirReading? = null,
    val isAvailable: Boolean = true,
    val isStale: Boolean = false,
    val timestampFormatted: String = ""
)

sealed interface RouteAirProfileUiState {
    object Idle : RouteAirProfileUiState
    object Loading : RouteAirProfileUiState
    data class Success(
        val segments: List<RouteAirSegmentProfile>,
        val avgAqi: Int?,
        val maxAqi: Int?,
        val updatedAtLabel: String
    ) : RouteAirProfileUiState
    data class Error(val message: String) : RouteAirProfileUiState
}

data class AirQualityData(
    val pm25: Float?,
    val pm10: Float?,
    val no2: Float?,
    val o3: Float?,
    val so2: Float?,
    val co: Float?,
    val europeanAqi: Int?,
    val usAqi: Int?,
    val timestampFormatted: String = "",
    val sourceAttribution: String = "Open-Meteo & CAMS Ensemble",
    val isOnline: Boolean = true,
    val queriedLat: Double = 55.796127,
    val queriedLon: Double = 49.106405,
    val sourceLat: Double? = null,
    val sourceLon: Double? = null,
    val distanceToSourceKm: Double? = null,
    val timezoneLabel: String = "",
    val utcOffsetSeconds: Int = 0,
    val measurementEpochMs: Long = 0L,
    val fetchedAtEpochMs: Long = 0L,
    val ageMinutes: Int? = null,
    val isStale: Boolean = false,
    val dataOrigin: AirDataOrigin = AirDataOrigin.MODELLED_CAMS,
    val nearbyStation: StationAirReading? = null,
    val allNearbyStations: List<StationAirReading> = emptyList(),
    val hourlyForecast: List<HourlyAirPoint> = emptyList()
) {
    val pm25Status: String
        get() = when {
            pm25 == null -> "No data"
            pm25 <= 10f -> "Good (WHO)"
            pm25 <= 25f -> "Moderate"
            pm25 <= 50f -> "Unhealthy"
            else -> "Hazardous"
        }

    val no2Status: String
        get() = when {
            no2 == null -> "No data"
            no2 <= 20f -> "Clean air"
            no2 <= 40f -> "Urban background"
            no2 <= 90f -> "Vehicle exhaust"
            else -> "High concentration"
        }

    val europeanAqiStatus: String
        get() = when {
            europeanAqi == null -> "N/A"
            europeanAqi <= 20 -> "Very Good (0-20)"
            europeanAqi <= 40 -> "Good (20-40)"
            europeanAqi <= 60 -> "Moderate (40-60)"
            europeanAqi <= 80 -> "Poor (60-80)"
            else -> "Very Poor (80+)"
        }

    val usAqiStatus: String
        get() = when {
            usAqi == null -> "N/A"
            usAqi <= 50 -> "Good (0-50)"
            usAqi <= 100 -> "Moderate (51-100)"
            usAqi <= 150 -> "Unhealthy for Sensitive (101-150)"
            usAqi <= 200 -> "Unhealthy (151-200)"
            else -> "Very Unhealthy (200+)"
        }
}

sealed interface AirQualityUiState {
    object Loading : AirQualityUiState
    data class Success(val data: AirQualityData) : AirQualityUiState
    data class Error(val message: String) : AirQualityUiState
}

data class HourlyRainPoint(
    val timeLabel: String,
    val precipitationMm: Float,
    val probabilityPercent: Int?
)

data class WeatherData(
    val temperatureC: Float,
    val humidityPercent: Int,
    val windSpeedKmh: Float,
    val windDirectionDeg: Int,
    val precipitationMm: Float,
    val weatherDescription: String,
    val timestampFormatted: String = "",
    val apparentTemperatureC: Float? = null,
    val cloudCoverPercent: Int? = null,
    val windGustsKmh: Float? = null,
    val surfacePressureHpa: Float? = null,
    val precipitationProbabilityPercent: Int? = null,
    val uvIndex: Float? = null,
    val uvIndexMax: Float? = null,
    val sunriseFormatted: String? = null,
    val sunsetFormatted: String? = null,
    val rainForecastItems: List<HourlyRainPoint> = emptyList()
)

data class NavigationStep(
    val instruction: String,
    val distanceMeters: Int,
    val iconEmoji: String = "⬆️",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0
)

data class EcoAlternativeRoute(
    val id: String,
    val name: String,
    val routeType: String,
    val isEcoWinner: Boolean,
    val distanceMeters: Int,
    val durationMinutes: Int,
    val exposureScore: Int,
    val exposureCategory: ExposureCategory,
    val greenZonePercent: Int,
    val roadProximityPercent: Int,
    val pm25Avg: Float,
    val summaryRationale: String,
    val points: List<RoutePoint>,
    val steps: List<NavigationStep> = emptyList()
)
