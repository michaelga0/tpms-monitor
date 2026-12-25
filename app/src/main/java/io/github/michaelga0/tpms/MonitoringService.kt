package io.github.michaelga0.tpms

import android.Manifest
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.SystemClock
import android.util.Log

internal class MonitoringService : Service() {
    private val app get() = application as TpmsApplication
    private val scanner by lazy { BleScanner(this, ::onReading, ::onScanError) }
    private val bluetoothState = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED || !app.monitoring) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_ON -> restartScanner()
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF ->
                    onScanError(BleScanner.Error.BLUETOOTH_OFF)
            }
        }
    }

    private val screenWake = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_ON && app.monitoring && app.scanError == BleScanner.Error.FAILED) {
                Log.i("TPMS", "Retrying failed Bluetooth scan after screen wake")
                restartScanner()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        registerReceiver(bluetoothState, filter, Context.RECEIVER_EXPORTED)
        registerReceiver(screenWake, IntentFilter(Intent.ACTION_SCREEN_ON), Context.RECEIVER_NOT_EXPORTED)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (app.monitoring) {
            if (intent?.action == ACTION_REFRESH_SCAN) {
                app.updatePressureAlert()
                restartScanner()
            }
            return START_STICKY
        }
        if (!hasPermissions(this)) {
            onScanError(BleScanner.Error.ACCESS_DENIED)
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_REFRESH_SCAN && !hasBackgroundLocation(this)) {
            Log.i("TPMS", "Monitoring cannot start in the background without all-time location permission")
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            startForeground(
                NOTIFICATION_ID,
                notification(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE or ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
            app.monitoring = true
            startScanner()
        } catch (error: SecurityException) {
            Log.w("TPMS", "Could not start background monitoring", error)
            onScanError(BleScanner.Error.ACCESS_DENIED)
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(bluetoothState)
        unregisterReceiver(screenWake)
        Log.i("TPMS", "Monitoring service destroyed; scan error=${app.scanError}")
        scanner.stop()
        app.stopPressureAlert()
        app.monitoring = false
        super.onDestroy()
    }

    private fun startScanner() {
        app.scanError = null
        scanner.start()
    }

    private fun restartScanner() {
        app.scanError = null
        scanner.restart()
    }

    private fun onReading(reading: Reading) {
        if (!app.model.receive(reading)) return
        val settings = app.model.settings(reading.sensorId) ?: return
        app.updatePressureAlert()
        if (app.alertsEnabled) app.batteryAlerts.onReading(reading, settings)
    }

    private fun onScanError(error: BleScanner.Error) {
        app.scanError = error
        scanner.stop()
        when (error) {
            BleScanner.Error.BLUETOOTH_OFF, BleScanner.Error.UNAVAILABLE -> {
                app.model.markReadingsStale(SystemClock.elapsedRealtime())
                app.stopPressureAlert()
            }
            BleScanner.Error.FAILED -> Log.w("TPMS", "Scan failed; keeping monitoring service alive for recovery")
            BleScanner.Error.ACCESS_DENIED -> {
                Log.w("TPMS", "Stopping monitoring service because Bluetooth or location access was denied")
                stopSelf()
            }
        }
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Background monitoring", NotificationManager.IMPORTANCE_LOW),
        )
        val openDashboard = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Monitoring tires")
            .setContentIntent(openDashboard)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "monitoring"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_REFRESH_SCAN = "io.github.michaelga0.tpms.REFRESH_SCAN"
        val permissions = arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )

        fun hasPermissions(context: Context): Boolean =
            permissions.all { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

        fun hasBackgroundLocation(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

        fun start(context: Context, refreshScan: Boolean = false) {
            val app = context.applicationContext as TpmsApplication
            if ((app.monitoring && !refreshScan) || !hasPermissions(context)) return
            if (!refreshScan && !hasBackgroundLocation(context)) {
                Log.i("TPMS", "Skipping monitoring at boot without all-time location permission")
                return
            }
            try {
                val intent = Intent(context, MonitoringService::class.java)
                if (refreshScan) intent.action = ACTION_REFRESH_SCAN
                context.startForegroundService(intent)
            } catch (error: ForegroundServiceStartNotAllowedException) {
                Log.w("TPMS", "Android blocked the monitoring service start", error)
                app.scanError = BleScanner.Error.FAILED
            } catch (error: SecurityException) {
                Log.w("TPMS", "Could not start the monitoring service", error)
                app.scanError = BleScanner.Error.ACCESS_DENIED
            }
        }
    }
}
