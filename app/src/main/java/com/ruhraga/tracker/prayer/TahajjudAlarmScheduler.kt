package com.ruhraga.tracker.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ruhraga.tracker.MainActivity
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object TahajjudAlarmScheduler {

    private const val REQUEST_CODE_MAIN = 2001
    private const val REQUEST_CODE_SNOOZE = 2002
    private const val PREFS_NAME = "ruh_raga_prefs"
    private const val KEY_SCHEDULED_MILLIS = "tahajjud_scheduled_millis"
    private const val KEY_SCHEDULED_SNOOZE = "tahajjud_scheduled_snooze"
    private const val KEY_SCHEDULED_VOLUME = "tahajjud_scheduled_volume"

    fun buildTriggerIntent(context: Context): Intent {
        return Intent(context, TahajjudAlarmReceiver::class.java).apply {
            action = TahajjudAlarmReceiver.ACTION_TRIGGER
        }
    }

    fun scheduleDaily(
        context: Context,
        hour: Int,
        minute: Int,
        snoozeCount: Int,
        volume: Float,
        force: Boolean = false
    ) {
        PrayerNotificationHelper.ensureChannels(context)
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        var triggerDateTime = today.atTime(LocalTime.of(safeHour, safeMinute))
        if (!triggerDateTime.isAfter(now)) {
            triggerDateTime = today.plusDays(1).atTime(triggerDateTime.toLocalTime())
        }

        val triggerAtMillis = triggerDateTime
            .atZone(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existingPending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_MAIN,
            buildTriggerIntent(context),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )

        val savedMillis = prefs.getLong(KEY_SCHEDULED_MILLIS, -1L)
        val savedSnooze = prefs.getInt(KEY_SCHEDULED_SNOOZE, -1)
        val savedVolume = prefs.getFloat(KEY_SCHEDULED_VOLUME, -1f)

        if (!force &&
            existingPending != null &&
            savedMillis == triggerAtMillis &&
            savedSnooze == snoozeCount &&
            savedVolume == volume
        ) {
            return
        }

        val intent = buildTriggerIntent(context).apply {
            putExtra(TahajjudAlarmReceiver.EXTRA_HOUR, safeHour)
            putExtra(TahajjudAlarmReceiver.EXTRA_MINUTE, safeMinute)
            putExtra(TahajjudAlarmReceiver.EXTRA_SNOOZE_REMAINING, snoozeCount)
            putExtra(TahajjudAlarmReceiver.EXTRA_SNOOZE_TOTAL, snoozeCount)
            putExtra(TahajjudAlarmReceiver.EXTRA_VOLUME, volume)
            putExtra(TahajjudAlarmReceiver.EXTRA_TRIGGER_MILLIS, triggerAtMillis)
        }
        scheduleExactOrAllowIdle(context, REQUEST_CODE_MAIN, triggerAtMillis, intent)

        prefs.edit()
            .putLong(KEY_SCHEDULED_MILLIS, triggerAtMillis)
            .putInt(KEY_SCHEDULED_SNOOZE, snoozeCount)
            .putFloat(KEY_SCHEDULED_VOLUME, volume)
            .apply()
    }

    fun scheduleSnooze(
        context: Context,
        hour: Int,
        minute: Int,
        snoozeRemaining: Int,
        snoozeTotal: Int,
        volume: Float
    ) {
        val triggerAtMillis = System.currentTimeMillis() + 5 * 60 * 1000L
        val intent = buildTriggerIntent(context).apply {
            putExtra(TahajjudAlarmReceiver.EXTRA_HOUR, hour)
            putExtra(TahajjudAlarmReceiver.EXTRA_MINUTE, minute)
            putExtra(TahajjudAlarmReceiver.EXTRA_SNOOZE_REMAINING, snoozeRemaining)
            putExtra(TahajjudAlarmReceiver.EXTRA_SNOOZE_TOTAL, snoozeTotal)
            putExtra(TahajjudAlarmReceiver.EXTRA_VOLUME, volume)
            putExtra(TahajjudAlarmReceiver.EXTRA_TRIGGER_MILLIS, triggerAtMillis)
        }
        scheduleExactOrAllowIdle(context, REQUEST_CODE_SNOOZE, triggerAtMillis, intent)
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        listOf(REQUEST_CODE_MAIN, REQUEST_CODE_SNOOZE).forEach { code ->
            val intent = buildTriggerIntent(context)
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SCHEDULED_MILLIS)
            .remove(KEY_SCHEDULED_SNOOZE)
            .remove(KEY_SCHEDULED_VOLUME)
            .apply()
    }

    private fun scheduleExactOrAllowIdle(
        context: Context,
        requestCode: Int,
        triggerAtMillis: Long,
        intent: Intent
    ) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent),
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
        }
    }
}
