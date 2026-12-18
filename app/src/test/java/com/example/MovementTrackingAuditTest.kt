package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.ApiClient
import com.example.data.api.RoutingAndGeocodingClient
import com.example.data.local.AppDatabase
import com.example.data.local.RouteEntity
import com.example.data.model.ActivityType
import com.example.data.model.AirQualityUiState
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.ExposureCategory
import com.example.data.model.RoutePoint
import com.example.domain.AppLanguage
import com.example.domain.MovementSegmentationEngine
import com.example.domain.UserLocation
import com.example.ui.MainViewModel
import com.example.ui.NavigationUiState
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.RouteDetailDialog
import com.example.ui.screens.TrackerScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class MovementTrackingAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("road_guide_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        ApiClient.resetTestOverrides()
        ApiClient.overrideBaseUrlsForTesting(
            airUrl = "http://127.0.0.1:9/",
            weatherUrl = "http://127.0.0.1:9/",
            sensorUrl = "http://127.0.0.1:9/"
        )
        RoutingAndGeocodingClient.overrideBaseUrlsForTesting(
            nominatimBaseUrl = "http://127.0.0.1:9/",
            photonBaseUrl = "http://127.0.0.1:9/",
            osrmBaseUrl = "http://127.0.0.1:9/",
            fallbackOsrmBaseUrl = "http://127.0.0.1:9/"
        )
        val dao = AppDatabase.getDatabase(app).routeDao()
        dao.getAllRoutes().first().forEach { dao.deleteRoute(it) }
    }

    @After
    fun tearDown() = runBlocking {
        val dao = AppDatabase.getDatabase(app).routeDao()
        dao.getAllRoutes().first().forEach { dao.deleteRoute(it) }
        ApiClient.resetTestOverrides()
    }

    private fun stopViewModelSafely(vm: MainViewModel) {
        if (vm.trackingState.value.isTimelineActive) {
            vm.toggleTrackingActive()
        }
        vm.locationTracker.stopGps()
    }

    private fun awaitMainCondition(timeoutMs: Long = 6_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition was not met within ${timeoutMs}ms", predicate())
    }

    private fun waitForRoutes(timeoutMs: Long = 6_000L, condition: (List<RouteEntity>) -> Boolean): List<RouteEntity> {
        val latest = AtomicReference<List<RouteEntity>>(emptyList())
        val dao = AppDatabase.getDatabase(app).routeDao()
        val collector = kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
            dao.getAllRoutes().collect { latest.set(it) }
        }
        try {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                if (condition(latest.get())) return latest.get()
                Thread.sleep(25)
            }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val snapshot = latest.get()
            assertTrue(
                "Condition was not met within ${timeoutMs}ms; routes(${snapshot.size})=" +
                    snapshot.joinToString { "[id=${it.id},act=${it.activityType},dur=${it.durationSeconds},dist=${it.distanceMeters}]" },
                condition(snapshot)
            )
            return snapshot
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun mainMapDoesNotRenderLiveTrackingRouteAndOnlyRendersPlannedRoute() {
        val recordedPoints = (0 until 10).map { i ->
            RoutePoint(
                latitude = 55.7960 + i * 0.0006,
                longitude = 49.1060 + i * 0.0004,
                timestamp = 1_796_640_000_000L + i * 60_000L,
                speedKmh = 4.6f
            )
        }
        var plannedRoute by mutableStateOf<EcoAlternativeRoute?>(null)

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(
                        isTimelineActive = true,
                        activityType = ActivityType.WALK,
                        elapsedSeconds = 600L,
                        distanceMeters = 750,
                        points = recordedPoints
                    ),
                    currentLocation = UserLocation(55.8014, 49.1096, speedKmh = 4.6f, hasRealFix = true, isMock = false),
                    airQualityState = AirQualityUiState.Loading,
                    weather = null,
                    activePlannedRoute = plannedRoute,
                    alternativeRoutes = emptyList(),
                    navigationState = NavigationUiState(),
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    mapTileProvider = MapTileProvider.HYBRID_VECTOR,
                    isSearchOpen = false,
                    onToggleSearch = {},
                    onCloseSearch = {},
                    onPlanRoute = { _, _, _ -> },
                    onClearPlannedRoute = {},
                    onStartNavigation = {},
                    onStopNavigation = {},
                    onSelectPreset = {},
                    onApplyRouteToTracker = {},
                    onToggleTrackingActive = {},
                    onRefreshAirQuality = {}
                )
            }
        }

        // Main map must show 0 polyline points even with active recorded tracking points
        composeRule.onNodeWithTag("eco_map_canvas").assertContentDescriptionEquals("map_points_0")

        // When user explicitly selects/plans a route, only that planned route renders
        plannedRoute = EcoAlternativeRoute(
            id = "osrm_0",
            name = "Парк Горького",
            routeType = "Пешком",
            isEcoWinner = true,
            distanceMeters = 900,
            durationMinutes = 11,
            exposureScore = 22,
            exposureCategory = ExposureCategory.LOW,
            greenZonePercent = 50,
            roadProximityPercent = 15,
            pm25Avg = 6f,
            summaryRationale = "Зелёный маршрут",
            points = recordedPoints.take(3)
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("eco_map_canvas").assertContentDescriptionEquals("map_points_3")
    }

    @Test
    fun tenMinuteWalkScenarioSavesRecordAndOpensSavedRouteOnMap() {
        val vm = MainViewModel(app)
        try {
            val baseMs = System.currentTimeMillis() - 900_000L
            // Step 1: 10-minute walk from bus stop to home (~770m in 10 intervals of 60s)
            for (step in 0..10) {
                vm.onNewLocation(
                    UserLocation(
                        latitude = 55.7920 + step * 0.00069,
                        longitude = 49.1100,
                        speedKmh = 4.6f,
                        timestamp = baseMs + step * 60_000L,
                        hasRealFix = true,
                        isMock = false
                    )
                )
            }
            assertTrue(vm.trackingState.value.distanceMeters in 700..850)

            // User reaches home and stops moving for >= 5 minutes (small indoor GPS jitter < 10m)
            val endWalkMs = baseMs + 600_000L
            for (idleMin in 1..6) {
                vm.onNewLocation(
                    UserLocation(
                        latitude = 55.7920 + 10 * 0.00069 + (idleMin % 2) * 0.00004,
                        longitude = 49.1100,
                        speedKmh = 0.2f,
                        timestamp = endWalkMs + idleMin * 60_000L,
                        hasRealFix = true,
                        isMock = false
                    )
                )
            }

            // Wait for queued Room persistence coroutines to finish writing final 600s segment
            val savedRoutes = waitForRoutes { list ->
                list.size == 1 && list.first().durationSeconds == 600L
            }
            assertEquals("Expected exactly 1 route for a 10-minute walk", 1, savedRoutes.size)
            val savedRoute = savedRoutes.first()
            assertEquals(ActivityType.WALK, savedRoute.activityType)
            assertEquals(600L, savedRoute.durationSeconds)
            assertEquals("Пешком • 10 мин", savedRoute.title)
            assertTrue("Expected distance ~770m, got ${savedRoute.distanceMeters}", savedRoute.distanceMeters in 700..850)
            assertEquals(11, savedRoute.points.size)

            // Step 2 & 3: Render Movements screen -> tap saved record -> opens RouteDetailDialog map
            var selectedRoute by mutableStateOf<RouteEntity?>(null)
            composeRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    HistoryScreen(
                        routes = savedRoutes,
                        trackingState = TrackingUiState(isTimelineActive = false),
                        language = AppLanguage.RUSSIAN,
                        useMetricUnits = true,
                        onSelectRoute = { selectedRoute = it },
                        onDeleteRoute = {},
                        onUpdateRouteActivity = { _, _ -> },
                        onNavigateToTracker = {}
                    )
                    selectedRoute?.let { detail ->
                        RouteDetailDialog(
                            route = detail,
                            language = AppLanguage.RUSSIAN,
                            useMetricUnits = true,
                            onDismiss = { selectedRoute = null }
                        )
                    }
                }
            }

            composeRule.onNodeWithText("Пешком • 10 мин").assertIsDisplayed()
            composeRule.onNodeWithTag("movement_route_card_${savedRoute.id}").performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("route_detail_bottom_sheet").assertIsDisplayed()
            composeRule.onNodeWithTag("route_detail_time_range").assertIsDisplayed()
            composeRule.onNodeWithTag("route_detail_endpoints_row").assertIsDisplayed()
            composeRule.onNodeWithTag("eco_map_canvas").assertContentDescriptionEquals("map_points_${savedRoute.points.size}")
        } finally {
            stopViewModelSafely(vm)
        }
    }

    @Test
    fun eightHourStationaryStayCreatesZeroFakeRoutes() {
        val engine = MovementSegmentationEngine()
        val baseMs = 1_796_630_400_000L

        val offsets = doubleArrayOf(0.0, 0.00008, -0.00006, 0.00010, -0.00004, 0.00005)
        for (i in 0..48) {
            val res = engine.ingest(
                RoutePoint(
                    latitude = 55.7900 + offsets[i % offsets.size],
                    longitude = 49.1200 + offsets[(i + 2) % offsets.size],
                    timestamp = baseMs + i * 600_000L,
                    speedKmh = 0.4f
                )
            )
            assertTrue("8-hour stationary stay must never produce completed routes", res.completedSegments.isEmpty())
            assertEquals("Stationary jitter must not accumulate fake distance", 0, res.activeDistanceMeters)
        }
        assertEquals(null, engine.finalizeActiveSegment())
    }

    @Test
    fun threeHourParkWalkWithShortPausesRemainsSingleContinuousRoute() {
        val vm = MainViewModel(app)
        try {
            val baseMs = System.currentTimeMillis() - 12_000_000L
            var tMs = baseMs
            var lat = 55.7950
            for (min in 0..180) {
                val isPause = (min in 45..46) || (min in 115..116)
                if (!isPause) {
                    lat += 0.00062
                }
                vm.onNewLocation(
                    UserLocation(
                        latitude = lat,
                        longitude = 49.1490,
                        speedKmh = if (isPause) 0.0f else 4.2f,
                        timestamp = tMs,
                        hasRealFix = true,
                        isMock = false
                    )
                )
                tMs += 60_000L
            }
            vm.toggleTrackingActive()

            val routes = waitForRoutes { list ->
                list.isNotEmpty() && list.first().durationSeconds == 180 * 60L
            }

            assertEquals("3-hour walk with short pauses must stay 1 unified route, not fragment", 1, routes.size)
            val parkWalk = routes.first()
            assertEquals(ActivityType.WALK, parkWalk.activityType)
            assertEquals(180 * 60L, parkWalk.durationSeconds)
            assertTrue("Expected > 10 km park walk, got ${parkWalk.distanceMeters}m", parkWalk.distanceMeters > 10_000)
        } finally {
            stopViewModelSafely(vm)
        }
    }

    @Test
    fun multipleTripsInOneDayAreSavedSeparatelyWithoutMixingPoints() {
        val vm = MainViewModel(app)
        try {
            val dayStartMs = System.currentTimeMillis() - 40_000_000L

            // Trip 1 (Morning): Walk 700m in 10m
            for (i in 0..10) {
                vm.onNewLocation(
                    UserLocation(
                        latitude = 55.7900 + i * 0.00063,
                        longitude = 49.1050,
                        speedKmh = 4.3f,
                        timestamp = dayStartMs + i * 60_000L,
                        hasRealFix = true,
                        isMock = false
                    )
                )
            }
            // Stationary 6 minutes -> closes Trip 1
            vm.onNewLocation(
                UserLocation(
                    latitude = 55.7900 + 10 * 0.00063,
                    longitude = 49.1050,
                    speedKmh = 0.0f,
                    timestamp = dayStartMs + 16 * 60_000L,
                    hasRealFix = true,
                    isMock = false
                )
            )

            // Trip 2 (Evening +8h): Bike ride ~4.5 km in 15 min
            val eveningStartMs = dayStartMs + 8 * 3_600_000L
            for (i in 0..15) {
                vm.onNewLocation(
                    UserLocation(
                        latitude = 55.8050,
                        longitude = 49.1200 + i * 0.0045,
                        speedKmh = 18.0f,
                        timestamp = eveningStartMs + i * 60_000L,
                        hasRealFix = true,
                        isMock = false
                    )
                )
            }
            vm.toggleTrackingActive()

            val routes = waitForRoutes { list ->
                list.size == 2 && list.any { it.durationSeconds == 15 * 60L } && list.any { it.durationSeconds == 10 * 60L }
            }

            assertEquals("Expected 2 separate routes on same day", 2, routes.size)
            val bikeTrip = routes[0]
            val walkTrip = routes[1]

            assertEquals(ActivityType.BIKE, bikeTrip.activityType)
            assertEquals(15 * 60L, bikeTrip.durationSeconds)
            assertTrue("Bike trip latitudes must not include morning walk latitudes", bikeTrip.points.all { it.latitude > 55.80 })

            assertEquals(ActivityType.WALK, walkTrip.activityType)
            assertEquals(10 * 60L, walkTrip.durationSeconds)
            assertTrue("Walk trip longitudes must not include bike ride longitudes", walkTrip.points.all { it.longitude < 49.11 })
        } finally {
            stopViewModelSafely(vm)
        }
    }

    @Test
    fun savedRoutesPersistAcrossViewModelRecreationOffline() {
        val vm1 = MainViewModel(app)
        try {
            val baseMs = System.currentTimeMillis() - 1_200_000L
            for (i in 0..5) {
                vm1.onNewLocation(
                    UserLocation(
                        latitude = 55.7960 + i * 0.0010,
                        longitude = 49.1060,
                        speedKmh = 5.0f,
                        timestamp = baseMs + i * 60_000L,
                        hasRealFix = true,
                        isMock = false
                    )
                )
            }
            vm1.toggleTrackingActive()

            waitForRoutes { list -> list.size == 1 && list.first().durationSeconds == 5 * 60L }
        } finally {
            stopViewModelSafely(vm1)
        }

        // Simulate full app restart offline with a fresh MainViewModel instance collecting savedRoutes
        val vm2 = MainViewModel(app)
        val restored = AtomicReference<List<RouteEntity>>(emptyList())
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.Main.immediate).launch {
            vm2.savedRoutes.collect { restored.set(it) }
        }
        try {
            awaitMainCondition { restored.get().isNotEmpty() }
            assertEquals(1, restored.get().size)
            assertEquals(6, restored.get().first().points.size)
            assertEquals(ActivityType.WALK, restored.get().first().activityType)
        } finally {
            job.cancel()
            stopViewModelSafely(vm2)
        }
    }

    @Test
    fun activityClassificationHandlesWalkRunBikeCarAccurately() {
        val pts = { speeds: List<Float> ->
            speeds.mapIndexed { idx, s ->
                RoutePoint(55.7960 + idx * 0.001, 49.1060, idx * 60_000L, speedKmh = s)
            }
        }
        assertEquals(ActivityType.WALK, MovementSegmentationEngine.classifyActivity(pts(listOf(4.2f, 4.8f, 5.0f)), 500, 360))
        assertEquals(ActivityType.RUN, MovementSegmentationEngine.classifyActivity(pts(listOf(9.5f, 10.8f, 11.2f)), 1800, 600))
        assertEquals(ActivityType.BIKE, MovementSegmentationEngine.classifyActivity(pts(listOf(16.0f, 19.5f, 21.0f)), 6000, 1200))
        assertEquals(ActivityType.CAR, MovementSegmentationEngine.classifyActivity(pts(listOf(0.0f, 5.0f, 38.0f, 46.0f, 52.0f)), 9000, 900))
    }
}
