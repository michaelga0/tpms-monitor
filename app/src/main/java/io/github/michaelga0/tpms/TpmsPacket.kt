package io.github.michaelga0.tpms

internal data class Reading(
    val sensorId: String,
    val pressureKpa: Double,
    val temperatureC: Int,
    val receivedAtMs: Long,
    val batteryVolts: Double,
)

internal object TpmsPacket {
    const val DEVICE_NAME = "TPMS"
    const val COMPANY_ID = 0x0008
    const val SERVICE_UUID = "0000a827-0000-1000-8000-00805f9b34fb"

    fun decode(payload: ByteArray, receivedAtMs: Long): Reading? {
        if (payload.size != 9) return null
        fun unsigned(index: Int) = payload[index].toInt() and 0xff
        val pressure = ((unsigned(2) shl 8) or unsigned(3)) - 100
        return Reading(
            sensorId = "%02X%02X%02X".format(unsigned(4), unsigned(5), unsigned(6)),
            pressureKpa = pressure.coerceAtLeast(0).toDouble(),
            temperatureC = unsigned(1) - 50,
            receivedAtMs = receivedAtMs,
            batteryVolts = 1.2 + unsigned(0) * 0.01,
        )
    }
}
