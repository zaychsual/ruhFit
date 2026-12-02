package com.ruhraga.tracker.prayer

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class PrayerAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val prayerId = intent.getStringExtra(EXTRA_PRAYER_ID) ?: return
        val prayerName = intent.getStringExtra(EXTRA_PRAYER_NAME) ?: "Shalat"
        val prayerTime = intent.getStringExtra(EXTRA_PRAYER_TIME) ?: ""
        val triggerMillis = intent.getLongExtra(EXTRA_TRIGGER_MILLIS, System.currentTimeMillis())

        val prefs = context.getSharedPreferences("ruh_raga_prefs", Context.MODE_PRIVATE)
        val reminderEnabled = prefs.getBoolean("reminder_enabled", true)
        val useAdhan = prefs.getBoolean(
            "adhan_sound_enabled",
            intent.getBooleanExtra(EXTRA_USE_ADHAN, false)
        )

        if (!reminderEnabled) {
            PrayerAlarmScheduler.cancelAll(context)
            return
        }

        val fireWindow = PrayerAlarmPolicy.evaluateFireWindow(triggerMillis)
        if (fireWindow == AlarmFireWindow.EARLY) {
            // Reject early OEM misfire without marking dedupKey; reschedule properly.
            PrayerAlarmScheduler.scheduleAllUpcomingPrayers(
                context = context,
                useAdhanSound = useAdhan,
                force = true
            )
            return
        }

        if (fireWindow != AlarmFireWindow.EXPIRED) {
            val triggerDate = PrayerAlarmPolicy.triggerDateFromMillis(triggerMillis)
            val dedupKey = PrayerAlarmPolicy.buildDedupKey(prayerId, triggerDate)
            val alreadyFired = prefs.getBoolean(dedupKey, false)

            if (!alreadyFired) {
                prefs.edit().putBoolean(dedupKey, true).apply()

                if (fireWindow == AlarmFireWindow.ON_TIME && useAdhan) {
                    val serviceIntent = Intent(context, PrayerAudioForegroundService::class.java).apply {
                        action = PrayerAudioForegroundService.ACTION_PLAY_PRAYER_ADHAN
                        putExtra(EXTRA_PRAYER_ID, prayerId)
                        putExtra(EXTRA_PRAYER_NAME, prayerName)
                        putExtra(EXTRA_PRAYER_TIME, prayerTime)
                        putExtra(PrayerAudioForegroundService.EXTRA_TRIGGER_MILLIS, triggerMillis)
                    }
                    try {
                        ContextCompat.startForegroundService(context, serviceIntent)
                    } catch (_: Exception) {
                        PrayerNotificationHelper.showPrayerNotification(
                            context = context,
                            prayerId = prayerId,
                            prayerName = prayerName,
                            prayerTime = prayerTime,
                            useAdhanSound = false,
                            triggerMillis = triggerMillis
                        )
                    }
                } else {
                    PrayerNotificationHelper.showPrayerNotification(
                        context = context,
                        prayerId = prayerId,
                        prayerName = prayerName,
                        prayerTime = prayerTime,
                        useAdhanSound = false,
                        triggerMillis = triggerMillis
                    )
                }
            }
        }

        PrayerAlarmScheduler.scheduleAllUpcomingPrayers(
            context = context,
            useAdhanSound = useAdhan,
            force = false
        )
    }

    companion object {
        const val EXTRA_PRAYER_ID = "extra_prayer_id"
        const val EXTRA_PRAYER_NAME = "extra_prayer_name"
        const val EXTRA_PRAYER_TIME = "extra_prayer_time"
        const val EXTRA_USE_ADHAN = "extra_use_adhan"
        const val EXTRA_TRIGGER_MILLIS = "extra_trigger_millis"
    }
}
