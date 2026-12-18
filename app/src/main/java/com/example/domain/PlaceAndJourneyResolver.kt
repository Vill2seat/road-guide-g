package com.example.domain

import com.example.data.local.RouteEntity
import com.example.data.local.RouteSummaryTuple
import com.example.data.local.StayEntity
import com.example.data.model.ActivityType
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

data class JourneySegmentItem(
    val routeId: Long,
    val activityType: ActivityType,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val durationSeconds: Long,
    val distanceMeters: Int
)

data class GroupedJourney(
    val journeyId: String,
    val title: String,
    val originLabel: String,
    val destinationLabel: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val totalDurationSeconds: Long,
    val totalDistanceMeters: Int,
    val segments: List<RouteEntity>
)

data class GroupedSummaryJourney(
    val journeyId: String,
    val title: String,
    val originLabel: String,
    val destinationLabel: String,
    val startTimeMs: Long,
    val endTimeMs: Long,
    val totalDurationSeconds: Long,
    val totalDistanceMeters: Int,
    val segments: List<RouteSummaryTuple>
)

object PlaceAndJourneyResolver {

    const val CATEGORY_HOME = "HOME"
    const val CATEGORY_WORK = "WORK"
    const val CATEGORY_PLACE = "PLACE"

    private const val PLACE_RADIUS_METERS = 220.0
    private const val MAX_JOURNEY_TRANSFER_GAP_MS = 20 * 60_000L

    fun inferStayCategoryAndLabel(
        latitude: Double,
        longitude: Double,
        startTimeMs: Long,
        endTimeMs: Long,
        existingStays: List<StayEntity>,
        language: AppLanguage = AppLanguage.RUSSIAN,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<String, String> {
        // Reuse existing labeled stay within radius if already categorized as HOME/WORK
        val nearbyKnown = existingStays.firstOrNull {
            MovementSegmentationEngine.haversineMeters(latitude, longitude, it.latitude, it.longitude) <= PLACE_RADIUS_METERS &&
                (it.category == CATEGORY_HOME || it.category == CATEGORY_WORK)
        }
        if (nearbyKnown != null) {
            return nearbyKnown.category to localizedCategoryLabel(nearbyKnown.category, language)
        }

        val durHours = ((endTimeMs - startTimeMs).coerceAtLeast(0L)) / 3_600_000.0
        val startCal = Calendar.getInstance(timeZone).apply { timeInMillis = startTimeMs }
        val endCal = Calendar.getInstance(timeZone).apply { timeInMillis = endTimeMs }
        val startHour = startCal.get(Calendar.HOUR_OF_DAY)
        val endHour = endCal.get(Calendar.HOUR_OF_DAY)

        val overlapsNight = startHour >= 22 || endHour <= 6 || (startHour <= 6 && durHours >= 3.0)
        val isDaytimeWorkWindow = startHour in 7..13 && endHour in 14..21 && durHours >= 3.0

        val hasExistingHome = existingStays.any { it.category == CATEGORY_HOME }
        val category = when {
            overlapsNight -> CATEGORY_HOME
            isDaytimeWorkWindow -> CATEGORY_WORK
            durHours >= 6.0 && !hasExistingHome -> CATEGORY_HOME
            durHours >= 4.0 -> CATEGORY_WORK
            else -> CATEGORY_PLACE
        }
        return category to localizedCategoryLabel(category, language)
    }

    fun localizedCategoryLabel(category: String, language: AppLanguage): String = when (category) {
        CATEGORY_HOME -> if (language == AppLanguage.RUSSIAN) "Дом" else "Home"
        CATEGORY_WORK -> if (language == AppLanguage.RUSSIAN) "Работа" else "Work"
        else -> if (language == AppLanguage.RUSSIAN) "Место" else "Place"
    }

    fun resolveEndpointLabel(
        lat: Double,
        lon: Double,
        stays: List<StayEntity>,
        fallback: String,
        language: AppLanguage = AppLanguage.RUSSIAN
    ): String {
        val matched = stays.minByOrNull {
            MovementSegmentationEngine.haversineMeters(lat, lon, it.latitude, it.longitude)
        }
        if (matched != null && MovementSegmentationEngine.haversineMeters(lat, lon, matched.latitude, matched.longitude) <= PLACE_RADIUS_METERS) {
            return if (matched.label.isNotBlank()) matched.label else localizedCategoryLabel(matched.category, language)
        }
        return fallback
    }

    /**
     * Groups sequential multimodal RouteEntity segments (e.g. Walk -> Wait -> Bus -> Walk)
     * belonging to the same continuous journey into unified origin -> destination trips.
     */
    fun groupRoutesIntoJourneys(
        routes: List<RouteEntity>,
        stays: List<StayEntity> = emptyList(),
        language: AppLanguage = AppLanguage.RUSSIAN
    ): List<GroupedJourney> {
        if (routes.isEmpty()) return emptyList()
        val sorted = routes.sortedBy { it.startTime }
        val buckets = mutableListOf<MutableList<RouteEntity>>()

        for (seg in sorted) {
            val currentBucket = buckets.lastOrNull()
            if (currentBucket == null) {
                buckets.add(mutableListOf(seg))
                continue
            }
            val prev = currentBucket.last()
            val gapMs = (seg.startTime - prev.endTime).coerceAtLeast(0L)
            val samePersistedJourney = seg.journeyId.isNotBlank() && seg.journeyId == prev.journeyId
            val hasLongIntermediateStay = stays.any { stay ->
                stay.durationSeconds >= 30 * 60L &&
                    stay.startTime >= prev.endTime - 60_000L &&
                    stay.endTime <= seg.startTime + 60_000L
            }
            val spatiallyContinuous = if (prev.points.isNotEmpty() && seg.points.isNotEmpty()) {
                val pEnd = prev.points.last()
                val sStart = seg.points.first()
                MovementSegmentationEngine.haversineMeters(pEnd.latitude, pEnd.longitude, sStart.latitude, sStart.longitude) <= 350.0
            } else {
                true
            }
            val sameDay = CalendarDateHelper.formatDateKey(prev.startTime) == CalendarDateHelper.formatDateKey(seg.startTime)

            if (samePersistedJourney || (sameDay && gapMs <= MAX_JOURNEY_TRANSFER_GAP_MS && !hasLongIntermediateStay && spatiallyContinuous)) {
                currentBucket.add(seg)
            } else {
                buckets.add(mutableListOf(seg))
            }
        }

        return buckets.map { group ->
            val first = group.first()
            val last = group.last()
            val jId = group.firstOrNull { it.journeyId.isNotBlank() }?.journeyId
                ?: "journey_${first.startTime}_${UUID.nameUUIDFromBytes("${first.id}_${first.startTime}".toByteArray()).toString().take(8)}"

            val origin = first.originLabel.ifBlank {
                first.points.firstOrNull()?.let { pt ->
                    resolveEndpointLabel(
                        pt.latitude,
                        pt.longitude,
                        stays,
                        fallback = if (language == AppLanguage.RUSSIAN) "Отправление" else "Origin",
                        language = language
                    )
                } ?: if (language == AppLanguage.RUSSIAN) "Отправление" else "Origin"
            }

            val destination = last.destinationLabel.ifBlank {
                last.points.lastOrNull()?.let { pt ->
                    resolveEndpointLabel(
                        pt.latitude,
                        pt.longitude,
                        stays,
                        fallback = if (language == AppLanguage.RUSSIAN) "Прибытие" else "Destination",
                        language = language
                    )
                } ?: if (language == AppLanguage.RUSSIAN) "Прибытие" else "Destination"
            }

            val totalDurSec = ((last.endTime - first.startTime) / 1000L)
                .coerceAtLeast(group.sumOf { it.durationSeconds })
            val totalDist = group.sumOf { it.distanceMeters }
            val title = first.journeyTitle.ifBlank { "$origin → $destination" }

            GroupedJourney(
                journeyId = jId,
                title = title,
                originLabel = origin,
                destinationLabel = destination,
                startTimeMs = first.startTime,
                endTimeMs = last.endTime,
                totalDurationSeconds = totalDurSec,
                totalDistanceMeters = totalDist,
                segments = group
            )
        }
    }

    /**
     * Lightweight journey grouping over RouteSummaryTuple rows without loading points/segments JSON blobs.
     */
    fun groupSummariesIntoJourneys(
        routes: List<RouteSummaryTuple>,
        stays: List<StayEntity> = emptyList(),
        language: AppLanguage = AppLanguage.RUSSIAN
    ): List<GroupedSummaryJourney> {
        if (routes.isEmpty()) return emptyList()
        val sorted = routes.sortedBy { it.startTime }
        val buckets = mutableListOf<MutableList<RouteSummaryTuple>>()

        for (seg in sorted) {
            val currentBucket = buckets.lastOrNull()
            if (currentBucket == null) {
                buckets.add(mutableListOf(seg))
                continue
            }
            val prev = currentBucket.last()
            val gapMs = (seg.startTime - prev.endTime).coerceAtLeast(0L)
            val samePersistedJourney = seg.journeyId.isNotBlank() && seg.journeyId == prev.journeyId
            val hasLongIntermediateStay = stays.any { stay ->
                stay.durationSeconds >= 30 * 60L &&
                    stay.startTime >= prev.endTime - 60_000L &&
                    stay.endTime <= seg.startTime + 60_000L
            }
            val sameDay = CalendarDateHelper.formatDateKey(prev.startTime) == CalendarDateHelper.formatDateKey(seg.startTime)

            if (samePersistedJourney || (sameDay && gapMs <= MAX_JOURNEY_TRANSFER_GAP_MS && !hasLongIntermediateStay)) {
                currentBucket.add(seg)
            } else {
                buckets.add(mutableListOf(seg))
            }
        }

        return buckets.map { group ->
            val first = group.first()
            val last = group.last()
            val jId = group.firstOrNull { it.journeyId.isNotBlank() }?.journeyId
                ?: "journey_${first.startTime}_${UUID.nameUUIDFromBytes("${first.id}_${first.startTime}".toByteArray()).toString().take(8)}"

            val origin = first.originLabel.ifBlank {
                if (language == AppLanguage.RUSSIAN) "Отправление" else "Origin"
            }
            val destination = last.destinationLabel.ifBlank {
                if (language == AppLanguage.RUSSIAN) "Прибытие" else "Destination"
            }
            val totalDurSec = ((last.endTime - first.startTime) / 1000L)
                .coerceAtLeast(group.sumOf { it.durationSeconds })
            val totalDist = group.sumOf { it.distanceMeters }
            val title = first.journeyTitle.ifBlank { "$origin → $destination" }

            GroupedSummaryJourney(
                journeyId = jId,
                title = title,
                originLabel = origin,
                destinationLabel = destination,
                startTimeMs = first.startTime,
                endTimeMs = last.endTime,
                totalDurationSeconds = totalDurSec,
                totalDistanceMeters = totalDist,
                segments = group
            )
        }
    }
}
