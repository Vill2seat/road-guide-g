package com.example

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Service
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.example.data.local.AppDatabase
import com.example.data.local.DailyReportEntity
import com.example.data.local.LocationPointEntity
import com.example.data.local.RouteEntity
import com.example.data.local.StayEntity
import com.example.data.model.ActivityType
import com.example.data.model.ExposureCategory
import com.example.data.model.RoutePoint
import com.example.data.tracking.DailyReportScheduler
import com.example.data.tracking.TrackingCoordinator
import com.example.data.tracking.TrackingWatchdogWorker
import com.example.domain.AppLanguage
import com.example.domain.CalendarDateHelper
import com.example.domain.DailyReportGenerator
import com.example.domain.PlaceAndJourneyResolver
import com.example.domain.UserLocation
import com.example.receiver.BootAndTimeChangeReceiver
import com.example.service.LocationTrackingService
import com.example.ui.TrackingUiState
import com.example.ui.screens.HistoryScreen
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.flow.first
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class BackgroundTrackingAndDailyReportTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("road_guide_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        TrackingCoordinator.getInstance(app).resetInMemoryStateForTesting()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
    }

    @After
    fun tearDown() {
        TrackingCoordinator.getInstance(app).locationTracker.stopGps()
        LocationTrackingService.stopService(app)
    }

    private fun awaitCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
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
    fun locationTrackingServiceStartsStickyPromotesForegroundAndRecoversOnTaskRemoved() {
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        )

        val controller = Robolectric.buildService(LocationTrackingService::class.java).create()
        val service = controller.get()
        try {
            val startResult = service.onStartCommand(
                Intent(app, LocationTrackingService::class.java).apply {
                    action = LocationTrackingService.ACTION_START_TRACKING
                },
                0,
                1
            )
            assertEquals(Service.START_STICKY, startResult)
            assertTrue(LocationTrackingService.isRunning.value)
            assertTrue(TrackingCoordinator.getInstance(app).locationTracker.isGpsActive.value)

            // Swiping app from Recents must enqueue immediate watchdog recovery
            service.onTaskRemoved(Intent(Intent.ACTION_MAIN))
            val wm = WorkManager.getInstance(app)
            val recoveryWorks = wm.getWorkInfosForUniqueWork(TrackingWatchdogWorker.UNIQUE_IMMEDIATE_RECOVERY).get()
            assertTrue("Expected immediate recovery work enqueued on task removal", recoveryWorks.isNotEmpty())

            // Explicit user stop stops cleanly with START_NOT_STICKY
            val stopResult = service.onStartCommand(
                Intent(app, LocationTrackingService::class.java).apply {
                    action = LocationTrackingService.ACTION_STOP_TRACKING
                },
                0,
                2
            )
            assertEquals(Service.START_NOT_STICKY, stopResult)
            assertFalse(LocationTrackingService.isRunning.value)
        } finally {
            TrackingCoordinator.getInstance(app).locationTracker.stopGps()
            controller.destroy()
        }
    }

    @Test
    fun bootAndTimeChangeReceiverReschedulesDaily2200AndTimezoneChanges() {
        Shadows.shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )

        val receiver = BootAndTimeChangeReceiver()
        receiver.onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))

        val wm = WorkManager.getInstance(app)
        val reportWorks = wm.getWorkInfosForUniqueWork(DailyReportScheduler.UNIQUE_DAILY_REPORT_WORK).get()
        val watchdogWorks = wm.getWorkInfosForUniqueWork(TrackingWatchdogWorker.UNIQUE_PERIODIC_WATCHDOG).get()
        val recoveryWorks = wm.getWorkInfosForUniqueWork(TrackingWatchdogWorker.UNIQUE_IMMEDIATE_RECOVERY).get()

        assertTrue("Daily 22:00 work must be scheduled on boot", reportWorks.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING })
        assertTrue("Periodic watchdog must be scheduled on boot", watchdogWorks.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.RUNNING })
        assertTrue("Immediate recovery work must be scheduled on boot", recoveryWorks.isNotEmpty())

        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val nextAlarm = Shadows.shadowOf(alarmManager).nextScheduledAlarm
        assertNotNull("AlarmManager backup trigger for 22:00 must be scheduled", nextAlarm)

        // Verify timezone trigger calculation respects 22:00 in target timezone
        val moscowTz = TimeZone.getTimeZone("Europe/Moscow")
        val morningMoscow = Calendar.getInstance(moscowTz).apply {
            set(2026, Calendar.DECEMBER, 14, 10, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val triggerBefore22 = CalendarDateHelper.nextDailyReportTriggerMillis(morningMoscow, timeZone = moscowTz)
        val calBefore = Calendar.getInstance(moscowTz).apply { timeInMillis = triggerBefore22 }
        assertEquals(14, calBefore.get(Calendar.DAY_OF_MONTH))
        assertEquals(22, calBefore.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, calBefore.get(Calendar.MINUTE))

        val lateMoscow = Calendar.getInstance(moscowTz).apply {
            set(2026, Calendar.DECEMBER, 14, 22, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val triggerAfter22 = CalendarDateHelper.nextDailyReportTriggerMillis(lateMoscow, timeZone = moscowTz)
        val calAfter = Calendar.getInstance(moscowTz).apply { timeInMillis = triggerAfter22 }
        assertEquals(15, calAfter.get(Calendar.DAY_OF_MONTH))
        assertEquals(22, calAfter.get(Calendar.HOUR_OF_DAY))

        // Timezone change broadcast reschedules cleanly without crashing
        receiver.onReceive(app, Intent(Intent.ACTION_TIMEZONE_CHANGED))
        val updatedWorks = wm.getWorkInfosForUniqueWork(DailyReportScheduler.UNIQUE_DAILY_REPORT_WORK).get()
        assertTrue(updatedWorks.isNotEmpty())
    }

    @Test
    fun processKillRecoveryReconstructsInterruptedTripFromRawLocationPoints() = runBlocking {
        val db = AppDatabase.getDatabase(app)
        val coordinator = TrackingCoordinator.getInstance(app)

        val nowMs = System.currentTimeMillis()
        val startMs = nowMs - 18 * 60_000L // 18 min ago -> completed > 5 min idle gap before now
        val dateKey = CalendarDateHelper.formatDateKey(startMs)

        // Simulate raw points written by a previous killed process (segmentUuid != current live session)
        val rawPoints = (0..10).map { step ->
            LocationPointEntity(
                timestamp = startMs + step * 60_000L,
                latitude = 55.7920 + step * 0.00068,
                longitude = 49.1100,
                speedKmh = 4.6f,
                accuracyMeters = 8f,
                altitude = 72.0,
                provider = "gps",
                dateKey = dateKey,
                segmentUuid = "dead_proc_session",
                isProcessed = false
            )
        }
        db.locationPointDao().insertPoints(rawPoints)
        assertEquals(0, db.routeDao().getRouteCount())

        coordinator.recoverUnprocessedPointsSync(nowMs = nowMs)

        val recoveredRoutes = db.routeDao().getAllRoutesSync()
        assertEquals("Interrupted 10-min walk must be reconstructed into 1 RouteEntity", 1, recoveredRoutes.size)
        val route = recoveredRoutes.first()
        assertEquals(ActivityType.WALK, route.activityType)
        assertEquals(600L, route.durationSeconds)
        assertTrue("Expected ~750m walk, got ${route.distanceMeters}", route.distanceMeters in 650..850)

        // Raw location points must be preserved (never wiped!) and marked processed
        assertEquals(11, db.locationPointDao().getCount())
        assertTrue(db.locationPointDao().getUnprocessedPointsSince(startMs - 1000L).isEmpty())
    }

    @Test
    fun longEightHourWorkStayCreatesStayEntityWithoutFakeRoutesAndClosesOnDeparture() = runBlocking {
        val db = AppDatabase.getDatabase(app)
        val coordinator = TrackingCoordinator.getInstance(app)
        val tz = TimeZone.getDefault()
        val workStart = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 14, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val jitter = doubleArrayOf(0.0, 0.00004, -0.00003, 0.00005, -0.00002)
        for (step in 0..48) {
            coordinator.onNewLocation(
                UserLocation(
                    latitude = 55.7880 + jitter[step % jitter.size],
                    longitude = 49.1220 + jitter[(step + 1) % jitter.size],
                    speedKmh = 0.2f,
                    timestamp = workStart + step * 600_000L, // 8 hours total (09:00..17:00)
                    hasRealFix = true,
                    isMock = false
                )
            )
        }

        awaitCondition {
            val stays = runBlocking { db.stayDao().getRecentStaysSync() }
            stays.isNotEmpty() && stays.first().durationSeconds >= 8 * 3600L
        }

        assertEquals("8h stay at Work must create ZERO fake routes", 0, db.routeDao().getRouteCount())
        val stayDuringWork = db.stayDao().getRecentStaysSync().first()
        assertTrue("Stay must be active while at Work", stayDuringWork.isActive)
        assertEquals(PlaceAndJourneyResolver.CATEGORY_WORK, stayDuringWork.category)
        assertEquals("Работа", stayDuringWork.label)
        assertEquals(8 * 3600L, stayDuringWork.durationSeconds)

        // Depart Work at 17:05 walking 800m over 10 min
        val departStart = workStart + 8 * 3600_000L + 300_000L
        for (i in 0..10) {
            coordinator.onNewLocation(
                UserLocation(
                    latitude = 55.7880 + i * 0.00072,
                    longitude = 49.1220,
                    speedKmh = 4.8f,
                    timestamp = departStart + i * 60_000L,
                    hasRealFix = true,
                    isMock = false
                )
            )
        }
        coordinator.flushPendingMovementSegment()

        awaitCondition {
            val routes = runBlocking { db.routeDao().getAllRoutesSync() }
            val stays = runBlocking { db.stayDao().getRecentStaysSync() }
            routes.size == 1 && stays.isNotEmpty() && !stays.first().isActive
        }

        val closedStay = db.stayDao().getRecentStaysSync().first()
        assertFalse("Work stay must close on departure", closedStay.isActive)
        val eveningRoute = db.routeDao().getAllRoutesSync().first()
        assertEquals(ActivityType.WALK, eveningRoute.activityType)
    }

    @Test
    fun multimodalDaySequenceGroupsCommuteJourneysAndSeparatesAcrossLongStay() {
        val tz = TimeZone.getTimeZone("Europe/Moscow")
        val baseDay = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 14, 8, 15, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val homeStay = StayEntity(
            id = 1L,
            stayUuid = "stay_home",
            label = "Дом",
            category = PlaceAndJourneyResolver.CATEGORY_HOME,
            latitude = 55.7800,
            longitude = 49.1000,
            startTime = baseDay - 8 * 3600_000L,
            endTime = baseDay,
            durationSeconds = 8 * 3600L,
            dateKey = "2026-12-14",
            isActive = false
        )
        val workStay = StayEntity(
            id = 2L,
            stayUuid = "stay_work",
            label = "Работа",
            category = PlaceAndJourneyResolver.CATEGORY_WORK,
            latitude = 55.8150,
            longitude = 49.1450,
            startTime = baseDay + 40 * 60_000L,
            endTime = baseDay + 40 * 60_000L + 8 * 3600_000L,
            durationSeconds = 8 * 3600L,
            dateKey = "2026-12-14",
            isActive = false
        )

        val leg1Walk = dummyRoute(
            id = 10L,
            activity = ActivityType.WALK,
            start = baseDay,
            durSec = 300L,
            distMeters = 400,
            lat1 = 55.7800, lon1 = 49.1000,
            lat2 = 55.7835, lon2 = 49.1020
        )
        val leg2Wait = dummyRoute(
            id = 11L,
            activity = ActivityType.STATIONARY,
            start = baseDay + 300_000L,
            durSec = 180L,
            distMeters = 0,
            lat1 = 55.7835, lon1 = 49.1020,
            lat2 = 55.7835, lon2 = 49.1020
        )
        val leg3Transit = dummyRoute(
            id = 12L,
            activity = ActivityType.TRANSIT,
            start = baseDay + 480_000L,
            durSec = 1320L,
            distMeters = 5200,
            lat1 = 55.7835, lon1 = 49.1020,
            lat2 = 55.8120, lon2 = 49.1410
        )
        val leg4Walk = dummyRoute(
            id = 13L,
            activity = ActivityType.WALK,
            start = baseDay + 1800_000L,
            durSec = 300L,
            distMeters = 380,
            lat1 = 55.8120, lon1 = 49.1410,
            lat2 = 55.8150, lon2 = 49.1450
        )
        val eveningCar = dummyRoute(
            id = 14L,
            activity = ActivityType.CAR,
            start = workStay.endTime + 300_000L,
            durSec = 1500L,
            distMeters = 6400,
            lat1 = 55.8150, lon1 = 49.1450,
            lat2 = 55.7800, lon2 = 49.1000
        )

        val journeys = PlaceAndJourneyResolver.groupRoutesIntoJourneys(
            routes = listOf(leg1Walk, leg2Wait, leg3Transit, leg4Walk, eveningCar),
            stays = listOf(homeStay, workStay),
            language = AppLanguage.RUSSIAN
        )

        assertEquals("Expected 2 grouped journeys (morning multimodal + evening return)", 2, journeys.size)
        val morning = journeys[0]
        assertEquals(4, morning.segments.size)
        assertEquals("Дом", morning.originLabel)
        assertEquals("Работа", morning.destinationLabel)
        assertEquals("Дом → Работа", morning.title)
        assertEquals(5980, morning.totalDistanceMeters)

        val evening = journeys[1]
        assertEquals(1, evening.segments.size)
        assertEquals("Работа", evening.originLabel)
        assertEquals("Дом", evening.destinationLabel)
    }

    @Test
    fun dailyReportAt2200AggregatesModesUpdatesIdempotentlyPreservesRawPointsAndCatchesUp() = runBlocking {
        val db = AppDatabase.getDatabase(app)
        val tz = TimeZone.getTimeZone("Europe/Moscow")
        val dateKey = "2026-12-14"
        val reportTime22 = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 14, 22, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val morningStart = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 14, 8, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        db.routeDao().insertRoute(
            dummyRoute(0L, ActivityType.WALK, morningStart, 900L, 1200, 55.78, 49.10, 55.79, 49.11, journeyId = "j1")
        )
        db.routeDao().insertRoute(
            dummyRoute(0L, ActivityType.TRANSIT, morningStart + 960_000L, 1500L, 6500, 55.79, 49.11, 55.81, 49.14, journeyId = "j1")
        )
        db.routeDao().insertRoute(
            dummyRoute(0L, ActivityType.CAR, morningStart + 9 * 3600_000L, 1200L, 7800, 55.81, 49.14, 55.78, 49.10, journeyId = "j2")
        )
        db.stayDao().insertStay(
            StayEntity(
                stayUuid = "work_20261214",
                label = "Работа",
                category = PlaceAndJourneyResolver.CATEGORY_WORK,
                latitude = 55.81,
                longitude = 49.14,
                startTime = morningStart + 2500_000L,
                endTime = morningStart + 2500_000L + 8 * 3600_000L,
                durationSeconds = 8 * 3600L,
                dateKey = dateKey,
                isActive = false
            )
        )
        db.locationPointDao().insertPoint(
            LocationPointEntity(
                timestamp = morningStart,
                latitude = 55.78,
                longitude = 49.10,
                speedKmh = 4.5f,
                accuracyMeters = 6f,
                altitude = 70.0,
                provider = "gps",
                dateKey = dateKey,
                segmentUuid = "seg1",
                isProcessed = true
            )
        )

        val initialReport = DailyReportGenerator.generateOrUpdateReportForDate(
            context = app,
            dateKey = dateKey,
            timeZone = tz,
            nowMs = reportTime22,
            postNotification = false
        )

        assertEquals(15, initialReport.walkingMinutes)
        assertEquals(25, initialReport.transitMinutes)
        assertEquals(20, initialReport.drivingMinutes)
        assertEquals(480, initialReport.stayMinutes)
        assertEquals(2, initialReport.tripCount)
        assertEquals(15500, initialReport.totalDistanceMeters)
        assertTrue(initialReport.summaryText.contains("Пешком 15 мин"))
        assertTrue(initialReport.summaryText.contains("Транспорт 25 мин"))
        assertTrue(initialReport.summaryText.contains("Авто 20 мин"))
        assertEquals(2, DailyReportGenerator.parseJourneys(initialReport.journeysJson).size)
        assertEquals(1, DailyReportGenerator.parseStays(initialReport.staysJson).size)
        assertEquals("Raw location points must NEVER be deleted during report generation", 1, db.locationPointDao().getCount())

        // Evening walk after 22:00 updates the same dateKey row idempotently without creating duplicates
        val lateWalkStart = reportTime22 + 30 * 60_000L
        db.routeDao().insertRoute(
            dummyRoute(0L, ActivityType.WALK, lateWalkStart, 600L, 800, 55.78, 49.10, 55.785, 49.105, journeyId = "j3")
        )
        val updatedReport = DailyReportGenerator.generateOrUpdateReportForDate(
            context = app,
            dateKey = dateKey,
            timeZone = tz,
            nowMs = lateWalkStart + 700_000L,
            postNotification = false
        )

        assertEquals(25, updatedReport.walkingMinutes)
        assertEquals(16300, updatedReport.totalDistanceMeters)
        assertEquals(3, updatedReport.tripCount)
        assertEquals("Idempotent daily_reports must contain exactly 1 row for dateKey", 1, db.dailyReportDao().getAllReportsSync().size)

        // Missed yesterday 22:00 report catch-up on morning boot (2026-12-15 08:30 checks yesterday 2026-12-14 & 2026-12-13)
        val prevDayKey = "2026-12-13"
        val prevDayStart = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 13, 14, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        db.routeDao().insertRoute(
            dummyRoute(0L, ActivityType.BIKE, prevDayStart, 1800L, 9000, 55.79, 49.11, 55.83, 49.15, journeyId = "j_prev")
        )
        val nextMorning = Calendar.getInstance(tz).apply {
            set(2026, Calendar.DECEMBER, 15, 8, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        DailyReportGenerator.checkAndGenerateMissedReportsIfNeeded(
            context = app,
            nowMs = nextMorning,
            timeZone = tz,
            postCatchUpNotification = false
        )
        val prevReport = db.dailyReportDao().getReportByDateKey(prevDayKey)
        assertNotNull("Missed yesterday report must be generated cleanly on morning catch-up", prevReport)
        assertEquals(30, prevReport!!.cyclingMinutes)
        assertEquals(9000, prevReport.totalDistanceMeters)
    }

    @Test
    fun roomMigration3To4PreservesExistingRoutesAndCreatesNewTables() = runBlocking {
        val dbName = "migration_test_v3_v4_${System.currentTimeMillis()}.db"
        // Create legacy v3 SQLite schema manually with an existing user route
        val helper = object : SQLiteOpenHelper(app, dbName, null, 3) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS routes (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        title TEXT NOT NULL,
                        activityType TEXT NOT NULL,
                        startTime INTEGER NOT NULL,
                        endTime INTEGER NOT NULL,
                        durationSeconds INTEGER NOT NULL,
                        distanceMeters INTEGER NOT NULL,
                        avgSpeedKmh REAL NOT NULL,
                        exposureScore INTEGER NOT NULL,
                        exposureCategory TEXT NOT NULL,
                        dataCompletenessPercent INTEGER NOT NULL,
                        pm25Avg REAL NOT NULL,
                        pm10Avg REAL NOT NULL,
                        no2Avg REAL NOT NULL,
                        o3Avg REAL NOT NULL,
                        so2Avg REAL NOT NULL,
                        coAvg REAL NOT NULL,
                        temperatureAvg REAL NOT NULL,
                        humidityAvg INTEGER NOT NULL,
                        greenZonePercent INTEGER NOT NULL,
                        roadProximityPercent INTEGER NOT NULL,
                        industrialProximityPercent INTEGER NOT NULL,
                        factorExplanation TEXT NOT NULL,
                        recommendations TEXT NOT NULL,
                        points TEXT NOT NULL,
                        segments TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS users (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        email TEXT NOT NULL,
                        passwordHash TEXT NOT NULL,
                        salt TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        isLoggedIn INTEGER NOT NULL,
                        useMetricUnits INTEGER NOT NULL,
                        ecoAlertsEnabled INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_users_email ON users(email)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS green_zone_cache (
                        viewportKey TEXT NOT NULL PRIMARY KEY,
                        centerLat REAL NOT NULL,
                        centerLon REAL NOT NULL,
                        processedOsmJson TEXT NOT NULL,
                        zonesJson TEXT NOT NULL,
                        cityBaselineJson TEXT NOT NULL,
                        osmFetchedAtMs INTEGER NOT NULL,
                        airFetchedAtMs INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        helper.writableDatabase.use { v3Db ->
            v3Db.execSQL(
                """
                INSERT INTO routes (
                    title, activityType, startTime, endTime, durationSeconds, distanceMeters, avgSpeedKmh,
                    exposureScore, exposureCategory, dataCompletenessPercent,
                    pm25Avg, pm10Avg, no2Avg, o3Avg, so2Avg, coAvg,
                    temperatureAvg, humidityAvg, greenZonePercent, roadProximityPercent, industrialProximityPercent,
                    factorExplanation, recommendations, points, segments
                ) VALUES (
                    'Legacy Kazan Walk', 'WALK', 1796630400000, 1796631000000, 600, 750, 4.5,
                    22, 'LOW', 100,
                    6.0, 12.0, 10.0, 35.0, 2.0, 180.0,
                    18.0, 50, 40, 10, 0,
                    'Clean park walk', '["Keep going"]', '[]', '[]'
                )
                """.trimIndent()
            )
        }
        helper.close()

        val migratedDb = Room.databaseBuilder(app, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()
        try {
            val routes = migratedDb.routeDao().getAllRoutesSync()
            assertEquals("Legacy v3 user route must survive v3->v4 migration intact", 1, routes.size)
            assertEquals("Legacy Kazan Walk", routes.first().title)
            assertEquals(750, routes.first().distanceMeters)
            assertEquals("", routes.first().journeyId)

            // Verify new v4 tables exist and accept inserts
            migratedDb.stayDao().insertStay(
                StayEntity(
                    stayUuid = "mig_stay_1",
                    label = "Дом",
                    category = PlaceAndJourneyResolver.CATEGORY_HOME,
                    latitude = 55.78,
                    longitude = 49.10,
                    startTime = 1796631000000L,
                    endTime = 1796641000000L,
                    durationSeconds = 10000L,
                    dateKey = "2026-12-07",
                    isActive = false
                )
            )
            assertEquals(1, migratedDb.stayDao().getRecentStaysSync().size)
        } finally {
            migratedDb.close()
            app.deleteDatabase(dbName)
        }
    }

    @Test
    fun historyScreenDisplaysDailyReportMultimodalJourneyAndStayCards() {
        val nowMs = System.currentTimeMillis()
        val dateKey = CalendarDateHelper.formatDateKey(nowMs)
        val walkLeg = dummyRoute(
            id = 101L,
            activity = ActivityType.WALK,
            start = nowMs - 2_400_000L,
            durSec = 300L,
            distMeters = 420,
            lat1 = 55.780, lon1 = 49.100,
            lat2 = 55.784, lon2 = 49.103,
            journeyId = "j_ui_1",
            journeyTitle = "Дом → Работа",
            originLabel = "Дом",
            destinationLabel = "Центр"
        )
        val busLeg = dummyRoute(
            id = 102L,
            activity = ActivityType.TRANSIT,
            start = nowMs - 2_000_000L,
            durSec = 1200L,
            distMeters = 4800,
            lat1 = 55.784, lon1 = 49.103,
            lat2 = 55.812, lon2 = 49.142,
            journeyId = "j_ui_1",
            journeyTitle = "Дом → Работа",
            originLabel = "Центр",
            destinationLabel = "Работа"
        )
        val workStay = StayEntity(
            id = 201L,
            stayUuid = "stay_ui_work",
            label = "Работа",
            category = PlaceAndJourneyResolver.CATEGORY_WORK,
            latitude = 55.812,
            longitude = 49.142,
            startTime = nowMs - 700_000L,
            endTime = nowMs - 100_000L,
            durationSeconds = 600L,
            dateKey = dateKey,
            isActive = true
        )
        val report = DailyReportEntity(
            dateKey = dateKey,
            generatedAtMs = nowMs,
            lastUpdatedAtMs = nowMs,
            walkingMinutes = 5,
            runningMinutes = 0,
            cyclingMinutes = 0,
            drivingMinutes = 0,
            transitMinutes = 20,
            stayMinutes = 10,
            tripCount = 1,
            totalDistanceMeters = 5220,
            summaryText = "Пешком 5 мин · Транспорт 20 мин · Поездок: 1 · 5.2 км",
            journeysJson = "[]",
            staysJson = "[]",
            notified = false
        )

        composeRule.setContent {
            MyApplicationTheme(darkTheme = false) {
                HistoryScreen(
                    routes = listOf(walkLeg, busLeg),
                    stays = listOf(workStay),
                    dailyReports = listOf(report),
                    trackingState = TrackingUiState(isTimelineActive = true),
                    language = AppLanguage.RUSSIAN,
                    useMetricUnits = true,
                    onSelectRoute = {},
                    onDeleteRoute = {},
                    onUpdateRouteActivity = { _, _ -> },
                    onNavigateToTracker = {}
                )
            }
        }

        composeRule.onNodeWithTag("daily_report_summary_card").assertIsDisplayed()
        composeRule.onNodeWithTag("journey_header_j_ui_1").assertIsDisplayed()
        composeRule.onNodeWithTag("movement_route_card_101").assertIsDisplayed()
        composeRule.onNodeWithTag("movement_route_card_102").assertIsDisplayed()
        composeRule.onNodeWithTag("stay_card_201").assertIsDisplayed()

        // Tap daily report banner -> opens detailed summary dialog
        composeRule.onNodeWithTag("daily_report_summary_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Пешком: 5 мин", substring = true).assertIsDisplayed()
    }

    private fun dummyRoute(
        id: Long,
        activity: ActivityType,
        start: Long,
        durSec: Long,
        distMeters: Int,
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
        journeyId: String = "",
        journeyTitle: String = "",
        originLabel: String = "",
        destinationLabel: String = ""
    ): RouteEntity {
        val end = start + durSec * 1000L
        return RouteEntity(
            id = id,
            title = "${activity.name} • ${(durSec / 60).coerceAtLeast(1)} мин",
            activityType = activity,
            startTime = start,
            endTime = end,
            durationSeconds = durSec,
            distanceMeters = distMeters,
            avgSpeedKmh = if (durSec > 0) (distMeters / 1000f) / (durSec / 3600f) else 0f,
            exposureScore = 24,
            exposureCategory = ExposureCategory.LOW,
            dataCompletenessPercent = 100,
            pm25Avg = 6f,
            pm10Avg = 12f,
            no2Avg = 14f,
            o3Avg = 32f,
            so2Avg = 2f,
            coAvg = 180f,
            temperatureAvg = 16f,
            humidityAvg = 55,
            greenZonePercent = 35,
            roadProximityPercent = 20,
            industrialProximityPercent = 0,
            factorExplanation = "Автоматическая запись",
            recommendations = listOf("Поддерживайте активность"),
            points = listOf(
                RoutePoint(lat1, lon1, start, speedKmh = 4.5f),
                RoutePoint(lat2, lon2, end, speedKmh = 4.5f)
            ),
            segments = emptyList(),
            journeyId = journeyId,
            journeyTitle = journeyTitle,
            originLabel = originLabel,
            destinationLabel = destinationLabel
        )
    }
}
