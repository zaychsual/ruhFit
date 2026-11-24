package com.ruhraga.tracker.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ruhraga.tracker.MainActivity

object PrayerAlarmScheduler {

    private const val REQUEST_CODE_NEXT_PRAYER = 1000
    private val LEGACY_REQUEST_CODES = listOf(1001, 1002, 1003, 1004, 1005)
    private const val PREFS_NAME = "ruh_raga_prefs"
    private const val KEY_NEXT_ID = "scheduled_next_prayer_id"
    private const val KEY_NEXT_MILLIS = "scheduled_next_prayer_millis"
    private const val KEY_NEXT_ADHAN = "scheduled_next_prayer_adhan"

    fun scheduleDailyPrayers(context: Context, useAdhanSound: Boolean) {
        scheduleNextPrayer(context = context, useAdhanSound = useAdhanSound, force = false)
    }

    fun scheduleNextPrayer(
        context: Context,
        useAdhanSound: Boolean,
        force: Boolean = false
    ) {
        PrayerNotificationHelper.ensureChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val next = PrayerAlarmPolicy.computeNextPrayerTarget()

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedId = prefs.getString(KEY_NEXT_ID, null)
        val savedMillis = prefs.getLong(KEY_NEXT_MILLIS, -1L)
        val savedAdhan = prefs.getBoolean(KEY_NEXT_ADHAN, false)

        val existingPending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEXT_PRAYER,
            Intent(context, PrayerAlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )

        if (!force &&
            existingPending != null &&
            savedId == next.id &&
            savedMillis == next.triggerAtMillis &&
            savedAdhan == useAdhanSound
        ) {
            return
        }

        cancelAll(context)

        val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
            putExtra(PrayerAlarmReceiver.EXTRA_PRAYER_ID, next.id)
            putExtra(PrayerAlarmReceiver.EXTRA_PRAYER_NAME, next.name)
            putExtra(PrayerAlarmReceiver.EXTRA_PRAYER_TIME, next.timeFormatted)
            putExtra(PrayerAlarmReceiver.EXTRA_USE_ADHAN, useAdhanSound)
            putExtra(PrayerAlarmReceiver.EXTRA_TRIGGER_MILLIS, next.triggerAtMillis)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_NEXT_PRAYER,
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
                REQUEST_CODE_NEXT_PRAYER,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            alarmManager.setAlarmClock(
                AlarmManager.AlarmClockInfo(next.triggerAtMillis, showIntent),
                pendingIntent
            )
        } else {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                next.triggerAtMillis,
                pendingIntent
            )
        }

        prefs.edit()
            .putString(KEY_NEXT_ID, next.id)
            .putLong(KEY_NEXT_MILLIS, next.triggerAtMillis)
            .putBoolean(KEY_NEXT_ADHAN, useAdhanSound)
            .apply()
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        (listOf(REQUEST_CODE_NEXT_PRAYER) + LEGACY_REQUEST_CODES).forEach { requestCode ->
            val intent = Intent(context, PrayerAlarmReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_NEXT_ID)
            .remove(KEY_NEXT_MILLIS)
            .remove(KEY_NEXT_ADHAN)
            .apply()
    }
}
