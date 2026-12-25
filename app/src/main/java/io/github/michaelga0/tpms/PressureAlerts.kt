package io.github.michaelga0.tpms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log

internal class PressureAlerts(private val context: Context) {
    private val preferences = context.getSharedPreferences("pressure-alerts", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(NotificationManager::class.java)
    private var notificationPosted = false
    private var player: MediaPlayer? = null

    init {
        manager.deleteNotificationChannel("pressure-alerts")
    }

    val enabled: Boolean get() = preferences.getBoolean("enabled", false)

    fun setEnabled(enabled: Boolean) {
        preferences.edit().putBoolean("enabled", enabled).apply()
        if (enabled) {
            createChannelIfNeeded()
        } else {
            stop()
        }
    }

    fun update(hasOutOfRangePressure: Boolean) {
        if (!enabled) return
        if (!hasOutOfRangePressure) {
            if (notificationPosted) stop()
            return
        }
        if (notificationPosted) return
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ||
            !manager.areNotificationsEnabled()
        ) return
        createChannelIfNeeded()
        if (manager.getNotificationChannel(CHANNEL_ID).importance == NotificationManager.IMPORTANCE_NONE) return

        val openDashboard = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            manager.notify(NOTIFICATION_ID, Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle("Tire pressure out of range")
                .setContentText("Open TPMS Monitor")
                .setContentIntent(openDashboard)
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_ALARM)
                .build())
        } catch (error: SecurityException) {
            Log.w("TPMS", "Notification permission revoked while posting a pressure alert", error)
            return
        }
        notificationPosted = true
        startTone()
    }

    private fun startTone() {
        try {
            val tone = MediaPlayer.create(context, R.raw.pressure_alert, AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(), AudioManager.AUDIO_SESSION_ID_GENERATE)
            if (tone == null) {
                Log.w("TPMS", "Could not load the pressure alarm tone")
                return
            }
            player = tone
            tone.setOnErrorListener { failed, what, extra ->
                Log.w("TPMS", "Pressure alarm playback failed ($what, $extra)")
                if (player === failed) releaseTone()
                true
            }
            tone.isLooping = true
            tone.start()
        } catch (error: RuntimeException) {
            releaseTone()
            Log.w("TPMS", "Could not play the pressure alarm tone", error)
        }
    }

    fun stop() {
        notificationPosted = false
        releaseTone()
        manager.cancel(NOTIFICATION_ID)
    }

    private fun releaseTone() {
        player?.release()
        player = null
    }

    private fun createChannelIfNeeded() {
        if (manager.getNotificationChannel(CHANNEL_ID) == null) createChannel()
    }

    private fun createChannel() {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Tire pressure alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
            },
        )
    }

    private companion object {
        const val CHANNEL_ID = "pressure-alarm"
        const val NOTIFICATION_ID = 2
    }
}
