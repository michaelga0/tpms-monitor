package io.github.michaelga0.tpms

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.text.method.DigitsKeyListener
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.math.BigDecimal
import java.util.Locale

internal fun showSensorEditor(
    activity: Activity,
    sensorId: String,
    settings: SensorSettings?,
    save: (SensorSettings) -> Unit,
    remove: () -> Unit,
) {
    val dialog = Dialog(activity).apply { requestWindowFeature(Window.FEATURE_NO_TITLE) }
    val primary = activity.getColor(R.color.dashboard_text_primary)
    val secondary = activity.getColor(R.color.dashboard_text_secondary)
    val border = activity.getColor(R.color.dashboard_border)
    val inset = activity.getColor(R.color.dashboard_surface_inset)
    val accent = activity.getColor(R.color.dashboard_accent)
    val locale = Locale.getDefault(Locale.Category.FORMAT)
    val gutter = activity.dp(20)
    fun text(value: String, size: Float, color: Int, bold: Boolean = false) = TextView(activity).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }
    fun LinearLayout.addRow(view: View, space: Int = 0) {
        addView(view, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = activity.dp(space)
        })
    }
    fun fieldBackground(stroke: Int): GradientDrawable = activity.rounded(inset, 12, stroke)

    val panel = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        background = activity.rounded(activity.getColor(R.color.dashboard_surface), 20, border)
        setPadding(gutter, gutter, gutter, gutter)
        isFocusableInTouchMode = true
    }
    val title = if (settings == null) "Add sensor" else "Edit sensor"
    dialog.setTitle(title)
    panel.addRow(text(title, 22f, primary, bold = true).apply { isAccessibilityHeading = true })
    panel.addRow(text(sensorId, 13f, secondary), 2)

    fun field(value: String, type: Int) = EditText(activity).apply {
        id = View.generateViewId()
        inputType = type
        setSingleLine(true)
        textSize = 16f
        setTextColor(primary)
        backgroundTintList = null
        background = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), fieldBackground(accent))
            addState(intArrayOf(), fieldBackground(border))
        }
        minHeight = activity.dp(48)
        setPadding(activity.dp(12), activity.dp(8), activity.dp(12), activity.dp(8))
        setText(value)
        setSelection(length())
    }
    fun threshold(value: BigDecimal) = field(
        String.format(locale, "%.1f", value),
        InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_SIGNED or InputType.TYPE_NUMBER_FLAG_DECIMAL,
    ).apply {
        keyListener = DigitsKeyListener.getInstance(locale, true, true)
        fun roundInput() {
            val rounded = parseThreshold(text.toString(), locale) ?: return
            val formatted = String.format(locale, "%.1f", rounded)
            if (text.toString() != formatted) {
                setText(formatted)
                setSelection(length())
            }
        }
        setOnFocusChangeListener { _, focused -> if (!focused) roundInput() }
        setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) roundInput()
            false
        }
    }
    val input = field(settings?.label.orEmpty(), InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
    val lower = threshold(settings?.lowerPsi ?: SensorSettings.DEFAULT_LOWER)
    val upper = threshold(settings?.upperPsi ?: SensorSettings.DEFAULT_UPPER)
    val form = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        fun addField(name: String, field: EditText, space: Int = 0) {
            addRow(text(name, 14f, primary, bold = true).apply { labelFor = field.id }, space)
            addRow(field, 6)
        }
        addField("Label", input)
        addField("Lower pressure (PSI)", lower, 12)
        addField("Upper pressure (PSI)", upper, 12)
        if (settings != null) {
            val removeButton = activity.dashboardButton(
                "Remove sensor", textColor = activity.getColor(R.color.dashboard_danger),
            ) {
                dialog.dismiss()
                remove()
            }
            addRow(removeButton, 16)
        }
    }
    panel.addView(ScrollView(activity).apply {
        addView(form)
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, 1f).apply {
        topMargin = activity.dp(20)
    })

    val actions = LinearLayout(activity).apply {
        addView(
            activity.dashboardButton("Cancel", onClick = dialog::dismiss),
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
        )
        addView(activity.dashboardButton(if (settings == null) "Add" else "Save", primary = true) saveAction@{
            val lowerPsi = parseThreshold(lower.text.toString(), locale)
            val upperPsi = parseThreshold(upper.text.toString(), locale)
            if (lowerPsi == null || upperPsi == null) {
                val message = "Enter a valid pressure"
                lower.error = if (lowerPsi == null) message else null
                upper.error = if (upperPsi == null) message else null
                (if (lowerPsi == null) lower else upper).requestFocus()
                return@saveAction
            }
            if (lowerPsi > upperPsi) {
                upper.error = "Must be at least the lower pressure"
                upper.requestFocus()
                return@saveAction
            }
            val label = input.text.toString().trim().ifEmpty { sensorId }
            dialog.dismiss()
            save(SensorSettings(label, lowerPsi, upperPsi))
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
            marginStart = activity.dp(8)
        })
    }
    panel.addRow(actions, 20)

    dialog.setContentView(panel)
    panel.requestFocus()
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
    }
    dialog.show()
    val metrics = activity.windowManager.currentWindowMetrics
    val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout(),
    )
    val availableWidth = metrics.bounds.width() - insets.left - insets.right
    val width = (availableWidth - activity.dp(32)).coerceIn(1, activity.dp(480))
    dialog.window?.setLayout(width, WRAP_CONTENT)
}
