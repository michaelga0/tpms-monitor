package io.github.michaelga0.tpms

import android.content.Context
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

internal class DashboardView(
    context: Context,
    onScanAction: () -> Unit,
    onAlertsChanged: (Boolean) -> Unit,
    private val onEditSensor: (String) -> Unit,
) : ScrollView(context) {
    private val accent = context.getColor(R.color.dashboard_accent)
    private val danger = context.getColor(R.color.dashboard_danger)
    private val primaryText = context.getColor(R.color.dashboard_text_primary)
    private val secondary = context.getColor(R.color.dashboard_text_secondary)
    private val surface = context.getColor(R.color.dashboard_surface)
    private val border = context.getColor(R.color.dashboard_border)
    private val content = column()
    private val scanPanel = card()
    private val scanStatus = text("", 15f, primaryText)
    private val scanAction = action("Enable scanning", primary = true, onClick = onScanAction)
    private val savedList = column()
    private val nearbyList = column()
    private val savedCount = text("", 13f, secondary)
    private val nearbyCount = text("", 13f, secondary)
    private val savedEmpty = emptyCard("No sensors added yet")
    private val nearbyEmpty = emptyCard("No nearby sensors")
    private val alertsSwitch = Switch(context).apply {
        contentDescription = "Tire sensor alerts"
        minHeight = dp(48)
        minWidth = dp(48)
        setOnCheckedChangeListener { _, checked ->
            if (!renderingAlerts) onAlertsChanged(checked)
        }
    }
    private var renderingAlerts = false
    private val cards = linkedMapOf<String, SensorCard>()
    private var nearbyIds = emptyList<String>()

    init {
        setBackgroundColor(context.getColor(R.color.dashboard_background))
        isFillViewport = true
        clipToPadding = false
        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            content.setPadding(dp(16) + bars.left, dp(16) + bars.top, dp(16) + bars.right, dp(24) + bars.bottom)
            insets
        }

        val header = row()
        header.addView(View(context).apply { background = context.rounded(accent, 2) }, LinearLayout.LayoutParams(dp(4), dp(28)))
        header.addView(text("TPMS Monitor", 26f, primaryText, bold = true).apply {
            setPadding(dp(12), 0, 0, 0)
            isAccessibilityHeading = true
        }, weighted())
        header.addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_bell)
            setColorFilter(secondary)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(dp(20), dp(20)).apply { marginStart = dp(8) })
        header.addView(alertsSwitch, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { marginStart = dp(8) })
        content.append(header)

        scanPanel.append(scanStatus)
        scanPanel.append(scanAction, 8)
        content.append(scanPanel, 16)
        addSection("My sensors", savedCount, savedList)
        addSection("Nearby", nearbyCount, nearbyList)
        savedList.append(savedEmpty)
        nearbyList.append(nearbyEmpty)
    }

    fun showAlertsEnabled(enabled: Boolean) {
        renderingAlerts = true
        alertsSwitch.isChecked = enabled
        renderingAlerts = false
    }

    fun render(
        screen: MonitorModel.Screen,
        error: BleScanner.Error?,
        monitoring: Boolean,
        hasPermissions: Boolean,
        hasBackgroundLocation: Boolean,
    ) {
        val message = when (error) {
            BleScanner.Error.BLUETOOTH_OFF -> "Bluetooth is off"
            BleScanner.Error.UNAVAILABLE -> "Bluetooth is unavailable"
            BleScanner.Error.ACCESS_DENIED -> "Bluetooth access denied"
            BleScanner.Error.FAILED -> "Scan failed"
            null -> null
        }
        val needsBootPermission = hasPermissions && monitoring && !hasBackgroundLocation
        val status = message ?: if (needsBootPermission) "Allow location all the time to start monitoring after reboot" else null
        val action = when {
            !hasPermissions -> "Enable scanning"
            needsBootPermission -> "Open app settings"
            !monitoring && message != null -> "Retry"
            else -> null
        }
        scanPanel.visibility = if (status != null || action != null) View.VISIBLE else View.GONE
        scanStatus.visibility = if (status != null) View.VISIBLE else View.GONE
        scanStatus.updateText(status.orEmpty())
        scanAction.visibility = if (action != null) View.VISIBLE else View.GONE
        scanAction.updateText(action.orEmpty())

        val savedIds = screen.saved.map { it.sensorId }
        if (savedIds != cards.keys.toList()) {
            val previous = cards.toMap()
            cards.clear()
            savedList.removeAllViews()
            if (savedIds.isEmpty()) savedList.append(savedEmpty)
            for (sensorId in savedIds) {
                val sensorCard = previous[sensorId] ?: SensorCard(sensorId)
                savedList.append(sensorCard.view, if (cards.isEmpty()) 0 else 8)
                cards[sensorId] = sensorCard
            }
        }
        savedCount.updateText(savedIds.size.toString())
        for (sensor in screen.saved) cards.getValue(sensor.sensorId).render(sensor)

        nearbyCount.updateText(screen.nearby.size.toString())
        if (nearbyIds != screen.nearby) {
            nearbyIds = screen.nearby
            nearbyList.removeAllViews()
            if (nearbyIds.isEmpty()) nearbyList.append(nearbyEmpty)
            for ((index, sensorId) in nearbyIds.withIndex()) {
                val item = card()
                val line = row()
                line.addView(text(sensorId, 16f, primaryText, bold = true), weighted())
                line.addView(action("Add", primary = true) { onEditSensor(sensorId) }.apply {
                    contentDescription = "Add $sensorId"
                })
                item.append(line)
                nearbyList.append(item, if (index == 0) 0 else 8)
            }
        }
    }

    private inner class SensorCard(sensorId: String) {
        val view = card()
        private val title = text("", 16f, primaryText, bold = true).apply {
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
        }
        private val id = text(sensorId, 12f, secondary)
        private val edit = action("Edit") { onEditSensor(sensorId) }
        private val pressure = text("", 24f, accent, bold = true)
        private val detail = text("", 13f, secondary)

        init {
            val heading = row()
            val identity = column()
            identity.append(title)
            identity.append(id)
            heading.addView(identity, weighted())
            heading.addView(edit)
            view.append(heading)
            view.append(pressure)
            view.append(detail, 2)
        }

        fun render(sensor: MonitorModel.SavedSensor) {
            val label = sensor.settings.label
            title.updateText(label)
            id.visibility = if (label == sensor.sensorId) View.GONE else View.VISIBLE
            val editDescription = "Edit $label"
            if (edit.contentDescription != editDescription) edit.contentDescription = editDescription
            val reading = sensor.lastReading
            val age = sensor.freshAgeSeconds
            pressure.visibility = if (reading != null && age != null) View.VISIBLE else View.GONE
            detail.updateText(when {
                reading == null -> "Waiting for a reading"
                age == null -> "No recent reading"
                else -> "%d °C  ·  %.2f V  ·  %ds ago".format(reading.temperatureC, reading.batteryVolts, age)
            })
            if (reading != null && age != null) {
                val psi = reading.displayedPsi()
                pressure.updateText("%.1f PSI".format(psi))
                val color = if (sensor.settings.isOutsideRange(psi)) danger else accent
                if (pressure.currentTextColor != color) pressure.setTextColor(color)
            }
        }
    }

    private fun addSection(title: String, count: TextView, list: LinearLayout) {
        val heading = row()
        heading.addView(text(title, 20f, primaryText, bold = true).apply {
            isAccessibilityHeading = true
        }, weighted())
        count.background = context.rounded(surface, 12)
        count.setPadding(dp(10), dp(4), dp(10), dp(4))
        heading.addView(count)
        content.append(heading, 16)
        content.append(list, 8)
    }

    private fun emptyCard(message: String) = card().apply { append(text(message, 15f, secondary)) }

    private fun card() = column().apply {
        background = context.rounded(surface, 16, border)
        val inset = dp(12)
        setPadding(inset, inset, inset, inset)
    }

    private fun action(title: String, primary: Boolean = false, onClick: () -> Unit) =
        context.dashboardButton(title, primary, onClick = onClick)

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

    private fun row() = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private fun weighted() = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)

    private fun LinearLayout.append(view: View, top: Int = 0) {
        addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(top) })
    }

    private fun TextView.updateText(value: String) {
        if (text != value) text = value
    }

    private fun dp(value: Int) = context.dp(value)
}
