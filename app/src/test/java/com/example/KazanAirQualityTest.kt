package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.api.ApiClient
import com.example.data.model.AirDataOrigin
import com.example.data.model.AirGridSample
import com.example.data.model.AirQualityData
import com.example.data.model.AirQualityUiState
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.ExposureCategory
import com.example.data.model.HourlyAirPoint
import com.example.data.model.RouteAirProfileUiState
import com.example.data.model.RouteAirSegmentProfile
import com.example.data.model.RoutePoint
import com.example.data.model.StationAirReading
import com.example.data.model.WeatherData
import com.example.data.repository.AirQualityRepository
import com.example.domain.AppLanguage
import com.example.domain.UserLocation
import com.example.ui.NavigationUiState
import com.example.ui.RouteBuildUiState
import com.example.ui.RoutePlannerUiState
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.AirQualityDetailSheet
import com.example.ui.screens.TrackerScreen
import com.example.ui.theme.MyApplicationTheme
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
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
import org.robolectric.annotation.Config
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class KazanAirQualityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var server: HttpServer? = null
    private val airRequestsCount = AtomicInteger(0)

    // Fixed clock: 2026-12-07 14:30 GMT+3 == 2026-12-07 11:30:00 UTC
    private val testNowEpochMs = 1796643000000L

    private fun respondJson(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        ex.responseHeaders.set("Content-Type", "application/json")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun queryParam(query: String?, key: String): String {
        if (query.isNullOrBlank()) return ""
        return query.split("&").firstNotNullOfOrNull { pair ->
            val parts = pair.split("=", limit = 2)
            if (parts.size == 2 && parts[0] == key) URLDecoder.decode(parts[1], "UTF-8") else null
        }.orEmpty()
    }

    @Before
    fun setUp() {
        airRequestsCount.set(0)
        AirQualityRepository.clearCacheForTesting()
        AirQualityRepository.setClockForTesting { testNowEpochMs }

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/v1/air-quality") { ex ->
                airRequestsCount.incrementAndGet()
                val latParam = queryParam(ex.requestURI.rawQuery, "latitude")
                when {
                    latParam.contains(",") -> {
                        // Batch multi-coordinate CAMS grid response for Kazan districts / route segments
                        respondJson(
                            ex,
                            200,
                            """
                            [
                              {"latitude":55.80,"longitude":49.10,"utc_offset_seconds":10800,"timezone":"Europe/Moscow","timezone_abbreviation":"GMT+3","current":{"time":"2026-12-07T14:00","pm10":4.6,"pm2_5":4.5,"nitrogen_dioxide":4.6,"european_aqi":19,"us_aqi":26}},
                              {"latitude":55.90,"longitude":49.00,"utc_offset_seconds":10800,"timezone":"Europe/Moscow","timezone_abbreviation":"GMT+3","current":{"time":"2026-12-07T14:00","pm10":8.2,"pm2_5":7.9,"nitrogen_dioxide":11.4,"european_aqi":28,"us_aqi":36}},
                              {"latitude":55.70,"longitude":49.20,"utc_offset_seconds":10800,"timezone":"Europe/Moscow","timezone_abbreviation":"GMT+3","current":{"time":"2026-12-07T14:00","pm10":4.1,"pm2_5":3.8,"nitrogen_dioxide":3.9,"european_aqi":16,"us_aqi":22}},
                              {"latitude":55.80,"longitude":49.10,"utc_offset_seconds":10800,"timezone":"Europe/Moscow","timezone_abbreviation":"GMT+3","current":{"time":"2026-12-07T14:00","pm10":4.6,"pm2_5":4.5,"nitrogen_dioxide":4.6,"european_aqi":19,"us_aqi":26}},
                              {"latitude":55.80,"longitude":49.22,"utc_offset_seconds":10800,"timezone":"Europe/Moscow","timezone_abbreviation":"GMT+3","current":{"time":"2026-12-07T14:00","pm10":5.5,"pm2_5":5.1,"nitrogen_dioxide":6.2,"european_aqi":22,"us_aqi":29}}
                            ]
                            """.trimIndent()
                        )
                    }
                    latParam.startsWith("55.87") -> {
                        // Aviastroitelny district, Kazan
                        respondJson(
                            ex,
                            200,
                            """
                            {"latitude":55.90,"longitude":49.00,"utc_offset_seconds":10800,"timezone":"Europe/Moscow","timezone_abbreviation":"GMT+3","current":{"time":"2026-12-07T14:00","pm10":9.5,"pm2_5":8.7,"carbon_monoxide":210.0,"nitrogen_dioxide":14.2,"sulphur_dioxide":2.4,"ozone":48.0,"european_aqi":31,"us_aqi":41},"hourly":{"time":["2026-12-07T14:00","2026-12-07T15:00","2026-12-07T16:00"],"pm2_5":[8.7,9.1,9.5],"pm10":[9.5,10.0,10.4],"european_aqi":[31,33,34]}}
                            """.trimIndent()
                        )
                    }
                    latParam.startsWith("55.74") -> {
                        // Stale timestamp test (> 3 hours old: 10:00 at 14:30)
                        respondJson(
                            ex,
                            200,
                            """
                            {"latitude":55.70,"longitude":49.20,"utc_offset_seconds":10800,"timezone":"Europe/Moscow","timezone_abbreviation":"GMT+3","current":{"time":"2026-12-07T10:00","pm10":6.1,"pm2_5":5.0,"nitrogen_dioxide":7.0,"european_aqi":22,"us_aqi":27}}
                            """.trimIndent()
                        )
                    }
                    latParam.startsWith("99.0") -> {
                        respondJson(ex, 500, """{"error":true,"reason":"Upstream failure"}""")
                    }
                    else -> {
                        // Kazan Center (Kremlin)
                        respondJson(
                            ex,
                            200,
                            """
                            {"latitude":55.800003,"longitude":49.100006,"utc_offset_seconds":10800,"timezone":"Europe/Moscow","timezone_abbreviation":"GMT+3","current":{"time":"2026-12-07T14:00","pm10":4.6,"pm2_5":4.5,"carbon_monoxide":184.0,"nitrogen_dioxide":4.6,"sulphur_dioxide":1.3,"ozone":56.0,"european_aqi":19,"us_aqi":26},"hourly":{"time":["2026-12-07T13:00","2026-12-07T14:00","2026-12-07T15:00","2026-12-07T16:00"],"pm2_5":[4.1,4.5,4.8,5.0],"pm10":[4.2,4.6,4.9,5.1],"european_aqi":[19,19,20,21]}}
                            """.trimIndent()
                        )
                    }
                }
            }

            createContext("/airrohr/v1/filter/") { ex ->
                // Real Kazan Sensor.Community shape: includes PM sensor + non-PM weather sensor (filtered out)
                respondJson(
                    ex,
                    200,
                    """
                    [
                      {"id":3161807,"timestamp":"2026-12-07 11:28:56","location":{"id":67640,"latitude":"55.784","longitude":"49.138","indoor":0,"country":"RU"},"sensordatavalues":[{"value_type":"P1","value":"18.73"},{"value_type":"P2","value":"5.87"}]},
                      {"id":3161808,"timestamp":"2026-12-07 11:29:50","location":{"id":67750,"latitude":"55.832","longitude":"49.124","indoor":0,"country":"RU"},"sensordatavalues":[{"value_type":"P1","value":"13.32"},{"value_type":"P2","value":"5.45"}]},
                      {"id":3161809,"timestamp":"2026-12-07 11:30:57","location":{"id":67639,"latitude":"55.805","longitude":"49.196","indoor":0,"country":"RU"},"sensordatavalues":[{"value_type":"temperature","value":"-6.01"}]}
                    ]
                    """.trimIndent()
                )
            }

            start()
        }

        val url = "http://127.0.0.1:${server!!.address.port}/"
        ApiClient.overrideBaseUrlsForTesting(
            airUrl = url,
            sensorUrl = url,
            clockMillis = { testNowEpochMs }
        )
    }

    @After
    fun tearDown() {
        ApiClient.resetTestOverrides()
        AirQualityRepository.clearCacheForTesting()
        server?.stop(0)
    }

    @Test
    fun kazanCenterAndDistrictsFetchRealCamsStationsCacheAndThrottleMapMoves() = runTest {
        // 1. Center of Kazan (55.796127, 49.106405)
        val centerRes = AirQualityRepository.getAirQualityForPoint(55.796127, 49.106405)
        assertTrue(centerRes.isSuccess)
        val centerData = centerRes.getOrThrow()
        assertEquals(19, centerData.europeanAqi)
        assertEquals(26, centerData.usAqi)
        assertEquals(4.5f, centerData.pm25)
        assertEquals(4.6f, centerData.pm10)
        assertEquals(AirDataOrigin.MODELLED_CAMS, centerData.dataOrigin)
        assertEquals("Europe/Moscow (GMT+3)", centerData.timezoneLabel)
        assertFalse("Fresh 14:00 GMT+3 reading at 14:30 should not be stale", centerData.isStale)
        assertNotNull("Physical Sensor.Community station should be parsed separately", centerData.nearbyStation)
        assertEquals("67640", centerData.nearbyStation?.stationId)
        assertEquals(5.87f, centerData.nearbyStation?.pm25)
        assertEquals(2, centerData.allNearbyStations.size) // non-PM #67639 excluded
        assertEquals("Future forecast should only contain >14:00 hours", 2, centerData.hourlyForecast.size)
        assertEquals("15:00", centerData.hourlyForecast.first().timeLabel)

        val callsAfterFirst = airRequestsCount.get()
        assertEquals(1, callsAfterFirst)

        // 2. Cache hit for nearby coordinate in Kazan Center (no extra HTTP call)
        val cachedRes = AirQualityRepository.getAirQualityForPoint(55.797, 49.107)
        assertTrue(cachedRes.isSuccess)
        assertEquals(callsAfterFirst, airRequestsCount.get())

        // 3. Map pan throttling: micro pan < 1.5 km should not refresh
        AirQualityRepository.markMapFetched(55.796127, 49.106405)
        assertFalse(AirQualityRepository.shouldRefreshForMapMove(55.798, 49.108))

        // Large pan to Aviastroitelny district (~9 km) after cooldown triggers refresh
        AirQualityRepository.setClockForTesting { testNowEpochMs + 2500L }
        assertTrue(AirQualityRepository.shouldRefreshForMapMove(55.870, 49.040))

        // 4. Different Kazan district returns its own unmixed metrics
        val aviaRes = AirQualityRepository.getAirQualityForPoint(55.870, 49.040)
        assertTrue(aviaRes.isSuccess)
        val aviaData = aviaRes.getOrThrow()
        assertEquals(31, aviaData.europeanAqi)
        assertEquals(8.7f, aviaData.pm25)
        assertEquals(55.870, aviaData.queriedLat, 0.001)

        // 5. Stale reading check (Gorki timestamp 10:00 at 14:30 -> > 3h -> isStale = true)
        val staleRes = AirQualityRepository.getAirQualityForPoint(55.745, 49.210)
        assertTrue(staleRes.isSuccess)
        assertTrue(staleRes.getOrThrow().isStale)

        // 6. Spatial map overlay deduplicates distinct CAMS grid cells + adds physical stations
        val overlayRes = AirQualityRepository.getSpatialMapOverlay(55.796127, 49.106405)
        assertTrue(overlayRes.isSuccess)
        val samples = overlayRes.getOrThrow()
        val camsCells = samples.filter { it.origin == AirDataOrigin.MODELLED_CAMS }
        val stationPins = samples.filter { it.origin == AirDataOrigin.MEASURED_STATION }
        assertEquals("Duplicate 55.80,49.10 cell should be deduplicated to 4 unique CAMS cells", 4, camsCells.size)
        assertEquals(2, stationPins.size)
    }

    @Test
    fun offlineFailureAndRouteAirProfileHandleErrorsWithoutFakeData() = runTest {
        // 1. Offline / API 500 error returns Failure (no fake zeros)
        val failRes = AirQualityRepository.getAirQualityForPoint(99.0, 49.10)
        assertTrue(failRes.isFailure)

        // 2. Built route across Kazan splits into segments with real CAMS + nearby station matching
        val kazanRoute = EcoAlternativeRoute(
            id = "kazan_test_route",
            name = "Кремль → Парк Горького",
            routeType = "Пешком",
            isEcoWinner = true,
            distanceMeters = 3200,
            durationMinutes = 38,
            exposureScore = 21,
            exposureCategory = ExposureCategory.LOW,
            greenZonePercent = 40,
            roadProximityPercent = 25,
            pm25Avg = 4.5f,
            summaryRationale = "Кремлёвская ул.",
            points = listOf(
                RoutePoint(55.7985, 49.1052, 0L),
                RoutePoint(55.7950, 49.1200, 1L),
                RoutePoint(55.7915, 49.1380, 2L),
                RoutePoint(55.7972, 49.1517, 3L)
            )
        )

        val profileState = AirQualityRepository.getRouteAirProfile(kazanRoute)
        assertTrue(profileState is RouteAirProfileUiState.Success)
        val success = profileState as RouteAirProfileUiState.Success
        assertEquals(3, success.segments.size)
        assertTrue(success.segments.all { it.isAvailable && it.origin == AirDataOrigin.MODELLED_CAMS })
        assertNotNull(success.avgAqi)
    }

    @Test
    fun airQualityDetailSheetDisplaysProvenanceStationPollutantsAndForecast() {
        val sampleAir = AirQualityData(
            pm25 = 4.5f,
            pm10 = 4.6f,
            no2 = 4.6f,
            o3 = 56.0f,
            so2 = 1.3f,
            co = 184.0f,
            europeanAqi = 19,
            usAqi = 26,
            timestampFormatted = "2026-12-07 14:00",
            queriedLat = 55.7961,
            queriedLon = 49.1064,
            sourceLat = 55.80,
            sourceLon = 49.10,
            distanceToSourceKm = 0.58,
            timezoneLabel = "Europe/Moscow (GMT+3)",
            isStale = false,
            dataOrigin = AirDataOrigin.MODELLED_CAMS,
            nearbyStation = StationAirReading(
                stationId = "67640",
                latitude = 55.784,
                longitude = 49.138,
                distanceKm = 2.39,
                pm25 = 5.87f,
                pm10 = 18.73f,
                timestampFormatted = "2026-12-07 14:28"
            ),
            hourlyForecast = listOf(
                HourlyAirPoint("15:00", 0L, 20, 4.8f, 4.9f),
                HourlyAirPoint("16:00", 0L, 21, 5.0f, 5.1f)
            )
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AirQualityDetailSheet(
                    airQualityState = AirQualityUiState.Success(sampleAir),
                    language = AppLanguage.RUSSIAN,
                    onRefresh = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("air_provenance_card").assertIsDisplayed()
        composeRule.onNodeWithText("Модельные данные • CAMS").assertIsDisplayed()
        composeRule.onNodeWithText("Актуально").assertIsDisplayed()
        composeRule.onNodeWithTag("air_station_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Замер физической станции").assertIsDisplayed()

        // Tap PM2.5 pollutant card -> plain-language explanation dialog opens
        composeRule.onNodeWithTag("pollutant_card_PM2.5").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pollutant_health_harm_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Понятно").performClick()
        composeRule.waitForIdle()

        // Hourly forecast row explicitly separated from current readings
        composeRule.onNodeWithTag("air_hourly_forecast_row").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun offlineErrorSheetShowsOfflineStateWithoutFakeZeros() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                AirQualityDetailSheet(
                    airQualityState = AirQualityUiState.Error("Offline"),
                    language = AppLanguage.RUSSIAN,
                    onRefresh = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithTag("air_quality_error_card").assertIsDisplayed()
        composeRule.onNodeWithText("Данные недоступны офлайн").assertIsDisplayed()
    }

    @Test
    fun offlineErrorStateAndRouteAirSegmentsRenderClearlyOnTrackerScreen() {
        val route = EcoAlternativeRoute(
            id = "r1",
            name = "ул. Баумана",
            routeType = "Пешком",
            isEcoWinner = true,
            distanceMeters = 1800,
            durationMinutes = 22,
            exposureScore = 20,
            exposureCategory = ExposureCategory.LOW,
            greenZonePercent = 30,
            roadProximityPercent = 20,
            pm25Avg = 4.5f,
            summaryRationale = "Казань",
            points = listOf(RoutePoint(55.7985, 49.1052, 0L), RoutePoint(55.7915, 49.1155, 1L))
        )

        val profile = RouteAirProfileUiState.Success(
            segments = listOf(
                RouteAirSegmentProfile(1, 0.0f, 0.9f, 55.797, 49.107, 55.80, 49.10, 0.5, 19, 4.5f, 4.6f, 4.6f),
                RouteAirSegmentProfile(2, 0.9f, 1.8f, 55.793, 49.113, 55.80, 49.10, 0.9, 22, 5.1f, 5.5f, 6.2f)
            ),
            avgAqi = 21,
            maxAqi = 22,
            updatedAtLabel = "2026-12-07 14:00"
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = UserLocation(55.796127, 49.106405, hasRealFix = true, isMock = false),
                    airQualityState = AirQualityUiState.Error("Offline"),
                    weather = WeatherData(2.0f, 70, 10f, 180, 0f, "Overcast"),
                    activePlannedRoute = route,
                    alternativeRoutes = listOf(route),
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
                    routePlannerState = RoutePlannerUiState(
                        routeBuildState = RouteBuildUiState.Success(listOf(route), 0)
                    ),
                    mapAirGridSamples = listOf(
                        AirGridSample(55.80, 49.10, 0.5, 19, 26, 4.5f, 4.6f)
                    ),
                    routeAirProfileState = profile
                )
            }
        }

        // Route Air Quality card expands on tap to show segment breakdown
        composeRule.onNodeWithTag("route_air_profile_card").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(350)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("route_air_segment_1").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("route_air_segment_2").performScrollTo().assertIsDisplayed()
    }
}
