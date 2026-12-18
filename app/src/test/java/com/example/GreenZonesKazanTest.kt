package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.ApiClient
import com.example.data.api.OverpassClient
import com.example.data.api.RouteTravelMode
import com.example.data.api.RoutingAndGeocodingClient
import com.example.data.local.AppDatabase
import com.example.data.model.AirDataOrigin
import com.example.data.model.AirGridSample
import com.example.data.model.AirQualityData
import com.example.data.model.AirQualityUiState
import com.example.data.model.CityAirBaseline
import com.example.data.model.DataReliability
import com.example.data.model.GreenZone
import com.example.data.model.GreenZoneAirMetrics
import com.example.data.model.GreenZonePolygon
import com.example.data.model.GreenZoneType
import com.example.data.model.GreenZoneUrbanFactors
import com.example.data.model.GreenZonesUiState
import com.example.data.model.LatLonPoint
import com.example.data.model.WeatherData
import com.example.data.repository.AirQualityRepository
import com.example.data.repository.GreenZoneRepository
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode
import com.example.domain.GreenZoneEvaluator
import com.example.domain.GreenZoneGeometryProcessor
import com.example.domain.OsmUrbanEnvironmentData
import com.example.domain.RawOsmGreenCandidate
import com.example.domain.RawOsmRoad
import com.example.domain.UserLocation
import com.example.ui.MainViewModel
import com.example.ui.NavigationUiState
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TrackerScreen
import com.example.ui.theme.MyApplicationTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.net.InetSocketAddress

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class GreenZonesKazanTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private var server: HttpServer? = null
    private var baseUrl: String = ""

    @Volatile
    private var overpassShouldFail = false

    @Volatile
    private var airShouldReturnNulls = false

    @Volatile
    private var airShouldFail = false

    private val recordedOsrmRequests = mutableListOf<String>()

    private val kazanCenter = UserLocation(
        latitude = 55.796127,
        longitude = 49.106405,
        hasRealFix = true,
        isMock = false
    )

    private val sampleWeather = WeatherData(
        temperatureC = 6.5f,
        humidityPercent = 66,
        windSpeedKmh = 14.0f,
        windDirectionDeg = 225,
        precipitationMm = 0f,
        weatherDescription = "Partly cloudy",
        timestampFormatted = "2026-12-09 11:00"
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("road_guide_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        runBlocking { AppDatabase.getDatabase(app).greenZoneDao().pruneExpiredOsmGeometry(Long.MAX_VALUE) }
        AirQualityRepository.clearCacheForTesting()
        overpassShouldFail = false
        airShouldReturnNulls = false
        airShouldFail = false
        recordedOsrmRequests.clear()

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/interpreter") { ex ->
                if (overpassShouldFail) {
                    val err = """{"remark":"Overpass offline"}""".toByteArray()
                    ex.responseHeaders.set("Content-Type", "application/json")
                    ex.sendResponseHeaders(503, err.size.toLong())
                    ex.responseBody.use { it.write(err) }
                    return@createContext
                }
                val body = KAZAN_OVERPASS_JSON.toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/v1/air-quality") { ex ->
                if (airShouldFail) {
                    val err = """{"error":true}""".toByteArray()
                    ex.responseHeaders.set("Content-Type", "application/json")
                    ex.sendResponseHeaders(503, err.size.toLong())
                    ex.responseBody.use { it.write(err) }
                    return@createContext
                }
                val q = ex.requestURI.query.orEmpty()
                val isBatch = q.contains(",") && q.contains("latitude=") && q.substringAfter("latitude=").substringBefore("&").contains(",")
                val responseJson = if (airShouldReturnNulls) {
                    if (isBatch) {
                        """[{"latitude":55.796,"longitude":49.106,"current":{"time":"2026-12-09T11:00","pm2_5":null,"pm10":null,"nitrogen_dioxide":null,"european_aqi":null}}]"""
                    } else {
                        """{"latitude":55.796,"longitude":49.106,"current":{"time":"2026-12-09T11:00","pm2_5":null,"pm10":null,"nitrogen_dioxide":null,"european_aqi":null,"ozone":null,"sulphur_dioxide":null,"carbon_monoxide":null,"us_aqi":null}}"""
                    }
                } else {
                    if (isBatch) {
                        val lats = q.substringAfter("latitude=").substringBefore("&").split("%2C", ",")
                        val items = lats.mapIndexed { idx, rawLat ->
                            val latNum = rawLat.toDoubleOrNull() ?: 55.796
                            val lonNum = 49.106 + idx * 0.005
                            // City grid higher around arterial roads (~14-18 pm2.5), cleaner near parks (~9-11)
                            val pm25 = if (latNum > 55.82) 19.5 else 15.8
                            """{"latitude":$latNum,"longitude":$lonNum,"current":{"time":"2026-12-09T11:00","pm2_5":$pm25,"pm10":24.0,"nitrogen_dioxide":28.0,"european_aqi":36,"us_aqi":42}}"""
                        }
                        "[${items.joinToString(",")}]"
                    } else {
                        """{"latitude":55.796,"longitude":49.106,"timezone":"Europe/Moscow","timezone_abbreviation":"MSK","current":{"time":"2026-12-09T11:00","pm2_5":15.8,"pm10":24.0,"nitrogen_dioxide":28.0,"ozone":44.0,"sulphur_dioxide":3.0,"carbon_monoxide":210.0,"european_aqi":36,"us_aqi":42}}"""
                    }
                }
                val bytes = responseJson.toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }

            createContext("/v1/forecast") { ex ->
                val body = """{"current":{"time":"2026-12-09T11:00","temperature_2m":6.5,"apparent_temperature":4.0,"relative_humidity_2m":66,"cloud_cover":30,"surface_pressure":1016.0,"precipitation":0.0,"wind_speed_10m":14.0,"wind_gusts_10m":20.0,"wind_direction_10m":225,"weather_code":2,"uv_index":1.5}}""".toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/routed-foot/") { ex ->
                recordedOsrmRequests.add(ex.requestURI.toString())
                val body = """
                    {
                      "code": "Ok",
                      "routes": [
                        {
                          "distance": 420.0,
                          "duration": 310.0,
                          "geometry": {
                            "type": "LineString",
                            "coordinates": [
                              [49.106405, 55.796127],
                              [49.112500, 55.795500],
                              [49.118800, 55.794900]
                            ]
                          },
                          "legs": [
                            {
                              "distance": 420.0,
                              "duration": 310.0,
                              "summary": "ул. Дзержинского -> Парк Чёрное озеро",
                              "steps": [
                                {"distance": 210.0, "duration": 155.0, "name": "ул. Дзержинского", "maneuver": {"type": "depart", "modifier": "straight", "location": [49.106405, 55.796127]}},
                                {"distance": 210.0, "duration": 155.0, "name": "Вход в парк Чёрное озеро", "maneuver": {"type": "arrive", "location": [49.118800, 55.794900]}}
                              ]
                            }
                          ]
                        }
                      ]
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/") { ex ->
                val bytes = "[]".toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
            start()
        }

        baseUrl = "http://127.0.0.1:${server!!.address.port}/"
        OverpassClient.overrideBaseUrlsForTesting(baseUrl, baseUrl)
        ApiClient.overrideBaseUrlsForTesting(airUrl = baseUrl, weatherUrl = baseUrl, sensorUrl = baseUrl)
        RoutingAndGeocodingClient.overrideBaseUrlsForTesting(
            nominatimBaseUrl = baseUrl,
            photonBaseUrl = baseUrl,
            osrmBaseUrl = baseUrl,
            fallbackOsrmBaseUrl = baseUrl
        )
    }

    @After
    fun tearDown() {
        OverpassClient.resetTestOverrides()
        ApiClient.resetTestOverrides()
        RoutingAndGeocodingClient.overrideBaseUrlsForTesting(
            nominatimBaseUrl = "https://nominatim.openstreetmap.org/",
            photonBaseUrl = "https://photon.komoot.io/",
            osrmBaseUrl = "https://routing.openstreetmap.de/",
            fallbackOsrmBaseUrl = "https://router.project-osrm.org/"
        )
        AirQualityRepository.clearCacheForTesting()
        app.getSharedPreferences("road_guide_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        server?.stop(0)
    }

    private fun awaitCondition(timeoutMs: Long = 6_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    // 1. Black Lake (Чёрное озеро) bounded by streets + interior pond excluded as polygon hole
    @Test
    fun scenario01_blackLakeBoundedByStreetsWithPondHoleExcluded() {
        val raw = OverpassClient.parseOverpassResponse(
            com.squareup.moshi.Moshi.Builder()
                .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                .build()
                .adapter(com.example.data.api.OverpassResponse::class.java)
                .fromJson(KAZAN_OVERPASS_JSON)!!
        )
        val processed = GreenZoneGeometryProcessor.processOsmEnvironment(raw)
        val blackLake = processed.firstOrNull { it.name.contains("Чёрное озеро") }
        assertNotNull("Парк Чёрное озеро должен быть выделен", blackLake)
        assertTrue(blackLake!!.isInsideUrbanEnvironment)
        assertFalse(blackLake.isExcludedIndustrial)

        val poly = blackLake.polygons.first()
        assertTrue("Граница парка должна содержать реальные вершины OSM (>= 5)", poly.outerRing.size >= 5)
        assertTrue("Внутри парка должен быть вырезан пруд Чёрное озеро как inner hole", poly.innerRings.isNotEmpty())

        // Point on walking lawn inside Black Lake matches hit-test; point inside pond hole is excluded
        assertTrue(GreenZoneGeometryProcessor.pointInPolygon(55.7955, 49.1190, poly))
        assertFalse(GreenZoneGeometryProcessor.pointInPolygon(55.7946, 49.1200, poly))
    }

    // 2. Gorky Park cut by Ershova highway -> road intersection splits polygon instead of crossing highway
    @Test
    fun scenario02_gorkyParkSplitByRoadIntoNonRoadFragments() {
        val parkPoly = GreenZonePolygon(
            outerRing = GreenZoneGeometryProcessor.ensureClosedRing(
                listOf(
                    LatLonPoint(55.7955, 49.1480),
                    LatLonPoint(55.7955, 49.1550),
                    LatLonPoint(55.7995, 49.1550),
                    LatLonPoint(55.7995, 49.1480)
                )
            )
        )
        val ershovaRoad = RawOsmRoad(
            osmId = "road_ershova",
            highway = "primary",
            name = "ул. Николая Ершова",
            points = listOf(
                LatLonPoint(55.7945, 49.1515),
                LatLonPoint(55.8005, 49.1515)
            )
        )
        val env = OsmUrbanEnvironmentData(
            greenCandidates = listOf(
                RawOsmGreenCandidate("way_gorky", "Парк Горького", GreenZoneType.PARK, listOf(parkPoly), "leisure=park")
            ),
            roads = listOf(ershovaRoad),
            footways = listOf(listOf(LatLonPoint(55.7960, 49.1490), LatLonPoint(55.7985, 49.1505))),
            waterPolygons = emptyList(),
            waterLines = emptyList(),
            industrialPolygons = emptyList(),
            urbanLandusePolygons = emptyList(),
            urbanBuildingPoints = buildUrbanQuadrantsAround(55.7975, 49.1515, 0.005)
        )

        val processed = GreenZoneGeometryProcessor.processOsmEnvironment(env)
        val gorkyZones = processed.filter { it.name == "Парк Горького" }
        assertEquals("Дорога должна разбить пересечённый полигон на две части по обе стороны", 2, gorkyZones.sumOf { it.polygons.size })

        // Center corridor along road (lon = 49.1515) must NOT lie inside either split polygon
        val pointOnRoad = gorkyZones.flatMap { it.polygons }.any {
            GreenZoneGeometryProcessor.pointInPolygon(55.7975, 49.1515, it)
        }
        assertFalse("Проезжая часть улицы не должна входить в зелёную зону", pointOnRoad)
    }

    // 3. Lake Kaban / Kazanka waterfront embankment gets waterfront factor & clean air score
    @Test
    fun scenario03_waterfrontKabanKazankaDetectsWaterAndScoresClean() {
        val raw = OverpassClient.parseOverpassResponse(
            com.squareup.moshi.Moshi.Builder()
                .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                .build()
                .adapter(com.example.data.api.OverpassResponse::class.java)
                .fromJson(KAZAN_OVERPASS_JSON)!!
        )
        val processed = GreenZoneGeometryProcessor.processOsmEnvironment(raw)
        val kabanPark = processed.firstOrNull { it.name.contains("Кабан") }
        assertNotNull("Набережная/сквер у оз. Кабан должен присутствовать", kabanPark)
        assertTrue("Должен распознаваться контакт с водоёмом", kabanPark!!.urbanFactors.isWaterfront)
    }

    // 4. Industrial territory (Kazanorgsintez / Tankovaya promzona) strictly excluded
    @Test
    fun scenario04_industrialZoneStrictlyExcludedFromGreenZones() {
        val raw = OverpassClient.parseOverpassResponse(
            com.squareup.moshi.Moshi.Builder()
                .add(com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory())
                .build()
                .adapter(com.example.data.api.OverpassResponse::class.java)
                .fromJson(KAZAN_OVERPASS_JSON)!!
        )
        val processed = GreenZoneGeometryProcessor.processOsmEnvironment(raw)
        val industrialGreen = processed.firstOrNull { it.name.contains("Промзона") }
        assertTrue(
            "Промышленная озеленённая зона должна быть помечена как промышленно-исключённая",
            industrialGreen == null || industrialGreen.isExcludedIndustrial
        )

        val dao = AppDatabase.getDatabase(app).greenZoneDao()
        val repo = GreenZoneRepository(dao)
        val res = runBlocking {
            repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
        }
        assertTrue(res is GreenZonesUiState.Ready)
        val ready = res as GreenZonesUiState.Ready
        assertFalse(
            "Подтверждённые зелёные зоны не могут включать промзону",
            ready.zones.any { it.name.contains("Промзона") }
        )
        assertTrue(
            "Все подтверждённые зелёные зоны обязаны иметь загрязнение строго ниже среднего по городу",
            ready.zones.all { it.airMetrics.isBelowCityAverage && it.airMetrics.deltaVsCityCompositePercent < 0f }
        )
    }

    // 5. Out-of-city rural / forest outside urban fabric excluded
    @Test
    fun scenario05_outOfCityRuralForestExcluded() {
        val mariWildForest = GreenZonePolygon(
            outerRing = GreenZoneGeometryProcessor.ensureClosedRing(
                listOf(
                    LatLonPoint(55.9100, 48.8500),
                    LatLonPoint(55.9100, 48.9200),
                    LatLonPoint(55.9500, 48.9200),
                    LatLonPoint(55.9500, 48.8500)
                )
            )
        )
        val env = OsmUrbanEnvironmentData(
            greenCandidates = listOf(
                RawOsmGreenCandidate("way_rural_forest", "Загородный лес", GreenZoneType.URBAN_FOREST, listOf(mariWildForest), "natural=wood")
            ),
            roads = emptyList(),
            footways = emptyList(),
            waterPolygons = emptyList(),
            waterLines = emptyList(),
            industrialPolygons = emptyList(),
            urbanLandusePolygons = emptyList(),
            urbanBuildingPoints = emptyList() // Zero adjacent urban fabric -> outside city
        )
        val processed = GreenZoneGeometryProcessor.processOsmEnvironment(env)
        assertFalse(
            "Загородный лесной массив без городской застройки не должен попадать в городские зелёные зоны",
            processed.any { it.isInsideUrbanEnvironment }
        )
    }

    // 6. Two adjacent parks separated by a vehicular road stay independent (never bridged across road)
    @Test
    fun scenario06_roadSeparatedParksAreNeverMergedTogether() {
        val westPatch = GreenZonePolygon(
            outerRing = GreenZoneGeometryProcessor.ensureClosedRing(
                listOf(
                    LatLonPoint(55.7910, 49.1100),
                    LatLonPoint(55.7910, 49.1120),
                    LatLonPoint(55.7925, 49.1120),
                    LatLonPoint(55.7925, 49.1100)
                )
            )
        )
        val eastPatch = GreenZonePolygon(
            outerRing = GreenZoneGeometryProcessor.ensureClosedRing(
                listOf(
                    LatLonPoint(55.7910, 49.1124),
                    LatLonPoint(55.7910, 49.1144),
                    LatLonPoint(55.7925, 49.1144),
                    LatLonPoint(55.7925, 49.1124)
                )
            )
        )
        val dividerRoad = RawOsmRoad(
            osmId = "way_lobachevsky",
            highway = "secondary",
            name = "ул. Лобачевского",
            points = listOf(
                LatLonPoint(55.7905, 49.1122),
                LatLonPoint(55.7930, 49.1122)
            )
        )
        val env = OsmUrbanEnvironmentData(
            greenCandidates = listOf(
                RawOsmGreenCandidate("way_west", "Ленинский сад", GreenZoneType.SQUARE_GARDEN, listOf(westPatch), "leisure=park"),
                RawOsmGreenCandidate("way_east", "Сад Эрмитаж", GreenZoneType.SQUARE_GARDEN, listOf(eastPatch), "leisure=park")
            ),
            roads = listOf(dividerRoad),
            footways = emptyList(),
            waterPolygons = emptyList(),
            waterLines = emptyList(),
            industrialPolygons = emptyList(),
            urbanLandusePolygons = emptyList(),
            urbanBuildingPoints = buildUrbanQuadrantsAround(55.7918, 49.1122, 0.004)
        )
        val processed = GreenZoneGeometryProcessor.processOsmEnvironment(env)
        assertEquals("Разделённые дорогой скверы должны оставаться отдельными зонами", 2, processed.size)
    }

    // 7. Missing air telemetry -> InsufficientData (never fakes clean air or 0 pollutants)
    @Test
    fun scenario07_missingAirTelemetryRefusesFakeGreenZones() {
        airShouldReturnNulls = true
        val dao = AppDatabase.getDatabase(app).greenZoneDao()
        val repo = GreenZoneRepository(dao)

        val result = runBlocking {
            repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
        }
        assertTrue(
            "При отсутствии экологических измерений должно возвращаться InsufficientData",
            result is GreenZonesUiState.InsufficientData
        )
    }

    // 8. Offline Room cache fallback preserves real saved zones when Overpass & API are down
    @Test
    fun scenario08_offlineRoomCacheFallbackWorksWhenNetworkUnavailable() {
        val dao = AppDatabase.getDatabase(app).greenZoneDao()
        val repo = GreenZoneRepository(dao)

        val online = runBlocking {
            repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
        }
        assertTrue(online is GreenZonesUiState.Ready)
        val onlineZones = (online as GreenZonesUiState.Ready).zones
        assertTrue(onlineZones.isNotEmpty())

        // Simulate complete offline loss & clear in-memory cache
        repo.clearMemoryForTesting()
        overpassShouldFail = true
        airShouldFail = true

        val offline = runBlocking {
            repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
        }
        assertTrue("Офлайн должен вернуть кэш из Room", offline is GreenZonesUiState.Ready)
        val offlineReady = offline as GreenZonesUiState.Ready
        assertTrue(offlineReady.isFromOfflineCache)
        assertEquals(onlineZones.size, offlineReady.zones.size)
        assertEquals(DataReliability.STALE_OR_OFFLINE, offlineReady.zones.first().airMetrics.reliability)
    }

    // 9. Clicking polygon opens GreenZoneInfoSheet with city average comparison & metrics
    @Test
    fun scenario09_tappingGreenZoneDisplaysInfoSheetWithCityComparison() {
        val zone = sampleBlackLakeZone()
        val baseline = CityAirBaseline(16.2f, 25.0f, 28.0f, 38, 6, 1, System.currentTimeMillis(), "11:00", false)
        var selected by mutableStateOf<GreenZone?>(zone)

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = kazanCenter,
                    airQualityState = AirQualityUiState.Success(AirQualityData(16.2f, 25.0f, 28f, 44f, 3f, 210f, 38, 42)),
                    weather = sampleWeather,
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
                    showGreenZones = true,
                    greenZonesState = GreenZonesUiState.Ready(listOf(zone), baseline),
                    selectedGreenZone = selected,
                    onGreenZoneSelected = { selected = it }
                )
            }
        }

        composeRule.onNodeWithTag("green_zone_info_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("green_zone_sheet_title").assertIsDisplayed()
        composeRule.onNodeWithText("Парк Чёрное озеро").assertIsDisplayed()
        composeRule.onNodeWithTag("green_zone_city_comparison_card").assertIsDisplayed()
        composeRule.onNodeWithTag("build_route_to_green_zone_button").assertIsDisplayed()
        composeRule.onNodeWithTag("green_zone_air_details_button").assertIsDisplayed()

        // Hit-test directly verifies pond hole inside polygon does not trigger click while lawn does
        assertEquals(zone, GreenZoneEvaluator.findGreenZoneAt(55.7955, 49.1190, listOf(zone)))
        assertNull(GreenZoneEvaluator.findGreenZoneAt(55.7946, 49.1200, listOf(zone)))
    }

    // 10. Clicking "Построить маршрут" builds a real OSRM walking route to nearest boundary entrance
    @Test
    fun scenario10_buildRouteFromGreenZoneBuildsOsrmWalkingRoute() {
        val vm = MainViewModel(app)
        try {
            val zone = sampleBlackLakeZone()
            val expectedEntry = GreenZoneGeometryProcessor.nearestBoundaryPoint(
                kazanCenter.latitude,
                kazanCenter.longitude,
                zone.polygons
            )
            vm.buildEcoRouteToGreenZone(zone)

            awaitCondition {
                vm.activePlannedRoute.value != null && vm.routePlannerState.value.travelMode == RouteTravelMode.WALK
            }
            val route = vm.activePlannedRoute.value!!
            assertEquals("Парк Чёрное озеро", route.name)
            assertTrue("Маршрут OSRM должен иметь точки геометрии", route.points.size >= 2)
            assertEquals(RouteTravelMode.WALK, vm.routePlannerState.value.travelMode)
            assertEquals(expectedEntry.latitude, vm.routePlannerState.value.destinationPlace!!.latitude, 1e-5)
            assertTrue("Ожидался запрос в /routed-foot/", recordedOsrmRequests.any { it.contains("foot") })
        } finally {
            if (vm.trackingState.value.isTimelineActive) vm.toggleTrackingActive()
            vm.locationTracker.stopGps()
        }
    }

    // 11. Clicking "Подробнее о загрязнении" opens full AirQualityDetailSheet with city baseline note
    @Test
    fun scenario11_morePollutionInfoOpensAirQualityDetailSheetForZone() {
        val zone = sampleBlackLakeZone()
        val baseline = CityAirBaseline(16.2f, 25.0f, 28.0f, 38, 6, 1, System.currentTimeMillis(), "11:00", false)
        var selected by mutableStateOf<GreenZone?>(zone)

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = kazanCenter,
                    airQualityState = AirQualityUiState.Success(AirQualityData(16.2f, 25.0f, 28f, 44f, 3f, 210f, 38, 42)),
                    weather = sampleWeather,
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
                    showGreenZones = true,
                    greenZonesState = GreenZonesUiState.Ready(listOf(zone), baseline),
                    selectedGreenZone = selected,
                    onGreenZoneSelected = { selected = it }
                )
            }
        }

        composeRule.onNodeWithTag("green_zone_air_details_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("air_quality_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("air_detail_city_comparison_banner").assertIsDisplayed()
    }

    // 12. Settings -> Map Settings -> Green Zones toggle ON/OFF, persists across restart, auto-loads zones
    @Test
    fun scenario12_settingsTogglePersistsAndControlsLayerLoading() {
        val vm1 = MainViewModel(app)
        try {
            assertFalse("По умолчанию слой Зелёные зоны выключен", vm1.showGreenZones.value)
            assertTrue(vm1.greenZonesState.value is GreenZonesUiState.Disabled)

            var currentShowGreen by mutableStateOf(vm1.showGreenZones.value)
            composeRule.setContent {
                MyApplicationTheme(darkTheme = false) {
                    SettingsScreen(
                        currentUser = null,
                        savedRoutesCount = 0,
                        trackingState = TrackingUiState(),
                        language = AppLanguage.RUSSIAN,
                        themeMode = AppThemeMode.LIGHT,
                        useMetricUnits = true,
                        ecoAlertsEnabled = true,
                        mapTileProvider = MapTileProvider.HYBRID_VECTOR,
                        showGreenZones = currentShowGreen,
                        privacyZoneEnabled = false,
                        dataRetentionDays = 30,
                        onOpenAccountDialog = {},
                        onSignOut = {},
                        onLanguageChange = {},
                        onThemeModeChange = {},
                        onUpdateUnitsAndAlerts = { _, _ -> },
                        onMapTileProviderChange = {},
                        onShowGreenZonesChange = { enabled ->
                            currentShowGreen = enabled
                            vm1.setShowGreenZones(enabled)
                        },
                        onPrivacyZoneChange = {},
                        onDataRetentionChange = {},
                        onToggleTrackingActive = {},
                        onToggleSimulationMode = {},
                        onClearAllRoutes = {},
                        onNavigateToTracker = {}
                    )
                }
            }

            // Open Settings -> Map Settings -> verify legacy eco zones removed, toggle Зелёные зоны (Green Zones)
            composeRule.onNodeWithTag("settings_map").performScrollTo().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Показывать эко-зоны").assertDoesNotExist()
            composeRule.onNodeWithText("Show Environmental Zones").assertDoesNotExist()
            composeRule.onNodeWithTag("settings_green_zones_switch").assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            assertTrue(vm1.showGreenZones.value)
            awaitCondition { vm1.greenZonesState.value is GreenZonesUiState.Ready }
            val loaded = vm1.greenZonesState.value as GreenZonesUiState.Ready
            assertTrue("После включения должны загрузиться зелёные зоны Казани", loaded.zones.isNotEmpty())
        } finally {
            if (vm1.trackingState.value.isTimelineActive) vm1.toggleTrackingActive()
            vm1.locationTracker.stopGps()
        }

        // Recreate ViewModel -> persisted ON setting remains true and auto-loads
        val vm2 = MainViewModel(app)
        try {
            assertTrue("Настройка Зелёные зоны должна сохраняться после перезапуска", vm2.showGreenZones.value)
            awaitCondition { vm2.greenZonesState.value is GreenZonesUiState.Ready }

            // Turn OFF -> hides completely cleanly
            vm2.setShowGreenZones(false)
            assertFalse(vm2.showGreenZones.value)
            assertTrue(vm2.greenZonesState.value is GreenZonesUiState.Disabled)
        } finally {
            if (vm2.trackingState.value.isTimelineActive) vm2.toggleTrackingActive()
            vm2.locationTracker.stopGps()
        }
    }

    // 13. HTML error with HTTP 200 (real Overpass mirror failure) is caught cleanly with diagnostics & fails over
    @Test
    fun scenario13_overpassHtml200ErrorIsDiagnosedAndFallsBackToHealthyMirror() {
        com.example.data.api.NetworkDiagnosticLogger.clearForTesting()
        val htmlErrorBody = """
            <?xml version="1.0" encoding="UTF-8"?><!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.0 Strict//EN" "http://www.w3.org/TR/xhtml1/DTD/xhtml1-strict.dtd"><html xmlns="http://www.w3.org/1999/xhtml"><head><title>OSM3S Response</title></head><body><p><strong style="color:#FF0000">Error</strong>: runtime error: open64: 2 No such file or directory /opt/osm/db//osm3s_osm_base Unix_Socket::7</p></body></html>
        """.trimIndent().toByteArray()

        val htmlServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/interpreter") { ex ->
                ex.responseHeaders.set("Content-Type", "text/html; charset=utf-8")
                ex.sendResponseHeaders(200, htmlErrorBody.size.toLong())
                ex.responseBody.use { it.write(htmlErrorBody) }
            }
            start()
        }
        try {
            val htmlMirrorUrl = "http://127.0.0.1:${htmlServer.address.port}/"
            OverpassClient.overrideEndpointsForTesting(listOf(htmlMirrorUrl, baseUrl))

            val dao = AppDatabase.getDatabase(app).greenZoneDao()
            val repo = GreenZoneRepository(dao)
            val result = runBlocking {
                repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
            }

            assertTrue("После HTML-ответа первого зеркала загрузка должна пройти через резервное зеркало", result is GreenZonesUiState.Ready)
            val ready = result as GreenZonesUiState.Ready
            assertTrue("Должны загрузиться реальные зелёные зоны Казани", ready.zones.isNotEmpty())

            val logs = com.example.data.api.NetworkDiagnosticLogger.recentEntries()
            val htmlLog = logs.firstOrNull { it.stage == "content_type" }
            assertNotNull("Должна быть записана диагностика Content-Type для HTML-ответа", htmlLog)
            assertEquals(200, htmlLog!!.httpStatus)
            assertTrue(htmlLog.contentType.orEmpty().contains("text/html"))
            assertTrue((htmlLog.bodySizeBytes ?: 0) > 100)
            assertTrue(htmlLog.bodyPreview.orEmpty().contains("OSM3S Response"))
        } finally {
            htmlServer.stop(0)
        }
    }

    // 14. Handles Overpass remark error fallback, null geometry entries from bbox clipping, and MultiPolygon relations
    @Test
    fun scenario14_overpassRemarkFallbackNullGeomAndMultiPolygonGeoJson() {
        val remarkJson = """{"version":0.6,"remark":"runtime error: Query timed out in \"recurse\" at line 9 after 18 seconds.","elements":[]}""".toByteArray()
        val multiPolyOverpassJson = """
            {
              "version": 0.6,
              "elements": [
                {
                  "type": "relation",
                  "id": 9001,
                  "tags": {"leisure": "park", "name": "Парк Победы Казань"},
                  "members": [
                    {
                      "type": "way",
                      "ref": 9101,
                      "role": "outer",
                      "geometry": [
                        null,
                        {"lat": 55.8260, "lon": 49.0980},
                        {"lat": 55.8260, "lon": 49.1030},
                        {"lat": 55.8290, "lon": 49.1030},
                        {"lat": 55.8290, "lon": 49.0980},
                        {"lat": 55.8260, "lon": 49.0980},
                        null
                      ]
                    },
                    {
                      "type": "way",
                      "ref": 9102,
                      "role": "inner",
                      "geometry": [
                        {"lat": 55.8270, "lon": 49.0998},
                        {"lat": 55.8270, "lon": 49.1012},
                        {"lat": 55.8280, "lon": 49.1012},
                        {"lat": 55.8280, "lon": 49.0998},
                        {"lat": 55.8270, "lon": 49.0998}
                      ]
                    }
                  ]
                },
                {
                  "type": "way",
                  "id": 9201,
                  "tags": {"highway": "tertiary", "name": "ул. Бондаренко"},
                  "geometry": [
                    null,
                    {"lat": 55.8255, "lon": 49.0970},
                    {"lat": 55.8255, "lon": 49.1040}
                  ]
                },
                {"type": "way", "id": 9301, "tags": {"building": "yes"}, "center": {"lat": 55.8310, "lon": 49.1050}},
                {"type": "way", "id": 9302, "tags": {"building": "yes"}, "center": {"lat": 55.8310, "lon": 49.0960}},
                {"type": "way", "id": 9303, "tags": {"building": "yes"}, "center": {"lat": 55.8240, "lon": 49.1050}},
                {"type": "way", "id": 9304, "tags": {"building": "yes"}, "center": {"lat": 55.8240, "lon": 49.0960}}
              ]
            }
        """.trimIndent().toByteArray()

        val remarkServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/interpreter") { ex ->
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, remarkJson.size.toLong())
                ex.responseBody.use { it.write(remarkJson) }
            }
            start()
        }
        val multiPolyServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/interpreter") { ex ->
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, multiPolyOverpassJson.size.toLong())
                ex.responseBody.use { it.write(multiPolyOverpassJson) }
            }
            start()
        }
        try {
            OverpassClient.overrideEndpointsForTesting(
                listOf(
                    "http://127.0.0.1:${remarkServer.address.port}/",
                    "http://127.0.0.1:${multiPolyServer.address.port}/"
                )
            )
            val bbox = com.example.data.model.GeoBoundingBox(55.820, 49.090, 55.835, 49.110)
            val fetchRes = runBlocking { OverpassClient.fetchUrbanEnvironment(bbox) }
            assertTrue("Overpass с null-вершинами и relation MultiPolygon должен успешно парситься", fetchRes.isSuccess)
            val processed = GreenZoneGeometryProcessor.processOsmEnvironment(fetchRes.getOrThrow())
            val victoryPark = processed.firstOrNull { it.name.contains("Парк Победы") }
            assertNotNull("MultiPolygon relation Парк Победы должен присутствовать", victoryPark)
            assertTrue(victoryPark!!.isInsideUrbanEnvironment)
            assertTrue("Outer ring и inner hole должны быть сохранены", victoryPark.polygons.first().innerRings.isNotEmpty())
        } finally {
            remarkServer.stop(0)
            multiPolyServer.stop(0)
        }
    }

    // 15. Empty or malformed JSON from all Overpass servers never crashes, never leaks Lenient error, preserves cache
    @Test
    fun scenario15_emptyAndMalformedOverpassResponsesProduceCleanErrorAndPreservePreviousData() {
        val dao = AppDatabase.getDatabase(app).greenZoneDao()
        val repo = GreenZoneRepository(dao)

        val brokenServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            var count = 0
            createContext("/api/interpreter") { ex ->
                count++
                if (count == 1) {
                    ex.responseHeaders.set("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, -1)
                    ex.responseBody.close()
                } else {
                    val bad = """{"elements":[{"type":"way","id":1,"geometry":malformed""".toByteArray()
                    ex.responseHeaders.set("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, bad.size.toLong())
                    ex.responseBody.use { it.write(bad) }
                }
            }
            start()
        }

        try {
            val brokenUrl = "http://127.0.0.1:${brokenServer.address.port}/"
            OverpassClient.overrideEndpointsForTesting(listOf(brokenUrl, brokenUrl))

            // 1. Without prior cache -> returns clean Russian Error (no raw JsonReader.setLenient leak)
            val initialErr = runBlocking {
                repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
            }
            assertTrue(initialErr is GreenZonesUiState.Error)
            val errMsg = (initialErr as GreenZonesUiState.Error).message
            assertFalse("Сообщение пользователю не должно содержать внутренний стек Lenient", errMsg.contains("Lenient", ignoreCase = true))

            // 2. Populate healthy Kazan cache, then hit broken server again -> cached zones remain visible
            OverpassClient.overrideEndpointsForTesting(listOf(baseUrl))
            val healthy = runBlocking {
                repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
            }
            assertTrue(healthy is GreenZonesUiState.Ready)
            val healthyCount = (healthy as GreenZonesUiState.Ready).zones.size
            assertTrue(healthyCount > 0)

            OverpassClient.overrideEndpointsForTesting(listOf(brokenUrl))
            val fallbackAfterBroken = runBlocking {
                repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
            }
            assertTrue("При временной ошибке JSON должны сохраняться ранее загруженные зоны", fallbackAfterBroken is GreenZonesUiState.Ready)
            assertEquals(healthyCount, (fallbackAfterBroken as GreenZonesUiState.Ready).zones.size)
            assertTrue(fallbackAfterBroken.isFromOfflineCache)
        } finally {
            brokenServer.stop(0)
        }
    }

    // 16. Overpass HTTP 502/504 capacity/timeout errors apply backoff, fail over cleanly, and emit Log.w (never Log.e)
    @Test
    fun scenario16_overpassHttp502And504FailoverProducesWarningsNotErrorLogs() {
        com.example.data.api.NetworkDiagnosticLogger.clearForTesting()
        org.robolectric.shadows.ShadowLog.clear()

        val body502 = "# 502 Gateway Timeout This Overpass API server is currently at capacity. All query workers are busy.".toByteArray()
        val body504 = "<html><head><title>504 Gateway Time-out</title></head><body><h1>504 Gateway Time-out</h1></body></html>".toByteArray()

        val overloadedServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/interpreter") { ex ->
                ex.responseHeaders.set("Content-Type", "text/plain")
                ex.sendResponseHeaders(502, body502.size.toLong())
                ex.responseBody.use { it.write(body502) }
            }
            start()
        }
        val nginxTimeoutServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/api/interpreter") { ex ->
                ex.responseHeaders.set("Content-Type", "text/html")
                ex.sendResponseHeaders(504, body504.size.toLong())
                ex.responseBody.use { it.write(body504) }
            }
            start()
        }

        try {
            val url502 = "http://127.0.0.1:${overloadedServer.address.port}/"
            val url504 = "http://127.0.0.1:${nginxTimeoutServer.address.port}/"
            val dao = AppDatabase.getDatabase(app).greenZoneDao()
            val repo = GreenZoneRepository(dao)

            // Part A: All mirrors down -> returns clean Error state AND emits zero Log.ERROR entries in Logcat
            OverpassClient.overrideEndpointsForTesting(listOf(url502, url504))
            OverpassClient.setRetryDelaysForTesting(backoffBaseMs = 30L, hostCooldownMs = 0L)
            val failedRes = runBlocking {
                repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
            }
            assertTrue("При полном отказе зеркал должен вернуться GreenZonesUiState.Error", failedRes is GreenZonesUiState.Error)

            val entries = com.example.data.api.NetworkDiagnosticLogger.recentEntries()
            assertTrue("Должен зафиксироваться статус 502", entries.any { it.stage == "http_status" && it.httpStatus == 502 })
            assertTrue("Должен зафиксироваться статус 504", entries.any { it.stage == "http_status" && it.httpStatus == 504 })
            assertTrue("Должен зафиксироваться load_failed_no_cache", entries.any { it.stage == "load_failed_no_cache" })

            val logErrorsAfterFailure = org.robolectric.shadows.ShadowLog.getLogs().filter {
                it.type == android.util.Log.ERROR && (it.tag == "GreenZonesOverpass" || it.tag == "GreenZoneRepository")
            }
            assertTrue(
                "Обработанные сетевые сбои 502/504 и фоллбэки не должны логироваться как Log.e, найдено: ${logErrorsAfterFailure.map { it.msg }}",
                logErrorsAfterFailure.isEmpty()
            )

            // Part B: Retry with backoff succeeds via healthy mirror
            org.robolectric.shadows.ShadowLog.clear()
            OverpassClient.overrideEndpointsForTesting(listOf(url502, url502, url504, baseUrl))
            OverpassClient.setRetryDelaysForTesting(backoffBaseMs = 25L, hostCooldownMs = 0L)
            val tStart = System.currentTimeMillis()
            val recovered = runBlocking {
                repo.loadGreenZonesForArea(55.796, 49.118, emptyList(), null, sampleWeather, forceRefresh = true)
            }
            val elapsedMs = System.currentTimeMillis() - tStart
            assertTrue("После 502/504 с backoff должен успешно загрузить зоны через здоровое зеркало", recovered is GreenZonesUiState.Ready)
            assertTrue((recovered as GreenZonesUiState.Ready).zones.isNotEmpty())
            assertTrue("Ожидалась задержка backoff на повторном обращении к тому же перегруженному кластеру", elapsedMs >= 20L)

            val logErrorsAfterRecover = org.robolectric.shadows.ShadowLog.getLogs().filter {
                it.type == android.util.Log.ERROR && (it.tag == "GreenZonesOverpass" || it.tag == "GreenZoneRepository")
            }
            assertTrue("Восстановление через резервное зеркало не должно создавать Log.e записей", logErrorsAfterRecover.isEmpty())
        } finally {
            overloadedServer.stop(0)
            nginxTimeoutServer.stop(0)
        }
    }

    private fun sampleBlackLakeZone(): GreenZone {
        val poly = GreenZonePolygon(
            outerRing = GreenZoneGeometryProcessor.ensureClosedRing(
                listOf(
                    LatLonPoint(55.7938, 49.1180),
                    LatLonPoint(55.7938, 49.1220),
                    LatLonPoint(55.7960, 49.1220),
                    LatLonPoint(55.7960, 49.1180)
                )
            ),
            innerRings = listOf(
                GreenZoneGeometryProcessor.ensureClosedRing(
                    listOf(
                        LatLonPoint(55.7942, 49.1194),
                        LatLonPoint(55.7942, 49.1206),
                        LatLonPoint(55.7950, 49.1206),
                        LatLonPoint(55.7950, 49.1194)
                    )
                )
            )
        )
        return GreenZone(
            id = "way_black_lake",
            name = "Парк Чёрное озеро",
            type = GreenZoneType.PARK,
            polygons = listOf(poly),
            center = LatLonPoint(55.7949, 49.1200),
            ecoScore = 82,
            airMetrics = GreenZoneAirMetrics(
                pm25 = 11.4f,
                pm10 = 18.2f,
                no2 = 19.6f,
                o3 = 44.0f,
                so2 = 3.0f,
                co = 210f,
                europeanAqi = 26,
                usAqi = 32,
                deltaVsCityPm25Percent = -29.6f,
                deltaVsCityCompositePercent = -28.4f,
                isBelowCityAverage = true,
                reliability = DataReliability.MODELLED_ONLY,
                sourceDescription = "Open-Meteo CAMS",
                measurementTimestamp = "2026-12-09 11:00"
            ),
            urbanFactors = GreenZoneUrbanFactors(
                urbanContextScore = 0.88f,
                adjacentBuiltUpQuadrants = 4,
                minDistanceToMajorRoadMeters = 140.0,
                minDistanceToWaterMeters = 25.0,
                minDistanceToIndustrialMeters = null,
                hasPedestrianAccess = true,
                isWaterfront = true,
                areaHectares = 6.2,
                explanationSummary = "Городской парк • вдали от магистралей • у воды"
            )
        )
    }

    private fun buildUrbanQuadrantsAround(cLat: Double, cLon: Double, d: Double): List<LatLonPoint> = listOf(
        LatLonPoint(cLat + d, cLon + d),
        LatLonPoint(cLat + d, cLon - d),
        LatLonPoint(cLat - d, cLon + d),
        LatLonPoint(cLat - d, cLon - d)
    )

    companion object {
        private val KAZAN_OVERPASS_JSON = """
            {
              "elements": [
                {
                  "type": "way",
                  "id": 1001,
                  "tags": {"leisure": "park", "name": "Парк Чёрное озеро", "name:ru": "Парк Чёрное озеро"},
                  "geometry": [
                    {"lat": 55.7938, "lon": 49.1180},
                    {"lat": 55.7938, "lon": 49.1220},
                    {"lat": 55.7960, "lon": 49.1220},
                    {"lat": 55.7960, "lon": 49.1180},
                    {"lat": 55.7938, "lon": 49.1180}
                  ]
                },
                {
                  "type": "way",
                  "id": 1002,
                  "tags": {"natural": "water", "name": "Чёрное озеро"},
                  "geometry": [
                    {"lat": 55.7942, "lon": 49.1194},
                    {"lat": 55.7942, "lon": 49.1206},
                    {"lat": 55.7950, "lon": 49.1206},
                    {"lat": 55.7950, "lon": 49.1194},
                    {"lat": 55.7942, "lon": 49.1194}
                  ]
                },
                {
                  "type": "way",
                  "id": 1003,
                  "tags": {"leisure": "park", "name": "Сквер на набережной Кабана"},
                  "geometry": [
                    {"lat": 55.7830, "lon": 49.1170},
                    {"lat": 55.7830, "lon": 49.1210},
                    {"lat": 55.7850, "lon": 49.1210},
                    {"lat": 55.7850, "lon": 49.1170},
                    {"lat": 55.7830, "lon": 49.1170}
                  ]
                },
                {
                  "type": "way",
                  "id": 1004,
                  "tags": {"natural": "water", "name": "Озеро Нижний Кабан"},
                  "geometry": [
                    {"lat": 55.7805, "lon": 49.1165},
                    {"lat": 55.7805, "lon": 49.1220},
                    {"lat": 55.78295, "lon": 49.1220},
                    {"lat": 55.78295, "lon": 49.1165},
                    {"lat": 55.7805, "lon": 49.1165}
                  ]
                },
                {
                  "type": "way",
                  "id": 1005,
                  "tags": {"landuse": "grass", "name": "Газон Промзона"},
                  "geometry": [
                    {"lat": 55.8220, "lon": 49.0700},
                    {"lat": 55.8220, "lon": 49.0740},
                    {"lat": 55.8240, "lon": 49.0740},
                    {"lat": 55.8240, "lon": 49.0700},
                    {"lat": 55.8220, "lon": 49.0700}
                  ]
                },
                {
                  "type": "way",
                  "id": 1006,
                  "tags": {"landuse": "industrial", "name": "Промзона"},
                  "geometry": [
                    {"lat": 55.8215, "lon": 49.0695},
                    {"lat": 55.8215, "lon": 49.0745},
                    {"lat": 55.8245, "lon": 49.0745},
                    {"lat": 55.8245, "lon": 49.0695},
                    {"lat": 55.8215, "lon": 49.0695}
                  ]
                },
                {
                  "type": "way",
                  "id": 1007,
                  "tags": {"highway": "tertiary", "name": "ул. Дзержинского"},
                  "geometry": [
                    {"lat": 55.7962, "lon": 49.1170},
                    {"lat": 55.7962, "lon": 49.1230}
                  ]
                },
                {
                  "type": "way",
                  "id": 1008,
                  "tags": {"highway": "footway"},
                  "geometry": [
                    {"lat": 55.7955, "lon": 49.1185},
                    {"lat": 55.7955, "lon": 49.1215}
                  ]
                },
                {
                  "type": "way",
                  "id": 2001,
                  "tags": {"building": "yes"},
                  "center": {"lat": 55.7975, "lon": 49.1235}
                },
                {
                  "type": "way",
                  "id": 2002,
                  "tags": {"building": "yes"},
                  "center": {"lat": 55.7975, "lon": 49.1155}
                },
                {
                  "type": "way",
                  "id": 2003,
                  "tags": {"building": "yes"},
                  "center": {"lat": 55.7920, "lon": 49.1235}
                },
                {
                  "type": "way",
                  "id": 2004,
                  "tags": {"building": "yes"},
                  "center": {"lat": 55.7920, "lon": 49.1155}
                },
                {
                  "type": "way",
                  "id": 2005,
                  "tags": {"building": "yes"},
                  "center": {"lat": 55.7865, "lon": 49.1225}
                },
                {
                  "type": "way",
                  "id": 2006,
                  "tags": {"building": "yes"},
                  "center": {"lat": 55.7865, "lon": 49.1155}
                },
                {
                  "type": "way",
                  "id": 2007,
                  "tags": {"building": "yes"},
                  "center": {"lat": 55.7815, "lon": 49.1245}
                },
                {
                  "type": "way",
                  "id": 2008,
                  "tags": {"building": "yes"},
                  "center": {"lat": 55.7815, "lon": 49.1145}
                }
              ]
            }
        """.trimIndent()
    }
}
