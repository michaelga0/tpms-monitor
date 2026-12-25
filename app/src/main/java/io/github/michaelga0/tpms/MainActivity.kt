package io.github.michaelga0.tpms

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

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
        dashboard = DashboardView(this, { startMonitoring(requestPermissions = true) }, ::editSensor)
        setContentView(dashboard)
        render()
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        startMonitoring(requestPermissions = false, refreshScan = true)
        handler.post(refresh)
    }

    override fun onStop() {
        foreground = false
        handler.removeCallbacks(refresh)
        super.onStop()
    }

    private fun startMonitoring(requestPermissions: Boolean, refreshScan: Boolean = false) {
        if (!foreground || (app.monitoring && !refreshScan)) return
        if (!MonitoringService.hasPermissions(this)) {
            if (requestPermissions) requestPermissions(MonitoringService.permissions, SCAN_PERMISSIONS_REQUEST)
            return
        }
        MonitoringService.start(this, refreshScan)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SCAN_PERMISSIONS_REQUEST) startMonitoring(requestPermissions = false)
    }

    private fun render() {
        dashboard.render(
            app.model.screen(SystemClock.elapsedRealtime()),
            app.scanError,
            app.monitoring,
            MonitoringService.hasPermissions(this),
        )
    }

    private fun editSensor(sensorId: String) {
        showSensorEditor(this, sensorId, app.model.settings(sensorId), save = { settings ->
            app.store.save(sensorId, settings)
            app.model.save(sensorId, settings)
            render()
        }, remove = {
            app.store.remove(sensorId)
            app.model.remove(sensorId)
            render()
        })
    }

    private companion object {
        const val SCAN_PERMISSIONS_REQUEST = 1
    }
}
