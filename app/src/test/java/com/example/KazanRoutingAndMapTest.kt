package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.api.GeocodedPlace
import com.example.data.api.RouteTravelMode
import com.example.data.api.RoutingAndGeocodingClient
import com.example.data.model.AirQualityData
import com.example.data.model.AirQualityUiState
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.ExposureCategory
import com.example.data.model.NavigationStep
import com.example.data.model.RoutePoint
import com.example.data.model.WeatherData
import com.example.domain.AppLanguage
import com.example.domain.UserLocation
import com.example.ui.GeocodeSearchUiState
import com.example.ui.MapPickTarget
import com.example.ui.NavigationUiState
import com.example.ui.RouteBuildUiState
import com.example.ui.RoutePlannerUiState
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.TrackerScreen
import com.example.ui.theme.MyApplicationTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class KazanRoutingAndMapTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var server: HttpServer? = null
    private val recordedPaths = mutableListOf<String>()
    private var nominatimShouldFail = false
    private var osrmShouldFail = false

    private val sampleAir = AirQualityData(
        pm25 = 7.2f,
        pm10 = 14.0f,
        no2 = 15.0f,
        o3 = 40.0f,
        so2 = 3.0f,
        co = 190f,
        europeanAqi = 20,
        usAqi = 25
    )

    private val sampleWeather = WeatherData(
        temperatureC = 5.0f,
        humidityPercent = 70,
        windSpeedKmh = 12.0f,
        windDirectionDeg = 210,
        precipitationMm = 0f,
        weatherDescription = "Mainly clear"
    )

    @Before
    fun setupHttpServer() {
        recordedPaths.clear()
        nominatimShouldFail = false
        osrmShouldFail = false

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/search") { ex ->
                recordedPaths.add(ex.requestURI.toString())
                if (nominatimShouldFail) {
                    val err = """{"error":"Rate limited"}""".toByteArray()
                    ex.sendResponseHeaders(503, err.size.toLong())
                    ex.responseBody.use { it.write(err) }
                    return@createContext
                }
                val query = ex.requestURI.query ?: ""
                val body = if (query.contains("несуществующий", ignoreCase = true)) {
                    "[]"
                } else {
                    """
                    [
                      {
                        "place_id": 1001,
                        "lat": "55.798551",
                        "lon": "49.106324",
                        "name": "Казанский Кремль",
                        "display_name": "Казанский Кремль, Кремлёвская улица, Казань, Татарстан, Россия",
                        "address": {
                          "tourism": "Казанский Кремль",
                          "road": "Кремлёвская улица",
                          "city": "Казань"
                        }
                      },
                      {
                        "place_id": 1002,
                        "lat": "55.791500",
                        "lon": "49.115500",
                        "name": "улица Баумана",
                        "display_name": "улица Баумана, Вахитовский район, Казань, Россия",
                        "address": {
                          "road": "улица Баумана",
                          "suburb": "Вахитовский район",
                          "city": "Казань"
                        }
                      }
                    ]
                    """.trimIndent()
                }
                val bytes = body.toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }

            createContext("/reverse") { ex ->
                recordedPaths.add(ex.requestURI.toString())
                val body = """
                {
                  "place_id": 2001,
                  "lat": "55.798500",
                  "lon": "49.105200",
                  "name": "Спасская башня",
                  "display_name": "Кремлёвская улица, 2, Казань",
                  "address": {
                    "road": "Кремлёвская улица",
                    "house_number": "2",
                    "city": "Казань"
                  }
                }
                """.trimIndent()
                val bytes = body.toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }

            createContext("/api") { ex ->
                recordedPaths.add(ex.requestURI.toString())
                val query = ex.requestURI.query ?: ""
                val body = if (query.contains("несуществующий", ignoreCase = true)) {
                    """{"features":[]}"""
                } else {
                    """
                    {
                      "features": [
                        {
                          "geometry": { "coordinates": [49.1155, 55.7915] },
                          "properties": {
                            "name": "улица Баумана",
                            "district": "Вахитовский район",
                            "city": "Казань",
                            "state": "Татарстан"
                          }
                        }
                      ]
                    }
                    """.trimIndent()
                }
                val bytes = body.toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }

            createContext("/routed-") { ex ->
                recordedPaths.add(ex.requestURI.toString())
                if (osrmShouldFail) {
                    val err = """{"code":"NoRoute","message":"Impossible route"}""".toByteArray()
                    ex.sendResponseHeaders(200, err.size.toLong())
                    ex.responseBody.use { it.write(err) }
                    return@createContext
                }
                val path = ex.requestURI.path
                val isCar = path.contains("routed-car")
                val duration = if (isCar) 310.0 else 960.0
                val body = """
                {
                  "code": "Ok",
                  "routes": [
                    {
                      "distance": 1350.4,
                      "duration": $duration,
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [
                          [49.1052, 55.7985],
                          [49.1078, 55.7966],
                          [49.1112, 55.7941],
                          [49.1155, 55.7915]
                        ]
                      },
                      "legs": [
                        {
                          "distance": 1350.4,
                          "duration": $duration,
                          "summary": "улица Баумана",
                          "steps": [
                            {
                              "distance": 450.0,
                              "duration": 300.0,
                              "name": "Кремлёвская улица",
                              "maneuver": { "type": "depart", "modifier": "straight", "location": [49.1052, 55.7985] }
                            },
                            {
                              "distance": 850.0,
                              "duration": 620.0,
                              "name": "улица Баумана",
                              "maneuver": { "type": "turn", "modifier": "right", "location": [49.1078, 55.7966] }
                            },
                            {
                              "distance": 0.0,
                              "duration": 0.0,
                              "name": "улица Баумана",
                              "maneuver": { "type": "arrive", "location": [49.1155, 55.7915] }
                            }
                          ]
                        }
                      ]
                    },
                    {
                      "distance": 1520.0,
                      "duration": ${duration + 180.0},
                      "geometry": {
                        "type": "LineString",
                        "coordinates": [
                          [49.1052, 55.7985],
                          [49.1095, 55.7975],
                          [49.1142, 55.7938],
                          [49.1155, 55.7915]
                        ]
                      },
                      "legs": [
                        {
                          "distance": 1520.0,
                          "duration": ${duration + 180.0},
                          "summary": "Профсоюзная улица",
                          "steps": []
                        }
                      ]
                    }
                  ]
                }
                """.trimIndent()
                val bytes = body.toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }

            start()
        }

        val port = server!!.address.port
        val baseUrl = "http://127.0.0.1:$port/"
        RoutingAndGeocodingClient.overrideBaseUrlsForTesting(
            nominatimBaseUrl = baseUrl,
            photonBaseUrl = baseUrl,
            osrmBaseUrl = baseUrl,
            fallbackOsrmBaseUrl = baseUrl
        )
    }

    @After
    fun teardown() {
        server?.stop(0)
    }

    @Test
    fun kazanAddressSearchSupportsNominatimPhotonFallbackAndEmptyResult() = runTest {
        // 1. Primary Nominatim search for Kazan Kremlin
        val kremlinRes = RoutingAndGeocodingClient.searchPlaces("Казанский Кремль")
        assertTrue(kremlinRes.isSuccess)
        val places = kremlinRes.getOrThrow()
        assertEquals(2, places.size)
        assertEquals("Казанский Кремль", places[0].name)
        assertEquals(55.798551, places[0].latitude, 0.0001)
        assertEquals(49.106324, places[0].longitude, 0.0001)

        // 2. Photon fallback when Nominatim returns 503
        nominatimShouldFail = true
        val fallbackRes = RoutingAndGeocodingClient.searchPlaces("улица Баумана")
        assertTrue(fallbackRes.isSuccess)
        assertEquals("улица Баумана", fallbackRes.getOrThrow().first().name)
        assertTrue(recordedPaths.any { it.startsWith("/api?") })

        // 3. Empty query result returns empty list cleanly (no invented places)
        nominatimShouldFail = false
        val emptyRes = RoutingAndGeocodingClient.searchPlaces("несуществующийадрес123")
        assertTrue(emptyRes.isSuccess)
        assertTrue(emptyRes.getOrThrow().isEmpty())
    }

    @Test
    fun reverseGeocodeAndOsrmMultiProfileRoutingFromKremlinToBauman() = runTest {
        // Reverse geocode coordinate inside Kazan Kremlin
        val revRes = RoutingAndGeocodingClient.reverseGeocode(55.7985, 49.1052)
        assertTrue(revRes.isSuccess)
        assertEquals("Спасская башня", revRes.getOrThrow().name)

        // Walk route Kremlin -> Bauman
        val walkRes = RoutingAndGeocodingClient.fetchRealRoutes(
            originLat = 55.7985,
            originLon = 49.1052,
            destLat = 55.7915,
            destLon = 49.1155,
            mode = RouteTravelMode.WALK,
            airQuality = sampleAir,
            weather = sampleWeather,
            language = AppLanguage.RUSSIAN
        )
        assertTrue(walkRes.isSuccess)
        val walkRoutes = walkRes.getOrThrow()
        assertEquals(2, walkRoutes.size)
        assertEquals(1350, walkRoutes[0].distanceMeters)
        assertEquals(16, walkRoutes[0].durationMinutes)
        assertEquals(4, walkRoutes[0].points.size)
        assertEquals(3, walkRoutes[0].steps.size)
        assertTrue(recordedPaths.any { it.contains("/routed-foot/route/v1/foot/") })

        // Bike & Car profiles hit routed-bike & routed-car with distinct durations
        val bikeRes = RoutingAndGeocodingClient.fetchRealRoutes(
            55.7985, 49.1052, 55.7915, 49.1155,
            RouteTravelMode.BIKE, sampleAir, sampleWeather, AppLanguage.RUSSIAN
        )
        assertTrue(bikeRes.isSuccess)
        assertTrue(recordedPaths.any { it.contains("/routed-bike/route/v1/bike/") })

        val carRes = RoutingAndGeocodingClient.fetchRealRoutes(
            55.7985, 49.1052, 55.7915, 49.1155,
            RouteTravelMode.CAR, sampleAir, sampleWeather, AppLanguage.RUSSIAN
        )
        assertTrue(carRes.isSuccess)
        assertEquals(5, carRes.getOrThrow()[0].durationMinutes)
        assertTrue(recordedPaths.any { it.contains("/routed-car/route/v1/driving/") })

        // OSRM failure returns Result.failure rather than fake straight-line route
        osrmShouldFail = true
        val failRes = RoutingAndGeocodingClient.fetchRealRoutes(
            55.7985, 49.1052, 55.7915, 49.1155,
            RouteTravelMode.WALK, sampleAir, sampleWeather, AppLanguage.RUSSIAN
        )
        assertTrue(failRes.isFailure)
    }

    @Test
    fun trackerScreenRouteSearchPickOnMapAlternativesAndErrorStatesWork() {
        val routeA = EcoAlternativeRoute(
            id = "osrm_walk_0",
            name = "Основной маршрут",
            routeType = "Пешком • OSM (улица Баумана)",
            isEcoWinner = true,
            distanceMeters = 1350,
            durationMinutes = 16,
            exposureScore = 24,
            exposureCategory = ExposureCategory.LOW,
            greenZonePercent = 65,
            roadProximityPercent = 15,
            pm25Avg = 7.2f,
            summaryRationale = "улица Баумана",
            points = listOf(
                RoutePoint(55.7985, 49.1052, 0L),
                RoutePoint(55.7950, 49.1100, 1L),
                RoutePoint(55.7915, 49.1155, 2L)
            ),
            steps = listOf(NavigationStep("Начните движение на Кремлёвская улица", 450))
        )
        val routeB = routeA.copy(
            id = "osrm_walk_1",
            name = "Альтернатива 2",
            isEcoWinner = false,
            distanceMeters = 1520,
            durationMinutes = 19,
            exposureScore = 31
        )

        var isSearchOpen by mutableStateOf(true)
        var plannerState by mutableStateOf(
            RoutePlannerUiState(
                originPlace = GeocodedPlace("Казанский Кремль", "Казань", 55.7985, 49.1052),
                destinationPlace = GeocodedPlace("улица Баумана", "Казань", 55.7915, 49.1155),
                originQuery = "Казанский Кремль",
                destinationQuery = "улица Баумана",
                geocodeState = GeocodeSearchUiState.Success(
                    listOf(GeocodedPlace("улица Баумана", "Вахитовский район, Казань", 55.7915, 49.1155))
                ),
                routeBuildState = RouteBuildUiState.Success(listOf(routeA, routeB), selectedIndex = 0)
            )
        )
        var activeRoute by mutableStateOf<EcoAlternativeRoute?>(routeA)

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = UserLocation(55.796127, 49.106405, hasRealFix = true, isMock = false),
                    airQualityState = AirQualityUiState.Success(sampleAir),
                    weather = sampleWeather,
                    activePlannedRoute = activeRoute,
                    alternativeRoutes = listOf(routeA, routeB),
                    navigationState = NavigationUiState(),
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    mapTileProvider = MapTileProvider.HYBRID_VECTOR,
                    isSearchOpen = isSearchOpen,
                    onToggleSearch = { isSearchOpen = !isSearchOpen },
                    onCloseSearch = { isSearchOpen = false },
                    onPlanRoute = { _, _, _ -> },
                    onClearPlannedRoute = {
                        activeRoute = null
                        plannerState = plannerState.copy(routeBuildState = RouteBuildUiState.Idle)
                    },
                    onStartNavigation = {},
                    onStopNavigation = {},
                    onSelectPreset = {},
                    onApplyRouteToTracker = {},
                    onToggleTrackingActive = {},
                    onRefreshAirQuality = {},
                    routePlannerState = plannerState,
                    onTravelModeChange = { mode ->
                        plannerState = plannerState.copy(travelMode = mode)
                    },
                    onStartMapPick = { target ->
                        plannerState = plannerState.copy(mapPickTarget = target)
                    },
                    onCancelMapPick = {
                        plannerState = plannerState.copy(mapPickTarget = MapPickTarget.NONE)
                    },
                    onSelectAlternativeRoute = { idx ->
                        val cur = plannerState.routeBuildState as RouteBuildUiState.Success
                        plannerState = plannerState.copy(routeBuildState = cur.copy(selectedIndex = idx))
                        activeRoute = cur.routes[idx]
                    },
                    onRetryBuildRoute = { isSearchOpen = false }
                )
            }
        }

        // Verify Search Card shows Origin, Destination, Modes, and Search Results
        composeRule.onNodeWithTag("floating_search_card").assertIsDisplayed()
        composeRule.onNodeWithTag("origin_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("address_search_input").assertIsDisplayed()
        composeRule.onNodeWithTag("search_result_item_0").assertIsDisplayed()

        // Close search -> Bottom Route Summary Sheet appears with Alternatives & Modes
        composeRule.onNodeWithTag("close_search_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("route_summary_card").assertIsDisplayed()
        composeRule.onNodeWithText("16 мин").assertIsDisplayed()
        composeRule.onNodeWithTag("route_alt_chip_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("19 мин").assertIsDisplayed()

        // Switch travel mode to Car
        composeRule.onNodeWithTag("mode_chip_car").performClick()
        composeRule.waitForIdle()
        assertEquals(RouteTravelMode.CAR, plannerState.travelMode)

        // Open Search and tap Pick Origin on Map -> Map Pick Banner renders and cancels cleanly
        composeRule.onNodeWithTag("top_search_button").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("floating_search_card").assertIsDisplayed()
        composeRule.onNodeWithTag("pick_origin_on_map_button").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_pick_mode_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("cancel_map_pick_button").performClick()
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_pick_mode_banner").assertDoesNotExist()

        // Verify loading and error route states render explicitly without fake routes
        plannerState = plannerState.copy(routeBuildState = RouteBuildUiState.Loading)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("route_loading_card").assertIsDisplayed()

        plannerState = plannerState.copy(routeBuildState = RouteBuildUiState.Error("OSRM offline"))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("route_error_card").assertIsDisplayed()
        composeRule.onNodeWithTag("retry_route_button").assertIsDisplayed()
    }
}
