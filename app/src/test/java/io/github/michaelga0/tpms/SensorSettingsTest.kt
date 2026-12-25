package io.github.michaelga0.tpms

import java.math.BigDecimal
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SensorSettingsTest {
    @Test fun batteryAlertIncludesTheCutoffButNotTheNextHundredthOfAVolt() {
        val low = Reading("001122", 220.0, 16, 1_000L, 1.2 + 140 * 0.01)
        val healthy = low.copy(batteryVolts = 1.2 + 141 * 0.01)
        assertTrue(low.hasLowBattery)
        assertFalse(healthy.hasLowBattery)
    }

    @Test fun alertsUntilAllSavedTiresReturnToRange() {
        val model = MonitorModel(mapOf("front" to SensorSettings("Front"), "rear" to SensorSettings("Rear")))
        fun receive(id: String, kpa: Double, time: Long) {
            model.receive(Reading(id, kpa, 16, time, 2.89))
        }

        receive("nearby", 200.0, 1)
        assertNull(model.pressureAlertExpiresAt(1))
        receive("front", 200.0, 1)
        receive("rear", 250.0, 1)
        assertEquals(20_001L, model.pressureAlertExpiresAt(1))
        receive("front", 220.0, 2)
        assertEquals(20_001L, model.pressureAlertExpiresAt(2))
        receive("rear", 220.0, 2)
        assertNull(model.pressureAlertExpiresAt(2))
        receive("front", 200.0, 3)
        assertEquals(20_003L, model.pressureAlertExpiresAt(3))
        model.remove("front")
        assertNull(model.pressureAlertExpiresAt(3))
    }

    @Test fun pressureAlertExpiresOnlyAfterTheLastOutOfRangeReadingGoesStale() {
        val model = MonitorModel(mapOf("front" to SensorSettings("Front"), "rear" to SensorSettings("Rear")))
        model.receive(Reading("front", 200.0, 16, 1_000L, 2.89))
        model.receive(Reading("rear", 250.0, 16, 5_000L, 2.89))
        assertEquals(25_000L, model.pressureAlertExpiresAt(5_000L))
        assertEquals(25_000L, model.pressureAlertExpiresAt(24_999L))
        assertNull(model.pressureAlertExpiresAt(25_000L))
    }

    @Test fun bluetoothLossImmediatelyInvalidatesReadingsUntilNewPacketsArrive() {
        val model = MonitorModel(mapOf("front" to SensorSettings("Front"), "rear" to SensorSettings("Rear")))
        val low = Reading("front", 200.0, 16, 1_000L, 2.89)
        model.receive(low)
        model.receive(low.copy(sensorId = "rear"))
        model.receive(low.copy(sensorId = "nearby"))
        assertEquals(21_000L, model.pressureAlertExpiresAt(1_500L))

        model.markReadingsStale(1_500L)
        val stale = model.screen(1_500L)
        assertEquals(low, stale.saved.first().lastReading)
        assertTrue(stale.saved.all { it.freshAgeSeconds == null })
        assertTrue(stale.nearby.isEmpty())
        assertNull(model.pressureAlertExpiresAt(1_500L))
        assertFalse(model.receive(low.copy(receivedAtMs = 1_499L)))

        assertTrue(model.receive(low.copy(receivedAtMs = 1_600L)))
        assertEquals(listOf(0L, null), model.screen(1_600L).saved.map { it.freshAgeSeconds })
        assertEquals(21_600L, model.pressureAlertExpiresAt(1_600L))
    }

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
