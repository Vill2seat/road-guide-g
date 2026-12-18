package com.example.data.repository

import com.example.data.local.LocationPointDao
import com.example.data.local.RouteDao
import com.example.data.local.RouteEntity
import com.example.data.local.RouteSummaryTuple
import com.example.data.local.StayDao
import com.example.data.model.ActivityType
import com.example.data.model.ExposureCategory
import kotlinx.coroutines.flow.Flow

class RouteRepository(
    private val routeDao: RouteDao,
    private val stayDao: StayDao? = null,
    private val locationPointDao: LocationPointDao? = null
) {
    val allRoutes: Flow<List<RouteEntity>> = routeDao.getAllRoutes()
    val allRouteSummaries: Flow<List<RouteSummaryTuple>> = routeDao.getAllRouteSummaries()

    suspend fun getRouteById(id: Long): RouteEntity? = routeDao.getRouteById(id)

    suspend fun getRecentRouteSummariesSync(limit: Int): List<RouteSummaryTuple> =
        routeDao.getRecentRouteSummariesSync(limit)

    suspend fun saveRoute(route: RouteEntity): Long = routeDao.insertRoute(route)

    suspend fun updateRoute(route: RouteEntity) = routeDao.updateRoute(route)

    suspend fun updateRouteActivity(id: Long, activityType: ActivityType) {
        val existing = routeDao.getRouteById(id) ?: return
        routeDao.updateRoute(existing.copy(activityType = activityType))
    }

    suspend fun updateRouteJourneyMetadata(id: Long, journeyId: String, journeyTitle: String) =
        routeDao.updateRouteJourneyMetadata(id, journeyId, journeyTitle)

    suspend fun updateRouteMetadata(
        id: Long,
        title: String,
        activityType: ActivityType,
        endTime: Long,
        durationSeconds: Long,
        distanceMeters: Int,
        avgSpeedKmh: Float,
        exposureScore: Int,
        exposureCategory: ExposureCategory,
        dataCompletenessPercent: Int,
        greenZonePercent: Int,
        roadProximityPercent: Int,
        industrialProximityPercent: Int,
        factorExplanation: String,
        destinationLabel: String,
        journeyId: String,
        journeyTitle: String
    ) = routeDao.updateRouteMetadata(
        id = id,
        title = title,
        activityType = activityType,
        endTime = endTime,
        durationSeconds = durationSeconds,
        distanceMeters = distanceMeters,
        avgSpeedKmh = avgSpeedKmh,
        exposureScore = exposureScore,
        exposureCategory = exposureCategory,
        dataCompletenessPercent = dataCompletenessPercent,
        greenZonePercent = greenZonePercent,
        roadProximityPercent = roadProximityPercent,
        industrialProximityPercent = industrialProximityPercent,
        factorExplanation = factorExplanation,
        destinationLabel = destinationLabel,
        journeyId = journeyId,
        journeyTitle = journeyTitle
    )

    suspend fun upsertRoute(route: RouteEntity): Long {
        return if (route.id > 0L) {
            routeDao.updateRoute(route)
            route.id
        } else {
            routeDao.insertRoute(route)
        }
    }

    suspend fun deleteRoute(route: RouteEntity) = routeDao.deleteRoute(route)

    suspend fun deleteRouteById(id: Long) = routeDao.deleteRouteById(id)

    suspend fun clearAllRoutes() = routeDao.clearAllRoutes()

    suspend fun pruneExpiredRoutes(retentionDays: Int): Int {
        val safeDays = retentionDays.coerceAtLeast(1)
        val cutoff = com.example.domain.CalendarDateHelper.startOfDaysAgoMillis(safeDays)
        val deleted = routeDao.deleteRoutesOlderThan(cutoff)
        stayDao?.deleteStaysOlderThan(cutoff)
        locationPointDao?.deletePointsOlderThan(cutoff)
        return deleted
    }

    suspend fun getCount(): Int = routeDao.getRouteCount()
}
