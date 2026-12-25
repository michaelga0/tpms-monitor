package io.github.michaelga0.tpms

import android.app.Application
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

    fun updatePressureAlert() {
        alertHandler.removeCallbacks(expireAlert)
        if (!monitoring || !pressureAlerts.enabled) return
        val expiresAt = model.pressureAlertExpiresAt(SystemClock.elapsedRealtime())
        pressureAlerts.update(expiresAt != null)
        if (expiresAt != null) alertHandler.postDelayed(expireAlert, expiresAt - SystemClock.elapsedRealtime())
    }

    fun stopPressureAlert() {
        alertHandler.removeCallbacks(expireAlert)
        pressureAlerts.stop()
    }
}
