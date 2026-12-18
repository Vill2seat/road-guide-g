package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Build
import android.os.Looper
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.ApiClient
import com.example.data.local.AppDatabase
import com.example.data.local.RouteEntity
import com.example.data.model.ActivityType
import com.example.data.model.ExposureCategory
import com.example.data.model.RoutePoint
import com.example.data.tracking.TrackingCoordinator
import com.example.domain.AppLanguage
import com.example.domain.GpsLocationTracker
import com.example.domain.PlaceAndJourneyResolver
import com.example.domain.UserLocation
import com.example.service.LocationTrackingService
import com.example.ui.MainViewModel
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.RouteDetailDialog
import com.example.ui.theme.MyApplicationTheme
import com.google.android.gms.location.LocationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class EnergyOptimizationAuditFixTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("road_guide_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        TrackingCoordinator.getInstance(app).resetInMemoryStateForTesting()
        runBlocking {
            val db = AppDatabase.getDatabase(app)
            db.routeDao().clearAllRoutes()
            db.locationPointDao().clearAll()
            db.stayDao().clearAll()
            db.dailyReportDao().clearAll()
        }
    }

    @After
    fun tearDown() {
        TrackingCoordinator.getInstance(app).locationTracker.stopGps()
        TrackingCoordinator.getInstance(app).resetInMemoryStateForTesting()
        ApiClient.resetTestOverrides()
    }

    private fun awaitMainCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    @Test
    fun batchedGpsLocationResultProcessesAllIntermediatePointsInChronologicalOrder() {
        val tracker = GpsLocationTracker(app)
        val received = mutableListOf<UserLocation>()

        val baseMs = 1_796_700_000_000L
        val l1 = Location("fused").apply {
            latitude = 55.7950
            longitude = 49.1050
            time = baseMs + 5_000L
            speed = 1.4f
            accuracy = 5f
        }
        val l2 = Location("fused").apply {
            latitude = 55.7960
            longitude = 49.1060
            time = baseMs + 15_000L
            speed = 1.5f
            accuracy = 5f
        }
        val l3 = Location("fused").apply {
            latitude = 55.7970
            longitude = 49.1070
            time = baseMs + 25_000L
            speed = 1.6f
            accuracy = 4f
        }

        // Pass unsorted batch to verify chronological sorting & zero dropped points
        val result = LocationResult.create(listOf(l3, l1, l2))
        tracker.processFusedLocationResult(result) { loc ->
            received.add(loc)
        }

        assertEquals(3, received.size)
        assertEquals(baseMs + 5_000L, received[0].timestamp)
        assertEquals(baseMs + 15_000L, received[1].timestamp)
        assertEquals(baseMs + 25_000L, received[2].timestamp)
        assertEquals(55.7970, tracker.currentLocation.value.latitude, 1e-6)
    }

    @Test
    fun metadataCheckpointAndBlockingFlushPreserveAllPointsAndMarkRawPointsProcessed() = runBlocking {
        val coordinator = TrackingCoordinator.getInstance(app)
        val baseMs = System.currentTimeMillis() - 900_000L

        // Feed 8 walking fixes (~600m) across >4 minutes -> triggers live checkpoint + keeps points in RAM buffer
        for (i in 0..8) {
            coordinator.onNewLocation(
                UserLocation(
                    latitude = 55.7900 + i * 0.00072,
                    longitude = 49.1050,
                    speedKmh = 4.8f,
                    timestamp = baseMs + i * 35_000L,
                    hasRealFix = true,
                    isMock = false
                )
            )
        }

        // Synchronously flush pending movement segment + RAM point buffer (as done on Service stop/destroy)
        coordinator.flushPendingMovementSegmentBlocking()
        coordinator.flushBufferedPointsBlocking()

        val db = AppDatabase.getDatabase(app)
        val savedRoutes = db.routeDao().getAllRoutesSync()
        assertEquals(1, savedRoutes.size)
        val saved = savedRoutes.first()
        assertEquals(9, saved.points.size)
        assertTrue("Expected distance >= 500m, got ${saved.distanceMeters}", saved.distanceMeters >= 500)

        val unprocessed = db.locationPointDao().getUnprocessedPointsSince(baseMs - 10_000L)
        assertTrue("All flushed raw points must be marked processed after full segment write", unprocessed.isEmpty())
    }

    @Test
    fun stationaryStayThrottleAvoidsDuplicateActiveStayRows() = runBlocking {
        val coordinator = TrackingCoordinator.getInstance(app)
        val baseMs = System.currentTimeMillis() - 1_200_000L

        // Simulate 12 stationary fixes over 11 minutes
        for (i in 0..11) {
            coordinator.onNewLocation(
                UserLocation(
                    latitude = 55.7960,
                    longitude = 49.1060,
                    speedKmh = 0.2f,
                    timestamp = baseMs + i * 60_000L,
                    hasRealFix = true,
                    isMock = false
                )
            )
        }

        // Wait briefly for IO persistence
        Thread.sleep(250)
        coordinator.flushBufferedPointsBlocking()

        val stays = AppDatabase.getDatabase(app).stayDao().getRecentStaysSync()
        assertEquals("Long stationary window must maintain 1 consolidated stay record", 1, stays.size)
        assertTrue(stays.first().isActive)
    }

    @Test
    fun savedRouteSummariesAndDetailByIdWorkWithoutFullListBlobLoading() = runBlocking {
        val db = AppDatabase.getDatabase(app)
        val points = List(25) { idx ->
            RoutePoint(55.7900 + idx * 0.0005, 49.1050, 1_796_700_000_000L + idx * 30_000L, speedKmh = 4.6f)
        }
        val entity = RouteEntity(
            title = "Пешком • 12 мин",
            activityType = ActivityType.WALK,
            startTime = points.first().timestamp,
            endTime = points.last().timestamp,
            durationSeconds = 720L,
            distanceMeters = 1200,
            avgSpeedKmh = 5.0f,
            exposureScore = 22,
            exposureCategory = ExposureCategory.LOW,
            dataCompletenessPercent = 100,
            pm25Avg = 6.5f,
            pm10Avg = 12.0f,
            no2Avg = 14.0f,
            o3Avg = 42.0f,
            temperatureAvg = 15.0f,
            humidityAvg = 60,
            greenZonePercent = 48,
            roadProximityPercent = 15,
            industrialProximityPercent = 0,
            factorExplanation = "Clean park corridor",
            recommendations = listOf("Great walk"),
            points = points,
            segments = emptyList(),
            journeyId = "j_summary_1",
            journeyTitle = "Дом → Парк",
            originLabel = "Дом",
            destinationLabel = "Парк"
        )
        val insertedId = db.routeDao().insertRoute(entity)

        val vm = MainViewModel(app)
        val summariesRef = AtomicReference<List<com.example.data.local.RouteSummaryTuple>>(emptyList())
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.Main.immediate).launch {
            vm.savedRouteSummaries.collect { summariesRef.set(it) }
        }
        try {
            awaitMainCondition { summariesRef.get().any { it.id == insertedId } }
            val grouped = PlaceAndJourneyResolver.groupSummariesIntoJourneys(summariesRef.get(), language = AppLanguage.RUSSIAN)
            assertEquals(1, grouped.size)
            assertEquals("Дом → Парк", grouped.first().title)

            vm.selectRouteDetailById(insertedId)
            awaitMainCondition { vm.selectedRouteDetail.value?.id == insertedId }
            assertEquals(25, vm.selectedRouteDetail.value!!.points.size)
        } finally {
            job.cancel()
            vm.clearForTesting()
            if (vm.trackingState.value.isTimelineActive) vm.toggleTrackingActive()
            vm.locationTracker.stopGps()
        }
    }

    @Test
    fun routeDetailDialogRendersLightweightPreviewCanvasWithRoutePoints() {
        val points = List(12) { idx ->
            RoutePoint(55.7920 + idx * 0.0008, 49.1060 + idx * 0.0004, 1_796_700_000_000L + idx * 60_000L, speedKmh = 4.5f)
        }
        val route = RouteEntity(
            id = 42L,
            title = "Пешком • 11 мин",
            activityType = ActivityType.WALK,
            startTime = points.first().timestamp,
            endTime = points.last().timestamp,
            durationSeconds = 660L,
            distanceMeters = 950,
            avgSpeedKmh = 5.1f,
            exposureScore = 24,
            exposureCategory = ExposureCategory.LOW,
            dataCompletenessPercent = 100,
            pm25Avg = 6.0f,
            pm10Avg = 11.0f,
            no2Avg = 12.0f,
            o3Avg = 40.0f,
            temperatureAvg = 16.0f,
            humidityAvg = 55,
            greenZonePercent = 40,
            roadProximityPercent = 20,
            industrialProximityPercent = 0,
            factorExplanation = "Good air",
            recommendations = emptyList(),
            points = points,
            segments = emptyList()
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                RouteDetailDialog(
                    route = route,
                    language = AppLanguage.RUSSIAN,
                    onDismiss = {},
                    useMetricUnits = true,
                    mapTileProvider = MapTileProvider.HYBRID_VECTOR
                )
            }
        }

        composeRule.onNodeWithTag("route_detail_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("eco_map_canvas")
            .assertIsDisplayed()
            .assertContentDescriptionEquals("map_points_12")
    }

    @Test
    fun manifestDeclaresExactAlarmAndActivityRecognitionPermissions() {
        val pkgInfo = app.packageManager.getPackageInfo(
            app.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertTrue(requested.contains(Manifest.permission.SCHEDULE_EXACT_ALARM))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            assertTrue(requested.contains(Manifest.permission.ACTIVITY_RECOGNITION))
        }
        assertFalse(LocationTrackingService.hasBackgroundLocationPermission(app))
    }
}
