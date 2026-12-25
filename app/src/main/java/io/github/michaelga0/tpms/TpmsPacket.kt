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
    private val packetSignature = byteArrayOf(5, 0x08) + DEVICE_NAME.encodeToByteArray() + byteArrayOf(12, 0xff.toByte())

    fun decode(record: ByteArray, deviceName: String?, address: String, receivedAtMs: Long): Reading? {
        var localName: String? = null
        var manufacturerStart = 0
        var manufacturerSize = 0
        var field = 0
        while (field + 1 < record.size) {
            val length = record[field].toInt() and 0xff
            if (length == 0) break
            val end = field + 1 + length
            if (end > record.size) break
            if (length > 1) {
                when (record[field + 1].toInt() and 0xff) {
                    0x08, 0x09 -> if (localName == null) localName = record.decodeToString(field + 2, end)
                    0xff -> if (manufacturerSize == 0) {
                        manufacturerStart = field + 2
                        manufacturerSize = length - 1
                    }
                }
            }
            field = end
        }

        if (manufacturerSize < 6) return null
        if ((localName ?: deviceName) != DEVICE_NAME && !hasPacketSignature(record)) return null

        // The manufacturer field begins with the two-byte company ID.
        val payloadStart = manufacturerStart + 2
        fun unsigned(index: Int) = record[payloadStart + index].toInt() and 0xff
        val pressure = ((unsigned(2) shl 8) or unsigned(3)) - 100
        return Reading(
            sensorId = if (manufacturerSize >= 9) {
                "%02X%02X%02X".format(unsigned(4), unsigned(5), unsigned(6))
            } else address,
            pressureKpa = pressure.coerceAtLeast(0).toDouble(),
            temperatureC = unsigned(1) - 50,
            receivedAtMs = receivedAtMs,
            batteryVolts = 1.2 + unsigned(0) * 0.01,
        )
    }

    private fun hasPacketSignature(record: ByteArray): Boolean =
        (0..(record.size - packetSignature.size)).any { start ->
            packetSignature.indices.all { record[start + it] == packetSignature[it] }
        }
}
