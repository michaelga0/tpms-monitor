package io.github.michaelga0.tpms

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.util.Locale

internal data class SensorSettings(
    val label: String,
    val lowerPsi: BigDecimal = DEFAULT_LOWER,
    val upperPsi: BigDecimal = DEFAULT_UPPER,
) {
    fun isOutsideRange(psi: BigDecimal) = psi < lowerPsi || psi > upperPsi

    companion object {
        val DEFAULT_LOWER = BigDecimal("30.0")
        val DEFAULT_UPPER = BigDecimal("36.0")
    }
}

internal fun parseThreshold(text: String, locale: Locale): BigDecimal? {
    val symbols = DecimalFormatSymbols.getInstance(locale)
    val normalized = text.trim().map { char ->
        val digit = Character.digit(char, 10)
        when {
            digit >= 0 -> '0' + digit
            char == symbols.decimalSeparator -> '.'
            char == symbols.minusSign -> '-'
            else -> char
        }
    }.joinToString("")
    if (!Regex("-?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)").matches(normalized)) return null
    return normalized.toBigDecimalOrNull()?.setScale(1, RoundingMode.HALF_UP)
}

internal fun Reading.displayedPsi(): BigDecimal =
    BigDecimal.valueOf(pressureKpa * 0.14503774).setScale(1, RoundingMode.HALF_UP)
