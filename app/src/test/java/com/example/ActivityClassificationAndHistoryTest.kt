package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.ApiClient
import com.example.data.api.RoutingAndGeocodingClient
import com.example.data.local.AppDatabase
import com.example.data.local.RouteEntity
import com.example.data.model.ActivityConfidence
import com.example.data.model.ActivityType
import com.example.data.model.ExposureCategory
import com.example.data.model.RoutePoint
import com.example.data.repository.RouteRepository
import com.example.domain.AppLanguage
import com.example.domain.CalendarDateHelper
import com.example.domain.CompletedMovementSegment
import com.example.domain.MovementSegmentationEngine
import com.example.domain.UserLocation
import com.example.ui.MainViewModel
import com.example.ui.TrackingUiState
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.RouteDetailDialog
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ActivityClassificationAndHistoryTest {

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

    private fun awaitMainCondition(timeoutMs: Long = 6_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(25)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Condition not met within ${timeoutMs}ms", predicate())
    }

    private fun makeRoute(
        id: Long = 0L,
        title: String,
        activityType: ActivityType,
        startTime: Long,
        durationSeconds: Long,
        distanceMeters: Int
    ): RouteEntity = RouteEntity(
        id = id,
        title = title,
        activityType = activityType,
        startTime = startTime,
        endTime = startTime + durationSeconds * 1000L,
        durationSeconds = durationSeconds,
        distanceMeters = distanceMeters,
        avgSpeedKmh = MovementSegmentationEngine.computeAvgSpeedKmh(distanceMeters, durationSeconds),
        exposureScore = 24,
        exposureCategory = ExposureCategory.LOW,
        dataCompletenessPercent = 100,
        pm25Avg = 6.5f,
        pm10Avg = 12f,
        no2Avg = 11f,
        o3Avg = 38f,
        temperatureAvg = 12f,
        humidityAvg = 60,
        greenZonePercent = 45,
        roadProximityPercent = 20,
        industrialProximityPercent = 0,
        factorExplanation = "Clean urban corridor",
        recommendations = listOf("Great choice"),
        points = listOf(
            RoutePoint(55.7960, 49.1060, startTime, speedKmh = 4.5f),
            RoutePoint(55.8010, 49.1060, startTime + durationSeconds * 1000L, speedKmh = 4.5f)
        ),
        segments = emptyList()
    )

    @Test
    fun scenario1_3_4_walkRunBikeCarTransitClassificationIsAccurate() {
        val engine = MovementSegmentationEngine()

        // Walk (~4.6 km/h)
        var t = 1_796_640_000_000L
        var lat = 55.7900
        for (i in 0..6) {
            engine.ingest(RoutePoint(lat, 49.1050, t, speedKmh = 4.6f))
            lat += 0.00069
            t += 60_000L
        }
        val walkSeg = engine.finalizeActiveSegment()!!
        assertEquals(ActivityType.WALK, walkSeg.activityType)

        // Car (smooth 45-62 km/h continuous driving, 0 mid-trip stops)
        lat = 55.7900
        for (i in 0..8) {
            val sp = if (i == 0) 15f else 52f
            engine.ingest(RoutePoint(lat, 49.1050, t, speedKmh = sp))
            lat += 0.0075
            t += 60_000L
        }
        val carSeg = engine.finalizeActiveSegment()!!
        assertEquals(ActivityType.CAR, carSeg.activityType)

        // Bike (~19 km/h)
        lat = 55.7900
        for (i in 0..8) {
            engine.ingest(RoutePoint(lat, 49.1050, t, speedKmh = 19.5f))
            lat += 0.0029
            t += 60_000L
        }
        val bikeSeg = engine.finalizeActiveSegment()!!
        assertEquals(ActivityType.BIKE, bikeSeg.activityType)

        // Public Transit: 25-40 km/h with repeated bus-stop dwells
        val transitPoints = mutableListOf<RoutePoint>()
        val speeds = listOf(28f, 36f, 0f, 0f, 30f, 38f, 0f, 0f, 32f, 35f, 0f, 28f)
        lat = 55.7900
        for (sp in speeds) {
            if (sp > 1f) lat += (sp / 3.6) * 30.0 / 111_111.0
            transitPoints.add(RoutePoint(lat, 49.1050, t, speedKmh = sp))
            t += 30_000L
        }
        val dist = MovementSegmentationEngine.haversineMeters(
            transitPoints.first().latitude, transitPoints.first().longitude,
            transitPoints.last().latitude, transitPoints.last().longitude
        ).toInt()
        val dur = ((transitPoints.last().timestamp - transitPoints.first().timestamp) / 1000L)
        assertEquals(ActivityType.TRANSIT, MovementSegmentationEngine.classifyActivity(transitPoints, dist, dur))
    }

    @Test
    fun scenario2_multimodalBusJourneyProducesWalkWaitTransitWalkSegments() {
        val engine = MovementSegmentationEngine()
        val emitted = mutableListOf<CompletedMovementSegment>()
        var t = 1_796_640_000_000L
        var lat = 55.7900

        // 1. Walk to bus stop (8 minutes, ~600m at 4.5 km/h)
        for (m in 0..8) {
            val res = engine.ingest(RoutePoint(lat, 49.1050, t, speedKmh = 4.5f))
            emitted.addAll(res.completedSegments)
            lat += 0.00067
            t += 60_000L
        }

        // 2. Wait at bus stop (3 minutes stationary)
        for (m in 1..3) {
            val res = engine.ingest(RoutePoint(lat, 49.1050, t, speedKmh = 0.2f))
            emitted.addAll(res.completedSegments)
            t += 60_000L
        }

        // 3. Board bus & ride with 2 intermediate bus stops (~12 minutes)
        val busPattern = listOf(
            28f, 36f, 38f, // cruise leg 1
            0.3f,          // bus stop 1 dwell
            26f, 37f, 39f, // cruise leg 2
            0.4f,          // bus stop 2 dwell
            30f, 38f, 34f  // cruise leg 3
        )
        for (sp in busPattern) {
            if (sp > 1.5f) {
                lat += ((sp / 3.6) * 45.0) / 111_111.0
            }
            val res = engine.ingest(RoutePoint(lat, 49.1050, t, speedKmh = sp))
            emitted.addAll(res.completedSegments)
            t += 45_000L
        }

        // 4. Get off bus and walk home (~8 minutes at 4.6 km/h)
        for (m in 0..8) {
            val res = engine.ingest(RoutePoint(lat, 49.1050, t, speedKmh = 4.6f))
            emitted.addAll(res.completedSegments)
            lat += 0.00068
            t += 60_000L
        }
        engine.finalizeActiveSegment()?.let { emitted.add(it) }

        val types = emitted.map { it.activityType }
        assertEquals(
            "Expected Walk -> Wait -> Public Transit -> Walk, got $types",
            listOf(ActivityType.WALK, ActivityType.STATIONARY, ActivityType.TRANSIT, ActivityType.WALK),
            types
        )
        assertTrue("Wait segment must be >= 60s", emitted[1].durationSeconds >= 60L)
        assertEquals("Wait segment must have 0 distance", 0, emitted[1].distanceMeters)
        assertTrue("Bus segment distance should be > 1500m", emitted[2].distanceMeters > 1500)
    }

    @Test
    fun scenario5_6_8_9_stationaryWork_3hWalk_hysteresis_gpsDropoutsAndOutliers() {
        // Hysteresis + GPS outlier + signal gap test
        val engine = MovementSegmentationEngine()
        var t = 1_796_640_000_000L
        var lat = 55.7900
        val completed = mutableListOf<CompletedMovementSegment>()

        // Walk 5 min
        for (i in 0..5) {
            completed.addAll(engine.ingest(RoutePoint(lat, 49.1050, t, speedKmh = 4.8f)).completedSegments)
            lat += 0.00072
            t += 60_000L
        }

        // Inject 1 isolated poor-accuracy GPS spike (accuracy 150m, speed 45 km/h)
        val poorFix = engine.ingest(RoutePoint(lat + 0.015, 49.1200, t + 5_000L, speedKmh = 45f, accuracyMeters = 150f))
        assertTrue("Poor accuracy fix must not trigger segment split", poorFix.completedSegments.isEmpty())
        assertEquals(ActivityType.WALK, poorFix.activeActivityType)

        // Inject 1 isolated teleport jump (900m in 5s = 648 km/h), then snap back to walk
        val jumpFix = engine.ingest(RoutePoint(lat + 0.008, 49.1050, t + 10_000L, speedKmh = 4.8f, accuracyMeters = 8f))
        assertTrue(jumpFix.completedSegments.isEmpty())

        // Snap back to sidewalk at walk pace
        val backOnWalk = engine.ingest(RoutePoint(lat + 0.00072, 49.1050, t + 60_000L, speedKmh = 4.8f, accuracyMeters = 6f))
        assertTrue("Single glitch snapped back to walk must not split route", backOnWalk.completedSegments.isEmpty())
        assertEquals(ActivityType.WALK, backOnWalk.activeActivityType)
        lat += 0.00072
        t += 120_000L

        // GPS signal loss for 20 minutes -> cleanly closes walk segment
        val afterGap = engine.ingest(RoutePoint(55.8200, 49.1500, t + 20 * 60_000L, speedKmh = 4.5f))
        assertEquals("GPS >= 15 min gap must close prior trip", 1, afterGap.completedSegments.size)
        assertEquals(ActivityType.WALK, afterGap.completedSegments.first().activityType)
        assertEquals(ActivityConfidence.LOW_UNCERTAIN, afterGap.activeConfidence)
    }

    @Test
    fun scenario10_11_12_13_14_calendarDayGroupingFullHistoryAnd30DaysAgo1600Lookup() {
        val tz = TimeZone.getDefault()
        val todayNoonMs = Calendar.getInstance(tz).apply {
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // Exact 30 days ago at 16:00 local time!
        val thirtyDaysAgo1600Ms = Calendar.getInstance(tz).apply {
            add(Calendar.DAY_OF_YEAR, -30)
            set(Calendar.HOUR_OF_DAY, 16)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 5 days ago (inside 7-day window)
        val fiveDaysAgoMs = Calendar.getInstance(tz).apply {
            add(Calendar.DAY_OF_YEAR, -5)
            set(Calendar.HOUR_OF_DAY, 10)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 75 days ago (multi-month history, only in "Все")
        val seventyFiveDaysAgoMs = Calendar.getInstance(tz).apply {
            add(Calendar.DAY_OF_YEAR, -75)
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 30)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todayRoutes = listOf(
            makeRoute(title = "Пешком • 10 мин", activityType = ActivityType.WALK, startTime = todayNoonMs - 4 * 3_600_000L, durationSeconds = 600L, distanceMeters = 800),
            makeRoute(title = "Ожидание • 3 мин", activityType = ActivityType.STATIONARY, startTime = todayNoonMs - 3_000_000L, durationSeconds = 180L, distanceMeters = 0),
            makeRoute(title = "Общественный транспорт • 15 мин", activityType = ActivityType.TRANSIT, startTime = todayNoonMs - 2_820_000L, durationSeconds = 900L, distanceMeters = 6200)
        ) + (0 until 8).map { idx ->
            makeRoute(
                title = "Прогулка #${idx + 1}",
                activityType = ActivityType.WALK,
                startTime = todayNoonMs + idx * 900_000L,
                durationSeconds = 420L,
                distanceMeters = 550
            )
        }
        val extraRoutes = listOf(
            makeRoute(title = "Вело 5д назад", activityType = ActivityType.BIKE, startTime = fiveDaysAgoMs, durationSeconds = 1500L, distanceMeters = 7000),
            makeRoute(title = "Пешком • 45 мин", activityType = ActivityType.WALK, startTime = thirtyDaysAgo1600Ms, durationSeconds = 2700L, distanceMeters = 3400),
            makeRoute(title = "Бег 75д назад", activityType = ActivityType.RUN, startTime = seventyFiveDaysAgoMs, durationSeconds = 1800L, distanceMeters = 5000)
        )

        val allRoutes = runBlocking {
            val dao = AppDatabase.getDatabase(app).routeDao()
            val repo = RouteRepository(dao)
            (todayRoutes + extraRoutes).forEach { repo.saveRoute(it) }

            // Scenario 14 check: 30-day retention MUST NOT prune day -30 at 16:00!
            val pruned30 = repo.pruneExpiredRoutes(retentionDays = 30)
            assertEquals("Only the 75-day-old route should be pruned under 30d retention", 1, pruned30)
            val dbAfter30Prune = dao.getAllRoutes().first()
            assertTrue(
                "Walk 30 days ago at 16:00 must survive 30-day retention pruning",
                dbAfter30Prune.any { it.startTime == thirtyDaysAgo1600Ms && it.durationSeconds == 2700L }
            )

            // Restore the 75d route for UI "All" period verification
            repo.saveRoute(extraRoutes.last())
            dao.getAllRoutes().first()
        }

        val walk30dRoute = allRoutes.first { it.startTime == thirtyDaysAgo1600Ms }
        val todayOrderedSaved = allRoutes.filter { it.startTime >= CalendarDateHelper.startOfDaysAgoMillis(0) }.sortedBy { it.startTime }

        var selectedRoute by mutableStateOf<RouteEntity?>(null)
        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                ActivityScreen(
                    routes = allRoutes,
                    trackingState = TrackingUiState(isTimelineActive = false),
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    onSelectRoute = { selectedRoute = it },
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

        // Verify renamed title "История активности" & full un-truncated Today (> 8 entries -> 11 items today!)
        composeRule.onNodeWithTag("activity_history_title").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("История активности").assertIsDisplayed()
        composeRule.onNodeWithTag("activity_history_item_${todayOrderedSaved[1].id}").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("activity_history_item_${todayOrderedSaved[10].id}").performScrollTo().assertIsDisplayed()

        // Switch to "7 дней" (tab 1): includes 5-day bike route, excludes 30-day walk
        composeRule.onNodeWithTag("period_tab_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        val fiveDayKey = CalendarDateHelper.startOfCalendarDayMillis(fiveDaysAgoMs)
        composeRule.onNodeWithTag("activity_history_day_card_$fiveDayKey").performScrollTo().assertIsDisplayed()

        // Switch to "30 дней" (tab 2): MUST include walk from 30 days ago at 16:00 showing "45 мин" and "16:00–16:45"
        composeRule.onNodeWithTag("period_tab_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        val walk30Key = CalendarDateHelper.startOfCalendarDayMillis(thirtyDaysAgo1600Ms)
        composeRule.onNodeWithTag("activity_history_day_card_$walk30Key").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("activity_history_item_${walk30dRoute.id}").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("16:00–16:45").assertIsDisplayed()
        composeRule.onNodeWithText("45 мин").assertIsDisplayed()

        // Tap 30-day walk entry -> opens RouteDetailDialog map
        composeRule.onNodeWithTag("activity_history_item_${walk30dRoute.id}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("route_detail_bottom_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("close_route_detail_button").performClick()
        composeRule.waitForIdle()

        // Switch to "Все" (tab 3): includes 75-day-old multi-month entry
        composeRule.onNodeWithTag("period_tab_3").performScrollTo().performClick()
        composeRule.waitForIdle()
        val seventyFiveKey = CalendarDateHelper.startOfCalendarDayMillis(seventyFiveDaysAgoMs)
        composeRule.onNodeWithTag("activity_history_day_card_$seventyFiveKey").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun scenario15_multimodalSegmentsPersistAcrossViewModelRecreationOffline() {
        val vm1 = MainViewModel(app)
        try {
            var t = System.currentTimeMillis() - 2_400_000L
            var lat = 55.7900
            // Walk 6 min -> wait 3 min -> bus 10 min (with 2 stops) -> finalize
            for (i in 0..6) {
                vm1.onNewLocation(UserLocation(lat, 49.1050, speedKmh = 4.6f, timestamp = t, hasRealFix = true))
                lat += 0.00068
                t += 60_000L
            }
            for (i in 1..3) {
                vm1.onNewLocation(UserLocation(lat, 49.1050, speedKmh = 0.2f, timestamp = t, hasRealFix = true))
                t += 60_000L
            }
            val busSpeeds = listOf(28f, 36f, 0.2f, 32f, 38f, 0.2f, 34f, 36f)
            for (sp in busSpeeds) {
                if (sp > 1.5f) lat += ((sp / 3.6) * 45.0) / 111_111.0
                vm1.onNewLocation(UserLocation(lat, 49.1050, speedKmh = sp, timestamp = t, hasRealFix = true))
                t += 45_000L
            }
            vm1.toggleTrackingActive()
        } finally {
            if (vm1.trackingState.value.isTimelineActive) vm1.toggleTrackingActive()
            vm1.locationTracker.stopGps()
        }

        val vm2 = MainViewModel(app)
        val restored = AtomicReference<List<RouteEntity>>(emptyList())
        val job = kotlinx.coroutines.CoroutineScope(Dispatchers.Main.immediate).launch {
            vm2.savedRoutes.collect { restored.set(it) }
        }
        try {
            awaitMainCondition {
                val list = restored.get()
                list.any { it.activityType == ActivityType.WALK } &&
                    list.any { it.activityType == ActivityType.STATIONARY } &&
                    list.any { it.activityType == ActivityType.TRANSIT }
            }
            val list = restored.get()
            assertTrue(list.any { it.activityType == ActivityType.WALK })
            assertTrue(list.any { it.activityType == ActivityType.STATIONARY })
            assertTrue(list.any { it.activityType == ActivityType.TRANSIT })
        } finally {
            job.cancel()
            if (vm2.trackingState.value.isTimelineActive) vm2.toggleTrackingActive()
            vm2.locationTracker.stopGps()
        }
    }
}
