package com.ruhraga.tracker.prayer

import java.time.DayOfWeek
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

enum class AlarmFireWindow {
    EARLY,
    ON_TIME,
    LATE_REMINDER,
    EXPIRED
}

object PrayerAlarmPolicy {

    const val ANTI_EARLY_FIRE_MARGIN_MILLIS = 30_000L
    const val EARLY_TOLERANCE_MILLIS = 60_000L
    const val STALENESS_THRESHOLD_MILLIS = 15 * 60 * 1000L
    const val EXPIRED_THRESHOLD_MILLIS = 2 * 60 * 60 * 1000L

    fun computeUpcomingDailyPrayers(
        now: LocalDateTime = LocalDateTime.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        marginMillis: Long = ANTI_EARLY_FIRE_MARGIN_MILLIS
    ): List<ScheduledPrayerTarget> {
        val today = now.toLocalDate()
        val todayTimes = PrayerTimeCalculator.calculateForDate(date = today, zoneId = zoneId)
        val tomorrow = today.plusDays(1)
        val tomorrowTimes = PrayerTimeCalculator.calculateForDate(date = tomorrow, zoneId = zoneId)
        val safeMargin = marginMillis.coerceAtLeast(0L)

        val todayList = listOf(
            Triple("subuh", "Subuh", todayTimes.subuh),
            Triple("dzuhur", "Dzuhur", todayTimes.dzuhur),
            Triple("ashar", "Ashar", todayTimes.ashar),
            Triple("maghrib", "Maghrib", todayTimes.maghrib),
            Triple("isya", "Isya", todayTimes.isya)
        )
        val tomorrowMap = mapOf(
            "subuh" to tomorrowTimes.subuh,
            "dzuhur" to tomorrowTimes.dzuhur,
            "ashar" to tomorrowTimes.ashar,
            "maghrib" to tomorrowTimes.maghrib,
            "isya" to tomorrowTimes.isya
        )

        return todayList.map { (id, name, todayTime) ->
            val targetDateTime = if (today.atTime(todayTime).isAfter(now)) {
                today.atTime(todayTime)
            } else {
                tomorrow.atTime(tomorrowMap.getValue(id))
            }
            val baseMillis = targetDateTime
                .atZone(zoneId)
                .toInstant()
                .toEpochMilli()

            ScheduledPrayerTarget(
                id = id,
                name = name,
                timeFormatted = PrayerTimeCalculator.formatTime(targetDateTime.toLocalTime()),
                triggerAtMillis = baseMillis + safeMargin
            )
        }
    }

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

    fun evaluateFireWindow(
        triggerMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        earlyToleranceMillis: Long = EARLY_TOLERANCE_MILLIS,
        adhanWindowMillis: Long = STALENESS_THRESHOLD_MILLIS,
        expiredWindowMillis: Long = EXPIRED_THRESHOLD_MILLIS
    ): AlarmFireWindow {
        if (triggerMillis <= 0L) return AlarmFireWindow.ON_TIME
        val delta = nowMillis - triggerMillis
        return when {
            delta < -earlyToleranceMillis -> AlarmFireWindow.EARLY
            delta <= adhanWindowMillis -> AlarmFireWindow.ON_TIME
            delta <= expiredWindowMillis -> AlarmFireWindow.LATE_REMINDER
            else -> AlarmFireWindow.EXPIRED
        }
    }

    fun isStaleAlarm(
        triggerMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
        thresholdMillis: Long = STALENESS_THRESHOLD_MILLIS
    ): Boolean {
        if (triggerMillis <= 0L) return false
        return (nowMillis - triggerMillis) > thresholdMillis
    }

    fun clampNotificationWhen(
        triggerMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        return if (triggerMillis in 1L..nowMillis) triggerMillis else nowMillis
    }

    fun normalizeTime(hour: Int, minute: Int): Pair<Int, Int> {
        return hour.coerceIn(0, 23) to minute.coerceIn(0, 59)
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

    fun displayPrayerName(
        prayerName: String,
        date: LocalDate = LocalDate.now()
    ): String {
        return if (date.dayOfWeek == DayOfWeek.FRIDAY && prayerName.equals("Dzuhur", ignoreCase = true)) {
            "Jum'at"
        } else {
            prayerName
        }
    }

    fun displayPrayerNameAtMillis(
        prayerName: String,
        triggerMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val date = triggerDateFromMillis(triggerMillis, zoneId)
        return displayPrayerName(prayerName, date)
    }
}
