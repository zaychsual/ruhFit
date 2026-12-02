package com.ruhraga.tracker.prayer

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.ruhraga.tracker.MainActivity
import com.ruhraga.tracker.R

class PrayerAudioForegroundService : Service() {

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoStopRunnable: Runnable? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        PrayerNotificationHelper.ensureChannels(this)

        if (intent?.action == ACTION_STOP_AUDIO) {
            stopPlaybackAndService()
            return START_NOT_STICKY
        }

        val triggerMillis = intent?.getLongExtra(EXTRA_TRIGGER_MILLIS, System.currentTimeMillis())
            ?: System.currentTimeMillis()

        when (intent?.action) {
            ACTION_PLAY_TAHAJJUD -> {
                val hour = intent.getIntExtra(TahajjudAlarmReceiver.EXTRA_HOUR, 3)
                val minute = intent.getIntExtra(TahajjudAlarmReceiver.EXTRA_MINUTE, 30)
                val snoozeRemaining = intent.getIntExtra(TahajjudAlarmReceiver.EXTRA_SNOOZE_REMAINING, 0)
                val snoozeTotal = intent.getIntExtra(TahajjudAlarmReceiver.EXTRA_SNOOZE_TOTAL, snoozeRemaining)
                val volume = intent.getFloatExtra(TahajjudAlarmReceiver.EXTRA_VOLUME, 0.8f)

                val notification = buildTahajjudForegroundNotification(
                    hour = hour,
                    minute = minute,
                    snoozeRemaining = snoozeRemaining,
                    snoozeTotal = snoozeTotal,
                    volume = volume,
                    triggerMillis = triggerMillis
                )
                promoteToForeground(TahajjudAlarmReceiver.NOTIFICATION_ID, notification)
                startAudioPlayback(
                    rawResId = R.raw.electric_eel,
                    volume = volume,
                    looping = true,
                    maxDurationMs = TAHAJJUD_MAX_PLAY_MS,
                    onFallbackNotification = {
                        PrayerNotificationHelper.showTahajjudFallbackNotification(
                            context = this,
                            hour = hour,
                            minute = minute,
                            triggerMillis = triggerMillis
                        )
                    }
                )
            }

            ACTION_PLAY_PRAYER_ADHAN -> {
                val prayerId = intent.getStringExtra(PrayerAlarmReceiver.EXTRA_PRAYER_ID) ?: "prayer"
                val prayerName = intent.getStringExtra(PrayerAlarmReceiver.EXTRA_PRAYER_NAME) ?: "Shalat"
                val prayerTime = intent.getStringExtra(PrayerAlarmReceiver.EXTRA_PRAYER_TIME) ?: ""

                val stopPendingIntent = PendingIntent.getService(
                    this,
                    REQUEST_CODE_STOP_ADHAN,
                    Intent(this, PrayerAudioForegroundService::class.java).apply {
                        action = ACTION_STOP_AUDIO
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val notification = PrayerNotificationHelper.buildPrayerNotification(
                    context = this,
                    channelId = PrayerNotificationHelper.CHANNEL_ADHAN_FG,
                    prayerId = prayerId,
                    prayerName = prayerName,
                    prayerTime = prayerTime,
                    triggerMillis = triggerMillis,
                    stopIntent = stopPendingIntent
                )
                promoteToForeground(ADHAN_NOTIFICATION_ID, notification)
                startAudioPlayback(
                    rawResId = R.raw.azan,
                    volume = 1.0f,
                    looping = false,
                    maxDurationMs = WAKELOCK_TIMEOUT_MS,
                    onFallbackNotification = {
                        PrayerNotificationHelper.showPrayerNotification(
                            context = this,
                            prayerId = prayerId,
                            prayerName = prayerName,
                            prayerTime = prayerTime,
                            useAdhanSound = false,
                            triggerMillis = triggerMillis
                        )
                    }
                )
            }

            else -> {
                val fallbackNotification = PrayerNotificationHelper.buildPrayerNotification(
                    context = this,
                    channelId = PrayerNotificationHelper.CHANNEL_ADHAN_FG,
                    prayerId = "fallback",
                    prayerName = "Shalat",
                    prayerTime = "",
                    triggerMillis = triggerMillis,
                    stopIntent = null
                )
                promoteToForeground(ADHAN_NOTIFICATION_ID, fallbackNotification)
                stopPlaybackAndService()
            }
        }

        return START_NOT_STICKY
    }

    private fun promoteToForeground(notificationId: Int, notification: android.app.Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(notificationId, notification)
        }
    }

    private fun startAudioPlayback(
        rawResId: Int,
        volume: Float,
        looping: Boolean,
        maxDurationMs: Long,
        onFallbackNotification: (() -> Unit)? = null
    ) {
        releaseAudioResources()
        acquireWakeLock()
        requestAlarmAudioFocus()

        val clampedVolume = volume.coerceIn(0f, 1f)
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                val afd = resources.openRawResourceFd(rawResId)
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                isLooping = looping
                setVolume(clampedVolume, clampedVolume)
                setOnCompletionListener {
                    stopPlaybackAndService()
                }
                setOnErrorListener { _, _, _ ->
                    onFallbackNotification?.invoke()
                    stopPlaybackAndService()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = player

            if (looping && maxDurationMs > 0L) {
                val stopTask = Runnable {
                    onFallbackNotification?.invoke()
                    stopPlaybackAndService()
                }
                autoStopRunnable = stopTask
                mainHandler.postDelayed(stopTask, maxDurationMs)
            }
        } catch (_: Exception) {
            onFallbackNotification?.invoke()
            stopPlaybackAndService()
        }
    }

    private fun acquireWakeLock() {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val lock = wakeLock ?: powerManager.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "RuhRaga:PrayerAudioWakeLock"
        ).apply {
            setReferenceCounted(false)
        }
        wakeLock = lock
        if (!lock.isHeld) {
            lock.acquire(WAKELOCK_TIMEOUT_MS)
        }
    }

    private fun requestAlarmAudioFocus() {
        val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setAcceptsDelayedFocusGain(false)
            .build()
        audioFocusRequest = request
        audioManager.requestAudioFocus(request)
    }

    private fun releaseAudioResources() {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null

        try {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        } catch (_: Exception) {
        } finally {
            mediaPlayer = null
        }

        audioFocusRequest?.let { request ->
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            runCatching { audioManager.abandonAudioFocusRequest(request) }
            audioFocusRequest = null
        }

        wakeLock?.let { lock ->
            if (lock.isHeld) {
                runCatching { lock.release() }
            }
            wakeLock = null
        }
    }

    private fun stopPlaybackAndService() {
        releaseAudioResources()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseAudioResources()
        super.onDestroy()
    }

    private fun buildTahajjudForegroundNotification(
        hour: Int,
        minute: Int,
        snoozeRemaining: Int,
        snoozeTotal: Int,
        volume: Float,
        triggerMillis: Long
    ): android.app.Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            2100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = PendingIntent.getBroadcast(
            this,
            2101,
            Intent(this, TahajjudAlarmReceiver::class.java).apply {
                action = TahajjudAlarmReceiver.ACTION_DISMISS
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val timeFormatted = "%02d:%02d".format(hour, minute)
        val effectiveWhen = PrayerAlarmPolicy.clampNotificationWhen(triggerMillis)
        val builder = NotificationCompat.Builder(this, PrayerNotificationHelper.CHANNEL_TAHAJJUD_FG)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Waktunya Shalat Malam ($timeFormatted)")
            .setContentText("Bangun untuk Tahajjud & bermunajat kepada Allah.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(effectiveWhen)
            .setShowWhen(true)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Matikan", dismissIntent)

        if (snoozeRemaining > 0) {
            val snoozeIntent = PendingIntent.getBroadcast(
                this,
                2102,
                Intent(this, TahajjudAlarmReceiver::class.java).apply {
                    action = TahajjudAlarmReceiver.ACTION_SNOOZE
                    putExtra(TahajjudAlarmReceiver.EXTRA_HOUR, hour)
                    putExtra(TahajjudAlarmReceiver.EXTRA_MINUTE, minute)
                    putExtra(TahajjudAlarmReceiver.EXTRA_SNOOZE_REMAINING, snoozeRemaining)
                    putExtra(TahajjudAlarmReceiver.EXTRA_SNOOZE_TOTAL, snoozeTotal)
                    putExtra(TahajjudAlarmReceiver.EXTRA_VOLUME, volume)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Snooze 5 mnt ($snoozeRemaining)", snoozeIntent)
        }

        return builder.build()
    }

    companion object {
        const val ACTION_PLAY_PRAYER_ADHAN = "com.ruhraga.tracker.ACTION_PLAY_PRAYER_ADHAN"
        const val ACTION_PLAY_TAHAJJUD = "com.ruhraga.tracker.ACTION_PLAY_TAHAJJUD"
        const val ACTION_STOP_AUDIO = "com.ruhraga.tracker.ACTION_STOP_AUDIO"
        const val EXTRA_TRIGGER_MILLIS = "extra_trigger_millis"
        private const val ADHAN_NOTIFICATION_ID = 2024
        private const val REQUEST_CODE_STOP_ADHAN = 2105
        private const val TAHAJJUD_MAX_PLAY_MS = 60 * 1000L
        private const val WAKELOCK_TIMEOUT_MS = 3 * 60 * 1000L

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, PrayerAudioForegroundService::class.java))
            }
        }
    }
}
