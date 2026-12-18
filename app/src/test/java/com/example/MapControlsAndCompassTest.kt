package com.example

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.example.data.model.AirQualityData
import com.example.data.model.AirQualityUiState
import com.example.data.model.WeatherData
import com.example.domain.AppLanguage
import com.example.domain.UserLocation
import com.example.ui.NavigationUiState
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.components.normalizeMapBearingDegrees
import com.example.ui.screens.TrackerScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MapControlsAndCompassTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val kazanCenter = UserLocation(
        latitude = 55.796127,
        longitude = 49.106405,
        hasRealFix = true,
        isMock = false
    )

    private val sampleWeather = WeatherData(
        temperatureC = 5.0f,
        humidityPercent = 70,
        windSpeedKmh = 12.0f,
        windDirectionDeg = 210,
        precipitationMm = 0f,
        weatherDescription = "Clear",
        timestampFormatted = "2026-12-09 10:00"
    )

    private val sampleAir = AirQualityData(
        pm25 = 6.2f,
        pm10 = 11.4f,
        no2 = 12.0f,
        o3 = 40.0f,
        so2 = 2.0f,
        co = 190f,
        europeanAqi = 18,
        usAqi = 24,
        timestampFormatted = "2026-12-09 10:00"
    )

    @Test
    fun initialLaunchShowsOnlyPlusMinusAndSearchCenteredRightWithoutCompass() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = kazanCenter,
                    airQualityState = AirQualityUiState.Success(sampleAir),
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
                    onRefreshAirQuality = {}
                )
            }
        }

        val plusNode = composeRule.onNodeWithTag("zoom_in_button").assertIsDisplayed()
        val minusNode = composeRule.onNodeWithTag("zoom_out_button").assertIsDisplayed()
        val searchNode = composeRule.onNodeWithTag("top_search_button").assertIsDisplayed()
        composeRule.onNodeWithTag("map_compass_button").assertDoesNotExist()
        composeRule.onNodeWithTag("recenter_map_button").assertDoesNotExist()

        val rootBounds = composeRule.onNodeWithTag("tracker_fullscreen_container").getBoundsInRoot()
        val plusBounds = plusNode.getBoundsInRoot()
        val minusBounds = minusNode.getBoundsInRoot()
        val searchBounds = searchNode.getBoundsInRoot()

        // Vertical ordering & equal vertical spacing
        assertTrue(plusBounds.bottom < minusBounds.top)
        assertTrue(minusBounds.bottom < searchBounds.top)
        val gap1 = (minusBounds.top - plusBounds.bottom).value
        val gap2 = (searchBounds.top - minusBounds.bottom).value
        assertEquals(gap1, gap2, 1.5f)

        // Identical button dimensions & exact vertical alignment
        assertEquals(plusBounds.width.value, minusBounds.width.value, 0.5f)
        assertEquals(minusBounds.width.value, searchBounds.width.value, 0.5f)
        assertEquals(plusBounds.height.value, minusBounds.height.value, 0.5f)
        assertEquals(minusBounds.height.value, searchBounds.height.value, 0.5f)
        assertEquals(plusBounds.left.value, minusBounds.left.value, 0.5f)
        assertEquals(minusBounds.left.value, searchBounds.left.value, 0.5f)

        // Placed on right side centered vertically
        assertTrue(plusBounds.left.value > rootBounds.width.value / 2f)
        val groupCenterY = (plusBounds.top.value + searchBounds.bottom.value) / 2f
        val rootCenterY = rootBounds.height.value / 2f
        assertTrue(abs(groupCenterY - rootCenterY) < 48f)
    }

    @Test
    fun zoomButtonsAndSearchButtonRemainFunctionalAndNeverOverlap() {
        composeRule.setContent {
            var searchOpen by remember { mutableStateOf(false) }
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = kazanCenter,
                    airQualityState = AirQualityUiState.Success(sampleAir),
                    weather = sampleWeather,
                    activePlannedRoute = null,
                    alternativeRoutes = emptyList(),
                    navigationState = NavigationUiState(),
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    mapTileProvider = MapTileProvider.HYBRID_VECTOR,
                    isSearchOpen = searchOpen,
                    onToggleSearch = { searchOpen = !searchOpen },
                    onCloseSearch = { searchOpen = false },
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

        val initialState = composeRule.onNodeWithTag("map_controls_column")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertTrue(initialState.contains("zoom=15"))

        composeRule.onNodeWithTag("zoom_in_button").performClick()
        val zoomedInState = composeRule.onNodeWithTag("map_controls_column")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertTrue(zoomedInState.contains("zoom=16"))

        composeRule.onNodeWithTag("zoom_out_button").performClick()
        composeRule.onNodeWithTag("zoom_out_button").performClick()
        val zoomedOutState = composeRule.onNodeWithTag("map_controls_column")
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertTrue(zoomedOutState.contains("zoom=14"))

        // Open search and verify no horizontal overlap with right map controls
        composeRule.onNodeWithTag("top_search_button").performClick()
        val searchCardBounds = composeRule.onNodeWithTag("floating_search_card").assertIsDisplayed().getBoundsInRoot()
        val controlsBounds = composeRule.onNodeWithTag("map_controls_column").getBoundsInRoot()
        assertTrue(searchCardBounds.right.value <= controlsBounds.left.value)
    }

    @Test
    fun dynamicCompassAppearsOnRotationRotatesWithBearingResetsNorthAndReappears() {
        var bearingState by mutableFloatStateOf(0f)

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = kazanCenter,
                    airQualityState = AirQualityUiState.Success(sampleAir),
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
                    mapBearingDegreesOverride = bearingState,
                    onMapBearingUpdated = { newBearing -> bearingState = newBearing }
                )
            }
        }

        // 1. Initially hidden when North Up
        composeRule.onNodeWithTag("map_compass_button").assertDoesNotExist()

        // 2. Simulate two-finger rotation to +45°
        composeRule.runOnIdle { bearingState = 45f }
        composeRule.waitForIdle()

        val searchBounds = composeRule.onNodeWithTag("top_search_button").getBoundsInRoot()
        val minusBounds = composeRule.onNodeWithTag("zoom_out_button").getBoundsInRoot()
        val compassBounds = composeRule.onNodeWithTag("map_compass_button").assertIsDisplayed().getBoundsInRoot()

        // Directly below Search with equal spacing and identical size/x alignment
        assertTrue(compassBounds.top > searchBounds.bottom)
        assertEquals(searchBounds.left.value, compassBounds.left.value, 0.5f)
        assertEquals(searchBounds.width.value, compassBounds.width.value, 0.5f)
        assertEquals(searchBounds.height.value, compassBounds.height.value, 0.5f)
        val gapSearchToCompass = (compassBounds.top - searchBounds.bottom).value
        val gapMinusToSearch = (searchBounds.top - minusBounds.bottom).value
        assertEquals(gapMinusToSearch, gapSearchToCompass, 1.5f)

        // Needle reflects 45° angle
        val needleAngle45 = composeRule.onNodeWithTag("map_compass_needle", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("45°", needleAngle45)

        // 3. Further rotation updates compass direction live (-60°)
        composeRule.runOnIdle { bearingState = -60f }
        composeRule.waitForIdle()
        val needleAngleNeg60 = composeRule.onNodeWithTag("map_compass_needle", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("-60°", needleAngleNeg60)

        // 4. Tap compass -> resets map bearing to 0° (North Up) and hides compass cleanly
        composeRule.onNodeWithTag("map_compass_button").performClick()
        composeRule.waitForIdle()
        assertEquals(0f, bearingState, 0.01f)
        composeRule.onNodeWithTag("map_compass_button").assertDoesNotExist()

        // 5. Rotate again (+115°) -> compass reappears cleanly below Search
        composeRule.runOnIdle { bearingState = 115f }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_compass_button").assertIsDisplayed()
        val needleAngle115 = composeRule.onNodeWithTag("map_compass_needle", useUnmergedTree = true)
            .fetchSemanticsNode().config[SemanticsProperties.StateDescription]
        assertEquals("115°", needleAngle115)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w360dp-h640dp")
    fun compactPhoneLayoutKeepsAllControlsUnclippedWithoutOverlap() {
        var bearingState by mutableFloatStateOf(32f)
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = kazanCenter,
                    airQualityState = AirQualityUiState.Success(sampleAir),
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
                    mapBearingDegreesOverride = bearingState,
                    onMapBearingUpdated = { bearingState = it }
                )
            }
        }

        val controlsBounds = composeRule.onNodeWithTag("map_controls_column").assertIsDisplayed().getBoundsInRoot()
        val statusPillBounds = composeRule.onNodeWithTag("tracking_status_pill").assertIsDisplayed().getBoundsInRoot()
        val bottomWeatherBounds = composeRule.onNodeWithTag("collapsed_weather_card").assertIsDisplayed().getBoundsInRoot()
        composeRule.onNodeWithTag("map_compass_button").assertIsDisplayed()

        // No overlap with top status pill or bottom weather card
        assertTrue(controlsBounds.left.value >= statusPillBounds.right.value || controlsBounds.top.value >= statusPillBounds.bottom.value)
        assertTrue(controlsBounds.bottom.value <= bottomWeatherBounds.top.value)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w840dp-h1000dp")
    fun tabletLayoutKeepsControlsAlignedRightCenter() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = kazanCenter,
                    airQualityState = AirQualityUiState.Success(sampleAir),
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
                    mapBearingDegreesOverride = 90f
                )
            }
        }

        val rootBounds = composeRule.onNodeWithTag("tracker_fullscreen_container").getBoundsInRoot()
        val controlsBounds = composeRule.onNodeWithTag("map_controls_column").assertIsDisplayed().getBoundsInRoot()
        assertTrue(controlsBounds.right.value <= rootBounds.width.value)
        assertTrue(controlsBounds.left.value > rootBounds.width.value * 0.85f)
        composeRule.onNodeWithTag("map_compass_button").assertIsDisplayed()
    }

    @Test
    fun bearingNormalizationSnapsNorthAndWrapsSignedAnglesCorrectly() {
        assertEquals(0f, normalizeMapBearingDegrees(0.0), 0.001f)
        assertEquals(0f, normalizeMapBearingDegrees(360.0), 0.001f)
        assertEquals(0f, normalizeMapBearingDegrees(0.18), 0.001f)
        assertEquals(0f, normalizeMapBearingDegrees(359.85), 0.001f)
        assertEquals(45f, normalizeMapBearingDegrees(45.0), 0.001f)
        assertEquals(-90f, normalizeMapBearingDegrees(270.0), 0.001f)
        assertEquals(90f, normalizeMapBearingDegrees(-270.0), 0.001f)
        assertEquals(180f, normalizeMapBearingDegrees(180.0), 0.001f)
    }
}
