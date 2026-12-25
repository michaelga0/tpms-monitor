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
    private var staleThroughMs = Long.MIN_VALUE

    fun markReadingsStale(nowMs: Long) {
        staleThroughMs = nowMs
    }

    fun receive(reading: Reading): Boolean {
        if (reading.receivedAtMs <= staleThroughMs) return false
        val previous = readings[reading.sensorId]
        if (previous != null && previous.receivedAtMs > reading.receivedAtMs) return false
        readings[reading.sensorId] = reading
        return true
    }

    fun settings(sensorId: String): SensorSettings? = settings[sensorId]

    fun save(sensorId: String, value: SensorSettings) { settings[sensorId] = value }

    fun remove(sensorId: String) { settings.remove(sensorId) }

    fun pressureAlertExpiresAt(nowMs: Long): Long? = settings.entries.mapNotNull { (sensorId, limits) ->
        val reading = readings[sensorId] ?: return@mapNotNull null
        if (freshAge(nowMs, reading) == null || !limits.isOutsideRange(reading.displayedPsi())) {
            return@mapNotNull null
        }
        reading.receivedAtMs + READING_FRESHNESS_MS
    }.maxOrNull()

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
        if (reading.receivedAtMs <= staleThroughMs) return null
        val ageMs = (nowMs - reading.receivedAtMs).coerceAtLeast(0)
        return if (ageMs < READING_FRESHNESS_MS) ageMs / 1000 else null
    }

    private companion object {
        const val READING_FRESHNESS_MS = 20_000L
    }
}
