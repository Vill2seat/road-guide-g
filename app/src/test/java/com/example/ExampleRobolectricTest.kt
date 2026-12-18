package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.ActivityType
import com.example.data.model.AirQualityData
import com.example.data.model.ExposureCategory
import com.example.data.model.WeatherData
import com.example.data.repository.UserRepository
import com.example.domain.AlternativeRouteGenerator
import com.example.domain.EnvironmentalEngine
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    private lateinit var db: AppDatabase
    private lateinit var userRepo: UserRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        userRepo = UserRepository(db.userDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Road Guide", appName)
    }

    @Test
    fun `test real user registration and authentication flow`() = runTest {
        // 1. Sign up a new user
        val signUpResult = userRepo.signUp("Elena Green", "elena@example.com", "secure123")
        assertTrue("Sign up should succeed", signUpResult.isSuccess)
        val user = signUpResult.getOrNull()
        assertNotNull(user)
        assertEquals("Elena Green", user?.name)
        assertEquals("elena@example.com", user?.email)
        assertTrue("User should be logged in upon sign up", user?.isLoggedIn == true)

        // 2. Sign in with incorrect password fails
        val wrongPassResult = userRepo.signIn("elena@example.com", "wrongpass")
        assertTrue("Sign in with wrong password should fail", wrongPassResult.isFailure)

        // 3. Sign in with correct password succeeds
        val correctSignIn = userRepo.signIn("elena@example.com", "secure123")
        assertTrue("Sign in with correct password should succeed", correctSignIn.isSuccess)

        // 4. Sign out
        userRepo.signOut()
        val activeAfterSignOut = db.userDao().getActiveUser()
        assertEquals("Active user should be null after sign out", null, activeAfterSignOut)
    }

    @Test
    fun `test environmental engine score calculation with real CAMS metrics`() {
        val airClean = AirQualityData(
            pm25 = 8.5f,
            pm10 = 14.0f,
            no2 = 12.0f,
            o3 = 34.0f,
            so2 = 3.1f,
            co = 190.0f,
            europeanAqi = 18,
            usAqi = 26,
            timestampFormatted = "2026-11-09 06:00",
            sourceAttribution = "Open-Meteo & CAMS European Ensemble"
        )
        val weather = WeatherData(
            temperatureC = 20f,
            humidityPercent = 50,
            windSpeedKmh = 12f,
            windDirectionDeg = 180,
            precipitationMm = 0f,
            weatherDescription = "Clear sky"
        )

        val cleanScore = EnvironmentalEngine.calculatePointExposure(
            air = airClean,
            weather = weather,
            activity = ActivityType.WALK,
            isNearRoad = false,
            isNearPark = true,
            isNearIndustrial = false
        )

        val highwayScore = EnvironmentalEngine.calculatePointExposure(
            air = airClean.copy(pm25 = 38f, no2 = 68f),
            weather = weather,
            activity = ActivityType.RUN,
            isNearRoad = true,
            isNearPark = false,
            isNearIndustrial = false
        )

        assertTrue("Clean park score ($cleanScore) should be lower than highway score ($highwayScore)", cleanScore < highwayScore)
        assertEquals(ExposureCategory.LOW, EnvironmentalEngine.getCategory(cleanScore))
    }

    @Test
    fun `test alternative route generation in English`() {
        val air = AirQualityData(10f, 18f, 15f, 40f, 4f, 220f, 20, 30)
        val weather = WeatherData(18f, 60, 12f, 190, 0f, "Clear sky")

        val routes = AlternativeRouteGenerator.generateAlternativeRoutes(
            55.7350, 37.6050, 55.7280, 37.5950,
            ActivityType.RUN, air, weather
        )

        assertEquals(3, routes.size)
        val eco = routes.find { it.isEcoWinner }
        assertNotNull(eco)
        assertEquals("🌿 Green Eco Route", eco?.name)
        assertTrue("Eco route exposure must be <= 35", eco!!.exposureScore <= 35)
    }
}
