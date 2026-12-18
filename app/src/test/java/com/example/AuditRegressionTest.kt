package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.ApiClient
import com.example.data.api.GeocodedPlace
import com.example.data.api.RoutingAndGeocodingClient
import com.example.data.local.AppDatabase
import com.example.data.local.RouteEntity
import com.example.data.local.UserEntity
import com.example.data.model.ActivityType
import com.example.data.model.ExposureCategory
import com.example.data.model.RoutePoint
import com.example.data.model.WeatherData
import com.example.data.repository.AirQualityRepository
import com.example.data.repository.RouteRepository
import com.example.domain.AppLanguage
import com.example.domain.AppThemeMode
import com.example.domain.SolarCalculator
import com.example.ui.MainViewModel
import com.example.ui.MapPickTarget
import com.example.ui.SearchActiveField
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.ProfileDialog
import com.example.ui.screens.RouteDetailDialog
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WindDetailSheet
import com.example.ui.theme.MyApplicationTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class AuditRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private var server: HttpServer? = null
    private val failWeatherForRemoteCity = AtomicBoolean(false)

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("road_guide_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        ApiClient.resetTestOverrides()
        AirQualityRepository.clearCacheForTesting()
        failWeatherForRemoteCity.set(false)

        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/v1/forecast") { ex ->
                val query = ex.requestURI.query.orEmpty()
                if (failWeatherForRemoteCity.get() && query.contains("latitude=59.")) {
                    val err = """{"error":true,"reason":"Simulated upstream error"}""".toByteArray()
                    ex.responseHeaders.set("Content-Type", "application/json")
                    ex.sendResponseHeaders(500, err.size.toLong())
                    ex.responseBody.use { it.write(err) }
                } else {
                    val body = """
                        {
                          "current": {
                            "time": "2026-12-08T12:00",
                            "temperature_2m": 4.5,
                            "apparent_temperature": 1.2,
                            "relative_humidity_2m": 72,
                            "cloud_cover": 40,
                            "surface_pressure": 1015.0,
                            "precipitation": 0.0,
                            "wind_speed_10m": 10.8,
                            "wind_gusts_10m": 18.0,
                            "wind_direction_10m": 180,
                            "weather_code": 2,
                            "uv_index": 1.2
                          },
                          "hourly": {
                            "time": ["2026-12-08T12:00"],
                            "precipitation_probability": [10],
                            "precipitation": [0.0],
                            "uv_index": [1.2]
                          },
                          "daily": {
                            "sunrise": ["2026-12-08T08:12"],
                            "sunset": ["2026-12-08T15:52"],
                            "uv_index_max": [1.4],
                            "precipitation_probability_max": [15]
                          }
                        }
                    """.trimIndent().toByteArray()
                    ex.responseHeaders.set("Content-Type", "application/json")
                    ex.sendResponseHeaders(200, body.size.toLong())
                    ex.responseBody.use { it.write(body) }
                }
            }

            createContext("/v1/air-quality") { ex ->
                val body = """
                    {
                      "latitude": 55.7961,
                      "longitude": 49.1064,
                      "utc_offset_seconds": 10800,
                      "timezone": "Europe/Moscow",
                      "timezone_abbreviation": "MSK",
                      "current": {
                        "time": "2026-12-08T12:00",
                        "pm10": 14.0,
                        "pm2_5": 7.2,
                        "nitrogen_dioxide": 15.0,
                        "ozone": 44.0,
                        "sulphur_dioxide": 2.4,
                        "carbon_monoxide": 190.0,
                        "european_aqi": 20,
                        "us_aqi": 29
                      },
                      "hourly": {
                        "time": ["2026-12-08T12:00"],
                        "pm2_5": [7.2],
                        "pm10": [14.0],
                        "european_aqi": [20]
                      }
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/airrohr/") { ex ->
                val body = "[]".toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/search") { ex ->
                val body = "[]".toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/reverse") { ex ->
                val body = """
                    {
                      "place_id": 101,
                      "lat": "55.7961",
                      "lon": "49.1064",
                      "name": "Площадь Тукая",
                      "display_name": "Площадь Тукая, Казань"
                    }
                """.trimIndent().toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            createContext("/api") { ex ->
                val body = """{"features":[]}""".toByteArray()
                ex.responseHeaders.set("Content-Type", "application/json")
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            }

            start()
        }

        val url = "http://127.0.0.1:${server!!.address.port}/"
        ApiClient.overrideBaseUrlsForTesting(
            airUrl = url,
            weatherUrl = url,
            sensorUrl = url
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
        ApiClient.resetTestOverrides()
        AirQualityRepository.clearCacheForTesting()
        app.getSharedPreferences("road_guide_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        server?.stop(0)
    }

    private fun stopViewModelSafely(vm: MainViewModel) {
        if (vm.trackingState.value.isTimelineActive) {
            vm.toggleTrackingActive()
        }
        vm.locationTracker.stopGps()
    }

    private fun awaitMainCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition was not met within ${timeoutMs}ms", predicate())
    }

    @Test
    fun allSettingsPersistAcrossViewModelRecreation() {
        val vm1 = MainViewModel(app)
        try {
            vm1.setLanguage(AppLanguage.ENGLISH)
            vm1.setThemeMode(AppThemeMode.DARK)
            vm1.updateUserSettings(metric = false, alerts = false)
            vm1.setMapTileProvider(MapTileProvider.OPEN_STREET_MAP)
            vm1.setShowGreenZones(true)
            vm1.setPrivacyZoneEnabled(true)
            vm1.setDataRetentionDays(7)
        } finally {
            stopViewModelSafely(vm1)
        }

        val vm2 = MainViewModel(app)
        try {
            assertEquals(AppLanguage.ENGLISH, vm2.appLanguage.value)
            assertEquals(AppThemeMode.DARK, vm2.appThemeMode.value)
            assertFalse(vm2.useMetricUnits.value)
            assertFalse(vm2.ecoAlertsEnabled.value)
            assertEquals(MapTileProvider.OPEN_STREET_MAP, vm2.mapTileProvider.value)
            assertTrue(vm2.showGreenZones.value)
            assertTrue(vm2.privacyZoneEnabled.value)
            assertEquals(7, vm2.dataRetentionDays.value)
        } finally {
            stopViewModelSafely(vm2)
        }
    }

    @Test
    fun dataRetentionPrunesExpiredRoutesAndKeepsRecentOnes() = runBlocking {
        val dao = AppDatabase.getDatabase(app).routeDao()
        val repo = RouteRepository(dao)
        val now = System.currentTimeMillis()
        dao.getAllRoutes().first().forEach { dao.deleteRoute(it) }

        val oldRoute = RouteEntity(
            title = "Old Kazan Route",
            activityType = ActivityType.WALK,
            startTime = now - 15L * 86_400_000L,
            endTime = now - 15L * 86_400_000L + 600_000L,
            durationSeconds = 600L,
            distanceMeters = 900,
            avgSpeedKmh = 5.4f,
            exposureScore = 20,
            exposureCategory = ExposureCategory.LOW,
            dataCompletenessPercent = 100,
            pm25Avg = 6f,
            pm10Avg = 12f,
            no2Avg = 10f,
            o3Avg = 38f,
            temperatureAvg = 5f,
            humidityAvg = 70,
            greenZonePercent = 50,
            roadProximityPercent = 20,
            industrialProximityPercent = 0,
            factorExplanation = "Old",
            recommendations = emptyList(),
            points = emptyList(),
            segments = emptyList()
        )
        val recentRoute = oldRoute.copy(
            title = "Recent Kazan Route",
            startTime = now - 2L * 86_400_000L,
            endTime = now - 2L * 86_400_000L + 600_000L
        )
        repo.saveRoute(oldRoute)
        repo.saveRoute(recentRoute)

        val deletedCount = repo.pruneExpiredRoutes(retentionDays = 7)
        assertEquals(1, deletedCount)

        val remaining = dao.getAllRoutes().first()
        assertEquals(1, remaining.size)
        assertEquals("Recent Kazan Route", remaining.first().title)

        dao.deleteRoute(remaining.first())
    }

    @Test
    fun privacyZoneMasksFirst150MetersWhenSavingTimelineSegment() = runBlocking {
        val dao = AppDatabase.getDatabase(app).routeDao()
        dao.getAllRoutes().first().forEach { dao.deleteRoute(it) }

        val vm = MainViewModel(app)
        try {
            vm.setPrivacyZoneEnabled(true)
            // Start near Kremlin (0m), then +70m (still masked), then +250m and +450m (outside 150m radius)
            val pts = listOf(
                RoutePoint(55.7961, 49.1064, 1_000L, speedKmh = 4.5f, pm25 = 6f, no2 = 10f, exposureScore = 20),
                RoutePoint(55.7967, 49.1064, 2_000L, speedKmh = 4.5f, pm25 = 6f, no2 = 10f, exposureScore = 20),
                RoutePoint(55.7985, 49.1064, 3_000L, speedKmh = 4.5f, pm25 = 6f, no2 = 10f, exposureScore = 20),
                RoutePoint(55.8005, 49.1064, 4_000L, speedKmh = 4.5f, pm25 = 6f, no2 = 10f, exposureScore = 20)
            )
            vm.saveTimelineSegmentForTesting(pts)

            val saved = withTimeout(4_000L) {
                while (dao.getAllRoutes().first().isEmpty()) {
                    delay(40)
                }
                dao.getAllRoutes().first().first()
            }

            assertEquals("Expected first two points within 150m masked", 2, saved.points.size)
            assertEquals(55.7985, saved.points.first().latitude, 0.0001)

            dao.deleteRoute(saved)
        } finally {
            stopViewModelSafely(vm)
        }
    }

    @Test
    fun stalePlaceInvalidatesOnEditSwapWorksPreRouteAndMapOriginPickTransitionsToDestination() {
        val vm = MainViewModel(app)
        try {
            val parkPlace = GeocodedPlace("Парк Горького", "Казань", 55.7969, 49.1492)
            vm.setSearchActiveField(SearchActiveField.DESTINATION)
            vm.selectGeocodedPlace(parkPlace)
            assertEquals(parkPlace, vm.routePlannerState.value.destinationPlace)

            // Typing a modified query must clear the previously bound GeocodedPlace
            vm.updateSearchQuery(SearchActiveField.DESTINATION, "Парк", triggerImmediateSearch = false)
            assertNull(vm.routePlannerState.value.destinationPlace)

            // Swapping queries should still work before destinationPlace is resolved
            vm.updateSearchQuery(SearchActiveField.ORIGIN, "Кремль", triggerImmediateSearch = false)
            vm.swapOriginDestination()
            assertEquals("Парк", vm.routePlannerState.value.originQuery)
            assertEquals("Кремль", vm.routePlannerState.value.destinationQuery)

            // Picking ORIGIN on map when DESTINATION is empty invokes callback & focuses DESTINATION
            var reopenedSearch = false
            vm.startMapPick(MapPickTarget.ORIGIN)
            vm.onMapCoordinateTapped(55.7961, 49.1064) {
                reopenedSearch = true
            }

            awaitMainCondition { vm.routePlannerState.value.originPlace != null }

            assertTrue(reopenedSearch)
            assertEquals(SearchActiveField.DESTINATION, vm.routePlannerState.value.activeSearchField)
            assertEquals(MapPickTarget.NONE, vm.routePlannerState.value.mapPickTarget)
        } finally {
            stopViewModelSafely(vm)
        }
    }

    @Test
    fun distantWeatherFetchFailureClearsStaleWeatherAndExposesError() {
        val vm = MainViewModel(app)
        try {
            // Wait for initial Kazan weather fetch (55.796127, 49.106405) to complete
            awaitMainCondition { vm.weather.value != null }
            assertNull(vm.weatherError.value)

            // Simulate network failure on a distant city (St. Petersburg > 2000m from Kazan)
            failWeatherForRemoteCity.set(true)
            vm.fetchEnvironmentalData(59.9343, 30.3351, forceRefresh = true)

            awaitMainCondition { vm.weatherError.value != null }

            assertNull("Stale Kazan weather must be cleared on distant city failure", vm.weather.value)
            assertNotNull(vm.weatherError.value)
        } finally {
            stopViewModelSafely(vm)
        }
    }

    @Test
    fun profileDialogResetsLoadingOnSignOutAndUsesSelectedUnits() {
        var currentUser by mutableStateOf<UserEntity?>(null)

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                ProfileDialog(
                    currentUser = currentUser,
                    totalSavedRoutesCount = 2,
                    totalDistanceMeters = 5000L,
                    currentLanguage = AppLanguage.ENGLISH,
                    currentThemeMode = AppThemeMode.LIGHT,
                    onLanguageChange = {},
                    onThemeModeChange = {},
                    onSignIn = { _, _, _ ->
                        currentUser = UserEntity(
                            id = 1L,
                            name = "Timur",
                            email = "timur@kazan.ru",
                            passwordHash = "h",
                            salt = "s",
                            isLoggedIn = true,
                            useMetricUnits = true,
                            ecoAlertsEnabled = true
                        )
                    },
                    onSignUp = { _, _, _, _ -> },
                    onSignOut = { currentUser = null },
                    onUpdateSettings = { _, _ -> },
                    onDismiss = {},
                    useMetricUnits = false
                )
            }
        }

        composeRule.onNodeWithTag("auth_email_input").performTextInput("timur@kazan.ru")
        composeRule.onNodeWithTag("auth_password_input").performTextInput("123456")
        composeRule.onNodeWithTag("auth_submit_button").performClick()
        composeRule.waitForIdle()

        // Signed in state shows miles because useMetricUnits = false overrides default user.useMetricUnits
        composeRule.onNodeWithTag("sign_out_button").assertIsDisplayed()
        composeRule.onNodeWithText("3.1 mi").assertIsDisplayed()

        // Sign out and confirm auth submit button is re-enabled (isLoading reset)
        composeRule.onNodeWithTag("sign_out_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("auth_submit_button").assertIsEnabled()
    }

    @Test
    fun routeDetailDialogSupportsLocalizedActivityEditAndConfirmedDeletion() {
        var routeState by mutableStateOf(
            RouteEntity(
                id = 77L,
                title = "Набережная Казанки",
                activityType = ActivityType.WALK,
                startTime = 1_000L,
                endTime = 601_000L,
                durationSeconds = 600L,
                distanceMeters = 1800,
                avgSpeedKmh = 6.0f,
                exposureScore = 24,
                exposureCategory = ExposureCategory.LOW,
                dataCompletenessPercent = 100,
                pm25Avg = 6.5f,
                pm10Avg = 12.0f,
                no2Avg = 9.0f,
                o3Avg = 41.0f,
                temperatureAvg = 4.0f,
                humidityAvg = 70,
                greenZonePercent = 60,
                roadProximityPercent = 20,
                industrialProximityPercent = 0,
                factorExplanation = "Clean embankment air",
                recommendations = listOf("Great morning run"),
                points = emptyList(),
                segments = emptyList()
            )
        )
        var deletedTriggered = false

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                RouteDetailDialog(
                    route = routeState,
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    onDismiss = {},
                    onUpdateActivity = { routeState = routeState.copy(activityType = it) },
                    onDeleteRoute = { deletedTriggered = true }
                )
            }
        }

        // Localized ExposureCategory
        composeRule.onNodeWithText("Низкое воздействие (Благоприятно)").performScrollTo().assertIsDisplayed()

        // Change activity type to RUN
        composeRule.onNodeWithTag("route_activity_chip_run").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ActivityType.RUN, routeState.activityType)

        // Delete button requires confirmation dialog before invoking callback
        composeRule.onNodeWithTag("delete_route_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse(deletedTriggered)

        composeRule.onNodeWithTag("confirm_delete_route_button").performClick()
        composeRule.waitForIdle()
        assertTrue(deletedTriggered)
    }

    @Test
    fun windDetailSheetImperialModeUsesMphAndMsWithoutKmHLeak() {
        val sampleWeather = WeatherData(
            temperatureC = 10f,
            humidityPercent = 60,
            windSpeedKmh = 18f,
            windGustsKmh = 27f,
            windDirectionDeg = 90,
            precipitationMm = 0f,
            weatherDescription = "Clear sky"
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                WindDetailSheet(
                    weather = sampleWeather,
                    language = AppLanguage.ENGLISH,
                    useMetricUnits = false,
                    onRefresh = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithText("5.0 m/s").assertIsDisplayed()
        composeRule.onAllNodesWithText("11.2 mph").assertCountEquals(2)
        composeRule.onNodeWithText("km/h", substring = true).assertDoesNotExist()
    }

    @Test
    fun solarCalculatorOutputsAsciiDigitsUnderArabicDefaultLocale() {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(Locale("ar", "EG"))
            val (sunrise, sunset) = SolarCalculator.getSunriseSunsetFormatted(55.7961, 49.1064)
            assertTrue("Sunrise '$sunrise' must use ASCII HH:mm", Regex("^\\d{2}:\\d{2}$").matches(sunrise))
            assertTrue("Sunset '$sunset' must use ASCII HH:mm", Regex("^\\d{2}:\\d{2}$").matches(sunset))
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun settingsScreenHidesBottomSignInPillWhenGuestAndShowsSignOutWhenSignedIn() {
        var userState by mutableStateOf<UserEntity?>(null)

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                SettingsScreen(
                    currentUser = userState,
                    savedRoutesCount = 0,
                    trackingState = TrackingUiState(),
                    language = AppLanguage.RUSSIAN,
                    themeMode = AppThemeMode.LIGHT,
                    useMetricUnits = true,
                    ecoAlertsEnabled = true,
                    mapTileProvider = MapTileProvider.HYBRID_VECTOR,
                    privacyZoneEnabled = false,
                    dataRetentionDays = 30,
                    onOpenAccountDialog = {},
                    onSignOut = {},
                    onLanguageChange = {},
                    onThemeModeChange = {},
                    onUpdateUnitsAndAlerts = { _, _ -> },
                    onMapTileProviderChange = {},
                    onPrivacyZoneChange = {},
                    onDataRetentionChange = {},
                    onToggleTrackingActive = {},
                    onToggleSimulationMode = {},
                    onClearAllRoutes = {},
                    onNavigateToTracker = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_profile_card").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_auth_pill_button").assertDoesNotExist()
        composeRule.onNodeWithText("Войти или создать профиль").assertDoesNotExist()

        userState = UserEntity(
            id = 1L,
            name = "Timur",
            email = "timur@kazan.ru",
            passwordHash = "h",
            salt = "s",
            isLoggedIn = true
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_auth_pill_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Выйти из аккаунта").assertIsDisplayed()
    }
}
