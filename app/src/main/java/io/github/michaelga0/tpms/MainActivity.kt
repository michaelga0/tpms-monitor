package io.github.michaelga0.tpms

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val app get() = application as TpmsApplication
    private val store get() = app.store
    private val model get() = app.model
    private var foreground = false
    private lateinit var status: TextView
    private lateinit var scanAction: Button
    private lateinit var sensorList: LinearLayout
    private val sensorViews = mutableMapOf<String, Button>()
    private lateinit var candidates: LinearLayout
    private var visibleCandidates = emptyList<String>()

    private val refresh = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val margin = (16 * resources.displayMetrics.density).toInt()
        val scroll = ScrollView(this).apply { addView(content) }
        scroll.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            content.setPadding(margin + bars.left, margin + bars.top, margin + bars.right, margin + bars.bottom)
            insets
        }
        setContentView(scroll)
        content.addView(label("TPMS Monitor", 26f))
        status = label("", 16f).apply { visibility = View.GONE }.also(content::addView)
        scanAction = Button(this).apply {
            setOnClickListener { startMonitoring(requestPermissions = true) }
        }.also(content::addView)
        content.addView(label("My sensors", 20f))
        sensorList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(sensorList)
        content.addView(label("Nearby", 20f))
        candidates = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(candidates)
        render()
    }

    override fun onStart() {
        super.onStart()
        foreground = true
        startMonitoring(requestPermissions = false)
        handler.post(refresh)
    }

    override fun onStop() {
        foreground = false
        handler.removeCallbacks(refresh)
        super.onStop()
    }

    private fun startMonitoring(requestPermissions: Boolean) {
        if (!foreground || app.monitoring) return
        if (!MonitoringService.hasPermissions(this)) {
            if (requestPermissions) requestPermissions(MonitoringService.permissions, SCAN_PERMISSIONS_REQUEST)
            return
        }
        MonitoringService.start(this)
    }

    private fun renderMonitoring() {
        val message = when (app.scanError) {
            BleScanner.Error.UNAVAILABLE -> "Bluetooth is unavailable"
            BleScanner.Error.ACCESS_DENIED -> "Bluetooth access denied"
            BleScanner.Error.FAILED -> "Scan failed"
            null -> null
        }
        status.text = message
        status.visibility = if (message == null) View.GONE else View.VISIBLE
        val hasPermissions = MonitoringService.hasPermissions(this)
        scanAction.text = if (hasPermissions) "Retry" else "Enable scanning"
        scanAction.visibility = if (!hasPermissions || (!app.monitoring && message != null)) View.VISIBLE else View.GONE
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == SCAN_PERMISSIONS_REQUEST) startMonitoring(requestPermissions = false)
    }

    private fun render() {
        renderMonitoring()
        val screen = model.screen(SystemClock.elapsedRealtime())
        val keys = screen.saved.map { it.sensorId }
        if (sensorList.childCount == 0 || keys != sensorViews.keys.toList()) rebuildSensorList(keys)
        for ((sensorId, name, reading, age) in screen.saved) {
            val title = if (name == sensorId) name else "$name ($sensorId)"
            val detail = when {
                reading == null -> "Waiting for a reading"
                age == null -> "No recent reading"
                else -> "${describe(reading)} - ${age}s ago"
            }
            val view = sensorViews.getValue(sensorId)
            val text = "$title\n$detail"
            if (view.text != text) view.text = text
        }
        val nearby = screen.nearby
        if (nearby != visibleCandidates) {
            visibleCandidates = nearby
            candidates.removeAllViews()
            for (sensor in nearby) candidates.addView(Button(this).apply {
                text = sensor
                setOnClickListener { editSensor(sensor) }
            })
        }
    }

    private fun rebuildSensorList(keys: List<String>) {
        sensorList.removeAllViews()
        sensorViews.clear()
        if (keys.isEmpty()) {
            sensorList.addView(label("No sensors added yet.", 16f))
        }
        for (key in keys) {
            val button = Button(this).apply {
                isAllCaps = false
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setOnClickListener { editSensor(key) }
            }
            sensorViews[key] = button
            sensorList.addView(button)
        }
    }

    private fun editSensor(sensor: String) {
        val currentLabel = model.label(sensor)
        val input = EditText(this).apply {
            hint = "Label"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine(true)
            setText(currentLabel.orEmpty())
            setSelection(length())
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(if (currentLabel == null) "Add $sensor" else "Edit $sensor")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton(if (currentLabel == null) "Add" else "Save") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { sensor }
                store.save(sensor, name)
                model.save(sensor, name)
                render()
            }
        if (currentLabel != null) dialog.setNeutralButton("Remove") { _, _ ->
            store.remove(sensor)
            model.remove(sensor)
            render()
        }
        dialog.show()
    }

    private fun label(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        val gap = (6 * resources.displayMetrics.density).toInt()
        setPadding(0, gap, 0, gap)
    }

    private fun describe(reading: Reading): String =
        "%.1f PSI / %d °C / %.2f V".format(reading.pressureKpa * 0.14503774, reading.temperatureC, reading.batteryVolts)

    private companion object {
        const val SCAN_PERMISSIONS_REQUEST = 1
    }
}
