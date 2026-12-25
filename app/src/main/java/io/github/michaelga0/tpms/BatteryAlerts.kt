package io.github.michaelga0.tpms

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log

internal val Reading.hasLowBattery: Boolean get() = batteryVolts <= 2.60

internal class BatteryAlerts(private val context: Context) {
    private val notified = context.getSharedPreferences("battery-alerts", Context.MODE_PRIVATE)
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun onReading(reading: Reading, settings: SensorSettings) {
        val sensorId = reading.sensorId
        if (!reading.hasLowBattery) {
            clear(sensorId)
            return
        }
        if (notified.contains(sensorId) ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ||
            !manager.areNotificationsEnabled()
        ) return

        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Sensor battery alerts", NotificationManager.IMPORTANCE_DEFAULT),
            )
        }
        if (manager.getNotificationChannel(CHANNEL_ID).importance == NotificationManager.IMPORTANCE_NONE) return

        val openDashboard = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            manager.notify(sensorId, NOTIFICATION_ID, Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_bell)
                .setContentTitle("Low tire sensor battery")
                .setContentText("%s: %.2f V".format(settings.label, reading.batteryVolts))
                .setContentIntent(openDashboard)
                .setAutoCancel(true)
                .build())
        } catch (error: SecurityException) {
            Log.w("TPMS", "Notification permission revoked while posting a battery alert", error)
            return
        }
        notified.edit().putBoolean(sensorId, true).apply()
    }

    fun clear(sensorId: String) {
        if (!notified.contains(sensorId)) return
        manager.cancel(sensorId, NOTIFICATION_ID)
        notified.edit().remove(sensorId).apply()
    }

    fun clearAll() {
        for (sensorId in notified.all.keys) manager.cancel(sensorId, NOTIFICATION_ID)
        notified.edit().clear().apply()
    }

    private companion object {
        const val CHANNEL_ID = "sensor-battery"
        const val NOTIFICATION_ID = 3
    }
}
