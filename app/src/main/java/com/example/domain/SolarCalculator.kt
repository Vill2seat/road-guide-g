package com.example.domain

import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.acos
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

object SolarCalculator {

    /**
     * Computes real local sunrise and sunset HH:mm strings for the given coordinates and current date.
     */
    fun getSunriseSunsetFormatted(lat: Double, lon: Double): Pair<String, String> {
        val cal = Calendar.getInstance()
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val tzOffsetHours = TimeZone.getDefault().getOffset(cal.timeInMillis) / 3600000.0

        val sunrise = calculateSunTime(dayOfYear, lat, lon, tzOffsetHours, isSunrise = true)
        val sunset = calculateSunTime(dayOfYear, lat, lon, tzOffsetHours, isSunrise = false)
        return sunrise to sunset
    }

    private fun calculateSunTime(
        dayOfYear: Int,
        lat: Double,
        lon: Double,
        tzOffset: Double,
        isSunrise: Boolean
    ): String {
        val zenith = 90.833
        val d2r = Math.PI / 180.0
        val r2d = 180.0 / Math.PI

        val lngHour = lon / 15.0
        val t = if (isSunrise) dayOfYear + ((6.0 - lngHour) / 24.0) else dayOfYear + ((18.0 - lngHour) / 24.0)

        val m = (0.9856 * t) - 3.289
        var l = m + (1.916 * sin(m * d2r)) + (0.020 * sin(2.0 * m * d2r)) + 282.634
        l = ((l % 360.0) + 360.0) % 360.0

        var ra = r2d * atan(0.91764 * tan(l * d2r))
        ra = ((ra % 360.0) + 360.0) % 360.0

        val lQuad = floor(l / 90.0) * 90.0
        val raQuad = floor(ra / 90.0) * 90.0
        ra += (lQuad - raQuad)
        ra /= 15.0

        val sinDec = 0.39782 * sin(l * d2r)
        val cosDec = cos(kotlin.math.asin(sinDec))

        val cosH = (cos(zenith * d2r) - (sinDec * sin(lat * d2r))) / (cosDec * cos(lat * d2r))
        if (cosH > 1.0 || cosH < -1.0) {
            return if (isSunrise) "06:00" else "20:00"
        }

        var h = if (isSunrise) 360.0 - r2d * acos(cosH) else r2d * acos(cosH)
        h /= 15.0

        val localMeanTime = h + ra - (0.06571 * t) - 6.622
        var utc = localMeanTime - lngHour
        utc = ((utc % 24.0) + 24.0) % 24.0

        var localT = utc + tzOffset
        localT = ((localT % 24.0) + 24.0) % 24.0

        val hour = floor(localT).toInt()
        val minute = ((localT - hour) * 60.0).toInt().coerceIn(0, 59)
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    fun cardinalDirection(deg: Int, lang: AppLanguage): String {
        val dirsEn = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val dirsRu = listOf("С", "СВ", "В", "ЮВ", "Ю", "ЮЗ", "З", "СЗ")
        val dirsDe = listOf("N", "NO", "O", "SO", "S", "SW", "W", "NW")
        val dirsFr = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
        val dirsEs = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")
        val idx = (((deg % 360) + 360) % 360 + 22) / 45 % 8
        return when (lang) {
            AppLanguage.RUSSIAN -> dirsRu[idx]
            AppLanguage.GERMAN -> dirsDe[idx]
            AppLanguage.FRENCH -> dirsFr[idx]
            AppLanguage.SPANISH -> dirsEs[idx]
            else -> dirsEn[idx]
        }
    }

    fun daylightDurationMinutes(sunriseHHmm: String, sunsetHHmm: String): Int {
        val riseMin = parseMinutes(sunriseHHmm)
        val setMin = parseMinutes(sunsetHHmm)
        val diff = if (setMin >= riseMin) setMin - riseMin else (1440 - riseMin) + setMin
        return diff.coerceIn(0, 1440)
    }

    fun currentDaylightProgress(sunriseHHmm: String, sunsetHHmm: String): Float {
        val riseMin = parseMinutes(sunriseHHmm)
        val setMin = parseMinutes(sunsetHHmm)
        val cal = Calendar.getInstance()
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        if (nowMin <= riseMin) return 0f
        if (nowMin >= setMin) return 1f
        val span = (setMin - riseMin).coerceAtLeast(1)
        return (nowMin - riseMin).toFloat() / span
    }

    private fun parseMinutes(hhmm: String): Int {
        val parts = hhmm.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 6
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return h * 60 + m
    }
}
