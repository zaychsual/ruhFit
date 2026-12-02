package com.ruhraga.tracker.prayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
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
    fun `computeUpcomingDailyPrayers returns all five prayers rolling past ones to tomorrow`() {
        val date = LocalDate.of(2026, 11, 24)
        val todayTimes = PrayerTimeCalculator.calculateForDate(date = date, zoneId = jakartaZone)
        val tomorrow = date.plusDays(1)
        val tomorrowTimes = PrayerTimeCalculator.calculateForDate(date = tomorrow, zoneId = jakartaZone)

        // Between Dzuhur and Ashar: Subuh & Dzuhur should roll to tomorrow; Ashar, Maghrib, Isya stay today
        val afternoon = date.atTime(todayTimes.dzuhur).plusMinutes(30)
        val targets = PrayerAlarmPolicy.computeUpcomingDailyPrayers(
            now = afternoon,
            zoneId = jakartaZone
        )

        assertEquals(listOf("subuh", "dzuhur", "ashar", "maghrib", "isya"), targets.map { it.id })

        val subuhMillis = tomorrow.atTime(tomorrowTimes.subuh).atZone(jakartaZone).toInstant().toEpochMilli() +
            PrayerAlarmPolicy.ANTI_EARLY_FIRE_MARGIN_MILLIS
        val asharMillis = date.atTime(todayTimes.ashar).atZone(jakartaZone).toInstant().toEpochMilli() +
            PrayerAlarmPolicy.ANTI_EARLY_FIRE_MARGIN_MILLIS

        assertEquals(subuhMillis, targets.first { it.id == "subuh" }.triggerAtMillis)
        assertEquals(asharMillis, targets.first { it.id == "ashar" }.triggerAtMillis)
    }

    @Test
    fun `evaluateFireWindow distinguishes EARLY, ON_TIME, LATE_REMINDER, and EXPIRED`() {
        val triggerMillis = 1_700_000_000_000L
        val earlyTol = PrayerAlarmPolicy.EARLY_TOLERANCE_MILLIS
        val adhanWin = PrayerAlarmPolicy.STALENESS_THRESHOLD_MILLIS
        val expiredWin = PrayerAlarmPolicy.EXPIRED_THRESHOLD_MILLIS

        // 9 hours early (e.g. 18:11 vs 03:45 tomorrow) -> EARLY
        assertEquals(
            AlarmFireWindow.EARLY,
            PrayerAlarmPolicy.evaluateFireWindow(triggerMillis, triggerMillis - 9 * 3600_000L)
        )
        assertEquals(
            AlarmFireWindow.EARLY,
            PrayerAlarmPolicy.evaluateFireWindow(triggerMillis, triggerMillis - earlyTol - 1L)
        )

        // Within tolerance & 15m window -> ON_TIME
        assertEquals(
            AlarmFireWindow.ON_TIME,
            PrayerAlarmPolicy.evaluateFireWindow(triggerMillis, triggerMillis - earlyTol)
        )
        assertEquals(
            AlarmFireWindow.ON_TIME,
            PrayerAlarmPolicy.evaluateFireWindow(triggerMillis, triggerMillis)
        )
        assertEquals(
            AlarmFireWindow.ON_TIME,
            PrayerAlarmPolicy.evaluateFireWindow(triggerMillis, triggerMillis + adhanWin)
        )

        // Delayed > 15m up to 2h -> LATE_REMINDER (fallback notification still fires)
        assertEquals(
            AlarmFireWindow.LATE_REMINDER,
            PrayerAlarmPolicy.evaluateFireWindow(triggerMillis, triggerMillis + adhanWin + 1L)
        )
        assertEquals(
            AlarmFireWindow.LATE_REMINDER,
            PrayerAlarmPolicy.evaluateFireWindow(triggerMillis, triggerMillis + expiredWin)
        )

        // Delayed > 2h -> EXPIRED
        assertEquals(
            AlarmFireWindow.EXPIRED,
            PrayerAlarmPolicy.evaluateFireWindow(triggerMillis, triggerMillis + expiredWin + 1L)
        )
    }

    @Test
    fun `clampNotificationWhen never returns a future timestamp`() {
        val nowMillis = 1_700_000_000_000L
        val futureMillis = nowMillis + 9 * 3600_000L
        val pastMillis = nowMillis - 30_000L

        assertEquals(nowMillis, PrayerAlarmPolicy.clampNotificationWhen(futureMillis, nowMillis))
        assertEquals(pastMillis, PrayerAlarmPolicy.clampNotificationWhen(pastMillis, nowMillis))
        assertEquals(nowMillis, PrayerAlarmPolicy.clampNotificationWhen(0L, nowMillis))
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
    fun `normalizeTime clamps hour and minute into valid 24h range`() {
        assertEquals(0 to 0, PrayerAlarmPolicy.normalizeTime(-3, -10))
        assertEquals(23 to 59, PrayerAlarmPolicy.normalizeTime(27, 75))
        assertEquals(3 to 45, PrayerAlarmPolicy.normalizeTime(3, 45))
    }

    @Test
    fun `displayPrayerName returns Jumat for Dzuhur on Friday and keeps others unchanged`() {
        val friday = LocalDate.of(2026, 11, 27)
        val thursday = LocalDate.of(2026, 11, 26)
        val saturday = LocalDate.of(2026, 11, 28)

        assertEquals("Jum'at", PrayerAlarmPolicy.displayPrayerName("Dzuhur", friday))
        assertEquals("Subuh", PrayerAlarmPolicy.displayPrayerName("Subuh", friday))
        assertEquals("Ashar", PrayerAlarmPolicy.displayPrayerName("Ashar", friday))
        assertEquals("Dzuhur", PrayerAlarmPolicy.displayPrayerName("Dzuhur", thursday))
        assertEquals("Dzuhur", PrayerAlarmPolicy.displayPrayerName("Dzuhur", saturday))

        val fridayMillis = friday.atTime(11, 42).atZone(jakartaZone).toInstant().toEpochMilli()
        val thursdayMillis = thursday.atTime(11, 42).atZone(jakartaZone).toInstant().toEpochMilli()
        assertEquals("Jum'at", PrayerAlarmPolicy.displayPrayerNameAtMillis("Dzuhur", fridayMillis, jakartaZone))
        assertEquals("Dzuhur", PrayerAlarmPolicy.displayPrayerNameAtMillis("Dzuhur", thursdayMillis, jakartaZone))
    }

    @Test
    fun `TahajjudAlarmReceiver action constants remain non-empty for cancelAll matching`() {
        assertEquals("com.ruhraga.tracker.ACTION_TAHAJJUD_TRIGGER", TahajjudAlarmReceiver.ACTION_TRIGGER)
        assertTrue(TahajjudAlarmReceiver.ACTION_TRIGGER.isNotBlank())
    }
}
