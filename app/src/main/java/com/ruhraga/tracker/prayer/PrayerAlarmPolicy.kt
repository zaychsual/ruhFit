package com.ruhraga.tracker.prayer

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

data class ScheduledPrayerTarget(
    val id: String,
    val name: String,
    val timeFormatted: String,
    val triggerAtMillis: Long
)

object PrayerAlarmPolicy {

    const val ANTI_EARLY_FIRE_MARGIN_MILLIS = 30_000L
    const val STALENESS_THRESHOLD_MILLIS = 15 * 60 * 1000L

    fun computeNextPrayerTarget(
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        marginMillis: Long = ANTI_EARLY_FIRE_MARGIN_MILLIS
    ): ScheduledPrayerTarget {
        val today = now.toLocalDate()
        val todayTimes = PrayerTimeCalculator.calculateForDate(date = today, zoneId = zoneId)
        val tomorrow = today.plusDays(1)
        val tomorrowTimes = PrayerTimeCalculator.calculateForDate(date = tomorrow, zoneId = zoneId)

        val candidates = listOf(
            Triple("subuh", "Subuh", todayTimes.subuh) to today,
            Triple("dzuhur", "Dzuhur", todayTimes.dzuhur) to today,
            Triple("ashar", "Ashar", todayTimes.ashar) to today,
            Triple("maghrib", "Maghrib", todayTimes.maghrib) to today,
            Triple("isya", "Isya", todayTimes.isya) to today,
            Triple("subuh", "Subuh", tomorrowTimes.subuh) to tomorrow
        )

        val selected = candidates.firstOrNull { (info, date) ->
            date.atTime(info.third).isAfter(now)
        } ?: (Triple("subuh", "Subuh", tomorrowTimes.subuh) to tomorrow)

        val (info, date) = selected
        val baseMillis = date.atTime(info.third)
            .atZone(zoneId)
            .toInstant()
            .toEpochMilli()

        return ScheduledPrayerTarget(
            id = info.first,
            name = info.second,
            timeFormatted = PrayerTimeCalculator.formatTime(info.third),
            triggerAtMillis = baseMillis + marginMillis.coerceAtLeast(0L)
        )
    }

    fun isStaleAlarm(
        triggerMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        thresholdMillis: Long = STALENESS_THRESHOLD_MILLIS
    ): Boolean {
        if (triggerMillis <= 0L) return false
        return (nowMillis - triggerMillis) > thresholdMillis
    }

    fun buildDedupKey(alarmId: String, date: LocalDate): String {
        return "last_fired_${alarmId}_$date"
    }

    fun triggerDateFromMillis(
        triggerMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): LocalDate {
        return if (triggerMillis > 0L) {
            Instant.ofEpochMilli(triggerMillis).atZone(zoneId).toLocalDate()
        } else {
            LocalDate.now(zoneId)
        }
    }
}
