package io.github.michaelga0.tpms

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

internal class TpmsApplication : Application() {
    val store by lazy { SensorStore(this) }
    val model by lazy { MonitorModel(store.load()) }
    val pressureAlerts by lazy { PressureAlerts(this) }
    val batteryAlerts by lazy { BatteryAlerts(this) }
    var monitoring = false
    var scanError: BleScanner.Error? = null
    private val alertHandler = Handler(Looper.getMainLooper())
    private val expireAlert = Runnable { updatePressureAlert() }
    // Keep the original preference file and key so app updates preserve the bell setting.
    private val alertPreferences by lazy { getSharedPreferences("pressure-alerts", Context.MODE_PRIVATE) }

    var alertsEnabled: Boolean
        get() = alertPreferences.getBoolean("enabled", false)
        set(enabled) {
            alertPreferences.edit().putBoolean("enabled", enabled).apply()
            if (enabled) {
                pressureAlerts.createChannelIfNeeded()
                updatePressureAlert()
            } else {
                stopPressureAlert()
                batteryAlerts.clearAll()
            }
        }

    fun updatePressureAlert() {
        alertHandler.removeCallbacks(expireAlert)
        if (!monitoring || !alertsEnabled) return
        val expiresAt = model.pressureAlertExpiresAt(SystemClock.elapsedRealtime())
        pressureAlerts.update(expiresAt != null)
        if (expiresAt != null) alertHandler.postDelayed(expireAlert, expiresAt - SystemClock.elapsedRealtime())
    }

    fun stopPressureAlert() {
        alertHandler.removeCallbacks(expireAlert)
        pressureAlerts.stop()
    }
}
