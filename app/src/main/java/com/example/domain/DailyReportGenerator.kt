package com.example.domain

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.DailyReportEntity
import com.example.data.local.RouteEntity
import com.example.data.local.SharedMoshi
import com.example.data.local.StayEntity
import com.example.data.model.ActivityType
import com.example.data.tracking.DailyReportNotifications
import com.example.data.tracking.TrackingCoordinator
import com.squareup.moshi.Types
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

object DailyReportGenerator {

    private val journeysType = Types.newParameterizedType(List::class.java, DailyJourneySummary::class.java)
    private val journeysAdapter = SharedMoshi.instance.adapter<List<DailyJourneySummary>>(journeysType)
    private val staysType = Types.newParameterizedType(List::class.java, DailyStaySummary::class.java)
    private val staysAdapter = SharedMoshi.instance.adapter<List<DailyStaySummary>>(staysType)

    suspend fun generateOrUpdateReportForDate(
        context: Context,
        dateKey: String,
        timeZone: TimeZone = TimeZone.getDefault(),
        nowMs: Long = System.currentTimeMillis(),
        postNotification: Boolean = false,
        language: AppLanguage = AppLanguage.RUSSIAN
    ): DailyReportEntity {
        val db = AppDatabase.getDatabase(context)
        val coordinator = TrackingCoordinator.getInstance(context)

        // Ensure any unprocessed raw location points from interrupted sessions are accounted for
        // without deleting raw location_points rows!
        coordinator.recoverUnprocessedPointsSync(nowMs)

        val (dayStartMs, dayEndMs) = CalendarDateHelper.dayBoundsForDateKey(dateKey, timeZone)
        val dayRoutes = db.routeDao().getRoutesBetween(dayStartMs, dayEndMs).toMutableList()
        val dayStays = db.stayDao().getStaysOverlapping(dayStartMs, dayEndMs).toMutableList()

        // Include live active stay if not yet flushed into StayDao
        val activeStay = coordinator.currentActiveStaySnapshot()
        if (activeStay != null && activeStay.startTimeMs < dayEndMs && activeStay.endTimeMs >= dayStartMs) {
            val alreadyTracked = dayStays.any { kotlin.math.abs(it.startTime - activeStay.startTimeMs) <= 120_000L }
            if (!alreadyTracked) {
                val (cat, lbl) = PlaceAndJourneyResolver.inferStayCategoryAndLabel(
                    latitude = activeStay.latitude,
                    longitude = activeStay.longitude,
                    startTimeMs = activeStay.startTimeMs,
                    endTimeMs = activeStay.endTimeMs,
                    existingStays = dayStays,
                    language = language,
                    timeZone = timeZone
                )
                dayStays.add(
                    StayEntity(
                        stayUuid = "live_${activeStay.startTimeMs}",
                        label = lbl,
                        category = cat,
                        latitude = activeStay.latitude,
                        longitude = activeStay.longitude,
                        startTime = activeStay.startTimeMs,
                        endTime = activeStay.endTimeMs,
                        durationSeconds = activeStay.durationSeconds,
                        dateKey = dateKey,
                        isActive = true
                    )
                )
            }
        }

        // Group routes into multimodal journeys
        val journeys = PlaceAndJourneyResolver.groupRoutesIntoJourneys(dayRoutes, dayStays, language)

        var walkSec = 0L
        var runSec = 0L
        var bikeSec = 0L
        var carSec = 0L
        var transitSec = 0L
        var totalDistMeters = 0

        for (r in dayRoutes) {
            totalDistMeters += r.distanceMeters
            when (r.activityType) {
                ActivityType.WALK -> walkSec += r.durationSeconds
                ActivityType.RUN -> runSec += r.durationSeconds
                ActivityType.BIKE -> bikeSec += r.durationSeconds
                ActivityType.CAR -> carSec += r.durationSeconds
                ActivityType.TRANSIT -> transitSec += r.durationSeconds
                ActivityType.STATIONARY -> Unit
            }
        }

        // Add any active ongoing movement snapshot not yet persisted as RouteEntity
        val liveSeg = coordinator.currentActiveSegmentSnapshot()
        if (liveSeg != null && liveSeg.startTimeMs in dayStartMs until dayEndMs) {
            val overlapsSaved = dayRoutes.any {
                it.startTime <= liveSeg.endTimeMs && it.endTime >= liveSeg.startTimeMs
            }
            if (!overlapsSaved) {
                totalDistMeters += liveSeg.distanceMeters
                when (liveSeg.activityType) {
                    ActivityType.WALK -> walkSec += liveSeg.durationSeconds
                    ActivityType.RUN -> runSec += liveSeg.durationSeconds
                    ActivityType.BIKE -> bikeSec += liveSeg.durationSeconds
                    ActivityType.CAR -> carSec += liveSeg.durationSeconds
                    ActivityType.TRANSIT -> transitSec += liveSeg.durationSeconds
                    ActivityType.STATIONARY -> Unit
                }
            }
        }

        val staySec = dayStays.sumOf { stay ->
            val clippedStart = stay.startTime.coerceAtLeast(dayStartMs)
            val clippedEnd = stay.endTime.coerceAtMost(dayEndMs)
            ((clippedEnd - clippedStart) / 1000L).coerceAtLeast(0L)
        }

        val walkMin = (walkSec / 60.0).roundToInt()
        val runMin = (runSec / 60.0).roundToInt()
        val bikeMin = (bikeSec / 60.0).roundToInt()
        val carMin = (carSec / 60.0).roundToInt()
        val transitMin = (transitSec / 60.0).roundToInt()
        val stayMin = (staySec / 60.0).roundToInt()
        val tripCount = journeys.count { grp ->
            grp.segments.any { it.activityType != ActivityType.STATIONARY }
        }

        val journeySummaries = journeys.map { grp ->
            DailyJourneySummary(
                journeyId = grp.journeyId,
                title = grp.title,
                originLabel = grp.originLabel,
                destinationLabel = grp.destinationLabel,
                startTimeMs = grp.startTimeMs,
                endTimeMs = grp.endTimeMs,
                durationMinutes = (grp.totalDurationSeconds / 60.0).roundToInt().coerceAtLeast(1),
                distanceMeters = grp.totalDistanceMeters,
                segments = grp.segments.map { seg ->
                    DailyJourneySegmentSummary(
                        activityType = seg.activityType.name,
                        title = seg.activityType.toShortDisplayRu(),
                        startTimeMs = seg.startTime,
                        endTimeMs = seg.endTime,
                        durationMinutes = (seg.durationSeconds / 60.0).roundToInt().coerceAtLeast(1),
                        distanceMeters = seg.distanceMeters
                    )
                }
            )
        }

        val staySummaries = dayStays.map { stay ->
            DailyStaySummary(
                stayUuid = stay.stayUuid,
                label = stay.label,
                category = stay.category,
                startTimeMs = stay.startTime,
                endTimeMs = stay.endTime,
                durationMinutes = (stay.durationSeconds / 60.0).roundToInt().coerceAtLeast(1),
                latitude = stay.latitude,
                longitude = stay.longitude
            )
        }

        val summaryText = buildSummaryText(
            walkMin = walkMin,
            runMin = runMin,
            bikeMin = bikeMin,
            carMin = carMin,
            transitMin = transitMin,
            stayCount = staySummaries.size,
            tripCount = tripCount,
            totalDistMeters = totalDistMeters
        )

        val existing = db.dailyReportDao().getReportByDateKey(dateKey)
        val alreadyNotified = existing?.notified == true

        var entity = DailyReportEntity(
            dateKey = dateKey,
            generatedAtMs = existing?.generatedAtMs ?: nowMs,
            lastUpdatedAtMs = nowMs,
            walkingMinutes = walkMin,
            runningMinutes = runMin,
            cyclingMinutes = bikeMin,
            drivingMinutes = carMin,
            transitMinutes = transitMin,
            stayMinutes = stayMin,
            tripCount = tripCount,
            totalDistanceMeters = totalDistMeters,
            summaryText = summaryText,
            journeysJson = journeysAdapter.toJson(journeySummaries),
            staysJson = staysAdapter.toJson(staySummaries),
            notified = alreadyNotified
        )
        db.dailyReportDao().upsertReport(entity)

        if (postNotification && !alreadyNotified) {
            val posted = DailyReportNotifications.showDailyReportNotification(context, entity)
            if (posted) {
                db.dailyReportDao().markNotified(dateKey)
                entity = entity.copy(notified = true)
            }
        }
        return entity
    }

    /**
     * Checks today (if local time >= 22:00) and the previous 2 days for any missing daily reports
     * caused by the phone being powered off or killed at 22:00, and generates catch-up reports.
     */
    suspend fun checkAndGenerateMissedReportsIfNeeded(
        context: Context,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        postCatchUpNotification: Boolean = false
    ): List<DailyReportEntity> {
        val db = AppDatabase.getDatabase(context)
        val generated = mutableListOf<DailyReportEntity>()

        val calNow = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val hourNow = calNow.get(Calendar.HOUR_OF_DAY)

        // Check daysAgo = 0 (only if >= 22:00), 1, 2
        val candidateDaysAgo = buildList {
            if (hourNow >= 22) add(0)
            add(1)
            add(2)
        }

        for (daysAgo in candidateDaysAgo) {
            val dayStart = CalendarDateHelper.startOfDaysAgoMillis(daysAgo, nowMs, timeZone)
            val dateKey = CalendarDateHelper.formatDateKey(dayStart, timeZone)
            val existing = db.dailyReportDao().getReportByDateKey(dateKey)

            val (_, dayEnd) = CalendarDateHelper.dayBoundsForDateKey(dateKey, timeZone)
            val hasRoutes = db.routeDao().getRoutesBetween(dayStart, dayEnd).isNotEmpty()
            val hasStays = db.stayDao().getStaysOverlapping(dayStart, dayEnd).isNotEmpty()
            val hasPoints = db.locationPointDao().getPointsByDateKey(dateKey).isNotEmpty()

            if (existing == null && (daysAgo == 0 || hasRoutes || hasStays || hasPoints)) {
                val report = generateOrUpdateReportForDate(
                    context = context,
                    dateKey = dateKey,
                    timeZone = timeZone,
                    nowMs = nowMs,
                    postNotification = postCatchUpNotification
                )
                generated.add(report)
            } else if (existing != null && daysAgo == 0 && (hasRoutes || hasStays)) {
                // Refresh today's report if evening movements occurred after 22:00
                val latestActivityMs = maxOf(
                    db.routeDao().getRoutesBetween(dayStart, dayEnd).maxOfOrNull { it.endTime } ?: 0L,
                    db.stayDao().getStaysOverlapping(dayStart, dayEnd).maxOfOrNull { it.endTime } ?: 0L
                )
                if (latestActivityMs > existing.lastUpdatedAtMs) {
                    val updated = generateOrUpdateReportForDate(
                        context = context,
                        dateKey = dateKey,
                        timeZone = timeZone,
                        nowMs = nowMs,
                        postNotification = false
                    )
                    generated.add(updated)
                }
            }
        }
        return generated
    }

    fun parseJourneys(json: String): List<DailyJourneySummary> {
        if (json.isBlank()) return emptyList()
        return runCatching { journeysAdapter.fromJson(json) }.getOrNull().orEmpty()
    }

    fun parseStays(json: String): List<DailyStaySummary> {
        if (json.isBlank()) return emptyList()
        return runCatching { staysAdapter.fromJson(json) }.getOrNull().orEmpty()
    }

    private fun buildSummaryText(
        walkMin: Int,
        runMin: Int,
        bikeMin: Int,
        carMin: Int,
        transitMin: Int,
        stayCount: Int,
        tripCount: Int,
        totalDistMeters: Int
    ): String {
        val parts = mutableListOf<String>()
        if (walkMin > 0) parts.add("Пешком $walkMin мин")
        if (runMin > 0) parts.add("Бег $runMin мин")
        if (bikeMin > 0) parts.add("Вело $bikeMin мин")
        if (transitMin > 0) parts.add("Транспорт $transitMin мин")
        if (carMin > 0) parts.add("Авто $carMin мин")
        if (tripCount > 0) parts.add("Поездок: $tripCount")
        if (totalDistMeters > 0) {
            parts.add(String.format(Locale.US, "%.1f км", totalDistMeters / 1000f))
        }
        if (parts.isEmpty()) {
            return if (stayCount > 0) {
                "Стационарный день • Пребываний: $stayCount • 0.0 км"
            } else {
                "Перемещения за день не зафиксированы"
            }
        }
        return parts.joinToString(" · ")
    }
}
