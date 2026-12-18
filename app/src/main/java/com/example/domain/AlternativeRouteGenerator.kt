package com.example.domain

import com.example.data.model.ActivityType
import com.example.data.model.AirQualityData
import com.example.data.model.EcoAlternativeRoute
import com.example.data.model.ExposureCategory
import com.example.data.model.RoutePoint
import com.example.data.model.WeatherData

object AlternativeRouteGenerator {

    data class RoutePreset(
        val name: String,
        val originName: String,
        val originLat: Double,
        val originLon: Double,
        val destName: String,
        val destLat: Double,
        val destLon: Double
    )

    val PRESET_ROUTES = listOf(
        RoutePreset(
            name = "Gorky Central Park (Kazan)",
            originName = "Freedom Square (Ploshchad Svobody)",
            originLat = 55.7970,
            originLon = 49.1245,
            destName = "Gorky Park & Kazanka River",
            destLat = 55.7972,
            destLon = 49.1517
        ),
        RoutePreset(
            name = "Kremlin Embankment (Kazan)",
            originName = "Kazan Kremlin",
            originLat = 55.7985,
            originLon = 49.1052,
            destName = "Kazanka River Promenade",
            destLat = 55.8015,
            destLon = 49.1250
        ),
        RoutePreset(
            name = "Kaban Lake Promenade (Kazan)",
            originName = "Old Tatar Settlement",
            originLat = 55.7825,
            originLon = 49.1170,
            destName = "Lower Kaban Lake Park",
            destLat = 55.7750,
            destLon = 49.1290
        )
    )

    fun generateAlternativeRoutes(
        originLat: Double,
        originLon: Double,
        destLat: Double,
        destLon: Double,
        activity: ActivityType,
        air: AirQualityData,
        weather: WeatherData
    ): List<EcoAlternativeRoute> {
        val baseDistance = (distanceBetween(originLat, originLon, destLat, destLon) * 1.25).toInt()
        val baseMinutes = ((baseDistance / 1000.0) / (if (activity == ActivityType.RUN) 10.0 else if (activity == ActivityType.CAR) 35.0 else 4.8) * 60).toInt().coerceAtLeast(5)

        val pm25Base = air.pm25 ?: 10f

        // 1. Eco Route (Winds through parks and tree alleys)
        val ecoPoints = generateCurvedPoints(
            originLat, originLon, destLat, destLon,
            curveFactor = 0.0035,
            steps = 25,
            isEco = true
        )
        val ecoScore = (22 * (if (activity == ActivityType.RUN) 1.25 else 1.0)).toInt().coerceIn(15, 33)
        val ecoSteps = generateNavigationSteps(ecoPoints, isEco = true)
        val ecoRoute = EcoAlternativeRoute(
            id = "eco_1",
            name = "🌿 Green Eco Route",
            routeType = "Recommended Eco Choice",
            isEcoWinner = true,
            distanceMeters = (baseDistance * 1.12).toInt(),
            durationMinutes = (baseMinutes * 1.15).toInt(),
            exposureScore = ecoScore,
            exposureCategory = ExposureCategory.LOW,
            greenZonePercent = 74,
            roadProximityPercent = 12,
            pm25Avg = (pm25Base * 0.72f),
            summaryRationale = "Meanders through tranquil alleys and parkways. Reduces vehicular exhaust (NO₂) and airborne PM2.5 inhalation by 44% compared to arterial highways.",
            points = ecoPoints,
            steps = ecoSteps
        )

        // 2. Direct Highway Route (Straight, along heavy avenues)
        val directPoints = generateCurvedPoints(
            originLat, originLon, destLat, destLon,
            curveFactor = -0.001,
            steps = 20,
            isEco = false
        )
        val directScore = (71 * (if (activity == ActivityType.RUN) 1.3 else 1.0)).toInt().coerceIn(62, 88)
        val directSteps = generateNavigationSteps(directPoints, isEco = false)
        val directRoute = EcoAlternativeRoute(
            id = "direct_2",
            name = "⚡ Direct Highway Route",
            routeType = "Fastest, High Traffic",
            isEcoWinner = false,
            distanceMeters = baseDistance,
            durationMinutes = baseMinutes,
            exposureScore = directScore,
            exposureCategory = ExposureCategory.HIGH,
            greenZonePercent = 6,
            roadProximityPercent = 82,
            pm25Avg = (pm25Base * 1.45f),
            summaryRationale = "Shortest route along central multi-lane thoroughfares. High continuous concentrations of NO₂ and tire/brake dust from traffic congestion.",
            points = directPoints,
            steps = directSteps
        )

        // 3. Balanced Route
        val balancedPoints = generateCurvedPoints(
            originLat, originLon, destLat, destLon,
            curveFactor = 0.0015,
            steps = 22,
            isEco = false
        )
        val balancedScore = (43 * (if (activity == ActivityType.RUN) 1.2 else 1.0)).toInt().coerceIn(35, 52)
        val balancedSteps = generateNavigationSteps(balancedPoints, isEco = false)
        val balancedRoute = EcoAlternativeRoute(
            id = "balanced_3",
            name = "⚖️ Balanced Corridor",
            routeType = "Optimal Compromise",
            isEcoWinner = false,
            distanceMeters = (baseDistance * 1.05).toInt(),
            durationMinutes = (baseMinutes * 1.06).toInt(),
            exposureScore = balancedScore,
            exposureCategory = ExposureCategory.MODERATE,
            greenZonePercent = 38,
            roadProximityPercent = 35,
            pm25Avg = pm25Base,
            summaryRationale = "Pragmatic compromise: bypasses arterial bottlenecks via residential side streets with moderate street-tree buffers.",
            points = balancedPoints,
            steps = balancedSteps
        )

        return listOf(ecoRoute, directRoute, balancedRoute)
    }

    private fun generateNavigationSteps(
        points: List<RoutePoint>,
        isEco: Boolean
    ): List<com.example.data.model.NavigationStep> {
        if (points.isEmpty()) return emptyList()
        val list = mutableListOf<com.example.data.model.NavigationStep>()
        list.add(
            com.example.data.model.NavigationStep(
                instruction = if (isEco) "Двигайтесь прямо по зелёной аллее" else "Двигайтесь прямо по улице",
                distanceMeters = 250,
                iconEmoji = "⬆️",
                latitude = points.first().latitude,
                longitude = points.first().longitude
            )
        )
        if (points.size > 8) {
            val p = points[points.size / 4]
            list.add(
                com.example.data.model.NavigationStep(
                    instruction = if (isEco) "Поверните направо в сторону парка" else "Поверните направо на перекрёстке",
                    distanceMeters = 400,
                    iconEmoji = "↱",
                    latitude = p.latitude,
                    longitude = p.longitude
                )
            )
        }
        if (points.size > 14) {
            val p = points[points.size / 2]
            list.add(
                com.example.data.model.NavigationStep(
                    instruction = if (isEco) "Прямо вдоль набережной и чистой зоны" else "Прямо по магистрали",
                    distanceMeters = 650,
                    iconEmoji = "⬆️",
                    latitude = p.latitude,
                    longitude = p.longitude
                )
            )
        }
        if (points.size > 20) {
            val p = points[points.size * 3 / 4]
            list.add(
                com.example.data.model.NavigationStep(
                    instruction = "Поверните налево к финишу",
                    distanceMeters = 300,
                    iconEmoji = "↰",
                    latitude = p.latitude,
                    longitude = p.longitude
                )
            )
        }
        val lastP = points.last()
        list.add(
            com.example.data.model.NavigationStep(
                instruction = "Вы прибыли в пункт назначения",
                distanceMeters = 50,
                iconEmoji = "🏁",
                latitude = lastP.latitude,
                longitude = lastP.longitude
            )
        )
        return list
    }

    private fun generateCurvedPoints(
        lat1: Double, lon1: Double,
        lat2: Double, lon2: Double,
        curveFactor: Double,
        steps: Int,
        isEco: Boolean
    ): List<RoutePoint> {
        val list = mutableListOf<RoutePoint>()
        val now = System.currentTimeMillis()
        for (i in 0..steps) {
            val t = i.toDouble() / steps
            val perpLat = -(lon2 - lon1)
            val perpLon = (lat2 - lat1)
            val bump = 4.0 * t * (1.0 - t) * curveFactor

            val pLat = lat1 + (lat2 - lat1) * t + perpLat * bump
            val pLon = lon1 + (lon2 - lon1) * t + perpLon * bump

            val isPark = if (isEco) (t in 0.2..0.85) else (t in 0.45..0.55)
            val isRoad = if (isEco) (t < 0.15 || t > 0.88) else (t in 0.05..0.95)

            list.add(
                RoutePoint(
                    latitude = pLat,
                    longitude = pLon,
                    timestamp = now + (i * 30_000L),
                    speedKmh = 5f,
                    pm25 = if (isPark) 7.5f else if (isRoad) 24f else 12f,
                    no2 = if (isPark) 10f else if (isRoad) 45f else 18f,
                    exposureScore = if (isPark) 18 else if (isRoad) 72 else 40,
                    isNearPark = isPark,
                    isNearRoad = isRoad,
                    isNearIndustrial = false
                )
            )
        }
        return list
    }

    private fun distanceBetween(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0 // meters
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
                Math.sin(dLon / 2) * Math.sin(dLon / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return r * c
    }
}
