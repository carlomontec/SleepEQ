package com.carlomontec.sleepeq.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.carlomontec.sleepeq.MainActivity
import com.carlomontec.sleepeq.R
import com.carlomontec.sleepeq.audio.MicAudioEngine
import com.carlomontec.sleepeq.data.SleepEqPreferences
import com.carlomontec.sleepeq.scrobble.ScrobbleTracker
import com.carlomontec.sleepeq.sync.FadeSyncBus
import com.carlomontec.sleepeq.sync.FadeSyncReceiver

/**
 * Foreground service that keeps the microphone visualizer (and future Last.fm scrobbler)
 * alive against aggressive Xiaomi HyperOS/MIUI background killing.
 */
class KeepAliveService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private val fadeSyncReceiver = FadeSyncReceiver()
    private var receiverRegistered = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "SleepEQ::VisualizerLock").apply {
            setReferenceCounted(false)
        }
        registerFadeReceiver()
    }

    private fun registerFadeReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(FadeSyncBus.ACTION_FADE_PROGRESS)
        ContextCompat.registerReceiver(
            this,
            fadeSyncReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            MicAudioEngine.stop()
            ScrobbleTracker.stop()
            releaseWakeLock()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        wakeLock?.acquire(10 * 60 * 60 * 1000L) // up to 10h overnight
        val savedInput = SleepEqPreferences(this).load().audioInputId
        MicAudioEngine.start(this, savedInput)
        ScrobbleTracker.start(this)
        return START_STICKY
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(fadeSyncReceiver) }
            receiverRegistered = false
        }
        MicAudioEngine.stop()
        ScrobbleTracker.stop()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, KeepAliveService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_eq)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(getString(R.string.notif_text))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "sleepeq_keepalive"
        const val NOTIFICATION_ID = 4201
        const val ACTION_START = "com.carlomontec.sleepeq.START"
        const val ACTION_STOP = "com.carlomontec.sleepeq.STOP"

        fun start(context: Context) {
            val intent = Intent(context, KeepAliveService::class.java).apply { action = ACTION_START }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, KeepAliveService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}
