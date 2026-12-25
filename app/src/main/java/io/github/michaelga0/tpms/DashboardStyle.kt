package io.github.michaelga0.tpms

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.Button
import kotlin.math.roundToInt

internal fun Context.dp(value: Int) = (value * resources.displayMetrics.density).roundToInt()

internal fun Context.rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
    setColor(color)
    cornerRadius = dp(radius).toFloat()
    if (stroke != null) setStroke(dp(1), stroke)
}

internal fun Context.dashboardButton(
    title: String,
    primary: Boolean = false,
    textColor: Int? = null,
    onClick: () -> Unit,
) = Button(this).apply {
    text = title
    textSize = 14f
    isAllCaps = false
    minimumHeight = dp(48)
    minHeight = dp(48)
    minimumWidth = 0
    minWidth = 0
    setPadding(dp(16), dp(8), dp(16), dp(8))
    setTextColor(textColor ?: getColor(if (primary) R.color.dashboard_on_accent else R.color.dashboard_accent))
    backgroundTintList = null
    background = RippleDrawable(
        ColorStateList.valueOf(getColor(
            if (primary) R.color.dashboard_ripple_on_accent else R.color.dashboard_ripple_on_surface,
        )),
        rounded(getColor(if (primary) R.color.dashboard_accent else R.color.dashboard_surface_inset), 12),
        null,
    )
    stateListAnimator = null
    setOnClickListener { onClick() }
}
