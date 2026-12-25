package io.github.michaelga0.tpms

import java.math.BigDecimal
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorSettingsTest {
    @Test fun comparesDisplayedPressureAgainstInclusiveLimits() {
        val settings = SensorSettings("Spare")
        fun reading(kpa: Double) = Reading("001122", kpa, 16, 1234L, 2.89).displayedPsi()
        assertEquals(BigDecimal("30.0"), reading(207.0))
        assertFalse(settings.isOutsideRange(reading(207.0)))
        assertFalse(settings.isOutsideRange(reading(248.0)))
        assertTrue(settings.isOutsideRange(reading(206.0)))
        assertTrue(settings.isOutsideRange(reading(249.0)))
        val adjusted = settings.copy(upperPsi = BigDecimal("37.5"))
        assertFalse(adjusted.isOutsideRange(reading(249.0)))
    }

    @Test fun roundsLocalizedNumbersToOneDecimalAndRejectsNonDecimalInput() {
        assertEquals(BigDecimal("-30.6"), parseThreshold("-30,55", Locale.GERMANY))
        assertEquals(BigDecimal("30.0"), parseThreshold("30.049", Locale.US))
        assertEquals(BigDecimal("30.1"), parseThreshold("30.050", Locale.US))
        assertEquals(BigDecimal("36.0"), parseThreshold("36.", Locale.US))
        for (input in listOf("", ".", "-", "1e2", "NaN", "1,000")) {
            assertNull(input, parseThreshold(input, Locale.US))
        }
    }
}
