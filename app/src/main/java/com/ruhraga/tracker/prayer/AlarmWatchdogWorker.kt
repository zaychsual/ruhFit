package com.ruhraga.tracker.prayer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class AlarmWatchdogWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = applicationContext.getSharedPreferences("ruh_raga_prefs", Context.MODE_PRIVATE)
        val reminderEnabled = prefs.getBoolean("reminder_enabled", true)
        val adhanSoundEnabled = prefs.getBoolean("adhan_sound_enabled", false)

        if (reminderEnabled) {
            PrayerAlarmScheduler.scheduleNextPrayer(
                context = applicationContext,
                useAdhanSound = adhanSoundEnabled,
                force = false
            )
        }

        val tahajjudEnabled = prefs.getBoolean("tahajjud_alarm_enabled", false)
        if (tahajjudEnabled) {
            val hour = prefs.getInt("tahajjud_alarm_hour", 3)
            val minute = prefs.getInt("tahajjud_alarm_minute", 30)
            val snoozeCount = prefs.getInt("tahajjud_snooze_count", 3)
            val volume = prefs.getFloat("tahajjud_alarm_volume", 0.8f)
            TahajjudAlarmScheduler.scheduleDaily(
                context = applicationContext,
                hour = hour,
                minute = minute,
                snoozeCount = snoozeCount,
                volume = volume
            )
        }

        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "ruh_raga_alarm_watchdog"

        fun enqueue(context: Context) {
            val request = PeriodicWorkRequestBuilder<AlarmWatchdogWorker>(
                12,
                TimeUnit.HOURS
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
