package com.ruhraga.tracker.prayer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ruhraga.tracker.MainActivity

object PrayerNotificationHelper {

    const val CHANNEL_REMINDER = "prayer_reminder_channel"
    const val CHANNEL_ADHAN_FG = "prayer_adhan_fg_v3"
    const val CHANNEL_TAHAJJUD_FG = "tahajjud_alarm_fg_v2"

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val reminderChannel = NotificationChannel(
            CHANNEL_REMINDER,
            "Pengingat Waktu Shalat",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi saat masuk waktu shalat fardhu"
            enableVibration(true)
        }

        // Foreground service plays audio via MediaPlayer; channel sound must be null to avoid clash.
        val adhanChannel = NotificationChannel(
            CHANNEL_ADHAN_FG,
            "Adzan & Alarm Shalat",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifikasi adzan dengan layanan audio foreground"
            setSound(null, null)
            enableVibration(true)
        }

        val tahajjudChannel = NotificationChannel(
            CHANNEL_TAHAJJUD_FG,
            "Alarm Shalat Malam (Tahajjud)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alarm pengingat bangun shalat malam"
            setSound(null, null)
            enableVibration(true)
        }

        manager.createNotificationChannel(reminderChannel)
        manager.createNotificationChannel(adhanChannel)
        manager.createNotificationChannel(tahajjudChannel)
    }

    fun showPrayerNotification(
        context: Context,
        prayerId: String,
        prayerName: String,
        prayerTime: String,
        useAdhanSound: Boolean,
        triggerMillis: Long = System.currentTimeMillis()
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        ensureChannels(context)

        val channelId = if (useAdhanSound) CHANNEL_ADHAN_FG else CHANNEL_REMINDER
        val notification = buildPrayerNotification(
            context = context,
            channelId = channelId,
            prayerId = prayerId,
            prayerName = prayerName,
            prayerTime = prayerTime,
            triggerMillis = triggerMillis,
            stopIntent = null
        )

        NotificationManagerCompat.from(context).notify(prayerId.hashCode(), notification)
    }

    fun buildPrayerNotification(
        context: Context,
        channelId: String,
        prayerId: String,
        prayerName: String,
        prayerTime: String,
        triggerMillis: Long,
        stopIntent: PendingIntent?
    ): Notification {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            prayerId.hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val effectiveWhen = if (triggerMillis > 0L) triggerMillis else System.currentTimeMillis()
        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Waktu Shalat $prayerName ($prayerTime)")
            .setContentText("Mari tunaikan shalat $prayerName tepat waktu. Ruh Fit terjaga.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(effectiveWhen)
            .setShowWhen(true)
            .setAutoCancel(stopIntent == null)
            .setOngoing(stopIntent != null)
            .setContentIntent(contentPendingIntent)

        if (stopIntent != null) {
            builder.addAction(0, "Matikan", stopIntent)
        }

        return builder.build()
    }
}
