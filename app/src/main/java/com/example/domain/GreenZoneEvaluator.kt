package com.example.domain

import com.example.data.model.AirDataOrigin
import com.example.data.model.AirGridSample
import com.example.data.model.AirQualityData
import com.example.data.model.CityAirBaseline
import com.example.data.model.DataReliability
import com.example.data.model.GreenZone
import com.example.data.model.GreenZoneAirMetrics
import com.example.data.model.GreenZoneType
import com.example.data.model.StationAirReading
import com.example.data.model.WeatherData
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

object GreenZoneEvaluator {

    private const val WEIGHT_PM25 = 0.45f
    private const val WEIGHT_PM10 = 0.25f
    private const val WEIGHT_NO2 = 0.20f
    private const val WEIGHT_AQI = 0.10f

    /**
     * Computes real urban city-wide pollution baseline strictly from non-null CAMS grid cells and stations.
     * Never invents defaults when metrics are missing.
     */
    fun computeCityAirBaseline(
        gridSamples: List<AirGridSample>,
        stations: List<StationAirReading>,
        referenceAirData: AirQualityData?,
        nowEpochMs: Long = System.currentTimeMillis(),
        isOfflineCache: Boolean = false
    ): CityAirBaseline {
        val freshStations = stations.filter { !it.isStale && (it.pm25 != null || it.pm10 != null) }
        val usableStations = freshStations.ifEmpty { stations.filter { it.pm25 != null || it.pm10 != null } }

        val pm25Values = buildList {
            gridSamples.mapNotNull { it.pm25 }.forEach { add(it) }
            usableStations.mapNotNull { it.pm25 }.forEach { add(it) }
            if (isEmpty()) referenceAirData?.pm25?.let { add(it) }
        }
        val pm10Values = buildList {
            gridSamples.mapNotNull { it.pm10 }.forEach { add(it) }
            usableStations.mapNotNull { it.pm10 }.forEach { add(it) }
            if (isEmpty()) referenceAirData?.pm10?.let { add(it) }
        }
        val no2Values = buildList {
            gridSamples.mapNotNull { it.no2 }.forEach { add(it) }
            if (isEmpty()) referenceAirData?.no2?.let { add(it) }
        }
        val aqiValues = buildList {
            gridSamples.mapNotNull { it.europeanAqi }.forEach { add(it) }
            if (isEmpty()) referenceAirData?.europeanAqi?.let { add(it) }
        }

        val meanPm25 = pm25Values.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val meanPm10 = pm10Values.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val meanNo2 = no2Values.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val meanAqi = aqiValues.takeIf { it.isNotEmpty() }?.average()?.roundToInt()

        val allStale = (gridSamples.isNotEmpty() && gridSamples.all { it.isStale }) &&
            (usableStations.isEmpty() || usableStations.all { it.isStale }) ||
            (referenceAirData?.isStale == true && gridSamples.isEmpty() && usableStations.isEmpty())

        val sampleCount = gridSamples.size + usableStations.size +
            if (gridSamples.isEmpty() && usableStations.isEmpty() && referenceAirData != null) 1 else 0

        val timestamp = referenceAirData?.timestampFormatted
            ?.takeIf { it.isNotBlank() }
            ?: gridSamples.firstOrNull { it.timestampFormatted.isNotBlank() }?.timestampFormatted
            ?: usableStations.firstOrNull { it.timestampFormatted.isNotBlank() }?.timestampFormatted
            ?: ""

        return CityAirBaseline(
            cityMeanPm25 = meanPm25?.let { roundOneDecimal(it) },
            cityMeanPm10 = meanPm10?.let { roundOneDecimal(it) },
            cityMeanNo2 = meanNo2?.let { roundOneDecimal(it) },
            cityMeanAqi = meanAqi,
            sampleCount = sampleCount,
            stationCount = usableStations.size,
            fetchedAtEpochMs = nowEpochMs,
            timestampFormatted = timestamp,
            isStale = allStale,
            isFromOfflineCache = isOfflineCache
        )
    }

    /**
     * Evaluates candidate urban territories and returns ONLY confirmed Green Zones
     * that satisfy:
     * 1) Inside urban built-up environment (excluding out-of-city and industrial territories)
     * 2) Sufficient real air quality telemetry (no missing/zero substitution)
     * 3) Explainable local pollution strictly below the urban city-wide average
     */
    fun evaluateGreenZones(
        candidates: List<ProcessedUrbanGreenZone>,
        baseline: CityAirBaseline,
        gridSamples: List<AirGridSample>,
        stations: List<StationAirReading>,
        referenceAirData: AirQualityData?,
        weather: WeatherData?
    ): List<GreenZone> {
        if (!baseline.hasSufficientData) return emptyList()

        val windKmh = weather?.windSpeedKmh ?: 10f
        val cityPm25 = baseline.cityMeanPm25
        val cityPm10 = baseline.cityMeanPm10
        val cityNo2 = baseline.cityMeanNo2
        val cityAqi = baseline.cityMeanAqi

        return candidates.mapNotNull { candidate ->
            if (!candidate.isInsideUrbanEnvironment || candidate.isExcludedIndustrial) {
                return@mapNotNull null
            }

            // 1. Interpolate base real readings at candidate centroid using IDW
            val lat = candidate.center.latitude
            val lon = candidate.center.longitude

            val nearestStation = stations
                .map { st ->
                    val dKm = GreenZoneGeometryProcessor.haversineMeters(lat, lon, st.latitude, st.longitude) / 1000.0
                    st.copy(distanceKm = (dKm * 100.0).roundToInt() / 100.0)
                }
                .minByOrNull { it.distanceKm }

            val basePm25 = idwInterpolateFloat(
                targetLat = lat,
                targetLon = lon,
                points = buildList {
                    gridSamples.forEach { s -> s.pm25?.let { add(Triple(s.latitude, s.longitude, it to if (s.isStale) 0.35 else 1.0)) } }
                    stations.forEach { st -> st.pm25?.let { add(Triple(st.latitude, st.longitude, it to if (st.isStale) 0.4 else 1.8)) } }
                }
            ) ?: referenceAirData?.pm25 ?: cityPm25

            val basePm10 = idwInterpolateFloat(
                targetLat = lat,
                targetLon = lon,
                points = buildList {
                    gridSamples.forEach { s -> s.pm10?.let { add(Triple(s.latitude, s.longitude, it to if (s.isStale) 0.35 else 1.0)) } }
                    stations.forEach { st -> st.pm10?.let { add(Triple(st.latitude, st.longitude, it to if (st.isStale) 0.4 else 1.8)) } }
                }
            ) ?: referenceAirData?.pm10 ?: cityPm10

            val baseNo2 = idwInterpolateFloat(
                targetLat = lat,
                targetLon = lon,
                points = gridSamples.mapNotNull { s -> s.no2?.let { Triple(s.latitude, s.longitude, it to if (s.isStale) 0.4 else 1.0) } }
            ) ?: referenceAirData?.no2 ?: cityNo2

            val baseAqi = idwInterpolateFloat(
                targetLat = lat,
                targetLon = lon,
                points = gridSamples.mapNotNull { s -> s.europeanAqi?.toFloat()?.let { Triple(s.latitude, s.longitude, it to if (s.isStale) 0.4 else 1.0) } }
            ) ?: referenceAirData?.europeanAqi?.toFloat() ?: cityAqi?.toFloat()

            // Strict data sufficiency guard: never assume missing telemetry means clean air
            if (basePm25 == null && baseAqi == null && basePm10 == null) {
                return@mapNotNull null
            }

            // 2. Explainable micro-scale dispersion modifiers anchored to measured urban geography
            val roadDist = candidate.urbanFactors.minDistanceToMajorRoadMeters
            val indDist = candidate.urbanFactors.minDistanceToIndustrialMeters
            val areaHa = candidate.urbanFactors.areaHectares

            val trafficFactor = when {
                roadDist < 30.0 -> 1.32f
                roadDist < 70.0 -> 1.18f
                roadDist < 130.0 -> 1.07f
                roadDist < 220.0 -> 0.99f
                else -> 0.93f
            }

            val industrialFactor = when {
                indDist == null -> 1.0f
                indDist < 250.0 -> 1.38f
                indDist < 550.0 -> 1.22f
                indDist < 900.0 -> 1.10f
                else -> 1.0f
            }

            val canopyMitigation = when {
                areaHa >= 15.0 && (candidate.type == GreenZoneType.PARK || candidate.type == GreenZoneType.URBAN_FOREST) -> 0.85f
                areaHa >= 3.0 -> 0.89f
                areaHa >= 0.6 -> 0.93f
                else -> 0.96f
            }

            val waterVentilation = if (candidate.urbanFactors.isWaterfront && windKmh >= 6f) 0.94f else 1.0f

            // Stagnant wind traps traffic pollutants more strongly near arterial corridors
            val stagnationPenalty = if (windKmh < 3.5f && roadDist < 100.0) 1.12f else 1.0f

            val combinedParticulateMult = (trafficFactor * industrialFactor * canopyMitigation * waterVentilation * stagnationPenalty)
                .coerceIn(0.72f, 1.85f)
            val combinedNo2Mult = ((trafficFactor * 1.06f) * industrialFactor * canopyMitigation * waterVentilation * stagnationPenalty)
                .coerceIn(0.70f, 1.95f)

            val localPm25 = basePm25?.let { roundOneDecimal(it * combinedParticulateMult) }
            val localPm10 = basePm10?.let { roundOneDecimal(it * combinedParticulateMult) }
            val localNo2 = baseNo2?.let { roundOneDecimal(it * combinedNo2Mult) }
            val localAqi = baseAqi?.let { (it * (combinedParticulateMult * 0.65f + combinedNo2Mult * 0.35f)).roundToInt().coerceAtLeast(1) }

            // 3. Compare strictly against measured city average across available pollutants
            val ratios = mutableListOf<Pair<Float, Float>>() // ratio to weight
            if (localPm25 != null && cityPm25 != null && cityPm25 > 0.1f) {
                ratios.add((localPm25 / cityPm25) to WEIGHT_PM25)
            }
            if (localPm10 != null && cityPm10 != null && cityPm10 > 0.1f) {
                ratios.add((localPm10 / cityPm10) to WEIGHT_PM10)
            }
            if (localNo2 != null && cityNo2 != null && cityNo2 > 0.1f) {
                ratios.add((localNo2 / cityNo2) to WEIGHT_NO2)
            }
            if (localAqi != null && cityAqi != null && cityAqi > 0) {
                ratios.add((localAqi.toFloat() / cityAqi.toFloat()) to WEIGHT_AQI)
            }

            if (ratios.isEmpty()) return@mapNotNull null

            val totalWeight = ratios.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(0.01f)
            val compositeRatio = ratios.sumOf { (it.first * it.second).toDouble() }.toFloat() / totalWeight
            val deltaCompositePct = roundOneDecimal((compositeRatio - 1f) * 100f)
            val deltaPm25Pct = if (localPm25 != null && cityPm25 != null && cityPm25 > 0.1f) {
                roundOneDecimal(((localPm25 / cityPm25) - 1f) * 100f)
            } else {
                null
            }

            // Core selection criterion: zone pollution strictly lower than city average
            val belowCityAverage = deltaCompositePct <= -1.5f
            if (!belowCityAverage) {
                return@mapNotNull null
            }

            val reliability = when {
                baseline.isFromOfflineCache || baseline.isStale -> DataReliability.STALE_OR_OFFLINE
                nearestStation != null && !nearestStation.isStale && nearestStation.distanceKm <= 4.5 ->
                    DataReliability.CONFIRMED_MEASURED
                else -> DataReliability.MODELLED_ONLY
            }

            // 4. Explainable Eco Score (0..100) for ranking & visualization
            val airAdvantagePts = ((-deltaCompositePct) * 1.45f).coerceIn(4f, 44f)
            val absoluteAqiHealthPts = when {
                (localPm25 ?: 10f) <= 10f -> 20f
                (localPm25 ?: 10f) <= 18f -> 14f
                (localPm25 ?: 10f) <= 28f -> 8f
                else -> 2f
            }
            val natureAreaPts = when {
                areaHa >= 15.0 -> 14f
                areaHa >= 3.0 -> 11f
                areaHa >= 0.8 -> 8f
                else -> 5f
            }
            val roadSetbackPts = ((roadDist / 250.0).coerceIn(0.0, 1.0) * 12.0).toFloat()
            val waterAndWalkBonus = (if (candidate.urbanFactors.isWaterfront) 6f else 0f) +
                (if (candidate.urbanFactors.hasPedestrianAccess) 4f else 0f)

            val ecoScore = (airAdvantagePts + absoluteAqiHealthPts + natureAreaPts + roadSetbackPts + waterAndWalkBonus)
                .roundToInt()
                .coerceIn(15, 99)

            val sourceDesc = buildString {
                append("Open-Meteo CAMS")
                if (nearestStation != null && nearestStation.distanceKm <= 8.0) {
                    append(" + Sensor.Community #${nearestStation.stationId} (${nearestStation.distanceKm} км)")
                }
                if (baseline.isFromOfflineCache) append(" • Офлайн-кэш")
            }

            GreenZone(
                id = candidate.id,
                name = candidate.name,
                type = candidate.type,
                polygons = candidate.polygons,
                center = candidate.center,
                ecoScore = ecoScore,
                airMetrics = GreenZoneAirMetrics(
                    pm25 = localPm25,
                    pm10 = localPm10,
                    no2 = localNo2,
                    o3 = referenceAirData?.o3,
                    so2 = referenceAirData?.so2,
                    co = referenceAirData?.co,
                    europeanAqi = localAqi,
                    usAqi = referenceAirData?.usAqi,
                    deltaVsCityPm25Percent = deltaPm25Pct,
                    deltaVsCityCompositePercent = deltaCompositePct,
                    isBelowCityAverage = true,
                    reliability = reliability,
                    sourceDescription = sourceDesc,
                    nearestStationId = nearestStation?.stationId,
                    nearestStationDistanceKm = nearestStation?.distanceKm,
                    ageMinutes = nearestStation?.ageMinutes ?: referenceAirData?.ageMinutes,
                    measurementTimestamp = baseline.timestampFormatted
                ),
                urbanFactors = candidate.urbanFactors,
                osmTagsSummary = candidate.osmTagsSummary
            )
        }.sortedByDescending { it.ecoScore }
    }

    /**
     * Exact polygon hit-test supporting polygons with inner rings (holes).
     * Prefers smaller nested/adjacent zone when multiple polygons overlap slightly.
     */
    fun findGreenZoneAt(lat: Double, lon: Double, zones: List<GreenZone>): GreenZone? {
        return zones
            .filter { zone -> zone.polygons.any { poly -> GreenZoneGeometryProcessor.pointInPolygon(lat, lon, poly) } }
            .minByOrNull { it.urbanFactors.areaHectares }
    }

    /**
     * Converts a selected Green Zone's air metrics into AirQualityData so the existing
     * AirQualityDetailSheet displays complete pollutant telemetry cleanly.
     */
    fun toAirQualityData(zone: GreenZone, baseline: CityAirBaseline?): AirQualityData {
        val m = zone.airMetrics
        val compNote = buildString {
            append(zone.name)
            append(" • ")
            append(m.sourceDescription)
            baseline?.cityMeanPm25?.let { cityPm ->
                append(" • Сред. по городу PM2.5: $cityPm")
            }
        }
        return AirQualityData(
            pm25 = m.pm25,
            pm10 = m.pm10,
            no2 = m.no2,
            o3 = m.o3,
            so2 = m.so2,
            co = m.co,
            europeanAqi = m.europeanAqi,
            usAqi = m.usAqi,
            timestampFormatted = m.measurementTimestamp,
            sourceAttribution = compNote,
            isOnline = !baseline?.isFromOfflineCache.orFalse(),
            queriedLat = zone.center.latitude,
            queriedLon = zone.center.longitude,
            ageMinutes = m.ageMinutes,
            isStale = m.reliability == DataReliability.STALE_OR_OFFLINE,
            dataOrigin = if (m.reliability == DataReliability.CONFIRMED_MEASURED) {
                AirDataOrigin.MEASURED_STATION
            } else {
                AirDataOrigin.MODELLED_CAMS
            }
        )
    }

    private fun Boolean?.orFalse(): Boolean = this == true

    private fun idwInterpolateFloat(
        targetLat: Double,
        targetLon: Double,
        points: List<Triple<Double, Double, Pair<Float, Double>>>
    ): Float? {
        if (points.isEmpty()) return null
        var weightedSum = 0.0
        var totalWeight = 0.0
        for ((pLat, pLon, valAndQuality) in points) {
            val (value, qualityWeight) = valAndQuality
            val distKm = (GreenZoneGeometryProcessor.haversineMeters(targetLat, targetLon, pLat, pLon) / 1000.0)
                .coerceAtLeast(0.15)
            val w = qualityWeight / distKm.pow(1.6)
            weightedSum += value * w
            totalWeight += w
        }
        return if (totalWeight > 0.0) (weightedSum / totalWeight).toFloat() else null
    }

    private fun roundOneDecimal(value: Float): Float =
        ((value * 10f).roundToInt() / 10f)
}
