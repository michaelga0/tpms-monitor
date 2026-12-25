package io.github.michaelga0.tpms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TpmsPacketTest {
    private val address = "B9:41:FA:00:11:22"
    private val payload = byteArrayOf(0xa9.toByte(), 0x42, 0x00, 0x64, 0x00, 0x11, 0x22, 0x07, 0x50)
    private val nameField = byteArrayOf(5, 0x08) + "TPMS".encodeToByteArray()

    private fun manufacturer(data: ByteArray = payload, company: Int = 0x0008) =
        byteArrayOf((data.size + 3).toByte(), 0xff.toByte(), company.toByte(), (company shr 8).toByte()) + data

    private fun decode(record: ByteArray = nameField + manufacturer(), deviceName: String? = null) =
        TpmsPacket.decode(record, deviceName, address, 1234L)

    @Test fun extractsTelemetryAndSensorIdentity() {
        val reading = requireNotNull(decode())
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
            return requireNotNull(decode(nameField + manufacturer(bytes))).pressureKpa
        }
        assertEquals(235.0, decode(0x01, 0x4f), 0.0)
        assertEquals(0.0, decode(0x00, 0x63), 0.0)
    }

    @Test fun acceptsAnyCompanyAndUsesAddressWhenOnlyTelemetryIsPresent() {
        val reading = requireNotNull(decode(nameField + manufacturer(payload.copyOf(4), company = 0x1234)))
        assertEquals(address, reading.sensorId)
        assertEquals(16, reading.temperatureC)
        assertEquals("001122", requireNotNull(decode(nameField + manufacturer(payload.copyOf(16)))).sensorId)
    }

    @Test fun requiresCompleteManufacturerTelemetry() {
        assertNull(decode(nameField))
        assertNull(decode(nameField + manufacturer(payload.copyOf(3))))
        assertNull(decode(nameField + manufacturer().dropLast(1).toByteArray()))
    }

    @Test fun fallsBackToDeviceNameOnlyWhenLocalNameIsAbsent() {
        val field = manufacturer()
        val otherName = byteArrayOf(6, 0x09) + "Other".encodeToByteArray()
        assertNull(decode(field))
        assertNull(decode(field, deviceName = "tpms"))
        assertEquals("001122", requireNotNull(decode(field, deviceName = "TPMS")).sensorId)
        assertNull(decode(otherName + field, deviceName = "TPMS"))
    }

    @Test fun recognizesRawSignatureEvenWhenParsedLocalNameIsDifferent() {
        val otherName = byteArrayOf(6, 0x09) + "Other".encodeToByteArray()
        assertEquals("001122", requireNotNull(decode(otherName + nameField + manufacturer())).sensorId)
        assertNull(decode(otherName + nameField + manufacturer(payload.copyOf(8))))
    }

    @Test fun keepsSavedLabelsSeparateFromDiscoveryAndExpiresReadings() {
        val reading = requireNotNull(decode())
        val model = MonitorModel(emptyMap())
        model.receive(reading)
        assertEquals(listOf(reading.sensorId), model.screen(1234L).nearby)
        model.save(reading.sensorId, SensorSettings("Spare"))
        model.receive(reading.copy(receivedAtMs = 1000L))
        val screen = model.screen(21_233L)
        assertTrue(screen.nearby.isEmpty())
        assertEquals("Spare", screen.saved.single().settings.label)
        assertEquals(19L, screen.saved.single().freshAgeSeconds)
        assertNull(model.screen(21_234L).saved.single().freshAgeSeconds)
        model.remove(reading.sensorId)
        assertEquals(listOf(reading.sensorId), model.screen(1234L).nearby)
    }
}
