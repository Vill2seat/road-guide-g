package com.example

import android.app.Application
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.ApiClient
import com.example.data.api.RouteTravelMode
import com.example.data.api.RoutingAndGeocodingClient
import com.example.data.local.RouteEntity
import com.example.data.model.ActivityType
import com.example.data.model.AirQualityData
import com.example.data.model.AirQualityUiState
import com.example.data.model.ExposureCategory
import com.example.data.model.WeatherData
import com.example.domain.AppLanguage
import com.example.domain.UserLocation
import com.example.ui.MainViewModel
import com.example.ui.NavigationUiState
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.TrackerScreen
import com.example.ui.theme.MyApplicationTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class LogAuditRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var server: HttpServer? = null
    private val weatherRequests = AtomicInteger(0)
    private val photonRequests = AtomicInteger(0)
    private val fallbackOsrmRequests = AtomicInteger(0)
    private val clockMs = AtomicLong(1_796_643_000_000L)

    private var nominatimStartedLatch = CountDownLatch(1)
    private var nominatimReleaseLatch = CountDownLatch(1)
    private var osrmStartedLatch = CountDownLatch(1)
    private var osrmReleaseLatch = CountDownLatch(1)

    @Before
    fun setUp() {
        ApiClient.resetTestOverrides()
        weatherRequests.set(0)
        photonRequests.set(0)
        fallbackOsrmRequests.set(0)
        clockMs.set(1_796_643_000_000L)
        nominatimStartedLatch = CountDownLatch(1)
        nominatimReleaseLatch = CountDownLatch(1)
        osrmStartedLatch = CountDownLatch(1)
        osrmReleaseLatch = CountDownLatch(1)

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/v1/forecast") { ex ->
                val count = weatherRequests.incrementAndGet()
                val body = """
                    {
                      "current": {
                        "time": "2026-12-07T14:00",
                        "temperature_2m": ${3.5 + count},
                        "apparent_temperature": 0.5,
                        "relative_humidity_2m": 74,
                        "cloud_cover": 60,
                        "surface_pressure": 1014.0,
                        "precipitation": 0.0,
                        "wind_speed_10m": 12.0,
                        "wind_gusts_10m": 20.0,
                        "wind_direction_10m": 210,
                        "weather_code": 2,
                        "uv_index": 1.1
                      },
                      "hourly": {
                        "time": ["2026-12-07T14:00"],
                        "precipitation_probability": [10],
                        "precipitation": [0.0],
                        "uv_index": [1.1]
                      },
                      "daily": {
                        "sunrise": ["2026-12-07T08:10"],
                        "sunset": ["2026-12-07T15:50"],
                        "uv_index_max": [1.4],
                        "precipitation_probability_max": [20]
                      }
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/search") { ex ->
                nominatimStartedLatch.countDown()
                nominatimReleaseLatch.await(3, TimeUnit.SECONDS)
                val body = "[]".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/api") { ex ->
                photonRequests.incrementAndGet()
                val body = """{"features":[]}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/routed-") { ex ->
                osrmStartedLatch.countDown()
                osrmReleaseLatch.await(3, TimeUnit.SECONDS)
                val body = """{"code":"NoRoute"}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/route/v1/driving/") { ex ->
                fallbackOsrmRequests.incrementAndGet()
                val body = """{"code":"NoRoute"}""".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            start()
        }

        val url = "http://127.0.0.1:${server!!.address.port}/"
        ApiClient.overrideBaseUrlsForTesting(
            weatherUrl = url,
            clockMillis = { clockMs.get() }
        )
        RoutingAndGeocodingClient.overrideBaseUrlsForTesting(
            nominatimBaseUrl = url,
            photonBaseUrl = url,
            osrmBaseUrl = url,
            fallbackOsrmBaseUrl = url
        )
    }

    @After
    fun tearDown() {
        nominatimReleaseLatch.countDown()
        osrmReleaseLatch.countDown()
        ApiClient.resetTestOverrides()
        server?.stop(0)
    }

    @Test
    fun weatherCacheReusesResponseWithinTtlAndRespectsForceRefresh() = runBlocking {
        val first = ApiClient.fetchRealWeather(55.796127, 49.106405)
        assertTrue(first.isSuccess)
        assertEquals(1, weatherRequests.get())

        // Subsequent poll 45 seconds later hits cache
        clockMs.addAndGet(45_000L)
        val cached = ApiClient.fetchRealWeather(55.796127, 49.106405)
        assertTrue(cached.isSuccess)
        assertEquals(1, weatherRequests.get())
        assertEquals(first.getOrThrow().temperatureC, cached.getOrThrow().temperatureC, 0.01f)

        // Explicit manual refresh bypasses TTL
        val forced = ApiClient.fetchRealWeather(55.796127, 49.106405, forceRefresh = true)
        assertTrue(forced.isSuccess)
        assertEquals(2, weatherRequests.get())

        // Remains cached within the 15-minute TTL window
        clockMs.addAndGet(6 * 60_000L)
        val stillCached = ApiClient.fetchRealWeather(55.796127, 49.106405)
        assertTrue(stillCached.isSuccess)
        assertEquals(2, weatherRequests.get())

        // Cache expires after >15 minutes
        clockMs.addAndGet(10 * 60_000L)
        val expired = ApiClient.fetchRealWeather(55.796127, 49.106405)
        assertTrue(expired.isSuccess)
        assertEquals(3, weatherRequests.get())
    }

    @Test
    fun cancelledSearchAndRoutingPropagateCancellationWithoutFallbackRequests() = runBlocking {
        val searchCancellationCaught = CompletableDeferred<Boolean>()
        val searchJob = launch(Dispatchers.Default) {
            try {
                RoutingAndGeocodingClient.searchPlaces("Казанский Кремль")
                searchCancellationCaught.complete(false)
            } catch (ce: CancellationException) {
                searchCancellationCaught.complete(true)
                throw ce
            }
        }
        withTimeout(3_000L) {
            while (nominatimStartedLatch.count > 0) kotlinx.coroutines.delay(10)
        }
        searchJob.cancelAndJoin()
        nominatimReleaseLatch.countDown()
        assertTrue("Cancelled search must rethrow CancellationException", searchCancellationCaught.await())
        assertEquals("Cancelled Nominatim search must not call Photon fallback", 0, photonRequests.get())

        val routeCancellationCaught = CompletableDeferred<Boolean>()
        val dummyAir = AirQualityData(5f, 10f, 12f, 40f, 2f, 180f, 18, 24)
        val dummyWeather = WeatherData(4f, 70, 10f, 180, 0f, "Clear")
        val routeJob = async(Dispatchers.Default) {
            try {
                RoutingAndGeocodingClient.fetchRealRoutes(
                    originLat = 55.7985,
                    originLon = 49.1052,
                    destLat = 55.7915,
                    destLon = 49.1155,
                    mode = RouteTravelMode.CAR,
                    airQuality = dummyAir,
                    weather = dummyWeather
                )
                routeCancellationCaught.complete(false)
            } catch (ce: CancellationException) {
                routeCancellationCaught.complete(true)
                throw ce
            }
        }
        withTimeout(3_000L) {
            while (osrmStartedLatch.count > 0) kotlinx.coroutines.delay(10)
        }
        routeJob.cancelAndJoin()
        osrmReleaseLatch.countDown()
        assertTrue("Cancelled route fetch must rethrow CancellationException", routeCancellationCaught.await())
        assertEquals("Cancelled primary OSRM fetch must not call fallback OSRM", 0, fallbackOsrmRequests.get())
    }

    @Test
    fun historyAndActivityScreensRenderMemoizedAggregatesAndTimestamps() {
        val now = System.currentTimeMillis()
        val kazanRoutes = listOf(
            RouteEntity(
                id = 1L,
                title = "Парк Горького",
                activityType = ActivityType.WALK,
                startTime = now - 3_600_000L,
                endTime = now - 1_800_000L,
                durationSeconds = 1800L,
                distanceMeters = 2400,
                avgSpeedKmh = 4.8f,
                exposureScore = 22,
                exposureCategory = ExposureCategory.LOW,
                dataCompletenessPercent = 100,
                pm25Avg = 5.2f,
                pm10Avg = 10.1f,
                no2Avg = 8.4f,
                o3Avg = 42.0f,
                so2Avg = 1.8f,
                coAvg = 175.0f,
                temperatureAvg = 4.0f,
                humidityAvg = 70,
                greenZonePercent = 64,
                roadProximityPercent = 15,
                industrialProximityPercent = 0,
                factorExplanation = "Park route",
                recommendations = listOf("Keep walking"),
                points = emptyList(),
                segments = emptyList()
            )
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                HistoryScreen(
                    routes = kazanRoutes,
                    trackingState = TrackingUiState(
                        isTimelineActive = true,
                        activityType = ActivityType.WALK,
                        elapsedSeconds = 600L,
                        distanceMeters = 600
                    ),
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    onSelectRoute = {},
                    onDeleteRoute = {},
                    onUpdateRouteActivity = { _, _ -> },
                    onNavigateToTracker = {}
                )
            }
        }

        composeRule.onNodeWithTag("history_screen").assertIsDisplayed()
        composeRule.onAllNodesWithText("3.0 km").assertCountEquals(2)
        composeRule.onNodeWithText("40m").assertIsDisplayed()
        composeRule.onNodeWithText("Парк Горького").assertIsDisplayed()
    }

    @Test
    fun activityScreenAndInactiveMapTabComposeCleanly() {
        val now = System.currentTimeMillis()
        val route = RouteEntity(
            id = 2L,
            title = "Кремлёвская набережная",
            activityType = ActivityType.RUN,
            startTime = now - 2_400_000L,
            endTime = now - 1_200_000L,
            durationSeconds = 1200L,
            distanceMeters = 3200,
            avgSpeedKmh = 9.6f,
            exposureScore = 24,
            exposureCategory = ExposureCategory.LOW,
            dataCompletenessPercent = 100,
            pm25Avg = 6.0f,
            pm10Avg = 11.0f,
            no2Avg = 9.0f,
            o3Avg = 40.0f,
            so2Avg = 2.0f,
            coAvg = 180.0f,
            temperatureAvg = 4.0f,
            humidityAvg = 70,
            greenZonePercent = 50,
            roadProximityPercent = 20,
            industrialProximityPercent = 0,
            factorExplanation = "Embankment",
            recommendations = listOf("Good air"),
            points = emptyList(),
            segments = emptyList()
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                ActivityScreen(
                    routes = listOf(route),
                    trackingState = TrackingUiState(isTimelineActive = false),
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    onSelectRoute = {},
                    onNavigateToTracker = {}
                )
            }
        }

        composeRule.onNodeWithTag("activity_screen").assertIsDisplayed()
        composeRule.onNodeWithText("3.2 km").assertIsDisplayed()
        composeRule.onAllNodesWithText("20m").assertCountEquals(2)
    }

    @Test
    fun mainViewModelTracksLocationAndToggleStateSafely() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MainViewModel(app)
        try {
            assertFalse(vm.locationTracker.isGpsActive.value)
            vm.onNewLocation(UserLocation(55.7985, 49.1052, speedKmh = 4.5f, hasRealFix = true, isMock = false))
            vm.onNewLocation(UserLocation(55.7994, 49.1052, speedKmh = 4.8f, hasRealFix = true, isMock = false))

            val afterLoc = vm.trackingState.value
            assertEquals(2, afterLoc.points.size)
            assertTrue("Expected positive distance between two Kazan points", afterLoc.distanceMeters > 50)

            vm.toggleTrackingActive()
            assertFalse(vm.trackingState.value.isTimelineActive)
            vm.toggleTrackingActive()
            assertTrue(vm.trackingState.value.isTimelineActive)
        } finally {
            // Ensure GPS/coroutines stop cleanly even if ViewModelStore.clear is not invoked
            vm.toggleTrackingActive()
            if (vm.trackingState.value.isTimelineActive) {
                vm.toggleTrackingActive()
            }
        }
    }

    @Test
    fun trackerScreenSupportsInactiveTabVisibilityFlag() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = UserLocation(55.796127, 49.106405, hasRealFix = true, isMock = false),
                    airQualityState = AirQualityUiState.Loading,
                    weather = null,
                    activePlannedRoute = null,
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
                    onRefreshAirQuality = {},
                    isMapTabActive = false
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("collapsed_weather_card").assertExists()
    }
}
