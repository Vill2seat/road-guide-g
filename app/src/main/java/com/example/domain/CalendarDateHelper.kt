package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object CalendarDateHelper {

    fun startOfCalendarDayMillis(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun startOfDaysAgoMillis(
        daysAgo: Int,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, -daysAgo.coerceAtLeast(0))
        }.timeInMillis
    }

    fun formatDayGroupTitle(
        dayStartMs: Long,
        language: AppLanguage,
        nowMs: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val locale = when (language) {
            AppLanguage.RUSSIAN -> Locale.forLanguageTag("ru")
            AppLanguage.GERMAN -> Locale.GERMAN
            AppLanguage.FRENCH -> Locale.FRENCH
            AppLanguage.SPANISH -> Locale.forLanguageTag("es")
            AppLanguage.ENGLISH -> Locale.ENGLISH
        }
        val todayStart = startOfDaysAgoMillis(0, nowMs, timeZone)
        val yesterdayStart = startOfDaysAgoMillis(1, nowMs, timeZone)

        val nowCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMs }
        val dayCal = Calendar.getInstance(timeZone).apply { timeInMillis = dayStartMs }
        val sameYear = nowCal.get(Calendar.YEAR) == dayCal.get(Calendar.YEAR)

        val dateFmt = SimpleDateFormat(if (sameYear) "d MMMM" else "d MMMM yyyy", locale).apply {
            this.timeZone = timeZone
        }
        val formattedDate = dateFmt.format(Date(dayStartMs))

        return when (dayStartMs) {
            todayStart -> "${AppStrings.periodToday(language)} — $formattedDate"
            yesterdayStart -> "${AppStrings.dayYesterday(language)} — $formattedDate"
            else -> formattedDate
        }
    }

    fun formatDateKey(
        timestampMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        return fmt.format(Date(timestampMs))
    }

    fun dayBoundsForDateKey(
        dateKey: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long, Long> {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }
        val parsed = runCatching { fmt.parse(dateKey)?.time }.getOrNull()
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = parsed ?: System.currentTimeMillis()
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val start = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, 1)
        val end = cal.timeInMillis
        return start to end
    }

    fun nextDailyReportTriggerMillis(
        nowMs: Long = System.currentTimeMillis(),
        hourOfDay: Int = 22,
        minute: Int = 0,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= nowMs) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return cal.timeInMillis
    }
}

