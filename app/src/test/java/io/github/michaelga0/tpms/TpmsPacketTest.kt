package io.github.michaelga0.tpms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TpmsPacketTest {
    private val payload = byteArrayOf(0xa9.toByte(), 0x42, 0x00, 0x64, 0x00, 0x11, 0x22, 0x07, 0x50)

    @Test fun extractsTelemetryAndSensorIdentity() {
        val reading = requireNotNull(TpmsPacket.decode(payload, 1234L))
        assertEquals("001122", reading.sensorId)
        assertEquals(0.0, reading.pressureKpa, 0.0)
        assertEquals(16, reading.temperatureC)
        assertEquals(2.89, reading.batteryVolts, 0.001)
        assertEquals(1234L, reading.receivedAtMs)
    }

    @Test fun readsPressureInBigEndianAndClampsBelowBaseline() {
        fun decode(high: Byte, low: Byte): Double {
            val bytes = payload.copyOf()
            bytes[2] = high
            bytes[3] = low
            return requireNotNull(TpmsPacket.decode(bytes, 1234L)).pressureKpa
        }
        assertEquals(235.0, decode(0x01, 0x4f), 0.0)
        assertEquals(0.0, decode(0x00, 0x63), 0.0)
    }

    @Test fun rejectsTruncatedAndUnrelatedPayloadLengths() {
        assertNull(TpmsPacket.decode(payload.copyOf(8), 1234L))
        assertNull(TpmsPacket.decode(payload.copyOf(16), 1234L))
    }

    @Test fun keepsSavedLabelsSeparateFromDiscoveryAndExpiresReadings() {
        val reading = requireNotNull(TpmsPacket.decode(payload, 1234L))
        val model = MonitorModel(emptyMap())
        model.receive(reading)
        assertEquals(listOf(reading.sensorId), model.screen(1234L).nearby)
        model.save(reading.sensorId, "Spare")
        model.receive(reading.copy(receivedAtMs = 1000L))
        val screen = model.screen(21_233L)
        assertTrue(screen.nearby.isEmpty())
        assertEquals("Spare", screen.saved.single().label)
        assertEquals(19L, screen.saved.single().freshAgeSeconds)
        assertNull(model.screen(21_234L).saved.single().freshAgeSeconds)
        model.remove(reading.sensorId)
        assertEquals(listOf(reading.sensorId), model.screen(1234L).nearby)
    }
}
