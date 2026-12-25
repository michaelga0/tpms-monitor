package io.github.michaelga0.tpms

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import kotlin.math.roundToInt

internal fun showSensorEditor(
    context: Context,
    sensorId: String,
    currentLabel: String?,
    save: (String) -> Unit,
    remove: () -> Unit,
) {
    val input = EditText(context).apply {
        hint = "Label"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        setSingleLine(true)
        setText(currentLabel.orEmpty())
        setSelection(length())
    }
    val field = FrameLayout(context).apply {
        val inset = (24 * resources.displayMetrics.density).roundToInt()
        setPadding(inset, 0, inset, 0)
        addView(input, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
        ))
    }
    val dialog = AlertDialog.Builder(context)
        .setTitle(if (currentLabel == null) "Add $sensorId" else "Edit $sensorId")
        .setView(field)
        .setNegativeButton("Cancel", null)
        .setPositiveButton(if (currentLabel == null) "Add" else "Save") { _, _ ->
            save(input.text.toString().trim().ifEmpty { sensorId })
        }
    if (currentLabel != null) dialog.setNeutralButton("Remove") { _, _ -> remove() }
    dialog.show()
}
