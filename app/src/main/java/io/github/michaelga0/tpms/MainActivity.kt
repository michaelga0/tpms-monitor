package io.github.michaelga0.tpms

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val app get() = application as TpmsApplication
    private var foreground = false
    private lateinit var dashboard: DashboardView

    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dashboard = DashboardView(this, ::onScanAction, ::setAlerts, ::editSensor)
        setContentView(dashboard)
        render()
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        startMonitoring()
        handler.post(refresh)
    }

    override fun onStop() {
        foreground = false
        handler.removeCallbacks(refresh)
        super.onStop()
    }

    private fun onScanAction() {
        if (!MonitoringService.hasPermissions(this)) {
            requestPermissions(MonitoringService.permissions, SCAN_PERMISSIONS_REQUEST)
        } else if (app.monitoring && !MonitoringService.hasBackgroundLocation(this)) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        } else {
            startMonitoring()
        }
    }

    private fun startMonitoring() {
        if (foreground) MonitoringService.start(this, refreshScan = true)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SCAN_PERMISSIONS_REQUEST) startMonitoring()
        if (requestCode == ALERT_PERMISSION_REQUEST) {
            val granted = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            updateAlertsEnabled(granted)
            if (!granted) {
                Toast.makeText(this, "Allow notifications in Android settings to turn on alerts", Toast.LENGTH_LONG).show()
            }
            render()
        }
    }

    private fun setAlerts(enabled: Boolean) {
        if (enabled && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            dashboard.showAlertsEnabled(false)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), ALERT_PERMISSION_REQUEST)
            return
        }
        updateAlertsEnabled(enabled)
        render()
    }

    private fun updateAlertsEnabled(enabled: Boolean) {
        app.pressureAlerts.setEnabled(enabled)
        if (!enabled) app.batteryAlerts.clearAll()
        app.updatePressureAlert()
    }

    private fun render() {
        dashboard.showAlertsEnabled(app.pressureAlerts.enabled &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
        dashboard.render(
            app.model.screen(SystemClock.elapsedRealtime()),
            app.scanError,
            app.monitoring,
            MonitoringService.hasPermissions(this),
            MonitoringService.hasBackgroundLocation(this),
        )
    }

    private fun editSensor(sensorId: String) {
        showSensorEditor(this, sensorId, app.model.settings(sensorId), save = { settings ->
            app.store.save(sensorId, settings)
            app.model.save(sensorId, settings)
            app.updatePressureAlert()
            render()
        }, remove = {
            app.store.remove(sensorId)
            app.model.remove(sensorId)
            app.batteryAlerts.clear(sensorId)
            app.updatePressureAlert()
            render()
        })
    }

    private companion object {
        const val SCAN_PERMISSIONS_REQUEST = 1
        const val ALERT_PERMISSION_REQUEST = 2
    }
}
