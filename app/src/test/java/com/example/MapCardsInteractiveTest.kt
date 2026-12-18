package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.model.AirQualityData
import com.example.data.model.AirQualityUiState
import com.example.data.model.HourlyRainPoint
import com.example.data.model.WeatherData
import com.example.domain.AppLanguage
import com.example.domain.UserLocation
import com.example.ui.NavigationUiState
import com.example.ui.TrackingUiState
import com.example.ui.components.MapTileProvider
import com.example.ui.screens.TrackerScreen
import com.example.ui.screens.WeatherDetailSheet
import com.example.ui.theme.MyApplicationTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MapCardsInteractiveTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleWeather = WeatherData(
        temperatureC = 4.2f,
        humidityPercent = 72,
        windSpeedKmh = 14.4f,
        windDirectionDeg = 225,
        precipitationMm = 0.4f,
        weatherDescription = "Overcast",
        timestampFormatted = "2026-12-07 10:00",
        apparentTemperatureC = 1.1f,
        cloudCoverPercent = 85,
        windGustsKmh = 25.2f,
        surfacePressureHpa = 1012f,
        precipitationProbabilityPercent = 60,
        uvIndex = 1.2f,
        uvIndexMax = 1.8f,
        sunriseFormatted = "08:12",
        sunsetFormatted = "15:52",
        rainForecastItems = listOf(
            HourlyRainPoint("11:00", 0.4f, 60),
            HourlyRainPoint("12:00", 0.8f, 75)
        )
    )

    private val sampleAirQuality = AirQualityData(
        pm25 = 7.4f,
        pm10 = 13.2f,
        no2 = 14.0f,
        o3 = 38.0f,
        so2 = 2.5f,
        co = 210f,
        europeanAqi = 21,
        usAqi = 28,
        timestampFormatted = "2026-12-07 10:00"
    )

    @Test
    fun allFiveMapCardsOpenDistinctSheetsAndCloseCleanly() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                TrackerScreen(
                    trackingState = TrackingUiState(),
                    currentLocation = UserLocation(
                        latitude = 55.796127,
                        longitude = 49.106405,
                        hasRealFix = true,
                        isMock = false
                    ),
                    airQualityState = AirQualityUiState.Success(sampleAirQuality),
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

        // Expand bottom sheet from collapsed card
        composeRule.onNodeWithTag("collapsed_weather_card").performClick()

        // 1. Weather Card -> Weather Sheet
        composeRule.onNodeWithTag("expanded_weather_row").performScrollTo().performClick()
        composeRule.onNodeWithTag("weather_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Погодные условия").assertIsDisplayed()
        composeRule.onNodeWithTag("close_weather_sheet_button").performClick()
        composeRule.onNodeWithTag("weather_detail_sheet").assertDoesNotExist()

        // 2. Wind Card -> Wind Sheet
        composeRule.onNodeWithTag("expanded_wind_row").performScrollTo().performClick()
        composeRule.onNodeWithTag("wind_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Ветер и рассеивание").assertIsDisplayed()
        composeRule.onNodeWithTag("close_wind_sheet_button").performClick()
        composeRule.onNodeWithTag("wind_detail_sheet").assertDoesNotExist()

        // 3. Air Quality Card -> Air Quality Sheet
        composeRule.onNodeWithTag("expanded_air_quality_row").performScrollTo().performClick()
        composeRule.onNodeWithTag("air_quality_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("close_air_detail_button").performClick()
        composeRule.onNodeWithTag("air_quality_detail_sheet").assertDoesNotExist()

        // 4. Rain Card -> Rain Sheet
        composeRule.onNodeWithTag("expanded_rain_row").performScrollTo().performClick()
        composeRule.onNodeWithTag("rain_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Осадки и прогноз").assertIsDisplayed()
        composeRule.onNodeWithTag("close_rain_sheet_button").performClick()
        composeRule.onNodeWithTag("rain_detail_sheet").assertDoesNotExist()

        // 5. Sun Card -> Sun Sheet
        composeRule.onNodeWithTag("expanded_sun_row").performScrollTo().performClick()
        composeRule.onNodeWithTag("sun_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Солнце и УФ-индекс").assertIsDisplayed()
        composeRule.onNodeWithTag("close_sun_sheet_button").performClick()
        composeRule.onNodeWithTag("sun_detail_sheet").assertDoesNotExist()
    }

    @Test
    fun missingWeatherDisplaysNoDataInsteadOfFakeZeros() {
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                WeatherDetailSheet(
                    weather = null,
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    onRefresh = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("weather_detail_sheet").assertIsDisplayed()
        composeRule.onNodeWithText("Нет данных").assertIsDisplayed()
    }
}
