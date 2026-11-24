package com.ruhraga.tracker.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class PrayerAlarmPolicyTest {

    private val jakartaZone = ZoneId.of("Asia/Jakarta")

    @Test
    fun `computeNextPrayerTarget picks single nearest prayer with 30s anti-early-fire margin`() {
        val date = LocalDate.of(2026, 11, 24)
        val times = PrayerTimeCalculator.calculateForDate(date = date, zoneId = jakartaZone)
        val nowBeforeDzuhur = date.atTime(times.dzuhur).minusMinutes(10)

        val target = PrayerAlarmPolicy.computeNextPrayerTarget(
            now = nowBeforeDzuhur,
            zoneId = jakartaZone
        )

        val expectedBaseMillis = date.atTime(times.dzuhur)
            .atZone(jakartaZone)
            .toInstant()
            .toEpochMilli()

        assertEquals("dzuhur", target.id)
        assertEquals("Dzuhur", target.name)
        assertEquals(
            expectedBaseMillis + PrayerAlarmPolicy.ANTI_EARLY_FIRE_MARGIN_MILLIS,
            target.triggerAtMillis
        )
    }

    @Test
    fun `computeNextPrayerTarget wraps to tomorrow Subuh after Isya`() {
        val date = LocalDate.of(2026, 11, 24)
        val tomorrow = date.plusDays(1)
        val tomorrowTimes = PrayerTimeCalculator.calculateForDate(date = tomorrow, zoneId = jakartaZone)
        val lateNight = date.atTime(23, 50)

        val target = PrayerAlarmPolicy.computeNextPrayerTarget(
            now = lateNight,
            zoneId = jakartaZone
        )

        val expectedBaseMillis = tomorrow.atTime(tomorrowTimes.subuh)
            .atZone(jakartaZone)
            .toInstant()
            .toEpochMilli()

        assertEquals("subuh", target.id)
        assertEquals(
            expectedBaseMillis + PrayerAlarmPolicy.ANTI_EARLY_FIRE_MARGIN_MILLIS,
            target.triggerAtMillis
        )
    }

    @Test
    fun `isStaleAlarm rejects alarms delayed more than 15 minutes`() {
        val triggerMillis = 1_700_000_000_000L
        val threshold = PrayerAlarmPolicy.STALENESS_THRESHOLD_MILLIS

        assertFalse(PrayerAlarmPolicy.isStaleAlarm(triggerMillis, triggerMillis))
        assertFalse(PrayerAlarmPolicy.isStaleAlarm(triggerMillis, triggerMillis + threshold))
        assertTrue(PrayerAlarmPolicy.isStaleAlarm(triggerMillis, triggerMillis + threshold + 1L))
        assertFalse(PrayerAlarmPolicy.isStaleAlarm(0L, triggerMillis + threshold + 60_000L))
    }

    @Test
    fun `buildDedupKey and triggerDateFromMillis format daily key deterministically`() {
        val date = LocalDate.of(2026, 11, 24)
        assertEquals("last_fired_maghrib_2026-11-24", PrayerAlarmPolicy.buildDedupKey("maghrib", date))

        val millis = date.atTime(18, 0).atZone(jakartaZone).toInstant().toEpochMilli()
        assertEquals(date, PrayerAlarmPolicy.triggerDateFromMillis(millis, jakartaZone))
    }

    @Test
    fun `TahajjudAlarmReceiver action constants remain non-empty for cancelAll matching`() {
        assertEquals("com.ruhraga.tracker.ACTION_TAHAJJUD_TRIGGER", TahajjudAlarmReceiver.ACTION_TRIGGER)
        assertTrue(TahajjudAlarmReceiver.ACTION_TRIGGER.isNotBlank())
    }
}
