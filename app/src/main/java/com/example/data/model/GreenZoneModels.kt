package com.example.data.model

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class LatLonPoint(
    val latitude: Double,
    val longitude: Double
)

/**
 * A closed geographic polygon with one outer ring and zero or more inner rings (holes, e.g. ponds/buildings).
 */
@JsonClass(generateAdapter = true)
data class GreenZonePolygon(
    val outerRing: List<LatLonPoint>,
    val innerRings: List<List<LatLonPoint>> = emptyList()
)

enum class GreenZoneType {
    PARK,
    SQUARE_GARDEN,
    URBAN_FOREST,
    WATERFRONT_EMBANKMENT,
    MIXED_GREEN_AREA
}

enum class DataReliability {
    CONFIRMED_MEASURED,
    MODELLED_ONLY,
    STALE_OR_OFFLINE,
    INSUFFICIENT_DATA
}

@JsonClass(generateAdapter = true)
data class GeoBoundingBox(
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double
) {
    fun contains(lat: Double, lon: Double): Boolean =
        lat in south..north && lon in west..east

    fun centerLat(): Double = (south + north) / 2.0
    fun centerLon(): Double = (west + east) / 2.0
}

/**
 * Measured / modelled urban city-wide pollution baseline for comparing candidate territories.
 * Null metrics explicitly mean missing data (never substituted with zero).
 */
@JsonClass(generateAdapter = true)
data class CityAirBaseline(
    val cityMeanPm25: Float?,
    val cityMeanPm10: Float?,
    val cityMeanNo2: Float?,
    val cityMeanAqi: Int?,
    val sampleCount: Int,
    val stationCount: Int,
    val fetchedAtEpochMs: Long,
    val timestampFormatted: String,
    val isStale: Boolean,
    val isFromOfflineCache: Boolean = false
) {
    val hasSufficientData: Boolean
        get() = sampleCount > 0 && (cityMeanPm25 != null || cityMeanAqi != null || cityMeanPm10 != null)
}

@JsonClass(generateAdapter = true)
data class GreenZoneAirMetrics(
    val pm25: Float?,
    val pm10: Float?,
    val no2: Float?,
    val o3: Float?,
    val so2: Float?,
    val co: Float?,
    val europeanAqi: Int?,
    val usAqi: Int?,
    val deltaVsCityPm25Percent: Float?,
    val deltaVsCityCompositePercent: Float,
    val isBelowCityAverage: Boolean,
    val reliability: DataReliability,
    val sourceDescription: String,
    val nearestStationId: String? = null,
    val nearestStationDistanceKm: Double? = null,
    val ageMinutes: Int? = null,
    val measurementTimestamp: String = ""
)

@JsonClass(generateAdapter = true)
data class GreenZoneUrbanFactors(
    val urbanContextScore: Float,
    val adjacentBuiltUpQuadrants: Int,
    val minDistanceToMajorRoadMeters: Double,
    val minDistanceToWaterMeters: Double?,
    val minDistanceToIndustrialMeters: Double?,
    val hasPedestrianAccess: Boolean,
    val isWaterfront: Boolean,
    val areaHectares: Double,
    val explanationSummary: String
)

/**
 * An interactive ecologically favorable urban territory bounded by real OSM geometry (Polygon / MultiPolygon).
 */
@JsonClass(generateAdapter = true)
data class GreenZone(
    val id: String,
    val name: String,
    val type: GreenZoneType,
    val polygons: List<GreenZonePolygon>,
    val center: LatLonPoint,
    val ecoScore: Int,
    val airMetrics: GreenZoneAirMetrics,
    val urbanFactors: GreenZoneUrbanFactors,
    val osmTagsSummary: String = ""
)

sealed interface GreenZonesUiState {
    object Disabled : GreenZonesUiState
    object Loading : GreenZonesUiState
    data class Ready(
        val zones: List<GreenZone>,
        val cityBaseline: CityAirBaseline,
        val isFromOfflineCache: Boolean = false,
        val statusNote: String? = null
    ) : GreenZonesUiState
    data class InsufficientData(
        val reason: String,
        val cachedZonesFallback: List<GreenZone> = emptyList(),
        val cityBaseline: CityAirBaseline? = null
    ) : GreenZonesUiState
    data class Error(
        val message: String,
        val cachedZonesFallback: List<GreenZone> = emptyList(),
        val cityBaseline: CityAirBaseline? = null
    ) : GreenZonesUiState
}
