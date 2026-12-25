package io.github.michaelga0.tpms

internal class MonitorModel(initialSettings: Map<String, SensorSettings>) {
    data class SavedSensor(
        val sensorId: String,
        val settings: SensorSettings,
        val lastReading: Reading?,
        val freshAgeSeconds: Long?,
    )

    data class Screen(val saved: List<SavedSensor>, val nearby: List<String>)

    private val settings = initialSettings.toMutableMap()
    private val readings = mutableMapOf<String, Reading>()

    fun receive(reading: Reading) {
        val previous = readings[reading.sensorId]
        if (previous == null || previous.receivedAtMs <= reading.receivedAtMs) readings[reading.sensorId] = reading
    }

    fun settings(sensorId: String): SensorSettings? = settings[sensorId]

    fun save(sensorId: String, value: SensorSettings) { settings[sensorId] = value }

    fun remove(sensorId: String) { settings.remove(sensorId) }

    fun screen(nowMs: Long): Screen {
        val saved = settings.entries
            .sortedWith(compareBy({ it.value.label }, { it.key }))
            .map { (key, value) ->
                val reading = readings[key]
                SavedSensor(key, value, reading, reading?.let { freshAge(nowMs, it) })
            }
        val nearby = readings.values
            .filter { it.sensorId !in settings && freshAge(nowMs, it) != null }
            .map { it.sensorId }
            .sorted()
        return Screen(saved, nearby)
    }

    private fun freshAge(nowMs: Long, reading: Reading): Long? {
        val ageMs = (nowMs - reading.receivedAtMs).coerceAtLeast(0)
        return if (ageMs < 20_000L) ageMs / 1000 else null
    }
}
