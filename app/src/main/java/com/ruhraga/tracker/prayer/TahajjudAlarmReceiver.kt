package com.ruhraga.tracker.prayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class TahajjudAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val hour = intent.getIntExtra(EXTRA_HOUR, 3)
        val minute = intent.getIntExtra(EXTRA_MINUTE, 30)
        val snoozeRemaining = intent.getIntExtra(EXTRA_SNOOZE_REMAINING, 0)
        val snoozeTotal = intent.getIntExtra(EXTRA_SNOOZE_TOTAL, snoozeRemaining)
        val volume = intent.getFloatExtra(EXTRA_VOLUME, 0.8f)
        val triggerMillis = intent.getLongExtra(EXTRA_TRIGGER_MILLIS, System.currentTimeMillis())

        when (intent.action) {
            ACTION_DISMISS -> {
                PrayerAudioForegroundService.stop(context)
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
                return
            }

            ACTION_SNOOZE -> {
                PrayerAudioForegroundService.stop(context)
                NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
                if (snoozeRemaining > 0) {
                    TahajjudAlarmScheduler.scheduleSnooze(
                        context = context,
                        hour = hour,
                        minute = minute,
                        snoozeRemaining = snoozeRemaining - 1,
                        snoozeTotal = snoozeTotal,
                        volume = volume
                    )
                }
                return
            }
        }

        val prefs = context.getSharedPreferences("ruh_raga_prefs", Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("tahajjud_alarm_enabled", false)
        if (!enabled) {
            TahajjudAlarmScheduler.cancelAll(context)
            return
        }

        val fireWindow = PrayerAlarmPolicy.evaluateFireWindow(triggerMillis)
        if (fireWindow == AlarmFireWindow.EARLY) {
            // Do not mark dedupKey on early misfire; reschedule to the proper target time.
            TahajjudAlarmScheduler.scheduleDaily(context, hour, minute, snoozeTotal, volume, force = true)
            return
        }

        if (fireWindow != AlarmFireWindow.EXPIRED) {
            val isSnoozeFire = snoozeRemaining < snoozeTotal
            val triggerDate = PrayerAlarmPolicy.triggerDateFromMillis(triggerMillis)
            val dedupKey = PrayerAlarmPolicy.buildDedupKey("tahajjud", triggerDate)
            val alreadyFired = !isSnoozeFire && prefs.getBoolean(dedupKey, false)

            if (!alreadyFired) {
                if (!isSnoozeFire) {
                    prefs.edit().putBoolean(dedupKey, true).apply()
                }

                if (fireWindow == AlarmFireWindow.ON_TIME) {
                    val serviceIntent = Intent(context, PrayerAudioForegroundService::class.java).apply {
                        action = PrayerAudioForegroundService.ACTION_PLAY_TAHAJJUD
                        putExtra(EXTRA_HOUR, hour)
                        putExtra(EXTRA_MINUTE, minute)
                        putExtra(EXTRA_SNOOZE_REMAINING, snoozeRemaining)
                        putExtra(EXTRA_SNOOZE_TOTAL, snoozeTotal)
                        putExtra(EXTRA_VOLUME, volume)
                        putExtra(PrayerAudioForegroundService.EXTRA_TRIGGER_MILLIS, triggerMillis)
                    }
                    try {
                        ContextCompat.startForegroundService(context, serviceIntent)
                    } catch (_: Exception) {
                        PrayerNotificationHelper.showTahajjudFallbackNotification(
                            context = context,
                            hour = hour,
                            minute = minute,
                            triggerMillis = triggerMillis
                        )
                    }
                } else {
                    PrayerNotificationHelper.showTahajjudFallbackNotification(
                        context = context,
                        hour = hour,
                        minute = minute,
                        triggerMillis = triggerMillis
                    )
                }
            }
        }

        // Schedule next day's alarm at the configured time
        TahajjudAlarmScheduler.scheduleDaily(context, hour, minute, snoozeTotal, volume, force = false)
    }

    companion object {
        const val NOTIFICATION_ID = 2025
        const val ACTION_TRIGGER = "com.ruhraga.tracker.ACTION_TAHAJJUD_TRIGGER"
        const val ACTION_SNOOZE = "com.ruhraga.tracker.ACTION_TAHAJJUD_SNOOZE"
        const val ACTION_DISMISS = "com.ruhraga.tracker.ACTION_TAHAJJUD_DISMISS"
        const val EXTRA_HOUR = "extra_hour"
        const val EXTRA_MINUTE = "extra_minute"
        const val EXTRA_SNOOZE_REMAINING = "extra_snooze_remaining"
        const val EXTRA_SNOOZE_TOTAL = "extra_snooze_total"
        const val EXTRA_VOLUME = "extra_volume"
        const val EXTRA_TRIGGER_MILLIS = "extra_trigger_millis"
    }
}
