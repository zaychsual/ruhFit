package com.ruhraga.tracker.prayer

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ruhraga.tracker.MainActivity

object PrayerAlarmScheduler {

    private const val LEGACY_REQUEST_CODE_SINGLE = 1000
    private val PRAYER_REQUEST_CODES = mapOf(
        "subuh" to 1001,
        "dzuhur" to 1002,
        "ashar" to 1003,
        "maghrib" to 1004,
        "isya" to 1005
    )

    private const val PREFS_NAME = "ruh_raga_prefs"
    private const val KEY_NEXT_ID = "scheduled_next_prayer_id"
    private const val KEY_NEXT_MILLIS = "scheduled_next_prayer_millis"
    private const val KEY_NEXT_ADHAN = "scheduled_next_prayer_adhan"
    private const val KEY_PREFIX_MILLIS = "scheduled_prayer_millis_"
    private const val KEY_PREFIX_ADHAN = "scheduled_prayer_adhan_"

    fun scheduleDailyPrayers(context: Context, useAdhanSound: Boolean) {
        scheduleAllUpcomingPrayers(context = context, useAdhanSound = useAdhanSound, force = false)
    }

    fun scheduleNextPrayer(
        context: Context,
        useAdhanSound: Boolean,
        force: Boolean = false
    ) {
        scheduleAllUpcomingPrayers(context = context, useAdhanSound = useAdhanSound, force = force)
    }

    fun scheduleAllUpcomingPrayers(
        context: Context,
        useAdhanSound: Boolean,
        force: Boolean = false
    ) {
        PrayerNotificationHelper.ensureChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelLegacySingleAlarm(context, alarmManager)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        val targets = PrayerAlarmPolicy.computeUpcomingDailyPrayers()
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        targets.forEach { target ->
            val requestCode = PRAYER_REQUEST_CODES[target.id] ?: return@forEach
            val millisKey = "$KEY_PREFIX_MILLIS${target.id}"
            val adhanKey = "$KEY_PREFIX_ADHAN${target.id}"

            val existingPending = PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(context, PrayerAlarmReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )

            val savedMillis = prefs.getLong(millisKey, -1L)
            val savedAdhan = prefs.getBoolean(adhanKey, false)

            if (!force &&
                existingPending != null &&
                savedMillis == target.triggerAtMillis &&
                savedAdhan == useAdhanSound
            ) {
                return@forEach
            }

            if (existingPending != null) {
                alarmManager.cancel(existingPending)
                existingPending.cancel()
            }

            val intent = Intent(context, PrayerAlarmReceiver::class.java).apply {
                putExtra(PrayerAlarmReceiver.EXTRA_PRAYER_ID, target.id)
                putExtra(PrayerAlarmReceiver.EXTRA_PRAYER_NAME, target.name)
                putExtra(PrayerAlarmReceiver.EXTRA_PRAYER_TIME, target.timeFormatted)
                putExtra(PrayerAlarmReceiver.EXTRA_USE_ADHAN, useAdhanSound)
                putExtra(PrayerAlarmReceiver.EXTRA_TRIGGER_MILLIS, target.triggerAtMillis)
            }

            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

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
                    AlarmManager.AlarmClockInfo(target.triggerAtMillis, showIntent),
                    pendingIntent
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    target.triggerAtMillis,
                    pendingIntent
                )
            }

            editor.putLong(millisKey, target.triggerAtMillis)
            editor.putBoolean(adhanKey, useAdhanSound)
        }

        editor.apply()
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        cancelLegacySingleAlarm(context, alarmManager)

        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        PRAYER_REQUEST_CODES.forEach { (id, requestCode) ->
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(context, PrayerAlarmReceiver::class.java),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
            editor.remove("$KEY_PREFIX_MILLIS$id")
            editor.remove("$KEY_PREFIX_ADHAN$id")
        }
        editor
            .remove(KEY_NEXT_ID)
            .remove(KEY_NEXT_MILLIS)
            .remove(KEY_NEXT_ADHAN)
            .apply()
    }

    private fun cancelLegacySingleAlarm(context: Context, alarmManager: AlarmManager) {
        val legacyPending = PendingIntent.getBroadcast(
            context,
            LEGACY_REQUEST_CODE_SINGLE,
            Intent(context, PrayerAlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (legacyPending != null) {
            alarmManager.cancel(legacyPending)
            legacyPending.cancel()
        }
    }
}
